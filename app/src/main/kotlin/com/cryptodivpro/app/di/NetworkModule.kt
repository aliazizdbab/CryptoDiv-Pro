package com.cryptodivpro.app.di

import com.cryptodivpro.app.data.remote.BinanceApiService
import com.cryptodivpro.app.data.remote.BinanceRateLimitInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Provides
    @Singleton
    @Named("binance")
    fun provideBinanceOkHttpClient(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
        .addInterceptor(BinanceRateLimitInterceptor())
        .build()

    @Provides
    @Singleton
    fun provideBinanceApiService(
        @Named("binance") binanceClient: OkHttpClient,
        json: Json,
    ): BinanceApiService = Retrofit.Builder()
        .baseUrl(BinanceApiService.BASE_URL)
        .client(binanceClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(BinanceApiService::class.java)
}
