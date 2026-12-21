package com.lambrk.android.ui.components.messages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.ui.theme.Lambrk
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/** The straight-line distance from this phone to a place, and a way to the road route. */
@Composable
internal fun DistanceFromMe(latitude: Double, longitude: Double) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(DeviceLocation.allowed(context)) }
    var here by remember { mutableStateOf<Location?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        allowed = granted.values.any { it }
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, allowed) {
        if (!allowed) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                DeviceLocation.current(context)?.let { here = it }
                delay(3_000)
            }
        }
    }
    if (!allowed) {
        TextButton(onClick = { permission.launch(DeviceLocation.PERMISSIONS) }) { Text("Show distance from me") }
    } else {
        val metres = here?.let { from ->
            FloatArray(1).also { Location.distanceBetween(from.latitude, from.longitude, latitude, longitude, it) }[0]
        }
        Text(
            when {
                metres == null -> "Finding how far you are…"
                metres < 1000 -> "${metres.roundToInt()} m from you in a straight line"
                else -> String.format(Locale.US, "%.1f km from you in a straight line", metres / 1000)
            },
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp),
        )
    }
    OutlinedButton(
        onClick = { openRoute(context, latitude, longitude) },
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        Text("Route from me in Google Maps")
    }
}

/** Directions from where the phone is; Google Maps works out the start itself. */
private fun openRoute(context: Context, latitude: Double, longitude: Double) {
    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

/** 0 idle, 1 walking, 2 moving, 3 moving fast: the same bands [movement] names. */
private fun pace(speed: Float) = when {
    speed <= 0f -> 0
    (speed * 3.6f).roundToInt() < 7 -> 1
    (speed * 3.6f).roundToInt() < 30 -> 2
    else -> 3
}

/** A change of speed this big (m/s, about 20 km/h), or skipping a band, counts as sudden. */
private const val SUDDEN = 5.5f

/**
 * What the person is doing, animated in the letters themselves. New words are typed in and the speed counts to its
 * new value. While idle the text breathes. A sudden change makes the pill pop, shake and flash. [speed] is null when it isn't known.
 */
@Composable
internal fun StatusPill(status: String?, speed: Float?, modifier: Modifier = Modifier) {
    if (status == null) return
    val c = Lambrk.colors
    val level = speed?.let(::pace)
    val loop = rememberInfiniteTransition(label = "idle")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1_600, easing = LinearEasing), RepeatMode.Reverse), label = "idle")
    var before by remember { mutableStateOf(speed) }
    var sudden by remember { mutableStateOf(false) }
    val jolt = remember { Animatable(0f) }
    LaunchedEffect(speed) {
        val old = before
        before = speed
        if (old != null && speed != null && (abs(speed - old) >= SUDDEN || abs(pace(speed) - pace(old)) >= 2)) {
            sudden = true
            jolt.snapTo(0f)
            jolt.animateTo(1f, tween(900, easing = LinearEasing))
            sudden = false
        }
    }
    val container by animateColorAsState(if (sudden) c.foreground else c.background, label = "container")
    val content by animateColorAsState(if (sudden) c.background else c.foreground, label = "content")

    // The number in the label counts to its new value rather than jumping.
    val number = remember(status) { Regex("\\d+").find(status) }
    val counted by animateIntAsState(number?.value?.toIntOrNull() ?: 0, tween(700), label = "speed")
    val text = if (number == null) status else status.replaceRange(number.range, counted.toString())
    // Different words are typed in from the start; a change of speed alone is not.
    val words = status.substringBefore(" ·")
    val typed = remember(words) { Animatable(0f) }
    LaunchedEffect(words) { typed.animateTo(1f, tween(500, easing = LinearEasing)) }
    val letters = (typed.value * text.length).roundToInt()

    Surface(
        modifier.graphicsLayer {
            if (sudden) {
                // One swell, with a shake that dies away.
                val swell = 1f + 0.3f * sin(jolt.value * PI).toFloat()
                scaleX = swell
                scaleY = swell
                translationX = (sin(jolt.value * PI * 8) * (1 - jolt.value)).toFloat() * 6.dp.toPx()
            }
        },
        shape = CircleShape, color = container, shadowElevation = 2.dp,
    ) {
        Text(
            buildAnnotatedString {
                append(text)
                // Letters not typed yet keep their room, so the pill doesn't change size on the way.
                if (letters < text.length) addStyle(SpanStyle(color = Color.Transparent), letters, text.length)
            },
            color = content, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                .graphicsLayer { if (level == 0) alpha = 1f - 0.55f * loop.value },
        )
    }
}

internal fun openMap(context: Context, m: ChatMessage) {
    val lat = m.latitude ?: return
    val lon = m.longitude ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon")))
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lon"))) }
    }
}

/** What the person sharing is doing, for a share that is running; null when their phone hasn't said yet. */
internal fun movement(m: ChatMessage): String? {
    val age = m.locationAge ?: 0
    if (age >= 60) return "No update for ${age / 60} min"
    val speed = m.speed ?: return null
    val kmh = (speed * 3.6f).roundToInt()
    return when {
        speed <= 0f -> "Idle"
        kmh < 7 -> "Walking · $kmh km/h"
        kmh < 30 -> "Moving · $kmh km/h"
        else -> "Moving fast · $kmh km/h"
    }
}

/** The speed to animate by; none once it has gone stale. */
internal val ChatMessage.liveSpeed: Float? get() = speed?.takeIf { (locationAge ?: 0) < 60 }
