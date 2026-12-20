package com.example.challenge

import android.os.SystemClock
import com.example.game.GameEngine
import com.example.game.GameState
import com.example.game.Pawn
import com.example.game.PlayerColor
import com.example.game.PlayerConfig
import com.example.game.PlayerControl
import com.example.game.TurnPhase
import com.example.ui.components.BoardReaction
import com.example.ui.components.ReactionKind
import com.example.ui.components.ReactionBatch
import com.example.ui.components.ReactionTimeline
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val ENDPOINT = "https://bytekwanzagame1admin.vercel.app/api/challenge"
const val CHALLENGE_PROTOCOL = 151

internal fun operationId(): String = UUID.randomUUID().toString().replace("-", "")
internal fun requestBody(op: String): JSONObject = JSONObject().put("op",op).put("protocol",CHALLENGE_PROTOCOL)
private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONArray.ints(): List<Int> = (0 until length()).map { getInt(it) }

internal data class ChallengePlayer(
    val color: PlayerColor, val name: String, val you: Boolean, val points: Int, val finished: Int
)
internal data class ChallengeRoom(
    val code: String, val revision: Long, val status: String, val phase: String, val capacity: Int,
    val host: Boolean, val players: List<ChallengePlayer>, val pawns: List<Pawn>, val turnColor: PlayerColor,
    val dice: List<Int>, val remaining: List<Int>, val bonus: Int, val choices: Map<Pair<PlayerColor, Int>, List<GameEngine.MoveChoice>>,
    val yourTurn: Boolean, val canReroll: Boolean, val canPass: Boolean, val shieldPawnIds: List<Int>,
    val shields: Map<Pair<PlayerColor, Int>, Int>, val diamonds: Int, val hats: Int, val rerollCost: Int,
    val remainingMs: Long, val receivedAt: Long, val event: String, val winner: String?, val draw: Boolean,
    val reactionTimeline: ReactionTimeline? = null
) {
    val mine: ChallengePlayer get() = players.single { it.you }
    fun timeLeft(): Long = (remainingMs - (SystemClock.elapsedRealtime() - receivedAt)).coerceAtLeast(0)
    fun state(): GameState = GameState(
        players = players.map { PlayerConfig(it.color,it.name,PlayerControl.HUMAN) },
        pawns = pawns,
        currentTurnIndex = players.indexOfFirst { it.color == turnColor }.coerceAtLeast(0),
        phase = when {
            status != "PLAYING" -> TurnPhase.GAME_OVER
            phase == "CHOOSE" -> TurnPhase.SELECTING_PAWN
            else -> TurnPhase.WAITING_FOR_ROLL
        },
        diceValue = dice.getOrElse(0) { 1 },
        diceValue2 = dice.getOrElse(1) { 1 },
        remainingDieIndices = remaining,
        pendingBonusSteps = if (bonus > 0) listOf(bonus) else emptyList()
    )
    companion object {
        fun parse(x: JSONObject): ChallengeRoom {
            require(x.getInt("protocol") == CHALLENGE_PROTOCOL)
            val players=x.getJSONArray("players").objects().map {
                ChallengePlayer(PlayerColor.valueOf(it.getString("color")),it.getString("name"),it.getBoolean("you"),it.getInt("points"),it.getInt("finished"))
            }
            require(players.count { it.you } == 1 && players.size in 1..4)
            val own=players.single { it.you }.color
            val choices=x.getJSONArray("choices").objects().groupBy { own to it.getInt("pawnId") }.mapValues { (_, entries) ->
                entries.map { GameEngine.MoveChoice(it.getInt("dieIndex").takeIf { d -> d >= 0 },it.getInt("steps")) }
            }
            return ChallengeRoom(
                x.getString("code"), x.getLong("revision"), x.getString("status"),x.getString("phase"),x.getInt("capacity"),
                x.getBoolean("host"),players,x.getJSONArray("pawns").objects().map {
                    Pawn(it.getInt("id"),PlayerColor.valueOf(it.getString("color")),it.getInt("progress"))
                },PlayerColor.valueOf(x.getString("turnColor")),x.getJSONArray("dice").ints(),x.getJSONArray("remaining").ints(),
                x.getInt("bonus"),choices,x.getBoolean("yourTurn"),x.getBoolean("canReroll"),x.getBoolean("canPass"),
                x.getJSONArray("shieldPawnIds").ints(),
                x.getJSONArray("shields").objects().associate { (PlayerColor.valueOf(it.getString("color")) to it.getInt("pawnId")) to it.getInt("remaining") },
                x.getInt("diamonds"),x.getInt("hats"),x.getInt("rerollCost"),x.getLong("remainingMs"),SystemClock.elapsedRealtime(),
                x.getString("event"),x.optString("winner").takeIf { !x.isNull("winner") && it.isNotBlank() },x.getBoolean("draw"), parseReactionTimeline(x, players.map { it.color }.toSet())
            )
        }
    }
}

// Optional display-only field. Malformed or old servers must not prevent playing.
private fun parseReactionTimeline(x: JSONObject, colors: Set<PlayerColor>): ReactionTimeline? {
    if (!x.has("reactionSeq")) return null
    return runCatching {
        val latest = x.getLong("reactionSeq")
        require(latest >= 0)
        val batches = x.getJSONArray("reactionBatches").objects().takeLast(8).map { b ->
            val seq = b.getLong("seq")
            require(seq in 1L..latest)
            ReactionBatch(seq, b.getJSONArray("reactions").objects().take(8).mapNotNull { item ->
                val color = PlayerColor.valueOf(item.getString("color"))
                val kind = ReactionKind.valueOf(item.getString("kind"))
                if (color in colors && kind != ReactionKind.THINK) BoardReaction(color, kind) else null
            })
        }
        ReactionTimeline(latest, batches.distinctBy { it.seq })
    }.getOrNull()
}

internal class ChallengeHttpException(val status: Int,message: String): IOException(message)

internal suspend fun challengeRequest(user: FirebaseUser, body: JSONObject): ChallengeRoom =
    ChallengeRoom.parse(challengeJsonRequest(user, body))

internal suspend fun challengeAvatars(user: FirebaseUser, code: String): Map<PlayerColor, String> {
    val data = challengeJsonRequest(user, requestBody("avatars").put("code", code), maxBytes = 270_000)
    require(data.getInt("protocol") == CHALLENGE_PROTOCOL)
    val photos = data.getJSONObject("avatars")
    return PlayerColor.entries.mapNotNull { color ->
        com.example.ui.components.safeAvatarPhoto(photos.optString(color.name))?.let { color to it }
    }.toMap()
}

private suspend fun challengeJsonRequest(user: FirebaseUser, body: JSONObject, maxBytes: Int = 65_536): JSONObject {
    val token=user.getIdToken(false).await().token ?: throw IOException("Sessão indisponível.")
    return withContext(Dispatchers.IO) {
        val conn=URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.requestMethod="POST"
            conn.instanceFollowRedirects=false
            conn.connectTimeout=8000;conn.readTimeout=9000
            conn.doOutput=true
            conn.setRequestProperty("Authorization","Bearer $token")
            conn.setRequestProperty("Content-Type","application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status=conn.responseCode
            val stream=if (status in 200..299) conn.inputStream else conn.errorStream
            val bytes=stream?.use {
                val buffer=ByteArray(4096)
                val out=java.io.ByteArrayOutputStream()
                while (true) {
                    val n=it.read(buffer)
                    if(n<0)break
                    if(out.size()+n>maxBytes)throw IOException("Resposta inválida.")
                    out.write(buffer,0,n)
                }
                out.toByteArray()
            } ?: byteArrayOf()
            val json=try { JSONObject(bytes.toString(Charsets.UTF_8)) } catch (_: Exception) { JSONObject() }
            if(status !in 200..299)throw ChallengeHttpException(status,json.optString("error","Desafio indisponível.").take(160))
            json
        } finally {conn.disconnect()}
    }
}
