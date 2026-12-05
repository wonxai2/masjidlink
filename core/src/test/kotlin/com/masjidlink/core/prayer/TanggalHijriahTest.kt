package com.masjidlink.core.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TanggalHijriahTest {
    private val hari = LocalDate.of(2026, 12, 4)

    @Test
    fun awalRamadhanDikonversiBenar() {
        val masehi = LocalDate.from(HijrahDate.of(1447, 9, 1))
        val h = TanggalHijriah.dari(masehi)
        assertEquals(TanggalHijriah(1, 9, 1447), h)
        assertEquals("Ramadhan", h.namaBulan)
        assertEquals("1 Ramadhan 1447 H", h.teks())
    }

    @Test
    fun koreksiPlusSatuSamaDenganHariBerikutnya() {
        assertEquals(
            TanggalHijriah.dari(hari.plusDays(1)),
            TanggalHijriah.dari(hari, koreksiHari = 1),
        )
    }

    @Test
    fun koreksiMinusSatuSamaDenganHariSebelumnya() {
        assertEquals(
            TanggalHijriah.dari(hari.minusDays(1)),
            TanggalHijriah.dari(hari, koreksiHari = -1),
        )
    }

    @Test
    fun setelahMaghribMajuSatuHari() {
        assertEquals(
            TanggalHijriah.dari(hari, koreksiHari = 1),
            TanggalHijriah.dari(hari, setelahMaghrib = true),
        )
    }

    @Test
    fun koreksiDanSetelahMaghribDijumlahkan() {
        assertEquals(
            TanggalHijriah.dari(hari.plusDays(3)),
            TanggalHijriah.dari(hari, koreksiHari = 2, setelahMaghrib = true),
        )
    }

    @Test
    fun koreksiDibatasiTigaHari() {
        assertEquals(
            TanggalHijriah.dari(hari.plusDays(3)),
            TanggalHijriah.dari(hari, koreksiHari = 99),
        )
        assertEquals(
            TanggalHijriah.dari(hari.minusDays(3)),
            TanggalHijriah.dari(hari, koreksiHari = -99),
        )
    }

    @Test
    fun akhirBulanBerpindahKeBulanBerikutnya() {
        val awal = HijrahDate.of(1447, 9, 1)
        val akhir = LocalDate.from(awal.plus(awal.lengthOfMonth() - 1L, java.time.temporal.ChronoUnit.DAYS))
        assertEquals(awal.lengthOfMonth(), TanggalHijriah.dari(akhir).hari)
        assertEquals(TanggalHijriah(1, 10, 1447), TanggalHijriah.dari(akhir, koreksiHari = 1))
    }

    @Test
    fun duaBelasNamaBulan() {
        assertEquals(12, TanggalHijriah.NAMA_BULAN.size)
        assertEquals("Muharram", TanggalHijriah.NAMA_BULAN.first())
        assertEquals("Dzulhijjah", TanggalHijriah.NAMA_BULAN.last())
    }
}
