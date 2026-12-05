package com.masjidlink.admin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

@Composable
fun LatarTvScreen(
    state: LatarTvViewModel.UiState,
    onGanti: (GambarDipilih, TujuanTv?) -> Unit,
    onPakaiBawaan: () -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var gambar by remember { mutableStateOf<GambarDipilih?>(null) }
    var tujuan by remember { mutableStateOf<TujuanTv?>(null) }
    var pesanLokal by remember { mutableStateOf<String?>(null) }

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

    Halaman("Gambar Latar TV", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)
        Text(
            "Gambar ini tampil di area foto TV saat tidak ada pengumuman bergambar atau media lain yang sedang tayang.",
            style = MaterialTheme.typography.bodyMedium,
        )

        Text("Gambar saat ini", style = MaterialTheme.typography.titleMedium)
        val saatIni = state.latarSaatIni
        Text(
            if (state.memuat) "Memuat..."
            else if (saatIni != null) saatIni.fileName
            else "Gambar bawaan aplikasi",
            style = MaterialTheme.typography.bodyLarge,
        )

        Text("Ganti gambar", style = MaterialTheme.typography.titleMedium)
        pesanLokal?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        val g = gambar
        if (g != null) Text("Gambar dipilih: ${g.fileName} (${g.ukuranTeks()})", style = MaterialTheme.typography.bodyMedium)
        else Text("Pilih gambar JPG atau PNG, maksimal 15 MB. Gambar lebar 1920 piksel sudah cukup untuk layar TV.", style = MaterialTheme.typography.bodyMedium)
        TombolSekunder(if (g != null) "Pilih gambar lain" else "Pilih gambar", { pemilih.launch("image/*") }, aktif = !state.mengirim)

        if (g != null) {
            val t = tujuan
            val online = state.penerima.count { it.segar(Instant.now()) }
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
        if (state.mengirim) {
            LinearProgressIndicator(progress = { state.progres }, modifier = Modifier.fillMaxWidth())
            Text("Mengirim gambar ke TV... ${(state.progres * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
        }

        TombolBesar(if (state.mengirim) "Mengirim..." else "Simpan sebagai latar TV", {
            pesanLokal = null
            g?.let { onGanti(it, tujuan); gambar = null; tujuan = null }
        }, aktif = g != null && !state.mengirim)
        if (saatIni != null) {
            TombolSekunder("Pakai gambar bawaan aplikasi", onPakaiBawaan, aktif = !state.mengirim)
        }
        TombolSekunder("Kembali", { gambar?.file?.delete(); onKembali() }, aktif = !state.mengirim)
    }
}
