package com.masjidlink.tv.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import com.masjidlink.core.transfer.PairingTokenStore
import java.time.Duration
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PairingModule {
    @Provides
    @Singleton
    fun tokenStore(): PairingTokenStore = PairingTokenStore(Duration.ofMinutes(10))
}
