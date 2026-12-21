package com.frange.zigurat.presentation.main

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection
import java.net.URL

/** Reads and writes the shared channel list on a home server (see /server in the repository). */
object LibrarySync {
    const val DEFAULT_PORT = 8787

    /** Accepts `192.168.1.7`, `192.168.1.7:9000` or a full URL; returns the library URL or null if blank. */
    fun urlFor(input: String): String? {
        val t = input.trim()
        if (t.isBlank()) return null
        var u = if (t.contains("://")) t else "http://$t"
        val hostPart = u.substringAfter("://").substringBefore("/")
        if (!hostPart.contains(":")) u = u.replaceFirst(hostPart, "$hostPart:$DEFAULT_PORT")
        return if (u.substringAfter("://").contains("/")) u else "$u/library.json"
    }

    /** Appends the real reason of a failed server call to ~/.zigurat/events.log (the screen only shows a short message). */
    private fun logFailure(what: String, input: String, e: Throwable) {
        runCatching {
            val f = java.io.File(StreamFavoritesManager.appDir, "events.log")
            if (f.length() > 200_000) f.writeText("")
            f.appendText("${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(java.util.Date())} server $what ${urlFor(input)} -> ${e.javaClass.name}: ${e.message}\n")
        }
    }

    /** Downloads the list. Fails (without side effects) when the server is not reachable. */
    suspend fun fetch(input: String): kotlin.Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = urlFor(input) ?: error(t("srv_no_address"))
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 2500
            c.readTimeout = 5000
            try {
                if (c.responseCode !in 200..299) error(t("srv_responded", c.responseCode))
                c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }.onFailure { logFailure("GET", input, it) }
    }

    suspend fun push(input: String, json: String): kotlin.Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = urlFor(input) ?: error(t("srv_no_address"))
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 2500
            c.readTimeout = 5000
            c.requestMethod = "PUT"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            try {
                c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                if (c.responseCode !in 200..299) error(t("srv_responded", c.responseCode))
            } finally {
                c.disconnect()
            }
        }.onFailure { logFailure("PUT", input, it) }
    }

    /** Group names in the order stored in an exported list (empty if the file has no `groups`). */
    fun groupOrder(json: String): List<String> = try {
        val arr = Json.parseToJsonElement(json).jsonObject["groups"] as? JsonArray
        arr.orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) {
        emptyList()
    }

    /** When the list was uploaded (epoch ms), or null for lists saved by versions that did not record it. */
    fun updatedAt(json: String): Long? = try {
        (Json.parseToJsonElement(json).jsonObject["updated"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
    } catch (_: Exception) {
        null
    }

    /** Date and time in the device's own format and time zone, e.g. "07/12/2026 18:32". */
    fun formatDate(ms: Long): String =
        if (ms <= 0) "" else java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))

    fun fingerprint(json: String): String = json.hashCode().toString() + ":" + json.length
}
