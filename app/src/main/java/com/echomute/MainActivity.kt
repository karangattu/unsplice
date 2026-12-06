package com.echomute

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            UnspliceTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    UnspliceApp()
                }
            }
        }
    }
}

/** Where the app is right now. [depth] orders screens so a deeper one slides in over a shallower one. */
private sealed interface Screen {
    val depth: Int
    data object Home : Screen { override val depth = 0 }
    data object Discover : Screen { override val depth = 1 }
    data object UpNext : Screen { override val depth = 2 }
    data class Show(val podcastId: String) : Screen { override val depth = 3 }
}

/**
 * Tabs drift in from the direction of travel. A show pushes in from the right over the library,
 * and slides away to the right again when the user goes back.
 */
private fun screenTransition(initial: Screen, target: Screen): ContentTransform {
    if (initial is Screen.Show || target is Screen.Show) {
        return if (target is Screen.Show) {
            slideInHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { it }
                .togetherWith(
                    slideOutHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Leave)) { -it / 4 } +
                        fadeOut(tween(UnspliceMotion.Slow))
                )
                .apply { targetContentZIndex = 1f }
        } else {
            (slideInHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { -it / 4 } + fadeIn(tween(UnspliceMotion.Quick)))
                .togetherWith(slideOutHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Leave)) { it })
                .apply { targetContentZIndex = -1f }
        }
    }
    val direction = if (target.depth >= initial.depth) 1 else -1
    return (slideInHorizontally(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) { direction * it / 12 } +
        fadeIn(tween(UnspliceMotion.Quick)))
        .togetherWith(
            slideOutHorizontally(tween(UnspliceMotion.Quick, easing = UnspliceMotion.Leave)) { -direction * it / 12 } +
                fadeOut(tween(UnspliceMotion.Quick))
        )
}

/** What the mini player shows. Kept around so it can animate out with its text still on screen. */
private data class MiniPlayerLabels(val title: String, val artist: String, val artworkUrl: String?)

@Composable
private fun NavDestinationIcon(destination: String, icon: ImageVector, upcomingCount: Int) {
    if (destination == "Up Next") {
        BadgedBox(
            badge = {
                androidx.compose.animation.AnimatedVisibility(
                    visible = upcomingCount > 0,
                    enter = scaleIn(UnspliceMotion.pop()) + fadeIn(tween(UnspliceMotion.Quick)),
                    exit = scaleOut(tween(UnspliceMotion.Quick)) + fadeOut(tween(UnspliceMotion.Quick))
                ) {
                    Badge(containerColor = UnspliceMint, contentColor = UnspliceOnMint) {
                        RollingCountText(
                            count = upcomingCount,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = UnspliceOnMint
                        )
                    }
                }
            }
        ) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}

@Composable
private fun MainNavigationRail(
    modifier: Modifier = Modifier,
    currentTab: String,
    upcomingCount: Int,
    onSelect: (String) -> Unit
) {
    NavigationRail(modifier = modifier, containerColor = UnspliceSurface) {
        Spacer(Modifier.weight(1f))
        listOf(
            Triple("Home", Icons.Filled.LibraryMusic, "Home"),
            Triple("Discover", Icons.Filled.Search, "Discover"),
            Triple("Up Next", Icons.AutoMirrored.Filled.QueueMusic, "Up Next")
        ).forEach { (label, icon, destination) ->
            val isSelected = currentTab == destination
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(destination) },
                icon = { NavDestinationIcon(destination, icon, upcomingCount) },
                label = { Text(label, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = UnspliceMint,
                    selectedTextColor = UnspliceMint,
                    indicatorColor = UnspliceMint.copy(alpha = 0.14f),
                    unselectedIconColor = UnspliceMuted,
                    unselectedTextColor = UnspliceMuted
                )
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun UnspliceApp() {
    val context = LocalContext.current
    val dao = remember { LibraryDatabase.get(context).library() }
    val scope = rememberCoroutineScope()
    // Notices are queued from anywhere; this is the one loop that puts them on screen.
    LaunchedEffect(Unit) { Notices.run() }

    var pendingDownloadId by rememberSaveable { mutableStateOf<String?>(null) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val episodeId = pendingDownloadId
        pendingDownloadId = null
        if (episodeId != null) scope.launch { dao.episode(episodeId)?.let { enqueueEpisode(context, dao, it, announce = true) } }
    }

    fun startDownload(episode: Episode) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingDownloadId = episode.id
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            scope.launch { enqueueEpisode(context, dao, episode, announce = true) }
        }
    }

    val podcasts by dao.observePodcasts().collectAsState(initial = emptyList())
    val allEpisodes by dao.observeAllEpisodes().collectAsState(initial = emptyList())
    val podcastsById = remember(podcasts) { podcasts.associateBy { it.id } }
    val podcastsByTitle = remember(podcasts) { podcasts.associateBy { it.title } }
    val episodesById = remember(allEpisodes) { allEpisodes.associateBy { it.id } }
    val unplayedCounts = remember(allEpisodes) { unplayedCountsByPodcast(allEpisodes) }
    val latestPublished = remember(allEpisodes) { latestPublishedByPodcast(allEpisodes) }
    val activeProgressMap by EpisodeProgressTracker.progress.collectAsState()

    fun writeToUri(uri: android.net.Uri, text: String) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun readFromUri(uri: android.net.Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    }

    val exportOpmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = buildOpml(podcasts)
                withContext(Dispatchers.IO) { writeToUri(uri, text) }
                Notices.show("Subscriptions exported", NoticeKind.Success)
            } catch (e: Exception) {
                Notices.show("Export failed: ${e.message ?: "could not write the file"}", NoticeKind.Error)
            }
        }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = buildLibraryBackup(podcasts, allEpisodes)
                withContext(Dispatchers.IO) { writeToUri(uri, text) }
                Notices.show("Library backup exported", NoticeKind.Success)
            } catch (e: Exception) {
                Notices.show("Export failed: ${e.message ?: "could not write the file"}", NoticeKind.Error)
            }
        }
    }
    val importOpmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val subscriptions = parseOpml(readFromUri(uri))
                if (subscriptions.isEmpty()) {
                    Notices.show("No subscriptions found in that file", NoticeKind.Info)
                } else {
                    var imported = 0
                    var failed = 0
                    for (subscription in subscriptions) {
                        try {
                            DefaultSubscription.subscribeFeed(subscription.feedUrl, dao)
                            imported++
                        } catch (e: Exception) {
                            failed++
                            AppLog.w("MainActivity", "Could not import ${subscription.feedUrl}", e)
                        }
                    }
                    Notices.show(
                        "Imported $imported subscription${if (imported == 1) "" else "s"}${if (failed > 0) ", $failed failed" else ""}",
                        if (failed > 0) NoticeKind.Error else NoticeKind.Success
                    )
                }
            } catch (e: Exception) {
                Notices.show("Import failed: ${e.message ?: "could not read the file"}", NoticeKind.Error)
            }
        }
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val backup = parseLibraryBackup(readFromUri(uri))
                if (backup == null) {
                    Notices.show("That file is not an Unsplice backup", NoticeKind.Error)
                } else {
                    var feeds = 0
                    for (saved in backup.podcasts) {
                        try {
                            DefaultSubscription.subscribeFeed(saved.feedUrl, dao)
                            feeds++
                        } catch (e: Exception) {
                            AppLog.w("MainActivity", "Could not restore ${saved.feedUrl}", e)
                        }
                    }
                    val restoredPodcasts = dao.observePodcasts().first()
                    val restoredEpisodes = dao.observeAllEpisodes().first()
                    val updates = matchBackupEpisodes(backup, restoredPodcasts, restoredEpisodes)
                    for (episode in updates) dao.saveEpisode(episode)
                    Notices.show(
                        "Restored ${updates.size} episode${if (updates.size == 1) "" else "s"} from $feeds show${if (feeds == 1) "" else "s"}",
                        if (feeds == 0) NoticeKind.Error else NoticeKind.Success
                    )
                }
            } catch (e: Exception) {
                Notices.show("Restore failed: ${e.message ?: "could not read the file"}", NoticeKind.Error)
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<PodcastSearchResult>()) }
    var searching by remember { mutableStateOf(false) }
    var feedUrl by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var podcastPendingRemoval by remember { mutableStateOf<Podcast?>(null) }
    var episodePendingDeletion by remember { mutableStateOf<Episode?>(null) }
    var gridLayout by rememberSaveable { mutableStateOf(false) }
    var showStatsDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var transcriptDialogEpisode by remember { mutableStateOf<Pair<String, List<TranscriptLine>>?>(null) }

    var smartFilter by rememberSaveable { mutableStateOf("New Releases") }
    var smartQuery by rememberSaveable { mutableStateOf("") }

    val playback = remember(context) { PlaybackStateHolder(context) }
    DisposableEffect(playback) {
        playback.connect()
        onDispose { playback.release() }
    }

    val controller by playback.controller.collectAsState()
    val position by playback.position.collectAsState()
    val duration by playback.duration.collectAsState()
    val playing by playback.playing.collectAsState()
    val currentId by playback.currentId.collectAsState()
    val segments by playback.segments.collectAsState()
    var chapters by remember { mutableStateOf(emptyList<Chapter>()) }
    var showPlayerChapters by rememberSaveable { mutableStateOf(false) }
    var showPlayerAds by rememberSaveable { mutableStateOf(false) }

    val prefs = remember { context.getSharedPreferences("playback", android.content.Context.MODE_PRIVATE) }
    val effectsPrefs = remember { context.getSharedPreferences("audio_effects", android.content.Context.MODE_PRIVATE) }
    val statsPrefs = remember { context.getSharedPreferences("listening_stats", android.content.Context.MODE_PRIVATE) }

    val trimSilence by playback.trimSilence.collectAsState()
    val voiceBoost by playback.voiceBoost.collectAsState()
    val autoDeletePlayed by playback.autoDeletePlayed.collectAsState()
    val autoArchivePlayed by playback.autoArchivePlayed.collectAsState()
    val sleepLabel by playback.sleepLabel.collectAsState()
    val lastSkip by playback.lastSkip.collectAsState()
    val speed by playback.speed.collectAsState()
    val queue by playback.queue.collectAsState()
    val currentIndex by playback.currentIndex.collectAsState()
    var autoDownloadLimit by remember { mutableStateOf(effectsPrefs.getInt(AUTO_DOWNLOAD_LIMIT_KEY, 2)) }
    var tab by remember { mutableStateOf("Home") }
    var playerExpanded by remember { mutableStateOf(false) }
    var libraryRefreshing by remember { mutableStateOf(false) }
    var oldestFirst by rememberSaveable { mutableStateOf(false) }
    val appVersion = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var update by remember { mutableStateOf<AppRelease?>(null) }
    val updateFlow = remember { MutableStateFlow(UpdateDownload()) }
    val updateDownload by updateFlow.collectAsState()
    var updateChecking by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    fun mediaItem(episode: Episode, podcast: Podcast): MediaItem {
        val local = episode.localPath?.let(::File)?.takeIf { it.isFile }
        return QueueItem(episode.id, local?.toURI()?.toString() ?: episode.audioUrl, episode.title, podcast.title, episode.publishedAt).toMediaItem()
    }

    /** Makes sure the episode is downloaded and scanned in the background; [announce] reports the result as a notice. */
    fun prepareForPlayback(episode: Episode, announce: Boolean = false) {
        if (episode.status !in listOf("DOWNLOADING", "QUEUED", "PROCESSING", "READY")) {
            scope.launch { enqueueEpisode(context, dao, episode, announce = announce) }
        } else if (episode.status == "READY") {
            scope.launch {
                if (dao.segments(episode.id).isEmpty() && (omnyClip(episode.audioUrl) != null || art19ClipUrl(episode.audioUrl) != null)) {
                    enqueueEpisode(context, dao, episode, announce = announce)
                }
            }
        }
    }

    fun playEpisode(episode: Episode, podcast: Podcast, seekToMs: Long = 0L) {
        val player = controller ?: run {
            Notices.show("Player is starting. Try again.", NoticeKind.Error)
            return
        }
        val existing = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == episode.id }
        val index = if (existing != null) {
            existing
        } else {
            // A newly tapped episode goes on top: it becomes current and the old
            // current episode plus the rest of Up Next shift down into the queue.
            val insertAt = newEpisodeInsertIndex(player.currentMediaItemIndex, player.mediaItemCount)
            player.addMediaItem(insertAt, mediaItem(episode, podcast))
            insertAt
        }
        if (seekToMs > 0L) {
            player.seekTo(index, seekToMs)
        } else if (index != player.currentMediaItemIndex || player.playbackState == Player.STATE_ENDED) {
            player.seekTo(index, 0)
        }
        player.prepare()
        player.play()
        prepareForPlayback(episode, announce = true)
    }

    fun addToQueue(episode: Episode, podcast: Podcast) {
        val player = controller ?: run {
            Notices.show("Player is starting. Try again.", NoticeKind.Error)
            return
        }
        val existing = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == episode.id }
        if (existing == null || existing < player.currentMediaItemIndex) {
            if (existing != null) player.removeMediaItem(existing)
            player.addMediaItem(mediaItem(episode, podcast))
            prepareForPlayback(episode)
            Notices.show("Added to Up Next", NoticeKind.Success)
        } else {
            Notices.show("Already in Up Next", NoticeKind.Info)
        }
    }

    fun removeQueuedItem(id: String) {
        val player = controller ?: return
        val index = (player.currentMediaItemIndex.coerceAtLeast(0) until player.mediaItemCount)
            .firstOrNull { player.getMediaItemAt(it).mediaId == id } ?: return
        val removed = player.getMediaItemAt(index)
        player.removeMediaItem(index)
        Notices.show(
            AppNotice(
                text = "Removed from Up Next",
                kind = NoticeKind.Success,
                actionLabel = "Undo",
                onAction = {
                    // Back where it was, or at the end if the queue has shrunk since.
                    controller?.addMediaItem(index.coerceAtMost(controller?.mediaItemCount ?: 0), removed)
                }
            )
        )
    }

    fun playNext(episode: Episode, podcast: Podcast) {
        val player = controller ?: run {
            Notices.show("Player is starting. Try again.", NoticeKind.Error)
            return
        }
        val existing = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == episode.id }
        if (existing != null) {
            val target = if (player.currentMediaItemIndex < 0) {
                player.mediaItemCount - 1
            } else {
                minOf(player.currentMediaItemIndex + 1, player.mediaItemCount - 1)
            }
            if (target >= 0) player.moveMediaItem(existing, target)
            Notices.show("Moved to play next", NoticeKind.Success)
        } else {
            val insertAt = playNextInsertIndex(player.currentMediaItemIndex, player.mediaItemCount)
            player.addMediaItem(insertAt, mediaItem(episode, podcast))
            prepareForPlayback(episode)
            Notices.show("Playing next", NoticeKind.Success)
        }
    }

    fun removeEpisodeFromPlayer(id: String) {
        controller?.let { player ->
            val current = (0 until player.mediaItemCount).any { player.getMediaItemAt(it).mediaId == id && it == player.currentMediaItemIndex }
            if (current) player.pause()
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId == id) player.removeMediaItem(index)
            }
        }
    }

    fun toggleEpisodeFinished(episode: Episode) {
        scope.launch {
            if (!episode.finished) {
                try {
                    WorkManager.getInstance(context).cancelUniqueWork("episode-${episode.id}")
                } catch (_: Exception) {}
                withContext(Dispatchers.IO) {
                    finishEpisodeAndCleanup(dao, context.filesDir, episode, autoDeletePlayed, autoArchivePlayed)
                }
                if (autoArchivePlayed) {
                    removeEpisodeFromPlayer(episode.id)
                } else if (autoDeletePlayed && !episode.starred) {
                    controller?.let { player ->
                        for (idx in player.mediaItemCount - 1 downTo 0) {
                            if (player.getMediaItemAt(idx).mediaId == episode.id) {
                                if (idx == player.currentMediaItemIndex) {
                                    val item = player.getMediaItemAt(idx)
                                    if (item.localConfiguration?.uri?.scheme == "file") {
                                        player.replaceMediaItem(idx, item.toQueueItem().copy(uri = episode.audioUrl).toMediaItem())
                                    }
                                } else {
                                    player.removeMediaItem(idx)
                                }
                            }
                        }
                    }
                }
                Notices.show(
                    AppNotice(
                        text = "Marked as played",
                        kind = NoticeKind.Success,
                        actionLabel = "Undo",
                        onAction = { scope.launch { dao.setFinished(episode.id, false) } }
                    )
                )
            } else {
                dao.setFinished(episode.id, false)
                Notices.show("Marked as unplayed", NoticeKind.Info)
            }
        }
    }

    fun removePastItemsIfSafe(ids: Set<String>): Boolean {
        val player = controller ?: return false
        val current = player.currentMediaItemIndex.coerceAtLeast(0)
        if ((current until player.mediaItemCount).any { player.getMediaItemAt(it).mediaId in ids }) return false
        for (index in (current - 1) downTo 0) {
            if (player.getMediaItemAt(index).mediaId in ids) player.removeMediaItem(index)
        }
        return true
    }

    BackHandler(enabled = !playerExpanded && (selectedId != null || tab != "Home")) {
        if (selectedId != null) selectedId = null else tab = "Home"
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            DefaultSubscription.ensureDefaultSubscribed(context, dao)
            DefaultSubscription.refreshMissingArtwork(context, dao)
            DefaultSubscription.refreshFeeds(context, dao)
        }
        update = checkForUpdate(context)
    }

    fun archiveEpisode(episode: Episode) {
        removeEpisodeFromPlayer(episode.id)
        scope.launch {
            try {
                WorkManager.getInstance(context).cancelUniqueWork("episode-${episode.id}")
            } catch (_: Exception) {}
            EpisodeProgressTracker.clear(episode.id)
            dao.setArchived(episode.id, true)
            Notices.show(
                AppNotice(
                    text = "Episode archived",
                    kind = NoticeKind.Success,
                    actionLabel = "Undo",
                    onAction = { scope.launch { dao.setArchived(episode.id, false) } }
                )
            )
        }
    }

    fun archivePlayedEpisodes(podcastId: String, episodes: List<Episode>) {
        val played = episodes.filter { it.finished && !it.archived }
        if (played.isEmpty()) {
            Notices.show("No played episodes to archive", NoticeKind.Info)
            return
        }
        played.forEach { removeEpisodeFromPlayer(it.id) }
        scope.launch {
            played.forEach {
                try {
                    WorkManager.getInstance(context).cancelUniqueWork("episode-${it.id}")
                } catch (_: Exception) {}
            }
            dao.archivePlayedEpisodes(podcastId)
            val label = "${played.size} played episode${if (played.size == 1) "" else "s"} archived"
            Notices.show(
                AppNotice(
                    text = label,
                    kind = NoticeKind.Success,
                    actionLabel = "Undo",
                    onAction = { scope.launch { played.forEach { dao.setArchived(it.id, false) } } }
                )
            )
        }
    }

    LaunchedEffect(podcasts, allEpisodes, autoDownloadLimit) {
        val autoDownloadPodcastIds = podcasts.filter { it.autoDownload }.map { it.id }.toSet()
        if (autoDownloadPodcastIds.isNotEmpty() && autoDownloadLimit > 0) {
            allEpisodes
                .filter { it.podcastId in autoDownloadPodcastIds && !it.archived && !it.finished && it.status == "NOT_DOWNLOADED" }
                .take(autoDownloadLimit)
                .forEach { enqueueEpisode(context, dao, it) }
        }
    }

    val playbackFailure by playback.error.collectAsState()

    LaunchedEffect(currentId) {
        val id = currentId
        chapters = if (id == null) emptyList() else withContext(Dispatchers.IO) {
            readChapters(File(context.filesDir, "episodes/$id/chapters.tsv"))
        }
    }

    suspend fun subscribeUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        loading = true
        try {
            val podcastId = DefaultSubscription.subscribeFeed(trimmed, dao)
            feedUrl = ""
            searchResults = emptyList()
            Notices.show("Subscribed to ${dao.podcast(podcastId)?.title ?: "podcast"}", NoticeKind.Success)
        } catch (e: Exception) {
            Notices.show(e.message ?: "Could not load the feed", NoticeKind.Error)
        } finally {
            loading = false
        }
    }

    fun startUpdateDownload(release: AppRelease) {
        if (updateDownload.active) return
        updateFlow.value = UpdateDownload(active = true)
        scope.launch {
            try {
                val file = updateApkFile(context, release)
                withContext(Dispatchers.IO) {
                    downloadUpdateApk(release.apkUrl, file) { done, total ->
                        updateFlow.value = UpdateDownload(
                            active = true,
                            fraction = total.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }
                        )
                    }
                }
                withContext(Dispatchers.Main) { installUpdateApk(context, file) }
                updateFlow.value = UpdateDownload()
            } catch (e: Exception) {
                updateFlow.value = UpdateDownload()
                Notices.show("Update failed: ${e.message ?: "could not download the APK"}", NoticeKind.Error)
            }
        }
    }

    fun checkForUpdates() {
        if (updateChecking) return
        updateChecking = true
        updateStatus = null
        scope.launch {
            when (val result = checkForUpdateNow(context)) {
                is UpdateCheckResult.Available -> {
                    update = result.release
                    updateStatus = "Unsplice v${result.release.version} is available"
                }
                UpdateCheckResult.UpToDate -> {
                    update = null
                    updateStatus = "You're up to date"
                }
                is UpdateCheckResult.Failed -> {
                    // A failed check must not hide an update we already know about.
                    updateStatus = "Could not check for updates: ${result.reason}"
                }
                UpdateCheckResult.Unavailable -> {
                    updateStatus = "Updates are only available in release builds"
                }
            }
            updateChecking = false
        }
    }

    fun runPodcastSearch() {
        if (searching || searchQuery.isBlank()) return
        scope.launch {
            searching = true
            try {
                val results = withContext(Dispatchers.IO) { searchPodcasts(searchQuery) }
                searchResults = results
                if (results.isEmpty()) Notices.show("No podcasts found. Check your connection or try a different search.", NoticeKind.Info)
            } catch (e: Exception) {
                Notices.show(e.message ?: "Search failed", NoticeKind.Error)
            } finally {
                searching = false
            }
        }
    }

    fun openTranscriptFor(episode: Episode) {
        scope.launch {
            val file = File(context.filesDir, "episodes/${episode.id}/transcript.tsv")
            val words = withContext(Dispatchers.IO) {
                if (!file.isFile) emptyList()
                else try {
                    readTranscript(file)
                } catch (e: Exception) {
                    AppLog.w("MainActivity", "Could not read transcript for ${episode.id}", e)
                    emptyList()
                }
            }
            val grouped = groupTranscriptLines(words)
            if (grouped.isEmpty()) {
                Notices.show("No transcript available for this episode.", NoticeKind.Info)
            } else {
                transcriptDialogEpisode = episode.id to grouped
            }
        }
    }

    fun togglePlayPause() {
        controller?.let { player ->
            if (player.isPlaying) player.pause() else {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    fun skipAdSegment(ad: AdSegment) {
        ListeningStatsStore.recordAdSkipped(statsPrefs, (ad.endMs - position).coerceAtLeast(0L))
        controller?.seekTo(ad.endMs)
    }

    fun undoLastSkip() {
        val id = currentId
        scope.launch {
            val start = prefs.getLong("skipStart", 0)
            prefs.edit {
                remove("episode")
                if (id != null) {
                    putString("undoneEpisodeId", id)
                    putLong("undoneSegmentStart", start)
                    putLong("undoneUntilMs", android.os.SystemClock.elapsedRealtime() + 2_000L)
                }
            }
            if (id != null) dao.segments(id).filter { it.startMs == start }.forEach {
                // Undoing an auto-skip is evidence the detector was too eager for this source.
                dao.saveFeedback(SegmentFeedback(episodeId = id, source = it.source, startMs = it.startMs, endMs = it.endMs, action = "undone"))
                dao.deleteSegment(it.id)
            }
            controller?.seekTo(start + 1)
            Notices.show("Skip undone", NoticeKind.Info)
        }
    }

    fun deleteDownload(episode: Episode) {
        scope.launch {
            if (!removePastItemsIfSafe(setOf(episode.id))) {
                Notices.show("Remove this episode from Up Next before deleting its download.", NoticeKind.Error)
            } else {
                dao.saveEpisode(withContext(Dispatchers.IO) { deleteEpisodeDownload(context.filesDir, episode) })
                dao.deleteSegments(episode.id)
                Notices.show("Download deleted", NoticeKind.Success)
            }
        }
    }

    fun keepSegment(segment: AdSegment) {
        scope.launch {
            dao.saveFeedback(SegmentFeedback(episodeId = segment.episodeId, source = segment.source, startMs = segment.startMs, endMs = segment.endMs, action = "kept"))
            dao.deleteSegment(segment.id)
            Notices.show("Ad break kept. It will play from now on.", NoticeKind.Success)
        }
    }

    transcriptDialogEpisode?.let { (epId, lines) ->
        val epTitle = episodesById[epId]?.title ?: "Episode"
        TranscriptDialog(
            episodeTitle = epTitle,
            lines = lines,
            currentPositionMs = if (currentId == epId) position else -1L,
            onSeek = { targetMs ->
                if (currentId == epId) controller?.seekTo(targetMs)
            },
            onMarkAd = { line ->
                scope.launch {
                    dao.saveSegments(
                        listOf(
                            AdSegment(
                                episodeId = epId,
                                startMs = line.startMs,
                                endMs = (line.endMs + 2_000L).coerceAtLeast(line.startMs + 3_000L),
                                source = "transcript",
                                confidence = 0.95f
                            )
                        )
                    )
                    dao.saveFeedback(SegmentFeedback(episodeId = epId, source = "transcript", startMs = line.startMs, endMs = line.endMs, action = "flagged"))
                    Notices.show("Marked ${formatTime(line.startMs)} as ad segment", NoticeKind.Success)
                }
            },
            onDismiss = { transcriptDialogEpisode = null }
        )
    }

    if (showStatsDialog) {
        val stats = remember(showStatsDialog, position) { ListeningStatsStore.read(statsPrefs) }
        ListeningStatsDialog(stats = stats, onDismiss = { showStatsDialog = false })
    }

    if (showSettingsDialog) {
        var feedbackCounts by remember(showSettingsDialog) { mutableStateOf(emptyList<SourceActionCount>()) }
        LaunchedEffect(showSettingsDialog) { feedbackCounts = dao.feedbackCounts() }
        val storageList = remember(showSettingsDialog, podcasts, allEpisodes) {
            calculatePodcastStorage(context.filesDir, podcasts, allEpisodes)
        }
        SettingsDialog(
            trimSilence = trimSilence,
            voiceBoost = voiceBoost,
            autoDeletePlayed = autoDeletePlayed,
            autoArchivePlayed = autoArchivePlayed,
            autoDownloadLimit = autoDownloadLimit,
            storageList = storageList,
            feedbackCounts = feedbackCounts,
            version = appVersion,
            update = update,
            updateChecking = updateChecking,
            updateStatus = updateStatus,
            updateDownload = updateDownload,
            onTrimSilenceChange = { effectsPrefs.edit { putBoolean("trimSilence", it) } },
            onVoiceBoostChange = { effectsPrefs.edit { putBoolean("voiceBoost", it) } },
            onAutoDeleteChange = { effectsPrefs.edit { putBoolean(AUTO_DELETE_PLAYED_KEY, it) } },
            onAutoArchiveChange = { effectsPrefs.edit { putBoolean(AUTO_ARCHIVE_PLAYED_KEY, it) } },
            onAutoDownloadLimitChange = {
                val next = nextAutoDownloadLimit(autoDownloadLimit)
                autoDownloadLimit = next
                effectsPrefs.edit { putInt(AUTO_DOWNLOAD_LIMIT_KEY, next) }
            },
            onExportSubscriptions = { exportOpmlLauncher.launch("unsplice-subscriptions.opml") },
            onImportSubscriptions = { importOpmlLauncher.launch(arrayOf("*/*")) },
            onExportBackup = { exportBackupLauncher.launch("unsplice-backup.json") },
            onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("*/*")) },
            onClearPodcastStorage = { usage ->
                scope.launch {
                    val eps = dao.episodesForPodcast(usage.podcastId)
                    eps.forEach { ep ->
                        File(context.filesDir, "episodes/${ep.id}").deleteRecursively()
                        if (ep.localPath != null) {
                            dao.saveEpisode(ep.copy(localPath = null, fingerprintPath = null, status = "NOT_DOWNLOADED"))
                        }
                    }
                    showSettingsDialog = false
                    Notices.show("Deleted ${usage.episodeCount} downloaded episode${if (usage.episodeCount == 1) "" else "s"} of ${usage.title}", NoticeKind.Success)
                }
            },
            onCheckForUpdates = { checkForUpdates() },
            onDownloadUpdate = { release -> startUpdateDownload(release) },
            onDismiss = { showSettingsDialog = false }
        )
    }

    podcastPendingRemoval?.let { targetPodcast ->
        RemovePodcastDialog(
            podcast = targetPodcast,
            onConfirm = {
                podcastPendingRemoval = null
                scope.launch {
                    val podEpisodes = dao.episodesForPodcast(targetPodcast.id)
                    if (!removePastItemsIfSafe(podEpisodes.map { it.id }.toSet())) {
                        Notices.show("Remove episodes for this podcast from Up Next before removing it.", NoticeKind.Error)
                    } else {
                        podEpisodes.forEach { File(context.filesDir, "episodes/${it.id}").deleteRecursively() }
                        dao.deletePodcast(targetPodcast.id)
                        if (selectedId == targetPodcast.id) selectedId = null
                        Notices.show("Removed ${targetPodcast.title}", NoticeKind.Success)
                    }
                }
            },
            onDismiss = { podcastPendingRemoval = null }
        )
    }

    episodePendingDeletion?.let { episode ->
        AlertDialog(
            onDismissRequest = { episodePendingDeletion = null },
            title = { Text("Delete episode?") },
            text = { Text("This removes the episode and its download from your library. It can appear again if the podcast feed still includes it.") },
            confirmButton = {
                TextButton(onClick = {
                    episodePendingDeletion = null
                    removeEpisodeFromPlayer(episode.id)
                    scope.launch {
                        try {
                            WorkManager.getInstance(context).cancelUniqueWork("episode-${episode.id}")
                        } catch (_: Exception) {}
                        deleteEpisodeAndCleanup(dao, context.filesDir, episode)
                        Notices.show("Episode deleted", NoticeKind.Success)
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { episodePendingDeletion = null }) { Text("Cancel") }
            }
        )
    }

    val upcoming = remember(queue, currentIndex) { queue.drop(currentIndex) }
    val currentMetadata = queue.getOrNull(currentIndex)?.mediaMetadata
    val currentTitle = currentMetadata?.title?.toString().orEmpty()
    val currentArtist = currentMetadata?.artist?.toString().orEmpty()
    val playingEpisode = currentId?.let { episodesById[it] }
    val playingPodcast = playingEpisode?.let { podcastsById[it.podcastId] } ?: podcastsByTitle[currentArtist]
    val currentAutoSkip = playingPodcast?.autoSkip ?: true
    val currentAd = segments.firstOrNull { position >= it.startMs && position < it.endMs }
    val showUndoSkip = lastSkip == currentId && currentId != null
    val screen = when {
        tab == "Up Next" -> Screen.UpNext
        tab == "Discover" -> Screen.Discover
        else -> selectedId?.let { Screen.Show(it) } ?: Screen.Home
    }
    val expandedLayout = LocalConfiguration.current.screenWidthDp >= 600
    val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
    val filteredSmart = remember(allEpisodes, smartFilter, smartQuery) {
        filterSmartEpisodes(allEpisodes, smartFilter, smartQuery)
    }
    val continueEpisodes = remember(allEpisodes) {
        allEpisodes
            .filter { it.positionMs > 0 && !it.finished && !it.archived }
            .sortedByDescending { it.publishedAt ?: 0L }
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    SharedTransitionLayout {
        val sharedTransitionScope = this
        Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { if (!playerExpanded) NoticeHost() },
            bottomBar = {
                Column {
                    // The last failure and the last episode stay on screen while their views animate out.
                    val failure = retainLast(playbackFailure)
                    AnimatedVisibility(
                        visible = playbackFailure != null,
                        enter = expandVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) + fadeIn(tween(UnspliceMotion.Quick)),
                        exit = shrinkVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) + fadeOut(tween(UnspliceMotion.Quick))
                    ) {
                        failure?.let { shown ->
                            Surface(color = UnspliceSurfaceBright, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                    Text(
                                        shown.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    TextButton(onClick = {
                                        controller?.prepare()
                                        controller?.play()
                                        playback.clearError()
                                    }) { Text("Retry", color = UnspliceMint) }
                                    TextButton(onClick = {
                                        val player = controller
                                        val id = shown.mediaId
                                        if (player != null && id != null) {
                                            val index = (0 until player.mediaItemCount).firstOrNull {
                                                player.getMediaItemAt(it).mediaId == id
                                            }
                                            if (index != null) player.removeMediaItem(index)
                                        }
                                        playback.clearError()
                                    }) { Text("Skip", color = UnspliceMint) }
                                }
                            }
                        }
                    }
                    val miniPlayerVisible = currentId != null && controller != null && !playerExpanded
                    val miniPlayerLabels = retainLast(currentId?.let { MiniPlayerLabels(currentTitle, currentArtist, playingPodcast?.artworkUrl) })
                    // The mini player rises from behind the navigation bar when playback starts and sinks back when it stops.
                    AnimatedVisibility(
                        visible = miniPlayerVisible,
                        enter = slideInVertically(UnspliceMotion.pop()) { it } + fadeIn(tween(UnspliceMotion.Quick)),
                        exit = slideOutVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) { it } + fadeOut(tween(UnspliceMotion.Quick))
                    ) {
                        MiniPlayerBar(
                            title = miniPlayerLabels?.title.orEmpty(),
                            artistName = miniPlayerLabels?.artist.orEmpty(),
                            artworkUrl = miniPlayerLabels?.artworkUrl,
                            playing = playing,
                            position = position,
                            duration = duration,
                            segments = segments,
                            autoSkip = currentAutoSkip,
                            currentAd = currentAd,
                            showUndoSkip = showUndoSkip,
                            onTogglePlayPause = ::togglePlayPause,
                            onExpand = { playerExpanded = true },
                            onSkipAd = ::skipAdSegment,
                            onUndoSkip = ::undoLastSkip,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = this
                        )
                    }
                    HorizontalDivider(color = UnspliceHairline, thickness = 0.8.dp)
                    if (!expandedLayout) {
                    NavigationBar(containerColor = UnspliceSurface, tonalElevation = 0.dp) {
                        listOf(
                            Triple("Home", Icons.Filled.LibraryMusic, "Home"),
                            Triple("Discover", Icons.Filled.Search, "Discover"),
                            Triple("Up Next", Icons.AutoMirrored.Filled.QueueMusic, "Up Next")
                        ).forEach { (label, icon, destination) ->
                            val isSelected = tab == destination
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { tab = destination; selectedId = null },
                                icon = { NavDestinationIcon(destination, icon, upcoming.size) },
                                label = { Text(label, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = UnspliceMint,
                                    selectedTextColor = UnspliceMint,
                                    indicatorColor = UnspliceMint.copy(alpha = 0.14f),
                                    unselectedIconColor = UnspliceMuted,
                                    unselectedTextColor = UnspliceMuted
                                )
                            )
                        }
                    }
                    }
                }
            }
        ) { padding ->
            AnimatedContent(
                targetState = screen,
                transitionSpec = { screenTransition(initialState, targetState) },
                modifier = Modifier.fillMaxSize().padding(padding),
                label = "screen"
            ) { target ->
                Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().padding(start = if (expandedLayout) 80.dp else 0.dp)
                ) {
                when (target) {
                    Screen.UpNext -> {
                        QueueTab(
                            upcoming = upcoming,
                            currentId = currentId,
                            episodesById = episodesById,
                            podcastsById = podcastsById,
                            onPlayItem = { item ->
                                controller?.let { player ->
                                    val found = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == item.mediaId }
                                    if (found != null) {
                                        val move = queueSelectionMove(player.currentMediaItemIndex, found)
                                        if (move != null) player.moveMediaItem(move.first, move.second)
                                        val targetIndex = move?.second ?: found
                                        if (targetIndex != player.currentMediaItemIndex || player.playbackState == Player.STATE_ENDED) player.seekTo(targetIndex, 0)
                                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                                        player.play()
                                    }
                                }
                            },
                            onMoveItem = { fromId, toId ->
                                controller?.let { player ->
                                    val upcomingIndices = (player.currentMediaItemIndex + 1) until player.mediaItemCount
                                    val from = upcomingIndices.firstOrNull { player.getMediaItemAt(it).mediaId == fromId }
                                    val to = upcomingIndices.firstOrNull { player.getMediaItemAt(it).mediaId == toId }
                                    if (from != null && to != null && from != to) player.moveMediaItem(from, to)
                                }
                            },
                            onFinishItem = { id ->
                                removeQueuedItem(id)
                                scope.launch {
                                    val ep = dao.episode(id)
                                    if (ep != null) {
                                        try {
                                            WorkManager.getInstance(context).cancelUniqueWork("episode-${ep.id}")
                                        } catch (_: Exception) {}
                                        withContext(Dispatchers.IO) {
                                            finishEpisodeAndCleanup(dao, context.filesDir, ep, autoDeletePlayed, autoArchivePlayed)
                                        }
                                    } else {
                                        dao.markFinished(id)
                                    }
                                }
                            },
                            onRemoveItem = ::removeQueuedItem,
                            canClearPlayed = playedQueueItemIndices(
                                queue.map { it.mediaId },
                                currentIndex,
                                episodesById.values.filter { it.finished }.map { it.id }.toSet()
                            ).isNotEmpty(),
                            onClearPlayed = {
                                var removed = 0
                                controller?.let { player ->
                                    val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
                                    val finishedIds = episodesById.values.filter { it.finished }.map { it.id }.toSet()
                                    val targets = playedQueueItemIndices(ids, player.currentMediaItemIndex, finishedIds).toSet()
                                    for (index in player.mediaItemCount - 1 downTo 0) {
                                        if (index in targets) {
                                            player.removeMediaItem(index)
                                            removed++
                                        }
                                    }
                                }
                                Notices.show(
                                    if (removed == 0) "No played episodes in Up Next" else "$removed played episode${if (removed == 1) "" else "s"} removed from Up Next",
                                    if (removed == 0) NoticeKind.Info else NoticeKind.Success
                                )
                            }
                        )
                    }
                    Screen.Discover -> {
                        DiscoverTab(
                            searchQuery = searchQuery,
                            searching = searching,
                            searchResults = searchResults,
                            feedUrl = feedUrl,
                            loading = loading,
                            podcasts = podcasts,
                            onSearchQueryChange = { searchQuery = it },
                            onRunSearch = ::runPodcastSearch,
                            onFeedUrlChange = { feedUrl = it },
                            onSubscribeFeed = { url -> scope.launch { subscribeUrl(url) } },
                            onOpenSubscribed = { pod ->
                                selectedId = pod.id
                                tab = "Home"
                            }
                        )
                    }
                    Screen.Home -> {
                        LibraryTab(
                            version = appVersion,
                            podcasts = podcasts,
                            unplayedCounts = unplayedCounts,
                            latestPublishedByPodcast = latestPublished,
                            gridLayout = gridLayout,
                            update = update,
                            updateDownload = updateDownload,
                            refreshing = libraryRefreshing,
                            onRefresh = {
                                scope.launch {
                                    libraryRefreshing = true
                                    try {
                                        DefaultSubscription.refreshFeeds(context, dao)
                                        Notices.show("Library refreshed", NoticeKind.Success)
                                    } finally {
                                        libraryRefreshing = false
                                    }
                                }
                            },
                            onToggleLayout = { gridLayout = !gridLayout },
                            onOpenStats = { showStatsDialog = true },
                            onOpenSettings = { showSettingsDialog = true },
                            onDownloadUpdate = { release -> startUpdateDownload(release) },
                            onSelectPodcast = { selectedId = it },
                            onRequestRemovePodcast = { podcastPendingRemoval = it },
                            onOpenDiscover = { tab = "Discover" },
                            continueEpisodes = continueEpisodes,
                            podcastsById = podcastsById,
                            onPlayEpisode = { ep, pod -> playEpisode(ep, pod) },
                            smartFilter = smartFilter,
                            smartQuery = smartQuery,
                            filteredEpisodes = filteredSmart,
                            onSelectSmartFilter = { smartFilter = it },
                            onSmartQueryChange = { smartQuery = it },
                            onToggleStar = { ep -> scope.launch { dao.setStarred(ep.id, !ep.starred) } },
                            onToggleFinished = ::toggleEpisodeFinished
                        )
                    }
                    is Screen.Show -> podcastsById[target.podcastId]?.let { podcast ->
                        if (wideLayout) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(0.85f).fillMaxHeight()) {
                                    LibraryTab(
                                        version = appVersion,
                                        podcasts = podcasts,
                                        unplayedCounts = unplayedCounts,
                                        latestPublishedByPodcast = latestPublished,
                                        gridLayout = gridLayout,
                                        update = update,
                                        updateDownload = updateDownload,
                                        refreshing = libraryRefreshing,
                                        onRefresh = {
                                            scope.launch {
                                                libraryRefreshing = true
                                                try {
                                                    DefaultSubscription.refreshFeeds(context, dao)
                                                    Notices.show("Library refreshed", NoticeKind.Success)
                                                } finally {
                                                    libraryRefreshing = false
                                                }
                                            }
                                        },
                                        onToggleLayout = { gridLayout = !gridLayout },
                                        onOpenStats = { showStatsDialog = true },
                                        onOpenSettings = { showSettingsDialog = true },
                                        onDownloadUpdate = { release -> startUpdateDownload(release) },
                                        onSelectPodcast = { selectedId = it },
                                        onRequestRemovePodcast = { podcastPendingRemoval = it },
                                        onOpenDiscover = { tab = "Discover" },
                                        continueEpisodes = continueEpisodes,
                                        podcastsById = podcastsById,
                                        onPlayEpisode = { ep, pod -> playEpisode(ep, pod) },
                                        smartFilter = smartFilter,
                                        smartQuery = smartQuery,
                                        filteredEpisodes = filteredSmart,
                                        onSelectSmartFilter = { smartFilter = it },
                                        onSmartQueryChange = { smartQuery = it },
                                        onToggleStar = { ep -> scope.launch { dao.setStarred(ep.id, !ep.starred) } },
                                        onToggleFinished = ::toggleEpisodeFinished
                                    )
                                }
                                VerticalDivider(color = UnspliceHairline)
                                Box(Modifier.weight(1.25f).fillMaxHeight()) {
                        ShowDetailRoute(
                            podcast = podcast,
                            dao = dao,
                            unplayedCount = unplayedCounts[podcast.id] ?: 0,
                            oldestFirst = oldestFirst,
                            activeProgressMap = activeProgressMap,
                            filesDir = context.filesDir,
                            onBack = { selectedId = null },
                            onToggleSort = { oldestFirst = !oldestFirst },
                            onPlayEpisode = ::playEpisode,
                            onPlayNext = ::playNext,
                            onAddToQueue = ::addToQueue,
                            onSeekTimestamp = { ep, pod, ms -> playEpisode(ep, pod, seekToMs = ms) },
                            onScanAgain = ::startDownload,
                            onDownloadEpisode = ::startDownload,
                            onCancelEpisode = { ep ->
                                scope.launch {
                                    cancelEpisode(context, dao, ep)
                                    Notices.show("Download cancelled", NoticeKind.Info)
                                }
                            },
                            onDeleteDownload = ::deleteDownload,
                            onToggleFinished = ::toggleEpisodeFinished,
                            onToggleStar = { ep -> scope.launch { dao.setStarred(ep.id, !ep.starred) } },
                            onKeepSegment = ::keepSegment,
                            onOpenTranscript = ::openTranscriptFor,
                            onRequestRemovePodcast = { podcastPendingRemoval = it },
                            onArchiveEpisode = ::archiveEpisode,
                            onArchivePlayedEpisodes = ::archivePlayedEpisodes,
                            onRestoreEpisode = { ep -> scope.launch { dao.setArchived(ep.id, false) } },
                            onRequestDeleteEpisode = { ep -> episodePendingDeletion = ep }
                        )
                                }
                            }
                        } else {
                        ShowDetailRoute(
                            podcast = podcast,
                            dao = dao,
                            unplayedCount = unplayedCounts[podcast.id] ?: 0,
                            oldestFirst = oldestFirst,
                            activeProgressMap = activeProgressMap,
                            filesDir = context.filesDir,
                            onBack = { selectedId = null },
                            onToggleSort = { oldestFirst = !oldestFirst },
                            onPlayEpisode = ::playEpisode,
                            onPlayNext = ::playNext,
                            onAddToQueue = ::addToQueue,
                            onSeekTimestamp = { ep, pod, ms -> playEpisode(ep, pod, seekToMs = ms) },
                            onScanAgain = ::startDownload,
                            onDownloadEpisode = ::startDownload,
                            onCancelEpisode = { ep ->
                                scope.launch {
                                    cancelEpisode(context, dao, ep)
                                    Notices.show("Download cancelled", NoticeKind.Info)
                                }
                            },
                            onDeleteDownload = ::deleteDownload,
                            onToggleFinished = ::toggleEpisodeFinished,
                            onToggleStar = { ep -> scope.launch { dao.setStarred(ep.id, !ep.starred) } },
                            onKeepSegment = ::keepSegment,
                            onOpenTranscript = ::openTranscriptFor,
                            onRequestRemovePodcast = { podcastPendingRemoval = it },
                            onArchiveEpisode = ::archiveEpisode,
                            onArchivePlayedEpisodes = ::archivePlayedEpisodes,
                            onRestoreEpisode = { ep -> scope.launch { dao.setArchived(ep.id, false) } },
                            onRequestDeleteEpisode = { ep -> episodePendingDeletion = ep }
                        )
                        }
                    }
                    }
                    }
                    if (expandedLayout) {
                        MainNavigationRail(
                            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
                            currentTab = tab,
                            upcomingCount = upcoming.size,
                            onSelect = { tab = it; selectedId = null }
                        )
                    }
                }
            }
        }

        val hasTranscript = currentId != null && File(context.filesDir, "episodes/$currentId/transcript.tsv").isFile
        NowPlayingSheet(
            visible = playerExpanded && currentId != null && controller != null,
            title = currentTitle,
            artistName = currentArtist,
            artworkUrl = playingPodcast?.artworkUrl,
            playing = playing,
            position = position,
            duration = duration,
            speed = speed,
            trimSilence = trimSilence,
            voiceBoost = voiceBoost,
            sleepLabel = sleepLabel,
            segments = segments,
            chapters = chapters,
            autoSkip = currentAutoSkip,
            canToggleAutoSkip = playingPodcast != null,
            episodeStatus = playingEpisode?.status,
            episodeProgress = currentId?.let { activeProgressMap[it] },
            showPlayerChapters = showPlayerChapters,
            showPlayerAds = showPlayerAds,
            hasTranscript = hasTranscript,
            currentAd = currentAd,
            showUndoSkip = showUndoSkip,
            onCollapse = { playerExpanded = false },
            onOpenShow = playingPodcast?.let { pod ->
                {
                    playerExpanded = false
                    selectedId = pod.id
                    tab = "Home"
                }
            },
            onTogglePlayPause = ::togglePlayPause,
            onSeek = { target -> controller?.seekTo(target) },
            onStepSpeed = { delta -> controller?.setPlaybackSpeed(stepSpeed(speed, delta)) },
            onCycleSpeed = { controller?.setPlaybackSpeed(nextSpeedPreset(speed)) },
            onToggleTrimSilence = { effectsPrefs.edit { putBoolean("trimSilence", !trimSilence) } },
            onToggleVoiceBoost = { effectsPrefs.edit { putBoolean("voiceBoost", !voiceBoost) } },
            onCycleSleepTimer = {
                val now = System.currentTimeMillis()
                val next = nextSleepTimerUpdate(
                    nowMs = now,
                    currentUntilMs = prefs.getLong("sleepUntilEpochMs", 0L),
                    currentEndOfEpisode = prefs.getBoolean("sleepEndOfEpisode", false)
                )
                prefs.edit {
                    putLong("sleepUntilEpochMs", next.untilEpochMs)
                    putBoolean("sleepEndOfEpisode", next.endOfEpisode)
                }
                Notices.show(
                    when {
                        next.endOfEpisode -> "Sleep timer: end of episode"
                        next.untilEpochMs > now -> "Sleep timer set for ${next.label}"
                        else -> "Sleep timer off"
                    },
                    NoticeKind.Info
                )
            },
            onToggleAutoSkip = {
                playingPodcast?.let { pod ->
                    scope.launch { dao.savePodcast(pod.copy(autoSkip = !pod.autoSkip)) }
                    Notices.show("Auto-skip ${if (pod.autoSkip) "off" else "on"} for ${pod.title}", NoticeKind.Info)
                }
            },
            onToggleChapters = { showPlayerChapters = !showPlayerChapters },
            onShowAdBreaks = { showPlayerAds = true },
            onDismissAdBreaks = { showPlayerAds = false },
            onOpenTranscript = { playingEpisode?.let(::openTranscriptFor) },
            onToggleChapterSkip = { ch, chEnd, skippedSeg ->
                val id = currentId ?: return@NowPlayingSheet
                scope.launch {
                    if (skippedSeg != null) {
                        dao.deleteSegment(skippedSeg.id)
                        Notices.show("Chapter will play again", NoticeKind.Info)
                    } else if (chEnd > ch.startMs) {
                        dao.saveSegments(listOf(AdSegment(episodeId = id, startMs = ch.startMs, endMs = chEnd, source = "chapter", confidence = 0.9f)))
                        Notices.show("Chapter set to skip", NoticeKind.Success)
                    }
                }
            },
            onKeepSegment = ::keepSegment,
            onScanAds = { playingEpisode?.let(::startDownload) },
            onSkipAd = ::skipAdSegment,
            onUndoSkip = ::undoLastSkip,
            sharedTransitionScope = sharedTransitionScope
        )
        }
    }
}

/**
 * A podcast's episodes with their own filter, search, refresh and expansion state. Keeping that
 * state here, rather than in the app root, lets the screen keep rendering while it animates away.
 */
@Composable
private fun ShowDetailRoute(
    podcast: Podcast,
    dao: LibraryDao,
    unplayedCount: Int,
    oldestFirst: Boolean,
    activeProgressMap: Map<String, EpisodeProgress>,
    filesDir: File,
    onBack: () -> Unit,
    onToggleSort: () -> Unit,
    onPlayEpisode: (Episode, Podcast) -> Unit,
    onPlayNext: (Episode, Podcast) -> Unit,
    onAddToQueue: (Episode, Podcast) -> Unit,
    onSeekTimestamp: (Episode, Podcast, Long) -> Unit,
    onScanAgain: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onCancelEpisode: (Episode) -> Unit,
    onDeleteDownload: (Episode) -> Unit,
    onToggleFinished: (Episode) -> Unit,
    onToggleStar: (Episode) -> Unit,
    onKeepSegment: (AdSegment) -> Unit,
    onOpenTranscript: (Episode) -> Unit,
    onRequestRemovePodcast: (Podcast) -> Unit,
    onArchiveEpisode: (Episode) -> Unit,
    onArchivePlayedEpisodes: (String, List<Episode>) -> Unit,
    onRestoreEpisode: (Episode) -> Unit,
    onRequestDeleteEpisode: (Episode) -> Unit
) {
    val episodes by remember(podcast.id) { dao.observeEpisodes(podcast.id) }.collectAsState(initial = emptyList())
    val podcastSegments by remember(podcast.id) { dao.observePodcastSegments(podcast.id) }.collectAsState(initial = emptyList())
    val segmentsByEpisode = remember(podcastSegments) { podcastSegments.groupBy { it.episodeId } }
    var podcastSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var episodeFilter by rememberSaveable { mutableStateOf("All") }
    var episodeQuery by rememberSaveable { mutableStateOf("") }
    var episodeSearchOpen by rememberSaveable { mutableStateOf(false) }
    var expandedSegmentEpisodes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var expandedNotesEpisodes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val expandedSegmentSet = remember(expandedSegmentEpisodes) { expandedSegmentEpisodes.toSet() }
    val expandedNotesSet = remember(expandedNotesEpisodes) { expandedNotesEpisodes.toSet() }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val visibleEpisodes = remember(episodes, episodeQuery, episodeFilter, oldestFirst) {
        filterEpisodes(episodes, episodeQuery, episodeFilter, oldestFirst)
    }
    ShowDetailScreen(
        podcast = podcast,
        episodes = episodes,
        visibleEpisodes = visibleEpisodes,
        unplayedCount = unplayedCount,
        segmentsByEpisode = segmentsByEpisode,
        activeProgressMap = activeProgressMap,
        filesDir = filesDir,
        refreshing = refreshing,
        podcastSettingsOpen = podcastSettingsOpen,
        episodeFilter = episodeFilter,
        episodeQuery = episodeQuery,
        episodeSearchOpen = episodeSearchOpen,
        oldestFirst = oldestFirst,
        expandedSegmentSet = expandedSegmentSet,
        expandedNotesSet = expandedNotesSet,
        onBack = onBack,
        onRefresh = {
            scope.launch {
                refreshing = true
                val known = dao.episodesForPodcast(podcast.id).map { it.id }.toSet()
                try {
                    DefaultSubscription.subscribeFeed(podcast.feedUrl, dao)
                    val fresh = dao.episodesForPodcast(podcast.id).count { it.id !in known }
                    Notices.show(if (fresh > 0) "$fresh new episode${if (fresh == 1) "" else "s"}" else "Episodes are up to date", NoticeKind.Success)
                } catch (e: Exception) {
                    Notices.show(e.message ?: "Could not refresh the feed", NoticeKind.Error)
                } finally {
                    refreshing = false
                }
            }
        },
        onTogglePodcastSettings = { podcastSettingsOpen = !podcastSettingsOpen },
        onUpdatePodcast = { updated -> scope.launch { dao.savePodcast(updated) } },
        onRequestRemovePodcast = { onRequestRemovePodcast(podcast) },
        onFilterChange = { episodeFilter = it },
        onToggleSearch = {
            episodeSearchOpen = !episodeSearchOpen
            if (!episodeSearchOpen) episodeQuery = ""
        },
        onQueryChange = { episodeQuery = it },
        onToggleSort = onToggleSort,
        onToggleNotes = { id ->
            expandedNotesEpisodes = if (id in expandedNotesSet) expandedNotesEpisodes - id else expandedNotesEpisodes + id
        },
        onToggleSegments = { id ->
            expandedSegmentEpisodes = if (id in expandedSegmentSet) expandedSegmentEpisodes - id else expandedSegmentEpisodes + id
        },
        onToggleStar = onToggleStar,
        onSeekTimestamp = { ep, ms -> onSeekTimestamp(ep, podcast, ms) },
        onKeepSegment = onKeepSegment,
        onScanAgain = onScanAgain,
        onOpenTranscript = onOpenTranscript,
        onPlayEpisode = { ep -> onPlayEpisode(ep, podcast) },
        onPlayNext = { ep -> onPlayNext(ep, podcast) },
        onDownloadEpisode = onDownloadEpisode,
        onCancelEpisode = onCancelEpisode,
        onAddToQueue = { ep -> onAddToQueue(ep, podcast) },
        onDeleteDownload = onDeleteDownload,
        onToggleFinished = onToggleFinished,
        onArchiveEpisode = onArchiveEpisode,
        onArchivePlayedEpisodes = { onArchivePlayedEpisodes(podcast.id, episodes) },
        onRestoreEpisode = onRestoreEpisode,
        onRequestDeleteEpisode = onRequestDeleteEpisode
    )
}

private suspend fun enqueueEpisode(context: android.content.Context, dao: LibraryDao, episode: Episode, announce: Boolean = false) {
    dao.deleteSegments(episode.id)
    dao.saveEpisode(episode.copy(status = "QUEUED", error = null))
    val request = OneTimeWorkRequestBuilder<EpisodeWorker>()
        .setInputData(workDataOf("episodeId" to episode.id, EpisodeWorker.ANNOUNCE to announce))
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork("episode-${episode.id}", ExistingWorkPolicy.KEEP, request)
}

private suspend fun cancelEpisode(context: android.content.Context, dao: LibraryDao, episode: Episode) {
    WorkManager.getInstance(context).cancelUniqueWork("episode-${episode.id}")
    EpisodeProgressTracker.clear(episode.id)
    val downloaded = episode.localPath?.let(::File)?.isFile == true
    dao.saveEpisode(episode.copy(status = if (downloaded) "READY" else "NOT_DOWNLOADED", error = null))
}
