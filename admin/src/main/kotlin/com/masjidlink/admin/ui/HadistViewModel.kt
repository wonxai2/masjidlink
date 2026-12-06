package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Hadist
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HadistViewModel @Inject constructor(
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val masjidId: String = "",
        val daftar: List<Hadist> = emptyList(),
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var dimuatUntuk: String? = null

    fun muat(masjidId: String) {
        if (masjidId.isBlank() || dimuatUntuk == masjidId) return
        dimuatUntuk = masjidId
        _ui.update { it.copy(masjidId = masjidId) }
        viewModelScope.launch {
            masjidRepo.amatiHadist(masjidId)
                .catch { e -> _ui.update { it.copy(memuat = false, galat = PesanGalat.dari(e, "Gagal memuat hadist.")) } }
                .collect { list -> _ui.update { it.copy(memuat = false, daftar = list) } }
        }
    }

    /** [id] kosong untuk hadist baru; hadist baru ditaruh di urutan paling akhir. */
    fun simpan(id: String, teks: String, sumber: String, aktif: Boolean) {
        val s = _ui.value
        val lama = s.daftar.firstOrNull { id.isNotBlank() && it.id == id }
        val urutan = lama?.urutan
            ?: ((s.daftar.maxOfOrNull { it.urutan } ?: -1) + 1).coerceAtMost(HadistLogic.URUTAN_MAKS)
        val h = Hadist(id = id, teks = teks.trim(), sumber = sumber.trim(), aktif = aktif, urutan = urutan)
        HadistLogic.periksa(h)?.let { salah -> _ui.update { it.copy(galat = salah, info = null) }; return }
        _ui.update { it.copy(galat = null, info = "Hadist disimpan.") }
        masjidRepo.simpanHadist(s.masjidId, h) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Hadist tidak dapat disimpan.")) }
        }
    }

    fun hapus(h: Hadist) {
        _ui.update { it.copy(galat = null, info = "Hadist dihapus.") }
        masjidRepo.hapusHadist(_ui.value.masjidId, h.id) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Hadist tidak dapat dihapus.")) }
        }
    }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }
}

/** Validasi hadist; sama dengan Security Rules koleksi hadiths. */
object HadistLogic {
    const val TEKS_MAKS = 600
    const val SUMBER_MAKS = 120
    const val URUTAN_MAKS = 10000

    fun periksa(h: Hadist): String? = when {
        h.teks.isBlank() -> "Isi hadist belum diisi."
        h.teks.length > TEKS_MAKS -> "Isi hadist terlalu panjang (${h.teks.length} dari $TEKS_MAKS huruf)."
        h.sumber.length > SUMBER_MAKS -> "Sumber terlalu panjang (${h.sumber.length} dari $SUMBER_MAKS huruf)."
        else -> null
    }
}
