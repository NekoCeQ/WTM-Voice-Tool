package com.wtmt.voicechanger

import com.wtmt.voicechanger.adb.WifiHandleTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbNetworkGuardTest {

    @Test
    fun emptyTrackerReportsDisconnected() {
        val tracker = WifiHandleTracker()
        assertFalse(tracker.hasAnyConnected())
        assertFalse(tracker.hasAnyConnected(excludingHandle = 1L))
        assertNull(tracker.firstHandle())
    }

    @Test
    fun singleWifiHandleConnectsAndExcludesCorrectly() {
        val tracker = WifiHandleTracker()
        tracker.markAvailable(101L)
        assertTrue(tracker.hasAnyConnected())
        assertFalse(tracker.hasAnyConnected(excludingHandle = 101L))
        assertEquals(101L, tracker.firstHandle())

        tracker.markLost(101L)
        assertFalse(tracker.hasAnyConnected())
        assertNull(tracker.firstHandle())
    }

    @Test
    fun multipleWifiHandlesStayConnectedWhenOneIsLost() {
        val tracker = WifiHandleTracker()
        tracker.markAvailable(101L)
        tracker.markAvailable(202L)
        assertTrue(tracker.hasAnyConnected(excludingHandle = 101L))
        assertTrue(tracker.hasAnyConnected(excludingHandle = 202L))

        tracker.markLost(101L)
        assertTrue(tracker.hasAnyConnected())
        assertTrue(tracker.hasAnyConnected(excludingHandle = 101L))
        assertFalse(tracker.hasAnyConnected(excludingHandle = 202L))
        assertEquals(202L, tracker.firstHandle())

        tracker.markLost(202L)
        assertFalse(tracker.hasAnyConnected())
        assertNull(tracker.firstHandle())
    }

    @Test
    fun clearRemovesAllHandles() {
        val tracker = WifiHandleTracker()
        tracker.markAvailable(1L)
        tracker.markAvailable(2L)
        tracker.clear()
        assertFalse(tracker.hasAnyConnected())
        assertNull(tracker.firstHandle())
    }
}
