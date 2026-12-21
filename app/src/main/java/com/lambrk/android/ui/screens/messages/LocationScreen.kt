package com.lambrk.android.ui.screens.messages

import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.LambrkTopBar
import com.lambrk.android.ui.components.messages.DistanceFromMe
import com.lambrk.android.ui.components.messages.GoogleMap
import com.lambrk.android.ui.components.messages.clockTime
import com.lambrk.android.ui.components.messages.liveSpeed
import com.lambrk.android.ui.components.messages.movement
import com.lambrk.android.ui.components.messages.openMap
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.parseInstant
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.delay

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
                Text(
                    "Share live location for",
                    style = MaterialTheme.typography.labelMedium,
                    color = Lambrk.colors.muted,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("15 minutes" to 15, "1 hour" to 60, "8 hours" to 480).forEach { (label, minutes) ->
                        OutlinedButton(
                            onClick = { share(minutes) },
                            enabled = ready,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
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
            while (true) {
                delay(if (connected) 30_000 else 5_000); vm.poll()
            }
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
            GoogleMap(
                lat,
                lon,
                m.senderAvatarUrl,
                m.senderUsername,
                Modifier.fillMaxWidth().weight(1f),
                zoomable = true,
                followable = active,
                status = if (active) movement(m) else null,
                speed = if (active) m.liveSpeed else null
            )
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
                    TextButton(onClick = { vm.stopLive(m) }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Stop sharing",
                            color = Lambrk.colors.error
                        )
                    }
                }
            }
        }
    }
}
