@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.frange.zigurat.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frange.zigurat.presentation.components.AppIcons
import com.frange.zigurat.presentation.components.PlayerHealth
import com.frange.zigurat.presentation.components.VideoPlayer
import com.frange.zigurat.shared.domain.core.toUiText
import com.frange.zigurat.shared.domain.model.StreamItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

private val Accent = Color(0xFF4C8DFF)
private val Gold = Color(0xFFFFC53D)
private val VerifiedGreen = Color(0xFF3DDC84)
private val FailRed = Color(0xFFFF5C6C)

/** Centers text inside its line box so text and icons share the same optical center in rows. */
private val CenteredLines = androidx.compose.ui.text.style.LineHeightStyle(
    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
)

private val AppTypography = Typography().let { t ->
    Typography(
        bodyLarge = t.bodyLarge.copy(lineHeightStyle = CenteredLines),
        bodyMedium = t.bodyMedium.copy(lineHeightStyle = CenteredLines),
        bodySmall = t.bodySmall.copy(lineHeightStyle = CenteredLines),
        labelLarge = t.labelLarge.copy(lineHeightStyle = CenteredLines),
        labelMedium = t.labelMedium.copy(lineHeightStyle = CenteredLines),
        labelSmall = t.labelSmall.copy(lineHeightStyle = CenteredLines),
        titleLarge = t.titleLarge.copy(lineHeightStyle = CenteredLines),
        titleMedium = t.titleMedium.copy(lineHeightStyle = CenteredLines),
        titleSmall = t.titleSmall.copy(lineHeightStyle = CenteredLines)
    )
}

private val AppColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1B2F5E),
    onPrimaryContainer = Color(0xFFB6D0FF),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFECEEF3),
    surface = Color(0xFF161920),
    onSurface = Color(0xFFECEEF3),
    surfaceVariant = Color(0xFF12141A),
    onSurfaceVariant = Color(0xFF8E94A3),
    outline = Color(0xFF2A2E38),
    error = Color(0xFFFF6B7A)
)

/**
 * Combines the "worked / failed" state of an incoming item with the local one: when the incoming item
 * carries a result (verified or failures) it wins, otherwise the local result is kept.
 */
private fun mergeFlags(incoming: StreamItem, local: StreamItem?): StreamItem =
    if (incoming.verified || incoming.failures > 0 || local == null) incoming
    else incoming.copy(verified = local.verified, failures = local.failures, speed = maxOf(incoming.speed, local.speed))

private fun getInitialStreamList(): List<StreamItem> = StreamFavoritesManager.loadFavorites()

private val HASH_40 = Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{40}(?![0-9a-fA-F])")

/** A plain stream address (HLS...) instead of an Ace Stream content id. */
/** Name of the group fed only by its own web agenda. */
internal const val CIRIACO = "Ciriaco"

internal fun isDirectUrl(id: String) = id.startsWith("http://") || id.startsWith("https://")

/** Fills the ad/device placeholders of templated addresses (`[DEVICE_ID]`, `[LMT]`...) the way a web player would. */
internal fun resolveStreamUrl(url: String): String = Regex("\\[([A-Z_]+)]").replace(url.trim()) {
    when (it.groupValues[1]) {
        "DEVICE_ID" -> java.util.UUID.randomUUID().toString()
        "LMT", "DNS" -> "0"
        "US_PRIVACY" -> "1---"
        else -> ""
    }
}

/** Extracts the content id from `acestream://<id>`, `acestream:?content_id=<id>` or a bare id. */
internal fun cleanContentId(rawId: String): String {
    val t = rawId.trim()
    if (isDirectUrl(t)) return t
    HASH_40.find(t)?.let { return it.value.lowercase() }
    return t.removePrefix("acestream://").removePrefix("ACESTREAM://").substringBefore("?").substringBefore("/").trim()
}

/** Round avatar with the channel initials, colored from its group/name. */
@Composable
fun ChannelAvatar(item: StreamItem, size: Int = 40) {
    val palette = listOf(0xFF4C8DFF, 0xFF8B5CF6, 0xFF14B8A6, 0xFFF97316, 0xFFEC4899, 0xFF22C55E, 0xFFEAB308, 0xFF06B6D4)
    val seed = (item.group.ifBlank { item.name }).hashCode().let { if (it < 0) -it else it }
    val color = Color(palette[seed % palette.size])
    val initials = item.name.split(' ', '+').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    val logo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item.logo) {
        value = if (item.logo.isBlank()) null else LogoLoader.load(item.logo)
    }
    val darkBackdrop = remember(logo) { logo?.let { LogoLoader.needsDarkBackdrop(it) } == true }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(
            when {
                logo == null -> color.copy(alpha = 0.22f)
                darkBackdrop -> Color(0xFF0B0C10)
                else -> Color.White.copy(alpha = 0.92f)
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        val img = logo
        if (img != null) {
            androidx.compose.foundation.Image(
                bitmap = img, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding((size * 0.14f).dp)
            )
        } else {
            Text(initials, color = color, fontWeight = FontWeight.Bold, fontSize = (size * 0.36f).sp)
        }
    }
}

@Composable
fun MainScreen(
    viewModel: MainViewModel = koinViewModel(),
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {}
) {
    MaterialTheme(colorScheme = AppColors, typography = AppTypography) {
        // Text outside a Surface otherwise falls back to black (unreadable on the dark background)
        CompositionLocalProvider(LocalContentColor provides AppColors.onBackground) {
            MainScreenContent(viewModel, isFullscreen, onToggleFullscreen)
        }
    }
}

@Composable
private fun MainScreenContent(
    viewModel: MainViewModel,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit
) {
        val uiState by viewModel.uiState.collectAsState()
        val timeshift by viewModel.timeshift.collectAsState()
        val stats by viewModel.stats.collectAsState()
        val engineUp by viewModel.engineUp.collectAsState()
        val secondary by viewModel.secondary.collectAsState()
        val secondaryTimeshift by viewModel.secondaryTimeshift.collectAsState()
        val secondaryStats by viewModel.secondaryStats.collectAsState()
        var secondaryHealth by remember { mutableStateOf(PlayerHealth()) }
        var secondaryRendered by remember { mutableStateOf(false) }
        var secondaryStartedAt by remember { mutableLongStateOf(0L) }
        LaunchedEffect(secondary?.id) { secondaryRendered = false; secondaryHealth = PlayerHealth(); secondaryStartedAt = System.currentTimeMillis() }

        // Links are always filed under their channel (variants, quality tags and "Opción N" folded together)
        var library by remember { mutableStateOf(ChannelOrganizer.organize(getInitialStreamList()).items) }
        LaunchedEffect(Unit) { StreamFavoritesManager.saveFavorites(library) }
        var recents by remember { mutableStateOf(StreamFavoritesManager.loadRecents()) }
        var currentId by remember { mutableStateOf("") }
        var pendingRecent by remember { mutableStateOf<StreamItem?>(null) }
        var quickInput by remember { mutableStateOf("") }
        val initialUi = remember { StreamFavoritesManager.loadUi().also { I18n.lang = it.language } }
        // 0 channels, 1 recents, 2 Ciriaco agenda (shown first; the app opens on it once it has an address)
        var tab by remember { mutableIntStateOf(if (initialUi.ciriacoUrl.isNotBlank()) 2 else initialUi.tab.coerceIn(0, 2)) }
        var expanded by remember { mutableStateOf(initialUi.expanded.toSet()) }
        var ignoredUpdate by remember { mutableStateOf(initialUi.ignoredUpdate) }
        var serverHost by remember { mutableStateOf(initialUi.serverHost) }
        var autoSync by remember { mutableStateOf(initialUi.autoSync) }
        var lastRemoteHash by remember { mutableStateOf(initialUi.lastRemoteHash) }
        var syncStatus by remember { mutableStateOf("") }
        var remoteUpdatedAt by remember { mutableStateOf(initialUi.remoteUpdatedAt) }
        var sidebarWidth by remember { mutableStateOf(initialUi.sidebarWidth.coerceIn(260, 800)) }
        // Programme guide: loaded from the cache or the internet in the background, matched to channels by name
        var epg by remember { mutableStateOf(Epg.EMPTY) }
        var epgNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val epgClock = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
        LaunchedEffect(Unit) {
            // the compact copy of the last guide shows at once; the full guides are then refreshed in the background
            Epg.loadQuick()?.let { epg = it }
            while (true) {
                epg = Epg.load().takeUnless { it.isEmpty } ?: epg
                repeat(24) { kotlinx.coroutines.delay(30 * 60_000L); epgNow = System.currentTimeMillis() }
            }
        }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000L); epgNow = System.currentTimeMillis() } }
        var castBuffer by remember { mutableStateOf(initialUi.castBufferSeconds.coerceIn(3, 60)) }
        var autoUpdate by remember { mutableStateOf(initialUi.autoUpdate) }
        var autoCheck by remember { mutableStateOf(initialUi.autoCheck) }
        var autoCheckAt by remember { mutableStateOf(initialUi.autoCheckAt) }
        var uploadPassword by remember { mutableStateOf(initialUi.uploadPassword) }
        var updateProgress by remember { mutableStateOf<Int?>(null) }
        var updateReady by remember { mutableStateOf<String?>(null) }
        var updateError by remember { mutableStateOf<String?>(null) }
        var syncBusy by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        var castEnabled by remember { mutableStateOf(initialUi.castEnabled) }
        var appliedCast by remember { mutableStateOf(initialUi.castEnabled) }
        var language by remember { mutableStateOf(initialUi.language) }
        var bufferSeconds by remember { mutableIntStateOf(initialUi.bufferSeconds.coerceIn(1, 60)) }
        var autoBuffer by remember { mutableStateOf(initialUi.autoBuffer) }
        // While true, the next channel tapped in the list becomes video 2 instead of replacing video 1
        var pickingSecond by remember { mutableStateOf(false) }
        var health by remember { mutableStateOf(PlayerHealth()) }
        val stallTimes = remember { mutableListOf<Long>() }
        LaunchedEffect(health.stalls) {
            // Auto mode: three stalls within 90 s means the buffer is too small, so step it up
            if (health.stalls == 0) { stallTimes.clear(); return@LaunchedEffect }
            val now = System.currentTimeMillis()
            stallTimes.add(now)
            stallTimes.removeAll { now - it > 90_000 }
            if (autoBuffer && stallTimes.size >= 3 && bufferSeconds < 30) {
                bufferSeconds = listOf(3, 6, 10, 15, 20, 30).firstOrNull { it > bufferSeconds } ?: 30
                stallTimes.clear()
            }
        }
        var showCast by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        var update by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateDialogOpen by remember { mutableStateOf(true) }
        var startedAt by remember { mutableLongStateOf(0L) }
        var everRendered by remember { mutableStateOf(false) }
        var attempt by remember { mutableIntStateOf(0) }
        var resultsTick by remember { mutableIntStateOf(0) }
        var reconnects by remember { mutableIntStateOf(0) }
        var lastReconnectAt by remember { mutableLongStateOf(0L) }
        var lostMessage by remember { mutableStateOf<String?>(null) }
        var failureCounted by remember { mutableStateOf(false) }
        var clockMs by remember { mutableLongStateOf(0L) }
        val updateAction = rememberUpdateAction()
        // Desktop: the app downloads the new version and swaps its own files; elsewhere the system installer is used
        val selfUpdate = remember { SelfUpdate.backend?.takeIf { it.supported() } }
        fun downloadUpdate(u: UpdateInfo) {
            val su = selfUpdate ?: return
            if (updateProgress != null || updateReady == u.version || u.downloadUrl == null) return
            updateProgress = 0; updateError = null
            scope.launch {
                val r = su.download(u) { updateProgress = it }
                updateProgress = null
                if (r.isSuccess) updateReady = u.version else updateError = r.exceptionOrNull()?.message ?: ""
            }
        }
        val startUpdate: (UpdateInfo) -> Unit = { u -> if (selfUpdate != null && u.downloadUrl != null) downloadUpdate(u) else updateAction(u) }
        var query by remember { mutableStateOf("") }
        var groupFilter by remember { mutableStateOf<String?>(null) }
        var showImport by remember { mutableStateOf(false) }
        var toEdit by remember { mutableStateOf<StreamItem?>(null) }
        var editName by remember { mutableStateOf("") }
        var editId by remember { mutableStateOf("") }
        var editGroup by remember { mutableStateOf("") }
        var mergeIds by remember { mutableStateOf<List<String>?>(null) }
        var mergeName by remember { mutableStateOf("") }
        var regroupIds by remember { mutableStateOf<List<String>?>(null) }
        var regroupName by remember { mutableStateOf("") }
        var editChan by remember { mutableStateOf<List<StreamItem>?>(null) }
        var editChanName by remember { mutableStateOf("") }
        var editChanLogo by remember { mutableStateOf("") }
        var editChanGroup by remember { mutableStateOf("") }
        var extraGroups by remember { mutableStateOf(StreamFavoritesManager.loadGroups()) }
        var ciriacoUrl by remember { mutableStateOf(initialUi.ciriacoUrl) }
        var ciriacoStatus by remember { mutableStateOf("") }
        var ciriacoBusy by remember { mutableStateOf(false) }
        var agenda by remember { mutableStateOf(Agenda.load()) }
        var ciriacoAt by remember { mutableLongStateOf(0L) }
        var showGroups by remember { mutableStateOf(false) }
        // Groups created in the manager that have no channels yet; they only live while the manager is open
        var draftGroups by remember { mutableStateOf(listOf<String>()) }
        var showExport by remember { mutableStateOf(false) }
        val clipboard = LocalClipboardManager.current
        fun copy(text: String) = clipboard.setText(AnnotatedString(text))

        LaunchedEffect(tab, expanded, ignoredUpdate, serverHost, autoSync, lastRemoteHash, castEnabled, language, bufferSeconds, autoBuffer, remoteUpdatedAt, sidebarWidth, castBuffer, autoUpdate, autoCheck, autoCheckAt, uploadPassword, ciriacoUrl) {
            StreamFavoritesManager.saveUi(
                UiPrefs(tab, expanded.toList(), ignoredUpdate, serverHost, autoSync, lastRemoteHash, castEnabled, language, bufferSeconds, autoBuffer, remoteUpdatedAt, sidebarWidth, castBuffer, autoUpdate, autoCheck, autoCheckAt, uploadPassword, ciriacoUrl)
            )
        }
        LaunchedEffect(language) { I18n.lang = language }
        // The engine only listens on the home network (needed to cast) when asked to: restart it on change
        LaunchedEffect(castEnabled) {
            if (castEnabled != appliedCast) {
                kotlinx.coroutines.delay(400)
                EngineControl.restart()
                appliedCast = castEnabled
            }
        }
        var updateStatus by remember { mutableStateOf("") }
        var checkingUpdate by remember { mutableStateOf(false) }
        suspend fun runUpdateCheck(manual: Boolean) {
            checkingUpdate = true
            when (val r = UpdateChecker.lookup()) {
                is UpdateChecker.Result.Newer -> {
                    if (manual) ignoredUpdate = ""
                    if (manual || r.info.version != ignoredUpdate) { update = r.info; updateDialogOpen = true }
                    if (manual) updateStatus = t("update_found", r.info.version)
                }
                UpdateChecker.Result.UpToDate -> if (manual) updateStatus = t("update_none", AppInfo.VERSION)
                UpdateChecker.Result.Failed -> if (manual) updateStatus = t("update_failed")
            }
            checkingUpdate = false
        }
        val updateScope = rememberCoroutineScope()
        // Look at start-up and again every few hours while the app stays open
        LaunchedEffect(Unit) {
            while (true) {
                runUpdateCheck(manual = false)
                kotlinx.coroutines.delay(4 * 3600_000L)
            }
        }

        // A newly found version is downloaded by itself when the option is on (desktop)
        LaunchedEffect(update?.version, autoUpdate) {
            val u = update
            if (u != null && autoUpdate && selfUpdate != null) downloadUpdate(u)
        }

        fun saveLibrary(list: List<StreamItem>) {
            library = StreamFavoritesManager.mergeDuplicates(ChannelOrganizer.organize(list).items)
            StreamFavoritesManager.saveFavorites(library)
            // A group with no channels is removed automatically
            val used = extraGroups.filter { g -> library.any { it.group == g } }
            if (used.size != extraGroups.size) {
                extraGroups = used
                StreamFavoritesManager.saveGroups(used)
            }
        }

        fun saveRecents(list: List<StreamItem>) {
            recents = list.distinctBy { it.id }.take(30)
            StreamFavoritesManager.saveRecents(recents)
        }

        // Read through a State on purpose: the functions below are handed to the UI by reference and
        // must always see the CURRENT order. A plain val was frozen at its first value inside them,
        // so every reorder after the first one was applied to the original order.
        val allGroups by remember {
            derivedStateOf {
                (extraGroups + library.map { it.group }.filter { it.isNotBlank() })
                    .distinctBy { it.lowercase() }
                    .filter { g -> library.any { it.group == g } }
            }
        }

        fun saveExtraGroups(list: List<String>) {
            extraGroups = list.distinct()
            StreamFavoritesManager.saveGroups(extraGroups)
        }

        fun moveGroup(name: String, delta: Int) {
            val l = allGroups.toMutableList()
            val i = l.indexOf(name)
            if (i < 0) return
            val j = (i + delta).coerceIn(0, l.lastIndex)
            if (i == j) return
            l.add(j, l.removeAt(i))
            saveExtraGroups(l)
        }

        fun moveGroupTo(name: String, index: Int) {
            val l = allGroups.toMutableList()
            if (!l.remove(name)) return
            l.add(index.coerceIn(0, l.size), name)
            saveExtraGroups(l)
        }

        /** Drop the links of a channel next to [refId] (or at the end when null), optionally changing their group. */
        fun placeChannel(ids: List<String>, refId: String?, after: Boolean, group: String?) {
            val idSet = ids.toSet()
            val moving = library.filter { it.id in idSet }
            if (moving.isEmpty()) return
            val moved = if (group != null) moving.map { it.copy(group = group) } else moving
            val l = library.filter { it.id !in idSet }.toMutableList()
            val at = if (refId == null || refId in idSet) l.size else l.indexOfFirst { it.id == refId }.let {
                if (it < 0) l.size else if (after) it + 1 else it
            }
            l.addAll(at, moved)
            saveLibrary(l)
            if (group != null) saveRecents(recents.map { if (it.id in idSet) it.copy(group = group) else it })
        }

        fun toggleChannelFavorite(links: List<StreamItem>) {
            // the star belongs to the whole channel, even links hidden from the Favorites list
            val names = links.map { it.channelName.trim().lowercase() }.toSet()
            val ids = (library + recents).filter { it.channelName.trim().lowercase() in names }.map { it.id }.toSet()
            val now = !(library + recents).any { it.id in ids && it.isFavorite }
            saveLibrary(library.map { if (it.id in ids) it.copy(isFavorite = now) else it })
            saveRecents(recents.map { if (it.id in ids) it.copy(isFavorite = now) else it })
        }

        fun pinGroup(name: String) {
            val l = allGroups.toMutableList()
            if (l.remove(name)) { l.add(0, name); saveExtraGroups(l) }
        }

        fun createGroup(name: String) {
            val n = name.trim()
            if (n.isNotBlank() && allGroups.none { it.equals(n, true) } && draftGroups.none { it.equals(n, true) }) {
                draftGroups = draftGroups + n
            }
        }

        fun renameGroup(old: String, new: String) {
            val n = new.trim()
            if (n.isBlank() || n == old) return
            draftGroups = draftGroups.map { if (it == old) n else it }
            fun ren(l: List<StreamItem>) = l.map { if (it.group == old) it.copy(group = n) else it }
            saveLibrary(ren(library))
            saveRecents(ren(recents))
            saveExtraGroups(extraGroups.map { if (it == old) n else it }.distinct())
            if (groupFilter == old) groupFilter = n
        }

        /** Re-reads the Ciriaco agenda: new links join the group, links the page no longer lists leave it. */
        fun syncCiriaco() {
            val url = ciriacoUrl.trim()
            if (ciriacoBusy) return
            if (url.isBlank()) { ciriacoStatus = "✕ " + t("ciriaco_no_url"); return }
            ciriacoBusy = true
            ciriacoStatus = t("ciriaco_updating")
            scope.launch {
                // free hosts can take a minute to wake up
                val text = withContext(Dispatchers.IO) { httpGet(url) }
                var events = text?.let { Agenda.parse(it) }.orEmpty()
                // links the page adds in the browser (from its own service) are added the same way here
                val extra = text?.let { page -> withContext(Dispatchers.IO) { runCatching { Elcano.load(url, page) }.getOrNull() } }
                if (extra != null) events = extra.extend(events)
                if (events.isNotEmpty()) { agenda = events; Agenda.save(events) }
                val fetched = (text?.let { StreamImporter.parse(it) }.orEmpty() +
                    events.flatMap { e -> e.links.filter { it.id.isNotBlank() }.map { StreamItem(id = it.id, name = it.channel, channel = it.channel) } }).distinctBy { it.id }
                if (fetched.isNotEmpty()) ciriacoAt = System.currentTimeMillis()
                if (fetched.isEmpty()) {
                    ciriacoStatus = "✕ " + t("ciriaco_failed")
                } else {
                    val ids = fetched.map { it.id }.toSet()
                    val byId = library.associateBy { it.id }
                    val incoming = fetched.map { n -> mergeFlags(n, byId[n.id]).copy(group = CIRIACO) }
                    val next = library.filter { it.id !in ids && !it.group.equals(CIRIACO, true) } + incoming
                    saveLibrary(ChannelOrganizer.organize(next).items)
                    if (extraGroups.none { it.equals(CIRIACO, true) }) saveExtraGroups(extraGroups + CIRIACO)
                    ciriacoStatus = t("ciriaco_done", incoming.size, incoming.map { it.channelName }.distinct().size) + " · " + LibrarySync.formatDate(System.currentTimeMillis())
                }
                ciriacoBusy = false
            }
        }

        LaunchedEffect(tab, ciriacoUrl) {
            if (tab == 2 && ciriacoUrl.isNotBlank() && System.currentTimeMillis() - ciriacoAt > 10 * 60_000L) syncCiriaco()
        }

        fun deleteGroup(name: String) {
            fun clear(l: List<StreamItem>) = l.map { if (it.group == name) it.copy(group = "") else it }
            saveLibrary(clear(library))
            saveRecents(clear(recents))
            saveExtraGroups(extraGroups - name)
            draftGroups = draftGroups - name
            if (groupFilter == name) groupFilter = null
        }

        fun assignGroup(id: String, group: String) {
            fun set(l: List<StreamItem>) = l.map { if (it.id == id) it.copy(group = group) else it }
            saveLibrary(set(library))
            saveRecents(set(recents))
        }

        fun play(id: String, name: String? = null) {
            val clean = cleanContentId(id)
            if (clean.isBlank()) return
            currentId = clean
            startedAt = System.currentTimeMillis()
            everRendered = false
            failureCounted = false
            reconnects = 0
            lostMessage = null
            PlaybackFlags.lastError = null
            attempt++
            viewModel.playContent(clean)
            val known = library.find { it.id == clean } ?: recents.find { it.id == clean }
            // Recents only keep links that showed video: this one is filed when its first frame appears
            pendingRecent = (known ?: StreamItem(clean, name ?: clean)).let { if (name != null) it.copy(name = name) else it }
        }

        /** The link played for real: it goes to the top of the recents. */
        fun addRecent(id: String) {
            val item = recents.find { it.id == id } ?: library.find { it.id == id } ?: pendingRecent?.takeIf { it.id == id } ?: return
            if (recents.firstOrNull()?.id != id) saveRecents(listOf(item) + recents.filter { it.id != id })
        }

        fun markVerified(id: String, speed: Int = 0) {
            fun mark(l: List<StreamItem>) =
                l.map { if (it.id == id && (!it.verified || it.failures > 0 || (speed > 0 && it.speed != speed))) it.copy(verified = true, failures = 0, speed = if (speed > 0) speed else it.speed) else it }
            if (library.any { it.id == id && (!it.verified || it.failures > 0 || (speed > 0 && it.speed != speed)) }) { saveLibrary(mark(library)); resultsTick++ }
            if (recents.any { it.id == id && (!it.verified || it.failures > 0 || (speed > 0 && it.speed != speed)) }) saveRecents(mark(recents))
        }

        fun markFailed(id: String) {
            fun mark(l: List<StreamItem>) = l.map { if (it.id == id) it.copy(failures = it.failures + 1) else it }
            if (library.any { it.id == id }) { saveLibrary(mark(library)); resultsTick++ }
            if (recents.any { it.id == id }) saveRecents(mark(recents))
        }

        var checkJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
        var checkDone by remember { mutableIntStateOf(0) }
        var checkTotal by remember { mutableIntStateOf(0) }
        /** A link answered the check: remember its speed and drop old X marks, without granting the tick. */
        fun markAlive(id: String, speed: Int) {
            fun mark(l: List<StreamItem>) = l.map { if (it.id == id) it.copy(failures = 0, speed = maxOf(speed, 1)) else it }
            if (library.any { it.id == id }) { saveLibrary(mark(library)); resultsTick++ }
            if (recents.any { it.id == id }) saveRecents(mark(recents))
        }

        /**
         * Tests links without loading video, three at a time. [all] = every link, even the ones with a green tick;
         * otherwise only those without it (X and never tried). The automatic run ([manual] = false) skips links already
         * seen alive and waits while something is being watched.
         */
        fun startLinkCheck(all: Boolean, manual: Boolean) {
            if (checkJob != null) return
            val ids = library.filter {
                when {
                    all -> true
                    manual -> !it.verified || it.failures > 0
                    else -> !it.verified && (it.failures > 0 || it.speed == 0)
                }
            }.map { it.id }.distinct()
            if (ids.isEmpty()) { if (manual) syncStatus = t("check_none"); return }
            checkTotal = ids.size; checkDone = 0
            autoCheckAt = System.currentTimeMillis()
            checkJob = scope.launch {
                try {
                    val unknown = java.util.concurrent.atomic.AtomicInteger(0)
                    /** Tests [list] three at a time; returns the links that gave no sign of life. */
                    suspend fun pass(list: List<String>): List<String> {
                        val next = java.util.concurrent.atomic.AtomicInteger(0)
                        val dead = java.util.Collections.synchronizedList(mutableListOf<String>())
                        kotlinx.coroutines.coroutineScope {
                            repeat(3) {
                                launch {
                                    while (true) {
                                        val id = list.getOrNull(next.getAndIncrement()) ?: break
                                        // the automatic run never competes with something being watched
                                        if (!manual) while (viewModel.uiState.value.let { it is MainUiState.Playing || it is MainUiState.Loading }) kotlinx.coroutines.delay(2000)
                                        val speed = viewModel.probe(id)
                                        // Alive is not the same as playable: only really playing a link earns the tick (markVerified)
                                        when {
                                            // the engine or the network did not answer: nothing was learnt, so nothing is marked
                                            speed == PROBE_UNKNOWN -> unknown.incrementAndGet()
                                            speed != null -> markAlive(id, speed)
                                            else -> dead += id
                                        }
                                        checkDone++
                                    }
                                }
                            }
                        }
                        return dead.toList()
                    }
                    // A link only gets its X after failing twice: one bad moment of a source must not condemn it
                    val suspects = pass(ids)
                    if (suspects.isNotEmpty()) {
                        checkTotal += suspects.size
                        pass(suspects).forEach { id -> if (library.none { it.id == id && it.failures > 0 }) markFailed(id) }
                    }
                    if (manual && unknown.get() > 0) syncStatus = t("check_unknown", unknown.get())
                } finally { checkJob = null }
            }
        }
        fun toggleLinkCheck(all: Boolean) {
            if (checkJob != null) { checkJob?.cancel(); checkJob = null } else startLinkCheck(all = all, manual = true)
        }
        // Background check: once the list is loaded, and again every 12 hours while the app stays open
        LaunchedEffect(autoCheck, library.isNotEmpty()) {
            while (autoCheck && library.isNotEmpty()) {
                if (System.currentTimeMillis() - autoCheckAt > 12 * 3600_000L) startLinkCheck(all = false, manual = false)
                kotlinx.coroutines.delay(30 * 60_000L)
            }
        }

        fun toggleFavorite(item: StreamItem) {
            val now = !(library.find { it.id == item.id }?.isFavorite ?: item.isFavorite)
            val inLib = library.any { it.id == item.id }
            saveLibrary(if (inLib) library.map { if (it.id == item.id) it.copy(isFavorite = now) else it } else library + item.copy(isFavorite = now))
            saveRecents(recents.map { if (it.id == item.id) it.copy(isFavorite = now) else it })
        }

        /** Replaces the library with the server's list, keeping local "verified" ticks. */
        fun applyRemote(json: String): Int {
            // The Ciriaco group lives only on this device: the server neither adds to it nor removes from it
            val items = StreamImporter.parse(json).filter { !it.group.equals(CIRIACO, true) }
            if (items.isEmpty()) return 0
            val known = (library + recents).associateBy { it.id }
            saveLibrary(items.map { mergeFlags(it, known[it.id]) } + library.filter { it.group.equals(CIRIACO, true) })
            val order = (LibrarySync.groupOrder(json) + items.map { it.group }).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            saveExtraGroups(order)
            return items.size
        }

        fun dateSuffix(ms: Long) = if (ms > 0) " · " + LibrarySync.formatDate(ms) else ""

        fun syncDown(manual: Boolean) {
            if (syncBusy) return
            syncBusy = true
            scope.launch {
                val r = LibrarySync.fetch(serverHost)
                val body = r.getOrNull()
                if (body == null) {
                    // Server not reachable: leave the list untouched
                    if (manual) syncStatus = "✕ No se pudo conectar con ${LibrarySync.urlFor(serverHost)}"
                } else {
                    val fp = LibrarySync.fingerprint(body)
                    // Always note how old the server's list is, even when there is nothing new to apply
                    remoteUpdatedAt = LibrarySync.updatedAt(body) ?: 0L
                    if (!manual && fp == lastRemoteHash) {
                        // nothing new on the server
                    } else {
                        val n = applyRemote(body)
                        if (n > 0) {
                            lastRemoteHash = fp
                            syncStatus = t("sync_updated", StreamImporter.parse(body).channelCount(), n) + dateSuffix(remoteUpdatedAt)
                        } else if (manual) syncStatus = "✕ El servidor no tiene ningún canal"
                    }
                }
                syncBusy = false
            }
        }

        fun syncUp(quiet: Boolean = false) {
            if (syncBusy) return
            syncBusy = true
            scope.launch {
                val now = System.currentTimeMillis()
                val json = StreamExporter.toJson(library.filter { !it.group.equals(CIRIACO, true) }, allGroups.filter { !it.equals(CIRIACO, true) }, updatedAt = now)
                val r = LibrarySync.push(serverHost, json)
                if (r.isSuccess) {
                    lastRemoteHash = LibrarySync.fingerprint(json)
                    remoteUpdatedAt = now
                    syncStatus = t("sync_uploaded", library.channelCount(), library.size) + dateSuffix(now)
                } else if (!quiet) {
                    syncStatus = t("sync_upload_fail", r.exceptionOrNull()?.message ?: t("no_response"))
                }
                syncBusy = false
            }
        }

        LaunchedEffect(Unit) {
            if (autoSync && LibrarySync.urlFor(serverHost) != null) syncDown(manual = false)
        }

        // Share which links work: upload shortly after a result changes. Only once this device has
        // received the server's list at least once, so a fresh install never overwrites it.
        LaunchedEffect(resultsTick) {
            if (resultsTick > 0 && autoSync && lastRemoteHash.isNotBlank() && LibrarySync.urlFor(serverHost) != null) {
                kotlinx.coroutines.delay(3000)
                syncUp(quiet = true)
            }
        }

        /** The stream dropped: ask the engine for it again, up to 3 times, then give up. */
        fun reconnect(why: String = "?") {
            if (currentId.isBlank() || uiState !is MainUiState.Playing || (!timeshift.isLive && !isDirectUrl(currentId))) return
            val now = System.currentTimeMillis()
            if (now - lastReconnectAt < 3000) return
            lastReconnectAt = now
            if (reconnects >= 3) {
                // gave up without ever showing video: the link is bad
                if (!everRendered && !failureCounted) { failureCounted = true; markFailed(currentId) }
                viewModel.stopPlayback()
                lostMessage = t("lost_connection") + (PlaybackFlags.lastError?.let { "\n\n$it" } ?: "")
                return
            }
            reconnects++
            runCatching {
                val f = java.io.File(StreamFavoritesManager.appDir, "events.log")
                if (f.length() > 200_000) f.writeText("")
                f.appendText("${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(java.util.Date())} reconnect #$reconnects ($why) ${currentId.take(60)} peers=${stats.peersCount} kbps=${stats.downloadSpeedKbps} rendered=$everRendered\n")
            }
            startedAt = now
            everRendered = false
            viewModel.playContent(currentId)
        }

        // An engine stream that downloads but whose HLS playlist never comes is asked for again as plain MPEG-TS
        LaunchedEffect(attempt, reconnects) {
            if (attempt == 0 || isDirectUrl(currentId) || viewModel.isPlainOnly(currentId)) return@LaunchedEffect
            kotlinx.coroutines.delay(20_000)
            if (!everRendered && uiState is MainUiState.Playing && stats.downloadedBytes > 0 && stats.downloadSpeedKbps > 0) {
                viewModel.usePlainStream(currentId)
                reconnect("playlist not served in 20 s: switching to plain stream")
            }
        }

        // A web stream that shows nothing in 15 s is started again (some only answer on a later try); after 3 tries it is bad
        LaunchedEffect(attempt, reconnects) {
            if (attempt == 0 || !isDirectUrl(currentId)) return@LaunchedEffect
            kotlinx.coroutines.delay(15_000)
            if (!everRendered && uiState is MainUiState.Playing) reconnect("no video in 15 s")
        }

        // A source that disappears while watching (no peers and no data) also triggers a reconnect
        LaunchedEffect(everRendered) {
            if (!everRendered) return@LaunchedEffect
            var dead = 0
            var stable = 0
            while (true) {
                kotlinx.coroutines.delay(1000)
                stable++
                if (stable == 60) reconnects = 0
                dead = if (!isDirectUrl(currentId) && stats.peersCount == 0 && stats.downloadSpeedKbps == 0 && timeshift.isLive) dead + 1 else 0
                if (dead >= 20) { dead = 0; reconnect("no peers or data for 20 s") }
            }
        }

        val launchLink by LaunchLinks.pending.collectAsState()
        LaunchedEffect(launchLink) {
            launchLink?.let {
                quickInput = cleanContentId(it)
                play(it)
                LaunchLinks.pending.value = null
            }
        }

        if (showSettings) androidx.compose.ui.window.Dialog(
            onDismissRequest = { showSettings = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
          Surface(
            shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 920.dp).fillMaxHeight(0.92f).heightIn(max = 680.dp)
          ) {
            SettingsScreen(
                host = serverHost, onHost = { serverHost = it },
                autoSync = autoSync, onAutoSync = { autoSync = it },
                status = syncStatus, busy = syncBusy, remoteUpdatedAt = remoteUpdatedAt,
                castEnabled = castEnabled, onCastEnabled = { castEnabled = it },
                bufferSeconds = bufferSeconds, autoBuffer = autoBuffer,
                updateStatus = updateStatus, checkingUpdate = checkingUpdate,
                onCheckUpdate = { updateScope.launch { runUpdateCheck(manual = true) } },
                onBuffer = { secs, auto -> autoBuffer = auto; if (secs != null) bufferSeconds = secs },
                language = language, onLanguage = { language = it }, newVersion = update?.version,
                checking = checkJob != null, checkLabel = t("check_stop", checkDone, checkTotal),
                onCheckLinks = { all -> toggleLinkCheck(all) },
                onResetTicks = { saveLibrary(library.map { it.copy(verified = false, failures = 0, speed = 0) }); saveRecents(recents.map { it.copy(verified = false, failures = 0, speed = 0) }); resultsTick++ },
                autoCheck = autoCheck, onAutoCheck = { autoCheck = it },
                uploadPassword = uploadPassword, onUploadPassword = { uploadPassword = it },
                ciriacoUrl = ciriacoUrl, onCiriacoUrl = { ciriacoUrl = it }, ciriacoStatus = ciriacoStatus, ciriacoBusy = ciriacoBusy, onCiriacoUpdate = { syncCiriaco() },
                castBuffer = castBuffer, onCastBuffer = { castBuffer = it },
                autoUpdate = autoUpdate, onAutoUpdate = { autoUpdate = it }, showAutoUpdate = selfUpdate != null,
                onDownload = { syncDown(manual = true) },
                onUpload = { syncUp() },
                onOrganize = {
                    val r = ChannelOrganizer.organize(library)
                    saveLibrary(r.items)
                    syncStatus = t("organize_done", r.channels, r.items.size)
                },
                onBack = { showSettings = false }
            )
          }
        }

        if (showImport) {
            ImportScreen(
                existingCount = library.size,
                existingGroups = allGroups,
                existingChannels = library.map { it.channelName }.distinct(),
                onBack = { showImport = false },
                onImport = { items, replace ->
                    val favs = library.filter { it.isFavorite }.map { it.id }.toSet()
                    val known = (library + recents).associateBy { it.id }
                    // A link added to a channel that already exists joins its group and icon unless told otherwise
                    val byChannel = library.associateBy { it.channelName.trim().lowercase() }
                    val merged = items.map { n ->
                        val sib = byChannel[n.channelName.trim().lowercase()]
                        val joined = if (sib == null) n else n.copy(
                            group = n.group.ifBlank { sib.group },
                            logo = n.logo.ifBlank { sib.logo }
                        )
                        mergeFlags(joined, known[n.id]).copy(isFavorite = n.isFavorite || n.id in favs)
                    }
                    saveLibrary(ChannelOrganizer.organize(if (replace) merged else (library + merged.filter { n -> library.none { it.id == n.id } })).items)
                    tab = 0; groupFilter = null; query = ""
                    showImport = false
                }
            )
            return
        }

        // A link that errors, or shows no video after 45 s, counts as one failure
        LaunchedEffect(uiState is MainUiState.Error) {
            if (uiState is MainUiState.Error && !failureCounted && currentId.isNotBlank()) {
                failureCounted = true
                markFailed(currentId)
            }
        }
        LaunchedEffect(attempt) {
            if (attempt == 0) return@LaunchedEffect
            kotlinx.coroutines.delay(45_000)
            if (!everRendered && !failureCounted && uiState !is MainUiState.Idle && currentId.isNotBlank()) {
                failureCounted = true
                markFailed(currentId)
            }
        }

        val playing = uiState is MainUiState.Playing
        LaunchedEffect(playing) { PlaybackFlags.playing = playing }
        val connecting = uiState is MainUiState.Loading || (playing && !everRendered)
        LaunchedEffect(connecting) {
            while (connecting) {
                clockMs = System.currentTimeMillis()
                kotlinx.coroutines.delay(1000)
            }
        }
        val elapsedSec = ((clockMs - startedAt) / 1000).toInt().coerceAtLeast(0)
        val bg = MaterialTheme.colorScheme.background

        val dualActive = secondary != null && playing

        val primaryPlayer: @Composable (Modifier) -> Unit = { m ->
            Box(
                m.background(if (uiState is MainUiState.Idle) bg else Color.Black),
                contentAlignment = Alignment.Center
            ) {
                when (val state = uiState) {
                    is MainUiState.Idle -> if (lostMessage != null) {
                        Text(lostMessage!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(24.dp))
                    } else EmptyPlayer()
                    is MainUiState.Loading -> ConnectionOverlay(engineUp, true, elapsedSec, stats, reconnects, onCancel = { reconnects = 0; viewModel.stopPlayback() }, direct = isDirectUrl(currentId))
                    is MainUiState.Error -> Text(state.error.toUiText() + (PlaybackFlags.lastError?.let { "\n\n$it" } ?: ""), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(24.dp))
                    is MainUiState.Playing -> {
                        key(state.streamUrl, bufferSeconds) {
                            LaunchedEffect(Unit) { health = PlayerHealth() }
                            VideoPlayer(
                                url = state.streamUrl,
                                initialBufferSeconds = bufferSeconds,
                                onHealth = { health = it },
                                showFullscreen = !dualActive,
                                onBufferChanged = {},
                                onToggleFullScreen = onToggleFullscreen,
                                onFirstFrame = { everRendered = true; markVerified(currentId); addRecent(currentId) },
                                onProblem = { reconnect("player ended or failed") },
                                onStop = { reconnects = 0; viewModel.stopPlayback() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (!everRendered) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                            ConnectionOverlay(true, false, elapsedSec, stats, reconnects, onCancel = { reconnects = 0; viewModel.stopPlayback() }, direct = isDirectUrl(currentId))
                        }
                    }
                }
            }
        }

        /** Shown over the video while something is being sent to a TV, with a button to stop it. */
        val castPill: @Composable BoxScope.() -> Unit = {
            if (CastClient.active.isNotEmpty()) Row(
                Modifier.align(Alignment.TopCenter).padding(top = 10.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.78f)).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppIcons.Cast(VerifiedGreen, 15.dp)
                Text(t("cast_casting_now"), color = Color.White, fontSize = 12.sp, maxLines = 1)
                Box(
                    Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(FailRed.copy(alpha = 0.9f))
                        .clickable {
                            scope.launch {
                                CastClient.active.keys.toList().forEach { id ->
                                    if ((TvRelay.backend?.stop(id) ?: CastClient.stop(id)).isSuccess) CastClient.active.remove(id)
                                }
                            }
                        }.padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) { Text(t("cast_stop_now"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            }
        }

        /** One player, or two sharing the space (side by side when wide, stacked when tall). */
        val player: @Composable (Modifier) -> Unit = { m ->
            val sec = secondary
            val dual = sec != null && playing
            BoxWithConstraints(m) {
                val sideBySide = maxWidth > maxHeight * 1.1f
                val primaryMod = when {
                    !dual -> Modifier.fillMaxSize()
                    sideBySide -> Modifier.align(Alignment.CenterStart).fillMaxWidth(0.5f).fillMaxHeight()
                    else -> Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.5f)
                }
                // The main player always sits in this same parent, so it keeps playing while the layout changes
                Box(primaryMod) {
                    primaryPlayer(Modifier.fillMaxSize())
                    if (dual) PaneChrome(
                        title = "1 · " + ((library.find { it.id == currentId } ?: recents.find { it.id == currentId })?.name ?: currentId),
                        onClose = {
                            // Closing the main channel promotes the second one
                            val next = sec!!.id
                            viewModel.stopSecondary()
                            play(next)
                        }
                    )
                }
                if (dual && sec != null) {
                    val secMod = if (sideBySide) Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.5f).fillMaxHeight()
                    else Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f)
                    Box(secMod.background(Color.Black).padding(if (sideBySide) PaddingValues(start = 1.dp) else PaddingValues(top = 1.dp))) {
                        val url = sec.url
                        if (url != null) key(url) {
                            VideoPlayer(
                                url = url,
                                initialBufferSeconds = bufferSeconds,
                                onFirstFrame = { secondaryRendered = true; markVerified(sec.id); addRecent(sec.id) },
                                onHealth = { secondaryHealth = it },
                                startMuted = true,
                                showFullscreen = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (url == null || !secondaryRendered) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                            if (sec.error) Text(t("secondary_failed"), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                            else ConnectionOverlay(
                                engineUp, url == null, ((clockMs - secondaryStartedAt) / 1000).toInt().coerceAtLeast(0), secondaryStats,
                                onCancel = { viewModel.stopSecondary() },
                                modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp)
                            )
                        }
                        PaneChrome(
                            title = "2 · " + ((library.find { it.id == sec.id } ?: recents.find { it.id == sec.id })?.name ?: sec.id),
                            onClose = { viewModel.stopSecondary() }
                        )
                    }
                    // Cast and one full-screen button for both videos, always visible in the bottom-right corner
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.75f)).clickable { showCast = true },
                            contentAlignment = Alignment.Center
                        ) { AppIcons.Cast(Color.White, 18.dp) }
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.75f)).clickable(onClick = onToggleFullscreen),
                            contentAlignment = Alignment.Center
                        ) { AppIcons.Fullscreen(Color.White, 18.dp) }
                    }
                }
                castPill()
            }
        }

        // Always laid out (dimmed and inert while nothing plays) so the video area never changes size
        val liveBar: @Composable () -> Unit = {
            if (!isFullscreen) Box(
                Modifier.fillMaxWidth().graphicsLayer { alpha = if (playing) 1f else 0.4f }
            ) {
                val now = library.find { it.id == currentId } ?: recents.find { it.id == currentId }
                val sec = secondary
                val first: @Composable (Modifier) -> Unit = { m ->
                LiveBar(
                    modifier = m,
                    badge = if (sec != null) "1" else null,
                    name = now?.name ?: "Reproduciendo",
                    program = (now?.channelName ?: now?.name)?.let { n -> epg.now(n, epgNow)?.let { it.title } },
                    id = currentId,
                    onCopyId = { copy(currentId) },
                    timeshift = timeshift,
                    stats = stats,
                    onSeek = viewModel::seekTo,
                    onSkip = viewModel::skipBy,
                    onGoLive = viewModel::goLive,
                    onCast = { showCast = true },
                    health = health,
                    bufferSeconds = bufferSeconds,
                    secondActive = secondary != null,
                    pickingSecond = pickingSecond,
                    onPickSecond = { pickingSecond = !pickingSecond }
                )
                }
                if (sec == null) first(Modifier.fillMaxWidth())
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    first(Modifier.weight(1f))
                    val secItem = library.find { it.id == sec.id } ?: recents.find { it.id == sec.id }
                    LiveBar(
                        modifier = Modifier.weight(1f),
                        badge = "2",
                        showActions = false,
                        name = secItem?.name ?: sec.id,
                        id = sec.id,
                        onCopyId = { copy(sec.id) },
                        timeshift = secondaryTimeshift,
                        stats = secondaryStats,
                        onSeek = viewModel::seekSecondary,
                        onSkip = viewModel::skipSecondary,
                        onGoLive = viewModel::goLiveSecondary,
                        onCast = {},
                        health = secondaryHealth,
                        bufferSeconds = bufferSeconds
                    )
                }
                if (!playing) Box(Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                })
            }
        }

        val sidebar: @Composable (Modifier) -> Unit = { m ->
            Sidebar(
                modifier = m,
                library = library,
                recents = recents,
                allGroups = allGroups,
                expanded = expanded,
                onToggleSection = { k ->
                    val opening = k !in expanded
                    expanded = if (opening) expanded + k else expanded - k
                    if (opening && k.equals("g:$CIRIACO", true) && ciriacoUrl.isNotBlank()) syncCiriaco()
                },
                ciriacoBusy = ciriacoBusy,
                onRefreshCiriaco = { syncCiriaco() },
                agenda = agenda, agendaNow = epgNow, agendaStatus = ciriacoStatus, hasCiriacoUrl = ciriacoUrl.isNotBlank(),
                onMoveGroup = ::moveGroup,
                onDropGroup = ::moveGroupTo,
                onDropChannel = ::placeChannel,
                onPinGroup = ::pinGroup,
                onManageGroups = { showGroups = true },
                currentId = currentId.takeIf { uiState is MainUiState.Playing || uiState is MainUiState.Loading },
                quickInput = quickInput,
                onQuickInput = { quickInput = it },
                tab = tab, onTab = { tab = it },
                query = query, onQuery = { query = it },
                canAddSecond = playing,
                programFor = { name -> epg.now(name, epgNow)?.let { "${it.title}  ·  hasta ${epgClock.format(java.util.Date(it.stop))}" } },
                onAddSecond = { viewModel.playSecondary(it.id) },
                pickingSecond = pickingSecond,
                onPlay = {
                    if (pickingSecond && playing && it.id != currentId) { viewModel.playSecondary(it.id); pickingSecond = false }
                    else { play(it.id, it.name); quickInput = "" }
                },
                onPlayQuick = { play(quickInput) },
                onToggleFavorite = ::toggleFavorite,
                onEdit = { toEdit = it; editName = it.name; editId = it.id; editGroup = it.group },
                onCopy = { copy(it.id) },
                onUngroup = { assignGroup(it.id, "") },
                onDelete = { item ->
                    if (tab == 1) saveRecents(recents.filter { it.id != item.id })
                    else saveLibrary(library.filter { it.id != item.id })
                },
                onDeleteMany = { ids ->
                    val gone = ids.toSet()
                    if (tab == 1) saveRecents(recents.filter { it.id !in gone })
                    else saveLibrary(library.filter { it.id !in gone })
                },
                onDeleteGroup = { name, ids ->
                    // the group goes away together with everything inside it
                    val gone = ids.toSet()
                    saveLibrary(library.filter { it.id !in gone })
                    deleteGroup(name)
                },
                onToggleChannelFavorite = ::toggleChannelFavorite,
                onMoveLink = { id, refId, after, channel, group ->
                    val item = library.find { it.id == id }
                    if (item != null) {
                        val moved = item.copy(channel = channel, group = group ?: item.group)
                        val l = library.filter { it.id != id }.toMutableList()
                        val at = l.indexOfFirst { it.id == refId }.let { if (it < 0) l.size else if (after) it + 1 else it }
                        l.add(at, moved)
                        saveLibrary(l)
                        saveRecents(recents.map { if (it.id == id) it.copy(channel = channel, group = group ?: it.group) else it })
                    }
                },
                onRegroup = { ids -> regroupIds = ids; regroupName = "" },
                onMerge = { ids ->
                    mergeIds = ids
                    mergeName = library.firstOrNull { it.id == ids.firstOrNull() }?.channelName.orEmpty()
                },
                onEditChannel = { links ->
                    editChan = links
                    editChanName = links.first().channelName
                    editChanLogo = links.firstOrNull { it.logo.isNotBlank() }?.logo.orEmpty()
                    editChanGroup = links.first().group
                },
                onImport = { showImport = true },
                onExport = { showExport = true },
                onSettings = { showSettings = true },
                serverDate = if (LibrarySync.urlFor(serverHost) != null) LibrarySync.formatDate(remoteUpdatedAt) else ""
            )
        }

        BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
            // A tablet always gets the wide layout (list beside the video), in either orientation; phones keep the stacked one
            val tablet = rememberIsTablet()
            val compact = maxWidth < 700.dp && !tablet
            val totalWidth = maxWidth
            Column(if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding()) {
                if (!isFullscreen) update?.let { u ->
                    UpdateBanner(
                        info = u,
                        progress = updateProgress, ready = updateReady == u.version, error = updateError,
                        onRestart = { selfUpdate?.applyAndRestart()?.onSuccess { System.exit(0) } },
                        onDownload = { startUpdate(u) },
                        onDismiss = { ignoredUpdate = u.version; update = null }
                    )
                }
                when {
                    isFullscreen -> player(Modifier.fillMaxWidth().weight(1f))
                    compact -> {
                        if (uiState !is MainUiState.Idle) {
                            player(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            liveBar()
                        }
                        sidebar(Modifier.fillMaxWidth().weight(1f))
                    }
                    else -> Row(Modifier.fillMaxWidth().weight(1f)) {
                        // never wider than leaves room for the video (a narrow tablet in portrait)
                        sidebar(Modifier.width(sidebarWidth.coerceIn(260, maxOf(260, (totalWidth.value - 320f).toInt())).dp).fillMaxHeight())
                        // Drag this strip to resize the list; the width is remembered
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val maxSide = (totalWidth.value - 320f).coerceAtLeast(260f).toInt()
                        Box(
                            Modifier.width(8.dp).fillMaxHeight()
                                .pointerHoverIcon(PointerIcon.Crosshair)
                                .pointerInput(maxSide) {
                                    detectHorizontalDragGestures { change, dx ->
                                        change.consume()
                                        sidebarWidth = (sidebarWidth + dx / density.density).toInt().coerceIn(260, maxSide.coerceAtMost(800))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Box(Modifier.width(2.dp).fillMaxHeight(0.12f).clip(RoundedCornerShape(1.dp)).background(Color.White.copy(alpha = 0.18f))) }
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            player(Modifier.fillMaxWidth().weight(1f))
                            liveBar()
                        }
                    }
                }
            }
        }

        update?.takeIf { updateDialogOpen }?.let { u ->
            AlertDialog(
                onDismissRequest = { updateDialogOpen = false },
                title = { Text(t("update_title")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("update_body", u.version, AppInfo.VERSION))
                        if (u.notes.isNotBlank()) Text(
                            u.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 8
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { startUpdate(u); updateDialogOpen = false }) { Text(t("update_download")) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { ignoredUpdate = u.version; update = null }) { Text(t("update_skip")) }
                        TextButton(onClick = { updateDialogOpen = false }) { Text(t("update_later")) }
                    }
                }
            )
        }

        if (showCast) {
            CastDialog(
                sources = buildList {
                    add(RelaySource(currentId, (library.find { it.id == currentId } ?: recents.find { it.id == currentId })?.name ?: currentId, (uiState as? MainUiState.Playing)?.streamUrl.orEmpty()))
                    secondary?.let { sc -> add(RelaySource(sc.id, (library.find { it.id == sc.id } ?: recents.find { it.id == sc.id })?.name ?: sc.id, sc.url.orEmpty())) }
                },
                bufferSeconds = castBuffer,
                castEnabled = castEnabled,
                onEnable = { castEnabled = true },
                onDismiss = { showCast = false }
            )
        }

        if (showExport) {
            ExportDialog(
                json = remember(library, allGroups) { StreamExporter.toJson(library, allGroups) },
                channelCount = library.size,
                groupCount = allGroups.size,
                onDismiss = { showExport = false }
            )
        }

        if (showGroups) {
            GroupsDialog(
                groups = allGroups + draftGroups.filter { d -> allGroups.none { it.equals(d, true) } },
                library = library,
                initialSelected = groupFilter,
                onCreate = ::createGroup,
                onRename = ::renameGroup,
                onDelete = ::deleteGroup,
                onAssign = ::assignGroup,
                onMove = ::moveGroup,
                onDismiss = { showGroups = false; draftGroups = emptyList() }
            )
        }

        toEdit?.let { target ->
            val cleaned = cleanContentId(editId).trim()
            val newId = if (isDirectUrl(cleaned)) cleaned else cleaned.lowercase()
            val idValid = isDirectUrl(newId) || Regex("[0-9a-f]{40}").matches(newId)
            AlertDialog(
                onDismissRequest = { toEdit = null },
                title = { Text(t("edit_link_title")) },
                text = {
                    OutlinedTextField(
                        editId, { editId = it }, singleLine = true, label = { Text(t("edit_id")) },
                        isError = !idValid, modifier = Modifier.fillMaxWidth(),
                        supportingText = { if (!idValid) Text(t("edit_id_bad")) },
                        trailingIcon = {
                            Box(Modifier.clickable { copy(newId.ifEmpty { editId }) }.padding(8.dp)) {
                                AppIcons.Copy(MaterialTheme.colorScheme.onSurfaceVariant, 16.dp)
                            }
                        }
                    )
                },
                confirmButton = {
                    Button(enabled = idValid, onClick = {
                        fun upd(l: List<StreamItem>) = l.map { if (it.id == target.id) it.copy(id = newId) else it }
                        saveLibrary(upd(library))
                        saveRecents(upd(recents))
                        if (currentId == target.id) currentId = newId
                        toEdit = null
                    }) { Text(t("save")) }
                },
                dismissButton = { TextButton(onClick = { toEdit = null }) { Text(t("cancel")) } }
            )
        }

        // Move the chosen links (whole groups, channels...) into one group, keeping every channel as it is
        regroupIds?.let { ids ->
            val idSet = ids.toSet()
            AlertDialog(
                onDismissRequest = { regroupIds = null },
                title = { Text(t("regroup_title")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t("regroup_help", library.filter { it.id in idSet }.channelCount()), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(regroupName, { regroupName = it }, singleLine = true, label = { Text(t("name")) },
                            modifier = Modifier.fillMaxWidth())
                        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            allGroups.filter { regroupName.isBlank() || it.contains(regroupName.trim(), true) }.forEach { g ->
                                GroupChip(g, g.equals(regroupName.trim(), true)) { regroupName = g }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(enabled = regroupName.isNotBlank(), onClick = {
                        val name = allGroups.firstOrNull { it.equals(regroupName.trim(), true) } ?: regroupName.trim()
                        // a new group takes the place of the first group it absorbs
                        val before = allGroups
                        val firstOld = library.firstOrNull { it.id in idSet && it.group.isNotBlank() }?.group
                        val order = if (before.any { it == name }) before else before.toMutableList().apply {
                            add(indexOf(firstOld).let { if (it < 0) size else it }, name)
                        }
                        // the group order is written first: saving the list drops groups left without channels
                        saveExtraGroups(order)
                        saveLibrary(library.map { if (it.id in idSet) it.copy(group = name) else it })
                        saveRecents(recents.map { if (it.id in idSet) it.copy(group = name) else it })
                        expanded = expanded + "g:$name"
                        regroupIds = null
                    }) { Text(t("accept")) }
                },
                dismissButton = { TextButton(onClick = { regroupIds = null }) { Text(t("cancel")) } }
            )
        }

        mergeIds?.let { ids ->
            val idSet = ids.toSet()
            val names = library.map { it.channelName }.distinctBy { it.lowercase() }
            AlertDialog(
                onDismissRequest = { mergeIds = null },
                title = { Text(t(if (ids.size == 1) "move_link_title" else "merge_title")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t("merge_help", ids.size), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(mergeName, { mergeName = it }, singleLine = true, label = { Text(t("name")) },
                            modifier = Modifier.fillMaxWidth())
                        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            names.filter { mergeName.isBlank() || it.contains(mergeName.trim(), true) }.take(40).forEach { n ->
                                GroupChip(n, n.equals(mergeName.trim(), true)) { mergeName = n }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(enabled = mergeName.isNotBlank(), onClick = {
                        val name = mergeName.trim()
                        val sib = library.firstOrNull { it.id !in idSet && it.channelName.trim().equals(name, true) }
                        val chosen = library.filter { it.id in idSet }
                        val group = sib?.group ?: chosen.firstOrNull()?.group.orEmpty()
                        val logo = sib?.logo?.ifBlank { null } ?: chosen.firstOrNull { it.logo.isNotBlank() }?.logo.orEmpty()
                        fun upd(l: List<StreamItem>) = l.map {
                            if (it.id in idSet) it.copy(channel = sib?.channelName ?: name, group = group, logo = it.logo.ifBlank { logo }) else it
                        }
                        // keep the channel's links side by side, right after its first link
                        val moved = upd(library).filter { it.id in idSet }
                        val rest = upd(library).filter { it.id !in idSet }.toMutableList()
                        val at = rest.indexOfFirst { it.channelName.trim().equals(name, true) && it.group == group }
                            .let { i -> if (i < 0) rest.size else (rest.indexOfLast { it.channelName.trim().equals(name, true) && it.group == group } + 1) }
                        rest.addAll(at, moved)
                        saveLibrary(rest)
                        saveRecents(upd(recents))
                        mergeIds = null
                    }) { Text(t("accept")) }
                },
                dismissButton = { TextButton(onClick = { mergeIds = null }) { Text(t("cancel")) } }
            )
        }

        editChan?.let { links ->
            val ids = links.map { it.id }.toSet()
            val oldName = links.first().channelName
            AlertDialog(
                onDismissRequest = { editChan = null },
                title = { Text(t("edit_channel_title")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChannelAvatar(links.first().copy(name = editChanName.ifBlank { oldName }, logo = editChanLogo.trim()), size = 44)
                            OutlinedTextField(editChanName, { editChanName = it }, singleLine = true, label = { Text(t("name")) },
                                modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(editChanLogo, { editChanLogo = it }, singleLine = true, label = { Text(t("logo_url")) },
                            modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(editChanGroup, { editChanGroup = it }, singleLine = true, label = { Text(t("edit_group")) },
                            modifier = Modifier.fillMaxWidth())
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GroupChip(t("no_group"), editChanGroup.isBlank()) { editChanGroup = "" }
                            allGroups.forEach { g -> GroupChip(g, editChanGroup == g) { editChanGroup = g } }
                        }
                    }
                },
                confirmButton = {
                    Button(enabled = editChanName.isNotBlank(), onClick = {
                        val newName = editChanName.trim()
                        fun upd(l: List<StreamItem>) = l.map {
                            if (it.id !in ids) it else it.copy(
                                channel = newName,
                                // a link that carried the channel's name as its own follows the rename
                                name = if (it.channel.isBlank() && it.name == oldName) newName else it.name,
                                logo = editChanLogo.trim(), group = editChanGroup.trim()
                            )
                        }
                        saveLibrary(upd(library))
                        saveRecents(upd(recents))
                        editChan = null
                    }) { Text(t("save")) }
                },
                dismissButton = { TextButton(onClick = { editChan = null }) { Text(t("cancel")) } }
            )
        }
}

@Composable
private fun EmptyPlayer() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { AppIcons.Play(Accent, 30.dp) }
        Text(t("pick_channel"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            t("pick_channel_help"),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private sealed interface SidebarRow {
    data class Header(
        val key: String, val title: String, val count: Int, val expanded: Boolean, val star: Boolean,
        val linkIds: List<String> = emptyList()
    ) : SidebarRow
    /** A channel: one name and logo with one or more links inside. */
    data class Chan(
        val key: String, val section: String, val name: String, val links: List<StreamItem>, val expanded: Boolean
    ) : SidebarRow
    data class Channel(
        val key: String, val item: StreamItem, val indented: Boolean, val section: String
    ) : SidebarRow
}

@Composable
internal fun Sidebar(
    modifier: Modifier,
    expanded: Set<String>,
    onToggleSection: (String) -> Unit,
    onMoveGroup: (String, Int) -> Unit,
    onDropGroup: (name: String, toIndex: Int) -> Unit,
    onDropChannel: (ids: List<String>, refId: String?, after: Boolean, group: String?) -> Unit,
    onPinGroup: (String) -> Unit,
    library: List<StreamItem>,
    recents: List<StreamItem>,
    allGroups: List<String>,
    onManageGroups: () -> Unit,
    currentId: String?,
    quickInput: String,
    onQuickInput: (String) -> Unit,
    tab: Int, onTab: (Int) -> Unit,
    query: String, onQuery: (String) -> Unit,
    canAddSecond: Boolean,
    programFor: (String) -> String? = { null },
    onAddSecond: (StreamItem) -> Unit,
    onPlay: (StreamItem) -> Unit,
    onPlayQuick: () -> Unit,
    pickingSecond: Boolean,
    onToggleFavorite: (StreamItem) -> Unit,
    onEdit: (StreamItem) -> Unit,
    onCopy: (StreamItem) -> Unit,
    onUngroup: (StreamItem) -> Unit,
    onDelete: (StreamItem) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
    /** When the server's list was last uploaded, already formatted; blank when unknown. */
    serverDate: String = "",
    onEditChannel: (List<StreamItem>) -> Unit = {},
    onToggleChannelFavorite: (List<StreamItem>) -> Unit = {},
    onDeleteMany: (List<String>) -> Unit = {},
    onDeleteGroup: (String, List<String>) -> Unit = { _, ids -> onDeleteMany(ids) },
    ciriacoBusy: Boolean = false,
    onRefreshCiriaco: () -> Unit = {},
    agenda: List<AgendaEvent> = emptyList(),
    agendaNow: Long = 0L,
    agendaStatus: String = "",
    hasCiriacoUrl: Boolean = false,
    /** Gather these links under one channel (asks for its name). */
    onMerge: (List<String>) -> Unit = {},
    onRegroup: (List<String>) -> Unit = {},
    /** A link dropped on a channel: id, neighbour link, after it?, channel name, group (null: unchanged). */
    onMoveLink: (id: String, refId: String?, after: Boolean, channel: String, group: String?) -> Unit = { _, _, _, _, _ -> }
) {
    val searching = query.isNotBlank()
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteChannel by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var deleteGroupAsk by remember { mutableStateOf<Triple<String, Int, List<String>>?>(null) }
    fun toggleIds(ids: List<String>) {
        selected = if (ids.isNotEmpty() && ids.all { it in selected }) selected - ids.toSet() else selected + ids
    }
    fun matches(i: StreamItem) = !searching || i.name.contains(query, true) || i.channelName.contains(query, true) || i.id.contains(query, true)

    var dragKey by remember { mutableStateOf<String?>(null) }
    // While a whole group is being dragged every group is folded, so the list is short and all headers stay on screen
    val draggingGroup = dragKey?.startsWith("h|g:") == true

    val rows: List<SidebarRow> = buildList {
        if (tab == 1) {
            recents.filter(::matches).forEach { add(SidebarRow.Channel("r|${it.id}", it, false, "")) }
        } else {
            val favChans = library.filter { it.isFavorite }.map { it.channelName.trim().lowercase() }.toSet()
            val favs = library.filter { it.channelName.trim().lowercase() in favChans && it.verified && it.failures == 0 && matches(it) }
            val ungrouped = library.filter { it.group.isBlank() && matches(it) }
            val flat = allGroups.isEmpty() && favs.isEmpty()
            /** Groups the links into channels (same channel name) and adds a channel row, plus its links when open. */
            fun addChannels(key: String, items: List<StreamItem>, open: Boolean): Int {
                val chans = items.groupBy { it.channelName.trim().lowercase() }
                if (open) chans.values.forEach { links ->
                    val name = links.first().channelName
                    val ck = "$key|c:${name.lowercase().replace('|', '¦')}"
                    // a single-link channel only unfolds when asked to (its arrow); searching unfolds the others
                    val chanOpen = (links.size > 1 && searching) || ck in expanded
                    add(SidebarRow.Chan(ck, key, name, links, chanOpen))
                    if (chanOpen) links.forEach { add(SidebarRow.Channel("$key|${it.id}", it, true, key)) }
                }
                return chans.size
            }
            fun section(key: String, title: String, items: List<StreamItem>, star: Boolean = false) {
                if (items.isEmpty() && searching) return
                val open = (searching || key in expanded) && !draggingGroup
                val at = size
                add(SidebarRow.Header(key, title, 0, open, star, items.map { it.id }))
                addChannels(key, items, open)
                // the header shows how many channels (not links) it holds
                set(at, SidebarRow.Header(key, title, items.groupBy { it.channelName.trim().lowercase() }.size, open, star, items.map { it.id }))
            }
            if (flat) addChannels("u", ungrouped, true)
            else {
                if (favs.isNotEmpty()) section("★", "Favoritos", favs, star = true)
                allGroups.forEach { g -> section("g:$g", g, library.filter { it.group == g && matches(it) }) }
                if (ungrouped.isNotEmpty()) section("∅", t("no_group"), ungrouped)
            }
        }
    }

    // ---- Drag & drop (groups and channels) ----
    val dragEnabled = tab == 0 && !searching && !selecting
    val rowsNow by rememberUpdatedState(rows)
    val libraryNow by rememberUpdatedState(library)
    val groupsNow by rememberUpdatedState(allGroups)
    val dropGroup by remember { mutableStateOf(onDropGroup, referentialEqualityPolicy()) }.apply { value = onDropGroup }
    val dropChannel by remember { mutableStateOf(onDropChannel, referentialEqualityPolicy()) }.apply { value = onDropChannel }
    val onMoveLinkNow by rememberUpdatedState(onMoveLink)
    val listState = rememberLazyListState()
    var pointerY by remember { mutableFloatStateOf(0f) }
    var dropTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var scrollDir by remember { mutableIntStateOf(0) }

    fun rowKeyOf(r: SidebarRow) = when (r) {
        is SidebarRow.Header -> "h|${r.key}"
        is SidebarRow.Chan -> r.key
        is SidebarRow.Channel -> r.key
    }

    fun recompute() {
        val k = dragKey ?: return
        val info = listState.layoutInfo
        val y = pointerY
        val others = info.visibleItemsInfo.filter { it.key != k }
        // Past either end of the list the nearest row counts, so the drop never silently disappears
        val hit = others.firstOrNull { y >= it.offset && y < it.offset + it.size }
            ?: others.lastOrNull()?.takeIf { y >= it.offset + it.size }
            ?: others.firstOrNull()?.takeIf { y < it.offset }
        dropTarget = if (k.startsWith("h|g:")) {
            // Dragging a whole group: it can only land before or after another group, never inside one.
            // Pointing at any row of group X means "before X" in the upper half of X's block, "after X" in the lower half.
            hit?.let { h ->
                val hk = h.key as String
                val section = when {
                    hk.startsWith("h|g:") -> hk.removePrefix("h|")
                    hk.startsWith("g:") -> hk.substringBeforeLast("|")
                    else -> null
                }
                if (section == null || "h|$section" == k) null
                else {
                    val block = info.visibleItemsInfo.filter { it.key == "h|$section" || (it.key as? String)?.startsWith("$section|") == true }
                    val top = block.minOf { it.offset }.toFloat()
                    val last = block.maxByOrNull { it.offset + it.size }!!
                    val bottom = (last.offset + last.size).toFloat()
                    if (y < (top + bottom) / 2f) "h|$section" to false else (last.key as String) to true
                }
            }
        } else hit?.let { (it.key as String) to (y > it.offset + it.size / 2f) }
        val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
        // Only auto-scroll when there is somewhere to scroll to
        scrollDir = when {
            y < 36f && listState.canScrollBackward -> -1
            y > viewport - 36f && listState.canScrollForward -> 1
            else -> 0
        }
    }

    fun endDrag(commit: Boolean) {
        val k = dragKey
        val t = dropTarget
        dragKey = null; pointerY = 0f; dropTarget = null; scrollDir = 0
        if (!commit || k == null || t == null) return
        val dragged = rowsNow.firstOrNull { rowKeyOf(it) == k } ?: return
        val target = rowsNow.firstOrNull { rowKeyOf(it) == t.first } ?: return
        val after = t.second
        when (dragged) {
            is SidebarRow.Header -> {
                val g = dragged.title
                val tg = when (target) {
                    is SidebarRow.Header -> target.key.takeIf { it.startsWith("g:") }?.removePrefix("g:")
                    is SidebarRow.Chan -> target.section.takeIf { it.startsWith("g:") }?.removePrefix("g:")
                    is SidebarRow.Channel -> target.section.takeIf { it.startsWith("g:") }?.removePrefix("g:")
                } ?: return
                val from = groupsNow.indexOf(g)
                if (from < 0) return
                var to = groupsNow.indexOf(tg) + if (after) 1 else 0
                if (from < to) to -= 1
                if (to != from) dropGroup(g, to)
            }
            is SidebarRow.Chan -> {
                val ids = dragged.links.map { it.id }
                // A channel can land next to another channel (or on one of its links), or at the end of a group
                val tgtChan = when (target) {
                    is SidebarRow.Chan -> target
                    is SidebarRow.Channel -> rowsNow.filterIsInstance<SidebarRow.Chan>()
                        .firstOrNull { c -> c.section == target.section && c.links.any { it.id == target.item.id } }
                    is SidebarRow.Header -> null
                }
                if (tgtChan != null) {
                    if (tgtChan.key == dragged.key) return
                    val grp = when {
                        tgtChan.section.startsWith("g:") -> tgtChan.links.first().group
                        tgtChan.section == "★" -> null
                        else -> ""
                    }
                    dropChannel(ids, if (after) tgtChan.links.last().id else tgtChan.links.first().id, after, grp)
                } else if (target is SidebarRow.Header) when {
                    target.key.startsWith("g:") -> {
                        val g = target.key.removePrefix("g:")
                        dropChannel(ids, libraryNow.lastOrNull { it.group == g && it.id !in ids }?.id, true, g)
                    }
                    target.key == "∅" ->
                        dropChannel(ids, libraryNow.lastOrNull { it.group.isBlank() && it.id !in ids }?.id, true, "")
                }
            }
            is SidebarRow.Channel -> {
                // A link joins the channel it is dropped on (or on one of whose links), in that spot
                val tgtChan = when (target) {
                    is SidebarRow.Chan -> target
                    is SidebarRow.Channel -> rowsNow.filterIsInstance<SidebarRow.Chan>()
                        .firstOrNull { c -> c.section == target.section && c.links.any { it.id == target.item.id } }
                    is SidebarRow.Header -> null
                } ?: return
                val grp = when {
                    tgtChan.section.startsWith("g:") -> tgtChan.links.first().group
                    else -> null
                }
                val ref = when {
                    target is SidebarRow.Channel && target.item.id != dragged.item.id -> target.item.id
                    after -> tgtChan.links.last().id
                    else -> tgtChan.links.first().id
                }
                if (ref == dragged.item.id) return
                onMoveLinkNow(dragged.item.id, ref, after, tgtChan.name, grp)
            }
        }
    }

    // Auto-scroll while dragging near the top/bottom edge, keeping the dragged row under the pointer
    LaunchedEffect(scrollDir, dragKey) {
        while (dragKey != null && scrollDir != 0) {
            listState.scrollBy(14f * scrollDir)
            recompute()
            kotlinx.coroutines.delay(16)
        }
    }

    deleteChannel?.let { (chName, chIds) ->
        AlertDialog(
            onDismissRequest = { deleteChannel = null },
            title = { Text(t("delete_channel")) },
            text = { Text(t("delete_channel_ask", chName, chIds.size)) },
            confirmButton = { TextButton(onClick = { onDeleteMany(chIds); deleteChannel = null }) { Text(t("delete_selected"), color = FailRed) } },
            dismissButton = { TextButton(onClick = { deleteChannel = null }) { Text(t("cancel")) } }
        )
    }
    deleteGroupAsk?.let { (gName, gChannels, gIds) ->
        AlertDialog(
            onDismissRequest = { deleteGroupAsk = null },
            title = { Text(t("delete_group")) },
            text = { Text(t("delete_group_ask", gName, gChannels, gIds.size)) },
            confirmButton = { TextButton(onClick = { onDeleteGroup(gName, gIds); deleteGroupAsk = null }) { Text(t("delete_selected"), color = FailRed) } },
            dismissButton = { TextButton(onClick = { deleteGroupAsk = null }) { Text(t("cancel")) } }
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(t("delete_selected_title", selected.size)) },
        text = { Text(t("delete_selected_text")) },
        confirmButton = {
            Button(onClick = {
                onDeleteMany(selected.toList()); confirmDelete = false; selecting = false; selected = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = FailRed)) { Text(t("delete_selected")) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("cancel")) } }
    )

    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ID field + play + import
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactField(quickInput, onQuickInput, "ID", Modifier.weight(1f), onSubmit = onPlayQuick)
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (quickInput.isNotBlank()) Accent else Color.White.copy(alpha = 0.08f))
                        .let { if (quickInput.isNotBlank()) it.clickable(onClick = onPlayQuick) else it },
                    contentAlignment = Alignment.Center
                ) { AppIcons.Play(Color.White, 14.dp) }
                Row(
                    Modifier.height(34.dp).clip(RoundedCornerShape(8.dp)).background(Accent.copy(alpha = 0.16f))
                        .clickable(onClick = onImport).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AppIcons.Plus(Accent, 12.dp)
                    Text(t("import"), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Tabs
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.05f)).padding(3.dp)
            ) {
                listOf(2 to "Ciriaco", 0 to t("groups"), 1 to t("recents")).forEach { (i, label) ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                            .background(if (tab == i) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { onTab(i) }.padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label, fontSize = 12.sp,
                            fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (tab == i) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (pickingSecond) Text(
                t("pick_second_hint"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(LiveRed.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 8.dp)
            )

            // Search + manage groups
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactField(query, onQuery, t("search_channel"), Modifier.weight(1f))
            }

            if (selecting) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Accent.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val allIds = rows.filterIsInstance<SidebarRow.Channel>().map { it.item.id }.distinct()
                Text(t("selected_n", selected.size), fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(t("regroup"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Accent,
                    modifier = Modifier.clickable(enabled = selected.isNotEmpty()) { onRegroup(selected.toList()); selecting = false; selected = emptySet() })
                Text(t("merge"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Accent,
                    modifier = Modifier.clickable(enabled = selected.isNotEmpty()) { onMerge(selected.toList()); selecting = false; selected = emptySet() })
                Text(t("select_all"), fontSize = 12.sp, color = Accent, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { selected = if (allIds.all { it in selected }) emptySet() else allIds.toSet() })
                Text(t("delete_selected"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else FailRed,
                    modifier = Modifier.clickable(enabled = selected.isNotEmpty()) { confirmDelete = true })
                Text(t("cancel"), fontSize = 12.sp, modifier = Modifier.clickable { selecting = false; selected = emptySet() })
            }

            if (tab == 2) {
                AgendaPane(
                    agenda, agendaNow.takeIf { it > 0 } ?: System.currentTimeMillis(), library, currentId, query, agendaStatus, ciriacoBusy, hasCiriacoUrl,
                    onRefreshCiriaco, onPlay, Modifier.weight(1f).fillMaxWidth()
                )
            } else if (rows.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            searching -> t("no_results")
                            tab == 1 -> t("nothing_watched")
                            else -> t("import_to_start")
                        },
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    items(rows, key = {
                        when (it) {
                            is SidebarRow.Header -> "h|${it.key}"
                            is SidebarRow.Chan -> it.key
                            is SidebarRow.Channel -> it.key
                        }
                    }) { row ->
                        val rk = rowKeyOf(row)
                        val isDragged = dragKey == rk
                        val draggable = dragEnabled && (row is SidebarRow.Chan || (row is SidebarRow.Channel && row.indented) || (row is SidebarRow.Header && row.key.startsWith("g:")))
                        // The gesture sits OUTSIDE the translated layer: inside it, the row following the pointer
                        // would shrink the deltas it receives and the drag would drift or stall.
                        val rowMod = Modifier
                            .dragReorder(
                                enabled = draggable, rowKey = rk,
                                onStart = {
                                    pointerY = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == rk }?.let { it.offset + it.size / 2f } ?: 0f
                                    dragKey = rk; recompute()
                                },
                                onMove = { pointerY += it; recompute() },
                                onEnd = { endDrag(it) }
                            )
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) {
                                    val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == rk }
                                    if (me != null) pointerY - (me.offset + me.size / 2f) else 0f
                                } else 0f
                                alpha = if (isDragged) 0.85f else 1f
                            }
                        Box(rowMod) {
                        when (row) {
                            is SidebarRow.Header -> Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .clickable { if (selecting) toggleIds(row.linkIds) else onToggleSection(row.key) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selecting) SelectBox(row.linkIds.isNotEmpty() && row.linkIds.all { it in selected })
                                AppIcons.Chevron(MaterialTheme.colorScheme.onSurfaceVariant, row.expanded, 12.dp)
                                if (row.star) AppIcons.Star(Gold, true, 14.dp)
                                Text(
                                    row.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)
                                )
                                Text("${row.count}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (row.key.equals("g:$CIRIACO", true)) {
                                    if (ciriacoBusy) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                    else IconTap(onRefreshCiriaco) { AppIcons.Refresh(MaterialTheme.colorScheme.primary, 15.dp) }
                                }
                                if (row.key.startsWith("g:")) {
                                    var gmenu by remember { mutableStateOf(false) }
                                    val idx = allGroups.indexOf(row.title)
                                    Box {
                                        IconTap({ gmenu = true }) { AppIcons.MoreVert(MaterialTheme.colorScheme.onSurfaceVariant, 14.dp) }
                                        DropdownMenu(expanded = gmenu, onDismissRequest = { gmenu = false }) {
                                            if (idx > 0) {
                                                DropdownMenuItem(text = { Text(t("pin_top")) }, onClick = { gmenu = false; onPinGroup(row.title) })
                                                DropdownMenuItem(text = { Text(t("move_up")) }, onClick = { gmenu = false; onMoveGroup(row.title, -1) })
                                            }
                                            if (idx in 0 until allGroups.lastIndex) {
                                                DropdownMenuItem(text = { Text(t("move_down")) }, onClick = { gmenu = false; onMoveGroup(row.title, 1) })
                                            }
                                            DropdownMenuItem(text = { Text(t("manage_groups")) }, onClick = { gmenu = false; onManageGroups() })
                                            DropdownMenuItem(text = { Text(t("delete_group"), color = FailRed) }, onClick = { gmenu = false; deleteGroupAsk = Triple(row.title, row.count, row.linkIds) })
                                        }
                                    }
                                }
                            }
                            is SidebarRow.Chan -> {
                                val ids = row.links.map { it.id }
                                ChanRow(
                                    name = row.name, links = row.links, expanded = row.expanded, program = programFor(row.name),
                                    playing = currentId != null && currentId in ids,
                                    selecting = selecting, selected = ids.all { it in selected },
                                    // a channel with a single link plays it straight away; with several it unfolds
                                    onClick = { if (selecting) toggleIds(ids) else if (row.links.size == 1) onPlay(row.links.first()) else onToggleSection(row.key) },
                                    onToggleLinks = { onToggleSection(row.key) },
                                    onPlayBest = {
                                        if (selecting) toggleIds(ids)
                                        else onPlay(row.links.sortedWith(compareByDescending<StreamItem> { it.verified }.thenBy { it.failures }.thenByDescending { it.speed }).first())
                                    },
                                    onToggleFavorite = { onToggleChannelFavorite(row.links) },
                                    // its only link is not listed below, so the channel itself offers "watch as second video"
                                    onAddSecond = row.links.singleOrNull()?.takeIf { canAddSecond && it.id != currentId }?.let { l -> { onAddSecond(l) } },
                                    onEdit = { onEditChannel(row.links) },
                                    onDelete = { deleteChannel = row.name to ids }
                                )
                            }
                            is SidebarRow.Channel -> ChannelRow(
                                item = row.item,
                                indented = row.indented,
                                linkMode = row.indented,
                                selecting = selecting, selected = row.item.id in selected,
                                onSelectToggle = { toggleIds(listOf(row.item.id)) },
                                onMove = { onMerge(listOf(row.item.id)) },
                                playing = row.item.id == currentId,
                                inGroup = row.section.startsWith("g:"),
                                onAddSecond = if (canAddSecond && row.item.id != currentId) ({ onAddSecond(row.item) }) else null,
                                recentsTab = tab == 1,
                                onPlay = { onPlay(row.item) },
                                onToggleFavorite = { onToggleFavorite(row.item) },
                                onEdit = { onEdit(row.item) },
                                onCopy = { onCopy(row.item) },
                                onUngroup = { onUngroup(row.item) },
                                onDelete = { onDelete(row.item) }
                            )
                        }
                        // Drop indicator
                        val tgt = dropTarget
                        if (dragKey != null && tgt != null && tgt.first == rk) {
                            val draggingChannel = dragKey?.startsWith("h|") == false
                            if (row is SidebarRow.Header && draggingChannel) {
                                Box(Modifier.matchParentSize().clip(RoundedCornerShape(8.dp)).background(Accent.copy(alpha = 0.22f)))
                            } else {
                                Box(
                                    Modifier.align(if (tgt.second) Alignment.BottomStart else Alignment.TopStart)
                                        .fillMaxWidth().height(2.dp).background(Accent)
                                )
                            }
                        }
                        }
                    }
                }
            }

            if (serverDate.isNotBlank()) Text(
                t("server_list_date", serverDate), fontSize = 11.sp, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp)
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("channels_n", library.channelCount()), fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp).weight(1f)
                )
                Box(
                    Modifier.testTag("select_mode").clip(RoundedCornerShape(6.dp))
                        .background(if (selecting) Accent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { selecting = !selecting; selected = emptySet() }.padding(8.dp)
                ) {
                    AppIcons.Select(if (selecting) Accent else MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
                }
                Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onSettings).padding(8.dp)) {
                    AppIcons.Gear(MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
                }
                if (library.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onExport).padding(8.dp)) {
                    AppIcons.Export(MaterialTheme.colorScheme.onSurfaceVariant, 18.dp)
                }
            }
        }
    }
}

@Composable
private fun SelectBox(checked: Boolean) {
    Box(
        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
            .background(if (checked) Accent else Color.White.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) { if (checked) AppIcons.Check(Color.White, 12.dp) }
}

/** A channel: avatar and name, a dropdown with its links, favorite and a play button for the best link. */
@Composable
private fun ChanRow(
    name: String, links: List<StreamItem>, expanded: Boolean, playing: Boolean,
    selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onPlayBest: () -> Unit, onToggleFavorite: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    onLongClick: () -> Unit = {},
    onAddSecond: (() -> Unit)? = null,
    program: String? = null,
    onToggleLinks: () -> Unit = {}
) {
    var menu by remember { mutableStateOf(false) }
    val logo = links.firstOrNull { it.logo.isNotBlank() }?.logo.orEmpty()
    val avatarItem = links.first().copy(name = name, logo = logo)
    val favorite = links.any { it.isFavorite }
    val verified = links.any { it.verified && it.failures == 0 }
    val allFailed = links.all { it.failures > 0 }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (playing) Accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 6.dp, end = 2.dp, top = 5.dp, bottom = 5.dp)
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (selecting) SelectBox(selected)
        ChannelAvatar(avatarItem, size = 32)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    name, maxLines = 2, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = if (playing) Accent else MaterialTheme.colorScheme.onSurface,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (verified) AppIcons.Check(VerifiedGreen, 13.dp)
                else if (allFailed) AppIcons.Close(FailRed, 11.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (links.size == 1) t("link_one") else t("links_n", links.size),
                    maxLines = 1, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!selecting) {
            if (onAddSecond != null) IconTap(onAddSecond) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) { AppIcons.Plus(Color.White, 13.dp) }
            } else Spacer(Modifier.size(32.dp))
            // the list of links can always be opened, even with a single link (the row itself plays it)
            IconTap(onToggleLinks) { AppIcons.Chevron(MaterialTheme.colorScheme.onSurfaceVariant, expanded, 13.dp) }
            IconTap(onPlayBest) { AppIcons.Play(MaterialTheme.colorScheme.onSurfaceVariant, 14.dp) }
            IconTap(onToggleFavorite) {
                AppIcons.Star(if (favorite) Gold else MaterialTheme.colorScheme.onSurfaceVariant, favorite, 17.dp)
            }
            Box {
                IconTap({ menu = true }) { AppIcons.MoreVert(MaterialTheme.colorScheme.onSurfaceVariant, 16.dp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(t("play_best")) }, onClick = { menu = false; onPlayBest() })
                    DropdownMenuItem(text = { Text(t(if (expanded) "hide_links" else "show_links")) }, onClick = { menu = false; onToggleLinks() })
                    DropdownMenuItem(text = { Text(t("edit_menu")) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(t("delete_channel"), color = FailRed) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
    // What is on now gets its own line across the whole row, so it can actually be read
    if (program != null) Text(
        program, maxLines = 1, fontSize = 11.sp, color = Accent.copy(alpha = 0.95f),
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(start = if (selecting) 68.dp else 41.dp, end = 8.dp, top = 1.dp)
    )
    }
}

/** One link: either a whole entry (recents) or, in [linkMode], a line inside a channel showing its id and result. */
@Composable
private fun ChannelRow(
    item: StreamItem, indented: Boolean, playing: Boolean, inGroup: Boolean, recentsTab: Boolean,
    onAddSecond: (() -> Unit)?,
    onPlay: () -> Unit, onToggleFavorite: () -> Unit, onEdit: () -> Unit, onCopy: () -> Unit,
    onUngroup: () -> Unit, onDelete: () -> Unit,
    linkMode: Boolean = false, selecting: Boolean = false, selected: Boolean = false, onSelectToggle: () -> Unit = {},
    onMove: () -> Unit = {}, onLongClick: () -> Unit = {}
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = if (indented) 30.dp else 0.dp).clip(RoundedCornerShape(10.dp))
            .background(if (playing) Accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = if (selecting) onSelectToggle else onPlay)
            .padding(start = 6.dp, end = 2.dp, top = if (linkMode) 3.dp else 5.dp, bottom = if (linkMode) 3.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (selecting) SelectBox(selected)
        if (!linkMode) ChannelAvatar(item, size = 32)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    if (linkMode) item.id else item.name, maxLines = 1,
                    fontSize = if (linkMode) 11.sp else 13.sp, fontWeight = FontWeight.Medium,
                    color = if (playing) Accent else MaterialTheme.colorScheme.onSurface,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.failures > 0) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AppIcons.Close(FailRed, 10.dp)
                    Text("${item.failures}", fontSize = 11.sp, color = FailRed, fontWeight = FontWeight.Bold)
                } else if (item.verified) AppIcons.Check(VerifiedGreen, 13.dp)
            }
            if (!linkMode) Text(
                item.id, maxLines = 1, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        if (!selecting) {
            // the slot is always reserved so the rows do not reflow when playback starts or stops
            if (onAddSecond != null) IconTap(onAddSecond) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) { AppIcons.Plus(Color.White, 13.dp) }
            } else Spacer(Modifier.size(32.dp))
            if (!linkMode) IconTap(onToggleFavorite) {
                AppIcons.Star(if (item.isFavorite) Gold else MaterialTheme.colorScheme.onSurfaceVariant, item.isFavorite, 17.dp)
            }
            Box {
                IconTap({ menu = true }) { AppIcons.MoreVert(MaterialTheme.colorScheme.onSurfaceVariant, 16.dp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(t("copy_id")) }, onClick = { menu = false; onCopy() })
                    DropdownMenuItem(text = { Text(t("edit_menu")) }, onClick = { menu = false; onEdit() })
                    if (linkMode) DropdownMenuItem(text = { Text(t("move_to_channel")) }, onClick = { menu = false; onMove() })
                    if (inGroup && !linkMode) DropdownMenuItem(text = { Text(t("remove_from_group", item.group)) }, onClick = { menu = false; onUngroup() })
                    DropdownMenuItem(
                        text = { Text(if (recentsTab) t("remove_recent") else t("remove_list")) },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}

/** Slim single-line text field (34 dp) used for the id and search inputs. */
@Composable
internal fun CompactField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, onSubmit: (() -> Unit)? = null
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
        modifier = modifier.height(34.dp).onPreviewKeyEvent {
            if (onSubmit != null && it.key == androidx.compose.ui.input.key.Key.Enter &&
                it.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
            ) { onSubmit(); true } else false
        },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        }
    )
}

@Composable
private fun IconTap(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.clip(CircleShape).clickable(onClick = onClick).padding(5.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label, fontSize = 11.sp, maxLines = 1,
        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Accent else Color.White.copy(alpha = 0.07f))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 5.dp)
    )
}

@Composable
private fun SidebarField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, modifier = modifier.heightIn(min = 42.dp),
        placeholder = { Text(hint, fontSize = 13.sp) },
        textStyle = TextStyle(fontSize = 13.sp),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent,
            unfocusedBorderColor = Color.Transparent,
            unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
            focusedContainerColor = Color.White.copy(alpha = 0.08f)
        )
    )
}


@Composable
private fun UpdateBanner(
    info: UpdateInfo, progress: Int?, ready: Boolean, error: String?,
    onRestart: () -> Unit, onDownload: () -> Unit, onDismiss: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().background(Accent.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            when {
                ready -> t("update_ready", info.version)
                progress != null -> t("update_downloading", info.version, progress)
                error != null -> t("update_failed_auto", error)
                else -> t("update_banner", info.version, AppInfo.VERSION)
            },
            fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f)
        )
        if (progress == null) Text(
            t(if (ready) "update_restart" else "update_download"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (ready) VerifiedGreen.copy(alpha = 0.85f) else Accent)
                .clickable(onClick = if (ready) onRestart else onDownload)
                .padding(horizontal = 12.dp, vertical = 5.dp)
        )
        Box(Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(5.dp), contentAlignment = Alignment.Center) {
            AppIcons.Close(MaterialTheme.colorScheme.onSurfaceVariant, 12.dp)
        }
    }
}


/**
 * Vertical drag for list rows. Mouse: drag immediately. Touch: long-press first, so scrolling still works.
 */
private fun Modifier.dragReorder(
    enabled: Boolean,
    rowKey: String,
    onStart: () -> Unit,
    onMove: (Float) -> Unit,
    onEnd: (commit: Boolean) -> Unit,
    onLongPress: () -> Unit = {}
): Modifier = if (!enabled) this else pointerInput(rowKey) {
    try {
    if (IsAndroid) {
        // Long press then drag moves the row; a long press released without moving selects it
        var moved = false
        detectDragGesturesAfterLongPress(
            onDragStart = { moved = false; onStart() },
            onDragEnd = { if (moved) onEnd(true) else { onEnd(false); onLongPress() } },
            onDragCancel = { onEnd(false) },
            onDrag = { change, amount -> change.consume(); if (kotlin.math.abs(amount.y) > 0.5f) moved = true; onMove(amount.y) }
        )
    } else {
        detectDragGestures(
            onDragStart = { onStart() },
            onDragEnd = { onEnd(true) },
            onDragCancel = { onEnd(false) },
            onDrag = { change, amount -> change.consume(); onMove(amount.y) }
        )
    }
    } finally {
        // If the gesture is torn down without a proper end (row disposed...), the drag state must not stay stuck
        onEnd(false)
    }
}


/** Title (left) and a close button (top right) drawn over one of the players in the split view. */
@Composable
private fun PaneChrome(title: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Text(
            title, fontSize = 12.sp, maxLines = 1, color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 3.dp).widthIn(max = 220.dp)
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.85f)).clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) { AppIcons.Close(Color.White, 12.dp) }
    }
}



/** Channel name reduced to what identifies it: no accents, no brackets, no "app / gratis / hd" words. */
private fun agendaKey(name: String): String =
    java.text.Normalizer.normalize(name.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[\\[(].*?[\\])]"), " ")
        .replace(Regex("[^a-z0-9+ ]"), " ")
        .split(' ').filter { it.isNotBlank() && it !in setOf("app", "gratis", "free", "hd", "fhd", "uhd", "4k", "sd") }
        .joinToString(" ")

/** The Ciriaco tab: upcoming events of the agenda page, each unfolding into the channels that show it. */
@Composable
private fun AgendaPane(
    events: List<AgendaEvent>,
    nowMs: Long,
    library: List<StreamItem>,
    currentId: String?,
    query: String,
    status: String,
    busy: Boolean,
    hasUrl: Boolean,
    onRefresh: () -> Unit,
    onPlay: (StreamItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf<String?>(null) }   // null = all, "·live" = running now, else a sport
    var open by remember { mutableStateOf(setOf<String>()) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val upcoming = remember(events, nowMs / 60_000) { Agenda.upcoming(events, nowMs) }
    val sports = remember(upcoming) { upcoming.map { it.sport }.filter { it.isNotBlank() }.distinct() }
    val shown = upcoming.filter { e ->
        (filter == null || (filter == "·live" && e.start <= nowMs) || filter == e.sport) &&
            (query.isBlank() || e.title.contains(query, true) || e.comp.contains(query, true) || e.sport.contains(query, true) || e.links.any { it.channel.contains(query, true) })
    }
    val byId = remember(library) { library.associateBy { it.id } }
    // Channels of the user's own list (not Ciriaco's), by simplified name, for events that name a channel without a link
    val ownChannels = remember(library) {
        library.filter { !it.group.equals(CIRIACO, true) }.groupBy { agendaKey(it.channelName) }.filterKeys { it.isNotBlank() }
    }
    fun resolve(e: AgendaEvent): List<AgendaLink> = buildList {
        e.links.forEach { l ->
            if (l.id.isNotBlank()) { add(l); return@forEach }
            val key = agendaKey(l.channel)
            val found = if (key.isBlank()) emptyList() else ownChannels.filterKeys { it == key || it.startsWith("$key ") }.values
                .map { links -> links.sortedWith(compareByDescending<StreamItem> { it.verified && it.failures == 0 }.thenBy { it.failures }.thenByDescending { it.speed }).first() }
                .sortedBy { it.channelName.lowercase() }
            if (found.isEmpty()) add(l) else found.forEach { add(AgendaLink(it.id, it.channelName, t("agenda_from_list"))) }
        }
    }.distinctBy { it.id.ifBlank { "·" + it.channel } }
    val dayFmt = remember { java.text.SimpleDateFormat("EEEE d 'de' MMMM", java.util.Locale("es")) }
    val clock = remember { java.text.SimpleDateFormat("HH:mm") }
    val cal = java.util.Calendar.getInstance()
    fun dayOf(ms: Long): Long { cal.timeInMillis = ms; cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0); cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0); return cal.timeInMillis }
    val today = dayOf(nowMs)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("agenda_events", upcoming.size), fontSize = 12.sp, color = muted, modifier = Modifier.weight(1f), maxLines = 1)
            if (status.isNotBlank()) Text(status, fontSize = 11.sp, color = if (status.startsWith("✕")) FailRed else muted, maxLines = 1, modifier = Modifier.weight(2f, fill = false))
            if (busy) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            else IconTap(onRefresh) { AppIcons.Refresh(Accent, 16.dp) }
        }
        if (sports.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable fun chip(label: String, key: String?) {
                val on = filter == key
                Text(label, fontSize = 12.sp, maxLines = 1,
                    color = if (on) Color(0xFFB6D0FF) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Color(0xFF1B2F5E) else Color.White.copy(alpha = 0.06f))
                        .clickable { filter = key }.padding(horizontal = 11.dp, vertical = 5.dp))
            }
            chip(t("agenda_all"), null)
            chip(t("agenda_now"), "·live")
            sports.forEach { chip(it, it) }
        }
        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    when { !hasUrl && events.isEmpty() -> t("agenda_no_url"); busy -> t("ciriaco_updating"); else -> t("agenda_empty") },
                    fontSize = 13.sp, color = muted, modifier = Modifier.padding(24.dp)
                )
            }
        } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            var lastDay = -1L
            val rows = buildList<Any> { shown.forEach { e -> val d = dayOf(e.start); if (d != lastDay) { lastDay = d; add(d) }; add(e) } }
            items(rows, key = { if (it is Long) "d$it" else (it as AgendaEvent).key }) { r ->
                if (r is Long) {
                    val label = when ((r - today) / 86_400_000L) {
                        0L -> t("agenda_today"); 1L -> t("agenda_tomorrow"); else -> dayFmt.format(java.util.Date(r)).replaceFirstChar { it.uppercase() }
                    }
                    Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Accent, modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp))
                } else {
                    val e = r as AgendaEvent
                    val live = e.start <= nowMs
                    val inMin = ((e.start - nowMs) / 60_000L).toInt()
                    val expandedNow = e.key in open
                    val playingHere = currentId != null && e.links.any { it.id == currentId }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (live) LiveRed.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.04f))
                            .clickable { open = if (expandedNow) open - e.key else open + e.key }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(clock.format(java.util.Date(e.start)), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(42.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, color = if (playingHere) Accent else MaterialTheme.colorScheme.onSurface)
                                Text(listOf(e.sport, e.comp).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 11.sp, color = muted, maxLines = 2)
                            }
                            when {
                                live -> Text(t("agenda_live"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LiveRed).padding(horizontal = 7.dp, vertical = 2.dp))
                                inMin in 0..60 -> Text(t("agenda_soon", inMin), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ReplayAmber,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(ReplayAmber.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                            val shownLinks = resolve(e)
                            val playable = shownLinks.count { it.id.isNotBlank() }
                            Text(if (playable > 0) "$playable" else "—", fontSize = 11.sp, color = muted)
                        }
                        if (expandedNow) Column(Modifier.padding(start = 52.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            resolve(e).forEach { l ->
                                val item = byId[l.id]
                                val playable = l.id.isNotBlank()
                                val playing = playable && currentId == l.id
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (playing) Accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                        .then(if (playable) Modifier.clickable { onPlay(item ?: StreamItem(id = l.id, name = l.channel, group = CIRIACO, channel = l.channel)) } else Modifier.graphicsLayer { alpha = 0.55f })
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (playable) AppIcons.Play(if (playing) Accent else muted, 12.dp) else Spacer(Modifier.size(12.dp))
                                    Text(l.channel, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    if (!playable) Text(t("agenda_no_link"), fontSize = 10.sp, color = muted)
                                    if (l.source.isNotBlank()) Text(l.source, fontSize = 10.sp, color = muted, maxLines = 1,
                                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                    if (item != null && item.verified && item.failures == 0) AppIcons.Check(VerifiedGreen, 13.dp)
                                    else if (item != null && item.failures > 0) AppIcons.Close(FailRed, 12.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
