package com.masjidlink.core.prayer

import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculatorTest {
    private val tanggal = LocalDate.of(2026, 12, 4)

    private fun jakarta(k: KriteriaHisab = KriteriaHisab(), koreksi: MenitPerWaktu = MenitPerWaktu()) =
        PrayerCalculator(k).hitung(tanggal, -6.2, 106.8166, ZonaWaktu.WIB.zone, koreksi)

    private fun menit(a: JadwalHarian, b: JadwalHarian, w: WaktuSholat) = Duration.between(a[w], b[w]).toMinutes()

    @Test
    fun urutanWaktuBenar() {
        val j = jakarta()
        val urut = listOf(
            j[WaktuSholat.SUBUH], j.terbit, j[WaktuSholat.DZUHUR],
            j[WaktuSholat.ASHAR], j[WaktuSholat.MAGHRIB], j[WaktuSholat.ISYA],
        )
        assertEquals(urut.sorted(), urut)
        urut.forEach { assertEquals(tanggal, it.toLocalDate()) }
    }

    @Test
    fun dzuhurJakartaDekatTengahHariMatahari() {
        val dzuhur = jakarta()[WaktuSholat.DZUHUR].toLocalTime()
        assertTrue("Dzuhur $dzuhur", dzuhur.isAfter(LocalTime.of(11, 40)) && dzuhur.isBefore(LocalTime.of(11, 50)))
    }

    @Test
    fun ihtiyatMenggeserWaktu() {
        val tanpa = jakarta(KriteriaHisab(ihtiyatMenit = 0))
        val dengan = jakarta()
        WaktuSholat.entries.forEach { assertEquals(2L, menit(tanpa, dengan, it)) }
        assertEquals(-2L, Duration.between(tanpa.terbit, dengan.terbit).toMinutes())
    }

    @Test
    fun koreksiBerlakuPerWaktu() {
        val dasar = jakarta()
        val ubah = jakarta(koreksi = MenitPerWaktu(subuh = 3, ashar = -4))
        assertEquals(3L, menit(dasar, ubah, WaktuSholat.SUBUH))
        assertEquals(-4L, menit(dasar, ubah, WaktuSholat.ASHAR))
        assertEquals(0L, menit(dasar, ubah, WaktuSholat.ISYA))
    }

    @Test
    fun sudutMempengaruhiSubuhDanIsya() {
        val dasar = jakarta()
        val kecil = jakarta(KriteriaHisab(sudutSubuh = 18.0, sudutIsya = 17.0))
        assertTrue(kecil[WaktuSholat.SUBUH].isAfter(dasar[WaktuSholat.SUBUH]))
        assertTrue(kecil[WaktuSholat.ISYA].isBefore(dasar[WaktuSholat.ISYA]))
    }

    @Test
    fun tigaZonaWaktuIndonesia() {
        val c = PrayerCalculator()
        val kota = listOf(
            Triple(-6.2 to 106.8166, ZonaWaktu.WIB, 7),
            Triple(-5.147 to 119.432, ZonaWaktu.WITA, 8),
            Triple(-2.533 to 140.717, ZonaWaktu.WIT, 9),
        )
        kota.forEach { (pos, zona, offset) ->
            val dzuhur = c.hitung(tanggal, pos.first, pos.second, zona.zone)[WaktuSholat.DZUHUR]
            assertEquals(offset * 3600, dzuhur.offset.totalSeconds)
            assertTrue("${zona.label} $dzuhur", dzuhur.hour in 11..12)
        }
    }
}
