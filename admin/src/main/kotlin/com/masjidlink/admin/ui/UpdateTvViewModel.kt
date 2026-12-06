package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.UpdateTv
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class UpdateTvViewModel @Inject constructor(
    private val repo: MasjidRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val superadmin: Boolean = false,
        val saatIni: UpdateTv = UpdateTv(),
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        val p = auth.penggunaSaatIni()
        _ui.update { it.copy(superadmin = UpdateTvLogic.superadmin(p?.email, p?.emailTerverifikasi == true)) }
        viewModelScope.launch {
            repo.amatiUpdateTv()
                .catch { e -> _ui.update { it.copy(memuat = false, galat = PesanGalat.dari(e, "Gagal memuat data update TV.")) } }
                .collect { u -> _ui.update { it.copy(memuat = false, saatIni = u) } }
        }
    }

    fun simpan(link: String, versionCode: String, versionName: String, sha256: String, catatan: String) {
        val s = _ui.value
        if (!s.superadmin) {
            _ui.update { it.copy(galat = "Hanya superadmin yang boleh mengubah update TV.", info = null) }
            return
        }
        val kode = versionCode.trim().toLongOrNull() ?: 0L
        val u = UpdateTv(
            linkDrive = link.trim(), versionCode = kode, versionName = versionName.trim(),
            sha256 = sha256.trim().lowercase(), catatan = catatan.trim(),
        )
        UpdateTvLogic.periksa(u)?.let { salah -> _ui.update { it.copy(galat = salah, info = null) }; return }
        val uid = auth.penggunaSaatIni()?.uid ?: return
        _ui.update { it.copy(galat = null, info = "Update disimpan. TV akan mengunduh dan memasang otomatis.") }
        repo.simpanUpdateTv(u, uid) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Update tidak dapat disimpan.")) }
        }
    }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }
}

/** Validasi update TV; selaras dengan Security Rules dokumen app_config/tv_update. */
object UpdateTvLogic {
    fun superadmin(email: String?, terverifikasi: Boolean): Boolean =
        terverifikasi && email.orEmpty().trim().lowercase() == UpdateTv.EMAIL_SUPERADMIN

    fun periksa(u: UpdateTv): String? = when {
        u.linkDrive.isBlank() -> "Link Google Drive belum diisi."
        u.linkDrive.length > 500 -> "Link terlalu panjang."
        UpdateTv.tautanUnduh(u.linkDrive) == null ->
            "Link harus berupa tautan berbagi file Google Drive (drive.google.com/file/d/...)."
        u.versionCode < 1 -> "Kode versi harus angka bulat minimal 1 dan lebih besar dari versi TV saat ini."
        u.versionName.length > 30 -> "Nama versi terlalu panjang."
        u.sha256.isNotEmpty() && !Regex("[0-9a-f]{64}").matches(u.sha256) ->
            "SHA-256 harus 64 karakter heksadesimal, atau kosongkan."
        u.catatan.length > 300 -> "Catatan terlalu panjang."
        else -> null
    }
}
