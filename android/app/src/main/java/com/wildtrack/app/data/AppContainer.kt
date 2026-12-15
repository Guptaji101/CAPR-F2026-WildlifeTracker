package com.wildtrack.app.data

import com.wildtrack.app.BuildConfig
import com.wildtrack.app.data.remote.WildTrackApiService
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Dependency injection container: builds the objects of the data layer once, for the whole app. */
interface AppContainer {
    val repository: WildTrackRepository
}

class DefaultAppContainer : AppContainer {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    // The website runs on a free server that sleeps when nobody uses it: the first request can
    // take up to a minute while it wakes up, so the timeouts are long.
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val apiService: WildTrackApiService by lazy {
        retrofit.create(WildTrackApiService::class.java)
    }

    override val repository: WildTrackRepository by lazy {
        NetworkWildTrackRepository(apiService)
    }
}
