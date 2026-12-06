package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.DisplayConfig
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.model.WaktuSholat
import java.time.LocalDate

@Composable
fun PengaturanScreen(
    masjid: Masjid,
    state: PengaturanViewModel.UiState,
    onSimpan: (DisplayConfig) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    var c by remember(state.tersimpan) { mutableStateOf(state.tersimpan) }
    val pratinjau = remember(c.koreksiMenit, masjid.lat, masjid.lng, masjid.timezone) {
        runCatching { PengaturanLogic.pratinjau(masjid, c.koreksiMenit, LocalDate.now()) }.getOrNull()
    }

    Halaman("Pengaturan TV", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)

        Text("Jadwal sholat hari ini", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pratinjau == null) {
                    Text("Jadwal tidak bisa dihitung. Periksa koordinat masjid di Profil Masjid.")
                } else {
                    WaktuSholat.entries.forEach { w ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(w.label, style = MaterialTheme.typography.bodyLarge)
                            Text(pratinjau.getValue(w), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Text("Sudah termasuk koreksi di bawah. Waktu mengikuti zona ${masjid.timezone}.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Text("Koreksi waktu sholat (menit)", style = MaterialTheme.typography.titleMedium)
        Text("Tambah atau kurangi menit bila jadwal TV berbeda dengan jadwal resmi setempat.", style = MaterialTheme.typography.bodyMedium)
        WaktuSholat.entries.forEach { w ->
            Pencacah(
                label = w.label, nilai = c.koreksiMenit[w],
                min = -PengaturanLogic.KOREKSI_MAKS, maks = PengaturanLogic.KOREKSI_MAKS,
                format = { if (it > 0) "+$it" else "$it" },
                onUbah = { c = c.copy(koreksiMenit = c.koreksiMenit.with(w, it)) },
            )
        }

        Text("Menjelang adzan (menit sebelum waktu sholat)", style = MaterialTheme.typography.titleMedium)
        Text("TV menampilkan hitung mundur adzan selama waktu ini. Isi 0 untuk menonaktifkan.", style = MaterialTheme.typography.bodyMedium)
        Pencacah(
            label = "Mulai sebelum adzan", nilai = c.menjelangAdzanMenit,
            min = 0, maks = PengaturanLogic.MENJELANG_MAKS, format = { "$it" },
            onUbah = { c = c.copy(menjelangAdzanMenit = it) },
        )

        Text("Jeda iqomah (menit setelah adzan)", style = MaterialTheme.typography.titleMedium)
        WaktuSholat.entries.forEach { w ->
            Pencacah(
                label = w.label, nilai = c.jedaIqomahMenit[w],
                min = 0, maks = PengaturanLogic.IQOMAH_MAKS, format = { "$it" },
                onUbah = { c = c.copy(jedaIqomahMenit = c.jedaIqomahMenit.with(w, it)) },
            )
        }

        Text("Lama sholat (menit)", style = MaterialTheme.typography.titleMedium)
        Pencacah(
            label = "Durasi", nilai = c.durasiSholatMenit,
            min = 1, maks = PengaturanLogic.DURASI_MAKS, format = { "$it" },
            onUbah = { c = c.copy(durasiSholatMenit = it) },
        )

        Text("Pesan saat sholat berlangsung", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = c.pesanSholat,
            onValueChange = { c = c.copy(pesanSholat = it.take(PengaturanLogic.PESAN_SHOLAT_MAKS)) },
            label = { Text("Tampil di TV setelah jeda iqomah habis") },
            supportingText = {
                Text("${c.pesanSholat.length} dari ${PengaturanLogic.PESAN_SHOLAT_MAKS} huruf. Kosongkan untuk memakai pesan bawaan.")
            },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Teks berjalan", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = c.runningText,
            onValueChange = { c = c.copy(runningText = it.take(PengaturanLogic.RUNNING_TEXT_MAKS)) },
            label = { Text("Teks di bagian bawah layar TV") },
            supportingText = { Text("${c.runningText.length} dari ${PengaturanLogic.RUNNING_TEXT_MAKS} huruf") },
            keyboardOptions = KeyboardOptions.Default,
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Template tampilan TV", style = MaterialTheme.typography.titleMedium)
        Text("Template 1 adalah tampilan lama (jadwal di sisi kiri). Template 2 memakai header nama masjid di atas, jam dan hadist di kanan, dan jadwal di bawah.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                DisplayConfig.TEMPLATE_1 to "Template 1",
                DisplayConfig.TEMPLATE_2 to "Template 2",
            ).forEach { (kode, nama) ->
                FilterChip(
                    selected = c.template == kode, onClick = { c = c.copy(template = kode) },
                    label = { Text(nama, style = MaterialTheme.typography.titleMedium) },
                )
            }
        }

        Text("Countdown event", style = MaterialTheme.typography.titleMedium)
        Text("Contoh: Ramadhan. TV (Template 2) menampilkan hitungan hari menuju tanggal event. Kosongkan untuk menonaktifkan.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = c.eventNama,
            onValueChange = { c = c.copy(eventNama = it.take(PengaturanLogic.EVENT_NAMA_MAKS)) },
            label = { Text("Nama event") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = c.eventTanggal,
            onValueChange = { c = c.copy(eventTanggal = it.take(10)) },
            label = { Text("Tanggal event (tahun-bulan-hari)") },
            supportingText = { Text("Format 2027-02-08. Kosongkan bila tidak ada event.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Tema warna", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                DisplayConfig.TEMA_HIJAU to "Hijau",
                DisplayConfig.TEMA_BIRU to "Biru",
                DisplayConfig.TEMA_GELAP to "Gelap",
            ).forEach { (kode, nama) ->
                FilterChip(
                    selected = c.tema == kode, onClick = { c = c.copy(tema = kode) },
                    label = { Text(nama, style = MaterialTheme.typography.titleMedium) },
                )
            }
        }

        TombolBesar("Simpan Pengaturan", { onSimpan(c) })
        TombolSekunder("Kembali", onKembali)
    }
}

/** Pengatur angka dengan tombol besar kurang/tambah, nyaman dipakai tanpa keyboard. */
@Composable
private fun Pencacah(
    label: String, nilai: Int, min: Int, maks: Int,
    format: (Int) -> String, onUbah: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalButton(
            onClick = { onUbah((nilai - 1).coerceAtLeast(min)) }, enabled = nilai > min,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            format(nilai), Modifier.width(64.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        FilledTonalButton(
            onClick = { onUbah((nilai + 1).coerceAtMost(maks)) }, enabled = nilai < maks,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
