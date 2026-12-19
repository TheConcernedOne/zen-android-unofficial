/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import app.zen.browser.model.Tab
import app.zen.browser.prefs.CloseInactiveTabs
import org.junit.Assert.*
import org.junit.Test

class InactiveTabsTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun tab(id: String, age: Long, private: Boolean = false) =
        Tab(id = id, lastAccessed = now - age, isIncognito = private)

    @Test fun neverAndUnknownSettingsKeepEveryTab() {
        val tabs = listOf(tab("old", 90 * day))
        assertTrue(inactiveTabIds(tabs, null, CloseInactiveTabs.NEVER, now).isEmpty())
        assertEquals(CloseInactiveTabs.NEVER, CloseInactiveTabs.fromPref("unknown"))
    }

    @Test fun selectedAndPrivateTabsAreKeptEvenWhenOld() {
        val tabs = listOf(tab("selected", 90 * day), tab("private", 90 * day, true), tab("old", 90 * day))
        assertEquals(setOf("old"), inactiveTabIds(tabs, "selected", CloseInactiveTabs.DAY, now))
    }

    @Test fun allLimitsUseStrictCutoffAndKeepFutureTimestamps() {
        listOf(CloseInactiveTabs.DAY to day, CloseInactiveTabs.WEEK to 7 * day, CloseInactiveTabs.MONTH to 30 * day)
            .forEach { (setting, age) ->
                val tabs = listOf(tab("older", age + 1), tab("boundary", age), tab("newer", age - 1), tab("future", -day))
                assertEquals(setting.label, setOf("older"), inactiveTabIds(tabs, null, setting, now))
            }
    }

    @Test fun emptyListAndMissingSelectedIdAreHandled() {
        assertTrue(inactiveTabIds(emptyList(), "missing", CloseInactiveTabs.DAY, now).isEmpty())
        assertEquals(setOf("old"), inactiveTabIds(listOf(tab("old", 2 * day)), "missing", CloseInactiveTabs.DAY, now))
    }

    @Test fun groupedTabsFollowTheAgeRuleButPinnedTabsAreExempt() {
        val grouped = tab("grouped", 2 * day).copy(parentId = "group")
        val pinned = tab("pinned", 2 * day).copy(isPinned = true)
        assertEquals(setOf("grouped"), inactiveTabIds(listOf(grouped, pinned), null, CloseInactiveTabs.DAY, now))
    }
}
