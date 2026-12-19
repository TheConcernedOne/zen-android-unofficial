/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import androidx.compose.ui.graphics.Color
import app.zen.browser.model.Tab
import app.zen.browser.model.TabFolder
import app.zen.browser.model.Workspace

/*
 * Tab groups, as in Firefox for Android: a named, coloured set of tabs shown as one card in the tab manager.
 * A group is stored as a `tab_folders` row (title, colour) and a tab joins it through `Tab.parentId`, so groups
 * needed no schema change. A group with no tabs isn't shown; it's removed at the next start, which lets Undo
 * bring a deleted group back with its tabs.
 */

/** Firefox's nine group colours. Stored by [name]; pastel fills that keep dark text readable in both themes. */
enum class GroupColor(val label: String, val fill: Color) {
    YELLOW("Yellow", Color(0xFFFFE08A)),
    ORANGE("Orange", Color(0xFFFFC48A)),
    RED("Red", Color(0xFFFFADA8)),
    PINK("Pink", Color(0xFFFFB3D6)),
    PURPLE("Purple", Color(0xFFD9BBFF)),
    BLUE("Blue", Color(0xFFAFCBFF)),
    CYAN("Cyan", Color(0xFFA3E6EE)),
    GREEN("Green", Color(0xFFB8E6A6)),
    GREY("Grey", Color(0xFFD3D3DA));

    companion object {
        val Default = YELLOW
        val OnFill = Color(0xFF1B1B21)
        fun fromStored(value: String?): GroupColor = entries.firstOrNull { it.name == value } ?: Default
    }
}

/** One card in the tab manager: a single tab, or a group with its tabs in order. */
sealed interface TrayEntry {
    val key: String

    data class Single(val tab: Tab) : TrayEntry {
        override val key: String get() = tab.id
    }

    data class Group(val group: TabFolder, val tabs: List<Tab>) : TrayEntry {
        override val key: String get() = groupKey(group.id)
    }
}

private const val GROUP_KEY_PREFIX = "group:"
fun groupKey(groupId: String) = GROUP_KEY_PREFIX + groupId
fun groupIdFromKey(key: String): String? = key.takeIf { it.startsWith(GROUP_KEY_PREFIX) }?.removePrefix(GROUP_KEY_PREFIX)

/**
 * The tab manager's cards, in tab order. A group sits where its first tab is. Tabs that point at a group that no
 * longer exists show on their own.
 */
fun trayEntries(tabs: List<Tab>, groups: List<TabFolder>): List<TrayEntry> {
    val byId = groups.associateBy { it.id }
    // A pinned tab is never part of a group card, even if old data says so.
    val members = tabs.filter { !it.isPinned && it.parentId != null && it.parentId in byId }.groupBy { it.parentId!! }
    val placed = HashSet<String>()
    val entries = ArrayList<TrayEntry>()
    for (tab in tabs) {
        val groupId = tab.parentId?.takeIf { !tab.isPinned && it in byId }
        when {
            groupId == null -> entries += TrayEntry.Single(tab)
            placed.add(groupId) -> entries += TrayEntry.Group(byId.getValue(groupId), members.getValue(groupId))
        }
    }
    return entries
}

/** "Group N", numbered past the groups that exist, as Firefox names a new group. */
fun nextGroupName(groups: List<TabFolder>): String = "Group ${groups.size + 1}"

/** The groups and tab moves that turn workspaces into tab groups. */
data class GroupConversion(val groups: List<TabFolder>, val moves: List<Move>, val workspacesToDelete: List<String>) {
    data class Move(val tabId: String, val groupId: String, val sortOrder: Int)

    val isEmpty: Boolean get() = groups.isEmpty() && moves.isEmpty() && workspacesToDelete.isEmpty()
}

/**
 * Workspaces become tab groups (DECISIONS 2026-12-13). Tabs of [defaultId] stay as they are, ungrouped. Every other
 * workspace's tabs become one group named after it, appended after the existing tabs, and the workspace is
 * removed. Tabs whose workspace row is missing are kept too, in a group per missing id. Nothing is deleted.
 */
fun planGroupConversion(
    tabs: List<Tab>,
    workspaces: List<Workspace>,
    defaultId: String,
    newId: () -> String,
): GroupConversion {
    val names = workspaces.associate { it.id to it.name }
    var order = (tabs.filter { it.workspaceId == defaultId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val groups = ArrayList<TabFolder>()
    val moves = ArrayList<GroupConversion.Move>()
    val foreign = tabs.filter { it.workspaceId != defaultId }.groupBy { it.workspaceId }
    // Keep the workspaces' own order for the new groups.
    val workspaceOrder = workspaces.map { it.id }
    val ids = foreign.keys.sortedBy { id -> workspaceOrder.indexOf(id).let { if (it < 0) Int.MAX_VALUE else it } }
    ids.forEachIndexed { index, workspaceId ->
        val group = TabFolder(
            id = newId(),
            workspaceId = defaultId,
            title = names[workspaceId]?.trim()?.takeIf { it.isNotEmpty() } ?: "Group ${index + 1}",
            color = GroupColor.entries[index % GroupColor.entries.size].name,
            sortOrder = index,
        )
        groups += group
        foreign.getValue(workspaceId).sortedBy { it.sortOrder }.forEach { tab ->
            moves += GroupConversion.Move(tab.id, group.id, order++)
        }
    }
    val doomed = workspaces.map { it.id }.filter { it != defaultId }
    return GroupConversion(groups, moves, doomed)
}
