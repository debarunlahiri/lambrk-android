package com.lambrk.android.ui.screens.watch

import androidx.compose.runtime.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.media3.common.Player
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.VideoApi
import com.lambrk.android.core.network.api.VideoProgressRequest
import com.lambrk.android.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TICK_MS = 500L
private const val REPORT_EVERY_MS = 10_000L

/** Outlives the screen, so the last report still goes out as it closes. */
private val reports = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@HiltViewModel
class WatchTrackingViewModel @Inject constructor(private val api: VideoApi, private val auth: AuthRepository) : ViewModel() {
    fun report(postId: String, positionMs: Long, durationMs: Long, watchedMs: Long) {
        if (auth.currentUser.value == null || durationMs <= 0) return
        // Losing one report only loses a few seconds; there is nothing to tell anyone.
        reports.launch { safeCall { api.saveProgress(postId, VideoProgressRequest(positionMs, durationMs, watchedMs)) } }
    }
}

/**
 * Tells the server where [player] has got to in [postId], and how long was actually watched: every ten
 * seconds, and once more when it goes away. That is what resumes the video later, and what its creator sees.
 */
@Composable
fun TrackWatching(postId: String, player: Player?, vm: WatchTrackingViewModel = hiltViewModel()) {
    if (player == null) return
    DisposableEffect(postId, player) {
        var watched = 0L
        // Kept from the last tick: a released player can no longer be asked.
        var position = 0L
        var duration = 0L
        fun send() {
            vm.report(postId, position, duration, watched)
            watched = 0
        }

        val job = CoroutineScope(Dispatchers.Main.immediate).launch {
            var since = 0L
            var wasPlaying = false
            while (true) {
                delay(TICK_MS)
                position = player.currentPosition.coerceAtLeast(0)
                duration = player.duration.coerceAtLeast(0)
                val playing = player.isPlaying
                if (playing) watched += TICK_MS
                since += TICK_MS
                // Also on pausing, so stopping and leaving the app keeps the place.
                if ((since >= REPORT_EVERY_MS && playing) || (wasPlaying && !playing)) {
                    send()
                    since = 0
                }
                wasPlaying = playing
            }
        }
        onDispose {
            job.cancel()
            if (position > 0 || watched > 0) send()
        }
    }
}
