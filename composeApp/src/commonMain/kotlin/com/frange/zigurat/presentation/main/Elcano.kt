package com.frange.zigurat.presentation.main

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection
import java.net.URL

internal fun httpGet(url: String, readMs: Int = 90_000): String? = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 20_000; c.readTimeout = readMs
    c.setRequestProperty("User-Agent", "Mozilla/5.0")
    try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}.getOrNull()

/**
 * Some agenda pages add part of their links in the browser: a script fetches a list of titles and hashes from a service
 * and matches it to each event's channels with a rules file and an equivalences file. This does the same matching here.
 */
class Elcano(private val dictionary: Map<String, List<AgendaLink>>, private val equivalences: Map<String, List<String>>) {

    /** Links for the channels an event declares. */
    fun linksFor(channels: List<String>): List<AgendaLink> = channels.flatMap { c ->
        (equivalences[c] ?: listOf(c)).flatMap { dictionary[it].orEmpty() }
    }.distinctBy { it.id }

    /** Adds those links to every event (the ones it already has stay first); placeholders without a link give way to them. */
    fun extend(events: List<AgendaEvent>): List<AgendaEvent> = events.map { e ->
        val extra = linksFor(e.declared)
        if (extra.isEmpty()) e
        else e.copy(links = (e.links.filter { it.id.isNotBlank() } + extra).distinctBy { it.id })
    }

    companion object {
        private fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.contentOrNull

        /** The rules file: `Name:regex` per line, `#` and `//` for comments. */
        fun rules(text: String): List<Pair<String, Regex>> = text.lines().mapNotNull { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@mapNotNull null
            val sep = line.indexOf(':')
            if (sep == -1) return@mapNotNull null
            val name = line.substring(0, sep).trim()
            val pattern = line.substring(sep + 1).trim().replace(Regex("^\\(\\?i\\)"), "")
            if (name.isEmpty() || pattern.isEmpty()) return@mapNotNull null
            runCatching { name to Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
        }

        /** The equivalences file plus the numbered-category rules the page's script applies. */
        fun equivalences(json: String): Map<String, List<String>> {
            val root = Json.parseToJsonElement(json).jsonObject
            val out = LinkedHashMap<String, List<String>>()
            (root["equivalencias_canales"] as? JsonObject)?.forEach { (k, v) ->
                out[k] = when (v) { is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }; is JsonPrimitive -> listOfNotNull(v.contentOrNull); else -> emptyList() }
            }
            (root["categorias_numeradas"] as? JsonObject)?.forEach { (cat, v) ->
                val eq = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
                fun put(k: String, vararg values: String) { out[k] = values.toList() }
                when (cat) {
                    "Eleven Sports" -> {
                        for (i in 1..6) put("$cat $i PL", "$eq $i HD")
                        out["$cat 1 PL"] = out["$cat 1 PL"].orEmpty() + "$eq 1 4K"
                    }
                    "TNT Sports" -> { put(cat, eq); for (i in 1..4) put("$cat $i", "$eq $i") }
                    "beIN SPORTS HD" -> for (i in 1..19) put("beIN SPORTS $i TR", "beIN SPORTS HD $i")
                    "BeIN Sports" -> for (i in 1..19) put("beIN SPORTS $i FR", "FR | beIN SPORTS $i")
                    "Ziggo Sport" -> { put(cat, eq); put("$cat 1", eq); for (i in 2..4) put("$cat $i", "$eq $i") }
                    "DAZN" -> for (i in 1..19) { put("$cat $i PT", "Eleven Sports $i"); put("$cat $i DE", "DAZN $i Bar HD") }
                    "Sport TV" -> { for (i in 1..7) put("$cat $i PT", "PT | $cat $i"); put("$cat + PT", "PT | $cat +") }
                    else -> { put(cat, eq); for (i in 2..18) put("$cat $i", "$eq $i") }
                }
            }
            return out
        }

        /** Titles and hashes from the service, filed under the first rule each title matches. */
        fun dictionary(serviceJson: String, rules: List<Pair<String, Regex>>): Map<String, List<AgendaLink>> {
            val out = LinkedHashMap<String, MutableList<AgendaLink>>()
            val hashes = (Json.parseToJsonElement(serviceJson).jsonObject["hashes"] as? JsonArray).orEmpty()
            for (el in hashes) {
                val o = el as? JsonObject ?: continue
                val title = str(o, "title") ?: continue
                val hash = str(o, "hash") ?: continue
                val rule = rules.firstOrNull { it.second.containsMatchIn(title) } ?: continue
                val list = out.getOrPut(rule.first) { mutableListOf() }
                if (list.none { it.id == hash }) list += AgendaLink(hash.lowercase(), title, "Elcano")
            }
            return out
        }

        /** Looks in the page's own scripts for the service, rules and equivalences addresses and downloads them; null if the page has none. */
        fun load(pageUrl: String, page: String): Elcano? {
            if (!page.contains("data-elcano-canales")) return null
            val base = URL(pageUrl)
            fun abs(ref: String) = URL(base, ref).toString()
            val scripts = Regex("<script[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).findAll(page).map { it.groupValues[1] }
                .filter { !it.startsWith("http") }.mapNotNull { httpGet(abs(it), 30_000) }.toList()
            fun find(re: String) = scripts.firstNotNullOfOrNull { Regex(re).find(it)?.groupValues?.get(1) }
            val service = find("URL_WORKER\\s*=\\s*\"([^\"]+)\"") ?: return null
            val mapFile = find("URL_MAPA\\s*=\\s*\"([^\"]+)\"") ?: "canales_map_elcano.txt"
            val eqFile = find("fetch\\(\"([^\"]*equivalencias[^\"]*)\"") ?: "equivalencias.json"
            val serviceJson = httpGet(service, 40_000) ?: return null
            val rules = rules(httpGet(abs(mapFile), 30_000) ?: return null)
            val eq = runCatching { equivalences(httpGet(abs(eqFile), 30_000) ?: "{}") }.getOrDefault(emptyMap())
            return Elcano(dictionary(serviceJson, rules), eq)
        }
    }
}
