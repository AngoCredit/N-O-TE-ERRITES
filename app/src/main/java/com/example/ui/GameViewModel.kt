package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.TabletopSoundManager
import com.example.data.PersistentOverview
import com.example.data.TabletopPreferencesRepository
import com.example.game.BoardGeometry
import com.example.game.EventBanner
import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TabletopPreferencesRepository(application.applicationContext)
    private val soundManager = TabletopSoundManager(application.applicationContext)

    val persistentOverview: StateFlow<PersistentOverview> = repository.overviewFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersistentOverview())

    val promoSeenUids: StateFlow<Set<String>?> = repository.promoSeenUidsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _lobbyPlayers = MutableStateFlow(GameState.defaultPlayers())
    val lobbyPlayers: StateFlow<List<PlayerConfig>> = _lobbyPlayers.asStateFlow()

    private val _lobbyRules = MutableStateFlow(GameRules())
    val lobbyRules: StateFlow<GameRules> = _lobbyRules.asStateFlow()

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _gameState = MutableStateFlow(
        GameEngine.createNewMatch(GameState.defaultPlayers(), GameRules())
    )
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private var turnJob: Job? = null

    init {
        viewModelScope.launch {
            repository.overviewFlow.collect { overview ->
                _lobbyRules.value = overview.rules
                _soundEnabled.value = overview.soundEnabled
                soundManager.enabled = overview.soundEnabled
            }
        }
        viewModelScope.launch {
            _gameState.collect { state ->
                soundManager.updateFinalStretchTension(GameEngine.isFinalStretchTensionActive(state))
            }
        }
    }

    fun updatePlayerControl(color: PlayerColor, control: PlayerControl) {
        _lobbyPlayers.update { list ->
            val updated = list.map {
                if (it.color == color) {
                    val defaultName = when (control) {
                        PlayerControl.HUMAN -> if (it.name.startsWith("Bot")) it.color.defaultName else it.name
                        PlayerControl.BOT -> if (it.name == "Tu" || it.name == it.color.defaultName) "Bot ${it.color.defaultName}" else it.name
                        PlayerControl.OFF -> it.name
                    }
                    it.copy(control = control, name = defaultName)
                } else it
            }
            // Ensure at least 2 active players remain
            if (updated.count { it.control != PlayerControl.OFF } < 2) list else updated
        }
    }

    fun updatePlayerName(color: PlayerColor, name: String) {
        _lobbyPlayers.update { list ->
            list.map { if (it.color == color) it.copy(name = name.take(14)) else it }
        }
    }

    fun applyQuickPreset(preset: LobbyPreset) {
        val players = when (preset) {
            LobbyPreset.SOLO_VS_BOTS -> listOf(
                PlayerConfig(PlayerColor.RED, "Tu", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.PURPLE, "Bot Roxo", PlayerControl.BOT),
                PlayerConfig(PlayerColor.GREEN, "Bot Verde", PlayerControl.BOT),
                PlayerConfig(PlayerColor.BLUE, "Bot Azul", PlayerControl.BOT)
            )
            LobbyPreset.DUEL_1V1 -> listOf(
                PlayerConfig(PlayerColor.RED, "Jogador 1", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.PURPLE, "Roxo", PlayerControl.OFF),
                PlayerConfig(PlayerColor.GREEN, "Jogador 2", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.BLUE, "Azul", PlayerControl.OFF)
            )
            LobbyPreset.FOUR_FRIENDS -> listOf(
                PlayerConfig(PlayerColor.RED, "Vermelho", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.PURPLE, "Roxo", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.GREEN, "Verde", PlayerControl.HUMAN),
                PlayerConfig(PlayerColor.BLUE, "Azul", PlayerControl.HUMAN)
            )
        }
        _lobbyPlayers.value = players
    }

    fun updateRules(transform: (GameRules) -> GameRules) {
        val next = transform(_lobbyRules.value)
        _lobbyRules.value = next
        viewModelScope.launch { repository.updateRules(next) }
    }

    fun toggleSound() {
        val next = !_soundEnabled.value
        _soundEnabled.value = next
        soundManager.enabled = next
        viewModelScope.launch { repository.setSoundEnabled(next) }
    }

    fun stopTensionMusic() {
        soundManager.updateFinalStretchTension(false)
    }

    fun markPromoSeen(uid: String) {
        viewModelScope.launch {
            repository.markPromoSeen(uid)
        }
    }

    fun startNewMatch() {
        turnJob?.cancel()
        val players = _lobbyPlayers.value.map { config ->
            val trimmed = config.name.trim().ifEmpty { config.color.defaultName }
            config.copy(name = trimmed)
        }
        _lobbyPlayers.value = players
        val initial = GameEngine.createNewMatch(players, _lobbyRules.value)
        _gameState.value = initial
        scheduleBotTurnIfNeeded()
    }

    fun onHumanRollClicked() {
        val state = _gameState.value
        if (state.phase != TurnPhase.WAITING_FOR_ROLL) return
        if (state.currentPlayer.control != PlayerControl.HUMAN) return
        performDiceRoll()
    }

    fun onHumanPawnClicked(pawn: Pawn, dieIndex: Int? = null) {
        val state = _gameState.value
        if (state.phase != TurnPhase.SELECTING_PAWN) return
        if (state.currentPlayer.control != PlayerControl.HUMAN) return
        val requested = if (state.activeBonusStep != null) null else dieIndex ?: state.selectedDieIndex
        val choice = GameEngine.legalChoicesForPawn(state, pawn).firstOrNull { it.dieIndex == requested } ?: return
        _gameState.update {
            it.copy(
                selectedDieIndex = choice.dieIndex ?: it.selectedDieIndex,
                phase = TurnPhase.ANIMATING_MOVE,
                movablePawnKeys = emptySet()
            )
        }
        executeMove(pawn)
    }

    fun onHumanDieSelected(dieIndex: Int) {
        val state = _gameState.value
        if (state.phase != TurnPhase.SELECTING_PAWN) return
        if (state.currentPlayer.control != PlayerControl.HUMAN) return
        if (state.pendingBonusSteps.isNotEmpty()) return
        if (dieIndex !in state.remainingDieIndices) return

        val mover = state.currentPlayer
        val dieVal = if (dieIndex == 1) state.diceValue2 else state.diceValue
        val movable = GameEngine.getMovablePawns(state.pawns, mover.color, dieVal, state.rules)
        if (movable.isEmpty()) {
            _gameState.update {
                it.copy(
                    eventBanner = EventBanner(
                        id = System.nanoTime(),
                        message = "O dado $dieVal não tem jogada possível agora.",
                        accentColor = mover.color
                    )
                )
            }
            return
        }
        _gameState.update {
            it.copy(
                selectedDieIndex = dieIndex,
                movablePawnKeys = movable.map { p -> p.color to p.id }.toSet()
            )
        }
    }

    private fun scheduleBotTurnIfNeeded() {
        val state = _gameState.value
        if (state.phase == TurnPhase.WAITING_FOR_ROLL && state.currentPlayer.control == PlayerControl.BOT) {
            turnJob?.cancel()
            turnJob = viewModelScope.launch {
                delay(550)
                performDiceRoll()
            }
        }
    }

    private fun performDiceRoll() {
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            _gameState.update { it.copy(phase = TurnPhase.ROLLING_DICE, lastCaptureTarget = null) }
            soundManager.playDiceRoll()

            // Tactile tumble frames for both dice
            repeat(7) { step ->
                _gameState.update {
                    it.copy(
                        diceValue = Random.nextInt(1, 7),
                        diceValue2 = Random.nextInt(1, 7)
                    )
                }
                delay(60L + step * 8L)
            }

            val d1 = Random.nextInt(1, 7)
            val d2 = Random.nextInt(1, 7)
            val isDoubles = d1 == d2
            val sixCount = (if (d1 == 6) 1 else 0) + (if (d2 == 6) 1 else 0)
            val current = _gameState.value
            val mover = current.currentPlayer

            if (sixCount > 0 && mover.control == PlayerControl.HUMAN) {
                launch { repeat(sixCount) { repository.recordSix() } }
            }

            val updatedStats = current.matchStats.toMutableMap()
            if (sixCount > 0) {
                val prev = updatedStats[mover.color] ?: com.example.game.PlayerMatchStats()
                updatedStats[mover.color] = prev.copy(sixesRolled = prev.sixesRolled + sixCount)
            }

            // Three consecutive doubles penalty rule
            if (isDoubles && current.consecutiveSixes >= 2) {
                val lostPawn = GameEngine.thirdDoublePenaltyPawn(current.pawns, mover.color)
                _gameState.update {
                    it.copy(
                        diceValue = d1,
                        diceValue2 = d2,
                        remainingDieIndices = emptyList(),
                        selectedDieIndex = 0,
                        pendingBonusTurn = false,
                        consecutiveSixes = 0,
                        phase = TurnPhase.ANIMATING_MOVE,
                        movablePawnKeys = emptySet(),
                        pawns = GameEngine.applyThirdDoublePenalty(current.pawns, mover.color),
                        matchStats = updatedStats,
                        eventBanner = EventBanner(
                            id = System.nanoTime(),
                            message = if (lostPawn != null) "Três duplas! ${mover.name} perdeu a vez e o peão avançado regressou à base."
                                else "Três duplas! ${mover.name} perdeu a vez — não te errites!",
                            accentColor = mover.color
                        )
                    )
                }
                delay(1000)
                advanceTurn()
                return@launch
            }

            val initialRemaining = listOf(0, 1)
            val playableIdx = GameEngine.choosePlayableDieIndex(
                pawns = current.pawns,
                color = mover.color,
                dice1 = d1,
                dice2 = d2,
                remainingDieIndices = initialRemaining,
                preferredIndex = 0,
                rules = current.rules
            )
            if (playableIdx == null) {
                _gameState.update {
                    it.copy(
                        diceValue = d1,
                        diceValue2 = d2,
                        remainingDieIndices = emptyList(),
                        selectedDieIndex = 0,
                        pendingBonusTurn = false,
                        consecutiveSixes = 0,
                        matchStats = updatedStats,
                        eventBanner = EventBanner(
                            id = System.nanoTime(),
                            message = "${mover.name} tirou $d1 e $d2 — sem jogada possível!",
                            accentColor = mover.color
                        )
                    )
                }
                delay(780)
                advanceTurn()
                return@launch
            }

            val activeVal = if (playableIdx == 1) d2 else d1
            val movable = GameEngine.getMovablePawns(current.pawns, mover.color, activeVal, current.rules)
            val movableKeys = movable.map { it.color to it.id }.toSet()

            _gameState.update {
                it.copy(
                    diceValue = d1,
                    diceValue2 = d2,
                    remainingDieIndices = initialRemaining,
                    selectedDieIndex = playableIdx,
                    pendingBonusTurn = isDoubles,
                    consecutiveSixes = if (isDoubles) it.consecutiveSixes + 1 else 0,
                    movablePawnKeys = movableKeys,
                    matchStats = updatedStats,
                    phase = TurnPhase.SELECTING_PAWN,
                    eventBanner = if (isDoubles) {
                        EventBanner(
                            id = System.nanoTime(),
                            message = "${mover.name} tirou par de $d1! Tem jogada extra!",
                            accentColor = mover.color
                        )
                    } else {
                        it.eventBanner
                    }
                )
            }

            if (executeAutomaticMoveIfNeeded()) return@launch
            if (mover.control == PlayerControl.BOT) {
                delay(420)
                val botMove = GameEngine.chooseBestBotMove(_gameState.value)
                val chosenDieIdx = botMove?.first ?: playableIdx
                val chosenPawn = botMove?.second ?: movable.first()
                _gameState.update { it.copy(selectedDieIndex = chosenDieIdx) }
                executeMoveInternal(chosenPawn)
            } // Otherwise the human chooses the pawn and the available die.
        }
    }

    // Claim the move before suspending so rapid taps cannot consume a die twice.
    private suspend fun executeAutomaticMoveIfNeeded(): Boolean {
        val choice = GameEngine.automaticMove(_gameState.value) ?: return false
        _gameState.update { it.copy(selectedDieIndex = choice.dieIndex,
            phase = TurnPhase.ANIMATING_MOVE, movablePawnKeys = emptySet()) }
        delay(300)
        executeMoveInternal(choice.pawn)
        return true
    }

    private fun executeMove(pawn: Pawn) {
        turnJob?.cancel()
        turnJob = viewModelScope.launch {
            executeMoveInternal(pawn)
        }
    }

    private suspend fun executeMoveInternal(pawn: Pawn) {
        val state = _gameState.value
        val mover = state.currentPlayer
        val activeBonus = state.activeBonusStep
        val usedDieIndex = state.selectedDieIndex
        val dice = if (usedDieIndex == 1) state.diceValue2 else state.diceValue
        val stepCount = activeBonus ?: dice
        val startProgress = pawn.progress
        val targetProgress = GameEngine.computeTargetProgress(startProgress, stepCount)

        _gameState.update {
            it.copy(
                phase = TurnPhase.ANIMATING_MOVE,
                movablePawnKeys = emptySet()
            )
        }

        if (startProgress < 0) {
            // Exit base cleanly
            _gameState.update { s ->
                s.copy(pawns = s.pawns.map {
                    if (it.color == pawn.color && it.id == pawn.id) it.copy(progress = 0) else it
                })
            }
            soundManager.playPawnHop(0)
            delay(200)
        } else {
            val stepDelayMs = if (stepCount > 8) 55L else 125L
            for (step in (startProgress + 1)..targetProgress) {
                _gameState.update { s ->
                    s.copy(pawns = s.pawns.map {
                        if (it.color == pawn.color && it.id == pawn.id) it.copy(progress = step) else it
                    })
                }
                soundManager.playPawnHop(step - startProgress)
                delay(stepDelayMs)
            }
        }

        // Check captures at destination
        val afterMoveState = _gameState.value
        val captured = GameEngine.findCapturedPawns(
            moverColor = pawn.color,
            targetProgress = targetProgress,
            allPawns = afterMoveState.pawns,
            rules = afterMoveState.rules
        )

        var newBanner: EventBanner? = null
        var capturePoint: com.example.game.BoardPoint? = null
        val updatedStats = afterMoveState.matchStats.toMutableMap()

        val pawnsAfterCapture = if (captured.isNotEmpty()) {
            val capturedKeys = captured.map { it.color to it.id }.toSet()
            val victimColor = captured.first().color
            val victimName = afterMoveState.players.firstOrNull { it.color == victimColor }?.name
                ?: victimColor.defaultName
            capturePoint = BoardGeometry.getPawnBoardPoint(captured.first())
            // Capture sound is sequenced by AutoBoardReactions (NTE 156).

            val prev = updatedStats[mover.color] ?: com.example.game.PlayerMatchStats()
            updatedStats[mover.color] = prev.copy(captures = prev.captures + captured.size)

            if (mover.control == PlayerControl.HUMAN) {
                viewModelScope.launch { repository.recordCapture(captured.size) }
            }

            newBanner = EventBanner(
                id = System.nanoTime(),
                message = GameEngine.buildCaptureMessage(mover.name, victimName, targetProgress + dice),
                accentColor = mover.color,
                isCapture = true
            )

            afterMoveState.pawns.map {
                if ((it.color to it.id) in capturedKeys) it.copy(progress = -1) else it
            }
        } else {
            afterMoveState.pawns
        }

        val reachedGoal = targetProgress == GameEngine.GOAL_PROGRESS
        if (reachedGoal) {
            soundManager.playGoalReached()
            if (newBanner == null) {
                newBanner = EventBanner(
                    id = System.nanoTime(),
                    message = "${mover.name} colocou um peão na meta!",
                    accentColor = mover.color
                )
            }
        }

        // Check if mover finished all 4 pawns
        val moverFinishedAll = pawnsAfterCapture.count { it.color == mover.color && it.isFinished } == 4
        val updatedFinished = if (moverFinishedAll && mover.color !in afterMoveState.finishedOrder) {
            afterMoveState.finishedOrder + mover.color
        } else {
            afterMoveState.finishedOrder
        }

        if (moverFinishedAll) {
            val rank = updatedFinished.size
            val prev = updatedStats[mover.color] ?: com.example.game.PlayerMatchStats()
            updatedStats[mover.color] = prev.copy(finishRank = rank)
            soundManager.playVictory()

            val humanWon = mover.control == PlayerControl.HUMAN && rank == 1
            viewModelScope.launch { repository.recordMatchCompleted(humanWon) }

            _gameState.update {
                it.copy(
                    pawns = pawnsAfterCapture,
                    matchStats = updatedStats,
                    finishedOrder = updatedFinished,
                    remainingDieIndices = emptyList(),
                    pendingBonusTurn = false,
                    pendingBonusSteps = emptyList(),
                    lastCaptureTarget = capturePoint,
                    phase = TurnPhase.GAME_OVER,
                    eventBanner = EventBanner(
                        id = System.nanoTime(),
                        message = "${mover.name} venceu o Não te errites!",
                        accentColor = mover.color
                    )
                )
            }
            return
        }

        val newlyEarnedBonuses = buildList {
            if (captured.isNotEmpty() && afterMoveState.rules.bonusOnCapture) {
                add(GameEngine.CAPTURE_BONUS_STEPS)
            }
            if (reachedGoal) {
                add(GameEngine.GOAL_BONUS_STEPS)
            }
        }
        val remainingBonuses = if (activeBonus != null) {
            afterMoveState.pendingBonusSteps.drop(1)
        } else {
            afterMoveState.pendingBonusSteps
        }
        var nextBonusQueue = newlyEarnedBonuses + remainingBonuses
        val nextRemaining = if (activeBonus != null) {
            afterMoveState.remainingDieIndices
        } else {
            afterMoveState.remainingDieIndices.filter { it != usedDieIndex }
        }

        var skippedBonusMsg: String? = null
        while (nextBonusQueue.isNotEmpty()) {
            val candidate = nextBonusQueue.first()
            val candidateMovable = GameEngine.getMovablePawns(
                pawnsAfterCapture,
                mover.color,
                candidate,
                afterMoveState.rules
            )
            if (candidateMovable.isNotEmpty()) break
            nextBonusQueue = nextBonusQueue.drop(1)
            skippedBonusMsg = "${mover.name} sem peão livre para avançar +$candidate casas."
        }

        if (nextBonusQueue.isNotEmpty()) {
            val nextBonus = nextBonusQueue.first()
            val bonusMovable = GameEngine.getMovablePawns(
                pawnsAfterCapture,
                mover.color,
                nextBonus,
                afterMoveState.rules
            )
            val bonusPrompt = when {
                captured.isNotEmpty() && nextBonus == GameEngine.CAPTURE_BONUS_STEPS ->
                    "${newBanner?.message.orEmpty()} Escolhe um peão para andar +20!"
                reachedGoal && nextBonus == GameEngine.GOAL_BONUS_STEPS ->
                    "${mover.name} entrou no centro! Escolhe um peão para andar +10!"
                else ->
                    "Bónus +$nextBonus casas! ${mover.name}, escolhe um peão!"
            }
            _gameState.update {
                it.copy(
                    pawns = pawnsAfterCapture,
                    matchStats = updatedStats,
                    finishedOrder = updatedFinished,
                    remainingDieIndices = nextRemaining,
                    pendingBonusSteps = nextBonusQueue,
                    movablePawnKeys = bonusMovable.map { p -> p.color to p.id }.toSet(),
                    lastCaptureTarget = capturePoint,
                    eventBanner = EventBanner(
                        id = System.nanoTime(),
                        message = bonusPrompt,
                        accentColor = mover.color,
                        isCapture = captured.isNotEmpty()
                    ),
                    phase = TurnPhase.SELECTING_PAWN
                )
            }
            if (mover.control == PlayerControl.BOT) {
                delay(380)
                val botChoice = GameEngine.chooseBestBotPawn(_gameState.value) ?: bonusMovable.first()
                executeMoveInternal(botChoice)
            }
            return
        }

        val resolvedBanner = newBanner ?: skippedBonusMsg?.let {
            EventBanner(id = System.nanoTime(), message = it, accentColor = mover.color)
        }
        val bonusExtraRoll = afterMoveState.pendingBonusTurn
        val nextPlayableIdx = GameEngine.choosePlayableDieIndex(
            pawns = pawnsAfterCapture,
            color = mover.color,
            dice1 = afterMoveState.diceValue,
            dice2 = afterMoveState.diceValue2,
            remainingDieIndices = nextRemaining,
            preferredIndex = nextRemaining.firstOrNull() ?: 0,
            rules = afterMoveState.rules
        )

        if (nextPlayableIdx != null) {
            val nextDieVal = if (nextPlayableIdx == 1) afterMoveState.diceValue2 else afterMoveState.diceValue
            val nextMovable = GameEngine.getMovablePawns(pawnsAfterCapture, mover.color, nextDieVal, afterMoveState.rules)
            _gameState.update {
                it.copy(
                    pawns = pawnsAfterCapture,
                    matchStats = updatedStats,
                    finishedOrder = updatedFinished,
                    remainingDieIndices = nextRemaining,
                    selectedDieIndex = nextPlayableIdx,
                    pendingBonusTurn = bonusExtraRoll,
                    pendingBonusSteps = emptyList(),
                    movablePawnKeys = nextMovable.map { p -> p.color to p.id }.toSet(),
                    lastCaptureTarget = capturePoint,
                    eventBanner = resolvedBanner ?: it.eventBanner,
                    phase = TurnPhase.SELECTING_PAWN
                )
            }

            if (executeAutomaticMoveIfNeeded()) return
            if (mover.control == PlayerControl.BOT) {
                delay(380)
                val botChoice = GameEngine.chooseBestBotPawn(_gameState.value) ?: nextMovable.first()
                executeMoveInternal(botChoice)
            }
            return
        }

        if (bonusExtraRoll) {
            val bonusBanner = resolvedBanner ?: EventBanner(
                id = System.nanoTime(),
                message = "${mover.name} ganhou jogada extra!",
                accentColor = mover.color
            )
            _gameState.update {
                it.copy(
                    pawns = pawnsAfterCapture,
                    matchStats = updatedStats,
                    finishedOrder = updatedFinished,
                    remainingDieIndices = emptyList(),
                    selectedDieIndex = 0,
                    pendingBonusTurn = false,
                    pendingBonusSteps = emptyList(),
                    lastCaptureTarget = capturePoint,
                    eventBanner = bonusBanner,
                    phase = TurnPhase.WAITING_FOR_ROLL
                )
            }
            scheduleBotTurnIfNeeded()
        } else {
            _gameState.update {
                it.copy(
                    pawns = pawnsAfterCapture,
                    matchStats = updatedStats,
                    finishedOrder = updatedFinished,
                    remainingDieIndices = emptyList(),
                    selectedDieIndex = 0,
                    pendingBonusTurn = false,
                    pendingBonusSteps = emptyList(),
                    lastCaptureTarget = capturePoint,
                    eventBanner = resolvedBanner ?: it.eventBanner
                )
            }
            advanceTurn()
        }
    }

    private fun advanceTurn() {
        _gameState.update { state ->
            val nextIdx = GameEngine.nextActiveTurnIndex(state)
            state.copy(
                currentTurnIndex = nextIdx,
                consecutiveSixes = 0,
                remainingDieIndices = emptyList(),
                selectedDieIndex = 0,
                pendingBonusTurn = false,
                pendingBonusSteps = emptyList(),
                movablePawnKeys = emptySet(),
                phase = TurnPhase.WAITING_FOR_ROLL
            )
        }
        scheduleBotTurnIfNeeded()
    }

    override fun onCleared() {
        soundManager.release()
        super.onCleared()
    }
}

enum class LobbyPreset {
    SOLO_VS_BOTS,
    DUEL_1V1,
    FOUR_FRIENDS
}
