package com.masjidlink.core.prayer

import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

sealed interface FaseSholat {
    data class Menunggu(val berikutnya: WaktuSholat, val pada: ZonedDateTime, val sisa: Duration) : FaseSholat
    data class Iqomah(val waktu: WaktuSholat, val sisa: Duration) : FaseSholat
    data class Sholat(val waktu: WaktuSholat, val sisa: Duration) : FaseSholat
}

object PhaseResolver {
    /**
     * Menentukan fase layar. [jadwal] berisi hari-hari yang berurutan
     * (kemarin, hari ini, besok) agar pergantian hari tertangani.
     */
    fun tentukan(
        now: Instant,
        jadwal: List<JadwalHarian>,
        jedaIqomah: MenitPerWaktu,
        durasiSholatMenit: Int,
    ): FaseSholat {
        val semua = jadwal
            .flatMap { hari -> WaktuSholat.entries.map { it to hari[it] } }
            .sortedBy { it.second.toInstant() }

        semua.lastOrNull { !it.second.toInstant().isAfter(now) }?.let { (waktu, pada) ->
            val iqomah = pada.toInstant().plus(Duration.ofMinutes(jedaIqomah[waktu].toLong()))
            val selesai = iqomah.plus(Duration.ofMinutes(durasiSholatMenit.toLong()))
            if (now.isBefore(iqomah)) return FaseSholat.Iqomah(waktu, Duration.between(now, iqomah))
            if (now.isBefore(selesai)) return FaseSholat.Sholat(waktu, Duration.between(now, selesai))
        }

        val (waktu, pada) = semua.firstOrNull { it.second.toInstant().isAfter(now) }
            ?: error("Jadwal tidak mencakup waktu berikutnya")
        return FaseSholat.Menunggu(waktu, pada, Duration.between(now, pada.toInstant()))
    }
}
