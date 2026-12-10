package com.shouldtv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

private val AdminBg=Color(0xFF07111F)
private val AdminCard=Color(0xAA1B3044)
private val AdminBlue=Color(0xFF078DB8)
private val AdminMuted=Color(0xFF9AABBE)
private const val ADMIN_EMAIL="zora24jb@gmail.com"
private const val ADMIN_DB="https://should-tv-6ac66-default-rtdb.asia-southeast1.firebasedatabase.app/"
private data class AdminChannel(val id:String,val name:String,val url:String,val group:String,val logo:String,val quality:String)
private data class AdminCategory(val id:String,val name:String,val code:String)

class AdminActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{AdminScreen{finish()}}}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminScreen(onBack:()->Unit){
    val auth= remember{FirebaseAuth.getInstance()}
    val root= remember{FirebaseDatabase.getInstance(ADMIN_DB).reference}
    val channelsRef=root.child("channels")
    val categoriesRef=root.child("categories")
    var password by remember{mutableStateOf("")}
    var signed by remember{mutableStateOf(auth.currentUser?.email==ADMIN_EMAIL)}
    var busy by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var channels by remember{mutableStateOf(emptyList<AdminChannel>())}
    var categories by remember{mutableStateOf(emptyList<AdminCategory>())}
    var name by remember{mutableStateOf("")}; var url by remember{mutableStateOf("")}
    var group by remember{mutableStateOf("Indonesia")}; var logo by remember{mutableStateOf("")}
    var quality by remember{mutableStateOf("TV")}; var editId by remember{mutableStateOf<String?>(null)}
    var catName by remember{mutableStateOf("")}; var catCode by remember{mutableStateOf("")}; var editCatId by remember{mutableStateOf<String?>(null)}
    var communityUrl by remember{mutableStateOf("")}; var donationUrl by remember{mutableStateOf("")}
    var savingLinks by remember{mutableStateOf(false)}

    DisposableEffect(signed){
        if(!signed)return@DisposableEffect onDispose{}
        val ch=object:ValueEventListener{
            override fun onDataChange(s:DataSnapshot){channels=s.children.mapNotNull{n->
                val id=n.key?:return@mapNotNull null
                val nm=n.child("name").getValue(String::class.java)?:return@mapNotNull null
                val u=n.child("url").getValue(String::class.java)?:return@mapNotNull null
                AdminChannel(id,nm,u,n.child("group").getValue(String::class.java)?:"Indonesia",
                    n.child("logo").getValue(String::class.java)?:"",n.child("quality").getValue(String::class.java)?:"TV")
            }}
            override fun onCancelled(e:DatabaseError){notice=e.message}
        }
        val ca=object:ValueEventListener{
            override fun onDataChange(s:DataSnapshot){
                categories=s.children.mapNotNull{n->val id=n.key?:return@mapNotNull null
                    val nm=n.child("name").getValue(String::class.java)?:return@mapNotNull null
                    AdminCategory(id,nm,n.child("code").getValue(String::class.java)?:nm.take(2).uppercase())}
                if(categories.isEmpty()) seedCategories(categoriesRef)
            }
            override fun onCancelled(e:DatabaseError){notice=e.message}
        }
        val settings=object:ValueEventListener{
            override fun onDataChange(s:DataSnapshot){communityUrl=s.child("communityUrl").getValue(String::class.java)?:"";donationUrl=s.child("donationUrl").getValue(String::class.java)?:""}
            override fun onCancelled(e:DatabaseError){notice=e.message}
        }
        channelsRef.addValueEventListener(ch);categoriesRef.addValueEventListener(ca);root.child("settings").addValueEventListener(settings)
        onDispose{channelsRef.removeEventListener(ch);categoriesRef.removeEventListener(ca);root.child("settings").removeEventListener(settings)}
    }

    MaterialTheme(colorScheme=darkColorScheme(primary=AdminBlue,background=AdminBg,surface=AdminCard,onSurface=Color.White)){
        Scaffold(containerColor=AdminBg,topBar={TopAppBar(title={Text("PENGELOLA SHOULD TV",fontWeight=FontWeight.Bold,fontSize=18.sp)},
            navigationIcon={TextButton(onClick=onBack){Text("Kembali")}},
            colors=TopAppBarDefaults.topAppBarColors(containerColor=AdminBg,titleContentColor=Color.White))}){pad->
            if(!signed){
                Column(Modifier.fillMaxSize().padding(pad).padding(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    Icon(Icons.Default.Lock,null,tint=AdminBlue,modifier=Modifier.size(42.dp))
                    Text("Masuk Admin",fontSize=25.sp,fontWeight=FontWeight.Bold)
                    Text("Masuk menggunakan akun pengelola yang terdaftar.",color=AdminMuted)
                    Text(ADMIN_EMAIL,color=AdminBlue)
                    OutlinedTextField(password,{password=it},label={Text("Kata sandi")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),modifier=Modifier.fillMaxWidth())
                    Button(onClick={busy=true;auth.signInWithEmailAndPassword(ADMIN_EMAIL,password).addOnCompleteListener{busy=false
                        if(it.isSuccessful&&auth.currentUser?.email==ADMIN_EMAIL){signed=true;password=""}else notice=it.exception?.localizedMessage?:"Login gagal"}},enabled=!busy&&password.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text(if(busy)"Memeriksa..." else "Masuk")}
                }
            }else{
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF10263A),AdminBg,Color(0xFF030811)))).padding(pad).padding(horizontal=16.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Kelola seluruh siaran",fontSize=23.sp,fontWeight=FontWeight.Bold);Text("${channels.size} saluran • ${categories.size} kategori",color=AdminMuted,fontSize=12.sp)}
                        TextButton(onClick={auth.signOut();signed=false}){Text("Keluar")}}
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=24.dp)){
                        item{
                            Column(Modifier.fillMaxWidth().background(AdminCard,RoundedCornerShape(20.dp)).border(1.dp,Color.White.copy(alpha=.16f),RoundedCornerShape(20.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                Text("Tautan aplikasi",fontWeight=FontWeight.Bold,fontSize=18.sp)
                                OutlinedTextField(communityUrl,{communityUrl=it},label={Text("Tautan komunitas")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(donationUrl,{donationUrl=it},label={Text("Tautan Saweria")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                Button(onClick={
                                    if((communityUrl.isNotBlank()&&!communityUrl.startsWith("https://")&&!communityUrl.startsWith("http://"))||(donationUrl.isNotBlank()&&!donationUrl.startsWith("https://")&&!donationUrl.startsWith("http://"))) notice="Tautan harus diawali https:// atau http://"
                                    else {savingLinks=true;root.child("settings").updateChildren(mapOf("communityUrl" to communityUrl.trim(),"donationUrl" to donationUrl.trim())).addOnSuccessListener{savingLinks=false;notice="Tautan berhasil disimpan"}.addOnFailureListener{savingLinks=false;notice=it.localizedMessage?:"Gagal menyimpan tautan"}}
                                },enabled=!savingLinks,modifier=Modifier.fillMaxWidth()){Text(if(savingLinks)"Menyimpan..." else "Simpan tautan")}
                            }
                        }
                        item{
                            Column(Modifier.fillMaxWidth().background(AdminCard,RoundedCornerShape(20.dp)).border(1.dp,Color.White.copy(alpha=.16f),RoundedCornerShape(20.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                Text("Daftar channel resmi",fontWeight=FontWeight.Bold,fontSize=18.sp)
                                Text("Tambahkan pintasan ke halaman siaran resmi. Beberapa penyedia akan terbuka melalui browser dan mungkin memerlukan akun atau aplikasi mereka.",color=AdminMuted,fontSize=12.sp)
                                Button(onClick={seedOfficialChannels(channelsRef){notice=it}},modifier=Modifier.fillMaxWidth()){Text("Tambahkan channel resmi Indonesia")}
                            }
                        }
                        item{
                            Column(Modifier.fillMaxWidth().background(AdminCard,RoundedCornerShape(20.dp)).border(1.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(20.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                Text(if(editCatId==null)"Tambah kategori" else "Ubah kategori",fontWeight=FontWeight.Bold,fontSize=18.sp)
                                OutlinedTextField(catName,{catName=it},label={Text("Nama kategori (mis. Sports, Kids)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(catCode,{catCode=it},label={Text("Kode kategori (mis. SP, KI)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    Button(onClick={if(catName.isBlank())notice="Nama kategori wajib diisi" else{
                                        val ref=editCatId?.let{categoriesRef.child(it)}?:categoriesRef.push()
                                        ref.setValue(mapOf("name" to catName.trim(),"code" to catCode.trim().ifBlank{catName.take(2).uppercase()}))
                                            .addOnSuccessListener{notice="Kategori tersimpan";catName="";catCode="";editCatId=null}
                                            .addOnFailureListener{notice=it.localizedMessage?:"Gagal menyimpan kategori"}
                                    }}){Text("Simpan kategori")}
                                    if(editCatId!=null)TextButton(onClick={editCatId=null;catName="";catCode=""}){Text("Batal")}
                                }
                                categories.forEach{c->Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(c.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                                    Text(c.code,color=AdminMuted)
                                    IconButton(onClick={editCatId=c.id;catName=c.name;catCode=c.code}){Icon(Icons.Default.Edit,null,tint=AdminBlue)}
                                    IconButton(onClick={categoriesRef.child(c.id).removeValue().addOnSuccessListener{notice="Kategori dihapus"}}){Icon(Icons.Default.Delete,null,tint=Color(0xFFFF7185))}
                                }}
                            }
                        }
                        item{
                            Column(Modifier.fillMaxWidth().background(AdminCard,RoundedCornerShape(16.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                Text(if(editId==null)"Tambah saluran" else "Ubah saluran",fontWeight=FontWeight.Bold,fontSize=18.sp)
                                OutlinedTextField(name,{name=it},label={Text("Nama saluran")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(group,{group=it},label={Text("Kategori saluran (harus sesuai nama kategori)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(url,{url=it},label={Text("Alamat streaming")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(logo,{logo=it},label={Text("Tautan logo (opsional)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                OutlinedTextField(quality,{quality=it},label={Text("Jenis kualitas: TV / TV SD / TV HD")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    Button(onClick={if(name.isBlank()||group.isBlank()||!(url.startsWith("https://")||url.startsWith("http://")))notice="Isi nama, kategori, dan alamat http/https" else{
                                        val ref=editId?.let{channelsRef.child(it)}?:channelsRef.push()
                                        ref.setValue(mapOf("name" to name.trim(),"group" to group.trim(),"url" to url.trim(),"logo" to logo.trim(),"quality" to quality.trim().ifBlank{"TV"}))
                                            .addOnSuccessListener{notice="Saluran tersimpan";editId=null;name="";url="";logo="";group="Indonesia";quality="TV"}
                                            .addOnFailureListener{notice=it.localizedMessage?:"Gagal menyimpan saluran"}
                                    }}){Text("Simpan saluran")}
                                    if(editId!=null)TextButton(onClick={editId=null;name="";url="";logo=""}){Text("Batal")}
                                }
                            }
                        }
                        item{Text("DAFTAR SALURAN",color=AdminMuted,fontWeight=FontWeight.Bold)}
                        items(channels,key={it.id}){c->Row(Modifier.fillMaxWidth().background(AdminCard,RoundedCornerShape(18.dp)).border(1.dp,Color.White.copy(alpha=.14f),RoundedCornerShape(18.dp)).padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text(c.name,fontWeight=FontWeight.Bold);Text("${c.group} • ${c.quality}",color=AdminMuted,fontSize=11.sp)}
                            IconButton(onClick={editId=c.id;name=c.name;group=c.group;url=c.url;logo=c.logo;quality=c.quality}){Icon(Icons.Default.Edit,null,tint=AdminBlue)}
                            IconButton(onClick={channelsRef.child(c.id).removeValue().addOnSuccessListener{notice="Saluran dihapus"}}){Icon(Icons.Default.Delete,null,tint=Color(0xFFFF7185))}
                        }}
                    }
                    if(notice.isNotBlank())Text(notice,color=AdminBlue,fontSize=12.sp,modifier=Modifier.padding(vertical=8.dp))
                }
            }
        }
    }
}

private fun seedCategories(ref:DatabaseReference){
    val defaults=listOf("Events" to "LIVE","Indonesia" to "IN","Sports" to "SP","Kids" to "KI","Blockbuster" to "BL","Knowledge" to "KN","News" to "NE")
    defaults.forEach{(n,c)->ref.child(n.lowercase()).setValue(mapOf("name" to n,"code" to c))}
}


private fun seedOfficialChannels(ref:DatabaseReference,onDone:(String)->Unit){
    val items=listOf(
        Triple("tvri-nasional","TVRI Nasional","https://klik.tvri.go.id/"),
        Triple("trans-tv","Trans TV","https://www.transtv.co.id/live"),
        Triple("trans7","Trans7","https://www.trans7.co.id/live-streaming"),
        Triple("metro-tv","Metro TV","https://www.metrotvnews.com/live"),
        Triple("kompas-tv","Kompas TV","https://www.kompas.tv/live"),
        Triple("tvone","tvOne","https://www.tvonenews.com/live"),
        Triple("inews","iNews","https://www.inews.id/streaming"),
        Triple("rcti","RCTI+ / RCTI","https://www.rctiplus.com/tv/rcti")
    )
    var pending=items.size
    var added=0
    items.forEach{(id,name,url)->
        ref.child(id).get().addOnSuccessListener{snapshot->
            if(!snapshot.exists()){
                ref.child(id).setValue(mapOf("name" to name,"group" to "Indonesia","url" to url,"logo" to "","quality" to "TV"))
                    .addOnSuccessListener{added++}
                    .addOnCompleteListener{pending--;if(pending==0)onDone("$added channel resmi ditambahkan. Tautan halaman dibuka melalui browser, bukan stream langsung.")}
            }else{pending--;if(pending==0)onDone("$added channel baru ditambahkan; channel yang sudah ada dilewati.")}
        }.addOnFailureListener{pending--;if(pending==0)onDone("Sebagian channel gagal ditambahkan. Periksa koneksi dan izin Firebase.")}
    }
}
