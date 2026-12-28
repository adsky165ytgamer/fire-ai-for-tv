package Com.fire_AI.`in`

import android.app.Application
import android.content.ComponentCallbacks2
import com.fireai.core.network.LowRamHttp
import okhttp3.OkHttpClient

/**
 * Thin TV Application hosting the single low-RAM [OkHttpClient] instance and
 * evicting idle sockets whenever Android TV signals memory pressure or UI_HIDDEN.
 */
class FireAiTvApplication : Application() {

    val httpClient: OkHttpClient by lazy { LowRamHttp.createClient() }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            LowRamHttp.evictIdleConnections(httpClient)
        }
    }
}
