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
import androidx.compose.ui.unit.dp
import com.masjidlink.core.model.Device
import java.time.Duration
import java.time.Instant
import java.util.Locale

@Composable
fun PairingScreen(
    state: PairingViewModel.UiState,
    onPindai: () -> Unit,
    onCabut: (String) -> Unit,
    onTutupPesan: () -> Unit,
    onKembali: () -> Unit,
) {
    var akanDicabut by remember { mutableStateOf<String?>(null) }

    Halaman("Pairing TV", Modifier.fillMaxSize()) {
        BannerPesan(state.galat, state.info, onTutupPesan)

        Text(
            "Di TV, buka aplikasi MasjidLink TV sampai muncul kode QR. Lalu tekan tombol di bawah dan arahkan kamera ke layar TV.",
            style = MaterialTheme.typography.bodyLarge,
        )
        TombolBesar(if (state.sibuk) "Memproses..." else "Pindai QR di TV", onPindai, aktif = !state.sibuk)

        Text("TV terpasang", style = MaterialTheme.typography.titleMedium)
        if (state.deviceUids.isEmpty()) {
            Text("Belum ada TV yang terpasang.", style = MaterialTheme.typography.bodyMedium)
        }
        state.deviceUids.forEach { uid ->
            val d = state.perangkat[uid]
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(d?.name?.ifBlank { null } ?: "TV (${uid.take(6)})", style = MaterialTheme.typography.titleMedium)
                        Text(statusTerakhir(d, Instant.now()), style = MaterialTheme.typography.bodyMedium)
                        d?.let { Text("Sisa ruang: ${formatUkuran(it.freeBytes)}", style = MaterialTheme.typography.bodyMedium) }
                    }
                    TombolBahaya("Cabut", { akanDicabut = uid }, aktif = !state.sibuk)
                }
            }
        }
        TombolSekunder("Kembali", onKembali)
    }

    akanDicabut?.let { uid ->
        AlertDialog(
            onDismissRequest = { akanDicabut = null },
            title = { Text("Cabut TV ini?") },
            text = { Text("TV tidak akan lagi menerima jadwal dan pengumuman dari masjid ini. Anda bisa memasangkannya lagi nanti.") },
            confirmButton = { TombolBahaya("Ya, cabut", { onCabut(uid); akanDicabut = null }) },
            dismissButton = { TextButton(onClick = { akanDicabut = null }) { Text("Tidak") } },
        )
    }
}

/** Kalimat status terakhir tersambung, mis. "Terakhir tersambung 5 menit lalu". */
fun statusTerakhir(d: Device?, sekarang: Instant): String {
    val t = d?.lastSeenAt ?: return "Belum pernah tersambung"
    val menit = Duration.between(t, sekarang).toMinutes().coerceAtLeast(0)
    return when {
        menit < 1 -> "Terakhir tersambung: baru saja"
        menit < 60 -> "Terakhir tersambung: $menit menit lalu"
        menit < 60 * 24 -> "Terakhir tersambung: ${menit / 60} jam lalu"
        else -> "Terakhir tersambung: ${menit / (60 * 24)} hari lalu"
    }
}

fun formatUkuran(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.0f MB", bytes / (1L shl 20).toDouble())
    else -> String.format(Locale.US, "%d KB", bytes / 1024)
}
