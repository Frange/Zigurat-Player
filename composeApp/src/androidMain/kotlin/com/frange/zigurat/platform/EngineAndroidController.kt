package com.frange.zigurat.platform

import android.content.Context
import android.util.Log
import com.frange.zigurat.shared.domain.model.StreamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class EngineAndroidController(private val context: Context) {

    companion object {
        private const val TAG = "EngineController"
        private const val DEFAULT_PORT = 6878 // Puerto HTTP estándar del motor de Ace Stream
        private const val SID = "zigurat-client"
        private const val PRODUCT_KEY = "zigurat-client"
    }

    /**
     * Despierta el motor de Ace Stream en segundo plano mediante un Foreground Service
     * y solicita la sesión de reproducción por HTTP local.
     */
    suspend fun startSession(contentId: String, preferPlain: Boolean = false): Result<StreamInfo> {
        val cleanId = extractContentId(contentId)
        if (cleanId.isBlank()) {
            return Result.failure(Exception("Content ID vacío"))
        }

        return withContext(Dispatchers.IO) {
            try {
                // 1. Start the bundled Outpace engine and wait until its HTTP API answers
                OutpaceEngineService.start(context)
                if (!waitForEngine()) {
                    return@withContext Result.failure(Exception("Engine did not start (refused)"))
                }

                // 2. HLS session first (enables rewind); if the engine refuses it, the plain MPEG-TS stream,
                //    the same order the desktop app follows
                if (preferPlain) {
                    val ts = request(cleanId, "getstream")
                    if (ts.isSuccess) ts else request(cleanId, "manifest.m3u8")
                } else {
                    val hls = request(cleanId, "manifest.m3u8")
                    if (hls.isSuccess) hls else request(cleanId, "getstream").let { ts -> if (ts.isSuccess) ts else hls }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error startSession", e)
                Result.failure(e)
            }
        }
    }

    private fun request(cleanId: String, path: String): Result<StreamInfo> {
            try {
                val encodedContentId = URLEncoder.encode(cleanId, "UTF-8")
                val requestUrl = "http://127.0.0.1:$DEFAULT_PORT/ace/$path" +
                        "?sid=$SID" +
                        "&product_key=$PRODUCT_KEY" +
                        "&format=json" +
                        "&id=$encodedContentId"

                Log.d(TAG, "Start session: $requestUrl")

                val connection = URL(requestUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = true

                val responseCode = connection.responseCode
                val inputStream = if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val responseBody = inputStream?.bufferedReader()?.use { it.readText() } ?: ""
                connection.disconnect()

                Log.d(TAG, "Engine response: $responseBody")

                if (responseCode !in 200..299) {
                    return Result.failure(
                        Exception("Engine HTTP $responseCode: $responseBody")
                    )
                }

                val json = JSONObject(responseBody)
                val error = if (json.has("error") && !json.isNull("error")) {
                    json.optString("error")
                } else {
                    null
                }

                if (!error.isNullOrBlank()) {
                    return Result.failure(Exception("Engine error: $error"))
                }

                val response = json.optJSONObject("response") ?: return Result.failure(
                    Exception("Engine no devolvió response")
                )

                val playbackUrl = response.optString("playback_url", "")
                if (playbackUrl.isBlank()) {
                    return Result.failure(Exception("Engine no devolvió playback_url"))
                }

                Log.d(TAG, "Playback URL: $playbackUrl")
                return Result.success(
                    StreamInfo(
                        playbackUrl = playbackUrl,
                        statUrl = response.optString("stat_url", "").ifBlank { null },
                        commandUrl = response.optString("command_url", "").ifBlank { null }
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Engine request failed: $path", e)
                return Result.failure(e)
            }
    }

    private suspend fun waitForEngine(timeoutMs: Long = 15_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                val c = URL("http://127.0.0.1:$DEFAULT_PORT/healthz").openConnection() as HttpURLConnection
                c.connectTimeout = 1000
                c.readTimeout = 1000
                val ok = c.responseCode == 200
                c.disconnect()
                if (ok) return true
            } catch (_: Exception) {
            }
            kotlinx.coroutines.delay(300)
        }
        return false
    }

    fun extractContentId(value: String): String {
        val input = value.trim()
        if (input.startsWith("acestream://")) {
            return input
                .removePrefix("acestream://")
                .substringBefore("?")
                .substringBefore("/")
                .trim()
        }

        if (input.startsWith("acestream:") && input.contains("content_id=")) {
            return input
                .substringAfter("content_id=")
                .substringBefore("&")
                .trim()
        }

        return input
    }

}