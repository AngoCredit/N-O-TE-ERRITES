package com.example.data

import com.example.game.GameRules
import com.example.game.PlayerColor
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal val OnlineMatch.serverManagedRoom: Boolean
    get() = (rules["roomLifecycle"] as? Number)?.toInt() == 1

internal class RoomLifecycleException(val status: Int, message: String): IOException(message)

internal object RoomLifecycleClient {
    private const val ENDPOINT = "https://bytekwanzagame1admin.vercel.app/api/room-lifecycle"
    private val sessions = ConcurrentHashMap<String, String>()
    private fun key(user: FirebaseUser, id: String) = user.uid + ":" + id
    private fun session(user: FirebaseUser, id: String): String =
        sessions.computeIfAbsent(key(user,id)) { UUID.randomUUID().toString().replace("-", "") }

    suspend fun create(user: FirebaseUser, id: String, duel: Boolean, color: PlayerColor, rules: GameRules): String {
        val fields = JSONObject().put("duel",duel).put("hostColor",color.name).put("gameRules",JSONObject()
            .put("exitOnlyOnSix",rules.exitOnlyOnSix).put("bonusOnCapture",rules.bonusOnCapture)
            .put("safeStarsEnabled",rules.safeStarsEnabled).put("diceCupMode",rules.diceCupMode))
        return request(user,id,"create",fields).getString("matchId")
    }
    suspend fun join(user: FirebaseUser, match: OnlineMatch): String =
        request(user,match.id,"join",JSONObject().put("inviteCode",match.inviteCode)).getString("matchId")
    suspend fun seat(user: FirebaseUser, id: String, color: PlayerColor) {
        request(user,id,"seat",JSONObject().put("color",color.name))
    }
    suspend fun start(user: FirebaseUser,id: String) { request(user,id,"start") }
    suspend fun leave(user: FirebaseUser,id: String) {
        val old = sessions.remove(key(user,id)) ?: return
        request(user,id,"leave",fixedSession=old)
    }
    suspend fun request(user: FirebaseUser,id: String,op: String,fields: JSONObject=JSONObject(),fixedSession: String?=null): JSONObject {
        val body = JSONObject().put("protocol",157).put("op",op).put("matchId",id).put("sessionId",fixedSession ?: session(user,id))
        val keys=fields.keys()
        while(keys.hasNext()){val k=keys.next();body.put(k,fields.get(k))}
        val token=user.getIdToken(false).await().token ?: throw IOException("Sessão indisponível.")
        return withContext(Dispatchers.IO){
            val connection=URL(ENDPOINT).openConnection() as HttpURLConnection
            try {
                connection.requestMethod="POST"
                connection.instanceFollowRedirects=false
                connection.connectTimeout=6000;connection.readTimeout=7000
                connection.doOutput=true
                connection.setRequestProperty("Authorization","Bearer $token")
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8")
                connection.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
                val status=connection.responseCode
                val stream=if(status in 200..299)connection.inputStream else connection.errorStream
                val raw=stream?.use {
                    val buf=ByteArray(2048);val out=ByteArrayOutputStream()
                    while(true){val n=it.read(buf);if(n<0)break;if(out.size()+n>8192)throw IOException("Resposta inválida.");out.write(buf,0,n)}
                    out.toByteArray()
                }?:byteArrayOf()
                val json=try{JSONObject(raw.toString(Charsets.UTF_8))}catch(_:Exception){JSONObject()}
                if(status !in 200..299)throw RoomLifecycleException(status,json.optString("error","Ligação à mesa indisponível.").take(160))
                require(json.optBoolean("ok") && json.optString("matchId")==id) { "Resposta inválida da mesa." }
                json
            }finally{connection.disconnect()}
        }
    }
}
