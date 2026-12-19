package com.masjidlink.core.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoUnit

/** Hari besar dan peringatan Islam dengan tanggal Hijriah yang tetap. */
data class EventIslam(val nama: String, val hijriah: TanggalHijriah, val masehi: LocalDate) {
    fun sisaHari(hariIni: LocalDate): Long = ChronoUnit.DAYS.between(hariIni, masehi)
}

object KalenderEventIslam {
    private data class Peringatan(val nama: String, val bulan: Int, val hari: Int)

    private val peringatan = listOf(
        Peringatan("Tahun Baru Islam", 1, 1),
        Peringatan("Puasa Tasu'a", 1, 9),
        Peringatan("Puasa Asyura", 1, 10),
        Peringatan("Maulid Nabi Muhammad SAW", 3, 12),
        Peringatan("Isra Mikraj", 7, 27),
        Peringatan("Nisfu Syaban", 8, 15),
        Peringatan("Awal Ramadhan", 9, 1),
        Peringatan("Nuzulul Quran", 9, 17),
        Peringatan("Idulfitri", 10, 1),
        Peringatan("Puasa Syawal", 10, 2),
        Peringatan("Awal Dzulhijjah", 12, 1),
        Peringatan("Puasa Tarwiyah", 12, 8),
        Peringatan("Puasa Arafah", 12, 9),
        Peringatan("Iduladha", 12, 10),
        Peringatan("Hari Tasyrik", 12, 11),
        Peringatan("Hari Tasyrik", 12, 12),
        Peringatan("Hari Tasyrik", 12, 13),
    )

    /** Daftar mendatang dari dua periode enam bulanan; tanggal diperbarui otomatis saat hari berganti. */
    fun mendatang(hariIni: LocalDate, koreksiHari: Int = 0): List<EventIslam> {
        val akhir = hariIni.plusMonths(12)
        val tahunHijriah = HijrahDate.from(hariIni).get(java.time.temporal.ChronoField.YEAR)
        val koreksi = koreksiHari.coerceIn(TanggalHijriah.KOREKSI_MIN, TanggalHijriah.KOREKSI_MAKS)
        return (tahunHijriah..tahunHijriah + 2).flatMap { tahun ->
            peringatan.map { p ->
                val tanggalHijriah = HijrahDate.of(tahun, p.bulan, p.hari)
                val masehi = LocalDate.from(tanggalHijriah).minusDays(koreksi.toLong())
                EventIslam(p.nama, TanggalHijriah(p.hari, p.bulan, tahun), masehi)
            }
        }.filter { !it.masehi.isBefore(hariIni) && it.masehi.isBefore(akhir) }
            .sortedWith(compareBy(EventIslam::masehi, EventIslam::nama))
    }
}
