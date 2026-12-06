package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.Hadist

@Composable
fun HadistScreen(
    state: HadistViewModel.UiState,
    onSimpan: (id: String, teks: String, sumber: String, aktif: Boolean) -> Unit,
    onHapus: (Hadist) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    var editId by remember { mutableStateOf("") }
    var teks by remember { mutableStateOf("") }
    var sumber by remember { mutableStateOf("") }
    var aktif by remember { mutableStateOf(true) }
    var akanHapus by remember { mutableStateOf<Hadist?>(null) }

    fun kosongkan() { editId = ""; teks = ""; sumber = ""; aktif = true }

    Halaman("Hadist dan Ayat", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)

        Text(
            if (editId.isBlank()) "Tambah hadist atau ayat" else "Ubah hadist atau ayat",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "Hadist yang aktif tampil bergiliran di TV (Template 2). Tulis isinya saja, sumber diisi terpisah.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = teks,
            onValueChange = { teks = it.take(HadistLogic.TEKS_MAKS) },
            label = { Text("Isi hadist / ayat") },
            supportingText = { Text("${teks.length} dari ${HadistLogic.TEKS_MAKS} huruf") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        KolomIsian(
            nilai = sumber, onUbah = { sumber = it.take(HadistLogic.SUMBER_MAKS) },
            label = "Sumber", petunjuk = "Contoh: QS. Ar-Ra'd: 28 atau HR. Bukhari",
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Tampilkan di TV", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = aktif, onCheckedChange = { aktif = it })
        }
        TombolBesar(if (editId.isBlank()) "Tambah Hadist" else "Simpan Perubahan", {
            onSimpan(editId, teks, sumber, aktif)
            if (HadistLogic.periksa(Hadist(teks = teks.trim(), sumber = sumber.trim())) == null) kosongkan()
        })
        if (editId.isNotBlank()) TombolSekunder("Batal Ubah", { kosongkan() })

        Text("Daftar hadist (${state.daftar.size})", style = MaterialTheme.typography.titleMedium)
        when {
            state.memuat -> Text("Memuat...", style = MaterialTheme.typography.bodyLarge)
            state.daftar.isEmpty() -> Text(
                "Belum ada hadist. TV akan memakai ayat bawaan sampai ada hadist aktif.",
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> state.daftar.forEach { h ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(h.teks, style = MaterialTheme.typography.bodyLarge)
                        if (h.sumber.isNotBlank()) Text("(${h.sumber})", style = MaterialTheme.typography.bodyMedium)
                        Text(if (h.aktif) "Aktif" else "Nonaktif", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                editId = h.id; teks = h.teks; sumber = h.sumber; aktif = h.aktif
                            }) { Text("Ubah") }
                            TextButton(onClick = { onSimpan(h.id, h.teks, h.sumber, !h.aktif) }) {
                                Text(if (h.aktif) "Nonaktifkan" else "Aktifkan")
                            }
                            TextButton(onClick = { akanHapus = h }) { Text("Hapus") }
                        }
                        if (akanHapus?.id == h.id) {
                            Text("Hapus hadist ini?", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TombolBahaya("Ya, hapus", { onHapus(h); akanHapus = null })
                                TextButton(onClick = { akanHapus = null }) { Text("Batal") }
                            }
                        }
                    }
                }
            }
        }

        TombolSekunder("Kembali", onKembali)
    }
}
