package com.frange.zigurat.presentation.main

import com.frange.zigurat.shared.domain.model.StreamItem

/**
 * Works out which channel every link belongs to from its name, so variants of the same channel end up together:
 * "M+ LaLiga 720p *", "Movistar+ LaLiga" and "M+ LALIGA (Opción 2)" are all links of the channel "M+ LALIGA".
 *
 * A trailing number is part of the channel ("M+ LALIGA 2" is another channel); a missing number means 1.
 * Quality tags ("1080p **"), "Opción N" and "Movistar+" vs "M+" are noise.
 */
object ChannelOrganizer {
    private val option = Regex("""\s*[-–(]?\s*opci[oó]n\s*\d+\s*\)?""", RegexOption.IGNORE_CASE)
    private val quality = Regex("""\s+\d{3,4}p\b.*$""", RegexOption.IGNORE_CASE)
    private val stars = Regex("""\s*\*+\s*$""")
    private val movistar = Regex("""^movistar\+\s+""", RegexOption.IGNORE_CASE)
    private val number = Regex("""^(.*\S)\s+(\d{1,2})$""")

    /** Name without tags, quality marks or the "Opción N" suffix. */
    fun clean(raw: String): String {
        var s = raw
        s = option.replace(s, "")
        s = quality.replace(s, "")
        s = stars.replace(s, "")
        s = movistar.replace(s.trim(), "M+ ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    private fun norm(s: String): String = s.lowercase()
        .replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')
        .replace(Regex("\\bla\\s+liga\\b"), "laliga")
        .replace(Regex("\\bliga\\s+de\\b"), "l de")
        .replace(Regex("\\bsports\\b"), "sport")
        // "La 1 TVE" is "La 1", "Cuatro HD" is "Cuatro": the broadcaster or the quality after the name is noise
        .replace(Regex("(?<=\\S)\\s+(tve|rtve|hd|fhd|uhd|4k)$"), "")
        .replace(".", "")
        .replace(Regex("\\s+"), " ").trim()

    private data class Parsed(val base: String, val n: Int, val key: String)

    private fun parse(raw: String): Parsed {
        val c = clean(raw)
        // "La 1", "La 2": a very short name followed by a number is the whole name, not "channel + number"
        val m = number.find(c)?.takeIf { it.groupValues[1].count { ch -> ch.isLetter() } >= 4 }
        val base = m?.groupValues?.get(1) ?: c
        val n = m?.groupValues?.get(2)?.toIntOrNull() ?: 1
        return Parsed(base, n, norm(base) + "#" + n)
    }

    /** Result of [organize]: the new list plus how many distinct channels there are now. */
    data class Result(val items: List<StreamItem>, val channels: Int)

    fun organize(library: List<StreamItem>): Result {
        val parsed = library.map { if (it.channel.isBlank() && it.name == it.id) null else parse(it.channelName) }
        // Most common spelling of each channel name wins (shared by all its numbers); numbered siblings tell whether "1" is written out
        val spellings = HashMap<String, MutableMap<String, Int>>()
        val numbersOf = HashMap<String, MutableSet<Int>>()
        val firstGroup = LinkedHashMap<String, String>()
        library.forEachIndexed { i, it ->
            val p = parsed[i] ?: return@forEachIndexed
            spellings.getOrPut(norm(p.base)) { LinkedHashMap() }.merge(p.base, 1, Int::plus)
            numbersOf.getOrPut(norm(p.base)) { mutableSetOf() }.add(p.n)
            if (p.key !in firstGroup) firstGroup[p.key] = it.group
        }
        fun display(p: Parsed): String {
            val base = spellings.getValue(norm(p.base)).maxByOrNull { it.value }!!.key
            val numbered = (numbersOf[norm(p.base)]?.size ?: 0) > 1
            return if (p.n > 1 || numbered) "$base ${p.n}" else base
        }
        // "TDT - Tele" and "TDT - TELE" are one group
        val groupSpelling = LinkedHashMap<String, String>()
        library.forEach { if (it.group.isNotBlank()) groupSpelling.getOrPut(it.group.trim().lowercase()) { it.group.trim() } }
        fun canonicalGroup(g: String) = if (g.isBlank()) g else groupSpelling.getValue(g.trim().lowercase())
        val out = library.mapIndexed { i, it ->
            val p = parsed[i] ?: return@mapIndexed it.copy(group = canonicalGroup(it.group))
            it.copy(channel = display(p), group = canonicalGroup(firstGroup.getValue(p.key)))
        }
        return Result(out, out.filter { it.channel.isNotBlank() }.map { it.channel.lowercase() + "|" + it.group }.distinct().size)
    }
}
