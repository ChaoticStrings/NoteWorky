package com.noteworky.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
            NoteWorkyTheme {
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
