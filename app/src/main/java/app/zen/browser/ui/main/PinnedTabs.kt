/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import app.zen.browser.model.Tab

// Pinned tabs ("Pinned in place", docs: pin mock B). Pure helpers, so the rules are unit-tested.

/** Pinned tabs first; each section keeps its own order (the sort is stable). */
internal fun pinnedFirst(tabs: List<Tab>): List<Tab> = tabs.sortedByDescending { it.isPinned }

/**
 * Order after pinning or unpinning [tabId]. A pinned tab joins the end of the pinned section and leaves its group;
 * an unpinned tab becomes the first unpinned one. Unknown ids change nothing.
 */
internal fun withPinned(list: List<Tab>, tabId: String, pinned: Boolean): List<Tab> {
    val tab = list.firstOrNull { it.id == tabId } ?: return list
    if (tab.isPinned == pinned) return list
    val rest = list.filter { it.id != tabId }
    return if (pinned) {
        rest.filter { it.isPinned } + tab.copy(isPinned = true, parentId = null) + rest.filter { !it.isPinned }
    } else {
        rest.filter { it.isPinned } + tab.copy(isPinned = false) + rest.filter { !it.isPinned }
    }
}

/** The ids in [ids] that may close: pinned tabs stay until they are unpinned. */
internal fun closableIds(tabs: List<Tab>, ids: Set<String>): Set<String> =
    tabs.filter { it.id in ids && !it.isPinned }.mapTo(HashSet()) { it.id }

/** What "Close all" closes in the shown mode: every private tab, or every unpinned normal tab. */
internal fun closeAllIds(tabs: List<Tab>, isPrivate: Boolean): Set<String> =
    tabs.filter { it.isIncognito == isPrivate && !it.isPinned }.mapTo(HashSet()) { it.id }

/** The page menu offers Pin tab only on a normal tab that shows a page (a blank new tab has nothing to return to). */
internal fun canPinTab(isPrivate: Boolean, hasPage: Boolean): Boolean = !isPrivate && hasPage

/**
 * Empty grid cells to leave after the last pinned card so pinned and other cards never share a row.
 * Zero when nothing is pinned, nothing follows the pinned cards, or the pinned cards fill their rows.
 */
internal fun pinnedRowGap(pinnedCount: Int, columns: Int, totalCount: Int): Int =
    if (pinnedCount == 0 || pinnedCount >= totalCount || columns < 2) 0 else (columns - pinnedCount % columns) % columns
