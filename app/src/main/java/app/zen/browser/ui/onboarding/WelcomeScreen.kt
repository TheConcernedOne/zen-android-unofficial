/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.onboarding

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zen.browser.R
import app.zen.browser.onboarding.OnboardingError
import app.zen.browser.onboarding.OnboardingState
import app.zen.browser.onboarding.OnboardingUiState
import app.zen.browser.onboarding.OnboardingViewModel
import app.zen.browser.onboarding.WelcomeStep
import app.zen.browser.ui.main.LocalZenMarkAnchor
import app.zen.browser.ui.settings.ImportFirefoxActivity
import app.zen.browser.ui.theme.ZenRadius
import app.zen.browser.ui.theme.ZenSpacing
import app.zen.browser.ui.theme.ZenTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Composed after BrowserScreen, so its back handler takes precedence over browser navigation. */
@Composable
fun WelcomeScreen(viewModel: OnboardingViewModel) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val chrome = ZenTheme.chrome
    // While the decision loads, cover the browser with the welcome ground so its new-tab page never
    // flashes first. It starts opaque (no enter) and fades out if the browser turns out to be wanted.
    AnimatedVisibility(
        visible = ui.onboarding == null,
        enter = EnterTransition.None,
        exit = fadeOut(tween(220)),
    ) {
        Box(Modifier.fillMaxSize().drawWithCache {
            val ground = chrome.groundBrush(size.height)
            onDrawBehind { drawRect(ground) }
        })
    }
    val onboarding = ui.onboarding ?: return
    if (onboarding == OnboardingState.NONE) return

    val picker = rememberLauncherForActivityResult(ZenMarkerOpenDocument()) { uri ->
        uri?.let(viewModel::picked)
    }
    val returning = onboarding as? OnboardingState.WELCOME_BACK
    val title = stringResource(if (returning == null) R.string.onboarding_welcome else R.string.onboarding_welcome_back)
    val reduced = ZenTheme.motion.reduced
    // A successful picker result assembles a fresh scene and replays the recognition beat.
    key(onboarding, reduced) {
        WelcomeScene(viewModel, ui, returning, title, reduced) {
            picker.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
        }
    }
}

@Composable
private fun WelcomeScene(
    viewModel: OnboardingViewModel,
    ui: OnboardingUiState,
    returning: OnboardingState.WELCOME_BACK?,
    title: String,
    reduced: Boolean,
    openPicker: () -> Unit,
) {
    val motion = rememberWelcomeMotion(reduced)
    val rings = remember { WelcomeRingState() }
    val anchor = LocalZenMarkAnchor.current
    val screenDensity = LocalDensity.current
    val chrome = ZenTheme.chrome
    val motionTokens = ZenTheme.motion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    // Returning users only ever see the first step. A saved ordinal survives rotation and process death.
    var stepOrdinal by rememberSaveable { mutableIntStateOf(0) }
    val step = if (returning != null) WelcomeStep.MEET else WelcomeStep.fromOrdinal(stepOrdinal)
    var exiting by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var exitJob by remember { mutableStateOf<Job?>(null) }
    var lastError by remember { mutableStateOf(ui.error) }
    val enabled = !ui.busy && !exiting && !submitted
    val words = remember(title) { title.split(' ').filter { it.isNotEmpty() } }
    val accentIndex = if (returning != null) words.lastIndex else words.indexOfFirst { it == "Zen" }
    val lastWordStart = words.indices.maxOfOrNull {
        welcomeWordStart(it, it == accentIndex && words[it] == "Zen")
    } ?: 700
    val descriptionStart = lastWordStart + 140
    val actionsStart = descriptionStart + 290

    DisposableEffect(anchor, motion) {
        onDispose {
            anchor?.handoff = false
            motion.flight = null
            motion.flightComplete = false
        }
    }
    LaunchedEffect(ui.error) { ui.error?.let { lastError = it } }
    // finish() can fail after the visual exit. Restore the same scene so the error and retry stay usable.
    LaunchedEffect(ui.busy, ui.error, submitted) {
        val current = viewModel.uiState.value
        if (!current.busy && current.error == OnboardingError.SAVE_FAILED && submitted) {
            motion.exit.snapTo(0f)
            Snapshot.withMutableSnapshot {
                anchor?.handoff = false
                motion.flight = null
                motion.flightComplete = false
            }
            submitted = false
            exiting = false
        }
    }
    BackHandler {
        val previous = step.previous()
        if (previous != null && !submitted && !exiting) {
            stepOrdinal = previous.ordinal
        } else if (!submitted) {
            if (!ui.busy) {
                exitJob?.cancel()
                submitted = true
                exiting = true
            }
            viewModel.finish()
        }
    }
    val finish: () -> Unit = {
        if (enabled && !exiting && !submitted && !viewModel.uiState.value.busy) {
            exiting = true
            runCatching {
                haptics.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30) HapticFeedbackType.Confirm else HapticFeedbackType.LongPress,
                )
            }.onFailure { runCatching { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
            if (reduced) {
                submitted = true
                viewModel.finish()
            } else {
                val target = anchor?.bounds?.takeUnless { it.isEmpty }
                val flight = target?.let { rings.captureFlight(motion, it, screenDensity.density, returning != null) }
                if (flight != null) Snapshot.withMutableSnapshot {
                    motion.flight = flight
                    anchor?.handoff = true
                }
                exitJob = scope.launch {
                    try {
                        motion.exit.animateTo(1f, tween(
                            if (flight == null) 520 else WelcomeFlightDuration, easing = LinearEasing,
                        ))
                    } finally {
                        // Release ownership atomically, including when Back cancels an in-flight exit.
                        if (flight != null) Snapshot.withMutableSnapshot {
                            motion.flightComplete = true
                            anchor?.handoff = false
                        }
                    }
                    if (!submitted) {
                        submitted = true
                        viewModel.finish()
                    }
                }
            }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }
    val goNext: () -> Unit = {
        if (enabled) step.next()?.let {
            viewModel.clearError()
            stepOrdinal = it.ordinal
        }
    }
    Surface(
        modifier = Modifier.fillMaxSize().semantics {
            paneTitle = title
            isTraversalGroup = true
        },
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize()) {
            // The flying mark is a sibling of this fading scene, outside its scroll clipping.
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = motion.surfaceAlpha()
            }.drawWithCache {
                val ground = chrome.groundBrush(size.height)
                onDrawBehind { drawRect(ground) }
            }) {
                WelcomeAurora(motion, Modifier.fillMaxSize().graphicsLayer {
                    translationX = motion.cameraX() * density
                    translationY = motion.cameraY() * density
                })
                Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                            .verticalScroll(scroll).padding(ZenSpacing.xxl),
                        verticalArrangement = Arrangement.spacedBy(ZenSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AnimatedContent(
                            targetState = step,
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                            transitionSpec = {
                                val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(motionTokens.standard()) { it / 6 * direction } + fadeIn(motionTokens.standard()))
                                    .togetherWith(
                                        slideOutHorizontally(motionTokens.exit()) { -it / 6 * direction } + fadeOut(motionTokens.exit()),
                                    ).using(SizeTransform(clip = false) { _, _ -> motionTokens.standard() })
                            },
                            label = "Welcome step",
                        ) { shown ->
                            when (shown) {
                                WelcomeStep.MEET -> Column(
                                    verticalArrangement = Arrangement.spacedBy(ZenSpacing.xl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    ZenRings(motion, returning != null, enabled, rings)
                                    WelcomeTitle(title, words, accentIndex, motion)
                                    Text(
                                        text = if (returning == null) stringResource(R.string.onboarding_description)
                                        else stringResource(R.string.onboarding_first_used,
                                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(returning.marker.firstUsedAt))),
                                        style = MaterialTheme.typography.bodyLarge,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.welcomeReveal(motion, descriptionStart, 550, 12.dp, 3),
                                    )
                                    Column(
                                        Modifier.fillMaxWidth().drawWithCache {
                                            val radius = CornerRadius(ZenRadius.xl.toPx())
                                            val edge = Stroke(1.dp.toPx())
                                            onDrawBehind {
                                                val opacity = motion.enter(actionsStart, 600, WelcomeOutQuint) * (1f - motion.leave(2))
                                                drawRoundRect(chrome.tile, cornerRadius = radius, alpha = opacity)
                                                drawRoundRect(chrome.cardEdge, cornerRadius = radius, alpha = opacity, style = edge)
                                            }
                                        }.padding(ZenSpacing.l),
                                        verticalArrangement = Arrangement.spacedBy(ZenSpacing.s),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        // First run goes on to the tour; a returning user finishes straight away.
                                        WelcomePrimaryAction(
                                            stringResource(if (returning == null) R.string.onboarding_get_started else R.string.onboarding_continue),
                                            enabled, actionsStart, motion, if (returning == null) goNext else finish,
                                        )
                                        if (returning == null) {
                                            WelcomeSecondaryAction(stringResource(R.string.onboarding_used_before),
                                                enabled, actionsStart + 120, motion, openPicker)
                                            Text(
                                                stringResource(R.string.onboarding_marker_note),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.welcomeReveal(motion, actionsStart + 220, 520, 10.dp, 0),
                                            )
                                        }
                                    }
                                }
                                WelcomeStep.CUSTOMISE -> WelcomeCustomiseStep(
                                    choices, enabled, motion,
                                    onTheme = viewModel::setTheme,
                                    onAccent = viewModel::setAccent,
                                    onSearchEngine = viewModel::setSearchEngine,
                                    onNext = goNext,
                                )
                                WelcomeStep.TIPS -> WelcomeTipsStep(enabled, motion, goNext)
                                WelcomeStep.READY -> WelcomeReadyStep(
                                    motion, rings, enabled, finish,
                                    onImport = {
                                        runCatching { context.startActivity(Intent(context, ImportFirefoxActivity::class.java)) }
                                    },
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = ui.error != null,
                            enter = fadeIn(motionTokens.fast()) + expandVertically(motionTokens.standard()),
                            exit = fadeOut(motionTokens.fast()) + shrinkVertically(motionTokens.standard()),
                            modifier = Modifier.welcomeReveal(motion, descriptionStart, 550, 12.dp, 3),
                        ) {
                            Text(
                                stringResource(when (ui.error ?: lastError) {
                                    OnboardingError.INVALID_FILE -> R.string.onboarding_invalid_file
                                    else -> R.string.onboarding_save_failed
                                }),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (returning == null) {
                            Column(
                                Modifier.fillMaxWidth().welcomeReveal(motion, actionsStart + 300, 400, 6.dp, 0),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                WelcomeStepDots(step)
                                if (step == WelcomeStep.CUSTOMISE || step == WelcomeStep.TIPS) {
                                    TextButton(
                                        onClick = finish,
                                        enabled = enabled,
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text(stringResource(R.string.onboarding_skip)) }
                                }
                            }
                        }
                    }
                }
            }
            WelcomeFlyingRings(motion, Modifier.matchParentSize())
        }
    }
}

private class ZenMarkerOpenDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            putExtra(
                DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/Zen"),
            )
        }
}
