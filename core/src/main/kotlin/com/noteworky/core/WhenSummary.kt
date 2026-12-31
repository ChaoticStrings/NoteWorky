package com.noteworky.core

import java.time.LocalDateTime

/** What the When slot shows: the soonest time, plus how many other tag times exist ("+1"). */
data class WhenSummary(val tag: Tag?, val soonest: LocalDateTime, val more: Int) {
    companion object {
        fun of(times: List<Pair<Tag?, LocalDateTime>>): WhenSummary? {
            if (times.isEmpty()) return null
            val first = times.withIndex().minWith(compareBy({ it.value.second }, { it.index })).value
            return WhenSummary(first.first, first.second, times.size - 1)
        }
    }
}
