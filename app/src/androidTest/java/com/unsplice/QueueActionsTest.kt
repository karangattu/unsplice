package com.unsplice

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class QueueActionsTest {
    @get:Rule val compose = createComposeRule()

    private fun queueItem(id: String) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(id).build())
        .build()

    private fun showQueue(canClearPlayed: Boolean, onClearPlayed: () -> Unit = {}) {
        compose.setContent {
            UnspliceTheme {
                QueueTab(
                    upcoming = listOf(queueItem("Current")),
                    currentId = "Current",
                    episodesById = emptyMap(),
                    podcastsById = emptyMap(),
                    onPlayItem = {},
                    onMoveItem = { _, _ -> },
                    onFinishItem = {},
                    onRemoveItem = {},
                    canClearPlayed = canClearPlayed,
                    onClearPlayed = onClearPlayed
                )
            }
        }
    }

    @Test fun clearPlayedIsDisabledWhenQueueHasNoPlayedItems() {
        showQueue(canClearPlayed = false)
        compose.onNodeWithTag("clear-played-queue").assertIsNotEnabled()
    }

    @Test fun clearPlayedInvokesBulkQueueAction() {
        var cleared = false
        showQueue(canClearPlayed = true) { cleared = true }
        compose.onNodeWithTag("clear-played-queue").assertIsEnabled().performClick()
        assertTrue(cleared)
    }
}
