package com.lambrk.android.core.config

import android.os.Build
import com.lambrk.android.BuildConfig

/**
 * Where the app talks to. Edit here, not in Gradle.
 *
 * [IS_PRODUCTION] is the one switch. True uses [Server.PRODUCTION] (AWS Lightsail). False makes debug
 * builds use your Mac, at [LOCAL_IP]:
 *  - Android emulator  -> [Server.EMULATOR]
 *  - Real phone        -> [Server.LOCAL_NETWORK] (the phone must be on the same Wi-Fi)
 * Release builds always use production, whatever the switch says.
 */
object AppConfig {

    /** true = production server, false = development server on your Mac. */
    const val IS_PRODUCTION = false

    /** Your Mac's IP on the local network (System Settings > Wi-Fi > Details > IP address). */
    const val LOCAL_IP = "192.168.0.135"

    /** HTTPS hostname routed to the Lightsail API by nginx. */
    const val PRODUCTION_HOST = "api.lambrk.com"

    /** Node API gateway port. */
    const val GATEWAY_PORT = 4400

    enum class Server(val host: String) {
        EMULATOR(LOCAL_IP),
        LOCAL_NETWORK(LOCAL_IP),
        PRODUCTION(PRODUCTION_HOST);

        val baseUrl: String
            get() = when (this) {
                PRODUCTION -> "https://$host/"
                else -> "http://$host:$GATEWAY_PORT/"
            }

        /** True when the server is on the LAN, which needs ACCESS_LOCAL_NETWORK on Android 17+. */
        val isLocal: Boolean get() = this != PRODUCTION
    }

    val server: Server by lazy {
        when {
            IS_PRODUCTION || !BuildConfig.DEBUG -> Server.PRODUCTION
            isEmulator() -> Server.EMULATOR
            else -> Server.LOCAL_NETWORK
        }
    }

    /** Android 17's runtime permission for LAN access (string, so it compiles against older SDKs too). */
    const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    const val ANDROID_17 = 37

    /** Always ends with "/" (Retrofit requirement). */
    val apiBaseUrl: String get() = server.baseUrl

    /** Realtime nudges from the backend's WebSocket, on the same host as the API. */
    val wsUrl: String get() = apiBaseUrl.replaceFirst("http", "ws") + "ws"

    /** Public website, used for share links. */
    const val WEB_BASE_URL = "https://lambrk.com"

    /** Google Sign-In: the OAuth "Web client" ID from google-services.json (client_type 3). */
    const val GOOGLE_WEB_CLIENT_ID = "593099810882-r8q074iqbogivo74n1gf4ug81pvrg80p.apps.googleusercontent.com"

    private fun isEmulator(): Boolean =
        Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.contains("emulator") ||
            Build.FINGERPRINT.contains("sdk_gphone") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.PRODUCT.contains("sdk") ||
            Build.MANUFACTURER.contains("Genymotion")
}
