package com.lambrk.android

import android.app.Application
import android.widget.Toast
import com.lambrk.android.core.crash.CrashReporter
import com.lambrk.android.core.crash.CrashUploader
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.lambrk.android.core.push.PushRegistrar
import com.lambrk.android.core.realtime.RealtimeManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class LambrkApp : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var realtimeManager: RealtimeManager
    @Inject
    lateinit var pushRegistrar: PushRegistrar
    @Inject
    lateinit var appUpdates: com.lambrk.android.core.update.AppUpdates
    @Inject
    lateinit var okHttpClient: OkHttpClient
    @Inject
    lateinit var crashUploader: CrashUploader
    @Inject
    lateinit var encryption: com.lambrk.android.core.crypto.E2eeManager
    @Inject
    lateinit var accounts: com.lambrk.android.domain.repository.AuthRepository

    override fun onCreate() {
        // Before anything else, so a crash while starting is caught too.
        CrashReporter.install(this)
        super.onCreate()
        crashUploader.start()
        // Each account gets its encryption key as soon as it is signed in. If it fails (offline), next start.
        MainScope().launch {
            accounts.isReady.first { it }
            accounts.currentUser.map { it?.id }.distinctUntilChanged().collect { id ->
                if (id != null) runCatching { encryption.ensureKey() }
            }
        }
        if (CrashReporter.crashedLastTime()) {
            Toast.makeText(this, "Sorry, Lambrk closed unexpectedly. We've noted the problem.", Toast.LENGTH_LONG).show()
        }
        realtimeManager.start()
        pushRegistrar.start()
        appUpdates.subscribe()
    }

    /** Coil shares the authenticated OkHttp client so protected media URLs load too. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Chat pictures are kept by OfflineStore, locked if encrypted; the image cache would keep them opened.
                add(
                    object : coil3.intercept.Interceptor {
                        override suspend fun intercept(chain: coil3.intercept.Interceptor.Chain): coil3.request.ImageResult {
                            val request = chain.request
                            if ("/api/conversations/files/" !in request.data.toString()) return chain.proceed()
                            return chain.withRequest(request.newBuilder().diskCachePolicy(coil3.request.CachePolicy.DISABLED).build())
                                .proceed()
                        }
                    }
                )
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
                if (android.os.Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .crossfade(true)
            .build()
}
