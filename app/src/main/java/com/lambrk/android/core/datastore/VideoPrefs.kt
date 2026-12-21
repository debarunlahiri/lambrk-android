package com.lambrk.android.core.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How videos in posts behave on this phone. */
@Singleton
class VideoPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("lambrk_video", Context.MODE_PRIVATE)

    private val _autoplay = MutableStateFlow(prefs.getBoolean(AUTOPLAY, true))

    /** Videos start by themselves when scrolled into view. */
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    fun setAutoplay(on: Boolean) {
        prefs.edit().putBoolean(AUTOPLAY, on).apply()
        _autoplay.value = on
    }

    private companion object {
        const val AUTOPLAY = "autoplay"
    }
}
