package com.masjidlink.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.masjidlink.core.prayer.KalenderEventIslam
import com.masjidlink.tv.R
import com.masjidlink.tv.TvState
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val emasIqomah = Color(0xFFE5C575)
private val biruIqomah = Brush.verticalGradient(listOf(Color(0xFF1A4B77), Color(0xFF102A4D)))

/** Menutup angka contoh pada gambar referensi dengan hitung mundur dan event yang hidup. */
@Composable
fun LayarMenjelangIqomah(s: TvState, sisa: Duration) {
    val hariIni = s.sekarang.atZone(s.zona.zone).toLocalDate()
    val daftar = remember(hariIni, s.pengaturan.koreksiHijriah) {
        KalenderEventIslam.mendatang(hariIni, s.pengaturan.koreksiHijriah)
    }
    val konfigurasi = s.data.config
    val tanggalUtama = remember(konfigurasi.eventTanggal) {
        runCatching { LocalDate.parse(konfigurasi.eventTanggal.trim()) }.getOrNull()
    }
    val utamaKustom = konfigurasi.eventNama.isNotBlank() && tanggalUtama != null && !tanggalUtama.isBefore(hariIni)
    val ramadhan = daftar.firstOrNull { it.hijriah.bulan == 9 && it.hijriah.hari == 1 }
    val namaUtama = if (utamaKustom) konfigurasi.eventNama.trim() else ramadhan?.let { "1 Ramadhan ${it.hijriah.tahun} H" }
    val hariUtama = if (utamaKustom) ChronoUnit.DAYS.between(hariIni, tanggalUtama) else ramadhan?.sisaHari(hariIni)
    val islam = daftar.firstOrNull { !utamaKustom && it != ramadhan || utamaKustom && (it.nama != namaUtama || it.masehi != tanggalUtama) }
        ?: daftar.firstOrNull()

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val skala = minOf(constraints.maxWidth / 1704f, constraints.maxHeight / 960f)
        CompositionLocalProvider(LocalDensity provides Density(skala, 1f)) {
            Box(Modifier.width(1704.dp).height(960.dp).align(Alignment.Center)) {
                Image(
                    painter = painterResource(R.drawable.iqomah_menjelang),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                )

                Column(
                    Modifier.offset(596.dp, 342.dp).width(512.dp).height(216.dp)
                        .background(biruIqomah, RoundedCornerShape(24.dp))
                        .border(3.dp, emasIqomah, RoundedCornerShape(24.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val detik = ((sisa.toMillis() + 999) / 1000).coerceAtLeast(0)
                    Box(Modifier.height(162.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "%02d:%02d".format(detik / 60, detik % 60),
                            color = Color.White,
                            fontSize = 145.sp,
                            lineHeight = 150.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                    Text(
                        "Menuju Iqomah", color = emasIqomah, fontSize = 37.sp,
                        lineHeight = 44.sp, fontWeight = FontWeight.Bold,
                    )
                }

                KartuEventIqomah(
                    nama = islam?.nama ?: "Event Islam",
                    sisaHari = islam?.sisaHari(hariIni),
                    modifier = Modifier.offset(482.dp, 743.dp),
                )
                KartuEventIqomah(
                    nama = namaUtama ?: "Event utama",
                    sisaHari = hariUtama,
                    modifier = Modifier.offset(1000.dp, 743.dp),
                )
            }
        }
    }
}

@Composable
private fun KartuEventIqomah(nama: String, sisaHari: Long?, modifier: Modifier) {
    Column(
        modifier.width(338.dp).height(96.dp)
            .background(biruIqomah, RoundedCornerShape(8.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(47.dp), contentAlignment = Alignment.Center) {
            Text(
                nama.uppercase(), color = emasIqomah,
                fontSize = if (nama.length > 24) 23.sp else 29.sp,
                lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            when (sisaHari) {
                null -> "Jadwal menyusul"
                0L -> "Hari ini"
                else -> "$sisaHari Hari Lagi"
            },
            color = Color(0xFF102A4D), fontSize = 35.sp, lineHeight = 45.sp,
            fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.width(304.dp).height(45.dp)
                .background(emasIqomah, RoundedCornerShape(9.dp)),
        )
    }
}
