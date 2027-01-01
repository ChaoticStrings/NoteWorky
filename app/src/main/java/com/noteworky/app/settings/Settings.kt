package com.noteworky.app.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }
enum class Palette(val label: String) { NOTEWORKY("NoteWorky"), MONET("Monet") }

data class Settings(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val palette: Palette = Palette.NOTEWORKY,
    /** 12-hour clock by default (Chaotic, v2); 24-hour is opt-in. */
    val use24h: Boolean = false,
)

/**
 * Three small values, so SharedPreferences rather than DataStore: no extra library, and
 * reads are synchronous at start-up, so the first frame is already in the right theme
 * (no white flash before dark mode kicks in).
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state.asStateFlow()

    private fun read() = Settings(
        mode = prefs.getString("mode", null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        palette = prefs.getString("palette", null)?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.NOTEWORKY,
        use24h = prefs.getBoolean("use24h", false),
    )

    fun update(f: (Settings) -> Settings) {
        val s = f(state.value)
        prefs.edit().putString("mode", s.mode.name).putString("palette", s.palette.name).putBoolean("use24h", s.use24h).apply()
        state.value = s
    }
}
