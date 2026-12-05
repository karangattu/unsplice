package com.echomute

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class NoticesTest {

    @Before
    fun clearNotices() {
        Notices.clear()
    }

    /** Runs the notice queue like the app root does, and cancels it when the test is done. */
    private fun CoroutineScope.runner(): Job = launch { Notices.run() }

    @Test
    fun showsQueuedNoticeThenWaitsForItsDurationBeforeDismissing() = runBlocking {
        val job = runner()
        try {
            Notices.show(AppNotice(text = "Saved to queue", durationMs = 60L))

            val shown = withTimeoutOrNull(5_000) { Notices.shown.first { it != null } }
                ?: error("The notice never became visible")
            assertEquals("Saved to queue", shown.notice.text)
            assertEquals(false, shown.dismissing)

            val dismissed = withTimeoutOrNull(5_000) { Notices.shown.first { it != null && it.dismissing } }
                ?: error("The notice never started dismissing")
            assertEquals(true, dismissed.dismissing)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun showsQueuedNoticesInOrderOneAtATime() = runBlocking {
        val job = runner()
        try {
            Notices.show(AppNotice(text = "First", durationMs = 60L))
            val first = withTimeoutOrNull(5_000) { Notices.shown.first { it?.notice?.text == "First" } }
                ?: error("The first notice never became visible")
            assertEquals(false, first.dismissing)

            // Second is queued while the first is still on screen; it must wait its turn.
            Notices.show(AppNotice(text = "Second", durationMs = 60L))
            val second = withTimeoutOrNull(5_000) { Notices.shown.first { it?.notice?.text == "Second" } }
                ?: error("The second notice never became visible")
            assertEquals(false, second.dismissing)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun manualDismissalSkipsTheVisibleNotice() = runBlocking {
        val job = runner()
        try {
            Notices.show(AppNotice(text = "Sticky", durationMs = 60_000L))
            val shown = withTimeoutOrNull(5_000) { Notices.shown.first { it != null } }!!
            assertEquals(false, shown.dismissing)

            Notices.dismiss()
            val dismissed = withTimeoutOrNull(5_000) { Notices.shown.first { it != null && it.dismissing } }!!
            assertEquals(true, dismissed.dismissing)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun dismissWhileIdleDoesNotBlockTheNextNotice() = runBlocking {
        Notices.dismiss()
        val job = runner()
        try {
            Notices.show(AppNotice(text = "Hello", durationMs = 60L))
            val shown = withTimeoutOrNull(5_000) { Notices.shown.first { it != null } }!!
            assertEquals("Hello", shown.notice.text)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun showsNoticeQueuedBeforeRunnerStarts() = runBlocking {
        Notices.show(AppNotice(text = "Early", durationMs = 60L))
        val job = runner()
        try {
            val shown = withTimeoutOrNull(5_000) { Notices.shown.first { it != null } }
                ?: error("The early notice never became visible")
            assertEquals("Early", shown.notice.text)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun usesLongerDefaultDurationForErrorsAndActions() {
        assertEquals(2_400L, AppNotice("Info", NoticeKind.Info).durationMs)
        assertEquals(2_400L, AppNotice("Saved", NoticeKind.Success).durationMs)
        assertEquals(5_000L, AppNotice("Failed", NoticeKind.Error).durationMs)
        assertEquals(5_000L, AppNotice("Skipped", NoticeKind.Info, actionLabel = "Undo").durationMs)
    }
}
