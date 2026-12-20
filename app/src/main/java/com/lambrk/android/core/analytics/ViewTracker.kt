package com.lambrk.android.core.analytics

import android.content.Context
import android.telephony.TelephonyManager
import com.lambrk.android.core.network.api.AnalyticsApi
import com.lambrk.android.core.network.api.SeenDto
import com.lambrk.android.core.network.api.SeenRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notes which posts have been on screen and tells the server a few at a time, so their creators can count
 * views. The country is the mobile network's, or else the phone's language setting; no location is read.
 */
@Singleton
class ViewTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AnalyticsApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val waiting = LinkedHashMap<String, String>()
    private val told = HashMap<String, Long>()
    private var sending = false

    private fun country(): String? =
        context.getSystemService(TelephonyManager::class.java)?.networkCountryIso?.takeIf { it.length == 2 }
            ?: Locale.getDefault().country.takeIf { it.length == 2 }

    @Synchronized
    fun seen(postId: String, source: String) {
        val now = System.currentTimeMillis()
        // The server counts one view per half hour; scrolling back and forth needn't be reported.
        if (now - (told[postId] ?: 0L) < GAP_MS) return
        told[postId] = now
        waiting[postId] = source
        if (!sending) {
            sending = true
            scope.launch { send() }
        }
    }

    private suspend fun send() {
        while (true) {
            delay(WAIT_MS)
            val batch = take() ?: return
            // A view that can't be reported is simply not counted.
            runCatching { api.seen(SeenRequest(country(), batch)) }
        }
    }

    @Synchronized
    private fun take(): List<SeenDto>? {
        if (waiting.isEmpty()) {
            sending = false
            return null
        }
        val batch = waiting.entries.take(MAX_BATCH).map { SeenDto(it.key, it.value) }
        batch.forEach { waiting.remove(it.postId) }
        return batch
    }

    /** Another account on this phone sees things for the first time. */
    @Synchronized
    fun forget() {
        waiting.clear()
        told.clear()
    }

    private companion object {
        const val WAIT_MS = 4_000L
        const val GAP_MS = 30 * 60 * 1000L
        const val MAX_BATCH = 50
    }
}
