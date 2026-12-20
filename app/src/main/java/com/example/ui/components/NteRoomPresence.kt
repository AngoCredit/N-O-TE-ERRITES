package com.example.ui.components

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.OnlineMatch
import com.example.data.RoomLifecycleClient
import com.example.data.RoomLifecycleException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private data class PeerWarning(val color: String,val remainingMs: Long)

/** Countdown is display-only, derived from lease data signed by the authenticated
 * server connection. Only Firestore terminal state determines victory. */
@Composable
internal fun nteRoomPresenceNotice(match: OnlineMatch,uid:String):String? {
    val owner=LocalLifecycleOwner.current
    var visible by remember(owner){mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    var warnings by remember(match.id){mutableStateOf(emptyList<PeerWarning>())}
    var receivedAt by remember(match.id){mutableStateOf(0L)}
    var clock by remember(match.id){mutableStateOf(SystemClock.elapsedRealtime())}
    var ownError by remember(match.id){mutableStateOf<String?>(null)}
    DisposableEffect(owner){
        val obs=LifecycleEventObserver{_,_->visible=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(obs)
        onDispose{owner.lifecycle.removeObserver(obs)}
    }
    LaunchedEffect(match.id,visible){
        if(!visible)return@LaunchedEffect
        val user=FirebaseAuth.getInstance().currentUser?.takeIf{it.uid==uid}?:return@LaunchedEffect
        var enter=true
        while(true){
            try{
                val reply=RoomLifecycleClient.request(user,match.id,if(enter)"enter" else "heartbeat")
                enter=false
                val list=reply.getJSONArray("warnings")
                warnings=(0 until list.length()).mapNotNull{ i->
                    val x=list.getJSONObject(i)
                    val color=x.optString("color")
                    if(color !in listOf("RED","PURPLE","GREEN","BLUE"))null else
                        PeerWarning(color,x.optLong("remainingMs").coerceIn(0L,30000L))
                }
                receivedAt=SystemClock.elapsedRealtime();clock=receivedAt;ownError=null
            }catch(e:CancellationException){throw e}
            catch(e:RoomLifecycleException){
                enter=true
                ownError=if(e.status==409)"Sessão a terminar. A aguardar confirmação do servidor." else "Ligação à mesa indisponível. A tentar restabelecer..."
            }catch(_:Exception){enter=true;ownError="Rede instável. A tentar restabelecer a ligação..."}
            delay(6000L)
        }
    }
    LaunchedEffect(match.id,visible){
        if(!visible)return@LaunchedEffect
        while(true){clock=SystemClock.elapsedRealtime();delay(1000L)}
    }
    if(!visible)return null
    if(ownError!=null)return ownError
    return warnings.mapNotNull{w->
        val slot=match.parsedSlots().firstOrNull{it.color.name==w.color&&it.uid in match.memberUids&&it.uid!=uid}?:return@mapNotNull null
        val left=((w.remainingMs-(clock-receivedAt)+999L)/1000L).coerceIn(0L,30L)
        if(left==0L)"${slot.name}: a confirmar abandono..." else "${slot.name} com rede instável · ${left}s"
    }.joinToString(" • ").ifBlank{null}
}
