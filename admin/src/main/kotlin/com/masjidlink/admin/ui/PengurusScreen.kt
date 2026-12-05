package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.Pengurus
import com.masjidlink.core.model.Undangan

@Composable
fun PengurusScreen(
    state: PengurusViewModel.UiState,
    onUndang: (String) -> Unit,
    onBatalkanUndangan: (Undangan) -> Unit,
    onHapus: (Pengurus) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var akanDihapus by remember { mutableStateOf<Pengurus?>(null) }

    Halaman("Pengurus Masjid", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)

        Text("Pengurus saat ini", style = MaterialTheme.typography.titleMedium)
        if (state.pengurus.isEmpty()) {
            Text("Belum ada data pengurus.", style = MaterialTheme.typography.bodyMedium)
        }
        state.pengurus.forEach { p ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.nama.ifBlank { p.email }, style = MaterialTheme.typography.titleMedium)
                        Text(p.email, style = MaterialTheme.typography.bodyMedium)
                        if (p.uid == state.uidSaya) Text("(Anda)", style = MaterialTheme.typography.bodySmall)
                    }
                    if (p.uid != state.uidSaya) {
                        TombolBahaya("Hapus", { akanDihapus = p }, aktif = !state.sibuk)
                    }
                }
            }
        }

        if (state.undangan.isNotEmpty()) {
            Text("Undangan menunggu", style = MaterialTheme.typography.titleMedium)
            state.undangan.forEach { u ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(u.email, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        TextButton(onClick = { onBatalkanUndangan(u) }) { Text("Batalkan") }
                    }
                }
            }
        }

        Text("Undang pengurus baru", style = MaterialTheme.typography.titleMedium)
        Text(
            "Masukkan email orang yang ingin diundang. Ia harus masuk ke aplikasi dengan email itu dan sudah memverifikasi emailnya.",
            style = MaterialTheme.typography.bodyMedium,
        )
        KolomIsian(email, { email = it.trim() }, "Email pengurus", keyboard = KeyboardType.Email)
        TombolBesar(
            if (state.sibuk) "Mengirim..." else "Kirim Undangan",
            { onUndang(email); email = "" },
            aktif = !state.sibuk,
        )
        TombolSekunder("Kembali", onKembali)
    }

    akanDihapus?.let { p ->
        AlertDialog(
            onDismissRequest = { akanDihapus = null },
            title = { Text("Hapus pengurus?") },
            text = { Text("${p.email.ifBlank { p.nama }} tidak akan bisa lagi mengelola masjid ini.") },
            confirmButton = { TombolBahaya("Ya, hapus", { onHapus(p); akanDihapus = null }) },
            dismissButton = { TextButton(onClick = { akanDihapus = null }) { Text("Tidak") } },
        )
    }
}
