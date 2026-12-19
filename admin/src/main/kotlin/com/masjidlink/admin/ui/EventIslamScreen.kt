package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.masjidlink.core.prayer.KalenderEventIslam
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val formatEvent = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))

@Composable
fun EventIslamScreen(zona: ZoneId, onKembali: () -> Unit) {
    var hariIni by remember(zona) { mutableStateOf(LocalDate.now(zona)) }
    LaunchedEffect(zona) {
        while (true) {
            hariIni = LocalDate.now(zona)
            delay(60_000L)
        }
    }
    val daftar = KalenderEventIslam.mendatang(hariIni)
    Halaman("Event Islam", Modifier.fillMaxSize()) {
        Text(
            "Diurutkan dari tanggal terdekat untuk 12 bulan ke depan. Daftar dihitung ulang otomatis setiap hari, termasuk saat memasuki periode enam bulan berikutnya. Tanggal Masehi mengikuti kalender Umm al-Qura; tanggal resmi Indonesia dapat berbeda mengikuti hasil sidang isbat.",
            style = MaterialTheme.typography.bodyMedium,
        )
        daftar.forEach { event ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(event.nama, style = MaterialTheme.typography.titleMedium)
                    Text("${event.hijriah.teks()}  •  ${event.masehi.format(formatEvent)}", style = MaterialTheme.typography.bodyMedium)
                    val sisa = event.sisaHari(hariIni)
                    Text(if (sisa == 0L) "Hari ini" else "$sisa hari lagi", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        TombolSekunder("Kembali", onKembali)
    }
}
