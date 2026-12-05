package com.masjidlink.core.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date

/** Parameter perhitungan. Nilai bawaan mengikuti kriteria Kemenag. */
data class KriteriaHisab(
    val sudutSubuh: Double = 20.0,
    val sudutIsya: Double = 18.0,
    val ihtiyatMenit: Int = 2,
)

data class JadwalHarian(
    val tanggal: LocalDate,
    val waktu: Map<WaktuSholat, ZonedDateTime>,
    val terbit: ZonedDateTime,
) {
    operator fun get(w: WaktuSholat): ZonedDateTime = waktu.getValue(w)
}

class PrayerCalculator(private val kriteria: KriteriaHisab = KriteriaHisab()) {

    fun hitung(
        tanggal: LocalDate,
        lat: Double,
        lng: Double,
        zona: ZoneId,
        koreksi: MenitPerWaktu = MenitPerWaktu(),
    ): JadwalHarian {
        require(lat in -90.0..90.0) { "Lintang tidak valid: $lat" }
        require(lng in -180.0..180.0) { "Bujur tidak valid: $lng" }

        val params = CalculationMethod.OTHER.parameters
        params.fajrAngle = kriteria.sudutSubuh
        params.ishaAngle = kriteria.sudutIsya
        params.madhab = Madhab.SHAFI
        params.adjustments.fajr = kriteria.ihtiyatMenit + koreksi.subuh
        params.adjustments.sunrise = -kriteria.ihtiyatMenit
        params.adjustments.dhuhr = kriteria.ihtiyatMenit + koreksi.dzuhur
        params.adjustments.asr = kriteria.ihtiyatMenit + koreksi.ashar
        params.adjustments.maghrib = kriteria.ihtiyatMenit + koreksi.maghrib
        params.adjustments.isha = kriteria.ihtiyatMenit + koreksi.isya

        val hasil = PrayerTimes(
            Coordinates(lat, lng),
            DateComponents(tanggal.year, tanggal.monthValue, tanggal.dayOfMonth),
            params,
        )
        fun Date.lokal() = toInstant().atZone(zona)

        return JadwalHarian(
            tanggal = tanggal,
            waktu = mapOf(
                WaktuSholat.SUBUH to hasil.fajr.lokal(),
                WaktuSholat.DZUHUR to hasil.dhuhr.lokal(),
                WaktuSholat.ASHAR to hasil.asr.lokal(),
                WaktuSholat.MAGHRIB to hasil.maghrib.lokal(),
                WaktuSholat.ISYA to hasil.isha.lokal(),
            ),
            terbit = hasil.sunrise.lokal(),
        )
    }
}
