package com.lambrk.android.core.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val label: String, val hint: String) {
    SYSTEM("System", "Follow your phone's setting"),
    LIGHT("Light", "Always use the light theme"),
    DARK("Dark", "Always use the dark theme"),
}

/** How dark the dark theme is. The colours are ARGB: page, card, surface, border and quiet text. */
enum class DarkShade(
    val label: String, val hint: String,
    val background: Long, val card: Long, val surface: Long, val border: Long, val muted: Long,
) {
    BLACK("Black", "True black, easiest on OLED screens", 0xFF000000, 0xFF0F0F0F, 0xFF1A1A1A, 0xFF262626, 0xFFA3A3A3),
    CHARCOAL("Charcoal", "A softer dark grey", 0xFF121212, 0xFF1E1E1E, 0xFF272727, 0xFF353535, 0xFFAAAAAA),
    DIM("Dim", "Deep blue-grey", 0xFF15202B, 0xFF1C2938, 0xFF243447, 0xFF38444D, 0xFF8B98A5),
    MIDNIGHT("Midnight", "Very dark navy", 0xFF0B1020, 0xFF121A2F, 0xFF1A2440, 0xFF27324F, 0xFF97A3C0),
}

/**
 * The chosen app theme. Kept in SharedPreferences (read synchronously) so the right theme
 * is used from the very first frame, with no flash of the wrong colours on launch.
 */
@Singleton
class ThemeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("lambrk_theme", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun set(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
        _mode.value = mode
    }

    private val _shade = MutableStateFlow(
        runCatching { DarkShade.valueOf(prefs.getString(SHADE, null) ?: "") }.getOrDefault(DarkShade.BLACK),
    )

    /** Used whenever the app is dark, whether chosen here or by the phone. */
    val shade: StateFlow<DarkShade> = _shade.asStateFlow()

    fun setShade(shade: DarkShade) {
        prefs.edit().putString(SHADE, shade.name).apply()
        _shade.value = shade
    }

    private companion object {
        const val KEY = "mode"
        const val SHADE = "dark_shade"
    }
}
