package com.example.ui.components

import android.os.SystemClock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.DUEL_GRACE_MS
import com.example.data.DUEL_HEARTBEAT_MS
import com.example.data.cancelDisconnectedDuel
import com.example.data.DuelPresence
import com.example.data.OnlineMatch
import com.example.data.duelPresence
import com.example.data.duelPresenceRef
import com.example.data.finalizeDuelForfeit
import com.example.data.refreshDuelPresence
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** No device-side declaration of a win: await the authoritative match document. */
@Composable
fun NteDuelConnection(match: OnlineMatch, uid: String, onLeave: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val db = remember(context) { FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id)) }
    val opponent = match.memberUids.firstOrNull { it != uid }
    val name = match.parsedSlots().firstOrNull { it.uid == opponent }?.name ?: "Adversário"
    var visible by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var own by remember(match.id) { mutableStateOf<DuelPresence?>(null) }
    var peer by remember(match.id, opponent) { mutableStateOf<DuelPresence?>(null) }
    var ownServerAt by remember(match.id) { mutableStateOf(0L) }
    var ownReceiptAt by remember(match.id) { mutableStateOf(0L) }
    var estimatedNow by remember(match.id) { mutableStateOf(0L) }
    var lastFailure by remember(match.id) { mutableStateOf(false) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> visible = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> visible = false
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(match.id, uid, opponent) {
        val local = db.duelPresenceRef(match.id, uid).addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error == null && snap != null && !snap.metadata.hasPendingWrites() && !snap.metadata.isFromCache) {
                own = snap.duelPresence()
                own?.let { presence ->
                    if (ownServerAt != presence.seenMs) {
                        ownServerAt = presence.seenMs
                        ownReceiptAt = SystemClock.elapsedRealtime()
                    }
                }
            }
        }
        val remote = opponent?.let {
            db.duelPresenceRef(match.id, it).addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                if (error == null && snap != null && !snap.metadata.hasPendingWrites() && !snap.metadata.isFromCache) {
                    peer = snap.duelPresence()
                }
            }
        }
        onDispose { local.remove(); remote?.remove() }
    }
    LaunchedEffect(match.id, match.status, visible) {
        if (!visible || match.status !in listOf("WAITING", "PLAYING")) return@LaunchedEffect
        var first = true
        while (true) {
            try {
                if (match.status == "PLAYING" && (first || lastFailure)) {
                    try {
                        if (db.cancelDisconnectedDuel(match.id, uid, forceCheck = lastFailure)) return@LaunchedEffect
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { /* Server may reject a premature cancellation; heartbeat still permitted. */ }
                }
                first = false
                db.refreshDuelPresence(match.id, uid)
                lastFailure = false
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { lastFailure = true }
            delay(DUEL_HEARTBEAT_MS)
        }
    }
    LaunchedEffect(match.id, match.status, visible, opponent) {
        if (!visible || match.status != "PLAYING" || opponent == null) return@LaunchedEffect
        while (true) {
            if (ownServerAt > 0) estimatedNow = ownServerAt + (SystemClock.elapsedRealtime() - ownReceiptAt)
            val a = own
            val b = peer
            if (a != null && b != null && a.fresh(estimatedNow) &&
                estimatedNow >= maxOf(b.expiresAt(), a.sinceMs + DUEL_GRACE_MS)) {
                try { db.finalizeDuelForfeit(match.id, uid, opponent, estimatedNow) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Only retry; never display a local win. */ }
            }
            delay(1_000L)
        }
    }
    if (match.status == "PLAYING" && visible && opponent != null) {
        val a = own
        val b = peer
        val checking = a == null || b == null || estimatedNow <= 0L || lastFailure || !a.fresh(estimatedNow)
        val unstable = b != null && estimatedNow > 0L && !b.fresh(estimatedNow)
        if (checking || unstable) {
            val seconds = if (!checking && a != null && b != null) {
                ((maxOf(b.expiresAt(), a.sinceMs + DUEL_GRACE_MS) - estimatedNow + 999L) / 1000L).coerceIn(0L, 20L)
            } else null
            AlertDialog(
                onDismissRequest = {},
                title = { Text(if (checking) "A restabelecer ligação" else "$name · rede instável") },
                text = { Text(when {
                    checking -> "A aguardar confirmação do servidor. Nenhuma vitória é atribuída enquanto estiveres sem ligação."
                    seconds == 0L -> "A confirmar o resultado com o servidor..."
                    else -> "Partida em pausa. O adversário tem ${seconds ?: 20} segundos para regressar."
                }) },
                confirmButton = { TextButton(onClick = onLeave) { Text("Voltar ao lobby") } }
            )
        }
    }
}
