package com.X.tracker.di

import com.X.tracker.data.AnalysisRepository
import com.X.tracker.data.FirebaseAnalysisRepository
import com.X.tracker.data.FirebasePaymentRepository
import com.X.tracker.data.FirebaseUserRepository
import com.X.tracker.data.FirebaseWatchlistRepository
import com.X.tracker.data.PaymentRepository
import com.X.tracker.data.UserRepository
import com.X.tracker.data.WatchlistRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: FirebaseUserRepository): UserRepository

    @Binds
    @Singleton
    abstract fun bindAnalysisRepository(impl: FirebaseAnalysisRepository): AnalysisRepository

    @Binds
    @Singleton
    abstract fun bindWatchlistRepository(impl: FirebaseWatchlistRepository): WatchlistRepository

    @Binds
    @Singleton
    abstract fun bindPaymentRepository(impl: FirebasePaymentRepository): PaymentRepository
}
