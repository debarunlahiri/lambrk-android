package com.lambrk.android

import android.Manifest
import android.content.Intent
import com.lambrk.android.core.push.PushNavigation
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.core.datastore.ThemeMode
import com.lambrk.android.core.datastore.ThemeStore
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

    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var themeStore: ThemeStore

    /** Startup permissions are asked in one go: Android shows only one permission request at a time. */
    private val startupPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash until the stored session has been read from DataStore.
        splash.setKeepOnScreenCondition { !authRepository.isReady.value }
        enableEdgeToEdge()
        requestStartupPermissions()
        // Opened by tapping a notification. Not again after a rotation or theme change.
        if (savedInstanceState == null) PushNavigation.open(intent)
        setContent {
            val mode by themeStore.mode.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status and navigation bar icons must follow the chosen theme, not the phone's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                )
                onDispose { }
            }
            LambrkTheme(darkTheme = dark) {
                LambrkRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PushNavigation.open(intent)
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
