package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Device
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.transfer.PairingPayload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val masjidId: String = "",
        val deviceUids: List<String> = emptyList(),
        val perangkat: Map<String, Device> = emptyMap(),
        val sibuk: Boolean = false,
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var dimuatUntuk: String? = null

    /** Mulai memantau perangkat satu masjid. Aman dipanggil berulang. */
    fun muat(masjidId: String) {
        if (masjidId.isBlank() || dimuatUntuk == masjidId) return
        dimuatUntuk = masjidId
        _ui.update { it.copy(masjidId = masjidId) }
        viewModelScope.launch {
            masjidRepo.amatiMasjid(masjidId)
                .catch { e -> _ui.update { it.copy(galat = PesanGalat.dari(e, "Gagal memuat data masjid.")) } }
                .collect { m: Masjid? -> _ui.update { it.copy(deviceUids = m?.deviceUids.orEmpty()) } }
        }
        viewModelScope.launch {
            masjidRepo.amatiPerangkat(masjidId)
                .catch { e -> _ui.update { it.copy(galat = PesanGalat.dari(e, "Gagal memuat status TV.")) } }
                .collect { list -> _ui.update { it.copy(perangkat = list.associateBy { d -> d.uid }) } }
        }
    }

    /** Dipanggil dengan teks hasil pindai QR. */
    fun prosesQr(teks: String, sekarang: Instant = Instant.now()) {
        val s = _ui.value
        if (s.sibuk) return
        val payload = PairingPayload.dariJson(teks)
        val salah = periksaQr(payload, s.deviceUids, sekarang)
        if (salah != null) {
            _ui.update { it.copy(galat = salah, info = null) }
            return
        }
        payload!!
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                masjidRepo.daftarkanPerangkat(s.masjidId, payload.deviceUid)
                _ui.update { it.copy(sibuk = false, info = "TV berhasil dipasangkan.") }
            } catch (e: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(e, "Gagal memasangkan TV. Coba lagi.")) }
            }
        }
    }

    fun cabut(deviceUid: String) {
        val s = _ui.value
        if (s.sibuk) return
        _ui.update { it.copy(sibuk = true, galat = null, info = null) }
        viewModelScope.launch {
            try {
                masjidRepo.cabutPerangkat(s.masjidId, deviceUid)
                _ui.update { it.copy(sibuk = false, info = "TV sudah dicabut dari masjid ini.") }
            } catch (e: Exception) {
                _ui.update { it.copy(sibuk = false, galat = PesanGalat.dari(e, "Gagal mencabut TV. Coba lagi.")) }
            }
        }
    }

    fun tampilkanGalat(pesan: String) = _ui.update { it.copy(galat = pesan, info = null) }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }

    companion object {
        /** Mengembalikan pesan galat bila QR tidak layak dipakai, atau null bila boleh dilanjutkan. */
        fun periksaQr(payload: PairingPayload?, sudahTerdaftar: List<String>, sekarang: Instant): String? = when {
            payload == null -> "QR ini bukan dari TV MasjidLink. Pindai QR yang tampil di layar TV."
            payload.kedaluwarsa(sekarang) -> "QR sudah kedaluwarsa. Di TV, buka layar pairing untuk membuat QR baru."
            payload.deviceUid in sudahTerdaftar -> "TV ini sudah terpasang di masjid Anda."
            sudahTerdaftar.size >= 20 -> "Jumlah TV maksimal 20 perangkat."
            else -> null
        }
    }
}
