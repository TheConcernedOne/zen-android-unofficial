/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import app.zen.browser.model.Tab
import app.zen.browser.prefs.CloseInactiveTabs

/** Strictly older than the limit; the selected tab, every private tab and every pinned tab are always kept. */
internal fun inactiveTabIds(tabs: List<Tab>, selectedId: String?, setting: CloseInactiveTabs, now: Long): Set<String> {
    val age = setting.ageMillis ?: return emptySet()
    val cutoff = now - age
    return tabs.filter { !it.isIncognito && !it.isPinned && it.id != selectedId && it.lastAccessed < cutoff }
        .mapTo(LinkedHashSet()) { it.id }
}
