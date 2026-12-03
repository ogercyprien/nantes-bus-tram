package com.bustramnantes.app.domain.util

import java.text.Normalizer

/**
 * How the search compares a typed query with a name (stops, line names, the bold part of a row):
 * both are folded to the same **search text** -
 *  - accents and case ignored, as [normalizeForMatch] ("aerop" finds "Aéroport");
 *  - every character that is neither a letter nor a digit is a word break, runs of them one space:
 *    "St-Jean" = "St Jean" = "St  Jean", "d'Or" = "d’Or" (a phone keyboard's apostrophe) = "d Or";
 *  - the abbreviations the network's names use (or that people type) stand for their word, as
 *    whole words only: "St" = "Saint" ("St-Jean-Baptiste de la Salle", 34 names; "Saint-Herblain",
 *    4), "Ste" = "Sainte", "Bd" = "Bvd" = "Boulevard" (8 "Bd …" names), "Rd Pt" = "Rdpt" = "Rd-Point"
 *    = "Rond-Point", "Av" = "Avenue", "Pl" = "Place", "Rte" = "Route". "Stade" stays "stade".
 *
 * The last word of a query may be half typed: "st" is "saint" but could be the start of "Stade",
 * so a query ending on an abbreviation matches either way ([searchNeedles]).
 */
fun searchText(text: String): String = fold(text).text

/**
 * The search texts [query] matches a name by: its [searchText], plus, when its last word is an
 * abbreviation, the same with that word as typed. Empty for a blank query.
 */
fun searchNeedles(query: String): List<String> {
    val words = words(query)
    if (words.isEmpty()) return emptyList()
    val full = expand(words).joinToString(" ") { it.text }
    val asTyped = (expand(words.dropLast(1)) + words.last()).joinToString(" ") { it.text }
    return listOf(full, asTyped).distinct()
}

/** True when [name]'s search text (already folded, [searchText]) contains one of the [needles]. */
fun matchesSearch(foldedName: String, needles: List<String>): Boolean = needles.any { foldedName.contains(it) }

/**
 * A name's search text with, for each of its characters, the index in the name of the character it
 * came from (an expanded abbreviation's letters all point into the abbreviation, a word break to the
 * first separator) - to draw the matching part of the name itself in bold.
 */
internal class FoldedText(val text: String, val origin: IntArray)

internal fun fold(name: String): FoldedText {
    val words = expand(words(name))
    val text = StringBuilder()
    val origin = ArrayList<Int>()
    words.forEachIndexed { i, word ->
        if (i > 0) { text.append(' '); origin += word.breakBefore }
        text.append(word.text)
        word.text.indices.forEach { origin += word.origin[minOf(it, word.origin.size - 1)] }
    }
    return FoldedText(text.toString(), origin.toIntArray())
}

/** One word of a name: folded letters, the index in the name of each, and of the break before it. */
private class Word(val text: String, val origin: IntArray, val breakBefore: Int)

private fun words(name: String): List<Word> {
    val out = ArrayList<Word>()
    val text = StringBuilder()
    val origin = ArrayList<Int>()
    var breakAt = 0
    fun close() {
        if (text.isNotEmpty()) out += Word(text.toString(), origin.toIntArray(), breakAt)
        text.clear(); origin.clear()
    }
    name.forEachIndexed { index, char ->
        val plain = Normalizer.normalize(char.toString(), Normalizer.Form.NFD).replace(MARKS, "").lowercase()
        // A lone accent (a name stored decomposed) belongs to the letter before it.
        if (plain.isEmpty()) return@forEachIndexed
        if (plain.all { it.isLetterOrDigit() }) {
            plain.forEach { text.append(it); origin += index }
        } else if (text.isNotEmpty()) {
            close()
            breakAt = index
        }
    }
    close()
    return out
}

/** Abbreviations replaced by their words ("rdpt" by two), then "rond pt" -> "rond point". */
private fun expand(words: List<Word>): List<Word> {
    val out = ArrayList<Word>()
    for (w in words) {
        val replacement = ABBREVIATIONS[w.text]
        if (replacement == null) { out += w; continue }
        replacement.forEachIndexed { i, text -> out += Word(text, w.origin, if (i == 0) w.breakBefore else w.origin.first()) }
    }
    for (i in 1 until out.size) {
        if (out[i - 1].text == "rond" && out[i].text == "pt") out[i] = Word("point", out[i].origin, out[i].breakBefore)
    }
    return out
}

private val ABBREVIATIONS = mapOf(
    "st" to listOf("saint"),
    "ste" to listOf("sainte"),
    "bd" to listOf("boulevard"),
    "bvd" to listOf("boulevard"),
    "rd" to listOf("rond"),
    "rdpt" to listOf("rond", "point"),
    "av" to listOf("avenue"),
    "pl" to listOf("place"),
    "rte" to listOf("route"),
)

private val MARKS = "\\p{Mn}+".toRegex()
