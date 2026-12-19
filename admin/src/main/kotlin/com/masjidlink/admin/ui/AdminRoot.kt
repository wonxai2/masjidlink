package com.masjidlink.admin.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.masjidlink.admin.ui.LoginViewModel.UiState
import com.masjidlink.core.model.Undangan
import java.time.ZoneId

@Composable
fun AdminRoot() {
    val loginVm: LoginViewModel = hiltViewModel()
    val login by loginVm.ui.collectAsState()
    val context = LocalContext.current

    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { hasil ->
        try {
            val akun = GoogleSignIn.getSignedInAccountFromIntent(hasil.data).getResult(ApiException::class.java)
            val token = akun.idToken
            if (token == null) loginVm.galatGoogle("Gagal masuk dengan Google. Coba lagi.")
            else loginVm.masukDenganGoogle(token)
        } catch (e: ApiException) {
            // 12501 = pengguna membatalkan; tidak perlu pesan galat.
            if (e.statusCode != 12501) loginVm.galatGoogle("Gagal masuk dengan Google (kode ${e.statusCode}). Coba lagi atau masuk dengan email.")
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (val s = login) {
            is UiState.Muat -> Pemuat("Memuat...")
            is UiState.BelumMasuk, is UiState.Sibuk, is UiState.Galat, is UiState.Info -> {
                val pengguna = (s as? UiState.SudahMasuk)?.pengguna
                if (pengguna != null) Unit else LoginScreen(
                    state = s,
                    onMasuk = loginVm::masukDenganEmail,
                    onDaftar = loginVm::daftarDenganEmail,
                    onGoogle = {
                        val id = idKlienGoogle(context)
                        if (id == null) {
                            loginVm.galatGoogle("Masuk dengan Google belum disiapkan di aplikasi ini. Gunakan email dan sandi, atau hubungi pengembang.")
                        } else {
                            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestIdToken(id).requestEmail().build()
                            googleLauncher.launch(GoogleSignIn.getClient(context, gso).signInIntent)
                        }
                    },
                    onResetSandi = loginVm::resetSandi,
                    onTutupPesan = loginVm::hapusPesan,
                )
            }
            is UiState.SudahMasuk -> {
                if (!s.pengguna.emailTerverifikasi) {
                    VerifikasiEmailScreen(
                        email = s.pengguna.email, state = s,
                        onKirimUlang = loginVm::kirimUlangVerifikasi,
                        onSudahVerifikasi = loginVm::periksaVerifikasi,
                        onKeluar = loginVm::keluar,
                        onTutupPesan = loginVm::hapusPesan,
                    )
                } else {
                    AreaPengurus(onKeluar = loginVm::keluar)
                }
            }
        }
    }
}

/** Id klien web untuk Google Sign-In; null bila google-services.json belum dipasang. */
private fun idKlienGoogle(context: Context): String? {
    val res = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    return if (res == 0) null else context.getString(res).takeIf { it.isNotBlank() }
}

@Composable
internal fun Pemuat(keterangan: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator()
        Text(keterangan, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

@SuppressLint("MissingPermission")
private fun ambilLokasi(context: Context, hasil: (Pair<Double, Double>?) -> Unit) {
    LocationServices.getFusedLocationProviderClient(context)
        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
        .addOnSuccessListener { loc -> hasil(loc?.let { it.latitude to it.longitude }) }
        .addOnFailureListener { hasil(null) }
}

@Composable
private fun AreaPengurus(onKeluar: () -> Unit) {
    val masjidVm: MasjidViewModel = hiltViewModel()
    val m by masjidVm.ui.collectAsState()
    val context = LocalContext.current
    val nav = rememberNavController()
    val bannerVm: UpdateBannerViewModel = hiltViewModel()
    val statusUpdate by bannerVm.status.collectAsState()

    var lokasiGps by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var mencariLokasi by remember { mutableStateOf(false) }
    var lihatMonitoring by remember { mutableStateOf(false) }

    fun cariLokasi() {
        mencariLokasi = true
        ambilLokasi(context) { hasil ->
            mencariLokasi = false
            if (hasil == null) masjidVm.tampilkanGalat("Lokasi tidak ditemukan. Aktifkan GPS di pengaturan HP, atau isi koordinat sendiri.")
            else lokasiGps = hasil
        }
    }

    val izinLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { izin ->
        if (izin.values.any { it }) cariLokasi()
        else masjidVm.tampilkanGalat("Izin lokasi ditolak. Anda tetap bisa mengisi koordinat sendiri.")
    }
    val gunakanGps = {
        izinLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    if (m.memuat) { Pemuat("Memuat data masjid..."); return }

    val masjid = m.masjid
    if (masjid == null) {
        val superadminTanpaMasjid = UpdateTvLogic.superadmin(m.pengguna?.email, m.pengguna?.emailTerverifikasi == true)
        if (lihatMonitoring && superadminTanpaMasjid) {
            val vm: MonitoringViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            MonitoringScreen(state = s, onTutupPesan = vm::hapusPesan, onKembali = { lihatMonitoring = false })
            return
        }
        Column(Modifier.fillMaxSize()) {
            if (m.undangan.isNotEmpty()) {
                DaftarUndangan(m.undangan, m.sibuk, masjidVm::terimaUndangan, masjidVm::tolakUndangan)
            }
            Box(Modifier.weight(1f)) {
                MasjidProfileScreen(
                    awal = null, sibuk = m.sibuk, galat = m.galat, info = m.info,
                    lokasiDariGps = lokasiGps, mencariLokasi = mencariLokasi, onGunakanGps = gunakanGps,
                    onSimpan = masjidVm::buatMasjid, onTutupPesan = masjidVm::hapusPesan,
                    onKembali = null,
                )
            }
            if (superadminTanpaMasjid) {
                TextButton(onClick = { lihatMonitoring = true }, Modifier.padding(horizontal = 12.dp)) {
                    Text("Monitoring Masjid (Superadmin)")
                }
            }
            TextButton(onClick = onKeluar, Modifier.padding(horizontal = 12.dp)) { Text("Keluar dari akun") }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
    UpdateAdminBanner(status = statusUpdate, onUnduh = bannerVm::unduhDanPasang)
    Box(Modifier.weight(1f)) {
    NavHost(nav, startDestination = "beranda") {
        composable("beranda") {
            Beranda(
                namaMasjid = masjid.name, email = m.pengguna?.email.orEmpty(),
                galat = m.galat, info = m.info, onTutupPesan = masjidVm::hapusPesan,
                onProfil = { nav.navigate("profil") },
                onPengurus = { nav.navigate("pengurus") },
                onPairing = { nav.navigate("pairing") },
                onPengaturan = { nav.navigate("pengaturan") },
                onPengumuman = { nav.navigate("pengumuman") },
                onLatarTv = { nav.navigate("latar") },
                onHadist = { nav.navigate("hadist") },
                onEventIslam = { nav.navigate("event_islam") },
                superadmin = UpdateTvLogic.superadmin(m.pengguna?.email, m.pengguna?.emailTerverifikasi == true),
                onUpdateTv = { nav.navigate("update_tv") },
                onUpdateAdmin = { nav.navigate("update_admin") },
                onMonitoring = { nav.navigate("monitoring") },
                onKeluar = onKeluar,
            )
        }
        composable("monitoring") {
            val vm: MonitoringViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            MonitoringScreen(
                state = s, onTutupPesan = vm::hapusPesan,
                onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("update_tv") {
            val vm: UpdateTvViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            UpdateTvScreen(
                state = s, onSimpan = vm::simpan,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("update_admin") {
            val vm: UpdateAdminViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            UpdateAdminScreen(
                state = s, onSimpan = vm::simpan,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("hadist") {
            val vm: HadistViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id) }
            HadistScreen(
                state = s, onSimpan = vm::simpan, onHapus = vm::hapus,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("event_islam") {
            EventIslamScreen(ZoneId.of(masjid.timezone), onKembali = { nav.popBackStack() })
        }
        composable("latar") {
            val vm: LatarTvViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id) }
            LatarTvScreen(
                state = s, onGanti = vm::ganti, onPakaiBawaan = vm::pakaiBawaan,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("pengaturan") {
            val vm: PengaturanViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id) }
            PengaturanScreen(
                masjid = masjid, state = s, onSimpan = vm::simpan,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("pengumuman") {
            val vm: PengumumanViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id, masjid.timezone) }
            PengumumanScreen(
                state = s, onSimpan = vm::simpan, onHapus = vm::hapus,
                onTutupPesan = vm::hapusPesan, onKembali = { vm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("profil") {
            MasjidProfileScreen(
                awal = masjid, sibuk = m.sibuk, galat = m.galat, info = m.info,
                lokasiDariGps = lokasiGps, mencariLokasi = mencariLokasi, onGunakanGps = gunakanGps,
                onSimpan = { n, a, k, la, lo, z -> masjidVm.simpanProfil(masjid, n, a, k, la, lo, z) },
                onTutupPesan = masjidVm::hapusPesan,
                onKembali = { masjidVm.hapusPesan(); nav.popBackStack() },
            )
        }
        composable("pengurus") {
            val vm: PengurusViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id, masjid.name) }
            PengurusScreen(
                state = s, onUndang = vm::undang, onBatalkanUndangan = vm::batalkanUndangan,
                onHapus = vm::hapus, onTutupPesan = vm::hapusPesan, onKembali = { nav.popBackStack() },
            )
        }
        composable("pairing") {
            val vm: PairingViewModel = hiltViewModel()
            val s by vm.ui.collectAsState()
            LaunchedEffect(masjid.id) { vm.muat(masjid.id) }
            PairingScreen(
                state = s,
                onPindai = {
                    val opsi = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    GmsBarcodeScanning.getClient(context, opsi).startScan()
                        .addOnSuccessListener { b -> b.rawValue?.let(vm::prosesQr) ?: vm.tampilkanGalat("QR tidak terbaca. Coba pindai lagi.") }
                        .addOnFailureListener { e ->
                            // Pengguna menekan kembali di pemindai: tidak perlu pesan galat.
                            if (e !is com.google.android.gms.tasks.RuntimeExecutionException && e.message?.contains("cancel", true) != true) {
                                vm.tampilkanGalat("Pemindai QR tidak bisa dibuka. Pastikan Google Play Services aktif dan terbaru, lalu coba lagi.")
                            }
                        }
                },
                onCabut = vm::cabut, onTutupPesan = vm::hapusPesan, onKembali = { nav.popBackStack() },
            )
        }
    }
    }
    }
}

@Composable
private fun DaftarUndangan(
    undangan: List<Undangan>, sibuk: Boolean,
    onTerima: (Undangan) -> Unit, onTolak: (Undangan) -> Unit,
) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Anda diundang menjadi pengurus", style = MaterialTheme.typography.titleMedium)
        undangan.forEach { u ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(u.masjidName, style = MaterialTheme.typography.titleMedium)
                    TombolBesar("Terima undangan", { onTerima(u) }, aktif = !sibuk)
                    TextButton(onClick = { onTolak(u) }) { Text("Tolak") }
                }
            }
        }
        Text("Atau buat masjid baru di bawah ini.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Beranda(
    namaMasjid: String, email: String, galat: String?, info: String?, onTutupPesan: () -> Unit,
    onProfil: () -> Unit, onPengurus: () -> Unit, onPairing: () -> Unit,
    onPengaturan: () -> Unit, onPengumuman: () -> Unit, onLatarTv: () -> Unit, onHadist: () -> Unit,
    onEventIslam: () -> Unit,
    superadmin: Boolean, onUpdateTv: () -> Unit, onUpdateAdmin: () -> Unit,
    onMonitoring: () -> Unit, onKeluar: () -> Unit,
) {
    Halaman(namaMasjid, Modifier.fillMaxSize()) {
        Text(
            "Masuk sebagai $email",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BannerPesan(galat, info, onTutupPesan)
        GrupMenu {
            TombolBesar("Pengaturan TV dan Jadwal", onPengaturan)
            TombolBesar("Pengumuman", onPengumuman)
            TombolBesar("Gambar Latar TV", onLatarTv)
            TombolBesar("Hadist dan Ayat", onHadist)
            TombolBesar("Event Islam", onEventIslam)
        }
        GrupMenu {
            TombolSekunder("Pairing dan Status TV", onPairing)
            TombolSekunder("Pengurus", onPengurus)
            TombolSekunder("Profil Masjid", onProfil)
        }
        if (superadmin) {
            GrupMenu(warna = MaterialTheme.colorScheme.tertiaryContainer) {
                TombolSekunder("Update Aplikasi TV (Superadmin)", onUpdateTv)
                TombolSekunder("Update Aplikasi Admin (Superadmin)", onUpdateAdmin)
                TombolSekunder("Monitoring Masjid (Superadmin)", onMonitoring)
            }
        }
        TombolSekunder("Keluar dari akun", onKeluar)
    }
}

/** Kartu pembungkus sekelompok menu agar Beranda tidak berupa tumpukan tombol yang seragam. */
@Composable
private fun GrupMenu(
    warna: Color = MaterialTheme.colorScheme.surface,
    isi: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = warna),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = isi)
    }
}
