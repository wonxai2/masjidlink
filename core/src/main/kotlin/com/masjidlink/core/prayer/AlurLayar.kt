package com.masjidlink.core.prayer

import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Alur layar TV: Normal -> Menjelang adzan -> Adzan -> Iqomah -> Sholat -> Normal.
 */
sealed interface FaseLayar {
    data class Normal(val berikutnya: WaktuSholat, val pada: ZonedDateTime, val sisa: Duration) : FaseLayar
    data class Menjelang(val berikutnya: WaktuSholat, val pada: ZonedDateTime, val sisa: Duration) : FaseLayar
    data class Adzan(val waktu: WaktuSholat, val sisaIqomah: Duration) : FaseLayar
    data class Iqomah(val waktu: WaktuSholat, val sisa: Duration) : FaseLayar
    data class Sholat(val waktu: WaktuSholat, val sisa: Duration) : FaseLayar
}

object AlurLayar {
    val MENJELANG_BAWAAN: Duration = Duration.ofMinutes(10)
    val ADZAN_BAWAAN: Duration = Duration.ofMinutes(2)

    /**
     * Memetakan [PhaseResolver] ke fase layar. Jendela adzan tidak pernah melebihi
     * jeda iqomah sehingga hitung mundur iqomah selalu tetap ada.
     */
    fun tentukan(
        now: Instant,
        jadwal: List<JadwalHarian>,
        jedaIqomah: MenitPerWaktu,
        durasiSholatMenit: Int,
        menjelang: Duration = MENJELANG_BAWAAN,
        durasiAdzan: Duration = ADZAN_BAWAAN,
    ): FaseLayar = when (val f = PhaseResolver.tentukan(now, jadwal, jedaIqomah, durasiSholatMenit)) {
        is FaseSholat.Sholat -> FaseLayar.Sholat(f.waktu, f.sisa)
        is FaseSholat.Iqomah -> {
            val jeda = Duration.ofMinutes(jedaIqomah[f.waktu].toLong())
            val jendelaAdzan = minOf(durasiAdzan, jeda)
            val berlalu = jeda.minus(f.sisa)
            if (berlalu < jendelaAdzan) FaseLayar.Adzan(f.waktu, f.sisa) else FaseLayar.Iqomah(f.waktu, f.sisa)
        }
        is FaseSholat.Menunggu ->
            if (f.sisa <= menjelang) FaseLayar.Menjelang(f.berikutnya, f.pada, f.sisa)
            else FaseLayar.Normal(f.berikutnya, f.pada, f.sisa)
    }
}
