package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.content.SharedPreferences
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    internal fun prefs(context: Context) = context.getSharedPreferences("nte_notices_v1", Context.MODE_PRIVATE)
    fun optedIn(context: Context, uid: String) = prefs(context).getString("enabledUid", null) == uid
    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    fun enableLocal(context: Context, uid: String) {
        prefs(context).edit().putString("enabledUid", uid).putLong("lastSync", 0L).apply()
        FirebaseMessaging.getInstance().isAutoInitEnabled = true
        createChannel(context)
    }
    fun invalidate(context: Context) { prefs(context).edit().putLong("lastSync", 0L).putString("tokenEpoch", UUID.randomUUID().toString()).apply() }
    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Avisos do Não te errites", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }
    private suspend fun call(uid: String, token: String, op: String, refresh: Boolean = false): Int {
        val user = FirebaseAuth.getInstance().currentUser ?: return 401
        if (user.uid != uid || !user.isEmailVerified) return 403
        val bearer = user.getIdToken(refresh).await().token ?: return 401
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
                connection.responseCode
            } finally { connection.disconnect() }
        }
    }
    enum class Registration(val label: String) {
        REGISTERED("Dispositivo registado · avisos ativos"),
        INDIVIDUAL_ONLY("Dispositivo registado · avisos gerais ainda a sincronizar"),
        DISABLED("Notificações desativadas"),
        PERMISSION("Permissão Android necessária. Ativa-a nas definições."),
        SESSION("Sessão expirada. Volta a iniciar sessão."),
        PROFILE("Conta ou perfil de jogador ainda não confirmado."),
        FCM("Não foi possível obter o registo FCM. Confirma a ligação e os serviços Google."),
        QUOTA("Limite de tentativas atingido. Aguarda antes de repetir."),
        SERVER("Servidor de registo indisponível. Tenta novamente.")
    }
    suspend fun sync(context: Context, uid: String, force: Boolean = false): Registration {
        if (!optedIn(context, uid)) return Registration.DISABLED
        if (!allowed(context)) return Registration.PERMISSION
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return Registration.SESSION
        val elapsed = System.currentTimeMillis() - prefs(context).getLong("lastSync", 0L)
        if (!force && elapsed in 0L..900000L) return Registration.REGISTERED
        return try {
            withTimeoutOrNull(25000L) {
                val messaging = FirebaseMessaging.getInstance()
                messaging.isAutoInitEnabled = true
                val token = try { messaging.token.await() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { return@withTimeoutOrNull Registration.FCM }
                if (!optedIn(context, uid) || !allowed(context) || FirebaseAuth.getInstance().currentUser?.uid != uid)
                    return@withTimeoutOrNull Registration.DISABLED
                // Register individual delivery first: a topic failure must not prevent the server
                // from learning the authenticated player's device token.
                var code = call(uid, token, "register")
                if (code == 401) code = call(uid, token, "register", refresh = true)
                if (code != 200) return@withTimeoutOrNull when (code) {
                    401 -> Registration.SESSION
                    403 -> Registration.PROFILE
                    429 -> Registration.QUOTA
                    else -> Registration.SERVER
                }
                if (!optedIn(context, uid) || !allowed(context) || FirebaseAuth.getInstance().currentUser?.uid != uid)
                    return@withTimeoutOrNull Registration.DISABLED
                val topicOk = try {
                    withTimeoutOrNull(7000L) { messaging.subscribeToTopic(TOPIC).await(); true } == true
                } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                if (!topicOk) return@withTimeoutOrNull Registration.INDIVIDUAL_ONLY
                if (!optedIn(context, uid)) return@withTimeoutOrNull Registration.DISABLED
                prefs(context).edit().putLong("lastSync", System.currentTimeMillis()).apply()
                Registration.REGISTERED
            } ?: Registration.SERVER
        } catch (e: CancellationException) { throw e } catch (_: Exception) { Registration.SERVER }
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
fun NotificationPreference(uid: String, verified: Boolean, compact: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var enabled by remember(uid) { mutableStateOf(GameNotifications.optedIn(context, uid)) }
    var busy by remember(uid) { mutableStateOf(false) }
    var syncing by remember(uid) { mutableStateOf(false) }
    var status by remember(uid) { mutableStateOf("Notificações desativadas") }
    var retry by remember(uid) { mutableStateOf(0) }
    var forceNext by remember(uid) { mutableStateOf(false) }
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var open by remember(uid) { mutableStateOf(false) }

    DisposableEffect(lifecycle, uid) {
        val prefs = GameNotifications.prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "tokenEpoch") retry++
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { resumed = true; retry++ }
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycle.removeObserver(observer)
        }
    }
    fun start() {
        GameNotifications.enableLocal(context, uid)
        enabled = true
        forceNext = true
        retry++
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && GameNotifications.allowed(context)) start() else status = "Permissão não concedida."
    }
    LaunchedEffect(uid, enabled, verified, retry, resumed, busy) {
        if (enabled && verified && resumed && !busy) {
            while (true) {
                syncing = true
                status = "A verificar o registo deste dispositivo…"
                val force = forceNext
                forceNext = false
                val result = try { GameNotifications.sync(context, uid, force) } finally { syncing = false }
                status = result.label
                delay(when (result) {
                    GameNotifications.Registration.REGISTERED -> 900000L
                    GameNotifications.Registration.QUOTA -> 3600000L
                    GameNotifications.Registration.PERMISSION -> 120000L
                    else -> 120000L
                })
            }
        }
    }
    val controls: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()) {
                Text("Receber avisos e mensagens do jogo", Modifier.weight(1f))
                Switch(checked = enabled, enabled = verified && !busy, onCheckedChange = { value ->
                    if (value) {
                        if (Build.VERSION.SDK_INT >= 33 && !GameNotifications.allowed(context))
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else if (GameNotifications.allowed(context)) start()
                        else status = "Ativa as notificações nas definições Android."
                    } else {
                        enabled = false; busy = true; status = "Notificações desativadas"
                        scope.launch { try { GameNotifications.disable(context, uid) } finally { busy = false } }
                    }
                })
            }
            Text(if (!verified) "Requer conta verificada" else status, style = MaterialTheme.typography.bodySmall)
            if (enabled && verified) TextButton(enabled = !syncing && !busy, onClick = {
                forceNext = true; retry++
            }) { Text("Verificar / registar dispositivo") }
            if (!GameNotifications.allowed(context)) TextButton(onClick = {
                val intent = if (Build.VERSION.SDK_INT >= 26)
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }) { Text("Definições de notificações") }
        }
    }
    if (compact) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Filled.Notifications, contentDescription = "Notificações do jogo",
                tint = if (enabled) com.example.ui.theme.BrassGold else com.example.ui.theme.MutedTanText)
        }
        if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text("Notificações do jogo") },
            text = { controls() }, confirmButton = { TextButton(onClick = { open = false }) { Text("Fechar") } })
    } else controls()
}
