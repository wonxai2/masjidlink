package com.masjidlink.core.prayer

import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import java.io.File
import java.time.Duration
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PhaseAndComparatorTest {
    private val zona = ZonaWaktu.WIB.zone
    private val hitung = JadwalComparator.jadwalUntuk(PrayerCalculator(), -6.2, 106.8166, zona)
    private val hari = LocalDate.of(2026, 12, 4)
    private val jadwal = listOf(hitung(hari.minusDays(1)), hitung(hari), hitung(hari.plusDays(1)))
    private val jeda = MenitPerWaktu(10, 10, 10, 7, 10)

    private fun fase(w: WaktuSholat, menit: Long) = PhaseResolver.tentukan(
        jadwal[1][w].toInstant().plus(Duration.ofMinutes(menit)), jadwal, jeda, 10,
    )

    @Test
    fun urutanFase() {
        assertTrue(fase(WaktuSholat.DZUHUR, -1) is FaseSholat.Menunggu)
        assertTrue(fase(WaktuSholat.DZUHUR, 0) is FaseSholat.Iqomah)
        assertTrue(fase(WaktuSholat.DZUHUR, 10) is FaseSholat.Sholat)
        assertTrue(fase(WaktuSholat.DZUHUR, 20) is FaseSholat.Menunggu)
    }

    @Test
    fun setelahIsyaMenungguSubuhBesok() {
        val f = fase(WaktuSholat.ISYA, 60) as FaseSholat.Menunggu
        assertEquals(WaktuSholat.SUBUH, f.berikutnya)
        assertEquals(hari.plusDays(1), f.pada.toLocalDate())
    }

    @Test
    fun pembandingMenghitungSelisih() {
        val j = hitung(hari)
        val baris = WaktuSholat.entries.joinToString(",") { j[it].toLocalTime().withSecond(0).withNano(0).minusMinutes(3).toString() }
        val csv = "tanggal,subuh,dzuhur,ashar,maghrib,isya\n$hari,$baris"
        val selisih = JadwalComparator.bandingkan(JadwalComparator.bacaCsv(csv), hitung)
        assertEquals(5, selisih.size)
        assertTrue(selisih.all { it.menit == 3L })
    }

    /**
     * Bandingkan dengan jadwal resmi:
     * JADWAL_CSV=/path/jadwal.csv JADWAL_LAT=-6.2 JADWAL_LNG=106.8166 JADWAL_ZONA=Asia/Jakarta
     * ./gradlew :core:testDebugUnitTest --tests '*cocokDenganJadwalResmi' --rerun-tasks -i
     */
    @Test
    fun cocokDenganJadwalResmi() {
        val path = System.getenv("JADWAL_CSV")
        assumeTrue("JADWAL_CSV tidak diset", !path.isNullOrBlank())
        fun env(nama: String) = requireNotNull(System.getenv(nama)) { "$nama wajib diset" }
        val pembanding = JadwalComparator.jadwalUntuk(
            PrayerCalculator(),
            env("JADWAL_LAT").toDouble(),
            env("JADWAL_LNG").toDouble(),
            java.time.ZoneId.of(env("JADWAL_ZONA")),
        )
        val toleransi = System.getenv("JADWAL_TOLERANSI")?.toLong() ?: 2L
        val selisih = JadwalComparator.bandingkan(JadwalComparator.bacaCsv(File(path!!).readText()), pembanding)
        val laporan = JadwalComparator.laporan(selisih, toleransi)
        println(laporan)
        assertTrue(laporan, selisih.all { kotlin.math.abs(it.menit) <= toleransi })
    }
}
