package com.noteworky.app.reminders

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.noteworky.core.ReminderContract

/**
 * Finds the optional full-screen alarm module at runtime. If the module was
 * removed from the build, nothing answers the action and every "Full screen"
 * reminder quietly becomes a high-priority notification.
 */
object FullScreenBridge {
    fun installed(context: Context): Boolean =
        context.packageManager.queryIntentActivities(baseIntent(context), 0).isNotEmpty()

    /** Android 14+ lets the user (and Play policy) turn full-screen intents off per app. */
    fun allowed(context: Context): Boolean {
        if (!installed(context)) return false
        if (Build.VERSION.SDK_INT < 34) return true
        return context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    }

    fun baseIntent(context: Context): Intent =
        Intent(ReminderContract.ACTION_SHOW_FULL_SCREEN).setPackage(context.packageName)
}
