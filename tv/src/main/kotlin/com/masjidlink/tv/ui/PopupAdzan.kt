package com.masjidlink.tv.ui

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.prayer.FaseLayar
import com.masjidlink.tv.TvState
import java.time.DayOfWeek
import java.time.Duration
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** Lama popup tampil sejak waktu sholat masuk. */
private val LAMA_POPUP: Duration = Duration.ofSeconds(30)
private const val JUMLAH_BIP = 5
private const val LAMA_BIP_MS = 700

/** Popup "Saatnya adzan" beserta bunyi notifikasi, muncul saat hitung mundur menjelang adzan habis. */
@Composable
fun PopupAdzan(s: TvState) {
    val fase = s.fase as? FaseLayar.Adzan ?: return
    val jeda = Duration.ofMinutes(s.data.config.jedaIqomahMenit[fase.waktu].toLong())
    // Hanya di awal fase adzan, agar tidak muncul terlambat bila TV baru dinyalakan.
    if (jeda.minus(fase.sisaIqomah) >= LAMA_POPUP) return

    val jumat = s.sekarang.atZone(s.zona.zone).dayOfWeek == DayOfWeek.FRIDAY
    val nama = if (fase.waktu == WaktuSholat.DZUHUR && jumat) "Jumat" else fase.waktu.label

    key(fase.waktu) {
        var ditutup by remember { mutableStateOf(false) }
        if (!ditutup) IsiPopup(nama) { ditutup = true }
    }
}

@Composable
private fun IsiPopup(nama: String, onTutup: () -> Unit) = Dialog(onDismissRequest = onTutup) {
    val fokus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fokus.requestFocus() } }
    LaunchedEffect(Unit) { bunyikanNotifikasi() }
    Column(
        Modifier.width(520.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0B3D2E)).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Saatnya adzan $nama", color = Color(0xFFE8C468), fontSize = 36.sp, lineHeight = 44.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Button(onClick = onTutup, modifier = Modifier.focusRequester(fokus)) { Text("Tutup", fontSize = 18.sp) }
    }
}

/** Bip berulang lewat kanal media. Berhenti dan dilepas bila popup ditutup. */
private suspend fun bunyikanNotifikasi() {
    val nada = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME) }.getOrNull() ?: return
    try {
        repeat(JUMLAH_BIP) {
            nada.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, LAMA_BIP_MS)
            delay(LAMA_BIP_MS + 500L)
        }
        awaitCancellation()
    } finally {
        nada.release()
    }
}
