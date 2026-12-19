/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.zen.browser.R
import app.zen.browser.onboarding.WelcomeChoices
import app.zen.browser.onboarding.WelcomeStep
import app.zen.browser.ui.main.SearchEngine
import app.zen.browser.ui.theme.AccentSwatches
import app.zen.browser.ui.theme.ThemeMode
import app.zen.browser.ui.theme.ZenAccent
import app.zen.browser.ui.theme.ZenRadius
import app.zen.browser.ui.theme.ZenSpacing
import app.zen.browser.ui.theme.ZenTheme

/** Steps after the first appear after the entrance has long finished, so their actions need no reveal delay. */
internal const val WelcomeStepActionsStart = -2_000

private data class WelcomeTip(val icon: ImageVector, val title: Int, val body: Int)

// Each tip names something that exists in this build; see the evidence list in the PR description.
private val WelcomeTips = listOf(
    WelcomeTip(Icons.Outlined.SwipeUp, R.string.onboarding_tip_swipe_title, R.string.onboarding_tip_swipe_body),
    WelcomeTip(Icons.Outlined.Tab, R.string.onboarding_tip_groups_title, R.string.onboarding_tip_groups_body),
    WelcomeTip(Icons.Outlined.VisibilityOff, R.string.onboarding_tip_private_title, R.string.onboarding_tip_private_body),
    WelcomeTip(Icons.AutoMirrored.Outlined.MenuBook, R.string.onboarding_tip_reader_title, R.string.onboarding_tip_reader_body),
    WelcomeTip(Icons.Outlined.Shield, R.string.onboarding_tip_ublock_title, R.string.onboarding_tip_ublock_body),
    WelcomeTip(Icons.Outlined.Settings, R.string.onboarding_tip_settings_title, R.string.onboarding_tip_settings_body),
)

@Composable
private fun Modifier.welcomeTile(): Modifier {
    val chrome = ZenTheme.chrome
    val shape = RoundedCornerShape(ZenRadius.xl)
    return this.fillMaxWidth().clip(shape).background(chrome.tile).border(1.dp, chrome.cardEdge, shape)
}

@Composable
private fun StepHeading(text: String) {
    Text(
        text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
    )
}

/** Step 2: theme, accent and search engine, each written to its preference as soon as it is chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WelcomeCustomiseStep(
    choices: WelcomeChoices,
    enabled: Boolean,
    motion: WelcomeMotion,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (ZenAccent) -> Unit,
    onSearchEngine: (SearchEngine) -> Unit,
    onNext: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = colors.primaryContainer,
        selectedLabelColor = colors.onPrimaryContainer,
    )
    Column(verticalArrangement = Arrangement.spacedBy(ZenSpacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        StepHeading(stringResource(R.string.onboarding_customise_title))
        Text(
            stringResource(R.string.onboarding_customise_summary),
            style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Column(Modifier.welcomeTile().padding(ZenSpacing.l), verticalArrangement = Arrangement.spacedBy(ZenSpacing.s)) {
            ChoiceLabel(R.string.onboarding_theme_label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ZenSpacing.s)) {
                // System first: the sensible default for most people, though Zen itself defaults to dark.
                listOf(
                    ThemeMode.SYSTEM to R.string.onboarding_theme_system,
                    ThemeMode.LIGHT to R.string.onboarding_theme_light,
                    ThemeMode.DARK to R.string.onboarding_theme_dark,
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = choices.theme == mode, onClick = { onTheme(mode) }, enabled = enabled,
                        label = { Text(stringResource(label)) }, colors = chipColors,
                    )
                }
            }
            ChoiceLabel(R.string.onboarding_accent_label, Modifier.padding(top = ZenSpacing.s))
            AccentSwatches(choices.accent, onAccent, enabled = enabled)
            ChoiceLabel(R.string.onboarding_search_label, Modifier.padding(top = ZenSpacing.s))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ZenSpacing.s)) {
                SearchEngine.entries.filter { it != SearchEngine.CUSTOM }.forEach { engine ->
                    FilterChip(
                        selected = choices.searchEngine == engine, onClick = { onSearchEngine(engine) }, enabled = enabled,
                        label = { Text(engine.label) }, colors = chipColors,
                    )
                }
            }
        }
        WelcomePrimaryAction(stringResource(R.string.onboarding_next), enabled, WelcomeStepActionsStart, motion, onNext)
    }
}

@Composable
private fun ChoiceLabel(label: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.semantics { heading() },
    )
}

/** Step 3: short cards for features that exist in this build. */
@Composable
internal fun WelcomeTipsStep(enabled: Boolean, motion: WelcomeMotion, onNext: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ZenSpacing.m), horizontalAlignment = Alignment.CenterHorizontally) {
        StepHeading(stringResource(R.string.onboarding_tips_title))
        WelcomeTips.forEach { tip ->
            Row(
                Modifier.welcomeTile().padding(ZenSpacing.l).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(ZenSpacing.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tip.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ZenSpacing.xxs)) {
                    Text(stringResource(tip.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(tip.body), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Box(Modifier.padding(top = ZenSpacing.s)) {
            WelcomePrimaryAction(stringResource(R.string.onboarding_next), enabled, WelcomeStepActionsStart, motion, onNext)
        }
    }
}

/** "Step x of y" as dots. One accessible node, announced politely when the step changes. */
@Composable
internal fun WelcomeStepDots(step: WelcomeStep, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.onboarding_step_of, step.number, WelcomeStep.COUNT)
    Row(
        modifier.height(24.dp).clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(ZenSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = MaterialTheme.colorScheme
        WelcomeStep.entries.forEach { dot ->
            val width = animateDpAsState(if (dot == step) 24.dp else 8.dp, ZenTheme.motion.standard(), label = "Welcome dot")
            Box(
                Modifier.size(width = width.value, height = 8.dp).clip(CircleShape)
                    .background(if (dot == step) colors.primary else colors.onSurface.copy(alpha = 0.25f)),
            )
        }
    }
}

/** Step 4: the rings return as the hero, so finishing here still flies them into the address bar. */
@Composable
internal fun WelcomeReadyStep(
    motion: WelcomeMotion,
    rings: WelcomeRingState,
    enabled: Boolean,
    onFinish: () -> Unit,
    onImport: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ZenSpacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        ZenRings(motion, false, enabled, rings)
        Column(
            Modifier.welcomeReveal(motion, WelcomeStepActionsStart, 600, 0.dp, 3),
            verticalArrangement = Arrangement.spacedBy(ZenSpacing.m),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.onboarding_ready_title), style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.onboarding_ready_description), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        Column(
            Modifier.welcomeTile().padding(ZenSpacing.l),
            verticalArrangement = Arrangement.spacedBy(ZenSpacing.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WelcomePrimaryAction(stringResource(R.string.onboarding_start_browsing), enabled, WelcomeStepActionsStart, motion, onFinish)
            WelcomeSecondaryAction(stringResource(R.string.onboarding_import_firefox), enabled, WelcomeStepActionsStart, motion, onImport)
        }
    }
}
