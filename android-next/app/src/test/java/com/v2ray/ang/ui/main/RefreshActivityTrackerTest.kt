package com.v2ray.ang.ui.main

import kotlinx.coroutines.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RefreshActivityTrackerTest {
    @Test fun tracksOverlappingRequestsAndCleansUpAfterCancellationAndErrors() = runBlocking {
        val tracker = RefreshActivityTracker()
        assertEquals(0, tracker.count.value)
        val pending = launch(start = CoroutineStart.UNDISPATCHED) { tracker.track { awaitCancellation() } }
        tracker.track { assertEquals(2, tracker.count.value) }
        assertEquals(1, tracker.count.value)
        pending.cancelAndJoin()
        assertEquals(0, tracker.count.value)
        val failure = runCatching { tracker.track { error("offline") } }.exceptionOrNull()
        assertEquals("offline", failure?.message)
        assertEquals(0, tracker.count.value)
    }
}
