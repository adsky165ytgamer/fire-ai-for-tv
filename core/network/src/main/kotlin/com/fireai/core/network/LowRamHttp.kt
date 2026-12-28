package com.fireai.core.network

import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

/**
 * Low-RAM OkHttpClient factory tuned for Android TV living-room clients:
 * - Small ConnectionPool (2 idle connections, 30s keep-alive)
 * - Bounded Dispatcher (max 4 concurrent requests, 2 per host)
 * - Explicit trim hook for `Application.onTrimMemory`
 */
object LowRamHttp {

    fun createClient(): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 4
            maxRequestsPerHost = 2
        }
        val pool = ConnectionPool(
            maxIdleConnections = 2,
            keepAliveDuration = 30L,
            timeUnit = TimeUnit.SECONDS,
        )
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(pool)
            .connectTimeout(15L, TimeUnit.SECONDS)
            .writeTimeout(30L, TimeUnit.SECONDS)
            .readTimeout(60L, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Call from Application.onTrimMemory when level >= TRIM_MEMORY_RUNNING_LOW or UI_HIDDEN. */
    fun evictIdleConnections(client: OkHttpClient) {
        client.connectionPool.evictAll()
    }
}
