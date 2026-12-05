package com.masjidlink.tv.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import com.masjidlink.core.prayer.TanggalHijriah
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Pengaturan yang disimpan lokal di TV dan berlaku tanpa internet.
 * Koreksi menit di sini DITAMBAHKAN ke koreksi dari config Firestore.
 */
data class PengaturanLokal(
    val pakaiLokasiManual: Boolean = false,
    val lat: Double = -6.2,
    val lng: Double = 106.8166,
    val zona: ZonaWaktu = ZonaWaktu.WIB,
    val koreksiMenit: MenitPerWaktu = MenitPerWaktu(),
    val koreksiHijriah: Int = 0,
) {
    companion object {
        const val KOREKSI_MENIT_MIN = -30
        const val KOREKSI_MENIT_MAKS = 30
    }
}

private val Context.dataStorePengaturan by preferencesDataStore(name = "pengaturan_lokal")

@Singleton
class PengaturanLokalRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object K {
        val manual = booleanPreferencesKey("lokasi_manual")
        val lat = doublePreferencesKey("lat")
        val lng = doublePreferencesKey("lng")
        val zona = stringPreferencesKey("zona")
        val hijriah = intPreferencesKey("koreksi_hijriah")
        fun menit(w: WaktuSholat) = intPreferencesKey("koreksi_${w.name.lowercase()}")
    }

    val pengaturan: Flow<PengaturanLokal> = context.dataStorePengaturan.data.map { p -> p.keModel() }

    suspend fun setLokasiManual(aktif: Boolean) = ubah { it[K.manual] = aktif }

    suspend fun setLokasi(lat: Double, lng: Double, zona: ZonaWaktu) = ubah {
        it[K.lat] = lat.coerceIn(-90.0, 90.0)
        it[K.lng] = lng.coerceIn(-180.0, 180.0)
        it[K.zona] = zona.zoneId
        it[K.manual] = true
    }

    suspend fun setKoreksiMenit(waktu: WaktuSholat, menit: Int) = ubah {
        it[K.menit(waktu)] = menit.coerceIn(PengaturanLokal.KOREKSI_MENIT_MIN, PengaturanLokal.KOREKSI_MENIT_MAKS)
    }

    suspend fun setKoreksiHijriah(hari: Int) = ubah {
        it[K.hijriah] = hari.coerceIn(TanggalHijriah.KOREKSI_MIN, TanggalHijriah.KOREKSI_MAKS)
    }

    suspend fun reset() = ubah { it.clear() }

    private suspend fun ubah(blok: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStorePengaturan.edit { blok(it) }
    }

    private fun Preferences.keModel(): PengaturanLokal {
        val bawaan = PengaturanLokal()
        return PengaturanLokal(
            pakaiLokasiManual = this[K.manual] ?: bawaan.pakaiLokasiManual,
            lat = this[K.lat] ?: bawaan.lat,
            lng = this[K.lng] ?: bawaan.lng,
            zona = this[K.zona]?.let { ZonaWaktu.dari(it) } ?: bawaan.zona,
            koreksiMenit = MenitPerWaktu(
                subuh = this[K.menit(WaktuSholat.SUBUH)] ?: 0,
                dzuhur = this[K.menit(WaktuSholat.DZUHUR)] ?: 0,
                ashar = this[K.menit(WaktuSholat.ASHAR)] ?: 0,
                maghrib = this[K.menit(WaktuSholat.MAGHRIB)] ?: 0,
                isya = this[K.menit(WaktuSholat.ISYA)] ?: 0,
            ),
            koreksiHijriah = this[K.hijriah] ?: 0,
        )
    }
}
