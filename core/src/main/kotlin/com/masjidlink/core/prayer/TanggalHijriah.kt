package com.masjidlink.core.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate

/** Tanggal Hijriah (kalender Umm al-Qura) dengan koreksi hari manual. */
data class TanggalHijriah(val hari: Int, val bulan: Int, val tahun: Int) {
    val namaBulan: String get() = NAMA_BULAN[bulan - 1]

    fun teks(): String = "$hari $namaBulan $tahun H"

    companion object {
        val NAMA_BULAN = listOf(
            "Muharram", "Safar", "Rabiul Awal", "Rabiul Akhir",
            "Jumadil Awal", "Jumadil Akhir", "Rajab", "Syaban",
            "Ramadhan", "Syawal", "Dzulkaidah", "Dzulhijjah",
        )
        const val KOREKSI_MIN = -3
        const val KOREKSI_MAKS = 3

        /**
         * @param koreksiHari selisih hari terhadap Umm al-Qura (dibatasi -3..3), mis. mengikuti sidang isbat.
         * @param setelahMaghrib bila true, hari Hijriah dimajukan satu hari (hari Hijriah berganti saat Maghrib).
         */
        fun dari(
            tanggal: LocalDate,
            koreksiHari: Int = 0,
            setelahMaghrib: Boolean = false,
        ): TanggalHijriah {
            val geser = koreksiHari.coerceIn(KOREKSI_MIN, KOREKSI_MAKS) + if (setelahMaghrib) 1 else 0
            val h = HijrahDate.from(tanggal.plusDays(geser.toLong()))
            return TanggalHijriah(
                hari = h.get(java.time.temporal.ChronoField.DAY_OF_MONTH),
                bulan = h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR),
                tahun = h.get(java.time.temporal.ChronoField.YEAR),
            )
        }
    }
}
