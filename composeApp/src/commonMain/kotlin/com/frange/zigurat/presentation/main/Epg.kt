package com.frange.zigurat.presentation.main

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.zip.GZIPInputStream

/**
 * What a channel shows now and next, taken from public XMLTV guides and matched to channels by name.
 * Several guides are consulted in order: the first one that knows the channel answers.
 */
class Epg private constructor(private val guides: List<Guide>) {
    class Slot(val start: Long, val stop: Long, val title: String)

    /** One guide: normalized channel names -> channel id, and the programmes of each id. */
    class Guide(val names: Map<String, String>, val slots: Map<String, List<Slot>>)

    val isEmpty get() = guides.all { it.slots.isEmpty() }

    private fun saveQuick() {
        val f = File(StreamFavoritesManager.appDir, "epg.idx")
        val tmp = File(f.parentFile, "epg.idx.tmp")
        fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')
        tmp.bufferedWriter(Charsets.UTF_8).use { w ->
            for (g in guides) {
                w.write("G\n")
                g.names.forEach { (k, v) -> w.write("N\t$k\t${clean(v)}\n") }
                g.slots.forEach { (id, l) -> l.forEach { w.write("P\t${clean(id)}\t${it.start}\t${it.stop}\t${clean(it.title)}\n") } }
            }
        }
        tmp.copyTo(f, overwrite = true); tmp.delete()
    }

    private fun slots(name: String): List<Slot>? {
        val keys = candidates(name)
        for (g in guides) for (k in keys) {
            val id = g.names[k] ?: continue
            g.slots[id]?.let { return it }
        }
        return null
    }

    /** The programme on air at [now] for a channel called [name] (null when no guide knows the channel). */
    fun now(name: String, now: Long = System.currentTimeMillis()): Slot? = slots(name)?.firstOrNull { now >= it.start && now < it.stop }

    fun next(name: String, now: Long = System.currentTimeMillis()): Slot? = slots(name)?.firstOrNull { it.start >= now }

    companion object {
        /** Public guides, in order of preference; each is refreshed at most every 12 hours. */
        val SOURCES = listOf(
            "https://raw.githubusercontent.com/davidmuma/EPG_dobleM/master/guiatv.xml.gz",
            "https://www.tdtchannels.com/epg/TV.xml.gz"
        )
        private const val MAX_AGE_MS = 12 * 3600_000L

        val EMPTY = Epg(emptyList())

        /** Lower case, no accents, quality tags or punctuation: "La1.TV", "La 1 HD" and "LA1" all become "la1". */
        fun normalize(name: String): String {
            var s = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            s = s.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").replace(Regex("\\.tv$"), "").replace(Regex("\\bl\\.\\s*de\\b"), "liga de")
            s = s.replace(Regex("\\b(hd|fhd|uhd|4k|sd|hevc|tve|opcion \\d+|option \\d+)\\b"), " ")
            return s.replace(Regex("[^a-z0-9]"), "")
        }

        /** Names a channel is commonly listed under that differ from the guides' own. */
        private val ALIASES = mapOf(
            "canal24h" to "24horas", "24h" to "24horas", "canal24horas" to "24horas", "teledeporte" to "tdp", "latele" to "la1",
            "canalsur" to "canalsura", "tvg" to "tvgal", "castillalamancha" to "cmm", "canal33" to "c33", "33" to "c33",
            "super3" to "sx3", "3cat324" to "324", "beinsports" to "beinsportsenespanol", "movistarplus" to "movistarplus", "movistarplus1" to "movistarplus"
        )

        /** Spellings to try for a channel name, most specific first. A trailing "1" is the base name in most guides ("M+ Deportes 1" = "M+ Deportes"). */
        internal fun candidates(name: String): List<String> {
            val k = normalize(name)
            val out = linkedSetOf(k)
            ALIASES[k]?.let { out += it }
            if (k.length > 2 && k.endsWith("1") && !k.endsWith("11")) out += k.dropLast(1)
            return out.toList()
        }

        private fun attr(line: String, name: String): String? {
            val i = line.indexOf(" $name=\"")
            if (i < 0) return null
            val s = i + name.length + 3
            return line.substring(s, line.indexOf('"', s).takeIf { it > 0 } ?: return null)
        }

        private val sdf = ThreadLocal.withInitial {
            java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.ROOT)
        }

        private fun parseTime(s: String): Long {
            val t = s.trim()
            return runCatching { sdf.get()!!.parse(if (t.contains(' ')) t else "$t +0000")?.time ?: 0L }.getOrDefault(0L)
        }

        private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
            .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }

        private fun between(line: String, tag: String): String? {
            val i = line.indexOf("<$tag")
            if (i < 0) return null
            val s = line.indexOf('>', i).takeIf { it > 0 }?.plus(1) ?: return null
            val e = line.indexOf("</$tag>", s).takeIf { it > 0 } ?: line.length
            return unescape(line.substring(s, e)).trim()
        }

        /** Reads a guide line by line (they can be 90 MB), keeping only programmes from 6 hours ago to 2 days ahead. */
        internal fun parse(reader: BufferedReader, now: Long = System.currentTimeMillis()): Guide {
            val names = HashMap<String, String>()
            val out = HashMap<String, MutableList<Slot>>()
            val from = now - 6 * 3600_000L
            val to = now + 48 * 3600_000L
            var chanId: String? = null
            var progId: String? = null; var start = 0L; var stop = 0L
            reader.forEachLine { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("<channel ") -> {
                        chanId = attr(line, "id")?.let { unescape(it) }
                        chanId?.let { names.putIfAbsent(normalize(it), it) }
                    }
                    line.startsWith("<display-name") -> {
                        val id = chanId; val n = between(line, "display-name")
                        if (id != null && !n.isNullOrBlank()) names.putIfAbsent(normalize(n), id)
                    }
                    line.startsWith("</channel>") -> chanId = null
                    line.startsWith("<programme ") -> {
                        val st = attr(line, "start"); val sp = attr(line, "stop")
                        progId = attr(line, "channel")?.let { unescape(it) }
                        start = st?.let { parseTime(it) } ?: 0L; stop = sp?.let { parseTime(it) } ?: 0L
                        if (stop < from || start > to) progId = null
                        // a programme written on one line
                        val t = between(line, "title")
                        if (progId != null && t != null) { out.getOrPut(progId!!) { mutableListOf() }.add(Slot(start, stop, t)); progId = null }
                    }
                    line.startsWith("<title") -> {
                        val id = progId
                        val t = between(line, "title")
                        if (id != null && !t.isNullOrBlank()) { out.getOrPut(id) { mutableListOf() }.add(Slot(start, stop, t)); progId = null }
                    }
                    line.startsWith("</programme>") -> progId = null
                }
            }
            out.values.forEach { l -> l.sortBy { it.start } }
            return Guide(names, out)
        }

        internal fun fromGuides(vararg g: Guide) = Epg(g.toList())

        private fun cache(i: Int) = File(StreamFavoritesManager.appDir, "epg$i.xml.gz")

        /** Reads the stored guides and downloads fresh ones when they are older than 12 hours; an old copy stays if a download fails. */
        suspend fun load(): Epg = withContext(Dispatchers.IO) {
            val guides = SOURCES.mapIndexedNotNull { i, url ->
                val f = cache(i)
                val stale = !f.exists() || System.currentTimeMillis() - f.lastModified() > MAX_AGE_MS
                if (stale) runCatching {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 8000; c.readTimeout = 60000
                    val tmp = File(f.parentFile, "epg$i.tmp")
                    c.inputStream.use { inp -> tmp.outputStream().use { o -> inp.copyTo(o) } }
                    c.disconnect()
                    // only keep it when it really is a gzip guide
                    GZIPInputStream(tmp.inputStream()).use { it.readNBytes(200) }
                    tmp.copyTo(f, overwrite = true); tmp.delete()
                }
                runCatching { GZIPInputStream(f.inputStream(), 64 * 1024).bufferedReader(Charsets.UTF_8).use { parse(it) } }.getOrNull()
            }
            Epg(guides).also { e -> if (!e.isEmpty) runCatching { e.saveQuick() } }
        }

        private val quick get() = File(StreamFavoritesManager.appDir, "epg.idx")

        /** The compact copy written by the last [load] (a few hundred KB): read in milliseconds at startup. */
        suspend fun loadQuick(): Epg? = withContext(Dispatchers.IO) {
            runCatching {
                if (!quick.exists()) return@runCatching null
                val guides = mutableListOf<Guide>()
                var names = HashMap<String, String>(); var slots = HashMap<String, MutableList<Slot>>()
                quick.bufferedReader(Charsets.UTF_8).forEachLine { l ->
                    val p = l.split('\t')
                    when (p[0]) {
                        "G" -> { names = HashMap(); slots = HashMap(); guides += Guide(names, slots) }
                        "N" -> if (p.size >= 3) names[p[1]] = p[2]
                        "P" -> if (p.size >= 5) slots.getOrPut(p[1]) { mutableListOf() }.add(Slot(p[2].toLong(), p[3].toLong(), p[4]))
                    }
                }
                Epg(guides).takeUnless { it.isEmpty }
            }.getOrNull()
        }
    }
}
