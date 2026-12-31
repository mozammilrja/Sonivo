package com.sonivo.core.model

import java.util.Locale

/** "1 track", "2 tracks". */
fun count(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"

object Durations {
    /** `MM:SS` or `H:MM:SS`. */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0)) / 1000
        val h = s / 3600; val m = s % 3600 / 60; val sec = s % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%d:%02d", m, sec)
    }

    fun long(ms: Long): String {
        val min = ms / 60_000
        return if (min >= 60) "${min / 60}h ${min % 60}m" else "$min min"
    }

    /** Parses `01:56:17`, `56:17` or `17`; 0 when it is not a duration. */
    fun parse(text: String?): Long {
        val parts = text?.trim()?.split(':')?.map { it.toLongOrNull() ?: return 0 } ?: return 0
        if (parts.size !in 1..3) return 0
        return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
    }
}

object Sizes {
    fun format(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> String.format(Locale.ROOT, "%.1f GB", bytes / 1e9)
        bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
        bytes >= 1_000 -> "${bytes / 1_000} KB"
        else -> "$bytes B"
    }
}

/** Search keys that match Hindi, English and transliterated spellings of the same title. */
object SearchText {
    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
    )
    private val vowels = mapOf('अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o")
    private val signs = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o")
    private const val VIRAMA = '\u094D'

    fun isDevanagari(c: Char) = c in '\u0900'..'\u097F'
    fun hasDevanagari(s: String) = s.any(::isDevanagari)

    fun transliterate(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val cons = consonants[c]
            when {
                cons != null -> {
                    append(cons)
                    var n = i + 1
                    if (n < text.length && text[n] == '\u093C') { n++; i++ } // nukta
                    val next = text.getOrNull(n)
                    val sign = next?.let(signs::get)
                    when {
                        sign != null -> { append(sign); i++ }
                        next == VIRAMA -> i++
                        // The inherent vowel is silent at the end of a word, except after a conjunct: sutra, ashtavakra.
                        next != null && isDevanagari(next) && next !in "\u0964\u0965" -> append('a')
                        text.getOrNull(i - 1) == VIRAMA -> append('a')
                    }
                }
                c in vowels -> append(vowels[c])
                c == 'ं' || c == 'ँ' -> append('n')
                c == 'ः' -> append('h')
                c in '०'..'९' -> append('0' + (c - '०'))
                !isDevanagari(c) -> append(c)
            }
            i++
        }
    }

    /** Folds spelling variants: long vowels, doubled letters, `w`/`v`, `ee`/`i`, `sh`/`s`, aspirates. */
    fun fold(text: String): String {
        val latin = transliterate(text).lowercase(Locale.ROOT)
            .replace("ee", "i").replace("oo", "u").replace("w", "v").replace("sh", "s").replace("chh", "ch")
        val out = StringBuilder()
        for (c in latin) when {
            c.isLetterOrDigit() -> if (out.isEmpty() || out.last() != c || c.isDigit()) out.append(c)
            out.isNotEmpty() && out.last() != ' ' -> out.append(' ')
        }
        return out.toString().trim()
    }

    /** Stored with each row: the raw text plus its folded form. */
    fun key(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString(" ") { it.lowercase(Locale.ROOT) + " " + fold(it) }
}
