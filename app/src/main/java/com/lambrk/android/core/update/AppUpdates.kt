package com.lambrk.android.core.update

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.google.firebase.messaging.FirebaseMessaging
import com.lambrk.android.BuildConfig
import com.lambrk.android.core.network.api.UpdateApi
import com.lambrk.android.core.network.dto.require
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdate(val versionName: String, val notes: String, val url: String, val required: Boolean)

/** Knows whether there is a newer Lambrk than this one. */
@Singleton
class AppUpdates @Inject constructor(private val api: UpdateApi) {
    private val _available = MutableStateFlow<AppUpdate?>(null)
    val available: StateFlow<AppUpdate?> = _available.asStateFlow()

    /** The server pushes to this topic when a release is out, signed in or not. */
    fun subscribe() {
        FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)
    }

    /** The newer version, if there is one. Offline or on an error, what was last known. */
    suspend fun check(): AppUpdate? {
        val release = runCatching { api.latest().require() }.getOrNull() ?: return _available.value
        _available.value =
            if (release.versionCode <= BuildConfig.VERSION_CODE || !release.url.startsWith("https://")) null
            else AppUpdate(release.versionName, release.notes, release.url, BuildConfig.VERSION_CODE < release.minVersionCode)
        return _available.value
    }

    companion object {
        private const val TOPIC = "app-updates"

        /** Opens the download page in the browser. */
        fun open(context: Context, url: String) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Toast.makeText(context, "Couldn't open $url", Toast.LENGTH_LONG).show() }
        }
    }
}
