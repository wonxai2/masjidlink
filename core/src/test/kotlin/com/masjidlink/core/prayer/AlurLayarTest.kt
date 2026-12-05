package com.masjidlink.core.prayer

import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlurLayarTest {
    private val zona = ZonaWaktu.WIB.zone
    private val hitung = JadwalComparator.jadwalUntuk(PrayerCalculator(), -6.2, 106.8166, zona)
    private val hari = LocalDate.of(2026, 12, 4)
    private val jadwal = listOf(hitung(hari.minusDays(1)), hitung(hari), hitung(hari.plusDays(1)))
    private val jeda = MenitPerWaktu(10, 10, 10, 7, 10)

    private fun pada(w: WaktuSholat, offsetDetik: Long): Instant =
        jadwal[1][w].toInstant().plusSeconds(offsetDetik)

    private fun fase(w: WaktuSholat, offsetDetik: Long, durasiSholat: Int = 10): FaseLayar =
        AlurLayar.tentukan(pada(w, offsetDetik), jadwal, jeda, durasiSholat)

    @Test
    fun normalJauhSebelumAdzan() {
        val f = fase(WaktuSholat.DZUHUR, -30 * 60)
        assertTrue(f is FaseLayar.Normal)
        assertEquals(WaktuSholat.DZUHUR, (f as FaseLayar.Normal).berikutnya)
    }

    @Test
    fun menjelangTepatDiBatasSepuluhMenit() {
        val f = fase(WaktuSholat.DZUHUR, -10 * 60)
        assertTrue(f is FaseLayar.Menjelang)
        assertEquals(Duration.ofMinutes(10), (f as FaseLayar.Menjelang).sisa)
    }

    @Test
    fun masihNormalSatuDetikSebelumJendelaMenjelang() {
        assertTrue(fase(WaktuSholat.DZUHUR, -10 * 60 - 1) is FaseLayar.Normal)
    }

    @Test
    fun menjelangSatuDetikSebelumAdzan() {
        val f = fase(WaktuSholat.DZUHUR, -1)
        assertTrue(f is FaseLayar.Menjelang)
        assertEquals(Duration.ofSeconds(1), (f as FaseLayar.Menjelang).sisa)
    }

    @Test
    fun adzanDimulaiTepatSaatWaktuMasuk() {
        val f = fase(WaktuSholat.DZUHUR, 0)
        assertTrue(f is FaseLayar.Adzan)
        assertEquals(Duration.ofMinutes(10), (f as FaseLayar.Adzan).sisaIqomah)
    }

    @Test
    fun adzanMasihBerlangsungSatuDetikSebelumDuaMenit() {
        assertTrue(fase(WaktuSholat.DZUHUR, 2 * 60 - 1) is FaseLayar.Adzan)
    }

    @Test
    fun iqomahDimulaSetelahDuaMenit() {
        val f = fase(WaktuSholat.DZUHUR, 2 * 60)
        assertTrue(f is FaseLayar.Iqomah)
        assertEquals(Duration.ofMinutes(8), (f as FaseLayar.Iqomah).sisa)
    }

    @Test
    fun iqomahMasihAdaSatuDetikSebelumSholat() {
        val f = fase(WaktuSholat.DZUHUR, 10 * 60 - 1)
        assertTrue(f is FaseLayar.Iqomah)
        assertEquals(Duration.ofSeconds(1), (f as FaseLayar.Iqomah).sisa)
    }

    @Test
    fun sholatDimulaiTepatSaatIqomahHabis() {
        val f = fase(WaktuSholat.DZUHUR, 10 * 60)
        assertTrue(f is FaseLayar.Sholat)
        assertEquals(Duration.ofMinutes(10), (f as FaseLayar.Sholat).sisa)
    }

    @Test
    fun kembaliNormalSetelahSholatSelesai() {
        assertTrue(fase(WaktuSholat.DZUHUR, 20 * 60 - 1) is FaseLayar.Sholat)
        assertTrue(fase(WaktuSholat.DZUHUR, 20 * 60) is FaseLayar.Normal)
    }

    @Test
    fun jendelaAdzanDipangkasBilaJedaIqomahPendek() {
        val pendek = MenitPerWaktu(1, 1, 1, 1, 1)
        val f = AlurLayar.tentukan(pada(WaktuSholat.ASHAR, 0), jadwal, pendek, 10)
        assertTrue(f is FaseLayar.Adzan)
        val g = AlurLayar.tentukan(pada(WaktuSholat.ASHAR, 59), jadwal, pendek, 10)
        assertTrue(g is FaseLayar.Adzan)
        val h = AlurLayar.tentukan(pada(WaktuSholat.ASHAR, 60), jadwal, pendek, 10)
        assertTrue(h is FaseLayar.Sholat)
    }

    @Test
    fun jedaIqomahNolLangsungSholatTanpaAdzan() {
        val nol = MenitPerWaktu(0, 0, 0, 0, 0)
        val f = AlurLayar.tentukan(pada(WaktuSholat.ISYA, 0), jadwal, nol, 10)
        assertTrue(f is FaseLayar.Sholat)
    }

    @Test
    fun maghribMemakaiJedaTujuhMenit() {
        val f = fase(WaktuSholat.MAGHRIB, 3 * 60)
        assertTrue(f is FaseLayar.Iqomah)
        assertEquals(Duration.ofMinutes(4), (f as FaseLayar.Iqomah).sisa)
    }

    @Test
    fun setelahIsyaMenungguSubuhBesok() {
        val f = fase(WaktuSholat.ISYA, 60 * 60)
        assertTrue(f is FaseLayar.Normal)
        assertEquals(WaktuSholat.SUBUH, (f as FaseLayar.Normal).berikutnya)
        assertEquals(hari.plusDays(1), f.pada.toLocalDate())
    }

    @Test
    fun menjelangLebihLamaDariBawaan() {
        val f = AlurLayar.tentukan(
            pada(WaktuSholat.DZUHUR, -15 * 60), jadwal, jeda, 10,
            menjelang = Duration.ofMinutes(15),
        )
        assertTrue(f is FaseLayar.Menjelang)
    }

    @Test
    fun menjelangNolBerartiNonaktif() {
        val f = AlurLayar.tentukan(
            pada(WaktuSholat.DZUHUR, -1), jadwal, jeda, 10,
            menjelang = Duration.ZERO,
        )
        assertTrue(f is FaseLayar.Normal)
    }

    @Test
    fun menjelangBisaDiatur() {
        val f = AlurLayar.tentukan(
            pada(WaktuSholat.SUBUH, -5 * 60), jadwal, jeda, 10,
            menjelang = Duration.ofMinutes(3),
        )
        assertTrue(f is FaseLayar.Normal)
    }
}
