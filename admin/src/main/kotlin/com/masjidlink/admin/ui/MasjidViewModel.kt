package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.data.Pengguna
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.model.Undangan
import com.masjidlink.core.model.ZonaWaktu
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MasjidViewModel @Inject constructor(
    private val authRepo: AuthRepository,
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val sibuk: Boolean = false,
        val pengguna: Pengguna? = null,
        val daftarMasjid: List<Masjid> = emptyList(),
        val undangan: List<Undangan> = emptyList(),
        val galat: String? = null,
        val info: String? = null,
        /** Naik satu kali setiap penyimpanan berhasil agar layar bisa berpindah. */
        val berhasilKe: String? = null,
    ) {
        val masjid: Masjid? get() = daftarMasjid.firstOrNull()
    }

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            authRepo.pengguna.distinctUntilChanged().collect { p ->
                _ui.update { it.copy(pengguna = p) }
            }
        }
        viewModelScope.launch {
            authRepo.pengguna.distinctUntilChanged()
                .flatMapLatest { p -> if (p == null) emptyFlow() else masjidRepo.amatiMasjidPengurus(p.uid) }
                .catch { e -> _ui.update { it.copy(memuat = false, galat = PesanGalat.dari(e, "Gagal memuat data masjid.")) } }
                .collect { list -> _ui.update { it.copy(memuat = false, daftarMasjid = list) } }
        }
        viewModelScope.launch {
            authRepo.pengguna.distinctUntilChanged()
                .flatMapLatest { p ->
                    if (p == null || p.email.isBlank() || !p.emailTerverifikasi) emptyFlow()
                    else masjidRepo.amatiUndanganUntuk(p.email)
                }
                .catch { /* undangan tidak wajib; abaikan galat agar layar utama tetap jalan */ }
                .collect { list -> _ui.update { it.copy(undangan = list) } }
        }
    }

    /** Membuat masjid baru. Koordinat berupa teks agar isian manual yang salah ketik bisa dijelaskan. */
    fun buatMasjid(nama: String, alamat: String, kota: String, lat: String, lng: String, zona: ZonaWaktu) {
        val p = _ui.value.pengguna ?: run { tampilkanGalat("Anda belum masuk. Silakan masuk dulu."); return }
        val la = KoordinatParser.angka(lat)
        val lo = KoordinatParser.angka(lng)
        PesanGalat.periksaProfil(nama, la, lo)?.let { tampilkanGalat(it); return }
        if (_ui.value.sibuk) return
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                val m = Masjid(
                    name = nama.trim(), address = alamat.trim(), city = kota.trim(),
                    lat = la!!, lng = lo!!, timezone = zona.zoneId,
                )
                val id = masjidRepo.buatMasjid(m, p.uid)
                masjidRepo.catatPengurus(id, p.uid, p.email, p.nama)
                _ui.update { it.copy(sibuk = false, info = "Masjid berhasil dibuat.", berhasilKe = id) }
            } catch (e: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(e, "Gagal membuat masjid. Coba lagi.")) }
            }
        }
    }

    /** Menyimpan perubahan profil masjid yang sudah ada. */
    fun simpanProfil(awal: Masjid, nama: String, alamat: String, kota: String, lat: String, lng: String, zona: ZonaWaktu) {
        val la = KoordinatParser.angka(lat)
        val lo = KoordinatParser.angka(lng)
        PesanGalat.periksaProfil(nama, la, lo)?.let { tampilkanGalat(it); return }
        val baru = awal.copy(
            name = nama.trim(), address = alamat.trim(), city = kota.trim(),
            lat = la!!, lng = lo!!, timezone = zona.zoneId,
        )
        _ui.update { it.copy(galat = null, info = "Perubahan disimpan.") }
        masjidRepo.simpanProfil(baru) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Perubahan tidak dapat disimpan.")) }
        }
    }

    fun terimaUndangan(u: Undangan) {
        val p = _ui.value.pengguna ?: return
        if (_ui.value.sibuk) return
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                masjidRepo.terimaUndangan(u, p.uid, p.email, p.nama)
                _ui.update { it.copy(sibuk = false, info = "Anda sekarang menjadi pengurus ${u.masjidName}.") }
            } catch (e: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(e, "Gagal menerima undangan. Coba lagi.")) }
            }
        }
    }

    fun tolakUndangan(u: Undangan) {
        viewModelScope.launch {
            try {
                masjidRepo.batalkanUndangan(u.id)
            } catch (e: Exception) {
                _ui.update { it.copy(galat = PesanGalat.dari(e, "Gagal menolak undangan.")) }
            }
        }
    }

    fun tampilkanGalat(pesan: String) = _ui.update { it.copy(galat = pesan, info = null) }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null, berhasilKe = null) }
}

/** Mengurai koordinat ketikan pengurus: menerima koma sebagai pemisah desimal (kebiasaan Indonesia). */
object KoordinatParser {
    fun angka(teks: String): Double? =
        teks.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
