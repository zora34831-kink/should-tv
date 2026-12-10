package com.shouldtv.app

import android.net.Uri
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.google.firebase.database.*

private val Night = Color(0xFF06101F)
private val Panel = Color(0xFF101E31)
private val Panel2 = Color(0xFF1A2B42)
private val Accent = Color(0xFF72B7F5)
private val Muted = Color(0xFF91A4BA)
private val Ink = Color(0xFFF2F6FC)

private data class TvChannel(val name: String, val url: String, val group: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ShouldTvApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShouldTvApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf("Beranda") }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Semua") }
    var channels by remember { mutableStateOf(emptyList<TvChannel>()) }
    var favorites by remember { mutableStateOf(setOf<String>()) }
    var selected by remember { mutableStateOf<TvChannel?>(null) }
    var message by remember { mutableStateOf("Menghubungkan ke layanan saluran...") }

    val remoteChannels = remember {
        FirebaseDatabase.getInstance("https://should-tv-6ac66-default-rtdb.asia-southeast1.firebasedatabase.app/").reference.child("channels")
    }
    DisposableEffect(remoteChannels) {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val loaded = snapshot.children.mapNotNull { item ->
                    val name = item.child("name").getValue(String::class.java) ?: return@mapNotNull null
                    val url = item.child("url").getValue(String::class.java) ?: return@mapNotNull null
                    val group = item.child("group").getValue(String::class.java) ?: "Lainnya"
                    TvChannel(name, url, group)
                }
                channels = loaded
                message = if (loaded.isEmpty()) "Belum ada saluran tersedia." else "${loaded.size} saluran tersinkron."
            }
            override fun onCancelled(error: DatabaseError) {
                message = "Gagal memuat saluran: ${error.message}"
            }
        }
        remoteChannels.addValueEventListener(listener)
        onDispose { remoteChannels.removeEventListener(listener) }
    }

    val importPlaylist = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val parsed = parsePlaylist(raw)
                channels = parsed
                category = "Semua"
                message = if (parsed.isEmpty()) "Tidak ada saluran yang terbaca." else "${parsed.size} saluran berhasil dimuat."
            }.onFailure { message = "Daftar siaran tidak dapat dibaca." }
        }
    }

    val categories = listOf("Semua") + channels.map { it.group }.distinct()
    val filtered = channels.filter { channel ->
        (category == "Semua" || channel.group == category) &&
        (tab != "Favorit" || favorites.contains(channel.url)) &&
        channel.name.contains(search, ignoreCase = true)
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Night, surface = Panel, primary = Accent,
        onBackground = Ink, onSurface = Ink, secondary = Muted
    )) {
        Scaffold(
            containerColor = Night,
            topBar = {
                Column(Modifier.fillMaxWidth().background(Night).padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).background(Accent.copy(alpha = .15f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.LiveTv, null, tint = Accent)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text("SHOULD TV", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                            Text("Hiburan dalam satu layar", color = Muted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { importPlaylist.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Default.PlaylistAdd, "Impor daftar", tint = Accent)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(when (tab) {
                        "Saluran" -> "Jelajahi saluran"
                        "Favorit" -> "Saluran favorit"
                        "Profil" -> "Pengaturan"
                        else -> "Selamat datang"
                    }, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text(if (tab == "Profil") "Atur pengalaman menonton Anda" else "Temukan tontonan pilihan hari ini", color = Muted, fontSize = 13.sp)
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf(
                        "Beranda" to Icons.Default.Home,
                        "Saluran" to Icons.Default.GridView,
                        "Favorit" to Icons.Default.Favorite,
                        "Profil" to Icons.Default.Person
                    ).forEach { (label, icon) ->
                        NavigationBarItem(
                            selected = tab == label,
                            onClick = { tab = label; search = "" },
                            icon = { Icon(icon, null) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Accent, selectedTextColor = Ink,
                                indicatorColor = Accent.copy(alpha = .14f),
                                unselectedIconColor = Muted, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 18.dp)) {
                if (tab == "Profil") {
                    Spacer(Modifier.height(12.dp))
                    ProfileItem(Icons.Default.Info, "Tentang SHOULD TV", "Versi aplikasi 1.1.0")
                    ProfileItem(Icons.Default.PlaylistAdd, "Sumber siaran", "Impor daftar M3U/M3U8") { importPlaylist.launch(arrayOf("*/*")) }
                    ProfileItem(Icons.Default.Security, "Privasi", "Siaran diputar langsung dari sumber pilihan")
                    ProfileItem(Icons.Default.Settings, "Pengaturan pemutar", "Pemutar video berbasis Media3")
                    ProfileItem(Icons.Default.AdminPanelSettings, "Masuk Admin", "Kelola saluran SHOULD TV") { context.startActivity(Intent(context, AdminActivity::class.java)) }
                } else {
                    if (tab == "Beranda") {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("SIARAN PILIHAN", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                Text(if (channels.isEmpty()) "Mulai dari daftar siaran Anda" else "${channels.size} saluran tersedia", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { importPlaylist.launch(arrayOf("*/*")) }) { Text("Impor M3U") }
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(142.dp).background(Panel, RoundedCornerShape(20.dp)).padding(18.dp)) {
                            Column(Modifier.align(Alignment.CenterStart)) {
                                Text("DUNIA HIBURAN", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                Spacer(Modifier.height(8.dp))
                                Text("Tonton siaran\nfavorit Anda.", fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                                Text("Tambahkan daftar siaran untuk memulai.", color = Muted, fontSize = 11.sp)
                            }
                            Icon(Icons.Default.Tv, null, tint = Accent.copy(alpha = .22f), modifier = Modifier.align(Alignment.CenterEnd).size(82.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Cari saluran...", color = Muted) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                        singleLine = true, shape = RoundedCornerShape(15.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent, unfocusedBorderColor = Panel2,
                            focusedContainerColor = Panel, unfocusedContainerColor = Panel
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { item ->
                            FilterChip(
                                selected = category == item, onClick = { category = item },
                                label = { Text(item) }, border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Accent.copy(alpha = .18f),
                                    selectedLabelColor = Accent,
                                    containerColor = Panel, labelColor = Muted
                                )
                            )
                        }
                    }
                    Text(message, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                    if (filtered.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.LiveTv, null, tint = Muted.copy(alpha = .6f), modifier = Modifier.size(42.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(if (channels.isEmpty()) "Belum ada daftar saluran" else "Saluran tidak ditemukan", fontWeight = FontWeight.SemiBold)
                                Text("Impor berkas M3U/M3U8 untuk menampilkan saluran.", color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { importPlaylist.launch(arrayOf("*/*")) }) { Text("Pilih daftar M3U") }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filtered, key = { it.url }) { channel ->
                                Row(
                                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp))
                                        .clickable { selected = channel }.padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(44.dp).background(Panel2, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Tv, null, tint = Accent)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(channel.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(channel.group, color = Muted, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = {
                                        favorites = if (favorites.contains(channel.url)) favorites - channel.url else favorites + channel.url
                                    }) {
                                        Icon(Icons.Default.Favorite, null, tint = if (favorites.contains(channel.url)) Color(0xFFFF718B) else Muted)
                                    }
                                    Icon(Icons.Default.PlayCircle, null, tint = Accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { channel ->
        val exo = remember(channel.url) { ExoPlayer.Builder(context).build() }
        DisposableEffect(exo) { onDispose { exo.release() } }
        LaunchedEffect(exo, channel.url) {
            exo.setMediaItem(MediaItem.fromUri(channel.url))
            exo.prepare()
            exo.playWhenReady = true
        }
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = Panel,
            title = { Text(channel.name, color = Ink) },
            text = {
                Column {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                        factory = { ctx -> PlayerView(ctx).apply { player = exo; useController = true } },
                        update = { it.player = exo }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Jika siaran tidak tersedia, periksa alamat sumber playlist.", color = Muted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Tutup") } }
        )
    }
}

@Composable
private fun ProfileItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, action: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .background(Panel, RoundedCornerShape(15.dp))
            .then(if (action != null) Modifier.clickable { action() } else Modifier)
            .padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent)
        Spacer(Modifier.width(13.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
    }
}

private fun parsePlaylist(text: String): List<TvChannel> {
    val output = mutableListOf<TvChannel>()
    var name = ""
    var group = "Lainnya"
    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            name = line.substringAfterLast(",", "Saluran").trim().ifBlank { "Saluran" }
            group = Regex("""group-title=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(line)?.groupValues?.getOrNull(1) ?: "Lainnya"
        } else if ((line.startsWith("https://") || line.startsWith("http://")) && line.isNotBlank()) {
            output += TvChannel(name.ifBlank { "Saluran ${output.size + 1}" }, line, group)
            name = ""
            group = "Lainnya"
        }
    }
    return output
}
