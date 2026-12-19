package com.example.campaigns

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val ENDPOINT = "https://bytekwanzagame1admin.vercel.app/api/campaigns"
private const val MAX_FEED_BYTES = 300000
private const val IMAGE_PREFIX = "data:image/webp;base64,"
private const val POLL_MS = 60_000L
private const val FEED_LIFETIME_MS = 90_000L
private val ID = Regex("^[a-f0-9-]{36}$")

private data class Campaign(
    val id:String,val revision:Long,val title:String,val body:String,val kind:String,
    val theme:String,val icon:String,val presentation:String,val startMs:Long,val endMs:Long,val image:String
)
private data class Feed(val items:List<Campaign>,val serverNow:Long,val receivedAt:Long) {
    fun time(now:Long):Long = serverNow + (now-receivedAt).coerceIn(0L,FEED_LIFETIME_MS)
    fun active(now:Long):List<Campaign> {
        if((now-receivedAt) !in 0L..FEED_LIFETIME_MS)return emptyList()
        val current=time(now)
        return items.filter { current>=it.startMs && current<it.endMs }
    }
}
private fun parseFeed(json:JSONObject,receivedAt:Long):Feed {
    require(json.optBoolean("ok",false))
    val clock=json.getLong("serverNow")
    require(clock in 1577836800000L..4102444800000L)
    val raw=json.getJSONArray("items")
    require(raw.length()<=4)
    val items=(0 until raw.length()).mapNotNull { i ->
        val item=raw.optJSONObject(i)?:return@mapNotNull null
        val id=item.optString("id")
        val revision=item.optLong("revision",-1)
        val title=item.optString("title").trim(); val body=item.optString("body").trim()
        val start=item.optLong("startMs",-1);val end=item.optLong("endMs",-1)
        val kind=item.optString("kind");val theme=item.optString("theme")
        val icon=item.optString("icon");val mode=item.optString("presentation")
        val image=item.optString("image","")
        if(!ID.matches(id)||revision<1||title.length !in 1..72||body.length !in 1..280||
            start<1577836800000L||end<=start||clock<start||clock>=end||
            kind !in setOf("event","notice","reward","news")||theme !in setOf("gold","emerald","violet","ocean")||
            icon !in setOf("trophy","gift","star","dice","megaphone")||mode !in setOf("banner","popup")||
            (image.isNotEmpty()&&(!image.startsWith(IMAGE_PREFIX)||image.length>64030)))return@mapNotNull null
        Campaign(id,revision,title,body,kind,theme,icon,mode,start,end,image)
    }.distinctBy { it.id }
    return Feed(items,clock,receivedAt)
}

private suspend fun fetchFeed():Feed=withContext(Dispatchers.IO) {
    val c=URL(ENDPOINT).openConnection() as HttpURLConnection
    try {
        c.instanceFollowRedirects=false
        c.requestMethod="GET";c.connectTimeout=6000;c.readTimeout=8000
        c.setRequestProperty("Accept","application/json")
        if(c.responseCode!=200)throw IllegalStateException("Campaign feed unavailable")
        val raw=c.inputStream.use { input ->
            val out=ByteArrayOutputStream(); val bytes=ByteArray(4096)
            while(true){val n=input.read(bytes);if(n<0)break;require(out.size()+n<=MAX_FEED_BYTES);out.write(bytes,0,n)}
            out.toByteArray()
        }
        parseFeed(JSONObject(String(raw,Charsets.UTF_8)),SystemClock.elapsedRealtime())
    }finally{c.disconnect()}
}

private fun campaignKey(uid:String,c:Campaign):String {
    val bytes=MessageDigest.getInstance("SHA-256").digest(uid.toByteArray(Charsets.UTF_8))
    return bytes.take(16).joinToString(""){ "%02x".format(it.toInt() and 255) }+":"+c.id+":"+c.revision
}
private fun emoji(icon:String)=when(icon){"gift"->"🎁";"star"->"✦";"dice"->"🎲";"megaphone"->"📣";else->"🏆"}
private fun kindName(kind:String)=when(kind){"notice"->"Comunicado";"reward"->"Prémio virtual";"news"->"Novidade";else->"Evento"}
private fun palette(theme:String):Pair<Color,Color> = when(theme){
    "emerald"->Color(0xFF0A332B) to Color(0xFF68E4B7)
    "violet"->Color(0xFF35204F) to Color(0xFFD9B2FF)
    "ocean"->Color(0xFF14334D) to Color(0xFF91D8FF)
    else->Color(0xFF382B11) to Color(0xFFF2C66D)
}
private fun timeLeft(ms:Long):String {
    val minutes=(ms.coerceAtLeast(0L)+59_999L)/60_000L
    val days=minutes/1440L;val hours=minutes/60L%24L;val mins=minutes%60L
    return when {days>0->"${days}d ${hours}h";hours>0->"${hours}h ${mins}min";else->"${minutes}min"}
}
private fun decodeImage(data:String):ImageBitmap?=runCatching {
    if(!data.startsWith(IMAGE_PREFIX)||data.length>64030)return@runCatching null
    val bytes=Base64.decode(data.removePrefix(IMAGE_PREFIX),Base64.DEFAULT)
    if(bytes.size !in 30..48000||String(bytes,0,4,Charsets.US_ASCII)!="RIFF"||String(bytes,8,4,Charsets.US_ASCII)!="WEBP")return@runCatching null
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    if(bounds.outWidth !in 1..960||bounds.outHeight !in 1..960)return@runCatching null
    BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()
}.getOrNull()

@Composable
private fun CampaignImage(data:String,modifier:Modifier){
    val bitmap by produceState<ImageBitmap?>(null,data) {
        value=null
        value=withContext(Dispatchers.Default){decodeImage(data)}
    }
    bitmap?.let { Image(bitmap=it,contentDescription="Imagem da campanha",modifier=modifier.clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop) }
}

@Composable
fun LobbyCampaigns(uid:String,modifier:Modifier=Modifier){
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val prefs=remember(context){context.applicationContext.getSharedPreferences("nte_campaign_seen_v1",0)}
    var feed by remember(uid){mutableStateOf<Feed?>(null)}
    var now by remember(uid){mutableLongStateOf(SystemClock.elapsedRealtime())}
    var index by remember(uid){mutableIntStateOf(0)}
    var selected by remember(uid){mutableStateOf<String?>(null)}
    var autoShown by remember(uid){mutableStateOf(false)}
    // No push, no account data sent, no background polling outside the resumed lobby.
    LaunchedEffect(uid,owner){
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            feed=null
            launch { while(isActive){now=SystemClock.elapsedRealtime();delay(1000L)} }
            launch {
                while(isActive){
                    try{feed=fetchFeed()}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){feed=null;Log.i("NTECampaign","Campaign feed unavailable")}
                    delay(POLL_MS)
                }
            }
        }
    }
    val current=feed
    val items=current?.active(now).orEmpty()
    val shown=items.getOrNull(index.coerceAtMost((items.size-1).coerceAtLeast(0)))
    LaunchedEffect(items.map{it.id to it.revision},uid){
        if(!autoShown&&selected==null){
            val next=items.firstOrNull{it.presentation=="popup"&&!prefs.getBoolean(campaignKey(uid,it),false)}
            if(next!=null){
                // Record one visual presentation per account & content revision on this device.
                prefs.edit().putBoolean(campaignKey(uid,next),true).apply()
                selected=next.id;autoShown=true
            }
        }
        if(selected!=null&&items.none{it.id==selected})selected=null
    }
    if(shown!=null&&current!=null){
        val (bg,accent)=palette(shown.theme)
        Row(modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp)
            .clip(RoundedCornerShape(14.dp)).background(Brush.horizontalGradient(listOf(bg,Color(0xFF171923))))
            .clickable { selected=shown.id }.padding(horizontal=12.dp,vertical=9.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            if(shown.image.isNotEmpty())CampaignImage(shown.image,Modifier.size(58.dp,44.dp))
            else Text(emoji(shown.icon),style=MaterialTheme.typography.headlineSmall,color=accent)
            Column(Modifier.weight(1f)){
                Text(shown.title,color=Color.White,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(kindName(shown.kind)+" · Termina em "+timeLeft(shown.endMs-current.time(now)),color=accent,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(items.size>1)TextButton(onClick={index=(index+1)%items.size}){Text("${index.coerceAtMost(items.lastIndex)+1}/${items.size} ›",color=accent)}
            else Text("›",color=accent,fontWeight=FontWeight.Bold)
        }
    }
    val detail=items.firstOrNull { it.id==selected }
    if(detail!=null&&current!=null){
        val (bg,accent)=palette(detail.theme)
        AlertDialog(onDismissRequest={selected=null},containerColor=bg,
            title={Text(emoji(detail.icon)+"  "+detail.title,color=Color.White,fontWeight=FontWeight.Bold)},
            text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                if(detail.image.isNotEmpty())CampaignImage(detail.image,Modifier.fillMaxWidth().height(145.dp))
                Text(detail.body,color=Color.White)
                Text(kindName(detail.kind)+" · Termina em "+timeLeft(detail.endMs-current.time(now)),color=accent,style=MaterialTheme.typography.labelMedium)
            }},
            confirmButton={TextButton(onClick={selected=null}){Text("Continuar",color=accent,fontWeight=FontWeight.Bold)}})
    }
}
