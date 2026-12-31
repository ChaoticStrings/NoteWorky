package com.noteworky.core

/**
 * Suggests tags from what you write. Off by default in v1; Chaotic decides the
 * default in v2 after trying it. Deliberately conservative: a wrong tag is
 * more annoying than a missing one, so bare numbers ("2 L", "Screen 3") never count.
 */
object AutoTagger {
    private val price = Regex("(₹\\s*\\d)|(\\b(rs\\.?|inr)\\s*\\d)", RegexOption.IGNORE_CASE)
    private val clock24 = Regex("\\b([01]?\\d|2[0-3])[:.][0-5]\\d\\b")
    private val clock12 = Regex("\\b(1[0-2]|0?[1-9])(:[0-5]\\d)?\\s*(am|pm)\\b", RegexOption.IGNORE_CASE)
    private val deadline = Regex("\\b(renew\\w*|due|deadline|submit\\w*|expir\\w*|apply)\\b", RegexOption.IGNORE_CASE)

    fun suggest(text: String): Set<Tag> = buildSet {
        if (price.containsMatchIn(text)) add(Tag.SHOPPING)
        if (deadline.containsMatchIn(text)) add(Tag.TASK)
        if (clock24.containsMatchIn(text) || clock12.containsMatchIn(text)) add(Tag.APPOINTMENT)
    }
}
