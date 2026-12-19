package com.lambrk.android.ui.feature.messages

import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.ln
import kotlin.math.abs
import kotlin.math.PI
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import android.webkit.WebChromeClient
import android.os.SystemClock
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.Avatar
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.LambrkTopBar
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.parseInstant
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** The map is re-centred once the person is this far from the middle, as a part of its width or height. */
private const val FOLLOW = 0.3
/** With "keep in centre" on: how far the map reaches past each side of the screen so it can slide, in dp. */
private const val SPARE = 200
/** How far it slides before a map centred further along is loaded. */
private const val RELOAD_AFTER = 80
/** How long a slide takes: about the time between two positions. */
private const val SLIDE_MS = 2_000
private const val ZOOM = 15
/** Room for the status and the picture under it, in dp. */
private const val MARKER = 100

/**
 * The new map loads under the old one and replaces it once drawn, so it never blanks. The title then says
 * which centre is on screen, because the pin is placed from it.
 *
 * `show` draws a still map the size of the screen. `follow` draws a larger one and slides it, so that the place
 * given stays in the middle of the screen.
 */
private fun mapPage(centre: Centre) = "<!DOCTYPE html><meta name=viewport content=\"width=device-width,initial-scale=1\">" +
    "<style>html,body{margin:0;height:100%;overflow:hidden}iframe{position:absolute;border:0;opacity:0}</style>" +
    "<script>var at=null;" +
    "function offset(p,c){var w=256*Math.pow(2,c[2]);function y(a){var s=Math.sin(a*Math.PI/180);return(0.5-Math.log((1+s)/(1-s))/(4*Math.PI))*w}" +
    "return[(p[1]-c[1])/360*w,y(p[0])-y(c[0])]}" +
    "function place(f,ms){if(!f.spare||!at)return;var d=offset(at,f.c);f.style.transition='transform '+ms+'ms linear';" +
    "f.style.transform='translate('+(-d[0])+'px,'+(-d[1])+'px)'}" +
    "function load(lat,lon,z,spare){var f=document.createElement('iframe');f.c=[lat,lon,z];f.spare=spare;" +
    "f.style.left=f.style.top=-spare+'px';f.style.width=f.style.height='calc(100% + '+2*spare+'px)';" +
    "f.onload=function(){setTimeout(function(){f.style.opacity=1;" +
    "while(f.previousElementSibling&&f.previousElementSibling.tagName=='IFRAME')f.previousElementSibling.remove();document.title=f.c.join()}," +
    "document.querySelectorAll('iframe').length>1?700:0)};" +
    "f.src='https://maps.google.com/maps?ll='+lat.toFixed(6)+','+lon.toFixed(6)+'&z='+z+'&output=embed';document.body.appendChild(f)}" +
    "function show(lat,lon,z){at=null;load(lat,lon,z,0)}" +
    "function follow(lat,lon,z,ms){at=[lat,lon];var all=document.querySelectorAll('iframe'),f=all[all.length-1];" +
    "var d=f&&f.spare?offset(at,f.c):null;" +
    "if(!d||f.c[2]!=z||Math.abs(d[0])>$RELOAD_AFTER||Math.abs(d[1])>$RELOAD_AFTER)load(lat,lon,z,$SPARE);" +
    "document.querySelectorAll('iframe').forEach(function(f){place(f,ms)})}" +
    "</script><body><script>show(${centre.latitude},${centre.longitude},${centre.zoom})</script></body>"

private data class Centre(val latitude: Double, val longitude: Double, val zoom: Int)

/** How far right and down of [centre] a place is drawn, in the page's pixels, which are dp here. */
private fun fromCentre(latitude: Double, longitude: Double, centre: Centre): Pair<Double, Double> {
    val world = 256.0 * (1 shl centre.zoom)
    fun down(degrees: Double) = sin(Math.toRadians(degrees)).let { (0.5 - ln((1 + it) / (1 - it)) / (4 * PI)) * world }
    return (longitude - centre.longitude) / 360 * world to down(latitude) - down(centre.latitude)
}

/**
 * Google Maps with the person's picture on the spot, from its keyless embed page. Loading it shows Google the
 * place. The page is only told where to centre, so it draws no pin of its own. As the person moves, our pin
 * glides over the map, which is only re-centred when they near its edge. With "keep in centre" on it is the other
 * way round: the pin stays in the middle of the screen and the map slides under it. The map is held still because dragging
 * it would leave the picture behind. [zoomable] adds buttons that zoom around the spot, and [followable] one that
 * keeps the map moving with the person.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun GoogleMap(
    latitude: Double,
    longitude: Double,
    avatarUrl: String?,
    name: String,
    modifier: Modifier = Modifier,
    zoomable: Boolean = false,
    followable: Boolean = false,
    status: String? = null,
    speed: Float? = null,
) {
    var zoom by rememberSaveable { mutableIntStateOf(ZOOM) }
    var keepCentred by rememberSaveable { mutableStateOf(false) }
    val following = followable && keepCentred
    /** Whether the map was already following at the last update, so turning it on centres at once. */
    val followed = remember { booleanArrayOf(false) }
    // The pin travels from where it is to each new position, over about the time positions take to arrive.
    var from by remember { mutableStateOf(latitude to longitude) }
    var goal by remember { mutableStateOf(latitude to longitude) }
    var arrived by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val travelled = remember { Animatable(1f) }
    fun pinned() = from.first + (goal.first - from.first) * travelled.value to from.second + (goal.second - from.second) * travelled.value
    LaunchedEffect(latitude, longitude) {
        val now = SystemClock.elapsedRealtime()
        val gap = (now - arrived).coerceIn(500, 5_000).toInt()
        arrived = now
        from = pinned()
        travelled.snapTo(0f)
        goal = latitude to longitude
        travelled.animateTo(1f, tween(gap, easing = LinearEasing))
    }
    /** What the map on screen is centred on; the one asked for last may still be loading. */
    var onScreen by remember { mutableStateOf(Centre(latitude, longitude, zoom)) }
    Box(modifier.clipToBounds()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // The map stays on this page; "Open in Google Maps" is how to leave.
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView, title: String) {
                            val parts = title.split(",")
                            val lat = parts.getOrNull(0)?.toDoubleOrNull() ?: return
                            val lon = parts.getOrNull(1)?.toDoubleOrNull() ?: return
                            onScreen = Centre(lat, lon, parts.getOrNull(2)?.toIntOrNull() ?: return)
                        }
                    }
                }
            },
            update = { view ->
                val asked = view.tag as? Centre
                val next = Centre(latitude, longitude, zoom)
                val justAsked = following && !followed[0]
                val justLeft = !following && followed[0]
                followed[0] = following
                if (asked == null) {
                    view.tag = next
                    view.loadDataWithBaseURL("https://lambrk.com/", mapPage(next), "text/html", "utf-8", null)
                } else if (following) {
                    view.tag = next
                    view.evaluateJavascript("follow($latitude,$longitude,$zoom,${if (justAsked) 300 else SLIDE_MS})", null)
                } else {
                    val (right, down) = fromCentre(latitude, longitude, asked)
                    val density = view.resources.displayMetrics.density
                    val strayed = view.width > 0 && (abs(right) > view.width / density * FOLLOW || abs(down) > view.height / density * FOLLOW)
                    if (justLeft || strayed || asked.zoom != zoom) {
                        view.tag = next
                        // The sliding map already has this place in the middle.
                        if (justLeft) onScreen = next
                        view.evaluateJavascript("show($latitude,$longitude,$zoom)", null)
                    }
                }
            },
            onRelease = { it.destroy() },
        )
        // Takes the touches, so the map can't be dragged and a preview's taps reach the message.
        Box(Modifier.matchParentSize().pointerInput(Unit) {})
        // The status sits on top of the picture and travels with it. The column ends at the pin's point, so it is
        // lifted by half the column's height to put that point on the spot.
        Column(
            Modifier.align(Alignment.Center).offset {
                if (following) return@offset IntOffset(0, -(MARKER / 2).dp.roundToPx())
                val (lat, lon) = pinned()
                val (right, down) = fromCentre(lat, lon, onScreen)
                IntOffset(right.dp.roundToPx(), (down - MARKER / 2).dp.roundToPx())
            }.height(MARKER.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusPill(status, speed, Modifier.padding(bottom = 2.dp))
            PersonPin(avatarUrl, name, Modifier)
        }
        // The sliding map's own credit is off the edge of the screen.
        if (following) {
            Surface(Modifier.align(Alignment.BottomStart).padding(6.dp), shape = CircleShape, color = Lambrk.colors.background) {
                Text("Map data © Google", color = Lambrk.colors.foreground, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        if (zoomable) {
            Column(Modifier.align(Alignment.CenterEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { if (zoom < 20) zoom++ }) { Icon(Fa.Plus, "Zoom in", Modifier.size(16.dp)) }
                FilledTonalIconButton(onClick = { if (zoom > 3) zoom-- }) { Icon(Fa.Minus, "Zoom out", Modifier.size(16.dp)) }
                if (followable) {
                    // Filled in while it is on.
                    FilledIconToggleButton(
                        checked = keepCentred,
                        onCheckedChange = { keepCentred = it },
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = Lambrk.colors.background, contentColor = Lambrk.colors.foreground,
                            checkedContainerColor = Lambrk.colors.foreground, checkedContentColor = Lambrk.colors.background,
                        ),
                    ) { Icon(Fa.Crosshairs, if (keepCentred) "Stop keeping in centre" else "Keep in centre", Modifier.size(16.dp)) }
                }
            }
        }
    }
}

/** The straight-line distance from this phone to a place, and a way to the road route. */
@Composable
private fun DistanceFromMe(latitude: Double, longitude: Double) {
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
    OutlinedButton(onClick = { openRoute(context, latitude, longitude) }, shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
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
private fun StatusPill(status: String?, speed: Float?, modifier: Modifier = Modifier) {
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

/** A round photo, or initials, with a point underneath. */
@Composable
private fun PersonPin(avatarUrl: String?, name: String, modifier: Modifier) {
    val c = Lambrk.colors
    Box(modifier.size(width = 48.dp, height = 54.dp)) {
        Box(Modifier.align(Alignment.BottomCenter).offset(y = (-3).dp).size(14.dp).rotate(45f).background(c.foreground))
        // A solid ring and backing, so Google's pin doesn't show through initials.
        Box(
            Modifier.align(Alignment.TopCenter).size(48.dp).background(c.foreground, CircleShape).padding(3.dp)
                .background(c.background, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Avatar(avatarUrl, name.take(2).uppercase(), 42.dp)
        }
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

/** Whether [m] is a live share still running. Turns false by itself when its time is up. */
@Composable
internal fun rememberSharing(m: ChatMessage): Boolean {
    fun running() = m.type == MessageType.LIVE_LOCATION && !m.liveEnded && parseInstant(m.liveUntil)?.isAfter(Instant.now()) == true
    val sharing by produceState(running(), m.id, m.liveUntil, m.liveEnded) {
        value = running()
        val ends = parseInstant(m.liveUntil)
        if (value && ends != null) {
            delay(Duration.between(Instant.now(), ends).toMillis())
            value = false
        }
    }
    return sharing
}

/** Sharing where you are, or, given a [messageId], looking at a place someone shared. */
@Composable
fun LocationScreen(nav: AppNavigator, vm: ChatViewModel, messageId: String) {
    CollectEvents(vm.events, nav)
    if (messageId.isEmpty()) ShareLocation(nav, vm) else SharedLocation(nav, vm, messageId)
}

@Composable
private fun ShareLocation(nav: AppNavigator, vm: ChatViewModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(DeviceLocation.allowed(context)) }
    var here by remember { mutableStateOf<Location?>(null) }
    var searching by remember { mutableStateOf(allowed) }
    var attempt by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        allowed = granted.values.any { it }
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(DeviceLocation.PERMISSIONS) }
    LaunchedEffect(allowed, attempt) {
        if (!allowed) return@LaunchedEffect
        searching = true
        here = DeviceLocation.current(context)
        searching = false
    }
    fun share(minutes: Int?) {
        vm.sendLocation(minutes)
        nav.back()
    }

    Scaffold(topBar = { LambrkTopBar("Share location", onBack = nav::back) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val spot = here
                when {
                    spot != null -> GoogleMap(
                        spot.latitude, spot.longitude, vm.myUser?.avatarUrl, vm.me.orEmpty(),
                        Modifier.fillMaxSize(), zoomable = true,
                    )
                    searching -> CircularProgressIndicator()
                    else -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (allowed) "Couldn't find your location. Check that location is on."
                            else "Allow location access to share where you are.",
                            color = Lambrk.colors.muted, textAlign = TextAlign.Center,
                        )
                        TextButton(onClick = { if (allowed) attempt++ else permission.launch(DeviceLocation.PERMISSIONS) }) {
                            Text(if (allowed) "Try again" else "Allow")
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                val ready = here != null
                Button(onClick = { share(null) }, enabled = ready, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                    Text("Send current location", fontWeight = FontWeight.SemiBold)
                }
                Text("Share live location for", style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("15 minutes" to 15, "1 hour" to 60, "8 hours" to 480).forEach { (label, minutes) ->
                        OutlinedButton(onClick = { share(minutes) }, enabled = ready, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedLocation(nav: AppNavigator, vm: ChatViewModel, messageId: String) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val m = s.messages.firstOrNull { it.id == messageId }
    val lat = m?.latitude
    val lon = m?.longitude
    // Deleted while it was open.
    LaunchedEffect(lat == null || lon == null) { if (lat == null || lon == null) nav.back() }
    if (m == null || lat == null || lon == null) return

    // Positions are pushed over the socket. The chat underneath stops checking while this is on top, so this
    // still looks now and then, and often while the socket is down.
    val connected by vm.connected.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, connected) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { delay(if (connected) 30_000 else 5_000); vm.poll() }
        }
    }
    val live = m.type == MessageType.LIVE_LOCATION
    val active = rememberSharing(m)
    val title = when {
        active -> "Live location"
        live -> "Live location ended"
        else -> "Location"
    }

    Scaffold(topBar = { LambrkTopBar(title, onBack = nav::back) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            GoogleMap(lat, lon, m.senderAvatarUrl, m.senderUsername, Modifier.fillMaxWidth().weight(1f), zoomable = true, followable = active, status = if (active) movement(m) else null, speed = if (active) m.liveSpeed else null)
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Shared by @${m.senderUsername}", fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        active -> "Until ${clockTime(m.liveUntil)} · updated ${clockTime(m.locationUpdatedAt)}"
                        live -> "Sharing has ended. This is the last place shared, at ${clockTime(m.locationUpdatedAt)}."
                        else -> String.format(Locale.US, "%.5f, %.5f", lat, lon)
                    },
                    color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall,
                )
                // How far you are from them, both ends kept up to date. Your position stays on this phone.
                if (m.senderUsername != vm.me) DistanceFromMe(lat, lon)
                Button(onClick = { openMap(context, m) }, shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text("Open in Google Maps", fontWeight = FontWeight.SemiBold)
                }
                if (active && m.senderUsername == vm.me) {
                    TextButton(onClick = { vm.stopLive(m) }, modifier = Modifier.fillMaxWidth()) { Text("Stop sharing", color = Lambrk.colors.error) }
                }
            }
        }
    }
}
