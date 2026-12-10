package com.shouldtv.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.google.firebase.database.*
import kotlinx.coroutines.delay

private val Bg = Color(0xFF100A1B)
private val Header = Color(0xE6221732)
private val Card = Color(0xE51D1530)
private val Blue = Color(0xFF9461F5)
private val SelectBlue = Color(0xFF542C91)
private val WhiteText = Color(0xFFF4F8FF)
private val GreyText = Color(0xFFB7A9CC)
private const val DB_URL = "https://should-tv-6ac66-default-rtdb.asia-southeast1.firebasedatabase.app/"

data class TvChannel(val id:String, val name:String, val url:String, val category:String, val logo:String="", val quality:String="TV")
data class TvCategory(val id:String, val name:String, val code:String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); setContent { ShouldTvHome() } }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ShouldTvHome() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val db = remember { FirebaseDatabase.getInstance(DB_URL).reference }
    var channels by remember { mutableStateOf(emptyList<TvChannel>()) }
    var categories by remember { mutableStateOf(emptyList<TvCategory>()) }
    var chosenCategory by remember { mutableStateOf("Indonesia") }
    var chosenQuality by remember { mutableStateOf("TV") }
    var current by remember { mutableStateOf<TvChannel?>(null) }
    var categoryPopup by remember { mutableStateOf(false) }
    var versionPopup by remember { mutableStateOf(true) }
    var playerSettings by remember { mutableStateOf(false) }
    var settingsTab by remember { mutableStateOf("VIDEO") }
    var showControls by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var soundOn by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var communityUrl by remember { mutableStateOf("") }
    var donationUrl by remember { mutableStateOf("") }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }

    DisposableEffect(db) {
        val chListener = object: ValueEventListener {
            override fun onDataChange(s:DataSnapshot) {
                channels = s.children.mapNotNull { n ->
                    val id=n.key ?: return@mapNotNull null
                    val name=n.child("name").getValue(String::class.java) ?: return@mapNotNull null
                    val url=n.child("url").getValue(String::class.java) ?: return@mapNotNull null
                    TvChannel(id,name,url,n.child("group").getValue(String::class.java) ?: "Indonesia",
                        n.child("logo").getValue(String::class.java) ?: "", n.child("quality").getValue(String::class.java) ?: "TV")
                }
                if(current==null || channels.none { it.id==current?.id }) current=channels.firstOrNull()
            }
            override fun onCancelled(e:DatabaseError) { notice="Gagal memuat saluran: ${e.message}" }
        }
        val catListener=object:ValueEventListener {
            override fun onDataChange(s:DataSnapshot) {
                val remote=s.children.mapNotNull { n ->
                    val id=n.key ?: return@mapNotNull null
                    val name=n.child("name").getValue(String::class.java) ?: return@mapNotNull null
                    TvCategory(id,name,n.child("code").getValue(String::class.java) ?: name.take(2).uppercase())
                }
                categories = if(remote.isEmpty()) defaultCategories() else remote
            }
            override fun onCancelled(e:DatabaseError) { categories=defaultCategories() }
        }
        val settingsListener=object:ValueEventListener {
            override fun onDataChange(s:DataSnapshot) {
                communityUrl=s.child("communityUrl").getValue(String::class.java) ?: ""
                donationUrl=s.child("donationUrl").getValue(String::class.java) ?: ""
            }
            override fun onCancelled(e:DatabaseError) { notice="Gagal memuat pengaturan: ${e.message}" }
        }
        db.child("channels").addValueEventListener(chListener)
        db.child("categories").addValueEventListener(catListener)
        db.child("settings").addValueEventListener(settingsListener)
        onDispose { db.child("channels").removeEventListener(chListener); db.child("categories").removeEventListener(catListener); db.child("settings").removeEventListener(settingsListener) }
    }

    val visibleChannels = channels.filter { it.category.equals(chosenCategory,true) || chosenCategory=="Semua" }
    val qualities = listOf("TV","TV SD","TV HD")
    val qualityChannels = visibleChannels.filter { it.quality.equals(chosenQuality,true) }
    val exo = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playing = false
                val detail = when(error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Koneksi ke server gagal atau waktu tunggu habis."
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Server menolak permintaan streaming (HTTP)."
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "Format atau alamat streaming tidak dikenali."
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Format video tidak didukung perangkat."
                    else -> error.localizedMessage ?: "Penyebab tidak diketahui."
                }
                notice = "Gagal memutar ${current?.name ?: "saluran"}. $detail Pastikan URL merupakan stream yang sah dan dapat diakses."
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener); exo.release() }
    }
    DisposableEffect(fullscreen) {
        val activity = ctx as? Activity
        setImmersiveMode(ctx,fullscreen)
        activity?.requestedOrientation = if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { setImmersiveMode(ctx,false); activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    LaunchedEffect(current?.url) {
        current?.let { channel ->
            val cleanUrl = channel.url.trim()
            val path = cleanUrl.substringBefore('?').substringBefore('#').lowercase()
            val mime = when {
                path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
                path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
                else -> null
            }
            val item = MediaItem.Builder().setUri(cleanUrl).apply {
                if (mime != null) setMimeType(mime)
            }.build()
            exo.setMediaItem(item)
            exo.prepare()
            exo.playWhenReady = true
            playing = true
        } ?: run { exo.stop(); playing = false }
    }

    MaterialTheme(colorScheme=darkColorScheme(primary=Blue,background=Bg,surface=Card,onSurface=WhiteText)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF241638),Bg,Color(0xFF090510))))) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    Box((if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f/9f)).background(Color.Black)) {
                        AndroidView(factory={ context -> PlayerView(context).apply { player=exo; useController=false; resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT } },modifier=Modifier.fillMaxSize(),update={ view -> view.player=exo })
                        if(showControls) {
                            Row(Modifier.align(Alignment.TopEnd).padding(12.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                                IconButton(onClick={val next=!soundOn; soundOn=next; exo.volume=if(next)1f else 0f}) { Icon(if(soundOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,null,tint=Color.White) }
                                IconButton(onClick={playerSettings=true}) { Icon(Icons.Default.Settings,null,tint=Color.White) }
                                IconButton(onClick={fullscreen=!fullscreen}) { Icon(if(fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,null,tint=Color.White) }
                            }
                            IconButton(onClick={ if(playing) exo.pause() else exo.play(); playing=!playing },modifier=Modifier.align(Alignment.Center)) {
                                Icon(if(playing) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled,null,tint=Color.White,modifier=Modifier.size(54.dp))
                            }
                        }
                    }
                    if (!fullscreen) {
                    Row(Modifier.fillMaxWidth().height(58.dp).background(Header).padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text("SHOULD",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color(0xFFC8A9FF))
                        Text(" TV",fontSize=19.sp,fontWeight=FontWeight.Bold,color=Color(0xFFB58AFF))
                        Spacer(Modifier.weight(1f))
                        Button(onClick={categoryPopup=true},shape=RoundedCornerShape(28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue),contentPadding=PaddingValues(horizontal=13.dp,vertical=7.dp)) {
                            Text(chosenCategory+"  ▾",fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        IconButton(onClick={exo.pause();exo.stop();playing=false;current=null;notice="Pemutar dihentikan"}) { Icon(Icons.Default.PowerSettingsNew,null,tint=Color(0xFFFF7585),modifier=Modifier.size(23.dp)) }
                        Box {
                            IconButton(onClick={menuExpanded=true}) { Icon(Icons.Default.MoreVert,null,tint=Color.White,modifier=Modifier.size(28.dp)) }
                            DropdownMenu(expanded=menuExpanded,onDismissRequest={menuExpanded=false}) {
                                DropdownMenuItem(text={Text("Halaman admin")},leadingIcon={Icon(Icons.Default.AdminPanelSettings,null)},onClick={menuExpanded=false;ctx.startActivity(Intent(ctx,AdminActivity::class.java))})
                                DropdownMenuItem(text={Text("Muat ulang daftar")},leadingIcon={Icon(Icons.Default.Refresh,null)},onClick={menuExpanded=false;db.child("channels").get().addOnFailureListener{notice=it.localizedMessage?:"Gagal memuat ulang"}.addOnSuccessListener{notice="Daftar saluran diperbarui"}})
                                DropdownMenuItem(text={Text("Keluar aplikasi")},leadingIcon={Icon(Icons.Default.ExitToApp,null)},onClick={menuExpanded=false;(ctx as? Activity)?.finish()})
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=12.dp, vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        qualities.forEach { q ->
                            val active=chosenQuality==q
                            Box(Modifier.background(if(active) Blue else Color(0xFF30243F),RoundedCornerShape(13.dp)).clickable { chosenQuality=q }.padding(horizontal=15.dp,vertical=8.dp)) {
                                Text(q,color=if(active) Color.White else GreyText,fontWeight=FontWeight.SemiBold)
                            }
                        }
                    }
                    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=64.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        items(qualityChannels,key={it.id}) { ch ->
                            val active=current?.id==ch.id
                            Row(Modifier.fillMaxWidth().padding(horizontal=9.dp).background(if(active) Color(0xDD512A86) else Card,RoundedCornerShape(14.dp)).border(1.dp,Color.White.copy(alpha=.12f),RoundedCornerShape(14.dp))
                                .then(if(active) Modifier.border(2.dp,Color(0xFFB58AFF),RoundedCornerShape(14.dp)) else Modifier)
                                 .clickable { showControls=true; current=ch }.padding(horizontal=10.dp, vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                                if(ch.logo.isNotBlank()) AsyncImage(model=ch.logo,contentDescription=ch.name,modifier=Modifier.size(44.dp).background(Color.White,RoundedCornerShape(9.dp)).padding(3.dp))
                                else Box(Modifier.size(44.dp).background(Color(0xFF352447),RoundedCornerShape(9.dp)),contentAlignment=Alignment.Center) { Icon(Icons.Default.Tv,null,tint=Blue,modifier=Modifier.size(30.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Text(ch.name,fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=WhiteText,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                    }
                }
                if (!fullscreen) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Bg).padding(horizontal=0.dp, vertical=0.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Button(onClick={openConfiguredPage(ctx,communityUrl,"Tautan komunitas belum diatur") { notice=it }},modifier=Modifier.weight(1f).height(46.dp),shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { Text("Gabung Komunitas",fontWeight=FontWeight.Bold) }
                    Button(onClick={openConfiguredPage(ctx,donationUrl,"Tautan Saweria belum diatur") { notice=it }},modifier=Modifier.weight(1f).height(46.dp),shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { Text("Saweria",fontWeight=FontWeight.Bold) }
                }
            }
        }
    }

    if(categoryPopup) {
        AlertDialog(onDismissRequest={categoryPopup=false},containerColor=Color(0xF01B102A),title={Text("Pilih Kategori",fontWeight=FontWeight.Bold,color=WhiteText)},
            text={ Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState())) {
                (listOf(TvCategory("all","Semua","ALL"))+categories).forEach { cat ->
                    Row(Modifier.fillMaxWidth().clickable { chosenCategory=cat.name; categoryPopup=false }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(cat.name,Modifier.weight(1f),fontWeight=FontWeight.Bold,color=WhiteText,fontSize=15.sp)
                        Text(cat.code,color=GreyText,fontWeight=FontWeight.Bold)
                    }
                    Divider(color=Color(0x334B6680))
                }
            } },confirmButton={TextButton(onClick={categoryPopup=false}){Text("Batal",color=WhiteText)}})
    }
    if(playerSettings) {
        AlertDialog(onDismissRequest={playerSettings=false},containerColor=Color(0xF0181025),title={Text("Pengaturan",color=Color(0xFFB58AFF),fontSize=23.sp)},
            text={Column {
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { listOf("VIDEO","SERVER","AUDIO","TEKS").forEach { t -> TextButton(onClick={settingsTab=t}) { Text(t,color=if(settingsTab==t) Blue else GreyText,fontWeight=FontWeight.Bold) } } }
                Divider(color=GreyText)
                when(settingsTab) {
                    "VIDEO" -> listOf("Otomatis","720p","360p").forEach { q -> TextButton(onClick={
                        val max=when(q){"720p"->720;"360p"->360;else->Int.MAX_VALUE}
                        exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().setMaxVideoSize(max,max).build()
                        notice="Kualitas video: $q"
                    }) { Text(q,color=WhiteText) } }
                    "SERVER" -> Column {
                        Text("Sumber: ${current?.name ?: "Belum dipilih"}",color=WhiteText)
                        Text("Alamat server diputar langsung di pemutar SHOULD TV. Ubah alamatnya melalui halaman admin.",color=GreyText)
                    }
                    "AUDIO" -> TextButton(onClick={val next=!soundOn;soundOn=next;exo.volume=if(next)1f else 0f}) { Text(if(soundOn)"Suara aktif — ketuk untuk mematikan" else "Suara mati — ketuk untuk mengaktifkan",color=WhiteText) }
                    else -> TextButton(onClick={subtitlesEnabled=!subtitlesEnabled;exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,!subtitlesEnabled).build();notice=if(subtitlesEnabled)"Teks diaktifkan" else "Teks dimatikan"}) { Text(if(subtitlesEnabled)"Teks aktif" else "Teks mati",color=WhiteText) }
                }
            } },confirmButton={TextButton(onClick={playerSettings=false}){Text("Tutup")}})
    }
    if(versionPopup) {
        AlertDialog(onDismissRequest={versionPopup=false},containerColor=Color(0xF20A1B2D),
            title={Text("SHOULD TV 1.1.2 ALPHA",color=WhiteText,fontWeight=FontWeight.Bold)},
            text={Text("Nonton siaran TV dalam satu aplikasi. Pilih kategori dan saluran favoritmu.",color=GreyText)},
            confirmButton={TextButton(onClick={versionPopup=false}){Text("NANTI",color=Color(0xFFC6A5FF))}},
            dismissButton={TextButton(onClick={versionPopup=false}){Text("TUTUP",color=Color(0xFFE13B78))}}
        )
    }
    if(notice.isNotBlank()) AlertDialog(onDismissRequest={notice=""},title={Text("Informasi")},text={Text(notice)},confirmButton={TextButton(onClick={notice=""}){Text("OK")}})
}

private fun openConfiguredPage(ctx:android.content.Context,url:String,emptyMessage:String,onError:(String)->Unit) {
    if(url.isBlank()) { onError(emptyMessage); return }
    if(!url.startsWith("https://") && !url.startsWith("http://")) { onError("Tautan tidak valid"); return }
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) } catch (_:Exception) { onError("Tidak dapat membuka tautan") }
}

@Suppress("DEPRECATION")
private fun setImmersiveMode(ctx:android.content.Context,enabled:Boolean) {
    val activity=ctx as? Activity ?: return
    activity.window.decorView.systemUiVisibility=if(enabled) {
        View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    } else View.SYSTEM_UI_FLAG_VISIBLE
}

private fun defaultCategories() = listOf(
    TvCategory("events","Events","LIVE"), TvCategory("indonesia","Indonesia","IN"),
    TvCategory("sports","Sports","SP"), TvCategory("kids","Kids","KI"),
    TvCategory("blockbuster","Blockbuster","BL"), TvCategory("knowledge","Knowledge","KN"),
    TvCategory("news","News","NE")
)
