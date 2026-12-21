package com.frange.zigurat.presentation.main

import com.frange.zigurat.shared.domain.model.StreamItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Detects Ace Stream channels in pasted text. Understands:
 *  - JSON (any nesting) whose objects carry a 40-hex `hash`/`id`/`content_id`/`infohash`/`url`
 *    plus optional `title`/`name`, `group`/`category` and `logo`/`icon`
 *  - M3U lists (`#EXTINF` + `acestream://<hash>`)
 *  - any other text containing `acestream://<hash>` links or bare 40-hex hashes
 */
object StreamImporter {
    private val HASH = Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{40}(?![0-9a-fA-F])")
    private val ID_KEYS = listOf("hash", "id", "content_id", "contentId", "infohash", "acestream", "url", "link")
    private val NAME_KEYS = listOf("title", "name", "label")
    private val GROUP_KEYS = listOf("group", "category", "group_title", "groupTitle")
    private val LOGO_KEYS = listOf("logo", "icon", "tvg_logo", "tvg-logo", "image")

    fun parse(text: String): List<StreamItem> {
        val input = text.trim()
        if (input.isEmpty()) return emptyList()
        val fromJson = runCatching { walk(Json.parseToJsonElement(input)) }.getOrDefault(emptyList())
        val items = fromJson.ifEmpty { eventPage(input) }.ifEmpty { parseLoose(input) }
        return StreamFavoritesManager.mergeDuplicates(items)
    }

    internal val ANCHOR = Regex("<a\\b[^>]*href=['\"]acestream://([0-9a-fA-F]{40})[^'\"]*['\"][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAGS = Regex("<[^>]+>")

    internal fun plain(html: String) = TAGS.replace(html, " ")
        .replace("&quot;", "\"").replace("&amp;", "&").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ").trim()

    /**
     * An events page (HTML table, one row per event, links like `<a href='acestream://ID'>Channel --> source</a>`):
     * the channel is what comes before the arrow; the link is named after the event and the source.
     */
    internal fun eventPage(input: String): List<StreamItem> {
        if (!input.contains("<a", ignoreCase = true) || !input.contains("acestream://", ignoreCase = true)) return emptyList()
        val out = mutableListOf<StreamItem>()
        for (row in input.split(Regex("<tr\\b", RegexOption.IGNORE_CASE))) {
            val anchors = ANCHOR.findAll(row).toList()
            if (anchors.isEmpty()) continue
            fun cell(label: String) = Regex("<td[^>]*data-label=['\"]$label['\"][^>]*>(.*?)</td>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(row)?.groupValues?.get(1)?.let { plain(it) }.orEmpty()
            val hora = cell("Hora")
            val evento = cell("Evento").ifBlank { cell("Competici[oó]n") }
            val title = listOf(hora, evento).filter { it.isNotBlank() }.joinToString(" ")
            for (a in anchors) {
                val label = plain(a.groupValues[2])
                val channel = label.substringBefore("-->").trim().ifBlank { label }
                val source = label.substringAfter("-->", "").trim()
                val name = listOf(title, source).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { channel }
                out += StreamItem(id = a.groupValues[1].lowercase(), name = name, channel = channel)
            }
        }
        return out
    }

    /** How many entries of [text] repeat a content id already present earlier in it. */
    fun countDuplicates(text: String): Int {
        val input = text.trim()
        if (input.isEmpty()) return 0
        val fromJson = runCatching { walk(Json.parseToJsonElement(input)) }.getOrDefault(emptyList())
        val all = fromJson.ifEmpty { parseLoose(input) }
        return all.size - all.map { it.id }.distinct().size
    }

    /** tdtchannels-style list: countries > ambits > channels > options (only HLS addresses are used). */
    private fun tdtChannels(root: JsonObject): List<StreamItem> {
        fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val out = mutableListOf<StreamItem>()
        (root["countries"] as? JsonArray)?.forEach { c ->
            ((c as? JsonObject)?.get("ambits") as? JsonArray)?.forEach { a ->
                val ambit = a as? JsonObject ?: return@forEach
                (ambit["channels"] as? JsonArray)?.forEach { ch ->
                    val chan = ch as? JsonObject ?: return@forEach
                    val name = str(chan, "name")
                    (chan["options"] as? JsonArray)?.forEach { op ->
                        val o = op as? JsonObject ?: return@forEach
                        val url = str(o, "url")
                        // templated addresses ([DEVICE_ID]...) are filled in when played
                        // some options are labelled "stream" but are plain .m3u8 playlists
                        if ((str(o, "format") == "m3u8" || looksLikeStream(url)) && url.startsWith("http") && name.isNotBlank())
                            out += StreamItem(id = url, name = name, channel = name, group = str(ambit, "name"), logo = str(chan, "logo"))
                    }
                }
            }
        }
        return out
    }

    private val URL = Regex("""https?://[^\s"'<>,]+""")

    /** A web address that is a video stream itself (HLS/DASH/TS/MP4 file), not a web page or an embedded player. */
    internal fun looksLikeStream(url: String): Boolean =
        url.substringBefore('?').let { it.endsWith(".m3u8") || it.endsWith(".mpd") || it.endsWith(".ts") || it.endsWith(".mp4") } ||
            url.contains(".m3u8?") || url.contains("/playlist.m3u8")

    /** A readable placeholder name for an address that comes without one: "host · last part". */
    internal fun nameFromUrl(url: String): String {
        val host = url.substringAfter("://").substringAfter('@').substringBefore('/').substringBefore(':').removePrefix("www.")
        val query = url.substringAfter('?', "").substringBefore('&').takeIf { it.isNotBlank() }
        val tail = url.substringBefore('?').substringAfter("://").substringAfter('/', "").trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }
        return listOfNotNull(host, query ?: tail).joinToString(" · ")
    }

    private fun walk(element: JsonElement): List<StreamItem> = when (element) {
        is JsonObject -> if ("countries" in element) tdtChannels(element) else walkObject(element)
        else -> walkOther(element)
    }

    private fun walkObject(element: JsonObject): List<StreamItem> = toItem(element)?.let { listOf(it) } ?: element.values.flatMap { walk(it) }

    private fun walkOther(element: JsonElement): List<StreamItem> = when (element) {
        is JsonArray -> element.flatMap { walk(it) }
        is JsonObject -> toItem(element)?.let { listOf(it) } ?: element.values.flatMap { walk(it) }
        is JsonPrimitive -> if (element.isString) {
            HASH.find(element.content)?.value?.lowercase()?.let { listOf(StreamItem(id = it, name = it)) }
                ?: emptyList()
        } else emptyList()
    }

    private fun toItem(obj: JsonObject): StreamItem? {
        fun str(keys: List<String>): String? = keys.firstNotNullOfOrNull { k ->
            (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
        }

        val id = ID_KEYS.firstNotNullOfOrNull { k ->
            (obj[k] as? JsonPrimitive)?.contentOrNull?.let { HASH.find(it)?.value }
        }?.lowercase()
            // web streams are exported with their address as `hash`: keep them as they are
            ?: listOf("hash", "id").firstNotNullOfOrNull { k ->
                (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            }
            ?: listOf("url", "link", "stream", "src", "m3u8").firstNotNullOfOrNull { k ->
                (obj[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.startsWith("http") && looksLikeStream(it) }
            }
            ?: return null
        return StreamItem(
            id = id,
            name = (str(NAME_KEYS) ?: str(listOf("channel")))?.trim() ?: id,
            channel = str(listOf("channel"))?.trim().orEmpty(),
            group = str(GROUP_KEYS)?.trim().orEmpty(),
            logo = str(LOGO_KEYS)?.trim().orEmpty(),
            isFavorite = (obj["favorite"] as? JsonPrimitive)?.contentOrNull == "true",
            verified = (obj["verified"] as? JsonPrimitive)?.contentOrNull == "true",
            failures = (obj["failures"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            speed = (obj["speed"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        )
    }

    private fun parseLoose(input: String): List<StreamItem> {
        val result = mutableListOf<StreamItem>()
        var extName: String? = null
        var extGroup = ""
        var extLogo = ""
        for (raw in input.lines()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                extName = line.substringAfterLast(",", "").trim().ifEmpty { null }
                extGroup = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                extLogo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                continue
            }
            if (line.startsWith("#")) continue
            // web streams: any address that is a stream, or whatever follows an #EXTINF line
            var rest = line
            val urls = URL.findAll(line).map { it.value.trimEnd(')', ']', '.', ';') }.filter {
                !it.startsWith("http") || !Regex("acestream|/ace/").containsMatchIn(it)
            }.filter { looksLikeStream(it) || (extName != null && it.startsWith("http")) }.toList()
            for (u in urls) {
                rest = rest.replace(u, " ")
                val label = rest.trim(' ', '-', ':', ',', '|', '=', ';', '\t').ifBlank { null }
                result += StreamItem(id = u, name = extName ?: label ?: nameFromUrl(u), group = extGroup, logo = extLogo)
                extName = null; extGroup = ""; extLogo = ""
            }
            for (m in HASH.findAll(rest)) {
                val id = m.value.lowercase()
                val tail = rest.replace(Regex("acestream://\\S*|https?://\\S*"), " ")
                    .replace(HASH, " ")
                    .trim(' ', '-', ':', ',', '|', '=', ';', '\t')
                result += StreamItem(id = id, name = extName ?: tail.ifBlank { id }, group = extGroup, logo = extLogo)
                extName = null
                extGroup = ""
                extLogo = ""
            }
        }
        return result
    }
}
