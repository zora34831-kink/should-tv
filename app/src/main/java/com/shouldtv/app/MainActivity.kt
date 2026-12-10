package com.shouldtv.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.google.firebase.database.*
import kotlinx.coroutines.delay

private val Bg = Color(0xFF07111F)
private val Header = Color(0xAA1C3448)
private val Card = Color(0xAA1B3044)
private val Blue = Color(0xFF078DB8)
private val SelectBlue = Color(0xFF064B9B)
private val WhiteText = Color(0xFFF4F8FF)
private val GreyText = Color(0xFF9AABBE)
private const val DB_URL = "https://should-tv-6ac66-default-rtdb.asia-southeast1.firebasedatabase.app/"

data class TvChannel(val id:String, val name:String, val url:String, val category:String, val logo:String="", val quality:String="TV")
data class TvCategory(val id:String, val name:String, val code:String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { ShouldTvHome() } }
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
                if(current==null) current=channels.firstOrNull()
            }
            override fun onCancelled(e:DatabaseError) { notice="Gagal memuat saluran: ${e.message}" }
        }
        val catListener=object: ValueEventListener {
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
        db.child("channels").addValueEventListener(chListener)
        db.child("categories").addValueEventListener(catListener)
        onDispose { db.child("channels").removeEventListener(chListener); db.child("categories").removeEventListener(catListener) }
    }

    val visibleChannels = channels.filter { it.category.equals(chosenCategory,true) || chosenCategory=="Semua" }
    val qualities = listOf("TV","TV SD","TV HD")
    val qualityChannels = visibleChannels.filter { it.quality.equals(chosenQuality,true) || chosenQuality=="TV" }
    val exo = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(exo) { onDispose { exo.release() } }
    LaunchedEffect(current?.url) {
        current?.let { exo.setMediaItem(MediaItem.fromUri(it.url)); exo.prepare(); exo.playWhenReady=true; playing=true }
    }

    MaterialTheme(colorScheme=darkColorScheme(primary=Blue,background=Bg,surface=Card,onSurface=WhiteText)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1B2B),Bg,Color(0xFF030811))))) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).background(Color.Black)) {
                        AndroidView(factory={ context -> PlayerView(context).apply { player=exo; useController=false; resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT } },modifier=Modifier.fillMaxSize(),update={ view -> view.player=exo })
                        if(showControls) {
                            Row(Modifier.align(Alignment.TopEnd).padding(12.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                                IconButton(onClick={soundOn=!soundOn; exo.volume=if(soundOn)1f else 0f}) { Icon(if(soundOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,null,tint=Color.White) }
                                IconButton(onClick={playerSettings=true}) { Icon(Icons.Default.Settings,null,tint=Color.White) }
                                IconButton(onClick={notice="Mode layar penuh akan tersedia pada pemutar penuh."}) { Icon(Icons.Default.Fullscreen,null,tint=Color.White) }
                            }
                            IconButton(onClick={ if(playing) exo.pause() else exo.play(); playing=!playing },modifier=Modifier.align(Alignment.Center)) {
                                Icon(if(playing) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled,null,tint=Color.White,modifier=Modifier.size(54.dp))
                            }
                        }

                    }
                    Row(Modifier.fillMaxWidth().height(78.dp).background(Header).padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text("SHOULD",modifier=Modifier.combinedClickable(onClick={},onLongClick={ctx.startActivity(Intent(ctx,AdminActivity::class.java))}),fontSize=28.sp,fontWeight=FontWeight.Black,color=Color(0xFF6ED5C3))
                        Text(" TV",fontSize=22.sp,fontWeight=FontWeight.Bold,color=Color(0xFF168DDF))
                        Spacer(Modifier.weight(1f))
                        Button(onClick={categoryPopup=true},shape=RoundedCornerShape(28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue),contentPadding=PaddingValues(horizontal=18.dp,vertical=10.dp)) {
                            Text(chosenCategory+"  ▾",fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        IconButton(onClick={notice="Layanan SHOULD TV aktif"}) { Icon(Icons.Default.PowerSettingsNew,null,tint=Color.Red,modifier=Modifier.size(30.dp)) }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=16.dp, vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        qualities.forEach { q ->
                            val active=chosenQuality==q
                            Box(Modifier.background(if(active) Blue else Color(0xFF252A32),RoundedCornerShape(13.dp)).clickable { chosenQuality=q }.padding(horizontal=22.dp,vertical=13.dp)) {
                                Text(q,color=if(active) Color.White else GreyText,fontWeight=FontWeight.SemiBold)
                            }
                        }
                    }
                    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(qualityChannels,key={it.id}) { ch ->
                            val active=current?.id==ch.id
                            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp).background(if(active) Color(0xCC155B91) else Card,RoundedCornerShape(20.dp)).border(1.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(20.dp))
                                .then(if(active) Modifier.border(2.dp,Color(0xFF087BFF),RoundedCornerShape(15.dp)) else Modifier)
                                .clickable { current=ch; showControls=true }.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                                if(ch.logo.isNotBlank()) AsyncImage(model=ch.logo,contentDescription=ch.name,modifier=Modifier.size(64.dp).background(Color.White,RoundedCornerShape(12.dp)).padding(3.dp))
                                else Box(Modifier.size(64.dp).background(Color(0xFF20384A),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) { Icon(Icons.Default.Tv,null,tint=Blue,modifier=Modifier.size(30.dp)) }
                                Spacer(Modifier.width(18.dp))
                                Text(ch.name,fontSize=18.sp,fontWeight=FontWeight.Bold,color=WhiteText,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Bg).padding(horizontal=0.dp, vertical=0.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Button(onClick={notice="Komunitas SHOULD TV"},modifier=Modifier.weight(1f).height(58.dp),shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { Text("Gabung Komunitas",fontWeight=FontWeight.Bold) }
                    Button(onClick={notice="Terima kasih atas dukunganmu"},modifier=Modifier.weight(1f).height(58.dp),shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),colors=ButtonDefaults.buttonColors(containerColor=Blue)) { Text("Saweria",fontWeight=FontWeight.Bold) }
                }
            }
        }
    }

    if(categoryPopup) {
        AlertDialog(onDismissRequest={categoryPopup=false},containerColor=Color(0xEE14283A),title={Text("Pilih Kategori",fontWeight=FontWeight.Bold,color=WhiteText)},
            text={ Column(Modifier.heightIn(max=470.dp).verticalScroll(rememberScrollState())) {
                (listOf(TvCategory("all","Semua","ALL"))+categories).forEach { cat ->
                    Row(Modifier.fillMaxWidth().clickable { chosenCategory=cat.name; categoryPopup=false }.padding(vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(cat.name,Modifier.weight(1f),fontWeight=FontWeight.Bold,color=WhiteText,fontSize=17.sp)
                        Text(cat.code,color=GreyText,fontWeight=FontWeight.Bold)
                    }
                    Divider(color=Color(0x334B6680))
                }
            } },confirmButton={TextButton(onClick={categoryPopup=false}){Text("Batal",color=WhiteText)}})
    }
    if(playerSettings) {
        AlertDialog(onDismissRequest={playerSettings=false},containerColor=Color(0xF20A1B2D),title={Text("Pengaturan",color=Color(0xFF168BFF),fontSize=23.sp)},
            text={Column {
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { listOf("VIDEO","SERVER","AUDIO","TEKS").forEach { t -> TextButton(onClick={settingsTab=t}) { Text(t,color=if(settingsTab==t) Blue else GreyText,fontWeight=FontWeight.Bold) } } }
                Divider(color=GreyText)
                when(settingsTab) {
                    "VIDEO" -> listOf("Otomatis","720p","360p").forEach { TextButton(onClick={notice="Kualitas: $it"}) { Text(it,color=WhiteText) } }
                    "SERVER" -> Text("Pilih server siaran dari sumber yang tersedia.",color=WhiteText)
                    "AUDIO" -> TextButton(onClick={soundOn=!soundOn}) { Text(if(soundOn)"Suara aktif" else "Suara mati",color=WhiteText) }
                    else -> Text("Teks siaran mengikuti sumber video.",color=WhiteText)
                }
            } },confirmButton={TextButton(onClick={playerSettings=false}){Text("Tutup")}})
    }
    if(versionPopup) {
        AlertDialog(onDismissRequest={versionPopup=false},containerColor=Color(0xF20A1B2D),
            title={Text("SHOULD TV 1.1.1",color=WhiteText,fontWeight=FontWeight.Bold)},
            text={Text("Nonton siaran TV dalam satu aplikasi. Pilih kategori dan saluran favoritmu.",color=GreyText)},
            confirmButton={TextButton(onClick={versionPopup=false}){Text("NANTI",color=Color(0xFFE13B78))}},
            dismissButton={TextButton(onClick={versionPopup=false}){Text("TUTUP",color=Color(0xFFE13B78))}}
        )
    }
    if(notice.isNotBlank()) AlertDialog(onDismissRequest={notice=""},title={Text("Informasi")},text={Text(notice)},confirmButton={TextButton(onClick={notice=""}){Text("OK")}})
}

private fun defaultCategories() = listOf(
    TvCategory("events","Events","LIVE"), TvCategory("indonesia","Indonesia","IN"),
    TvCategory("sports","Sports","SP"), TvCategory("kids","Kids","KI"),
    TvCategory("blockbuster","Blockbuster","BL"), TvCategory("knowledge","Knowledge","KN"),
    TvCategory("news","News","NE")
)
