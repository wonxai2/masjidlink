package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.Announcement
import java.time.Duration
import java.time.Instant

@Composable
fun PengumumanScreen(
    state: PengumumanViewModel.UiState,
    onSimpan: (
        id: String, judul: String, isi: String, mulai: String, selesai: String, prioritas: Int,
        mediaId: String?, gambar: GambarDipilih?, tujuan: TujuanTv?, imageUrl: String?, videoUrl: String?,
    ) -> Unit,
    onHapus: (Announcement) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    // null = daftar; Announcement() kosong = form baru; lainnya = ubah.
    var diedit by remember { mutableStateOf<Announcement?>(null) }
    var akanDihapus by remember { mutableStateOf<Announcement?>(null) }
    val sekarang = Instant.now()

    val sedangEdit = diedit
    if (sedangEdit != null) {
        FormPengumuman(
            awal = sedangEdit, state = state, sekarang = sekarang,
            onSimpan = onSimpan, onTutupPesan = onTutupPesan,
            onBatal = { onTutupPesan(); diedit = null },
            onSelesai = { diedit = null },
        )
        return
    }

    Halaman("Pengumuman", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)
        TombolBesar("Tambah Pengumuman", { onTutupPesan(); diedit = Announcement() })

        if (state.memuat) Text("Memuat...", style = MaterialTheme.typography.bodyMedium)
        else if (state.daftar.isEmpty()) Text("Belum ada pengumuman.", style = MaterialTheme.typography.bodyMedium)

        state.daftar.forEach { a ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(a.title, style = MaterialTheme.typography.titleMedium)
                    Text(PengumumanLogic.status(a, sekarang), style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${PengumumanLogic.tampilkanWaktu(a.startAt, state.zona)} sampai ${PengumumanLogic.tampilkanWaktu(a.endAt, state.zona)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (a.body.isNotBlank()) Text(a.body, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onTutupPesan(); diedit = a }) { Text("Ubah") }
                        TextButton(onClick = { akanDihapus = a }) { Text("Hapus") }
                    }
                }
            }
        }
        TombolSekunder("Kembali", onKembali)
    }

    akanDihapus?.let { a ->
        AlertDialog(
            onDismissRequest = { akanDihapus = null },
            title = { Text("Hapus pengumuman?") },
            text = { Text("\"${a.title}\" akan hilang dari layar TV.") },
            confirmButton = { TombolBahaya("Ya, hapus", { onHapus(a); akanDihapus = null }) },
            dismissButton = { TextButton(onClick = { akanDihapus = null }) { Text("Tidak") } },
        )
    }
}

@Composable
private fun FormPengumuman(
    awal: Announcement,
    state: PengumumanViewModel.UiState,
    sekarang: Instant,
    onSimpan: (String, String, String, String, String, Int, String?, GambarDipilih?, TujuanTv?, String?, String?) -> Unit,
    onTutupPesan: () -> Unit,
    onBatal: () -> Unit,
    onSelesai: () -> Unit,
) {
    val baru = awal.id.isBlank()
    var judul by remember(awal.id) { mutableStateOf(awal.title) }
    var isi by remember(awal.id) { mutableStateOf(awal.body) }
    var mulai by remember(awal.id) {
        mutableStateOf(PengumumanLogic.tampilkanWaktu(if (baru) sekarang else awal.startAt, state.zona))
    }
    var selesai by remember(awal.id) {
        mutableStateOf(PengumumanLogic.tampilkanWaktu(if (baru) sekarang.plus(Duration.ofDays(1)) else awal.endAt, state.zona))
    }
    var prioritas by remember(awal.id) { mutableStateOf(awal.priority) }
    var sudahKirim by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mediaId by remember(awal.id) { mutableStateOf(awal.mediaId) }
    var gambar by remember(awal.id) { mutableStateOf<GambarDipilih?>(null) }
    var tujuan by remember(awal.id) { mutableStateOf<TujuanTv?>(null) }
    var pesanLokal by remember { mutableStateOf<String?>(null) }
    var modeUrl by remember(awal.id) { mutableStateOf(!awal.imageUrl.isNullOrBlank()) }
    var urlGambar by remember(awal.id) { mutableStateOf(awal.imageUrl.orEmpty()) }
    var urlVideo by remember(awal.id) { mutableStateOf(awal.videoUrl.orEmpty()) }

    val pemilih = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val hasil = withContext(Dispatchers.IO) { GambarPilihan.siapkan(context, uri) }
            pesanLokal = hasil.galat
            if (hasil.gambar != null) { gambar?.file?.delete(); gambar = hasil.gambar }
        }
    }
    fun pindaiTv() {
        val opsi = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, opsi).startScan()
            .addOnSuccessListener { b ->
                val t = b.rawValue?.let(TujuanTv::dariTautan)
                if (t == null) {
                    pesanLokal = "QR ini bukan dari layar \"Terima file\" TV. Di TV tekan tombol Terima file, lalu pindai QR-nya."
                } else { tujuan = t; pesanLokal = null }
            }
            .addOnFailureListener { e ->
                if (e.message?.contains("cancel", true) != true) {
                    pesanLokal = "Pemindai QR tidak bisa dibuka. Pastikan Google Play Services aktif, lalu coba lagi."
                }
            }
    }

    // Form ditutup otomatis setelah simpan berhasil (info terisi, galat kosong).
    if (sudahKirim && state.galat == null && state.info != null) { onSelesai(); return }

    Halaman(if (baru) "Pengumuman Baru" else "Ubah Pengumuman", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, null, onTutupPesan)
        KolomIsian(judul, { judul = it }, "Judul", petunjuk = "${judul.length} dari ${PengumumanLogic.JUDUL_MAKS} huruf")
        OutlinedTextField(
            value = isi, onValueChange = { isi = it.take(PengumumanLogic.ISI_MAKS) },
            label = { Text("Isi pengumuman") },
            supportingText = { Text("${isi.length} dari ${PengumumanLogic.ISI_MAKS} huruf") },
            minLines = 3, modifier = Modifier.fillMaxWidth(),
        )
        Text("Jadwal tayang (zona ${state.zona.id})", style = MaterialTheme.typography.titleMedium)
        KolomIsian(mulai, { mulai = it }, "Mulai tayang", petunjuk = "Format: ${PengumumanLogic.FORMAT}, contoh 2026-12-31 18:30")
        KolomIsian(selesai, { selesai = it }, "Selesai tayang", petunjuk = "Format yang sama dengan mulai tayang")

        Text("Prioritas (0-${PengumumanLogic.PRIORITAS_MAKS}, makin besar makin diutamakan)", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            FilledTonalButton(
                onClick = { prioritas = (prioritas - 1).coerceAtLeast(0) }, enabled = prioritas > 0,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text("$prioritas", Modifier.width(64.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(
                onClick = { prioritas = (prioritas + 1).coerceAtMost(PengumumanLogic.PRIORITAS_MAKS) },
                enabled = prioritas < PengumumanLogic.PRIORITAS_MAKS,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }

        Text("Gambar (opsional)", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!modeUrl) FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("Upload gambar") }
            else TextButton(onClick = { modeUrl = false }, modifier = Modifier.weight(1f)) { Text("Upload gambar") }
            if (modeUrl) FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("Link Google Photos") }
            else TextButton(onClick = { modeUrl = true }, modifier = Modifier.weight(1f)) { Text("Link Google Photos") }
        }
        pesanLokal?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (modeUrl) {
            KolomIsian(
                urlGambar, { urlGambar = it.take(500) }, "Link gambar Google Photos",
                petunjuk = "Di Google Photos tekan Bagikan, salin tautan (https://photos.app.goo.gl/...). Album harus dibagikan lewat link. TV perlu terhubung internet.",
            )
        } else {
        val g = gambar
        val lama = mediaId?.let { state.media[it] }
        if (g != null) Text("Gambar dipilih: ${g.fileName} (${g.ukuranTeks()})", style = MaterialTheme.typography.bodyMedium)
        else if (lama != null) Text("Gambar saat ini: ${lama.fileName}", style = MaterialTheme.typography.bodyMedium)
        else Text("Belum ada gambar. Gambar akan disimpan di TV selama pengumuman tayang.", style = MaterialTheme.typography.bodyMedium)
        TombolSekunder(
            if (g != null || lama != null) "Ganti gambar" else "Pilih gambar",
            { pemilih.launch("image/*") }, aktif = !state.mengirim,
        )
        if (lama != null && g == null) {
            TextButton(onClick = { mediaId = null }) { Text("Hapus gambar dari pengumuman") }
        }
        if (g != null) {
            val t = tujuan
            val online = state.penerima.count { it.segar(sekarang) }
            Text(
                when {
                    t != null -> "Gambar akan dikirim ke TV hasil pindai (${t.host})."
                    online > 0 -> "$online TV online. Gambar dikirim otomatis lewat Wi-Fi saat Anda menekan Simpan."
                    else -> "Tidak ada TV online. Pastikan TV menyala dan satu Wi-Fi dengan HP ini, atau pindai QR Terima file di TV."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            TombolSekunder(
                if (t != null) "Pindai ulang QR TV" else "Pindai QR TV (cadangan)",
                { pindaiTv() }, aktif = !state.mengirim,
            )
            TextButton(onClick = { g.file.delete(); gambar = null; tujuan = null }, enabled = !state.mengirim) { Text("Batalkan gambar") }
        }
        }
        Text("Video (opsional)", style = MaterialTheme.typography.titleMedium)
        KolomIsian(
            urlVideo, { urlVideo = it.take(500) }, "Link video YouTube atau TikTok",
            petunjuk = "Tempel tautan video (https://youtu.be/... atau https://www.tiktok.com/@akun/video/...). Bila diisi, TV memutar video ini. TV perlu terhubung internet.",
        )
        if (state.mengirim) {
            LinearProgressIndicator(progress = { state.progres }, modifier = Modifier.fillMaxWidth())
            Text("Mengirim gambar ke TV... ${(state.progres * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
        }

        TombolBesar(if (state.mengirim) "Mengirim..." else "Simpan", {
            pesanLokal = null
            sudahKirim = true
            onSimpan(
                awal.id, judul, isi, mulai, selesai, prioritas, mediaId,
                if (modeUrl) null else gambar, if (modeUrl) null else tujuan,
                if (modeUrl) urlGambar else null,
                urlVideo,
            )
        }, aktif = !state.mengirim)
        TombolSekunder("Batal", { gambar?.file?.delete(); onBatal() }, aktif = !state.mengirim)
    }
}
