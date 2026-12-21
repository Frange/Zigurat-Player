package com.frange.zigurat.presentation.main

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@Serializable
data class AgendaLink(val id: String, val channel: String, val source: String)

/** One event of the agenda page: when it starts, what it is and the channels that show it. */
@Serializable
data class AgendaEvent(val start: Long, val sport: String, val comp: String, val title: String, val links: List<AgendaLink>, val declared: List<String> = emptyList()) {
    val key: String get() = "$start|$title"
}

object Agenda {
    /** The page gives no end time: an event counts as running for this long after it starts. */
    const val EVENT_MS = 2 * 60 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val file get() = File(StreamFavoritesManager.appDir, "agenda.json")

    fun load(): List<AgendaEvent> = try {
        if (file.exists()) json.decodeFromString(ListSerializer(AgendaEvent.serializer()), file.readText()) else emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    fun save(events: List<AgendaEvent>) {
        runCatching { file.writeText(json.encodeToString(ListSerializer(AgendaEvent.serializer()), events)) }
    }

    /** Events not yet over (running or still to come), in time order. */
    fun upcoming(events: List<AgendaEvent>, now: Long): List<AgendaEvent> =
        events.filter { it.start + EVENT_MS > now }.sortedBy { it.start }

    private val DATE = Regex("(\\d{1,2})/(\\d{1,2})/(\\d{4})")

    /** Reads an agenda page: day headings (dd/MM/yyyy) followed by table rows with Hora, Deporte, Competición, Evento and links. */
    fun parse(page: String): List<AgendaEvent> {
        if (!page.contains("fecha", true) || !page.contains("Hora", true)) return emptyList()
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT)
        val out = mutableListOf<AgendaEvent>()
        var day: String? = null
        val tokens = Regex("<h2[^>]*class=['\"]fecha['\"][^>]*>.*?</h2>|<tr\\b.*?</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (m in tokens.findAll(page)) {
            val chunk = m.value
            if (chunk.startsWith("<h2", true)) {
                DATE.find(StreamImporter.plain(chunk))?.let { d -> day = "%02d/%02d/%s".format(d.groupValues[1].toInt(), d.groupValues[2].toInt(), d.groupValues[3]) }
                continue
            }
            val anchors = StreamImporter.ANCHOR.findAll(chunk).toList()
            val date = day ?: continue
            if (anchors.isEmpty() && !chunk.contains("data-label=\"Hora\"", true) && !chunk.contains("data-label='Hora'", true)) continue
            fun cell(label: String) = Regex("<td[^>]*data-label=['\"]$label['\"][^>]*>(.*?)</td>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(chunk)?.groupValues?.get(1)?.let { StreamImporter.plain(it) }.orEmpty()
            val time = Regex("\\d{1,2}:\\d{2}").find(cell("Hora"))?.value ?: continue
            val start = runCatching { fmt.parse("$date $time")!!.time }.getOrNull() ?: continue
            var links = anchors.map { a ->
                val label = StreamImporter.plain(a.groupValues[2])
                AgendaLink(a.groupValues[1].lowercase(), label.substringBefore("-->").trim().ifBlank { label }, label.substringAfter("-->", "").trim())
            }.distinctBy { it.id }
            val names = Regex("data-elcano-canales=\"([^\"]*)\"").find(chunk)?.groupValues?.get(1)
                ?.let { StreamImporter.plain(it).removeSurrounding("[", "]") }?.split(Regex("\",\\s*\""))
                ?.map { it.trim().trim('"', ' ') }?.filter { it.isNotBlank() }
                ?: cell("Canales").split(",").map { it.trim() }.filter { it.isNotBlank() }
            if (links.isEmpty()) {
                // an event the page lists without playable links: keep its channels, shown but not playable
                links = names.distinct().map { AgendaLink("", it, "") }
            }
            out += AgendaEvent(start, cell("Deporte"), cell("Competici[oó]n"), cell("Evento"), links, names.distinct())
        }
        return out
    }
}
