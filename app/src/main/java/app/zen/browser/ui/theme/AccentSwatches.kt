/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.zen.browser.R

/** One round colour sample per [ZenAccent]; shared by the welcome tour and Settings > Appearance. */
@Composable
fun AccentSwatches(
    selected: ZenAccent,
    onSelect: (ZenAccent) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
        ZenAccent.entries.forEach { accent ->
            val isSelected = accent == selected
            // selectable() already announces the selected state, so the description is only the name.
            val description = stringResource(R.string.accent_swatch_description, stringResource(accent.labelRes))
            // The 48dp box is the touch target; the coloured disc inside it is smaller.
            Box(
                Modifier.size(ZenSize.touchTarget)
                    .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(accent) })
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                val fill = accent.colors(dark)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(fill.primary).then(
                        if (isSelected) Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground), CircleShape)
                        else Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) Icon(
                        Icons.Filled.Check, contentDescription = null, tint = fill.onPrimary,
                        modifier = Modifier.size(ZenSize.iconSmall),
                    )
                }
            }
        }
    }
}
