package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.material3.Card
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Layar superadmin: ringkasan semua masjid dan status TV-nya (hanya baca). */
@Composable
fun MonitoringScreen(
    state: MonitoringViewModel.UiState,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    val context = LocalContext.current
    if (state.memuat) { Pemuat("Memuat data monitoring..."); return }

    Halaman("Monitoring Masjid", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, null, onTutupPesan)
        if (!state.superadmin) {
            Text("Menu ini hanya untuk superadmin.", style = MaterialTheme.typography.bodyLarge)
            TombolSekunder("Kembali", onKembali)
            return@Halaman
        }

        // Waktu perhitungan dari ViewModel; berubah tiap menit sehingga teks "terakhir terlihat" ikut segar.
        val sekarang = state.hasil.sekarang
        val r = state.hasil.ringkasan

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KartuAngka("Masjid", r.totalMasjid, Modifier.weight(1f))
            KartuAngka("TV", r.totalTv, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KartuAngka("Online", r.online, Modifier.weight(1f))
            KartuAngka("Offline", r.offline, Modifier.weight(1f))
        }
        Text(
            "TV dianggap online bila melapor dalam 7 jam terakhir (TV melapor tiap 6 jam).",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (state.hasil.masjidTerpotong || state.hasil.perangkatTerpotong) {
            Text(
                "Data dibatasi: hanya sebagian masjid atau TV yang ditampilkan, sehingga angka di atas bisa kurang dari sebenarnya.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (state.hasil.baris.isEmpty() && state.galat == null) {
            Text("Belum ada masjid terdaftar.", style = MaterialTheme.typography.bodyLarge)
        }

        state.hasil.baris.forEach { b ->
            val adaLokasi = !(b.masjid.lat == 0.0 && b.masjid.lng == 0.0)
            Card(
                Modifier.fillMaxWidth().then(
                    if (adaLokasi) Modifier.clickable(onClickLabel = "Buka lokasi di Google Maps") {
                        bukaDiGoogleMaps(context, b.masjid.lat, b.masjid.lng, b.masjid.name)
                    } else Modifier,
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(b.masjid.name.ifBlank { "(tanpa nama)" }, style = MaterialTheme.typography.titleMedium)
                    Text(b.masjid.city.ifBlank { "-" }, style = MaterialTheme.typography.bodyMedium)
                    Text("TV terdaftar: ${b.terdaftar}, online: ${b.online}", style = MaterialTheme.typography.bodyLarge)
                    Text("Versi aplikasi: ${b.versi}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Sisa penyimpanan (terkecil): ${MonitoringLogic.formatUkuran(b.sisaBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Terakhir terlihat: ${MonitoringLogic.formatTerakhir(b.terakhirTerlihat, sekarang)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        TombolSekunder("Kembali", onKembali)
    }
}

/** Membuka Google Maps dengan penanda di koordinat masjid; bila aplikasi Maps tidak ada, buka lewat browser. */
private fun bukaDiGoogleMaps(context: Context, lat: Double, lng: Double, nama: String) {
    val label = Uri.encode(nama.ifBlank { "Masjid" })
    val koordinat = "$lat,$lng"
    val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$koordinat?q=$koordinat($label)"))
        .setPackage("com.google.android.apps.maps")
    try {
        context.startActivity(geo)
    } catch (e: ActivityNotFoundException) {
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$koordinat"))
        try { context.startActivity(web) } catch (_: ActivityNotFoundException) { }
    }
}

@Composable
private fun KartuAngka(label: String, nilai: Int, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(nilai.toString(), style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
