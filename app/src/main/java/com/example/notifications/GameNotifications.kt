package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object GameNotifications {
    private const val TOPIC = "naoteerrites_android_notices_v1"
    private const val CHANNEL = "nte_notices_v1"
    private const val DEVICE_URL = "https://bytekwanzagame1admin.vercel.app/api/notification-device"
    private fun prefs(context: Context) = context.getSharedPreferences("nte_notices_v1", Context.MODE_PRIVATE)
    fun optedIn(context: Context, uid: String) = prefs(context).getString("enabledUid", null) == uid
    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    fun enableLocal(context: Context, uid: String) {
        prefs(context).edit().putString("enabledUid", uid).putLong("lastSync", 0L).apply()
        FirebaseMessaging.getInstance().isAutoInitEnabled = true
        createChannel(context)
    }
    fun invalidate(context: Context) { prefs(context).edit().putLong("lastSync", 0L).apply() }
    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Avisos do Não te errites", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }
    private suspend fun call(uid: String, token: String, op: String): Boolean {
        val user = FirebaseAuth.getInstance().currentUser ?: return false
        if (user.uid != uid || !user.isEmailVerified) return false
        val bearer = user.getIdToken(false).await().token ?: return false
        return withContext(Dispatchers.IO) {
            val connection = URL(DEVICE_URL).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = 7000
                connection.readTimeout = 10000
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer $bearer")
                connection.setRequestProperty("Content-Type", "application/json")
                val body = JSONObject().put("op", op).put("token", token).put("requestId", UUID.randomUUID().toString()).toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                connection.responseCode == 200
            } finally { connection.disconnect() }
        }
    }
    suspend fun sync(context: Context, uid: String, force: Boolean = false): Boolean {
        if (!optedIn(context, uid) || !allowed(context) || FirebaseAuth.getInstance().currentUser?.uid != uid) return false
        val elapsed = System.currentTimeMillis() - prefs(context).getLong("lastSync", 0L)
        if (!force && elapsed in 0L..3600000L) return true
        return try {
            withTimeoutOrNull(20000L) {
                val messaging = FirebaseMessaging.getInstance()
                messaging.isAutoInitEnabled = true
                val token = messaging.token.await()
                if (!optedIn(context, uid) || FirebaseAuth.getInstance().currentUser?.uid != uid) return@withTimeoutOrNull false
                messaging.subscribeToTopic(TOPIC).await()
                if (!optedIn(context, uid) || FirebaseAuth.getInstance().currentUser?.uid != uid) return@withTimeoutOrNull false
                if (!call(uid, token, "register")) return@withTimeoutOrNull false
                if (!optedIn(context, uid)) return@withTimeoutOrNull false
                prefs(context).edit().putLong("lastSync", System.currentTimeMillis()).apply()
                true
            } ?: false
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }
    suspend fun disable(context: Context, uid: String) {
        if (!optedIn(context, uid)) return
        // The local check prevents display immediately, including when a network call fails.
        prefs(context).edit().remove("enabledUid").remove("lastSync").apply()
        NotificationManagerCompat.from(context).cancelAll()
        val messaging = FirebaseMessaging.getInstance()
        messaging.isAutoInitEnabled = false
        try {
            withTimeoutOrNull(2500L) {
                val token = messaging.token.await()
                try { call(uid, token, "remove") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        try { withTimeoutOrNull(2500L) { messaging.unsubscribeFromTopic(TOPIC).await() } }
        catch (e: CancellationException) { throw e } catch (_: Exception) {}
        try { withTimeoutOrNull(2500L) { messaging.deleteToken().await() } }
        catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    fun display(context: Context, message: RemoteMessage) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val d = message.data
        if (!user.isEmailVerified || !optedIn(context, user.uid) || !allowed(context) || d["app"] != "naoteerrites") return
        val target = d["targetUid"] ?: return
        if (target.isNotEmpty() && target != user.uid) return
        if (target.isEmpty() && message.from != "/topics/$TOPIC") return
        val title = d["title"]?.takeIf { it.isNotBlank() && it.length <= 60 } ?: return
        val body = d["body"]?.takeIf { it.isNotBlank() && it.length <= 180 } ?: return
        val id = d["id"]?.takeIf { it.matches(Regex("[a-f0-9-]{36}")) } ?: return
        createChannel(context)
        val open = PendingIntent.getActivity(context, id.hashCode(), Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).build()
        try { NotificationManagerCompat.from(context).notify(id.hashCode(), notification) } catch (_: SecurityException) {}
    }
}

class GameMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { GameNotifications.invalidate(applicationContext) }
    override fun onMessageReceived(message: RemoteMessage) { GameNotifications.display(applicationContext, message) }
}

@Composable
fun NotificationPreference(uid: String, verified: Boolean) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var enabled by remember(uid) { mutableStateOf(GameNotifications.optedIn(context, uid)) }
    var busy by remember(uid) { mutableStateOf(false) }
    var status by remember(uid) { mutableStateOf("") }
    fun start() {
        GameNotifications.enableLocal(context, uid)
        enabled = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && GameNotifications.allowed(context)) start() else status = "Permissão não concedida."
    }
    LaunchedEffect(uid, enabled, verified) {
        if (enabled && verified) {
            while (true) {
                val ok = GameNotifications.sync(context, uid)
                status = if (ok) "Ativas neste dispositivo" else "A aguardar permissão ou ligação"
                delay(if (ok) 3600000L else 120000L)
            }
        }
    }
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Notificações do jogo", style = MaterialTheme.typography.labelLarge)
            Text(if (!verified) "Requer conta verificada" else if (status.isNotBlank()) status else "Avisos e mensagens da administração", style = MaterialTheme.typography.labelSmall)
        }
        Switch(checked = enabled, enabled = verified && !busy, onCheckedChange = { value ->
            if (value) {
                if (Build.VERSION.SDK_INT >= 33 && !GameNotifications.allowed(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (GameNotifications.allowed(context)) start() else status = "Ativa nas definições Android."
            } else {
                enabled = false; busy = true; status = "Desativadas"
                scope.launch { try { GameNotifications.disable(context, uid) } finally { busy = false } }
            }
        })
    }
}
