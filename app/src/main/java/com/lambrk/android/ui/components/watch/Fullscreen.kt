package com.lambrk.android.ui.components.watch

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player

/** [active] while the video has the whole screen. */
class Fullscreen(val active: Boolean, val enter: () -> Unit, val toggle: () -> Unit, val exit: () -> Unit)

/**
 * Turning a phone sideways fills the screen, and the button does the same without turning it. An upright video fills the screen upright, as does any video on a tablet.
 */
@Composable
fun rememberFullscreen(player: Player?, inPictureInPicture: Boolean): Fullscreen {
    val activity = LocalActivity.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    // Android ignores orientation requests on large screens.
    val phone = configuration.smallestScreenWidthDp < 600
    val sideways = phone && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var expanded by rememberSaveable { mutableStateOf(false) }
    val active = !inPictureInPicture && (expanded || sideways)
    // Follows how the phone is held, read from the sensor, so it works with auto-rotate off too.
    // Only a change of hold acts, so the button's choice stands until the phone is moved.
    var held by rememberSaveable { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) }
    DisposableEffect(activity, inPictureInPicture) {
        val listener = if (activity == null || inPictureInPicture) null else object : OrientationEventListener(activity) {
            override fun onOrientationChanged(degrees: Int) {
                // Lying flat or halfway between says nothing.
                val now = when (degrees) {
                    in 60..120, in 240..300 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    in 0..30, in 330..359 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else -> return
                }
                if (now == held) return
                held = now
                if (now == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) expanded = false
                activity.requestedOrientation = now
            }
        }
        listener?.enable()
        onDispose { listener?.disable() }
    }
    // Other screens turn as they normally would.
    DisposableEffect(activity) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    DisposableEffect(activity, active) {
        val bars = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        if (active) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (active) bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    fun turn(orientation: Int) {
        activity?.requestedOrientation = orientation
    }

    val exit: () -> Unit = {
        expanded = false
        if (sideways) turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
    }
    val enter: () -> Unit = {
        val upright = player?.videoSize?.let { it.height > it.width } == true
        if (upright || !phone) expanded = true else turn(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    }
    val toggle: () -> Unit = { if (active) exit() else enter() }
    BackHandler(enabled = active, onBack = exit)
    return Fullscreen(active, enter, toggle, exit)
}
