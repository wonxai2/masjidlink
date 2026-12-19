package com.masjidlink.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.masjidlink.core.model.DisplayConfig
import com.masjidlink.core.model.MediaItem
import com.masjidlink.core.model.TipeMedia
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.prayer.FaseLayar
import com.masjidlink.tv.MediaSiap
import com.masjidlink.tv.TerimaState
import com.masjidlink.tv.TvState
import com.masjidlink.tv.TvViewModel
import com.masjidlink.tv.media.PairingManager
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Warna(val latar: Color, val panel: Color, val aksen: Color)

private fun warna(tema: String) = when (tema) {
    DisplayConfig.TEMA_BIRU -> Warna(Color(0xFF0A1F3C), Color(0xFF16335C), Color(0xFF8FD3FF))
    DisplayConfig.TEMA_GELAP -> Warna(Color(0xFF050505), Color(0xFF1B1B1B), Color(0xFFE0E0E0))
    else -> Warna(Color(0xFF0B3D2E), Color(0xFF145C45), Color(0xFFE8C468))
}

private val jam = DateTimeFormatter.ofPattern("HH:mm")
private val jamDetik = DateTimeFormatter.ofPattern("HH:mm:ss")
private val tanggal = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

/** Pola geser piksel (dp) untuk mencegah burn-in; berganti tiap 5 menit. */
private val POLA_GESER = listOf(0 to 0, 6 to 0, 6 to 6, 0 to 6, -6 to 6, -6 to 0, -6 to -6, 0 to -6, 6 to -6)

private fun geser(s: TvState): Modifier {
    val (x, y) = POLA_GESER[((s.sekarang.epochSecond / 300) % POLA_GESER.size).toInt()]
    return Modifier.offset(x.dp, y.dp)
}

private fun Duration.teks(): String {
    val s = (toMillis() + 999) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

@Composable
private fun Tulisan(
    teks: String,
    ukuran: Int,
    modifier: Modifier = Modifier,
    warna: Color = Color.White,
    tebal: Boolean = false,
) = Text(
    teks, modifier, color = warna, fontSize = ukuran.sp, lineHeight = (ukuran * 1.2).sp,
    fontWeight = if (tebal) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center,
)

@Composable
private fun Tengah(latar: Color, modifier: Modifier = Modifier, isi: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().background(latar).padding(48.dp).then(modifier),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
    content = isi,
)

/** Judul dan isi di panel tengah; huruf diperkecil bila panel terlalu pendek agar tidak terpotong. */
@Composable
private fun PanelDuaBaris(
    latar: Color,
    judul: String,
    ukuranJudul: Int,
    isi: String,
    ukuranIsi: Int,
    warnaIsi: Color,
    tebalJudul: Boolean = false,
    tebalIsi: Boolean = false,
) = BoxWithConstraints(Modifier.fillMaxSize().background(latar)) {
    // Tinggi yang dibutuhkan pada ukuran penuh (lineHeight 1,2), dibandingkan tinggi tersedia dikurangi jarak.
    val butuh = (ukuranJudul + ukuranIsi) * 1.2f * LocalDensity.current.fontScale
    val skala = ((maxHeight.value - 24f) / butuh).coerceIn(0.1f, 1f)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Tulisan(judul, (ukuranJudul * skala).toInt(), tebal = tebalJudul)
        Tulisan(isi, (ukuranIsi * skala).toInt(), warna = warnaIsi, tebal = tebalIsi)
    }
}

/**
 * Membuat semua ukuran dp/sp mengikuti resolusi TV. Basis desain 960x540 dp (TV 1080p, density 2,0);
 * skala seragam diambil dari sisi yang paling membatasi, lalu isi memenuhi sisa ruang.
 */
@Composable
fun SkalaTv(isi: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val skala = minOf(constraints.maxWidth / 960f, constraints.maxHeight / 540f).coerceAtLeast(0.5f)
        CompositionLocalProvider(LocalDensity provides Density(skala, 1f)) { isi() }
    }
}

@Composable
fun SetupFirebaseScreen() = Tengah(Color(0xFF0B3D2E)) {
    Tulisan("Firebase belum dikonfigurasi", 32, tebal = true)
    Tulisan("Letakkan google-services.json di folder tv/ lalu build ulang. Lihat README.", 20)
}

/** Mengubah teks menjadi bitmap QR code (menggunakan ZXing core - definisi di Tayangan.kt). */

@Composable
fun TvRoot(vm: TvViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val terima by vm.terima.collectAsStateWithLifecycle()
    var tampilPengaturan by rememberSaveable { mutableStateOf(false) }
    val t = terima
    val updateSiap by vm.updateSiap.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        when {
            t != null -> LayarTerima(t, vm::tutupTerima)
            tampilPengaturan -> LayarPengaturan(vm) { tampilPengaturan = false }
            // Jadwal tetap tampil dari lokasi manual bila TV belum dipasangkan ke masjid.
            state.data.masjid == null -> LayarPairing(state, vm) { tampilPengaturan = true }
            else -> LayarUtama(state, vm::mulaiTerima, vm::mulaiServerMedia) { tampilPengaturan = true }
        }
        PopupAdzan(state)
        // Info update: tampil setelah APK selesai diunduh; diklik untuk memasang. Disembunyikan saat sholat.
        val u = updateSiap
        if (u != null && state.fase !is FaseLayar.Sholat) {
            BannerUpdate(u.versionName, u.versionCode, vm::pasangUpdate, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** Banner info update aplikasi; menerima fokus remote saat pertama muncul sehingga cukup menekan OK untuk memasang. */
@Composable
private fun BannerUpdate(versionName: String, versionCode: Long, onPasang: () -> Unit, modifier: Modifier = Modifier) {
    val fokus = remember(versionCode) { FocusRequester() }
    LaunchedEffect(versionCode) { runCatching { fokus.requestFocus() } }
    val versi = versionName.ifBlank { "kode $versionCode" }
    Button(
        onClick = onPasang,
        modifier = modifier.padding(top = 16.dp, end = 16.dp).focusRequester(fokus),
    ) {
        Text("Update aplikasi tersedia (v$versi) - tekan OK untuk memasang", fontSize = 14.sp)
    }
}

@Composable
private fun LayarPairing(s: TvState, vm: TvViewModel, onPengaturan: () -> Unit) = Tengah(warna(DisplayConfig.TEMA_HIJAU).latar) {
    Tulisan("Hubungkan TV ke masjid", 32, tebal = true)
    val uid = s.data.uid
    if (uid != null) {
        // QR berisi JSON PairingPayload (token sekali pakai, 10 menit); diperbarui sebelum kedaluwarsa.
        var isiQr by remember(uid) { mutableStateOf(vm.buatQrPairing(uid)) }
        LaunchedEffect(uid) {
            while (true) {
                delay(9 * 60_000L)
                isiQr = vm.buatQrPairing(uid)
            }
        }
        KodeQr(isiQr, Modifier.size(200.dp))
        Tulisan(uid, 22, tebal = true)
        Tulisan("Pindai QR di aplikasi pengurus untuk pair.", 20)
        Tulisan("ATAU masukkan kode: $uid", 18)
    } else {
        Tulisan("Menghubungkan...", 22)
    }
    s.data.galat?.let { Tulisan(it, 16, warna = Color(0xFFFFB4AB)) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = { vm.mulaiServerMedia() }) { Text("Mulai Server Media") }
        Button(onClick = onPengaturan) { Text("Pengaturan") }
    }
}

@Composable
private fun LayarTerima(t: TerimaState, onTutup: () -> Unit) {
    BackHandler(onBack = onTutup)
    Tengah(warna(DisplayConfig.TEMA_GELAP).latar) {
        Tulisan("Terima file dari ponsel pengurus", 28, tebal = true)
        if (t.port > 0) {
            KodeQr(t.tautan, Modifier.size(180.dp))
            Tulisan("Alamat ${t.alamat}   Port ${t.port}   Token ${t.token}", 22, tebal = true)
        }
        Tulisan(t.pesan, 18)
        Button(onClick = onTutup) { Text("Selesai") }
    }
}
