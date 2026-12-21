package com.lambrk.android.ui.components.watch

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import com.lambrk.android.R

/** [active] while the app is the small floating window; [enter] is null on phones that can't do it. */
class PictureInPicture(val active: Boolean, val enter: (() -> Unit)?)

/**
 * Lets [player]'s video carry on in a floating window: by the button, or by leaving the app while it
 * plays. [bounds] is where the video is on screen, so the window grows out of it. The window has its
 * own full screen button, which reopens the app and calls [onFullScreen].
 */
@Composable
fun rememberPictureInPicture(
    player: Player?,
    bounds: Rect?,
    /** False once this video has been handed to another player. */
    enabled: Boolean = true,
    onFullScreen: () -> Unit,
): PictureInPicture {
    val activity = LocalActivity.current as? ComponentActivity
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        !activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    ) return PictureInPicture(false, null)

    var active by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { active = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }

    // The button reopens this activity, which is told why by the intent.
    val actions = remember(activity) { listOf(fullScreenAction(activity)) }
    val fullScreen by rememberUpdatedState(onFullScreen)
    val isEnabled by rememberUpdatedState(enabled)
    val token = remember { Any() }
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { if (it.action == ACTION_FULL_SCREEN && isEnabled) fullScreen() }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }

    var playing by remember(player) { mutableStateOf(player?.playWhenReady == true) }
    var size by remember(player) { mutableStateOf(player?.videoSize ?: VideoSize.UNKNOWN) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                size = videoSize
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }

    LaunchedEffect(playing, size, bounds, enabled) {
        if (!enabled) return@LaunchedEffect
        owner = token
        activity.setPictureInPictureParams(params(size, bounds, playing, actions))
    }

    val latest by rememberUpdatedState({ params(size, bounds, playing, actions) })
    val isPlaying by rememberUpdatedState(playing)
    DisposableEffect(activity) {
        // Android 12+ enters by itself (see the params); older versions have to be told.
        val leaving = Runnable {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && isPlaying && isEnabled) activity.enterPictureInPictureMode(latest())
        }
        activity.addOnUserLeaveHintListener(leaving)
        onDispose {
            activity.removeOnUserLeaveHintListener(leaving)
            // Other screens must not shrink into a window, unless another player has taken over.
            if (owner === token) {
                owner = null
                activity.setPictureInPictureParams(params(VideoSize.UNKNOWN, null, false, emptyList()))
            }
        }
    }

    return PictureInPicture(active) { activity.enterPictureInPictureMode(latest()) }
}

/** Which player last set up the floating window. */
private var owner: Any? = null

private const val ACTION_FULL_SCREEN = "com.lambrk.android.PIP_FULL_SCREEN"

@RequiresApi(Build.VERSION_CODES.O)
private fun fullScreenAction(activity: ComponentActivity): RemoteAction {
    val open = Intent(activity, activity.javaClass).setAction(ACTION_FULL_SCREEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return RemoteAction(
        Icon.createWithResource(activity, R.drawable.ic_fullscreen), "Full screen", "Full screen",
        PendingIntent.getActivity(activity, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
    )
}

@RequiresApi(Build.VERSION_CODES.O)
private fun params(size: VideoSize, bounds: Rect?, autoEnter: Boolean, actions: List<RemoteAction>): PictureInPictureParams {
    val known = size.width > 0 && size.height > 0
    // Android refuses shapes narrower or wider than 2.39 to 1.
    val ratio = if (known) (size.width.toFloat() / size.height).coerceIn(0.42f, 2.38f) else 16f / 9f
    return PictureInPictureParams.Builder()
        .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        .setActions(actions)
        .apply {
            if (bounds != null) setSourceRectHint(bounds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(autoEnter)
        }
        .build()
}
