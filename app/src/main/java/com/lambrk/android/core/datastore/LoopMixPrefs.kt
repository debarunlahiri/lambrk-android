package com.lambrk.android.core.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How LoopMix behaves on this phone. */
@Singleton
class LoopMixPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("lambrk_loopmix", Context.MODE_PRIVATE)

    private val _autoScroll = MutableStateFlow(prefs.getBoolean(AUTO_SCROLL, false))

    /** Move to the next clip when one finishes, instead of repeating it. */
    val autoScroll: StateFlow<Boolean> = _autoScroll.asStateFlow()

    fun setAutoScroll(on: Boolean) {
        prefs.edit().putBoolean(AUTO_SCROLL, on).apply()
        _autoScroll.value = on
    }

    private companion object {
        const val AUTO_SCROLL = "auto_scroll"
    }
}
