package com.masjidlink.tv.prayer

import com.masjidlink.core.prayer.JadwalHarian
import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import com.masjidlink.core.prayer.FaseLayar
import com.masjidlink.core.prayer.AlurLayar
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FaseLayarTest {

    private val zona = ZonaWaktu.WIB
    private val base = Instant.parse("2024-01-15T00:00:00Z")

    private fun jadwal(subuh: Int, dzuhur: Int, ashar: Int, maghrib: Int, isya: Int): List<JadwalHarian> {
        val zoneId = ZoneId.of("Asia/Jakarta")
        val todayMap = mapOf(
            WaktuSholat.SUBUH to base.plusSeconds(subuh * 60L).atZone(zoneId),
            WaktuSholat.DZUHUR to base.plusSeconds(dzuhur * 60L).atZone(zoneId),
            WaktuSholat.ASHAR to base.plusSeconds(ashar * 60L).atZone(zoneId),
            WaktuSholat.MAGHRIB to base.plusSeconds(maghrib * 60L).atZone(zoneId),
            WaktuSholat.ISYA to base.plusSeconds(isya * 60L).atZone(zoneId),
        )
        val tomorrowMap = mapOf(
            WaktuSholat.SUBUH to base.plusSeconds(86400 + subuh * 60L).atZone(zoneId),
            WaktuSholat.DZUHUR to base.plusSeconds(86400 + dzuhur * 60L).atZone(zoneId),
            WaktuSholat.ASHAR to base.plusSeconds(86400 + ashar * 60L).atZone(zoneId),
            WaktuSholat.MAGHRIB to base.plusSeconds(86400 + maghrib * 60L).atZone(zoneId),
            WaktuSholat.ISYA to base.plusSeconds(86400 + isya * 60L).atZone(zoneId),
        )
        return listOf(
            JadwalHarian(tanggal = LocalDate.of(2024, 1, 15), waktu = todayMap, terbit = todayMap[WaktuSholat.SUBUH]!!),
            JadwalHarian(tanggal = LocalDate.of(2024, 1, 16), waktu = tomorrowMap, terbit = tomorrowMap[WaktuSholat.SUBUH]!!),
        )
    }

    @Test
    fun normal_ketika_belum_menjelang_adzan() {
        val now = Instant.parse("2024-01-15T03:00:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Normal>(fase)
        assertEquals(WaktuSholat.SUBUH, fase.berikutnya)
    }

    @Test
    fun menjelang_adzan_ketika_sisa_kurang_dari_10_menit() {
        val now = Instant.parse("2024-01-15T04:55:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Menjelang>(fase)
        assertEquals(WaktuSholat.SUBUH, fase.berikutnya)
    }

    @Test
    fun adzan_ketika_selama_jendela_adzan_sebelum_iqomah() {
        val now = Instant.parse("2024-01-15T05:01:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(subuh = 10),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Adzan>(fase)
        assertEquals(WaktuSholat.SUBUH, fase.waktu)
    }

    @Test
    fun iqomah_setelah_jendela_adzan_berakhir() {
        val now = Instant.parse("2024-01-15T05:08:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(subuh = 10),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Iqomah>(fase)
        assertEquals(WaktuSholat.SUBUH, fase.waktu)
    }

    @Test
    fun sholat_selama_durasi_sholat_setelah_iqomah() {
        val now = Instant.parse("2024-01-15T05:15:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(subuh = 10),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Sholat>(fase)
        assertEquals(WaktuSholat.SUBUH, fase.waktu)
    }

    @Test
    fun kembali_ke_normal_setelah_sholat_selesai() {
        val now = Instant.parse("2024-01-15T05:25:00Z")
        val fase = AlurLayar.tentukan(
            now = now,
            jadwal = jadwal(300, 720, 900, 1080, 1200),
            jedaIqomah = MenitPerWaktu(),
            durasiSholatMenit = 10,
        )
        assertIs<FaseLayar.Normal>(fase)
        assertEquals(WaktuSholat.DZUHUR, fase.berikutnya)
    }
}
