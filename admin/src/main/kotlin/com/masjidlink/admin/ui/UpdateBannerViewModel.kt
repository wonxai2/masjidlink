package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import com.masjidlink.admin.update.AdminUpdater
import com.masjidlink.admin.update.StatusUpdateAdmin
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Menghubungkan status [AdminUpdater] ke banner update di dalam aplikasi admin. */
@HiltViewModel
class UpdateBannerViewModel @Inject constructor(
    private val updater: AdminUpdater,
) : ViewModel() {
    val status: StateFlow<StatusUpdateAdmin> = updater.status

    fun unduhDanPasang() = updater.unduhDanPasang()
}
