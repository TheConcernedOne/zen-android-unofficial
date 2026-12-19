/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.ui.res.stringResource
import app.zen.browser.R
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zen.browser.model.Tab
import app.zen.browser.model.TabFolder
import app.zen.browser.ui.theme.ZenRadius
import app.zen.browser.ui.theme.ZenSize
import app.zen.browser.ui.theme.ZenSpacing
import androidx.compose.ui.graphics.Color
import app.zen.browser.ui.theme.ZenTheme

/*
 * The tab strip, as in Firefox for Android on tablets: a row of tabs across the top of the screen with the
 * selected one raised, a close button on each and New tab at the end. It sits above the address bar on wide
 * screens; the tab counter and the full tab manager stay. Tabs in a group carry a line in the group's colour.
 */

/** Screens this wide (smallest width, in dp) are tablets and get the tab strip, as Firefox does. */
const val TAB_STRIP_MIN_WIDTH_DP = 600

fun showsTabStrip(smallestWidthDp: Int): Boolean = smallestWidthDp >= TAB_STRIP_MIN_WIDTH_DP

private const val TAB_MIN_WIDTH_DP = 140
private const val TAB_MAX_WIDTH_DP = 240

/** Tabs share the strip evenly between a narrow and a wide limit; past the narrow one the strip scrolls. */
fun stripTabWidthDp(stripWidthDp: Int, tabCount: Int): Int {
    if (tabCount <= 0) return TAB_MAX_WIDTH_DP
    return (stripWidthDp / tabCount).coerceIn(TAB_MIN_WIDTH_DP, TAB_MAX_WIDTH_DP)
}

private val PINNED_TAB_WIDTH = 120.dp
private val STRIP_HEIGHT = 48.dp

/** A 1 dp divider follows the pinned tabs when other tabs follow them. */
private fun hasDivider(tabs: List<Tab>): Boolean = tabs.any { it.isPinned } && tabs.any { !it.isPinned }
private val TAB_HEIGHT = 40.dp

@Composable
fun TabStrip(
    tabs: List<Tab>,
    groups: List<TabFolder>,
    currentTabId: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
    onUnpinTab: (String) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val groupsById = remember(groups) { groups.associateBy { it.id } }
    val state = rememberLazyListState()
    val motion = ZenTheme.motion
    // Keep the selected tab in view, as Firefox does when a tab is opened or picked elsewhere.
    LaunchedEffect(currentTabId, tabs.size) {
        // The divider after the pinned tabs is a list item of its own, so unpinned tabs sit one place later.
        val index = tabs.indexOfFirst { it.id == currentTabId }.let { i ->
            if (i >= 0 && !tabs[i].isPinned && hasDivider(tabs)) i + 1 else i
        }
        if (index >= 0) {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.none { it.index == index && it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }) {
                state.animateScrollToItem(index)
            }
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(STRIP_HEIGHT)
            .background(Color.Transparent)
            .padding(start = ZenSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val tabWidth = stripTabWidthDp(maxWidth.value.toInt(), tabs.size).dp
            LazyRow(
                state = state,
                horizontalArrangement = Arrangement.spacedBy(ZenSpacing.xs),
                contentPadding = PaddingValues(vertical = ZenSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxHeight(),
            ) {
                val pinned = tabs.filter { it.isPinned }
                val others = tabs.filterNot { it.isPinned }
                val stripTab: @Composable (Tab, Modifier) -> Unit = { tab, itemModifier ->
                    StripTab(
                        tab = tab,
                        group = tab.parentId?.takeUnless { tab.isPinned }?.let(groupsById::get),
                        selected = tab.id == currentTabId,
                        width = if (tab.isPinned) PINNED_TAB_WIDTH else tabWidth,
                        onSelect = { onSelectTab(tab.id) },
                        onClose = { if (tab.isPinned) onUnpinTab(tab.id) else onCloseTab(tab.id) },
                        modifier = itemModifier,
                    )
                }
                val itemMotion: LazyItemScope.() -> Modifier = {
                    Modifier.animateItem(fadeInSpec = motion.standard(), placementSpec = motion.standard(), fadeOutSpec = motion.exit())
                }
                items(pinned, key = { it.id }) { stripTab(it, itemMotion()) }
                if (hasDivider(tabs)) item(key = "pinned-divider") {
                    Box(Modifier.width(1.dp).height(20.dp).background(colors.outlineVariant))
                }
                items(others, key = { it.id }) { stripTab(it, itemMotion()) }
            }
        }
        IconButton(onClick = onNewTab) {
            Icon(Icons.Default.Add, contentDescription = if (tabs.any { it.isIncognito }) "New private tab" else "New tab")
        }
    }
}

@Composable
private fun StripTab(
    tab: Tab,
    group: TabFolder?,
    selected: Boolean,
    width: Dp,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(ZenRadius.s)
    val title = tab.title.ifBlank { "New tab" }
    Box(
        modifier
            .width(width)
            .height(TAB_HEIGHT)
            .clip(shape)
            .background(if (selected) ZenTheme.chrome.layerStrong else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onSelect)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                group?.let { stateDescription = "In group ${it.title}" }
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(start = ZenSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabAvatar(tab, selected = false, modifier = Modifier.size(ZenSize.iconSmall + 4.dp))
            Spacer(Modifier.width(ZenSpacing.s))
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (tab.isPinned) Icons.Filled.PushPin else Icons.Default.Close,
                    contentDescription = if (tab.isPinned) stringResource(R.string.unpin_named, title) else "Close $title",
                    modifier = Modifier.size(ZenSize.iconSmall),
                    tint = if (tab.isPinned) colors.onSurface else colors.onSurfaceVariant,
                )
            }
        }
        group?.let {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = ZenSpacing.s)
                    .height(3.dp)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(GroupColor.fromStored(it.color).fill),
            )
        }
    }
}
