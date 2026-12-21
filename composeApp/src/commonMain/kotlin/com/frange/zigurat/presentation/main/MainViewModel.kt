package com.frange.zigurat.presentation.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frange.zigurat.shared.domain.core.Result
import com.frange.zigurat.shared.domain.model.EngineStats
import com.frange.zigurat.shared.domain.repository.EngineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URL

/** [MainViewModel.probe] could not test the link (engine not answering): says nothing about the link. */
const val PROBE_UNKNOWN = -1

class MainViewModel(
    private val engineRepository: EngineRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<MainUiState>(MainUiState.Idle)
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val primary = StreamSession(viewModelScope) { url ->
        val cur = _uiState.value as? MainUiState.Playing
        if (cur != null) _uiState.value = cur.copy(streamUrl = url)
    }
    val stats: StateFlow<EngineStats> = primary.stats
    val timeshift: StateFlow<TimeshiftUiState> = primary.timeshift

    private val _engineUp = MutableStateFlow(true)
    /** Whether the local engine answered its health check when the current stream was requested. */
    val engineUp: StateFlow<Boolean> = _engineUp.asStateFlow()

    /** The second channel shown next to the main one. */
    data class SecondaryState(val id: String, val url: String? = null, val loading: Boolean = true, val error: Boolean = false)

    private val _secondary = MutableStateFlow<SecondaryState?>(null)
    val secondary: StateFlow<SecondaryState?> = _secondary.asStateFlow()

    private val secondarySession = StreamSession(viewModelScope) { url ->
        _secondary.value = _secondary.value?.copy(url = url)
    }
    val secondaryStats: StateFlow<EngineStats> = secondarySession.stats
    val secondaryTimeshift: StateFlow<TimeshiftUiState> = secondarySession.timeshift

    fun playSecondary(contentId: String) {
        if (contentId.isBlank()) return
        stopSecondary()
        if (isDirectUrl(contentId)) { _secondary.value = SecondaryState(contentId, resolveStreamUrl(contentId), loading = false); return }
        _secondary.value = SecondaryState(contentId)
        viewModelScope.launch {
            val result = engineRepository.getStreamUrl(contentId.trim(), contentId.trim() in plainOnly)
            // Ignore the answer if the user closed or replaced the second channel meanwhile
            if (_secondary.value?.id != contentId || _secondary.value?.loading != true) return@launch
            when (result) {
                is Result.Success -> {
                    secondarySession.start(result.data.statUrl, result.data.commandUrl)
                    _secondary.value = SecondaryState(contentId, result.data.playbackUrl, loading = false)
                }
                is Result.Error -> _secondary.value = SecondaryState(contentId, null, loading = false, error = true)
            }
        }
    }

    fun stopSecondary() {
        secondarySession.stop()
        _secondary.value = null
    }

    fun seekSecondary(ms: Long) = secondarySession.seekTo(ms)
    fun skipSecondary(ms: Long) = secondarySession.skipBy(ms)
    fun goLiveSecondary() = secondarySession.goLive()

    /** Streams whose HLS playlist the engine never served: they are asked for as plain MPEG-TS from now on (remembered). */
    private val plainFile get() = java.io.File(StreamFavoritesManager.appDir, "plain-streams.txt")
    private val plainOnly: MutableSet<String> by lazy { runCatching { plainFile.readLines().filter { it.isNotBlank() }.toMutableSet() }.getOrDefault(mutableSetOf()) }

    fun isPlainOnly(id: String) = id.trim() in plainOnly

    fun usePlainStream(id: String) {
        if (plainOnly.add(id.trim())) runCatching { plainFile.writeText(plainOnly.joinToString("\n")) }
    }

    fun playContent(contentId: String) {
        if (contentId.isBlank()) return
        stopSession()
        if (isDirectUrl(contentId)) {
            // plain stream address: no engine involved
            loadJob?.cancel()
            _engineUp.value = true
            // pass through "loading" so asking for the same address again really restarts the player
            loadJob = viewModelScope.launch {
                _uiState.value = MainUiState.Loading
                delay(250)
                _uiState.value = MainUiState.Playing(resolveStreamUrl(contentId), null, null)
            }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = MainUiState.Loading
            _engineUp.value = engineHealthy()
            // The engine may be (re)starting: give it a few seconds before asking for the stream
            var waited = 0
            while (!_engineUp.value && waited < 12_000) {
                delay(500)
                waited += 500
                _engineUp.value = engineHealthy()
            }
            when (val result = engineRepository.getStreamUrl(contentId.trim(), contentId.trim() in plainOnly)) {
                is Result.Success -> {
                    val info = result.data
                    _uiState.value = MainUiState.Playing(info.playbackUrl, info.statUrl, info.commandUrl)
                    primary.start(info.statUrl, info.commandUrl)
                }
                is Result.Error -> _uiState.value = MainUiState.Error(result.error)
            }
        }
    }

    /**
     * Checks a link without showing any video: asks the engine for the stream and waits (~22 s) for real data to
     * arrive, then closes the session. Returns the speed seen (kbps, at least 1), null when no data came (dead),
     * or [PROBE_UNKNOWN] when the engine could not be asked at all.
     */
    suspend fun probe(contentId: String): Int? {
        if (isDirectUrl(contentId)) return withContext(Dispatchers.IO) {
            // Web streams often fail on a first try and answer on the next: three tries before judging.
            // A server that answers with an error is a dead link; no answer at all (network hiccup) says nothing.
            var answered = false
            repeat(3) { attempt ->
                try {
                    val c = URL(resolveStreamUrl(contentId)).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 6000; c.readTimeout = 10000
                    c.setRequestProperty("User-Agent", "Mozilla/5.0")
                    c.setRequestProperty("Accept-Encoding", "identity")
                    val code = c.responseCode
                    answered = true
                    val ok = code in 200..299 && c.inputStream.use { it.read(ByteArray(2048)) > 0 }
                    c.disconnect()
                    if (ok) return@withContext 1
                } catch (_: Exception) {
                }
                if (attempt < 2) delay(2500)
            }
            if (answered) null else PROBE_UNKNOWN
        }
        // On Android the engine starts on demand, so ask first and judge afterwards
        val info = (engineRepository.getStreamUrl(contentId.trim()) as? Result.Success)?.data
            ?: return if (engineHealthy()) null else PROBE_UNKNOWN
        val client = info.commandUrl?.let { TimeshiftClient(it) }
        try {
            val stat = info.statUrl ?: return PROBE_UNKNOWN
            // The engine reports "dl" for anything it accepts, and a channel that is off the air still reports the old
            // data it held: only data that keeps arriving counts (speed, or bytes growing after the first sample).
            var base = -1.0
            var dataAt = -1
            var best = 0
            var answered = false
            repeat(22) { i ->
                val speed = withContext(Dispatchers.IO) {
                    try {
                        val c = URL(stat).openConnection().apply { connectTimeout = 1500; readTimeout = 1500 }
                        val r = Json.parseToJsonElement(c.getInputStream().bufferedReader().use { it.readText() })
                            .jsonObject["response"] as? JsonObject
                        fun num(k: String) = (r?.get(k) as? JsonPrimitive)?.doubleOrNull ?: 0.0
                        if (r != null) answered = true
                        val got = num("downloaded")
                        if (got > 0 && base < 0) base = got
                        if (got > 0 && (num("speed_down") >= 1 || got - base > 100_000)) num("speed_down").toInt().coerceAtLeast(1) else -1
                    } catch (_: Exception) { -1 }
                }
                if (speed >= 0) { if (dataAt < 0) dataAt = i; best = maxOf(best, speed) }
                // once data flows, sample a couple more seconds to get a real speed
                if (dataAt >= 0 && i - dataAt >= 2) return best
                delay(1000)
            }
            return when {
                dataAt >= 0 -> best
                answered -> null
                else -> PROBE_UNKNOWN
            }
        } finally {
            if (client != null) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { client.stop() }
        }
    }

    private suspend fun engineHealthy(): Boolean = withContext(Dispatchers.IO) {
        try {
            val c = URL("http://127.0.0.1:6878/healthz").openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 800
            c.readTimeout = 800
            val ok = c.responseCode == 200
            c.disconnect()
            ok
        } catch (_: Exception) {
            false
        }
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun stopPlayback() {
        loadJob?.cancel()
        loadJob = null
        stopSession()
        _uiState.value = MainUiState.Idle
    }

    private fun stopSession() {
        primary.stop()
    }

    fun seekTo(positionMs: Long) = primary.seekTo(positionMs)
    fun skipBy(deltaMs: Long) = primary.skipBy(deltaMs)
    fun goLive() = primary.goLive()

    override fun onCleared() {
        primary.stopBlocking()
        secondarySession.stopBlocking()
        super.onCleared()
    }
}
