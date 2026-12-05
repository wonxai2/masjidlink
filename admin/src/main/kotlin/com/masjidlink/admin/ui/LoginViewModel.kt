package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.Pengguna
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(private val authRepo: AuthRepository) : ViewModel() {

    sealed class UiState {
        /** Menunggu status login dari Firebase. */
        object Muat : UiState()
        object BelumMasuk : UiState()
        data class Sibuk(val keterangan: String) : UiState()
        data class SudahMasuk(val pengguna: Pengguna) : UiState()
        data class Galat(val pesan: String) : UiState()
        data class Info(val pesan: String) : UiState()
    }

    private val _ui = MutableStateFlow<UiState>(UiState.Muat)
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            authRepo.pengguna.collect { p ->
                _ui.value = if (p != null) UiState.SudahMasuk(p) else UiState.BelumMasuk
            }
        }
    }

    fun masukDenganEmail(email: String, sandi: String) {
        val salah = PesanGalat.periksaLogin(email, sandi)
        if (salah != null) { _ui.value = UiState.Galat(salah); return }
        jalankan("Sedang masuk...", "Gagal masuk. Coba lagi.") { authRepo.masuk(email, sandi) }
    }

    fun daftarDenganEmail(email: String, sandi: String) {
        val salah = PesanGalat.periksaLogin(email, sandi)
        if (salah != null) { _ui.value = UiState.Galat(salah); return }
        jalankan("Sedang mendaftar...", "Gagal mendaftar. Coba lagi.") {
            authRepo.daftar(email, sandi)
            // Email verifikasi wajib agar akun bisa menerima undangan pengurus.
            runCatching { authRepo.kirimVerifikasiEmail() }
        }
    }

    fun masukDenganGoogle(idToken: String) {
        jalankan("Sedang masuk dengan Google...", "Gagal masuk dengan Google. Coba lagi.") {
            authRepo.masukDenganGoogle(idToken)
        }
    }

    /** Dipanggil bila Google Sign-In gagal atau belum dikonfigurasi. */
    fun galatGoogle(pesan: String) { _ui.value = UiState.Galat(pesan) }

    fun kirimUlangVerifikasi() {
        jalankan("Mengirim email verifikasi...", "Gagal mengirim email verifikasi.", sukses = "Email verifikasi sudah dikirim. Buka email Anda lalu ketuk tautannya.") {
            authRepo.kirimVerifikasiEmail()
        }
    }

    /** Dipanggil setelah pengguna mengetuk tautan di email; memuat ulang status akun. */
    fun periksaVerifikasi() {
        viewModelScope.launch {
            try {
                val p = authRepo.muatUlang()
                _ui.value = if (p != null) UiState.SudahMasuk(p) else UiState.BelumMasuk
            } catch (e: Exception) {
                _ui.value = UiState.Galat(PesanGalat.dari(e, "Gagal memeriksa status email."))
            }
        }
    }

    fun resetSandi(email: String) {
        val salah = PesanGalat.periksaLogin(email, "", perluSandi = false)
        if (salah != null) { _ui.value = UiState.Galat(salah); return }
        jalankan("Mengirim email...", "Gagal mengirim email reset sandi.", sukses = "Email untuk mengatur ulang sandi sudah dikirim ke $email.") {
            authRepo.kirimResetSandi(email)
        }
    }

    fun keluar() {
        authRepo.keluar()
    }

    fun hapusPesan() {
        val s = _ui.value
        if (s is UiState.Galat || s is UiState.Info) {
            _ui.value = authRepo.penggunaSaatIni()?.let { UiState.SudahMasuk(it) } ?: UiState.BelumMasuk
        }
    }

    private fun jalankan(
        sibuk: String,
        cadangan: String,
        sukses: String? = null,
        aksi: suspend () -> Unit,
    ) {
        if (_ui.value is UiState.Sibuk) return
        _ui.value = UiState.Sibuk(sibuk)
        viewModelScope.launch {
            try {
                aksi()
                _ui.value = when {
                    sukses != null -> UiState.Info(sukses)
                    else -> authRepo.penggunaSaatIni()?.let { UiState.SudahMasuk(it) } ?: UiState.BelumMasuk
                }
            } catch (e: Exception) {
                _ui.value = UiState.Galat(PesanGalat.dari(e, cadangan))
            }
        }
    }
}
