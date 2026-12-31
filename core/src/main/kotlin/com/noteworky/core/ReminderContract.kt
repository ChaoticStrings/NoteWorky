package com.noteworky.core

/**
 * The only thing the app and the optional full-screen alarm module share.
 * They talk through Intents with these names, never through each other's
 * classes, so the module can be deleted without touching app code.
 */
object ReminderContract {
    /** Activity action the full-screen module answers. The app checks if anything resolves it. */
    const val ACTION_SHOW_FULL_SCREEN = "com.noteworky.action.SHOW_FULL_SCREEN_ALARM"

    /** Explicit broadcast target inside the app, by class name. */
    const val ACTION_RECEIVER_CLASS = "com.noteworky.app.reminders.ReminderActionReceiver"
    const val ACTION_REMINDER_OP = "com.noteworky.action.REMINDER_OP"

    const val EXTRA_NOTE_ID = "noteId"
    const val EXTRA_SCHEDULE_ID = "scheduleId"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"
    const val EXTRA_WHEN_TEXT = "whenText"
    const val EXTRA_ITEM_IDS = "itemIds"
    const val EXTRA_ITEM_NAMES = "itemNames"
    const val EXTRA_ITEM_PRICES = "itemPrices"
    const val EXTRA_ITEM_CHECKED = "itemChecked"
    const val EXTRA_NOTIFICATION_ID = "notificationId"

    const val EXTRA_OP = "op"
    const val EXTRA_BLOCK_ID = "blockId"
    const val EXTRA_SNOOZE = "snooze"

    const val OP_DONE = "done"
    const val OP_SNOOZE = "snooze"
    const val OP_TOGGLE_ITEM = "toggle"
    const val OP_OPEN = "open"
}
