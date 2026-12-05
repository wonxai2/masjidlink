package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.model.ZonaWaktu

/**
 * Membuat masjid baru ([awal] null) atau mengubah profil yang ada.
 * [lokasiDariGps] berisi pasangan lintang-bujur terbaru dari GPS; layar mengisinya ke kolom koordinat.
 */
@Composable
fun MasjidProfileScreen(
    awal: Masjid?,
    sibuk: Boolean,
    galat: String?,
    info: String?,
    lokasiDariGps: Pair<Double, Double>?,
    mencariLokasi: Boolean,
    onGunakanGps: () -> Unit,
    onSimpan: (nama: String, alamat: String, kota: String, lat: String, lng: String, zona: ZonaWaktu) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: (() -> Unit)?,
) {
    var nama by remember(awal?.id) { mutableStateOf(awal?.name.orEmpty()) }
    var alamat by remember(awal?.id) { mutableStateOf(awal?.address.orEmpty()) }
    var kota by remember(awal?.id) { mutableStateOf(awal?.city.orEmpty()) }
    var lat by remember(awal?.id) { mutableStateOf(awal?.let { it.lat.toString() }.orEmpty()) }
    var lng by remember(awal?.id) { mutableStateOf(awal?.let { it.lng.toString() }.orEmpty()) }
    var zona by remember(awal?.id) { mutableStateOf(awal?.let { ZonaWaktu.dari(it.timezone) } ?: ZonaWaktu.WIB) }

    LaunchedEffect(lokasiDariGps) {
        lokasiDariGps?.let { (a, b) -> lat = "%.6f".format(java.util.Locale.US, a); lng = "%.6f".format(java.util.Locale.US, b) }
    }

    Halaman(if (awal == null) "Buat Profil Masjid" else "Profil Masjid", Modifier.fillMaxSize()) {
        BannerPesan(galat, info, onTutupPesan)

        KolomIsian(nama, { nama = it }, "Nama masjid", petunjuk = "Contoh: Masjid Al-Ikhlas")
        KolomIsian(alamat, { alamat = it }, "Alamat")
        KolomIsian(kota, { kota = it }, "Kota", petunjuk = "Dipakai agar masjid lain mudah menemukan Anda")

        Text("Zona waktu", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZonaWaktu.entries.forEach { z ->
                FilterChip(
                    selected = zona == z,
                    onClick = { zona = z },
                    label = { Text(z.label, style = MaterialTheme.typography.titleMedium) },
                )
            }
        }

        Text("Lokasi masjid", style = MaterialTheme.typography.titleMedium)
        Text(
            "Lokasi dipakai untuk menghitung waktu sholat. Tekan tombol di bawah saat Anda berada di masjid, atau isi koordinat sendiri.",
            style = MaterialTheme.typography.bodyMedium,
        )
        TombolSekunder(
            if (mencariLokasi) "Mencari lokasi..." else "Gunakan Lokasi Saya",
            onGunakanGps, aktif = !mencariLokasi && !sibuk,
        )
        KolomIsian(lat, { lat = it }, "Lintang", keyboard = KeyboardType.Decimal, petunjuk = "Contoh Bandung: -6.9175")
        KolomIsian(lng, { lng = it }, "Bujur", keyboard = KeyboardType.Decimal, petunjuk = "Contoh Bandung: 107.6191")

        TombolBesar(if (sibuk) "Menyimpan..." else "Simpan", { onSimpan(nama, alamat, kota, lat, lng, zona) }, aktif = !sibuk)
        if (onKembali != null) TombolSekunder("Kembali", onKembali, aktif = !sibuk)
    }
}
