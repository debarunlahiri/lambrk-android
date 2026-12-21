package com.lambrk.android.ui.components.messages

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lambrk.android.ui.components.Avatar
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.theme.Lambrk
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sin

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
                    val strayed =
                        view.width > 0 && (abs(right) > view.width / density * FOLLOW || abs(down) > view.height / density * FOLLOW)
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
                Text(
                    "Map data © Google",
                    color = Lambrk.colors.foreground,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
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
