package com.lambrk.android.core.crash

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.lambrk.android.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** One crash, or one unexpected error the app recovered from, with what the phone was like then. */
@Serializable
data class CrashReport(
    val fatal: Boolean,
    val type: String,
    val message: String,
    val stackTrace: String,
    val thread: String,
    val occurredAt: String,
    val userId: String?,
    val installId: String,
    val screen: String?,
    // Android and the phone
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String?,
    val locale: String,
    val network: String,
    val screenSize: String,
    val freeMemoryMb: Long,
    val totalMemoryMb: Long,
    val freeStorageMb: Long,
    // The app
    val appVersion: String,
    val versionCode: Int,
    val buildType: String,
)

/**
 * Keeps a copy of every crash for our own database, beside what Crashlytics collects. A dying app can't
 * be trusted to reach the network, so the report is written to a file and sent the next time it starts.
 */
object CrashReporter {
    private const val MAX_FILES = 20
    private const val MAX_NON_FATAL = 10

    private var app: Context? = null
    private var nonFatal = 0

    /** Who is signed in and where they are, kept up to date for the next report. */
    @Volatile
    var userId: String? = null
        set(value) {
            field = value
            // The id only, never a name or an email.
            if (app != null) FirebaseCrashlytics.getInstance().setUserId(value.orEmpty())
        }
    @Volatile
    var screen: String? = null
        set(value) {
            field = value
            if (app != null) FirebaseCrashlytics.getInstance().setCustomKey("screen", value.orEmpty())
        }

    /** Call first thing in the app. Crashlytics and Android still handle the crash as they did before. */
    fun install(context: Context) {
        app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                write(error, thread.name, fatal = true)
                prefs()?.edit()?.putBoolean("crashed", true)?.commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** An error nobody expected, which the app carried on from. */
    fun recordNonFatal(error: Throwable) {
        if (app == null) return
        runCatching {
            FirebaseCrashlytics.getInstance().recordException(error)
            if (nonFatal++ < MAX_NON_FATAL) write(error, Thread.currentThread().name, fatal = false)
        }
    }

    /** True once after a run that ended in a crash. */
    fun crashedLastTime(): Boolean {
        val prefs = prefs() ?: return false
        val crashed = prefs.getBoolean("crashed", false)
        if (crashed) prefs.edit().remove("crashed").apply()
        return crashed
    }

    /** Reports not yet sent, oldest first. */
    fun pending(): List<File> = folder()?.listFiles()?.sortedBy { it.name }.orEmpty()

    private fun prefs() = app?.getSharedPreferences("lambrk_crash", Context.MODE_PRIVATE)

    private fun folder() = app?.let { File(it.filesDir, "crashes").apply { mkdirs() } }

    private fun write(error: Throwable, thread: String, fatal: Boolean) {
        val folder = folder() ?: return
        val report = report(error, thread, fatal) ?: return
        File(folder, "${System.currentTimeMillis()}-${UUID.randomUUID()}.json").writeText(Json.encodeToString(report))
        pending().dropLast(MAX_FILES).forEach { it.delete() }
    }

    private fun report(error: Throwable, thread: String, fatal: Boolean): CrashReport? {
        val context = app ?: return null
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = runCatching {
            val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            when {
                caps == null -> "offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                else -> "other"
            }
        }.getOrDefault("unknown")
        val display = context.resources.displayMetrics
        val installId = prefs()!!.let { p ->
            p.getString("install", null) ?: UUID.randomUUID().toString().also { p.edit().putString("install", it).apply() }
        }
        return CrashReport(
            fatal = fatal,
            type = error.javaClass.name,
            message = scrub(error.message.orEmpty()).take(1000),
            stackTrace = scrub(error.stackTraceToString()).take(20_000),
            thread = thread,
            occurredAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()),
            userId = userId,
            installId = installId,
            screen = screen,
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            device = Build.DEVICE,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH,
            locale = Locale.getDefault().toLanguageTag(),
            network = network,
            screenSize = "${display.widthPixels}x${display.heightPixels}@${display.densityDpi}",
            freeMemoryMb = memory.availMem / MB,
            totalMemoryMb = memory.totalMem / MB,
            freeStorageMb = runCatching { StatFs(context.filesDir.path).availableBytes / MB }.getOrDefault(0),
            appVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            buildType = BuildConfig.BUILD_TYPE,
        )
    }

    /** Error text can quote what was being handled: take out addresses and sign-in tokens. */
    private fun scrub(text: String) = text
        .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[email]")
        .replace(Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"), "[token]")
        .replace(Regex("(?i)(bearer\\s+|(?:token|password|otp|code)=)[^\\s&\"]+"), "$1[hidden]")

    private const val MB = 1024L * 1024L
}
