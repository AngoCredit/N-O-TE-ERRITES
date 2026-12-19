// NTE_VOICE_DIAG_132
// NTE_VOICE_RESUME_133
package com.example.audio

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Temporary SDP/presence via authenticated HTTPS; never persist or log payloads. */
internal class VoiceSignalHttpException(val status: Int) :
    java.io.IOException("Sinalização de voz indisponível.")

internal class VoiceSignalClient {
    suspend fun request(uid: String, room: String, body: JSONObject): JSONObject {
        val user = requireNotNull(FirebaseAuth.getInstance().currentUser)
        check(user.uid == uid)
        val token = requireNotNull(user.getIdToken(false).await().token)
        val requestBytes = body.toString().toByteArray(Charsets.UTF_8)
        check(requestBytes.size <= 65536)
        val answer = withContext(Dispatchers.IO) {
            val url = URL("https://bytekwanzagame1admin.vercel.app/api/voice-signal?matchId=" + URLEncoder.encode(room, "UTF-8"))
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 8000
                connection.readTimeout = 12000
                connection.setRequestProperty("Authorization", "Bearer " + token)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Cache-Control", "no-store")
                connection.setFixedLengthStreamingMode(requestBytes.size)
                connection.outputStream.use { it.write(requestBytes) }
                val status = connection.responseCode
                val op = body.optString("op")
                // Only known operation names and status codes; never log UID, auth or request/response data.
                if (status != 200 || op == "join" || op == "send") {
                    android.util.Log.i("NTEVoice", "Signalling HTTP $status op=" + (if (op in listOf("join", "poll", "send", "leave")) op else "unknown"))
                }
                if (status != 200) throw VoiceSignalHttpException(status)
                val bytes = connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    val output = java.io.ByteArrayOutputStream()
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(output.size() + count <= 220000)
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                JSONObject(String(bytes, Charsets.UTF_8)).also { check(it.optBoolean("ok", false)) }
            } finally { connection.disconnect() }
        }
        check(FirebaseAuth.getInstance().currentUser?.uid == uid)
        return answer
    }
}
