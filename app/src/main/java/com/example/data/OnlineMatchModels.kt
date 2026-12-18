package com.example.data

import androidx.annotation.Keep
import com.example.game.GameEngine
import com.example.game.GameRules
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Jogador",
    val photoUrl: String? = null,
    val provider: String? = null,
    val chips: Long = 1000L,
    val lastDailyBonusAt: Timestamp? = null,
    val lastRewardMatchId: String? = null,
    val lastRefundMatchId: String? = null,
    val wins: Long = 0L,
    val matchesPlayed: Long = 0L,
    val captures: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlayerDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Jogador",
    val displayNameLower: String = "jogador",
    val friendCode: String = "",
    val photoUrl: String? = null,
    val chips: Long = 1000L,
    val wins: Long = 0L,
    val matchesPlayed: Long = 0L,
    val onlineNow: Boolean = false,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val userIds: List<String> = emptyList(),
    val requesterUid: String = "",
    val requesterName: String = "Jogador",
    val recipientUid: String = "",
    val recipientName: String = "Jogador",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun otherUserId(myUid: String): String =
        if (requesterUid == myUid) recipientUid else requesterUid

    fun otherUserName(myUid: String): String =
        if (requesterUid == myUid) recipientName else requesterName
}

@Keep
@IgnoreExtraProperties
data class GameInvite(
    @DocumentId val id: String = "",
    val matchId: String = "",
    val inviteCode: String = "",
    val fromUid: String = "",
    val fromName: String = "Jogador",
    val toUid: String = "",
    val toName: String = "Jogador",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "Jogador",
    val senderColor: String = PlayerColor.RED.name,
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomVoiceClip(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "Jogador",
    val audioBase64: String = "",
    val durationMs: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomEmojiReaction(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "Jogador",
    val senderColor: String = PlayerColor.RED.name,
    val emojiId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OnlineSlot(
    val color: String = PlayerColor.RED.name,
    val uid: String = "",
    val name: String = "Vago",
    val control: String = PlayerControl.OFF.name
) {
    fun toPlayerConfig(): PlayerConfig {
        val parsedColor = PlayerColor.entries.firstOrNull { it.name == color } ?: PlayerColor.RED
        val parsedControl = PlayerControl.entries.firstOrNull { it.name == control } ?: PlayerControl.OFF
        return PlayerConfig(
            color = parsedColor,
            name = name,
            control = parsedControl,
            uid = uid
        )
    }

    fun toMap(): Map<String, Any> = mapOf(
        "color" to color,
        "uid" to uid,
        "name" to name,
        "control" to control
    )
}

@Keep
@IgnoreExtraProperties
data class OnlineMatch(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val inviteCode: String = "",
    val publicRoom: Boolean = true,
    val status: String = "WAITING",
    val stakeChips: Long = 0L,
    val potChips: Long = 0L,
    val stakePaidUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val slots: List<Map<String, Any>> = emptyList(),
    val rules: Map<String, Any> = emptyMap(),
    val currentTurnIndex: Long = 0L,
    val phase: String = TurnPhase.WAITING_FOR_ROLL.name,
    val diceValue: Long = 6L,
    val diceValue2: Long = 6L,
    val remainingDieIndices: List<Long> = emptyList(),
    val selectedDieIndex: Long = 0L,
    val pendingBonusTurn: Boolean = false,
    val pendingBonusSteps: List<Long> = emptyList(),
    val consecutiveSixes: Long = 0L,
    val pawns: List<Long> = List(16) { -1L },
    val finishedColors: List<String> = emptyList(),
    val winnerUid: String? = null,
    val rematchMatchId: String? = null,
    val duelReadyUids: List<String> = emptyList(),
    val duelEndReason: String? = null,
    val bannerMessage: String = "",
    val bannerColor: String = PlayerColor.RED.name,
    val bannerIsCapture: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSlots(): List<PlayerConfig> {
        val orderedColors = PlayerColor.entries
        return orderedColors.mapIndexed { idx, defaultColor ->
            val raw = slots.getOrNull(idx)
            if (raw == null) {
                PlayerConfig(defaultColor, "Vago", PlayerControl.OFF)
            } else {
                val c = PlayerColor.entries.firstOrNull { it.name == (raw["color"] as? String) } ?: defaultColor
                val ctrl = PlayerControl.entries.firstOrNull { it.name == (raw["control"] as? String) } ?: PlayerControl.OFF
                val n = (raw["name"] as? String)?.ifBlank { c.defaultName } ?: c.defaultName
                val u = (raw["uid"] as? String) ?: ""
                PlayerConfig(color = c, name = n, control = ctrl, uid = u)
            }
        }
    }

    fun parsedRules(): GameRules = GameRules(
        exitOnlyOnSix = (rules["exitOnlyOnSix"] as? Boolean) ?: true,
        bonusOnCapture = (rules["bonusOnCapture"] as? Boolean) ?: true,
        safeStarsEnabled = (rules["safeStarsEnabled"] as? Boolean) ?: true,
        diceCupMode = (rules["diceCupMode"] as? Boolean) ?: true
    )

    fun toGameState(): GameState {
        val playerConfigs = parsedSlots()
        val activeColors = playerConfigs.filter { it.control != PlayerControl.OFF }.map { it.color }.toSet()
        val parsedPawns = mutableListOf<Pawn>()
        PlayerColor.entries.forEachIndexed { cIdx, color ->
            if (color in activeColors) {
                for (pId in 0 until 4) {
                    val flatIdx = cIdx * 4 + pId
                    val prog = (pawns.getOrNull(flatIdx) as? Number)?.toInt() ?: -1
                    parsedPawns.add(Pawn(id = pId, color = color, progress = prog))
                }
            }
        }
        val parsedTurnPhase = TurnPhase.entries.firstOrNull { it.name == phase } ?: TurnPhase.WAITING_FOR_ROLL
        val parsedBannerColor = PlayerColor.entries.firstOrNull { it.name == bannerColor } ?: PlayerColor.RED
        val parsedFinished = finishedColors.mapNotNull { raw ->
            PlayerColor.entries.firstOrNull { it.name == raw }
        }
        val parsedRules = parsedRules()
        val active = playerConfigs.filter { it.control != PlayerControl.OFF }
        val safeTurnIdx = currentTurnIndex.toInt().coerceIn(0, (active.size - 1).coerceAtLeast(0))
        val currentMover = active.getOrNull(safeTurnIdx)
        val d1 = diceValue.toInt().coerceIn(1, 6)
        val d2 = diceValue2.toInt().coerceIn(1, 6)
        val safeRemaining = remainingDieIndices.mapNotNull {
            val v = it.toInt()
            if (v in 0..1) v else null
        }.distinct()
        val safeSelected = selectedDieIndex.toInt().coerceIn(0, 1)
        val parsedBonusSteps = pendingBonusSteps.mapNotNull {
            val v = it.toInt()
            if (v == GameEngine.CAPTURE_BONUS_STEPS || v == GameEngine.GOAL_BONUS_STEPS) v else null
        }
        val activeDieVal = if (safeSelected == 1) d2 else d1
        val activeStep = parsedBonusSteps.firstOrNull() ?: activeDieVal
        val movable = if (parsedTurnPhase == TurnPhase.SELECTING_PAWN && currentMover != null) {
            GameEngine.getMovablePawns(parsedPawns, currentMover.color, activeStep, parsedRules)
                .map { it.color to it.id }
                .toSet()
        } else {
            emptySet()
        }

        return GameState(
            players = playerConfigs,
            rules = parsedRules,
            pawns = parsedPawns,
            currentTurnIndex = safeTurnIdx,
            phase = if (status == "FINISHED") TurnPhase.GAME_OVER else parsedTurnPhase,
            diceValue = d1,
            diceValue2 = d2,
            remainingDieIndices = safeRemaining,
            selectedDieIndex = safeSelected,
            pendingBonusTurn = pendingBonusTurn,
            pendingBonusSteps = parsedBonusSteps,
            consecutiveSixes = consecutiveSixes.toInt().coerceIn(0, 3),
            movablePawnKeys = movable,
            finishedOrder = parsedFinished,
            eventBanner = if (bannerMessage.isNotBlank()) {
                com.example.game.EventBanner(
                    id = updatedAt?.nanoseconds?.toLong() ?: 1L,
                    message = bannerMessage,
                    accentColor = parsedBannerColor,
                    isCapture = bannerIsCapture
                )
            } else null
        )
    }

    companion object {
        fun encodePawns(pawns: List<Pawn>): List<Int> {
            val result = MutableList(16) { -1 }
            PlayerColor.entries.forEachIndexed { cIdx, color ->
                for (pId in 0 until 4) {
                    val found = pawns.firstOrNull { it.color == color && it.id == pId }
                    result[cIdx * 4 + pId] = found?.progress ?: -1
                }
            }
            return result
        }
    }
}
