package com.masjidlink.core.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventIslamTest {
    @Test fun daftarUrutDanBerlanjutSesudahEnamBulan() {
        val hariIni = LocalDate.of(2027, 6, 30)
        val daftar = KalenderEventIslam.mendatang(hariIni)
        assertTrue(daftar.isNotEmpty())
        assertTrue(daftar.zipWithNext().all { (a, b) -> !a.masehi.isAfter(b.masehi) })
        assertTrue(daftar.all { !it.masehi.isBefore(hariIni) && it.masehi.isBefore(hariIni.plusMonths(12)) })
        assertTrue(daftar.any { it.masehi.isAfter(hariIni.plusMonths(6)) })
    }

    @Test fun tanggalMasehiMengikutiHijriahDanKoreksi() {
        val hariIni = LocalDate.of(2027, 1, 1)
        val asli = KalenderEventIslam.mendatang(hariIni).first { it.nama == "Idulfitri" }
        val terkoreksi = KalenderEventIslam.mendatang(hariIni, 1).first { it.nama == "Idulfitri" }
        assertEquals(LocalDate.from(HijrahDate.of(asli.hijriah.tahun, 10, 1)), asli.masehi)
        assertEquals(asli.masehi.minusDays(1), terkoreksi.masehi)
    }
}
