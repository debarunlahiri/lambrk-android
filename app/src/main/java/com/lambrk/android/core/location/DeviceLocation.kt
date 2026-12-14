package com.lambrk.android.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Location from the platform itself, so no Play services location library is needed. */
object DeviceLocation {
    val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Precise or approximate: either is enough. */
    fun allowed(context: Context) = PERMISSIONS.any { granted(context, it) }

    /** The best provider that is switched on and allowed, or null when location is off. */
    fun provider(context: Context): String? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val precise = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val wanted = listOfNotNull(
            if (android.os.Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null,
            if (precise) LocationManager.GPS_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
        )
        val on = manager.getProviders(true)
        return wanted.firstOrNull { it in on }
    }

    /** Where the phone is now; null if it can't tell within 15 seconds. */
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Location? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = provider(context) ?: return null
        val fresh = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val cancel = CancellationSignal()
                continuation.invokeOnCancellation { cancel.cancel() }
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
                    if (continuation.isActive) continuation.resume(it)
                }
            }
        }
        // A recent fix is better than nothing; an old one would be the wrong place.
        return fresh ?: manager.getLastKnownLocation(provider)?.takeIf { System.currentTimeMillis() - it.time < 2 * 60_000 }
    }
}
