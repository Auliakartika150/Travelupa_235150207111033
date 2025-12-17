package com.example.travelupa

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.travelupa.ui.theme.TravelupaTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult



// --- DATA CLASS ---
data class TempatWisata(
    val nama: String = "",
    val deskripsi: String = "",
    val gambarUriString: String? = null,
    val gambarResId: Int? = null
)

sealed class Screen(val route: String) {
    object Greeting : Screen("greeting")
    object Login : Screen("login")
    object Register : Screen("register")
    object RekomendasiTempat : Screen("rekomendasi_tempat")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            FirebaseApp.initializeApp(this)
        } catch (e: Exception) {
            Log.e("Firebase", "Init failed", e)
        }

        val currentUser: FirebaseUser? = FirebaseAuth.getInstance().currentUser

        setContent {
            TravelupaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.White
                ) {
                    AppNavigation(currentUser)
                }
            }
        }
    }
}

fun saveImageLocally(context: Context, uri: Uri): String {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri)
        val fileName = "img_${System.currentTimeMillis()}.jpg"
        val file = File(context.filesDir, fileName)
        inputStream?.use { input ->
            file.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        file.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
        ""
    }
}

fun uploadImageToFirestore(
    firestore: FirebaseFirestore,
    context: Context,
    gambarUri: Uri,
    tempatWisata: TempatWisata,
    onSuccess: (TempatWisata) -> Unit,
    onFailure: (Exception) -> Unit
) {

    CoroutineScope(Dispatchers.IO).launch {
        try {
            val localPath = saveImageLocally(context, gambarUri)

            if (localPath.isEmpty()) {
                CoroutineScope(Dispatchers.Main).launch {
                    onFailure(Exception("Gagal menyimpan gambar ke penyimpanan lokal"))
                }
                return@launch
            }

            val database = AppDatabase.getDatabase(context)
            val newImageEntity = ImageEntity(
                localPath = localPath,
                tempatWisataId = tempatWisata.nama
            )
            database.imageDao().insert(newImageEntity)

            val updatedTempat = tempatWisata.copy(gambarUriString = localPath)

            firestore.collection("tempat_wisata")
                .document(updatedTempat.nama)
                .set(updatedTempat)
                .addOnSuccessListener {
                    // Kembali ke UI thread untuk update tampilan
                    CoroutineScope(Dispatchers.Main).launch {
                        onSuccess(updatedTempat)
                    }
                }
                .addOnFailureListener { e ->
                    CoroutineScope(Dispatchers.Main).launch {
                        onFailure(e)
                    }
                }

        } catch (e: Exception) {
            // Tangkap error jika ada masalah saat akses Room
            CoroutineScope(Dispatchers.Main).launch {
                onFailure(e)
            }
        }
    }
}

@Composable
fun AppNavigation(currentUser: FirebaseUser?) {
    val navController = rememberNavController()

    val startDestination = Screen.Greeting.route

    NavHost(navController = navController, startDestination = startDestination) {

        // 1. Halaman Greeting (Sapaan)
        composable(Screen.Greeting.route) {
            GreetingScreen(
                onStart = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Greeting.route) { inclusive = true }
                    }
                }
            )
        }

        // 2. Halaman Login
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    // Jika login sukses, masuk ke Home dan hapus history login
                    navController.navigate(Screen.RekomendasiTempat.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = {
                    // Navigasi ke halaman Register
                    navController.navigate(Screen.Register.route)
                }
            )
        }

        // 3. Halaman Register
        composable(Screen.Register.route) {
            RegisterScreen(
                onRegisterSuccess = {
                    // Jika register sukses, masuk ke Home
                    navController.navigate(Screen.RekomendasiTempat.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onBackToLogin = {
                    navController.popBackStack() // Kembali ke layar sebelumnya
                }
            )
        }

        // 4. Halaman Home (Rekomendasi Tempat)
        composable(Screen.RekomendasiTempat.route) {
            RekomendasiTempatScreen(
                onBackToLogin = {
                    // LOGIKA LOGOUT (Sesuai Gambar)
                    FirebaseAuth.getInstance().signOut() // Keluar dari Firebase

                    // Kembali ke halaman Login & hapus history Home
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.RekomendasiTempat.route) { inclusive = true }
                    }
                }
            )
        }
    }
}

fun deleteTempatWisata(
    context: Context,
    firestore: FirebaseFirestore,
    tempat: TempatWisata,
    onSuccess: () -> Unit,
    onFailure: (Exception) -> Unit
) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            // 1. HAPUS FILE FISIK (Hemat Memori HP)
            if (!tempat.gambarUriString.isNullOrEmpty()) {
                val file = File(tempat.gambarUriString)
                if (file.exists()) {
                    file.delete()
                }
            }

            // 2. HAPUS DATA DI ROOM (Database Lokal)
            val database = AppDatabase.getDatabase(context)
            database.imageDao().deleteByTempatId(tempat.nama)

            // 3. HAPUS DATA DI FIREBASE (Cloud)
            firestore.collection("tempat_wisata")
                .document(tempat.nama) // Hapus dokumen sesuai namanya
                .delete()
                .addOnSuccessListener {
                    CoroutineScope(Dispatchers.Main).launch {
                        onSuccess()
                    }
                }
                .addOnFailureListener { e ->
                    CoroutineScope(Dispatchers.Main).launch {
                        onFailure(e)
                    }
                }

        } catch (e: Exception) {
            CoroutineScope(Dispatchers.Main).launch {
                onFailure(e)
            }
        }
    }
}


@Composable
fun GreetingScreen(
    onStart: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Selamat Datang di Travelupa!",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Solusi buat kamu yang lupa kemana-mana",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
        }

        Button(
            onClick = onStart,
            modifier = Modifier
                .width(360.dp)
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            Text(text = "Mulai")
        }
    }
}

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit // Parameter navigasi ke register
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Login", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (email.isBlank() || password.isBlank()) return@Button
                isLoading = true
                coroutineScope.launch {
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
                        }
                        isLoading = false
                        onLoginSuccess()
                    } catch (e: Exception) {
                        isLoading = false
                        errorMessage = "Login gagal: ${e.localizedMessage}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !isLoading
        ) {
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White) else Text("Login")
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }

        // Tombol Pindah ke Register
        TextButton(onClick = onNavigateToRegister) {
            Text("Belum punya akun? Daftar disini")
        }
    }
}

// --- REGISTER SCREEN (KODE BARU) ---
@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Registrasi Akun", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = confirmPassword, onValueChange = { confirmPassword = it },
            label = { Text("Konfirmasi Password") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (email.isBlank() || password.isBlank()) {
                    errorMessage = "Mohon isi semua data"
                    return@Button
                }
                if (password != confirmPassword) {
                    errorMessage = "Password tidak sama"
                    return@Button
                }
                if (password.length < 6) {
                    errorMessage = "Password minimal 6 karakter"
                    return@Button
                }

                isLoading = true
                coroutineScope.launch {
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).await()
                        }
                        isLoading = false
                        onRegisterSuccess()
                    } catch (e: Exception) {
                        isLoading = false
                        errorMessage = "Registrasi gagal: ${e.localizedMessage}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !isLoading
        ) {
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White) else Text("Daftar")
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }

        TextButton(onClick = onBackToLogin) {
            Text("Sudah punya akun? Login")
        }
    }
}

// --- REKOMENDASI TEMPAT SCREEN ---
@Composable
fun RekomendasiTempatScreen(onBackToLogin: () -> Unit) {
    val firestore = FirebaseFirestore.getInstance()
    val context = LocalContext.current
    var daftarTempatWisata by remember { mutableStateOf(listOf<TempatWisata>()) }
    var showTambahDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        firestore.collection("tempat_wisata")
            .addSnapshotListener { snapshot, e ->
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { it.toObject(TempatWisata::class.java) }
                    daftarTempatWisata = items
                }
            }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showTambahDialog = true }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Filled.Add, contentDescription = "Tambah")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .padding(16.dp)
                .fillMaxSize() // Memastikan Column mengisi layar
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daftar Wisata", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onBackToLogin) { Text("Logout") }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f)
            ) {
                items(daftarTempatWisata) { tempat ->
                    TempatItemEditable(tempat = tempat, onDelete = {})
                }
            }
        }
    }

    if (showTambahDialog) {
        TambahTempatWisataDialog(
            firestore = firestore,
            context = context,
            onDismiss = { showTambahDialog = false },
            onTambah = { _, _, _ -> showTambahDialog = false }
        )
    }
}

@Composable
fun TempatItemEditable(tempat: TempatWisata, onDelete: () -> Unit) {
    val firestore = FirebaseFirestore.getInstance()
    val context = LocalContext.current // Context diperlukan untuk akses Room & File
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        elevation = CardDefaults.cardElevation(4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // --- BAGIAN GAMBAR ---
            if (tempat.gambarUriString != null) {
                val imgFile = File(tempat.gambarUriString)
                Image(
                    painter = rememberAsyncImagePainter(model = imgFile),
                    contentDescription = tempat.nama,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentScale = ContentScale.Crop
                )
            } else if (tempat.gambarResId != null) {
                Image(
                    painter = painterResource(id = tempat.gambarResId),
                    contentDescription = tempat.nama,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.LightGray))
            }

            // --- BAGIAN TEXT & MENU ---
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.align(Alignment.CenterStart)) {
                    Text(
                        text = tempat.nama,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Text(
                        text = tempat.deskripsi,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                // Tombol Titik Tiga (Menu)
                IconButton(
                    onClick = { expanded = true },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }

                // Dropdown Menu
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Hapus") },
                        onClick = {
                            expanded = false

                            // MEMANGGIL FUNGSI HAPUS KOMPLIT (Firestore + Room + File)
                            deleteTempatWisata(
                                context = context,
                                firestore = firestore,
                                tempat = tempat,
                                onSuccess = {
                                    Toast.makeText(context, "Data berhasil dihapus", Toast.LENGTH_SHORT).show()
                                    onDelete() // Refresh tampilan daftar
                                },
                                onFailure = { e ->
                                    Toast.makeText(context, "Gagal menghapus: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}


@Composable
fun TambahTempatWisataDialog(
    firestore: FirebaseFirestore,
    context: Context,
    onDismiss: () -> Unit,
    onTambah: (String, String, String?) -> Unit
) {
    var nama by remember { mutableStateOf("") }
    var deskripsi by remember { mutableStateOf("") }
    var gambarUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    // 1. Launcher Galeri
    val gambarLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri: Uri? ->
        gambarUri = uri
    }

    // 2. Launcher Kamera
    val cameraLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val uri = saveBitmapToUri(context, bitmap)
            gambarUri = uri
        }
    }

    // 3. Launcher Izin (BARU: Untuk meminta izin kamera)
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // Jika diizinkan, langsung buka kamera
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                Toast.makeText(context, "Kamera tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Izin kamera ditolak", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Tempat Wisata Baru") },
        text = {
            Column {
                TextField(value = nama, onValueChange = { nama = it }, label = { Text("Nama Tempat") }, enabled = !isUploading)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(value = deskripsi, onValueChange = { deskripsi = it }, label = { Text("Deskripsi") }, enabled = !isUploading)
                Spacer(modifier = Modifier.height(8.dp))

                // Preview Gambar
                gambarUri?.let { uri ->
                    Image(
                        painter = rememberAsyncImagePainter(model = uri),
                        contentDescription = "Preview",
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                // Tombol Pilihan
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { gambarLauncher.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        enabled = !isUploading
                    ) {
                        Text("Galeri")
                    }

                    // TOMBOL KAMERA YANG SUDAH DIPERBAIKI
                    Button(
                        onClick = {
                            // Cek Izin Dulu Sebelum Buka Kamera
                            val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                                // Sudah punya izin, buka kamera
                                try {
                                    cameraLauncher.launch(null)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Kamera error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                // Belum punya izin, minta dulu
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isUploading
                    ) {
                        Text("Kamera")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nama.isNotBlank() && deskripsi.isNotBlank() && gambarUri != null) {
                        isUploading = true
                        val tempatWisata = TempatWisata(nama, deskripsi)
                        uploadImageToFirestore(
                            firestore, context, gambarUri!!, tempatWisata,
                            onSuccess = { uploaded ->
                                isUploading = false
                                onTambah(nama, deskripsi, uploaded.gambarUriString)
                                onDismiss()
                                Toast.makeText(context, "Berhasil!", Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { isUploading = false }
                        )
                    } else {
                        Toast.makeText(context, "Lengkapi data", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = !isUploading
            ) {
                if (isUploading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White) else Text("Simpan")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss, enabled = !isUploading) { Text("Batal") }
        }
    )
}

