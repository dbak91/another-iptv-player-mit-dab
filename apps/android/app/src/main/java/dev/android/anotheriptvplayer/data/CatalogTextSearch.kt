package dev.android.anotheriptvplayer.data

import java.text.Normalizer
import java.util.Locale

/**
 * Kotlin port of iOS `CatalogTextSearch` (Models/CatalogTextSearch.swift).
 *
 * Why a custom matcher instead of plain `String.contains(query, ignoreCase = true)`:
 *
 *  - iOS uses the Turkish locale for `lowercased(with:)` so that `İ → i`
 *    rather than the default `İ → i̇`. The JDK's `String.lowercase(Locale("tr"))`
 *    matches that behaviour.
 *  - All punctuation, accents, and the dotted-i marks are folded away so that
 *    "kanal-1" and "Kanal 1" match the same query.
 *  - The query is whitespace-split and every token must appear in the
 *    normalized text — `[matches]` returns false if any token is missing.
 *
 * iOS registers `localized_contains` / `localized_starts_with` /
 * `localized_equals` as SQL functions on the GRDB connection. We don't need
 * the SQL hook for the dashboard / detail catalogues — those load into RAM
 * and search runs in-memory — but a future Search screen that hits SQLite
 * directly will want a normalized column to filter on. Until then we expose
 * [normalize] so callers can replicate iOS by writing the normalized form
 * into a Room column at insert time and then filtering with `LIKE`.
 */
object CatalogTextSearch {

    const val STEPPED_SEARCH_MIN_CHARS = 4
    const val STEPPED_SEARCH_STEP = 2

    private val TURKISH = Locale.forLanguageTag("tr")
    private val DIACRITICS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^\\p{L}\\p{Nd}]+")

    /**
     * Steps search execution so typing on constrained devices (such as Fire TV)
     * never re-filters on every keystroke:
     *  - Below [minChars] (4): returns `""`.
     *  - At [minChars], then every [step] chars (`4, 6, 8, 10, ...`): returns the
     *    trimmed query so search refreshes.
     *  - On odd lengths (`5, 7, 9, ...`): keeps [currentActiveQuery] unchanged
     *    (unless [currentActiveQuery] is empty, e.g. from paste, so results aren't blank).
     */
    fun nextSteppedQuery(
        rawInput: String,
        currentActiveQuery: String,
        minChars: Int = STEPPED_SEARCH_MIN_CHARS,
        step: Int = STEPPED_SEARCH_STEP,
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.length < minChars) return ""
        if (trimmed == currentActiveQuery) return currentActiveQuery
        val atStep = (trimmed.length - minChars) % step == 0
        return if (atStep || currentActiveQuery.isEmpty()) trimmed else currentActiveQuery
    }

    /**
     * Turkish-locale lowercase + Unicode NFD fold + drop everything that
     * isn't a letter or digit. The result has no whitespace, so callers that
     * want token-by-token matching must split the query *before* normalising.
     */
    fun normalize(s: String): String {
        if (s.isEmpty()) return s
        if (canFastNormalizeAscii(s)) {
            return fastNormalizeAscii(s)
        }
        val lowered = s.lowercase(TURKISH)
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        val folded = DIACRITICS.replace(decomposed, "")
        return NON_ALNUM.replace(folded, "")
    }

    /**
     * Pre-normalises search tokens once per query so filtering thousands of
     * catalog items doesn't split and normalise [query] on every item.
     */
    fun compileQuery(query: String): List<String> = query
        .split(WHITESPACE)
        .map { normalize(it) }
        .filter { it.isNotEmpty() }

    /**
     * Matches [text] against pre-compiled [tokens] from [compileQuery].
     */
    fun matchesCompiled(tokens: List<String>, text: String): Boolean {
        if (tokens.isEmpty()) return true
        val normalised = normalize(text)
        return tokens.all { it in normalised }
    }

    /**
     * True when every whitespace-separated token in [query] appears in the
     * normalised [text]. Matches iOS `CatalogTextSearch.matches(search:text:)`.
     */
    fun matches(query: String, text: String): Boolean =
        matchesCompiled(compileQuery(query), text)

    fun equals(a: String, b: String): Boolean = normalize(a) == normalize(b)

    fun startsWith(text: String, prefix: String): Boolean =
        normalize(text).startsWith(normalize(prefix))

    private fun canFastNormalizeAscii(s: String): Boolean {
        for (i in 0 until s.length) {
            val c = s[i]
            // Turkish locale maps uppercase 'I' -> dotless 'ı', so route any 'I'
            // or non-ASCII code point through the full Locale/Normalizer path.
            if (c.code >= 0x80 || c == 'I') return false
        }
        return true
    }

    private fun fastNormalizeAscii(s: String): String {
        val sb = StringBuilder(s.length)
        for (i in 0 until s.length) {
            when (val c = s[i]) {
                in 'a'..'z', in '0'..'9' -> sb.append(c)
                in 'A'..'Z' -> sb.append((c.code + 32).toChar())
            }
        }
        return sb.toString()
    }

    private val WHITESPACE = Regex("\\s+")
}
