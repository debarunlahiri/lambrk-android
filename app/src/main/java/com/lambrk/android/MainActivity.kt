package com.lambrk.android

import android.Manifest
import android.content.Intent
import com.lambrk.android.core.links.WebLinks
import com.lambrk.android.core.push.PushNavigation
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.core.datastore.ThemeMode
import com.lambrk.android.core.datastore.ThemeStore
import com.lambrk.android.core.datastore.VideoPrefs
import com.lambrk.android.ui.components.LocalVideoAutoplay
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.LambrkRoot
import com.lambrk.android.ui.theme.LambrkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authRepository: AuthRepository
    @Inject
    lateinit var themeStore: ThemeStore
    @Inject
    lateinit var videoPrefs: VideoPrefs
    @Inject
    lateinit var links: com.lambrk.android.core.links.LinkRecorder

    /** Startup permissions are asked in one go: Android shows only one permission request at a time. */
    private val startupPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash until the stored session has been read from DataStore.
        splash.setKeepOnScreenCondition { !authRepository.isReady.value }
        applySystemBars()
        requestStartupPermissions()
        // Opened by tapping a notification. Not again after a rotation or theme change.
        if (savedInstanceState == null) {
            PushNavigation.open(intent)
            WebLinks.open(this, intent)?.let(links::opened)
        }
        setContent {
            val mode by themeStore.mode.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status and navigation bar icons must follow the chosen theme, not the phone's.
            DisposableEffect(dark) {
                applySystemBars()
                onDispose { }
            }
            val shade by themeStore.shade.collectAsStateWithLifecycle()
            LambrkTheme(darkTheme = dark, darkShade = shade) {
                val autoplay by videoPrefs.autoplay.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalVideoAutoplay provides autoplay) { LambrkRoot() }
            }
        }
    }

    /**
     * Bar icon colours from the theme chosen in the app. The library keeps the first style it is given and
     * applies it again on every configuration change, so the style reads the choice each time it is asked.
     */
    private fun applySystemBars() {
        val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { resources ->
            when (themeStore.mode.value) {
                ThemeMode.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PushNavigation.open(intent)
        WebLinks.open(this, intent)?.let(links::opened)
    }

    private fun requestStartupPermissions() {
        val needed = buildList {
            // Android 17+: talking to a backend on the LAN (your Mac, 10.0.2.2) needs local network access.
            if (Build.VERSION.SDK_INT >= AppConfig.ANDROID_17 && AppConfig.server.isLocal) add(AppConfig.ACCESS_LOCAL_NETWORK)
            // Upload progress and results are shown as notifications (Android 13+ asks first).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) startupPermissions.launch(needed.toTypedArray())
    }
}
