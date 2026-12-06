package com.masjidlink.tv

import android.app.Application
import com.masjidlink.tv.update.TvUpdater
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TvApp : Application() {
    @Inject lateinit var updater: TvUpdater

    override fun onCreate() {
        super.onCreate()
        // Mengamati app_config/tv_update dan memasang update otomatis bila ada versi lebih baru.
        updater.mulai()
    }
}
