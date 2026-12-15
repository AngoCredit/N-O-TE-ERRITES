package com.example.game

enum class PlayerControl {
    HUMAN,
    BOT,
    OFF
}

data class PlayerConfig(
    val color: PlayerColor,
    val name: String,
    val control: PlayerControl,
    val uid: String = ""
)

data class GameRules(
    val exitOnlyOnSix: Boolean = true,
    val bonusOnCapture: Boolean = true,
    val safeStarsEnabled: Boolean = true,
    val diceCupMode: Boolean = true
)

data class Pawn(
    val id: Int,
    val color: PlayerColor,
    val progress: Int = -1 // -1 = base, 0..75 = outer track, 76..84 = I..IX, 85 = center goal
) {
    val isInBase: Boolean get() = progress < 0
    val isFinished: Boolean get() = progress >= 85
}

enum class TurnPhase {
    WAITING_FOR_ROLL,
    ROLLING_DICE,
    SELECTING_PAWN,
    ANIMATING_MOVE,
    GAME_OVER
}

data class EventBanner(
    val id: Long,
    val message: String,
    val accentColor: PlayerColor,
    val isCapture: Boolean = false
)

data class PlayerMatchStats(
    val captures: Int = 0,
    val sixesRolled: Int = 0,
    val finishRank: Int? = null
)

data class GameState(
    val players: List<PlayerConfig> = defaultPlayers(),
    val rules: GameRules = GameRules(),
    val pawns: List<Pawn> = emptyList(),
    val currentTurnIndex: Int = 0,
    val phase: TurnPhase = TurnPhase.WAITING_FOR_ROLL,
    val diceValue: Int = 6,
    val diceValue2: Int = 6,
    val remainingDieIndices: List<Int> = emptyList(),
    val selectedDieIndex: Int = 0,
    val pendingBonusTurn: Boolean = false,
    val pendingBonusSteps: List<Int> = emptyList(),
    val consecutiveSixes: Int = 0,
    val movablePawnKeys: Set<Pair<PlayerColor, Int>> = emptySet(),
    val matchStats: Map<PlayerColor, PlayerMatchStats> = emptyMap(),
    val finishedOrder: List<PlayerColor> = emptyList(),
    val eventBanner: EventBanner? = null,
    val lastCaptureTarget: BoardPoint? = null
) {
    val activePlayers: List<PlayerConfig>
        get() = players.filter { it.control != PlayerControl.OFF }

    val currentPlayer: PlayerConfig
        get() = activePlayers.getOrElse(currentTurnIndex) { activePlayers.first() }

    val activeDice: Int
        get() = if (selectedDieIndex == 1) diceValue2 else diceValue

    val activeBonusStep: Int?
        get() = pendingBonusSteps.firstOrNull()

    val activeStepCount: Int
        get() = activeBonusStep ?: activeDice

    companion object {
        fun defaultPlayers(humanName: String = "Tu", humanUid: String = ""): List<PlayerConfig> = listOf(
            PlayerConfig(PlayerColor.RED, humanName, PlayerControl.HUMAN, humanUid),
            PlayerConfig(PlayerColor.PURPLE, "Bot Roxo", PlayerControl.BOT),
            PlayerConfig(PlayerColor.GREEN, "Bot Verde", PlayerControl.BOT),
            PlayerConfig(PlayerColor.BLUE, "Bot Azul", PlayerControl.BOT)
        )
    }
}
