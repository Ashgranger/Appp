package com.fevro.browser.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/**
 * Pure-Kotlin Bionic Focus Reading helper.
 * Emboldens the initial fixation stem of each alphabetic word to guide eye saccades
 * while keeping punctuation, numbers, and whitespace untouched.
 */
object BionicTextFormatter {

    fun fixationLength(wordLength: Int): Int = when {
        wordLength <= 0 -> 0
        wordLength == 1 -> 1
        wordLength <= 3 -> 1
        wordLength <= 5 -> 2
        wordLength <= 7 -> 3
        wordLength <= 10 -> 4
        else -> (wordLength * 0.42f).toInt().coerceAtLeast(4)
    }

    fun format(text: String, enabled: Boolean): AnnotatedString {
        if (!enabled || text.isEmpty()) return AnnotatedString(text)
        return buildAnnotatedString {
            append(text)
            var idx = 0
            val n = text.length
            while (idx < n) {
                if (text[idx].isLetter()) {
                    val start = idx
                    while (idx < n && (text[idx].isLetter() || text[idx] == '\'' || text[idx] == '’')) {
                        idx++
                    }
                    val wordLen = idx - start
                    val boldLen = fixationLength(wordLen).coerceAtMost(wordLen)
                    if (boldLen > 0) {
                        addStyle(
                            style = SpanStyle(fontWeight = FontWeight.Bold),
                            start = start,
                            end = start + boldLen
                        )
                    }
                } else {
                    idx++
                }
            }
        }
    }
}
