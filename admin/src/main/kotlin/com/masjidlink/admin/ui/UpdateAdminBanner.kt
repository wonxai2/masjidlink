package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.masjidlink.admin.update.StatusUpdateAdmin
import com.masjidlink.core.model.UpdateAdmin

/** Banner di dalam app: menampilkan update aplikasi admin dan tombol untuk mengunduh lalu memasangnya. */
@Composable
fun UpdateAdminBanner(status: StatusUpdateAdmin, onUnduh: () -> Unit) {
    if (status is StatusUpdateAdmin.Tidak) return
    val u: UpdateAdmin = when (status) {
        is StatusUpdateAdmin.Tersedia -> status.update
        is StatusUpdateAdmin.Mengunduh -> status.update
        is StatusUpdateAdmin.Memasang -> status.update
        is StatusUpdateAdmin.Gagal -> status.update
        StatusUpdateAdmin.Tidak -> return
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Update tersedia: versi ${u.versionName.ifBlank { u.versionCode.toString() }}",
                style = MaterialTheme.typography.titleMedium,
            )
            if (u.catatan.isNotBlank()) Text(u.catatan, style = MaterialTheme.typography.bodyMedium)
            when (status) {
                is StatusUpdateAdmin.Tersedia ->
                    TextButton(onClick = onUnduh) { Text("Unduh dan Pasang") }
                is StatusUpdateAdmin.Mengunduh ->
                    Text("Mengunduh update...", style = MaterialTheme.typography.bodyMedium)
                is StatusUpdateAdmin.Memasang ->
                    Text("Menyiapkan pemasangan. Ikuti layar konfirmasi Android.", style = MaterialTheme.typography.bodyMedium)
                is StatusUpdateAdmin.Gagal -> {
                    Text(status.pesan, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onUnduh) { Text("Coba lagi") }
                }
                StatusUpdateAdmin.Tidak -> Unit
            }
        }
    }
}
