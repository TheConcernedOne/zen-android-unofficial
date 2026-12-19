/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import app.zen.browser.model.Tab
import app.zen.browser.model.TabFolder
import app.zen.browser.prefs.CloseInactiveTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pin rules: order, group removal, close protection, close-all, menu visibility, grid row break. */
class PinnedTabsTest {
    private val p1 = Tab(id = "p1", isPinned = true)
    private val p2 = Tab(id = "p2", isPinned = true)
    private val a = Tab(id = "a")
    private val b = Tab(id = "b", parentId = "g")
    private val c = Tab(id = "c")
    private val priv = Tab(id = "x", isIncognito = true)

    private fun ids(tabs: List<Tab>) = tabs.map { it.id }

    @Test fun pinnedFirstKeepsEachSectionsOrder() =
        assertEquals(listOf("p1", "p2", "a", "b", "c"), ids(pinnedFirst(listOf(a, p1, b, p2, c))))

    @Test fun pinningAppendsToThePinnedSection() {
        val out = withPinned(listOf(p1, a, b, c), "c", pinned = true)
        assertEquals(listOf("p1", "c", "a", "b"), ids(out))
        assertTrue(out.first { it.id == "c" }.isPinned)
    }

    @Test fun pinningLeavesTheGroup() {
        val out = withPinned(listOf(a, b, c), "b", pinned = true)
        assertEquals(listOf("b", "a", "c"), ids(out))
        assertNull(out.first().parentId)
    }

    @Test fun unpinningMakesItTheFirstUnpinnedTab() {
        val out = withPinned(listOf(p1, p2, a, b), "p1", pinned = false)
        assertEquals(listOf("p2", "p1", "a", "b"), ids(out))
        assertFalse(out.first { it.id == "p1" }.isPinned)
    }

    @Test fun unknownOrUnchangedPinLeavesTheListAlone() {
        val list = listOf(p1, a)
        assertEquals(list, withPinned(list, "nope", pinned = true))
        assertEquals(list, withPinned(list, "p1", pinned = true))
        assertEquals(list, withPinned(list, "a", pinned = false))
    }

    @Test fun pinnedTabsAreNotClosable() {
        assertEquals(setOf("a"), closableIds(listOf(p1, a, c), setOf("p1", "a", "missing")))
        assertTrue(closableIds(listOf(p1, p2), setOf("p1", "p2")).isEmpty())
    }

    @Test fun closeAllSkipsPinnedAndKeepsModesApart() {
        val list = listOf(p1, a, c, priv)
        assertEquals(setOf("a", "c"), closeAllIds(list, isPrivate = false))
        assertEquals(setOf("x"), closeAllIds(list, isPrivate = true))
        assertTrue(closeAllIds(listOf(p1, p2), isPrivate = false).isEmpty())
    }

    @Test fun pinMenuHiddenInPrivateAndOnBlankPage() {
        assertTrue(canPinTab(isPrivate = false, hasPage = true))
        assertFalse(canPinTab(isPrivate = true, hasPage = true))
        assertFalse(canPinTab(isPrivate = false, hasPage = false))
    }

    @Test fun rowBreakAfterAnOddPinnedRunOnly() {
        assertEquals(1, pinnedRowGap(pinnedCount = 3, columns = 2, totalCount = 5))
        assertEquals(0, pinnedRowGap(pinnedCount = 2, columns = 2, totalCount = 5))
        assertEquals(2, pinnedRowGap(pinnedCount = 4, columns = 3, totalCount = 6))
        assertEquals(0, pinnedRowGap(pinnedCount = 0, columns = 2, totalCount = 5))
        assertEquals(0, pinnedRowGap(pinnedCount = 3, columns = 2, totalCount = 3))
    }

    @Test fun pinnedTabNeverJoinsAGroupCard() {
        val g = TabFolder(id = "g", title = "Reading")
        val legacy = Tab(id = "old", isPinned = true, parentId = "g")
        val entries = trayEntries(listOf(legacy, b, c), listOf(g))
        assertEquals(listOf("old", "group:g", "c"), entries.map { it.key })
        assertEquals(listOf("b"), (entries[1] as TrayEntry.Group).tabs.map { it.id })
    }

    @Test fun inactiveCleanupKeepsPinnedTabs() {
        val day = 86_400_000L
        val now = 100 * day
        val old = { id: String, pinned: Boolean -> Tab(id = id, isPinned = pinned, lastAccessed = now - 90 * day) }
        assertEquals(setOf("o"), inactiveTabIds(listOf(old("p", true), old("o", false)), null, CloseInactiveTabs.DAY, now))
    }
}
