package com.masjidlink.core.prayer

import com.masjidlink.core.model.WaktuSholat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

data class JadwalResmi(val tanggal: LocalDate, val waktu: Map<WaktuSholat, LocalTime>)

data class Selisih(
    val tanggal: LocalDate,
    val waktu: WaktuSholat,
    val resmi: LocalTime,
    val hitung: LocalTime,
) {
    /** Positif berarti hasil hitung lebih lambat daripada jadwal resmi. */
    val menit: Long get() = Duration.between(resmi, hitung).toMinutes()
}

/**
 * Pembanding dengan jadwal resmi Kemenag. Format CSV (disalin dari situs Bimas Islam):
 * tanggal,subuh,dzuhur,ashar,maghrib,isya
 * 2026-12-01,04:05,11:42,15:07,17:57,19:12   (angka contoh format saja)
 */
object JadwalComparator {
    private const val HEADER = "tanggal,subuh,dzuhur,ashar,maghrib,isya"

    fun bacaCsv(teks: String): List<JadwalResmi> {
        val baris = teks.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        require(baris.firstOrNull()?.lowercase() == HEADER) { "Baris pertama harus: $HEADER" }
        return baris.drop(1).map { satu ->
            val kolom = satu.split(",").map { it.trim() }
            require(kolom.size == 6) { "Jumlah kolom salah: $satu" }
            JadwalResmi(
                tanggal = LocalDate.parse(kolom[0]),
                waktu = WaktuSholat.entries.mapIndexed { i, w -> w to LocalTime.parse(kolom[i + 1]) }.toMap(),
            )
        }
    }

    fun bandingkan(
        resmi: List<JadwalResmi>,
        hitung: (LocalDate) -> JadwalHarian,
    ): List<Selisih> = resmi.flatMap { hari ->
        val hasil = hitung(hari.tanggal)
        hari.waktu.map { (w, jam) -> Selisih(hari.tanggal, w, jam, hasil[w].toLocalTime().withSecond(0).withNano(0)) }
    }

    fun laporan(selisih: List<Selisih>, toleransiMenit: Long = 2): String = buildString {
        appendLine("Dibandingkan: ${selisih.size} waktu, toleransi $toleransiMenit menit")
        WaktuSholat.entries.forEach { w ->
            val s = selisih.filter { it.waktu == w }
            if (s.isNotEmpty()) {
                appendLine("${w.label}: min ${s.minOf { it.menit }}, maks ${s.maxOf { it.menit }} menit")
            }
        }
        selisih.filter { abs(it.menit) > toleransiMenit }.forEach {
            appendLine("LEWAT ${it.tanggal} ${it.waktu.label}: resmi ${it.resmi}, hitung ${it.hitung}")
        }
    }

    fun jadwalUntuk(
        calculator: PrayerCalculator,
        lat: Double,
        lng: Double,
        zona: ZoneId,
    ): (LocalDate) -> JadwalHarian = { calculator.hitung(it, lat, lng, zona) }
}
