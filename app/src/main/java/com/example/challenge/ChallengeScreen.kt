package com.example.challenge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.PlayerColor
import com.example.ui.components.NteMatchWallet
import com.example.ui.components.LudoBoardView
import com.example.ui.components.VictoryReactionBadge
import com.example.ui.components.DiceCupControl
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.rememberTableDieSelection
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun ChallengeScreen(user: FirebaseUser,onBack: () -> Unit,
    soundEnabled: Boolean = true, onToggleSound: (() -> Unit)? = null, walletChips: Long? = null) {
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var room by remember { mutableStateOf<ChallengeRoom?>(null) }
    var roomCode by rememberSaveable(user.uid) { mutableStateOf("") }
    var entryCode by rememberSaveable(user.uid) { mutableStateOf("") }
    var capacity by rememberSaveable { mutableIntStateOf(2) }
    var colorName by rememberSaveable { mutableStateOf(PlayerColor.RED.name) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var pendingJson by rememberSaveable(user.uid) { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var seconds by remember { mutableLongStateOf(240L) }
    fun receive(next: ChallengeRoom){
        if(room?.code!=next.code || next.revision >= (room?.revision ?: 0L)){
            val old=room
            val accepted=if(old!=null&&old.code==next.code&&old.status=="PLAYING"&&next.status=="PLAYING")
                next.copy(remainingMs=minOf(next.remainingMs,old.timeLeft())) else next
            room=accepted;roomCode=accepted.code;seconds=(accepted.timeLeft()+999)/1000
        }
    }
    fun send(body: JSONObject) {
        if(busy)return
        busy=true;error="";pendingJson=body.toString()
        scope.launch {
            try {
                receive(challengeRequest(user,body));pendingJson=""
            } catch(e: CancellationException){throw e}
            catch(e: ChallengeHttpException){
                if((e.status in 400..499 && e.status!=429)||e.message=="Desafio ainda desativado.")pendingJson=""
                error=e.message ?: "Pedido indisponível."
            } catch(_: Exception){error="Ligação interrompida. Podes verificar ou repetir o mesmo pedido."}
            finally {busy=false}
        }
    }
    fun action(op: String,configure: JSONObject.()->Unit={}) {
        val x=room ?: return
        if(pendingJson.isNotEmpty())return
        send(requestBody(op).put("code",x.code).put("id",operationId()).put("revision",x.revision).apply(configure))
    }
    LaunchedEffect(roomCode,user.uid) {
        val requestedCode=roomCode
        if(requestedCode.isBlank())return@LaunchedEffect
        while(true){
            if(room?.status in listOf("FINISHED","CANCELLED"))break
            if(!busy){
                try{
                    val next=challengeRequest(user,requestBody("poll").put("code",requestedCode))
                    if(roomCode==requestedCode){receive(next);if(!busy&&pendingJson.isEmpty())error=""}
                }
                catch(e: CancellationException){throw e}
                catch(e: ChallengeHttpException){
                    if(roomCode==requestedCode&&!busy){
                        error=e.message ?: "Desafio indisponível."
                        if(e.status==404){room=null;roomCode="";pendingJson=""}
                    }
                }
                catch(_:Exception){if(roomCode==requestedCode&&!busy)error="Sem ligação ao desafio. A tentar novamente."}
            }
            delay(2500)
        }
    }
    LaunchedEffect(room?.revision,room?.receivedAt) {
        while(true){
            val x=room ?: break
            seconds=if(x.status=="PLAYING")(x.timeLeft()+999)/1000 else 240
            if(x.status!="PLAYING"||seconds==0L)break
            delay(200)
        }
    }
    val x=room
    var observedPlaying by remember(x?.code) { mutableStateOf(x?.status == "PLAYING") }
    SideEffect { if (x?.status == "PLAYING") observedPlaying = true }
    var avatars by remember(x?.code, user.uid) { mutableStateOf<Map<PlayerColor, String>>(emptyMap()) }
    LaunchedEffect(x?.code, x?.players?.map { it.color }, user.uid) {
        val code = x?.code ?: return@LaunchedEffect
        while (true) {
            try {
                val loaded = challengeAvatars(user, code)
                if (room?.code == code) avatars = loaded
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Older server or temporary connection issue: retain the last valid photos.
            }
            if (room?.status in listOf("FINISHED", "CANCELLED") || room?.code != code) break
            delay(60_000)
        }
    }
    fun avatarFor(p: ChallengePlayer): String? = avatars[p.color] ?: if (p.you) user.photoUrl?.toString() else null
    val enabled=!busy&&pendingJson.isEmpty()
    val mayPlay=enabled&&x?.status=="PLAYING"&&seconds>0
    val gold=Color(0xFFEBC66D)
    val dark=Color(0xFF141A24)
    Column(Modifier.fillMaxSize().background(dark).statusBarsPadding().navigationBarsPadding().padding(14.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()){
            TextButton(onClick=onBack){Text("Voltar")}
            Column(Modifier.weight(1f)){
                Text("Tempo é dinheiro",fontWeight=FontWeight.Bold,color=gold,fontSize=22.sp)
                Text("Desafio privado · poderes de teste",color=Color.LightGray,fontSize=12.sp)
            }
            if(x?.status=="PLAYING")Text("%02d:%02d".format(seconds/60,seconds%60),color=gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
            if (onToggleSound != null) IconButton(onClick = onToggleSound) {
                Icon(
                    if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = if (soundEnabled) "Desativar som" else "Ativar som",
                    tint = if (soundEnabled) gold else Color.LightGray
                )
            }
        }
        if (x != null && x.status == "PLAYING") {
            NteMatchWallet(chips = walletChips, diamonds = x.diamonds, hats = x.hats,
                challengePowers = true, modifier = Modifier.padding(bottom = 6.dp))
        }
        if(error.isNotBlank())Text(error,color=Color(0xFFFFB4A9),modifier=Modifier.padding(vertical=4.dp))
        if(pendingJson.isNotBlank()){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("Pedido pendente",color=gold,modifier=Modifier.weight(1f))
                TextButton(enabled=!busy,onClick={send(JSONObject(pendingJson))}){Text("Repetir pedido")}
                TextButton(enabled=!busy,onClick={pendingJson="";error=""}){Text("Descartar")}
            }
        }
        if(x==null){
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text("Cria uma sala ou entra pelo código enviado pelo anfitrião.",color=Color.White)
                Text("Sem apostas. 20 diamantes e 2 chapéus de teste por partida, sem valor monetário.",color=Color.LightGray)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    FilterChip(selected=capacity==2,onClick={capacity=2},label={Text("2 jogadores")})
                    FilterChip(selected=capacity==4,onClick={capacity=4},label={Text("4 jogadores")})
                }
                Text("A tua cor",color=gold)
                PlayerColor.entries.chunked(2).forEach { colors ->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        colors.forEach { c ->
                            FilterChip(selected=colorName==c.name,onClick={colorName=c.name},label={Text(c.defaultName)},modifier=Modifier.weight(1f))
                        }
                    }
                }
                Button(enabled=enabled&&roomCode.isBlank(),onClick={send(requestBody("create").put("id",operationId()).put("capacity",capacity).put("color",colorName))},modifier=Modifier.fillMaxWidth()){Text("Criar desafio")}
                OutlinedTextField(value=entryCode,onValueChange={entryCode=it.uppercase().filter { ch->ch in "0123456789ABCDEF" }.take(12)},singleLine=true,label={Text("Código da sala")},modifier=Modifier.fillMaxWidth())
                Button(enabled=enabled&&entryCode.length==12,onClick={send(requestBody("join").put("code",entryCode).put("id",operationId()))},modifier=Modifier.fillMaxWidth()){Text("Entrar")}
            }
        } else if(x.status=="WAITING"){
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Código "+x.code,color=gold,fontWeight=FontWeight.Bold,fontSize=24.sp)
                TextButton(onClick={
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Código do desafio",x.code))
                }){Text("Copiar código")}
                Text(x.players.size.toString()+"/"+x.capacity+" jogadores",color=Color.White)
                x.players.forEach { p ->
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        PlayerAvatar(photoUrl=avatarFor(p),displayName=p.name,size=46.dp,borderColor=p.color.primaryColor,fallbackColor=p.color.darkColor)
                        Text(p.name+" · "+p.color.defaultName,color=p.color.lightColor)
                    }
                }
                if(x.host){
                    Button(enabled=enabled&&x.players.size==x.capacity,onClick={action("start")}){Text("Iniciar desafio de 4 minutos")}
                    TextButton(enabled=enabled,onClick={action("cancel")}){Text("Cancelar sala")}
                } else Text("Aguarda o anfitrião.",color=Color.LightGray)
                Text("Podes voltar com o código enquanto a sala estiver disponível.",color=Color.LightGray)
            }
        } else if(x.status=="CANCELLED"||x.status=="FINISHED"){
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(if(x.draw)"Empate" else if(x.status=="CANCELLED")"Sala encerrada" else "Vencedor: "+(x.winner ?: "—"),color=gold,fontWeight=FontWeight.Bold,fontSize=28.sp)
                if(x.status=="FINISHED"&&!x.draw&&x.winner!=null) VictoryReactionBadge(soundAllowed = observedPlaying)
                Text(x.event,color=Color.White)
                x.players.sortedByDescending{it.points}.forEach{ p ->
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        PlayerAvatar(photoUrl=avatarFor(p),displayName=p.name,size=46.dp,borderColor=p.color.primaryColor,fallbackColor=p.color.darkColor)
                        Text(p.name+" · "+p.points+" pontos · "+p.finished+"/4 na meta",color=p.color.lightColor)
                    }
                }
                Button(onClick={room=null;roomCode="";entryCode="";pendingJson="";error=""}){Text("Novo desafio")}
            }
        } else {
            val gameState = x.state()
            val diceSelection = rememberTableDieSelection(gameState, x.yourTurn, x.choices, x.revision)
            val board: @Composable (Modifier) -> Unit = { modifier ->
                LudoBoardView(state=gameState,onPawnClick={ pawn, die ->
                    if(mayPlay)action("move"){put("pawnId",pawn.id);put("dieIndex",die ?: -1)}
                },canSelectPawn=mayPlay&&x.yourTurn,modifier=modifier,serverChoices=x.choices,activeShields=x.shields,chosenDieIndex=diceSelection.selected,
                    reactionMatchKey=x.code,reactionTimeline=x.reactionTimeline,reactionThinkingEnabled=x.phase in listOf("ROLL","CHOOSE"))
            }
            val panel: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier.verticalScroll(rememberScrollState()).padding(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        x.players.forEach { p ->
                            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                                PlayerAvatar(photoUrl=avatarFor(p),displayName=p.name,
                                    size=if(x.players.size>2)36.dp else 46.dp,
                                    borderColor=if(p.color==x.turnColor)gold else p.color.primaryColor,
                                    borderWidth=2.dp,fallbackColor=p.color.darkColor)
                                Text(p.name+(if(p.you)" (Tu)" else ""),color=Color.White,maxLines=1,fontSize=12.sp)
                                Text(p.points.toString()+" pts · "+p.finished+"/4",color=p.color.lightColor,fontSize=12.sp)
                            }
                        }
                    }
                    Text(x.event,color=Color.White)
                    val mover=x.players.firstOrNull{it.color==x.turnColor}
                    DiceCupControl(diceValue=x.dice.getOrElse(0){1},diceValue2=x.dice.getOrElse(1){1},
                        remainingDieIndices=x.remaining,selectedDieIndex=diceSelection.selected,
                        phase=gameState.phase,currentColor=x.turnColor,playerName=mover?.name ?: "Jogador",
                        isHumanTurn=x.yourTurn,diceCupMode=false,onRollClick={action("roll")},
                        onSelectDie=diceSelection.select,activeBonusStep=x.bonus.takeIf{it>0},
                        modifier=Modifier.fillMaxWidth(),playableDieIndices=diceSelection.playable,
                        playerPhotoUrl=mover?.let{avatarFor(it)},interactionEnabled=mayPlay,waitingForRoll=x.phase=="ROLL")
                    if(x.canPass)Button(enabled=mayPlay,onClick={action("pass")},modifier=Modifier.fillMaxWidth()){Text("Confirmar / passar a vez")}
                    OutlinedButton(enabled=mayPlay&&x.canReroll,onClick={prompt="reroll"},modifier=Modifier.fillMaxWidth()){Text("💎 Repetir ambos · "+x.rerollCost)}
                    OutlinedButton(enabled=mayPlay&&x.shieldPawnIds.isNotEmpty(),onClick={prompt="shield"},modifier=Modifier.fillMaxWidth()){Text("🧙 Proteger peão · 1 chapéu")}
                    x.shields.forEach{(k,n)->Text("Escudo "+k.first.defaultName+" "+(k.second+1)+": "+n+" turnos",color=Color(0xFF9FFFD1))}
                    Text("Código: "+x.code,color=Color.LightGray,fontSize=12.sp)
                    if(seconds==0L)Text("A confirmar o resultado no servidor…",color=gold)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                if(maxWidth>maxHeight){
                    val side=minOf(maxHeight,maxWidth*0.51f)
                    Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically){
                        board(Modifier.size(side))
                        panel(Modifier.weight(1f).fillMaxHeight())
                    }
                }else {
                    val side=minOf(maxWidth,maxHeight*0.55f)
                    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
                        board(Modifier.size(side))
                        panel(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
    if(prompt=="reroll"&&x!=null){
        AlertDialog(onDismissRequest={prompt=""},title={Text("Repetir os dois dados?")},text={Text("Custo: "+x.rerollCost+" diamantes de teste. O par anterior será substituído.")},
            confirmButton={TextButton(enabled=mayPlay&&x.canReroll,onClick={prompt="";action("reroll")}){Text("Confirmar")}},
            dismissButton={TextButton(onClick={prompt=""}){Text("Cancelar")}})
    }else if(prompt=="shield"&&x!=null){
        AlertDialog(onDismissRequest={prompt=""},title={Text("Escolher peão protegido")},text={Column{
            Text("Consome um chapéu de teste. Duração: três turnos próprios completos.")
            x.shieldPawnIds.forEach{ id->TextButton(enabled=mayPlay,onClick={prompt="";action("shield"){put("pawnId",id)}}){Text("Peão "+(id+1))}}
        }},confirmButton={TextButton(onClick={prompt=""}){Text("Fechar")}})
    }
}
