// NTE_VOICE_DIAG_132
package com.example.audio

import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** In-memory temporary credentials only. Never log the body or store credentials on disk. */
internal class VoiceTurnClient {
    internal class Credentials(val servers: List<PeerConnection.IceServer>, val renewAt: Long)
    private var cached: Credentials? = null
    private var cachedRoom: String? = null
    private var cachedUid: String? = null

    suspend fun obtain(uid: String, room: String): Credentials {
        val user = FirebaseAuth.getInstance().currentUser
        require(user?.uid == uid)
        cached?.let {
            if (cachedUid == uid && cachedRoom == room && SystemClock.elapsedRealtime() < it.renewAt) {
                android.util.Log.i("NTEVoice", "TURN credential cache hit")
                return it
            }
        }
        val token = requireNotNull(user?.getIdToken(false)?.await()?.token)
        val credentials = withContext(Dispatchers.IO) {
            val url = URL("https://bytekwanzagame1admin.vercel.app/api/voice-turn?matchId=" +
                URLEncoder.encode(room, "UTF-8"))
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 25000
                connection.setRequestProperty("Authorization", "Bearer " + token)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Cache-Control", "no-store")
                val status = connection.responseCode
                android.util.Log.i("NTEVoice", "TURN HTTP $status")
                check(status == 200) { "Voz indisponível para esta conta ou sala." }
                val bytes = connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    val output = java.io.ByteArrayOutputStream()
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(output.size() + count <= 65536) { "Resposta TURN inválida." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                decode(String(bytes, Charsets.UTF_8))
            } finally { connection.disconnect() }
        }
        check(FirebaseAuth.getInstance().currentUser?.uid == uid)
        cached = credentials
        cachedRoom = room
        cachedUid = uid
        return credentials
    }

    private fun decode(body: String): Credentials {
        val json = JSONObject(body)
        val expiry = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }.parse(json.getString("expiresAt"))!!.time
        val ttl = expiry - System.currentTimeMillis()
        check(ttl in 60000L..3660000L)
        val values = json.getJSONArray("iceServers")
        check(values.length() in 1..16)
        var hasTurn = false
        val allowed = Regex("^(?:stun:stun\\.cloudflare\\.com(?::(?:3478|443))?|turn:turn\\.cloudflare\\.com:(?:3478|443|80)(?:\\?transport=(?:udp|tcp))?|turns:turn\\.cloudflare\\.com:(?:5349|443)(?:\\?transport=tcp)?)$")
        val servers = buildList {
            for (i in 0 until values.length()) {
                val entry = values.getJSONObject(i)
                val arr = entry.getJSONArray("urls")
                check(arr.length() in 1..16)
                val urls = (0 until arr.length()).map { arr.getString(it) }
                check(urls.all(allowed::matches))
                val builder = PeerConnection.IceServer.builder(urls)
                if (urls.any { it.startsWith("turn") }) {
                    val name = entry.getString("username")
                    val secret = entry.getString("credential")
                    check(name.length in 1..1024 && secret.length in 1..1024)
                    builder.setUsername(name).setPassword(secret)
                    hasTurn = true
                }
                add(builder.createIceServer())
            }
        }
        check(hasTurn)
        return Credentials(servers, SystemClock.elapsedRealtime() + ttl - 60000L)
    }

    fun clear() { cached = null; cachedRoom = null; cachedUid = null }
}
