package com.unsplice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TranscriptDialog(
    episodeTitle: String,
    lines: List<TranscriptLine>,
    readPosition: () -> Long,
    onSeek: (Long) -> Unit,
    onMarkAd: (TranscriptLine) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(lines, query) { filterTranscriptLines(lines, query) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = UnspliceSurface,
        contentColor = UnspliceIvory
    ) {
        val currentPositionMs = readPosition()
        DarkSheetSystemBars()
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Transcript", style = MaterialTheme.typography.titleLarge, color = UnspliceIvory)
                    Text(
                        episodeTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = UnspliceSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close transcript", tint = UnspliceSlate)
                }
            }
            Spacer(Modifier.height(10.dp))
            UnspliceSearchField(
                value = query,
                onValueChange = { query = it },
                label = "Search transcript",
                modifier = Modifier.padding(bottom = 10.dp).testTag("transcript-search")
            )
            if (filtered.isEmpty()) {
                Text(
                    "No matching transcript lines.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = UnspliceSlate,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.startMs }) { line ->
                        val active = currentPositionMs in line.startMs..line.endMs
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) UnsplicePrimaryContainer else UnspliceSurfaceElevated.copy(alpha = 0.55f))
                                .clickable { onSeek(line.startMs) }
                                .padding(vertical = 8.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                formatTime(line.startMs),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = if (active) UnsplicePrimary else UnspliceTangerine,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(52.dp)
                            )
                            Text(
                                line.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) UnspliceIvory else UnspliceIvory.copy(alpha = 0.88f),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onMarkAd(line) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("Flag ad", style = MaterialTheme.typography.labelSmall, color = UnspliceTangerine, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListeningStatsDialog(
    stats: ListeningStats,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = UnspliceSurface,
        contentColor = UnspliceIvory
    ) {
        DarkSheetSystemBars()
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Listening Stats", style = MaterialTheme.typography.titleLarge, color = UnspliceIvory, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close stats", tint = UnspliceSlate)
                }
            }
            val cardShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(Brush.linearGradient(listOf(UnsplicePrimaryContainer, UnspliceSurfaceBright)))
                    .border(1.dp, UnsplicePrimary.copy(alpha = 0.35f), cardShape)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = UnspliceTangerine, modifier = Modifier.size(16.dp))
                        Text(
                            "TOTAL TIME SAVED",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                            color = UnsplicePrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        formatCompactDuration(stats.totalSavedMs).ifEmpty { "0s" },
                        style = MaterialTheme.typography.headlineMedium.tabular(),
                        color = UnspliceIvory,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = UnspliceSurfaceElevated,
                border = BorderStroke(1.dp, UnspliceHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatLine(Icons.Filled.Headphones, "Total listening time", formatCompactDuration(stats.totalListenedMs).ifEmpty { "0s" }, UnspliceIvory)
                    HorizontalDivider(color = UnspliceHairline)
                    StatLine(Icons.Filled.FastForward, "Ads & intros skipped", formatCompactDuration(stats.adSkippedMs).ifEmpty { "0s" }, UnspliceTangerine)
                    StatLine(Icons.Filled.Speed, "Variable speed saved", formatCompactDuration(stats.speedSavedMs).ifEmpty { "0s" }, UnsplicePrimary)
                    StatLine(Icons.Filled.GraphicEq, "Trim silence saved", formatCompactDuration(stats.silenceSavedMs).ifEmpty { "0s" }, UnspliceSlate)
                }
            }
        }
    }
}

@Composable
private fun StatLine(icon: ImageVector, label: String, value: String, highlight: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(highlight.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = highlight, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = UnspliceSlate, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular(), fontWeight = FontWeight.Bold, color = highlight)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsDialog(
    trimSilence: Boolean,
    voiceBoost: Boolean,
    autoDeletePlayed: Boolean,
    autoArchivePlayed: Boolean,
    autoDownloadLimit: Int,
    wifiOnlyDownloads: Boolean,
    batteryOptimizationsIgnored: Boolean,
    storageList: List<PodcastStorageUsage>,
    version: String?,
    feedbackCounts: List<SourceActionCount>,
    learnedAdCount: Int,
    update: AppRelease?,
    updateChecking: Boolean,
    updateStatus: String?,
    updateDownload: UpdateDownload,
    onTrimSilenceChange: (Boolean) -> Unit,
    onVoiceBoostChange: (Boolean) -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onAutoArchiveChange: (Boolean) -> Unit,
    onAutoDownloadLimitSelect: (Int) -> Unit,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onClearPodcastStorage: (PodcastStorageUsage) -> Unit,
    onExportSubscriptions: () -> Unit,
    onImportSubscriptions: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearLearnedAds: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (AppRelease) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = UnspliceSurface,
        contentColor = UnspliceIvory
    ) {
        DarkSheetSystemBars()
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Settings", style = MaterialTheme.typography.titleLarge, color = UnspliceIvory, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close settings", tint = UnspliceSlate)
                }
            }
            SettingsContent(
                modifier = Modifier.weight(1f, fill = false),
            trimSilence = trimSilence,
            voiceBoost = voiceBoost,
            autoDeletePlayed = autoDeletePlayed,
            autoArchivePlayed = autoArchivePlayed,
            autoDownloadLimit = autoDownloadLimit,
            wifiOnlyDownloads = wifiOnlyDownloads,
            batteryOptimizationsIgnored = batteryOptimizationsIgnored,
            storageList = storageList,
            version = version,
            feedbackCounts = feedbackCounts,
            learnedAdCount = learnedAdCount,
            update = update,
            updateChecking = updateChecking,
            updateStatus = updateStatus,
            updateDownload = updateDownload,
            onTrimSilenceChange = onTrimSilenceChange,
            onVoiceBoostChange = onVoiceBoostChange,
            onAutoDeleteChange = onAutoDeleteChange,
            onAutoArchiveChange = onAutoArchiveChange,
            onAutoDownloadLimitSelect = onAutoDownloadLimitSelect,
            onWifiOnlyDownloadsChange = onWifiOnlyDownloadsChange,
            onOpenBatterySettings = onOpenBatterySettings,
            onClearPodcastStorage = onClearPodcastStorage,
            onExportSubscriptions = onExportSubscriptions,
            onImportSubscriptions = onImportSubscriptions,
            onExportBackup = onExportBackup,
            onRestoreBackup = onRestoreBackup,
            onClearLearnedAds = onClearLearnedAds,
            onCheckForUpdates = onCheckForUpdates,
            onDownloadUpdate = onDownloadUpdate
            )
        }
    }
}

@Composable
internal fun SettingsScreen(
    trimSilence: Boolean,
    voiceBoost: Boolean,
    autoDeletePlayed: Boolean,
    autoArchivePlayed: Boolean,
    autoDownloadLimit: Int,
    wifiOnlyDownloads: Boolean,
    batteryOptimizationsIgnored: Boolean,
    storageList: List<PodcastStorageUsage>,
    version: String?,
    feedbackCounts: List<SourceActionCount>,
    learnedAdCount: Int,
    update: AppRelease?,
    updateChecking: Boolean,
    updateStatus: String?,
    updateDownload: UpdateDownload,
    onTrimSilenceChange: (Boolean) -> Unit,
    onVoiceBoostChange: (Boolean) -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onAutoArchiveChange: (Boolean) -> Unit,
    onAutoDownloadLimitSelect: (Int) -> Unit,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onClearPodcastStorage: (PodcastStorageUsage) -> Unit,
    onExportSubscriptions: () -> Unit,
    onImportSubscriptions: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearLearnedAds: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (AppRelease) -> Unit,
    onBack: () -> Unit
) {
    Surface(color = UnspliceSurface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = UnspliceIvory)
                }
                Text("Settings", style = MaterialTheme.typography.titleLarge, color = UnspliceIvory)
            }
            SettingsContent(
                modifier = Modifier.weight(1f),
            trimSilence = trimSilence,
            voiceBoost = voiceBoost,
            autoDeletePlayed = autoDeletePlayed,
            autoArchivePlayed = autoArchivePlayed,
            autoDownloadLimit = autoDownloadLimit,
            wifiOnlyDownloads = wifiOnlyDownloads,
            batteryOptimizationsIgnored = batteryOptimizationsIgnored,
            storageList = storageList,
            version = version,
            feedbackCounts = feedbackCounts,
            learnedAdCount = learnedAdCount,
            update = update,
            updateChecking = updateChecking,
            updateStatus = updateStatus,
            updateDownload = updateDownload,
            onTrimSilenceChange = onTrimSilenceChange,
            onVoiceBoostChange = onVoiceBoostChange,
            onAutoDeleteChange = onAutoDeleteChange,
            onAutoArchiveChange = onAutoArchiveChange,
            onAutoDownloadLimitSelect = onAutoDownloadLimitSelect,
            onWifiOnlyDownloadsChange = onWifiOnlyDownloadsChange,
            onOpenBatterySettings = onOpenBatterySettings,
            onClearPodcastStorage = onClearPodcastStorage,
            onExportSubscriptions = onExportSubscriptions,
            onImportSubscriptions = onImportSubscriptions,
            onExportBackup = onExportBackup,
            onRestoreBackup = onRestoreBackup,
            onClearLearnedAds = onClearLearnedAds,
            onCheckForUpdates = onCheckForUpdates,
            onDownloadUpdate = onDownloadUpdate
            )
        }
    }
}

@Composable
private fun SettingsContent(
    trimSilence: Boolean,
    voiceBoost: Boolean,
    autoDeletePlayed: Boolean,
    autoArchivePlayed: Boolean,
    autoDownloadLimit: Int,
    wifiOnlyDownloads: Boolean,
    batteryOptimizationsIgnored: Boolean,
    storageList: List<PodcastStorageUsage>,
    version: String?,
    feedbackCounts: List<SourceActionCount>,
    learnedAdCount: Int,
    update: AppRelease?,
    updateChecking: Boolean,
    updateStatus: String?,
    updateDownload: UpdateDownload,
    onTrimSilenceChange: (Boolean) -> Unit,
    onVoiceBoostChange: (Boolean) -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onAutoArchiveChange: (Boolean) -> Unit,
    onAutoDownloadLimitSelect: (Int) -> Unit,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onClearPodcastStorage: (PodcastStorageUsage) -> Unit,
    onExportSubscriptions: () -> Unit,
    onImportSubscriptions: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearLearnedAds: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (AppRelease) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSectionCard(title = "Playback & Audio") {
            SettingsSwitchRow("Trim silence globally", trimSilence, onTrimSilenceChange)
            HorizontalDivider(color = UnspliceHairline)
            SettingsSwitchRow("Voice boost (volume leveling)", voiceBoost, onVoiceBoostChange)
            HorizontalDivider(color = UnspliceHairline)
            SettingsSwitchRow("Delete episodes after playing", autoDeletePlayed, onAutoDeleteChange)
            HorizontalDivider(color = UnspliceHairline)
            SettingsSwitchRow("Archive episodes after playing", autoArchivePlayed, onAutoArchiveChange)
            HorizontalDivider(color = UnspliceHairline)
            SettingValueRow(
                label = "Auto-download limit",
                value = if (autoDownloadLimit == 0) "Off" else "$autoDownloadLimit episodes",
                options = listOf("Off", "1 episode", "2 episodes", "5 episodes", "10 episodes"),
                onSelectOption = { selected ->
                    onAutoDownloadLimitSelect(
                        when (selected) {
                            "Off" -> 0
                            "1 episode" -> 1
                            "2 episodes" -> 2
                            "5 episodes" -> 5
                            else -> 10
                        }
                    )
                }
            )
            HorizontalDivider(color = UnspliceHairline)
            SettingsSwitchRow("Download over Wi-Fi only", wifiOnlyDownloads, onWifiOnlyDownloadsChange)
            HorizontalDivider(color = UnspliceHairline)
            SettingValueRow(
                label = "Background scanning",
                value = if (batteryOptimizationsIgnored) "Unrestricted" else "Allow in system settings",
                hasAction = true,
                onClick = onOpenBatterySettings
            )
        }
        SettingsSectionCard(title = "Ad Detection") {
            var confirmClearLearnedAds by remember { mutableStateOf(false) }
            Text(
                "Local feedback tunes each detector's confidence. Keeping a segment or undoing a skip lowers it; flagging a missed ad raises it.",
                style = MaterialTheme.typography.bodySmall,
                color = UnspliceSlate
            )
            if (feedbackCounts.isEmpty()) {
                Text(
                    "No feedback yet. Keep a bad segment or flag an ad to start.",
                    style = MaterialTheme.typography.labelSmall,
                    color = UnspliceMuted
                )
            } else {
                feedbackCounts.groupBy { it.source }.forEach { (source, rows) ->
                    HorizontalDivider(color = UnspliceHairline)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            formatAdSegmentLabel(source),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = UnspliceIvory
                        )
                        Text(
                            rows.joinToString(" \u2022 ") { "${it.count} ${it.action}" },
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = UnspliceSlate
                        )
                    }
                }
            }
            if (learnedAdCount > 0) {
                HorizontalDivider(color = UnspliceHairline)
                SettingValueRow(
                    label = "Learned ads",
                    value = "$learnedAdCount saved",
                    hasAction = true,
                    onClick = { confirmClearLearnedAds = true }
                )
                if (confirmClearLearnedAds) {
                    AlertDialog(
                        onDismissRequest = { confirmClearLearnedAds = false },
                        title = { Text("Clear learned ads?") },
                        text = { Text("Unsplice will stop skipping ads it learned from your flags. Detected breaks are not affected.") },
                        confirmButton = {
                            TextButton(onClick = { confirmClearLearnedAds = false; onClearLearnedAds() }) {
                                Text("Clear learned ads", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmClearLearnedAds = false }) { Text("Cancel") }
                        }
                    )
                }
            }
        }
        SettingsSectionCard(title = "Downloaded Storage") {
            if (storageList.isEmpty()) {
                Text(
                    "No downloaded episodes on disk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = UnspliceSlate,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                storageList.forEachIndexed { index, usage ->
                    if (index > 0) HorizontalDivider(color = UnspliceHairline)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                usage.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = UnspliceIvory,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${usage.episodeCount} ep • ${formatMegabytes(usage.bytes)} MB",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = UnspliceSlate
                            )
                        }
                        TextButton(onClick = { onClearPodcastStorage(usage) }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        SettingsSectionCard(title = "Subscriptions & Backup") {
            BackupActionRow(
                title = "Export subscriptions (OPML)",
                subtitle = "Save your shows for any podcast app.",
                action = "Export",
                onClick = onExportSubscriptions
            )
            HorizontalDivider(color = UnspliceHairline)
            BackupActionRow(
                title = "Import subscriptions (OPML)",
                subtitle = "Subscribe to every feed in an OPML file.",
                action = "Import",
                onClick = onImportSubscriptions
            )
            HorizontalDivider(color = UnspliceHairline)
            BackupActionRow(
                title = "Export library backup",
                subtitle = "Keeps progress, stars and archived episodes.",
                action = "Export",
                onClick = onExportBackup
            )
            HorizontalDivider(color = UnspliceHairline)
            BackupActionRow(
                title = "Restore library backup",
                subtitle = "Re-subscribes shows and restores episode state.",
                action = "Restore",
                onClick = onRestoreBackup
            )
        }
        SettingsSectionCard(title = "Updates") {
            Text(
                "Installed version ${version?.let { "v$it" } ?: "unknown"}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = UnspliceSlate
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onCheckForUpdates,
                    enabled = !updateChecking,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (updateChecking) "Checking…" else "Check for updates",
                        color = UnsplicePrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (updateChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = UnsplicePrimary)
                }
            }
            if (!updateStatus.isNullOrBlank()) {
                Text(updateStatus, style = MaterialTheme.typography.bodySmall, color = UnspliceSlate)
            }
            update?.let { release ->
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = { onDownloadUpdate(release) },
                    enabled = !updateDownload.active,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = UnsplicePrimary,
                        contentColor = UnspliceOnPrimary
                    )
                ) {
                    Text(
                        if (updateDownload.active) "Downloading…" else "Download & install v${release.version}",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (updateDownload.active) {
                    Spacer(Modifier.height(6.dp))
                    UnspliceProgressBar(fraction = updateDownload.fraction, height = 4.dp)
                }
            }
        }
    }
}

@Composable
private fun BackupActionRow(
    title: String,
    subtitle: String,
    action: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = UnspliceIvory)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = UnspliceSlate)
        }
        TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
            Text(action, color = UnsplicePrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = UnspliceSlate,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = UnspliceSurfaceElevated,
            border = BorderStroke(1.dp, UnspliceHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = UnspliceIvory, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = UnspliceOnPrimary,
                checkedTrackColor = UnsplicePrimary,
                uncheckedThumbColor = UnspliceSlate,
                uncheckedTrackColor = UnspliceSurfaceBright,
                uncheckedBorderColor = UnspliceOutline
            )
        )
    }
}

@Composable
internal fun RemovePodcastDialog(
    podcast: Podcast,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = UnspliceSurfaceElevated,
        titleContentColor = UnspliceIvory,
        textContentColor = UnspliceSlate,
        title = { Text("Remove ${podcast.title}?") },
        text = { Text("This removes the subscription and deletes any downloaded episodes for this podcast.") },
        confirmButton = {
            TextButton(
                modifier = Modifier.testTag("confirm-remove-podcast"),
                onClick = onConfirm
            ) {
                Text("Remove", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = UnspliceSlate, maxLines = 1, softWrap = false)
            }
        }
    )
}
