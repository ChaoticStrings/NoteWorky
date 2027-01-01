package com.noteworky.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noteworky.app.app
import androidx.compose.runtime.mutableStateOf
import com.noteworky.app.ui.theme.NoteWorkyTheme

class MainActivity : ComponentActivity() {
    /** Set when a notification asks to open a note. */
    private val openNote = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntent(intent)
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle()
            NoteWorkyTheme(settings.mode, settings.palette) {
                // Status and navigation bar icons follow the app's theme, not the phone's:
                // dark mode in the app on a light phone would otherwise leave dark icons on dark.
                val dark = com.noteworky.app.ui.theme.NW.isDark
                LaunchedEffect(dark) {
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                AppNav(openNote = openNote.value, onOpened = { openNote.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "noteworky" && data.host == "note") openNote.value = data.lastPathSegment
    }
}
