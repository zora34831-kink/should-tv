package com.shouldtv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

private val AdminBg = Color(0xFF06101F)
private val AdminCard = Color(0xFF101E31)
private val AdminAccent = Color(0xFF72B7F5)
private val AdminMuted = Color(0xFF91A4BA)
private const val ADMIN_EMAIL = "zora24jb@gmail.com"
private const val DATABASE_URL = "https://should-tv-6ac66-default-rtdb.asia-southeast1.firebasedatabase.app/"
private data class AdminChannel(val id: String, val name: String, val url: String, val group: String)

class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AdminScreen(onBack = { finish() }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminScreen(onBack: () -> Unit) {
    val auth = remember { FirebaseAuth.getInstance() }
    val channelsRef = remember { FirebaseDatabase.getInstance(DATABASE_URL).reference.child("channels") }
    var password by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(auth.currentUser?.email == ADMIN_EMAIL) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var channels by remember { mutableStateOf(emptyList<AdminChannel>()) }
    var editId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("Umum") }

    DisposableEffect(channelsRef, signedIn) {
        if (!signedIn) return@DisposableEffect onDispose { }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                channels = snapshot.children.mapNotNull { node ->
                    val id = node.key ?: return@mapNotNull null
                    val n = node.child("name").getValue(String::class.java) ?: return@mapNotNull null
                    val u = node.child("url").getValue(String::class.java) ?: return@mapNotNull null
                    val g = node.child("group").getValue(String::class.java) ?: "Umum"
                    AdminChannel(id, n, u, g)
                }
            }
            override fun onCancelled(error: DatabaseError) { notice = "Gagal memuat: ${error.message}" }
        }
        channelsRef.addValueEventListener(listener)
        onDispose { channelsRef.removeEventListener(listener) }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = AdminBg, surface = AdminCard, primary = AdminAccent, onSurface = Color.White)) {
        Scaffold(containerColor = AdminBg, topBar = {
            TopAppBar(title = { Text("ADMIN SHOULD TV", fontWeight = FontWeight.Bold) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AdminBg, titleContentColor = Color.White))
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!signedIn) {
                    Icon(Icons.Default.Lock, null, tint = AdminAccent, modifier = Modifier.size(38.dp))
                    Text("Masuk pengelola", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Gunakan akun admin yang telah dibuat di Firebase Authentication.", color = AdminMuted, fontSize = 12.sp)
                    Text(ADMIN_EMAIL, color = AdminAccent)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Kata sandi") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        if (password.isBlank()) notice = "Masukkan kata sandi akun admin."
                        else {
                            busy = true
                            auth.signInWithEmailAndPassword(ADMIN_EMAIL, password).addOnCompleteListener { task ->
                                busy = false
                                if (task.isSuccessful && auth.currentUser?.email == ADMIN_EMAIL) {
                                    signedIn = true; password = ""; notice = "Berhasil masuk."
                                } else notice = task.exception?.localizedMessage ?: "Login admin gagal."
                            }
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Memeriksa..." else "Masuk Admin") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Pengelolaan saluran", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("${channels.size} saluran tersimpan dan tersinkron", color = AdminMuted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { auth.signOut(); signedIn = false }) { Text("Keluar") }
                    }
                    Column(Modifier.fillMaxWidth().background(AdminCard, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (editId == null) "Tambah saluran" else "Ubah saluran", fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama saluran") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = group, onValueChange = { group = it }, label = { Text("Kategori") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Tautan streaming") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (name.isBlank() || group.isBlank() || !(url.startsWith("https://") || url.startsWith("http://"))) notice = "Lengkapi nama, kategori, dan tautan http/https."
                                else {
                                    val payload = mapOf("name" to name.trim(), "group" to group.trim(), "url" to url.trim())
                                    val target = editId?.let { channelsRef.child(it) } ?: channelsRef.push()
                                    target.setValue(payload).addOnSuccessListener {
                                        notice = "Saluran berhasil disimpan."
                                        editId = null; name = ""; url = ""; group = "Umum"
                                    }.addOnFailureListener { notice = "Gagal menyimpan: ${it.localizedMessage}" }
                                }
                            }) { Text("Simpan") }
                            if (editId != null) OutlinedButton(onClick = { editId = null; name = ""; url = ""; group = "Umum" }) { Text("Batal") }
                        }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(channels, key = { it.id }) { item ->
                            Row(Modifier.fillMaxWidth().background(AdminCard, RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Tv, null, tint = AdminAccent)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold)
                                    Text(item.group, color = AdminMuted, fontSize = 11.sp)
                                }
                                IconButton(onClick = { editId = item.id; name = item.name; url = item.url; group = item.group }) { Icon(Icons.Default.Edit, "Ubah", tint = AdminAccent) }
                                IconButton(onClick = { channelsRef.child(item.id).removeValue().addOnSuccessListener { notice = "Saluran dihapus." }.addOnFailureListener { notice = "Gagal menghapus: ${it.localizedMessage}" } }) { Icon(Icons.Default.Delete, "Hapus", tint = Color(0xFFFF7788)) }
                            }
                        }
                    }
                }
                if (notice.isNotBlank()) Text(notice, color = AdminAccent, fontSize = 12.sp)
            }
        }
    }
}
