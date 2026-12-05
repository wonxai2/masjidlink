package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Pengurus
import com.masjidlink.core.model.Undangan
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PengurusViewModel @Inject constructor(
    private val authRepo: AuthRepository,
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val masjidId: String = "",
        val masjidName: String = "",
        val sibuk: Boolean = false,
        val pengurus: List<Pengurus> = emptyList(),
        val undangan: List<Undangan> = emptyList(),
        val uidSaya: String = "",
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var dimuatUntuk: String? = null

    /** Mulai memantau daftar pengurus dan undangan satu masjid. Aman dipanggil berulang. */
    fun muat(masjidId: String, masjidName: String) {
        if (masjidId.isBlank() || dimuatUntuk == masjidId) return
        dimuatUntuk = masjidId
        _ui.update {
            it.copy(masjidId = masjidId, masjidName = masjidName, uidSaya = authRepo.penggunaSaatIni()?.uid.orEmpty())
        }
        viewModelScope.launch {
            masjidRepo.amatiPengurus(masjidId)
                .catch { e -> _ui.update { it.copy(galat = PesanGalat.dari(e, "Gagal memuat daftar pengurus.")) } }
                .collect { list -> _ui.update { it.copy(pengurus = list.sortedBy { p -> p.email }) } }
        }
        viewModelScope.launch {
            masjidRepo.amatiUndanganMasjid(masjidId)
                .catch { e -> _ui.update { it.copy(galat = PesanGalat.dari(e, "Gagal memuat undangan.")) } }
                .collect { list -> _ui.update { it.copy(undangan = list.sortedBy { u -> u.email }) } }
        }
    }

    /** Mengundang pengurus lewat email. Orang yang diundang harus masuk dengan email itu dan sudah verifikasi. */
    fun undang(email: String) {
        val s = _ui.value
        val salah = PesanGalat.periksaLogin(email, "", perluSandi = false)
        if (salah != null) { _ui.update { it.copy(galat = salah, info = null) }; return }
        val e = email.trim().lowercase()
        when {
            s.pengurus.any { it.email == e } ->
                { _ui.update { it.copy(galat = "$e sudah menjadi pengurus.", info = null) }; return }
            s.undangan.any { it.email == e } ->
                { _ui.update { it.copy(galat = "Undangan untuk $e sudah dikirim dan menunggu.", info = null) }; return }
            s.pengurus.size + s.undangan.size >= 10 ->
                { _ui.update { it.copy(galat = "Jumlah pengurus maksimal 10 orang.", info = null) }; return }
        }
        if (s.sibuk) return
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                masjidRepo.undangPengurus(s.masjidId, s.masjidName, e, s.uidSaya)
                _ui.update {
                    it.copy(sibuk = false, info = "Undangan dikirim. Minta $e masuk ke aplikasi dengan email tersebut.")
                }
            } catch (ex: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(ex, "Gagal mengundang pengurus. Coba lagi.")) }
            }
        }
    }

    fun batalkanUndangan(u: Undangan) {
        viewModelScope.launch {
            try {
                masjidRepo.batalkanUndangan(u.id)
                _ui.update { it.copy(info = "Undangan untuk ${u.email} dibatalkan.", galat = null) }
            } catch (ex: Exception) {
                _ui.update { it.copy(galat = PesanGalat.dari(ex, "Gagal membatalkan undangan.")) }
            }
        }
    }

    /** Menghapus pengurus. Diri sendiri tidak bisa dihapus agar masjid selalu punya pengurus. */
    fun hapus(p: Pengurus) {
        val s = _ui.value
        if (p.uid == s.uidSaya) {
            _ui.update { it.copy(galat = "Anda tidak bisa menghapus diri sendiri. Minta pengurus lain melakukannya.", info = null) }
            return
        }
        if (s.pengurus.size <= 1) {
            _ui.update { it.copy(galat = "Masjid harus punya minimal satu pengurus.", info = null) }
            return
        }
        if (s.sibuk) return
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                masjidRepo.cabutPengurus(s.masjidId, p.uid)
                _ui.update { it.copy(sibuk = false, info = "${p.email.ifBlank { p.nama }} dihapus dari pengurus.") }
            } catch (ex: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(ex, "Gagal menghapus pengurus. Coba lagi.")) }
            }
        }
    }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }
}
