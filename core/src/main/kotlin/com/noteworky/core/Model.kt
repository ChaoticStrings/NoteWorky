package com.noteworky.core

/**
 * The three built-in tags. A note can carry any of them; each one adds its own
 * primary card and gives the When / Repeat / Alert slots their meaning.
 * Custom tags with their own rules are deferred (v3).
 */
enum class Tag(val label: String, val whenLabel: String) {
    SHOPPING("Shopping", "Buy by"),
    TASK("Task", "Due on"),
    APPOINTMENT("Appointment", "Starts at"),
}

enum class RepeatUnit { DAY, WEEK, MONTH, YEAR }

/**
 * FROM_DONE: the next date counts from when you actually did it (story 10).
 * FIXED: dates stay on the calendar however late you are (bills, classes).
 */
enum class RepeatMode { FROM_DONE, FIXED }

data class RepeatRule(val every: Int, val unit: RepeatUnit, val mode: RepeatMode) {
    init {
        require(every in 1..MAX_EVERY) { "every must be 1..$MAX_EVERY, was $every" }
    }

    companion object {
        const val MAX_EVERY = 999
    }
}

/**
 * QUIET: shows in Today only. NOTIFY: a high-priority notification that stays
 * until Done or Snooze. FULL_SCREEN: an alarm screen, only if the optional
 * full-screen module is installed and Android allows it.
 */
enum class AlertLevel { QUIET, NOTIFY, PERSISTS, FULL_SCREEN }
