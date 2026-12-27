package com.zhigeng.app

import com.zhigeng.app.data.platform.SourcePlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationHistoryTest {
    @Test
    fun homeIsTheOnlyExitLevel() {
        val history = NavigationHistory()

        assertEquals(Screen.Home, history.current)
        assertFalse(history.canGoBack)
        assertFalse(history.back())
        assertEquals(Screen.Home, history.current)
    }

    @Test
    fun nestedPagesPopOneLevelAtATime() {
        val history = NavigationHistory()
        history.push(Screen.TaskDetail("t1"))
        history.push(Screen.AddNotice("t1"))

        assertTrue(history.canGoBack)
        assertTrue(history.back())
        assertEquals(Screen.TaskDetail("t1"), history.current)
        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.canGoBack)
        assertFalse(history.back())
    }

    @Test
    fun platformsTabReturnsHomeBeforeExiting() {
        val history = NavigationHistory()
        history.reset(Screen.Platforms)

        assertTrue(history.canGoBack)
        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.canGoBack)
        assertFalse(history.back())
    }

    @Test
    fun memoLoginReturnsToPlatformsThenHome() {
        val history = NavigationHistory()
        history.reset(Screen.Platforms)
        history.push(Screen.PlatformLogin(SourcePlatform.YUKETANG))

        assertTrue(history.back())
        assertEquals(Screen.Platforms, history.current)
        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.back())
    }

    @Test
    fun memoRootReturnsHomeBeforeExiting() {
        val history = NavigationHistory()
        history.reset(Screen.Memo)

        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.back())
    }

    @Test
    fun replacingNewMemoWithDetailReturnsToMemoTab() {
        val history = NavigationHistory()
        history.reset(Screen.Memo)
        history.push(Screen.AddTask)
        history.replaceTop(Screen.TaskDetail("memo-1"))

        assertEquals(Screen.TaskDetail("memo-1"), history.current)
        assertTrue(history.back())
        assertEquals(Screen.Memo, history.current)
        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
    }

    @Test
    fun switchingTabsDoesNotAccumulateOldPages() {
        val history = NavigationHistory()
        history.reset(Screen.Platforms)
        history.reset(Screen.Memo)
        history.reset(Screen.Home)
        history.reset(Screen.Memo)

        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.canGoBack)
    }

    @Test
    fun pushingCurrentPageTwiceIsIgnored() {
        val history = NavigationHistory()
        history.push(Screen.Home)
        assertFalse(history.canGoBack)

        history.reset(Screen.Platforms)
        history.push(Screen.Platforms)
        assertTrue(history.back())
        assertEquals(Screen.Home, history.current)
        assertFalse(history.canGoBack)
    }
}
