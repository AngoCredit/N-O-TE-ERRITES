package com.example.game

object GameEngine {

    const val GOAL_PROGRESS = 85
    const val CAPTURE_BONUS_STEPS = 20
    const val GOAL_BONUS_STEPS = 10

    private val captureTaunts = listOf(
        "Eish! %s comeu %s! Não te errites!",
        "Diretinho para a base, %s! Calma, respira!",
        "Toma lá! %s mandou %s descansar na base!",
        "Ai meu Deus! %s apanhou %s desprevenido!",
        "Sem piedade! %s limpou %s do mapa!"
    )

    fun createNewMatch(players: List<PlayerConfig>, rules: GameRules): GameState {
        val active = players.filter { it.control != PlayerControl.OFF }
        val pawns = active.flatMap { config ->
            (0 until 4).map { id -> Pawn(id = id, color = config.color, progress = -1) }
        }
        val stats = active.associate { it.color to PlayerMatchStats() }
        return GameState(
            players = players,
            rules = rules,
            pawns = pawns,
            currentTurnIndex = 0,
            phase = TurnPhase.WAITING_FOR_ROLL,
            diceValue = 6,
            diceValue2 = 6,
            remainingDieIndices = emptyList(),
            selectedDieIndex = 0,
            pendingBonusTurn = false,
            consecutiveSixes = 0,
            movablePawnKeys = emptySet(),
            matchStats = stats,
            finishedOrder = emptyList(),
            eventBanner = EventBanner(
                id = System.currentTimeMillis(),
                message = "Que comece a partida com 2 dados! Boa sorte!",
                accentColor = active.first().color
            )
        )
    }

    // NTE_RULES_150: F and FICHA have a two-piece total capacity.
    fun canLandOnProtectedCell(pawn: Pawn, targetProgress: Int, allPawns: List<Pawn>): Boolean {
        val global = BoardGeometry.toGlobalTrackIndex(pawn.color, targetProgress) ?: return true
        if (global !in BoardGeometry.SAFE_TRACK_INDICES) return true
        return allPawns.count { other ->
            (other.color != pawn.color || other.id != pawn.id) &&
                BoardGeometry.toGlobalTrackIndex(other.color, other.progress) == global
        } < 2
    }

    // A third consecutive double forfeits the turn. Only exactly three pawns in base
    // trigger the new penalty; a completed pawn is never sent back.
    fun thirdDoublePenaltyPawn(pawns: List<Pawn>, color: PlayerColor): Pawn? {
        val mine = pawns.filter { it.color == color }
        if (mine.size != 4 || mine.count { it.isInBase } != 3) return null
        return mine.filter { !it.isInBase && !it.isFinished }
            .sortedWith(compareByDescending<Pawn> { it.progress }.thenBy { it.id }).firstOrNull()
    }

    fun applyThirdDoublePenalty(pawns: List<Pawn>, color: PlayerColor): List<Pawn> {
        val lost = thirdDoublePenaltyPawn(pawns, color) ?: return pawns
        return pawns.map { if (it.color == lost.color && it.id == lost.id) it.copy(progress = -1) else it }
    }

    data class MoveChoice(val dieIndex: Int?, val steps: Int)

    fun legalChoicesForPawn(state: GameState, pawn: Pawn): List<MoveChoice> {
        if (state.phase != TurnPhase.SELECTING_PAWN || pawn.color != state.currentPlayer.color ||
            pawn !in state.pawns) return emptyList()
        val bonus = state.activeBonusStep
        if (bonus != null) {
            return if (canPawnMove(pawn, bonus, state.rules, state.pawns)) listOf(MoveChoice(null, bonus))
                else emptyList()
        }
        return state.remainingDieIndices.distinct().filter { it in 0..1 }.mapNotNull { idx ->
            val steps = if (idx == 1) state.diceValue2 else state.diceValue
            if (canPawnMove(pawn, steps, state.rules, state.pawns)) MoveChoice(idx, steps) else null
        }
    }

    // NTE_RULES_158: use the same legal-move validator for manual and automatic turns.
    data class AutomaticMove(val pawn: Pawn, val dieIndex: Int, val opensBlockade: Boolean = false)

    fun automaticMove(state: GameState): AutomaticMove? {
        if (state.phase != TurnPhase.SELECTING_PAWN || state.activeBonusStep != null ||
            state.activePlayers.isEmpty()) return null
        val mine = state.pawns.filter { it.color == state.currentPlayer.color }
        val remaining = state.remainingDieIndices.distinct().filter { it in 0..1 }
        if (remaining.isEmpty() || (state.diceValue == state.diceValue2 && state.consecutiveSixes >= 3)) return null

        // Open one existing two-piece barrier with the first die of a double.
        // Never cross an opposing barrier or bypass the two-piece protected-cell limit.
        if (state.diceValue == state.diceValue2 && remaining.size == 2 &&
            state.consecutiveSixes < 3) {
            val barrierMembers = mine.filter { it.progress in 0..75 }
                .groupBy { it.progress }.values.filter { it.size == 2 }.flatten()
                .sortedWith(compareByDescending<Pawn> { it.progress }.thenBy { it.id })
            for (pawn in barrierMembers) {
                val choices = legalChoicesForPawn(state, pawn)
                val choice = choices.firstOrNull { it.dieIndex == state.selectedDieIndex }
                    ?: choices.firstOrNull()
                val index = choice?.dieIndex
                if (index != null) return AutomaticMove(pawn, index, opensBlockade = true)
            }
        }

        // If a second pawn can legally enter, keep the player's choice (even with one on track).
        val only = mine.filter { !it.isInBase && !it.isFinished }.singleOrNull() ?: return null
        if (mine.any { it.isInBase && legalChoicesForPawn(state, it).isNotEmpty() }) return null
        val choices = legalChoicesForPawn(state, only)
        if (choices.isEmpty()) return null

        // Prefer an order in which the other die is still playable; break ties by
        // the selected die. Both dice are consumed separately by the normal engine.
        fun otherDiePlayable(choice: MoveChoice): Boolean {
            val index = choice.dieIndex ?: return false
            val other = remaining.firstOrNull { it != index } ?: return false
            val target = computeTargetProgress(only.progress, choice.steps)
            val moved = only.copy(progress = target)
            val movedPawns = state.pawns.map { if (it == only) moved else it }
            val captures = findCapturedPawns(only.color, target, movedPawns, state.rules).toSet()
            val after = movedPawns.map { if (it in captures) it.copy(progress = -1) else it }
            val steps = if (other == 1) state.diceValue2 else state.diceValue
            return getMovablePawns(after, only.color, steps, state.rules).isNotEmpty()
        }
        val choice = choices.sortedWith(compareByDescending<MoveChoice> { otherDiePlayable(it) }
            .thenByDescending { it.dieIndex == state.selectedDieIndex }
            .thenBy { it.dieIndex ?: 0 }).first()
        return AutomaticMove(only, requireNotNull(choice.dieIndex))
    }

    fun canPawnMove(
        pawn: Pawn,
        dice: Int,
        rules: GameRules,
        allPawns: List<Pawn> = emptyList()
    ): Boolean {
        if (pawn.isFinished || dice <= 0) return false
        if (pawn.isInBase) {
            val canExit = dice == 6 || (!rules.exitOnlyOnSix && dice == 1)
            if (!canExit || !canLandOnProtectedCell(pawn, 0, allPawns)) return false
            if (allPawns.isNotEmpty()) {
                val startGlobal = BoardGeometry.toGlobalTrackIndex(pawn.color, 0)
                if (startGlobal != null &&
                    BoardGeometry.isTrackSquareBlockedForMover(startGlobal, pawn.color, allPawns)
                ) {
                    return false
                }
            }
            return true
        }
        val target = pawn.progress + dice
        if (target > GOAL_PROGRESS || !canLandOnProtectedCell(pawn, target, allPawns)) return false

        if (allPawns.isNotEmpty() && pawn.progress < 75) {
            val maxTrackStep = minOf(target, 75)
            for (step in (pawn.progress + 1)..maxTrackStep) {
                val globalIdx = BoardGeometry.toGlobalTrackIndex(pawn.color, step) ?: continue
                if (BoardGeometry.isTrackSquareBlockedForMover(globalIdx, pawn.color, allPawns)) {
                    return false
                }
            }
        }
        return true
    }

    fun computeTargetProgress(currentProgress: Int, dice: Int): Int {
        return if (currentProgress < 0) 0 else currentProgress + dice
    }

    fun getMovablePawns(pawns: List<Pawn>, color: PlayerColor, dice: Int, rules: GameRules): List<Pawn> {
        return pawns.filter { it.color == color && canPawnMove(it, dice, rules, pawns) }
    }

    fun choosePlayableDieIndex(
        pawns: List<Pawn>,
        color: PlayerColor,
        dice1: Int,
        dice2: Int,
        remainingDieIndices: List<Int>,
        preferredIndex: Int,
        rules: GameRules
    ): Int? {
        if (remainingDieIndices.isEmpty()) return null
        val ordered = buildList {
            if (preferredIndex in remainingDieIndices) add(preferredIndex)
            remainingDieIndices.forEach { idx ->
                if (idx != preferredIndex) add(idx)
            }
        }
        return ordered.firstOrNull { idx ->
            val value = if (idx == 1) dice2 else dice1
            getMovablePawns(pawns, color, value, rules).isNotEmpty()
        }
    }

    fun findCapturedPawns(
        moverColor: PlayerColor,
        targetProgress: Int,
        allPawns: List<Pawn>,
        rules: GameRules
    ): List<Pawn> {
        val globalIndex = BoardGeometry.toGlobalTrackIndex(moverColor, targetProgress) ?: return emptyList()
        if (BoardGeometry.isSafeGlobalTrackIndex(globalIndex, rules.safeStarsEnabled)) {
            return emptyList()
        }
        return allPawns.filter { other ->
            other.color != moverColor &&
                other.progress in 0..75 &&
                BoardGeometry.toGlobalTrackIndex(other.color, other.progress) == globalIndex
        }
    }

    fun buildCaptureMessage(attackerName: String, victimName: String, seed: Int): String {
        val template = captureTaunts[kotlin.math.abs(seed) % captureTaunts.size]
        return template.format(attackerName, victimName)
    }

    fun nextActiveTurnIndex(state: GameState): Int {
        val active = state.activePlayers
        if (active.isEmpty()) return 0
        var next = (state.currentTurnIndex + 1) % active.size
        var attempts = 0
        while (active[next].color in state.finishedOrder && attempts < active.size) {
            next = (next + 1) % active.size
            attempts++
        }
        return next
    }

    fun chooseBestBotPawn(state: GameState): Pawn? {
        val mover = state.currentPlayer
        val stepCount = state.activeStepCount
        val movable = getMovablePawns(state.pawns, mover.color, stepCount, state.rules)
        if (movable.isEmpty()) return null
        if (movable.size == 1) return movable.first()
        return movable.maxByOrNull { pawn -> scoreMove(pawn, stepCount, state) }
    }

    fun chooseBestBotMove(state: GameState): Pair<Int, Pawn>? {
        automaticMove(state)?.let { return it.dieIndex to it.pawn }
        val bonusStep = state.activeBonusStep
        if (bonusStep != null) {
            val pawn = chooseBestBotPawn(state) ?: return null
            return state.selectedDieIndex to pawn
        }
        val mover = state.currentPlayer
        val candidateIndices = state.remainingDieIndices.ifEmpty { listOf(state.selectedDieIndex) }
        var best: Triple<Int, Pawn, Int>? = null
        for (dieIdx in candidateIndices) {
            val dieVal = if (dieIdx == 1) state.diceValue2 else state.diceValue
            val movable = getMovablePawns(state.pawns, mover.color, dieVal, state.rules)
            for (pawn in movable) {
                val score = scoreMove(pawn, dieVal, state)
                if (best == null || score > best.third) {
                    best = Triple(dieIdx, pawn, score)
                }
            }
        }
        return best?.let { it.first to it.second }
    }

    private fun scoreMove(pawn: Pawn, dice: Int, state: GameState): Int {
        val rules = state.rules
        val target = computeTargetProgress(pawn.progress, dice)
        var score = 0

        val captures = findCapturedPawns(pawn.color, target, state.pawns, rules)
        if (captures.isNotEmpty()) {
            score += 1100 + captures.maxOf { it.progress } * 8
        }
        if (target == GOAL_PROGRESS) {
            score += 950
        }
        if (pawn.progress <= 75 && target in 76..84) {
            score += 550
        }
        if (pawn.isInBase) {
            score += 480
        }
        val targetGlobal = BoardGeometry.toGlobalTrackIndex(pawn.color, target)
        if (targetGlobal != null) {
            val ownCountAtTarget = state.pawns.count { other ->
                other.color == pawn.color && other.id != pawn.id && other.progress in 0..75 &&
                    BoardGeometry.toGlobalTrackIndex(other.color, other.progress) == targetGlobal
            }
            if (ownCountAtTarget == 1) {
                // Forming a 2-pawn blockade on any outer square
                score += 260
            }
            if (BoardGeometry.isSafeGlobalTrackIndex(targetGlobal, rules.safeStarsEnabled)) {
                score += 320
            }
        }
        val currentGlobal = BoardGeometry.toGlobalTrackIndex(pawn.color, pawn.progress)
        if (currentGlobal != null && !BoardGeometry.isSafeGlobalTrackIndex(currentGlobal, rules.safeStarsEnabled)) {
            if (hasThreatBehind(pawn.color, currentGlobal, state.pawns)) {
                score += 240
            }
        } else if (currentGlobal != null) {
            if (targetGlobal != null && !BoardGeometry.isSafeGlobalTrackIndex(targetGlobal, rules.safeStarsEnabled)) {
                if (hasThreatBehind(pawn.color, targetGlobal, state.pawns)) {
                    score -= 140
                }
            }
        }

        score += target * 3
        return score
    }

    private fun hasThreatBehind(myColor: PlayerColor, globalIndex: Int, pawns: List<Pawn>): Boolean {
        return pawns.any { other ->
            if (other.color == myColor || other.progress !in 0..75) return@any false
            val otherGlobal = BoardGeometry.toGlobalTrackIndex(other.color, other.progress) ?: return@any false
            val dist = (globalIndex - otherGlobal + 80) % 80
            dist in 1..6
        }
    }

    fun isFinalStretchTensionActive(state: GameState): Boolean {
        if (state.phase == TurnPhase.GAME_OVER) return false
        return state.activePlayers.any { player ->
            val mine = state.pawns.filter { it.color == player.color }
            val insideCount = mine.count { it.progress >= 76 }
            val lastAtDoorOrInside = mine.any { it.progress in 70..84 }
            insideCount >= 3 && lastAtDoorOrInside
        }
    }
}
