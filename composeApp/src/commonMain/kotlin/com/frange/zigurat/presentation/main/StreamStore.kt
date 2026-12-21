package com.frange.zigurat.presentation.main

import com.frange.zigurat.shared.domain.model.StreamItem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@kotlinx.serialization.Serializable
data class UiPrefs(
    val tab: Int = 0,
    val expanded: List<String> = emptyList(),
    val ignoredUpdate: String = "",
    /** Home server (e.g. a Raspberry Pi) that stores the shared channel list. */
    val serverHost: String = "192.168.1.7",
    val autoSync: Boolean = true,
    /** Hash of the last server list that was applied, so unchanged lists do not overwrite local edits. */
    val lastRemoteHash: String = "",
    /** Lets the engine accept connections from the home network so a TV can fetch the stream. */
    val castEnabled: Boolean = false,
    val language: String = "es",
    /** Seconds of video the player keeps in hand; "auto" raises it when playback keeps stalling. */
    val bufferSeconds: Int = 3,
    val autoBuffer: Boolean = true,
    /** When the server's list was last uploaded (epoch ms); 0 while unknown. */
    val remoteUpdatedAt: Long = 0,
    /** Width of the channel list on wide screens, in dp. */
    val sidebarWidth: Int = 340,
    /** Seconds of reserve when the app re-streams a video to a TV. */
    val castBufferSeconds: Int = 15,
    /** Download new versions as soon as they are found (desktop). */
    val autoUpdate: Boolean = true,
    /** Test untried (and failed) links in the background; [autoCheckAt] is when that last ran. */
    val autoCheck: Boolean = true,
    val autoCheckAt: Long = 0,
    /** Asked before uploading the list to the server. */
    val uploadPassword: String = "mkmk",
    /** Web page (events agenda) that fills the "Ciriaco" group; that group is never touched by the server list. */
    val ciriacoUrl: String = ""
)

/** Name of the channel a link belongs to. */
val StreamItem.channelName: String get() = channel.ifBlank { name }

/** How many distinct channels (not links) a list holds. */
fun List<StreamItem>.channelCount(): Int = map { it.channelName.trim().lowercase() }.distinct().size

/** Local persistence for the channel library (favorites.json) and recents (recents.json). */
object StreamFavoritesManager {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Storage folder. Desktop uses `~/.zigurat`; Android must set this to its private files dir. */
    @Volatile
    var baseDir: File? = null

    /** Moves the data folder of the old app name (`~/.kmpacestream`) to the new one, once. */
    fun migrateLegacyDir() {
        if (baseDir != null) return
        try {
            val home = System.getProperty("user.home") ?: return
            val old = File(home, ".kmpacestream")
            val new = File(home, ".zigurat")
            if (old.isDirectory && !new.exists()) old.renameTo(new)
        } catch (_: Exception) {
        }
    }

    internal val appDir: File
        get() = (baseDir ?: File(System.getProperty("user.home") ?: ".", ".zigurat")).apply { mkdirs() }

    private val libraryFile get() = File(appDir, "favorites.json")
    private val recentsFile get() = File(appDir, "recents.json")

    fun loadFavorites(): List<StreamItem> = mergeDuplicates(load(libraryFile))
    fun saveFavorites(items: List<StreamItem>) = save(libraryFile, mergeDuplicates(items))
    /**
     * Keeps a single entry per content id (at the position of its first appearance), combining what the
     * copies know: favorite, group, logo, name, the green tick and the lowest failure count.
     */
    fun mergeDuplicates(items: List<StreamItem>): List<StreamItem> {
        if (items.size < 2) return items
        val byId = LinkedHashMap<String, StreamItem>()
        for (it in items) {
            val prev = byId[it.id]
            byId[it.id] = if (prev == null) it else prev.copy(
                name = if (prev.name.isBlank() || prev.name == prev.id) it.name else prev.name,
                isFavorite = prev.isFavorite || it.isFavorite,
                group = prev.group.ifBlank { it.group },
                logo = prev.logo.ifBlank { it.logo },
                channel = prev.channel.ifBlank { it.channel },
                verified = prev.verified || it.verified,
                failures = if (prev.verified || it.verified) 0 else minOf(prev.failures, it.failures),
                speed = maxOf(prev.speed, it.speed)
            )
        }
        return byId.values.toList()
    }

    fun loadRecents(): List<StreamItem> = load(recentsFile).distinctBy { it.id }.take(30)
    fun saveRecents(items: List<StreamItem>) = save(recentsFile, items.distinctBy { it.id }.take(30))

    private val groupsFile get() = File(appDir, "groups.json")

    /** User-created group names (kept even while empty). */
    fun loadGroups(): List<String> = try {
        if (groupsFile.exists()) json.decodeFromString(ListSerializer(kotlinx.serialization.serializer<String>()), groupsFile.readText())
        else emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    fun saveGroups(groups: List<String>) {
        try {
            groupsFile.writeText(json.encodeToString(ListSerializer(kotlinx.serialization.serializer<String>()), groups.distinct()))
        } catch (_: Exception) {
        }
    }

    fun cacheDir(): File = File(appDir, "logos").apply { mkdirs() }

    private val uiFile get() = File(appDir, "ui.json")

    fun loadUi(): UiPrefs = try {
        if (uiFile.exists()) json.decodeFromString(UiPrefs.serializer(), uiFile.readText()) else UiPrefs()
    } catch (_: Exception) {
        UiPrefs()
    }

    fun saveUi(prefs: UiPrefs) {
        try {
            uiFile.writeText(json.encodeToString(UiPrefs.serializer(), prefs))
        } catch (_: Exception) {
        }
    }

    private fun load(file: File): List<StreamItem> = try {
        if (file.exists()) json.decodeFromString(ListSerializer(StreamItem.serializer()), file.readText())
        else emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    private fun save(file: File, items: List<StreamItem>) {
        try {
            file.writeText(json.encodeToString(ListSerializer(StreamItem.serializer()), items))
        } catch (_: Exception) {
        }
    }
}
