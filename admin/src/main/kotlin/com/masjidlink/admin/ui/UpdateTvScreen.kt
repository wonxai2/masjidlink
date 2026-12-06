package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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

/** Layar superadmin: mengisi link Google Drive APK untuk update otomatis aplikasi TV. */
@Composable
fun UpdateTvScreen(
    state: UpdateTvViewModel.UiState,
    onSimpan: (link: String, versionCode: String, versionName: String, sha256: String, catatan: String) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    var link by remember { mutableStateOf("") }
    var kode by remember { mutableStateOf("") }
    var nama by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var catatan by remember { mutableStateOf("") }

    // Isi form dengan nilai tersimpan sekali, begitu data selesai dimuat.
    var terisi by remember { mutableStateOf(false) }
    LaunchedEffect(state.memuat, state.saatIni) {
        if (!state.memuat && !terisi) {
            terisi = true
            link = state.saatIni.linkDrive
            kode = state.saatIni.versionCode.takeIf { it > 0 }?.toString().orEmpty()
            nama = state.saatIni.versionName
            sha = state.saatIni.sha256
            catatan = state.saatIni.catatan
        }
    }

    Halaman("Update Aplikasi TV", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)
        if (!state.superadmin) {
            Text(
                "Menu ini hanya untuk superadmin.",
                style = MaterialTheme.typography.bodyLarge,
            )
            TombolSekunder("Kembali", onKembali)
            return@Halaman
        }

        if (state.saatIni.aktif) {
            Text(
                "Update aktif: versi ${state.saatIni.versionName.ifBlank { "-" }} (kode ${state.saatIni.versionCode})",
                style = MaterialTheme.typography.titleMedium,
            )
        } else {
            Text("Belum ada update yang dipublikasikan.", style = MaterialTheme.typography.bodyLarge)
        }

        KolomIsian(
            nilai = link, onUbah = { link = it }, label = "Link Google Drive APK",
            keyboard = KeyboardType.Uri,
            petunjuk = "Bagikan file APK di Drive dengan akses 'Siapa saja yang memiliki link', lalu tempel di sini.",
        )
        KolomIsian(
            nilai = kode, onUbah = { kode = it.filter(Char::isDigit) }, label = "Kode versi (angka)",
            keyboard = KeyboardType.Number,
            petunjuk = "Harus sama dengan versionCode APK dan lebih besar dari versi TV saat ini.",
        )
        KolomIsian(nilai = nama, onUbah = { nama = it }, label = "Nama versi (opsional)", petunjuk = "Contoh: 1.1.0")
        KolomIsian(
            nilai = sha, onUbah = { sha = it }, label = "SHA-256 APK (opsional)",
            petunjuk = "Disarankan: TV menolak berkas yang hash-nya tidak cocok.",
        )
        KolomIsian(nilai = catatan, onUbah = { catatan = it }, label = "Catatan (opsional)")

        TombolBesar("Simpan dan Kirim Update ke TV", { onSimpan(link, kode, nama, sha, catatan) }, aktif = !state.memuat)
        TombolSekunder("Kembali", onKembali)
    }
}
