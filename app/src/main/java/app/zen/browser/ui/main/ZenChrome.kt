/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

@file:OptIn(ExperimentalMaterial3Api::class)

package app.zen.browser.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.stringResource
import app.zen.browser.R
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.MenuBook
import app.zen.browser.gecko.isHttpPage
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.zen.browser.model.Tab
import app.zen.browser.gecko.ExtensionBrowserAction
import app.zen.browser.ui.theme.AddressTextStyle
import app.zen.browser.ui.theme.ZenRadius
import app.zen.browser.ui.theme.LocalZenChrome
import app.zen.browser.ui.theme.ZenPrivateChrome
import app.zen.browser.ui.theme.ZenPrivateColorScheme
import app.zen.browser.ui.theme.ZenSize
import app.zen.browser.ui.theme.ZenSpacing
import app.zen.browser.ui.theme.ZenTheme
import kotlinx.coroutines.delay
import kotlin.math.sign

/** Softly squared, like the URL bar on Zen desktop, rather than a full pill. */
internal val AddressRadius = 14.dp

/** The tap that focuses the address field moves the caret just after focus lands and would undo select-all. */
private const val SELECT_ALL_GRACE_MS = 250L

/** Private chrome must not save UI state (including lazy-layout tab ids) into Android's instance-state bundle. */
@Composable
fun BrowserModeTheme(isPrivate: Boolean, content: @Composable () -> Unit) {
    val registry = LocalSaveableStateRegistry.current
    CompositionLocalProvider(
        LocalSaveableStateRegistry provides if (isPrivate) null else registry,
        LocalContentColor provides if (isPrivate) ZenPrivateColorScheme.onSurface else LocalContentColor.current,
        LocalZenChrome provides if (isPrivate) ZenPrivateChrome else LocalZenChrome.current,
    ) {
        MaterialTheme(colorScheme = if (isPrivate) ZenPrivateColorScheme else MaterialTheme.colorScheme, content = content)
    }
}

class ToolbarActions(
    val onNavigate: (String) -> Unit,
    val onBack: () -> Unit,
    val onForward: () -> Unit,
    val onReload: () -> Unit,
    val onStop: () -> Unit,
    val onShowTabs: () -> Unit,
    val onNewTab: () -> Unit,
    val onNewPrivateTab: () -> Unit,
    val onHistory: () -> Unit,
    val onSiteInfo: () -> Unit,
    val onShare: () -> Unit,
    val onCopyLink: () -> Unit,
    val onToggleDesktop: () -> Unit,
    val onSettings: () -> Unit,
    val onFind: () -> Unit,
    val onToggleBookmark: () -> Unit,
    val onTogglePin: () -> Unit = {},
    val onBookmarks: () -> Unit,
    val onAddToHomeScreen: () -> Unit,
    val onPrivatePasscode: (String) -> Boolean = { false },
    val onDownloads: () -> Unit = {},
    val onMenuVisibilityChange: (Boolean) -> Unit = {},
    val onUblock: () -> Unit = {},
    val onTranslate: () -> Unit = {},
    val onReader: () -> Unit = {},
)

/**
 * The browser toolbar: history, the address field, the tab switcher and the menu. Sits at the bottom by default;
 * the progress line and the address hint always face the page.
 */
@Composable
fun BrowserToolbar(
    tab: Tab?,
    runtime: TabRuntime,
    hasSession: Boolean,
    tabCount: Int,
    engine: SearchEngine,
    customTemplate: String,
    position: ToolbarPosition,
    showTabsButton: Boolean,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    actions: ToolbarActions,
    suggest: suspend (String) -> AddressSuggestionResult,
    onSwitchTab: (String) -> Unit,
    isBookmarked: Boolean = false,
    privateHidden: Boolean = false,
    ublockAction: ExtensionBrowserAction? = null,
    translationsSupported: Boolean = false,
    /** Tabs in swipe order (see [swipeEntries]); the toolbar swipe is off while fewer than two are listed. */
    swipeTabs: List<SwipeEntry> = emptyList(),
    /** Read lazily: false when the setting is off, the tab strip shows or the toolbar is hidden. */
    swipeActive: () -> Boolean = { false },
    swipeHint: Boolean = false,
    onSwipeHintDismiss: (turnOff: Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val motion = ZenTheme.motion
    val pageUrl = tab?.url?.takeUnless { it == NEW_TAB_URL }.orEmpty()
    var address by remember(tab?.id) { mutableStateOf(TextFieldValue(pageUrl)) }
    var typedText by remember(tab?.id) { mutableStateOf(pageUrl) }
    var deleting by remember(tab?.id) { mutableStateOf(false) }
    var suggestions by remember(tab?.id) { mutableStateOf(AddressSuggestionResult()) }
    var focused by remember { mutableStateOf(false) }
    var selectAllPending by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Swipe the row to switch tab. The state is per tab, so a switch lands with the pill already at rest.
    val swipe = remember(tab?.id) { TabSwipeState() }
    val swipeIndex = swipeTabs.indexOfFirst { it.id == tab?.id }
    val swipeOn = swipeTabs.size >= 2 && swipeIndex >= 0 && !focused && swipeActive()
    val swipeRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val swipeInputs = rememberUpdatedState(TabSwipeInputs(swipeOn, swipeIndex, swipeTabs.size, swipeRtl))
    val density = LocalDensity.current.density
    var slotWidth by remember { mutableStateOf(0) }
    var chip by remember { mutableStateOf<SwipeChip?>(null) }
    val hintVisible = swipeHint && swipeOn
    val switchBy: (Int) -> Unit = { step ->
        swipeTabs.getOrNull(swipeIndex + step)?.let { next ->
            val at = swipeIndex + step
            chip = SwipeChip(
                TabSwipe.chipText(at, swipeTabs.size, next.groupName), next.group,
                TabSwipe.announcement(at, swipeTabs.size, next.host),
            )
            if (hintVisible) onSwipeHintDismiss(false)
            onSwitchTab(next.id)
        }
    }
    TabSwipeSettle(swipe, { slotWidth }, switchBy)
    TabSwipeNudge(swipe, hintVisible, direction = if ((swipeIndex < swipeTabs.size - 1) != swipeRtl) -1f else 1f)
    val swiping by remember(swipe) { derivedStateOf { swipe.offsetPx != 0f } }
    val swipeSide by remember(swipe) { derivedStateOf { sign(swipe.offsetPx) } }

    // Follow redirects and in-page navigation, but never overwrite what the user is typing.
    LaunchedEffect(pageUrl) { if (!focused) address = TextFieldValue(pageUrl) }
    LaunchedEffect(focused) {
        onFocusChange(focused)
        if (focused) {
            // A programmatic focus request alone can leave the editor focused with no IME.
            withFrameNanos { }
            keyboard?.show()
            selectAllPending = true
            address = address.copy(selection = TextRange(0, address.text.length))
            delay(SELECT_ALL_GRACE_MS)
            selectAllPending = false
        } else {
            selectAllPending = false
            address = TextFieldValue(pageUrl)
            typedText = pageUrl
        }
    }

    val intent = remember(address.text, engine, customTemplate) { classifyAddressInput(address.text, engine, customTemplate) }
    val shownEngine = (intent as? AddressIntent.Search)?.engine ?: engine
    val editing = focused && address.text.trim() != pageUrl
    LaunchedEffect(typedText, editing, tab?.id) {
        suggestions = AddressSuggestionResult()
        if (editing && typedText.isNotBlank()) {
            delay(100)
            suggestions = suggest(typedText)
        }
    }
    LaunchedEffect(suggestions, address.composition, address.selection, deleting) {
        if (editing && suggestions.query == typedText && address.text == typedText &&
            address.composition == null && address.selection.collapsed) {
            inlineHostCompletion(typedText, suggestions.completionHost, deleting, address.selection.end)?.let { completed ->
                address = TextFieldValue(completed, TextRange(typedText.length, completed.length))
            }
        }
    }
    // Keep the last meaningful intent so the hint's exit animation doesn't flash empty text.
    var lastIntent by remember { mutableStateOf<AddressIntent>(AddressIntent.Empty) }
    if (intent !is AddressIntent.Empty) lastIntent = intent

    val submit = {
        // Match what was typed even if inline host completion has selected a suggested suffix.
        if (actions.onPrivatePasscode(typedText)) {
            address = TextFieldValue()
            typedText = ""
            suggestions = AddressSuggestionResult()
            lastIntent = AddressIntent.Empty
            keyboard?.hide()
            focusManager.clearFocus()
        } else resolveAddressInput(address.text, engine, customTemplate)?.let { target ->
            keyboard?.hide()
            focusManager.clearFocus()
            actions.onNavigate(target)
        }
    }

    val pageSide: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = editing && intent !is AddressIntent.Empty,
            enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
            exit = shrinkVertically(motion.exit()) + fadeOut(motion.exit()),
        ) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column {
                    AddressHint(lastIntent, top = position == ToolbarPosition.BOTTOM)
                    AddressSuggestionRows(suggestions.rows) { row ->
                        keyboard?.hide()
                        focusManager.clearFocus()
                        if (row.tabId != null) onSwitchTab(row.tabId) else actions.onNavigate(row.url)
                    }
                }
            }
        }
    }

    Surface(modifier = modifier.fillMaxWidth(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column {
            if (position == ToolbarPosition.BOTTOM) pageSide()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ZenSize.toolbar)
                    .tabSwipeGesture(swipe, swipeInputs, LocalHapticFeedback.current)
                    .padding(horizontal = ZenSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwipeChipPopup(chip, pageAbove = position == ToolbarPosition.BOTTOM, onGone = { chip = null })
                SwipeHintPopup(hintVisible, pageAbove = position == ToolbarPosition.BOTTOM, onDismiss = onSwipeHintDismiss)
                AnimatedVisibility(
                    visible = !focused && runtime.canGoBack,
                    enter = expandHorizontally(motion.standard()) + fadeIn(motion.standard()),
                    exit = shrinkHorizontally(motion.exit()) + fadeOut(motion.exit()),
                ) {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                AnimatedVisibility(
                    visible = !focused && runtime.canGoForward,
                    enter = expandHorizontally(motion.standard()) + fadeIn(motion.standard()),
                    exit = shrinkHorizontally(motion.exit()) + fadeOut(motion.exit()),
                ) {
                    IconButton(onClick = actions.onForward) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                    }
                }
                BasicTextField(
                    value = address,
                    onValueChange = { new ->
                        val selectionOnly = new.text == address.text
                        if (!selectionOnly) {
                            selectAllPending = false
                            deleting = addressEditIsDeletion(address.text.length,
                                kotlin.math.abs(address.selection.end - address.selection.start), new.text.length)
                            typedText = new.text
                        }
                        address = if (selectAllPending && selectionOnly) new.copy(selection = TextRange(0, new.text.length)) else new
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = ZenSpacing.xs)
                        .semantics {
                            // TalkBack path to the same switch; an action is left out where there is no such tab.
                            if (swipeOn) {
                                customActions = buildList {
                                    if (swipeIndex > 0) add(CustomAccessibilityAction("Previous tab") { switchBy(-1); true })
                                    if (swipeIndex < swipeTabs.size - 1) add(CustomAccessibilityAction("Next tab") { switchBy(1); true })
                                }
                            }
                        }
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused },
                    singleLine = true,
                    textStyle = AddressTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .onSizeChanged { slotWidth = it.width }
                                .then(if (swiping) Modifier.slotEdgeFade(TabSwipe.EDGE_FADE_DP * density) else Modifier),
                        ) {
                            if (swiping) {
                                swipeTabs.getOrNull(swipeIndex + TabSwipe.step(swipeSide, swipeRtl))?.let { next ->
                                    NeighbourPill(
                                        host = next.host,
                                        armed = swipe.armed,
                                        modifier = Modifier.graphicsLayer {
                                            translationX = swipe.offsetPx - swipeSide * (slotWidth + TabSwipe.NEIGHBOUR_GAP_DP * density)
                                            alpha = TabSwipe.neighbourAlpha(TabSwipe.fadeProgress(swipe.offsetPx / density))
                                        },
                                    )
                                }
                            }
                            AddressPill(
                                isPrivate = tab?.isIncognito == true,
                                pageUrl = pageUrl,
                                text = address.text,
                                focused = focused,
                                placeholder = "Search ${shownEngine.label} or enter address",
                                runtime = runtime,
                                onClear = { address = TextFieldValue(); typedText = ""; deleting = true },
                                onReload = actions.onReload,
                                onStop = actions.onStop,
                                onSiteInfo = actions.onSiteInfo,
                                innerTextField = inner,
                                swiping = swiping,
                                modifier = Modifier.graphicsLayer {
                                    translationX = swipe.offsetPx
                                    alpha = TabSwipe.currentAlpha(TabSwipe.fadeProgress(swipe.offsetPx / density))
                                },
                            )
                        }
                    },
                )
                AnimatedVisibility(
                    visible = !focused,
                    enter = expandHorizontally(motion.standard()) + fadeIn(motion.standard()),
                    exit = shrinkHorizontally(motion.exit()) + fadeOut(motion.exit()),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showTabsButton) {
                            ZenRingButton(
                                count = tabCount,
                                isPrivate = tab?.isIncognito == true,
                                progress = runtime.progress,
                                onClick = actions.onShowTabs,
                            )
                        }
                        ToolbarMenu(hasPage = pageUrl.isNotEmpty(), hasSession = hasSession, runtime = runtime,
                            isPrivate = tab?.isIncognito == true, isBookmarked = isBookmarked,
                            isPinned = tab?.isPinned == true,
                            canRead = runtime.readerable || runtime.readerView,
                            canTranslate = translationsSupported && isHttpPage(pageUrl) && !runtime.readerView,
                            privateHidden = privateHidden, ublockAction = ublockAction, actions = actions)
                    }
                }
            }
            if (position == ToolbarPosition.TOP) pageSide()
        }
    }
}

@Composable
private fun AddressPill(
    isPrivate: Boolean,
    pageUrl: String,
    text: String,
    focused: Boolean,
    placeholder: String,
    runtime: TabRuntime,
    onClear: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onSiteInfo: () -> Unit,
    innerTextField: @Composable () -> Unit,
    /** True while the pill is being swiped: the lock and reload icons hide so only the host moves. */
    swiping: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val idle = !focused && (text == pageUrl || text.isEmpty())
    val showingPage = pageUrl.isNotEmpty() && idle
    val indicator = siteIndicator(pageUrl, runtime)

    Surface(
        modifier = modifier.fillMaxWidth().height(ZenSize.addressBar),
        shape = RoundedCornerShape(AddressRadius),
        color = if (focused) ZenTheme.chrome.layerStrong else ZenTheme.chrome.layer,
        contentColor = colors.onSurface,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isPrivate) {
                Icon(
                    Icons.Outlined.VisibilityOff,
                    contentDescription = "Private tab",
                    tint = colors.primary,
                    modifier = Modifier.padding(start = ZenSpacing.m).size(ZenSize.iconSmall),
                )
            }
            if (showingPage) {
                IconButton(onClick = onSiteInfo, enabled = !swiping, modifier = Modifier.size(ZenSize.addressBar).alpha(if (swiping) 0f else 1f)) {
                    Icon(
                        indicator.icon,
                        contentDescription = "${indicator.label}. Site information",
                        tint = indicator.tint(),
                        modifier = Modifier.size(ZenSize.iconSmall),
                    )
                }
            } else {
                Box(Modifier.size(ZenSize.addressBar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(ZenSize.iconSmall))
                }
            }
            if (showingPage && runtime.readerView) {
                Icon(Icons.Outlined.MenuBook, contentDescription = "Reader view",
                    tint = colors.primary, modifier = Modifier.padding(end = ZenSpacing.xs).size(18.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                // The editor always holds the full URL; while idle only the host is drawn over it.
                Box(Modifier.alpha(if (idle) 0f else 1f)) { innerTextField() }
                if (idle || text.isEmpty()) {
                    val host = if (showingPage) displayHost(pageUrl) else ""
                    Text(
                        text = host.ifEmpty { placeholder },
                        color = if (host.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                        style = AddressTextStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when {
                focused && text.isNotEmpty() -> IconButton(onClick = onClear, modifier = Modifier.size(ZenSize.addressBar)) {
                    Icon(Icons.Default.Close, contentDescription = "Clear address")
                }
                !focused && pageUrl.isNotEmpty() -> IconButton(
                    onClick = if (runtime.isLoading) onStop else onReload,
                    enabled = !swiping,
                    modifier = Modifier.size(ZenSize.addressBar).alpha(if (swiping) 0f else 1f),
                ) {
                    Icon(
                        if (runtime.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                        contentDescription = if (runtime.isLoading) "Stop loading" else "Reload",
                        modifier = Modifier.size(20.dp),
                    )
                }
                else -> Spacer(Modifier.size(ZenSpacing.m))
            }
        }
    }
}

private data class SiteIndicator(val icon: ImageVector, val label: String, val kind: Kind) {
    enum class Kind { SECURE, NEUTRAL, WARNING }

    @Composable
    fun tint(): Color = when (kind) {
        Kind.SECURE -> MaterialTheme.colorScheme.primary
        Kind.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        Kind.WARNING -> MaterialTheme.colorScheme.error
    }
}

private fun siteIndicator(pageUrl: String, runtime: TabRuntime): SiteIndicator {
    val security = runtime.security
    return when {
        runtime.failed -> SiteIndicator(Icons.Default.Warning, "Page failed to load", SiteIndicator.Kind.WARNING)
        security != null && security.isSecure && security.mixedContent ->
            SiteIndicator(Icons.Default.LockOpen, "Partly secure connection", SiteIndicator.Kind.NEUTRAL)
        security?.isSecure == true || (security == null && isSecureUrl(pageUrl)) ->
            SiteIndicator(Icons.Default.Lock, "Secure connection", SiteIndicator.Kind.SECURE)
        pageUrl.startsWith("http:", ignoreCase = true) ->
            SiteIndicator(Icons.Outlined.Info, "Connection not secure", SiteIndicator.Kind.WARNING)
        else -> SiteIndicator(Icons.Outlined.Info, "Page information", SiteIndicator.Kind.NEUTRAL)
    }
}

@Composable
private fun ToolbarMenu(
    hasPage: Boolean,
    hasSession: Boolean,
    runtime: TabRuntime,
    isPrivate: Boolean,
    isBookmarked: Boolean,
    isPinned: Boolean,
    privateHidden: Boolean,
    ublockAction: ExtensionBrowserAction?,
    canTranslate: Boolean,
    canRead: Boolean,
    actions: ToolbarActions,
) {
    var expanded by remember { mutableStateOf(false) }
    DisposableEffect(expanded) {
        actions.onMenuVisibilityChange(expanded)
        onDispose { actions.onMenuVisibilityChange(false) }
    }
    val run = { action: () -> Unit ->
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
        }
        if (expanded) ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = ZenSpacing.l)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = ZenSpacing.s)) {
                MenuPageAction("Forward", Icons.AutoMirrored.Filled.ArrowForward,
                    hasPage && runtime.canGoForward) { run(actions.onForward) }
                MenuPageAction("Bookmark", if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                    hasPage) { run(actions.onToggleBookmark) }
                MenuPageAction("Share", Icons.Outlined.Share, hasPage) { run(actions.onShare) }
                MenuPageAction("Find in page", Icons.Default.Search,
                    hasPage && hasSession && !runtime.crashed) { run(actions.onFind) }
            }
            HorizontalDivider(Modifier.padding(vertical = ZenSpacing.s))
            DropdownMenuItem(
                text = { Text("New tab") },
                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                onClick = { run(actions.onNewTab) },
            )
            if (!privateHidden) DropdownMenuItem(
                text = { Text("New private tab") },
                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                onClick = { run(actions.onNewPrivateTab) },
            )
            if (canPinTab(isPrivate, hasPage)) DropdownMenuItem(
                text = { Text(stringResource(if (isPinned) R.string.unpin_tab else R.string.pin_tab)) },
                leadingIcon = { Icon(if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
                onClick = { run(actions.onTogglePin) },
            )
            DropdownMenuItem(
                text = { Text("Bookmarks") },
                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) },
                onClick = { run(actions.onBookmarks) },
            )
            DropdownMenuItem(
                text = { Text("History") },
                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                onClick = { run(actions.onHistory) },
            )
            DropdownMenuItem(
                text = { Text("Downloads") },
                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                onClick = { run(actions.onDownloads) },
            )
                if (!isPrivate) DropdownMenuItem(
                    text = { Text("Add to home screen") },
                    enabled = hasPage,
                    leadingIcon = { Icon(Icons.Outlined.AddToHomeScreen, contentDescription = null) },
                    onClick = { run(actions.onAddToHomeScreen) },
                )
                DropdownMenuItem(
                    text = { Text("Copy link") },
                    enabled = hasPage,
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = { run(actions.onCopyLink) },
                )
                DropdownMenuItem(
                    text = { Text("Desktop site") },
                    leadingIcon = { Icon(Icons.Outlined.DesktopWindows, contentDescription = null) },
                    trailingIcon = { Switch(checked = runtime.desktopMode, onCheckedChange = null, enabled = hasPage && hasSession) },
                    enabled = hasPage && hasSession,
                    onClick = { run(actions.onToggleDesktop) },
                )
            if (canRead) DropdownMenuItem(
                text = { Text(if (runtime.readerView) "Close reader view" else "Reader view") },
                leadingIcon = { Icon(Icons.Outlined.MenuBook, contentDescription = null) },
                enabled = hasSession && !runtime.crashed,
                onClick = { run(actions.onReader) },
            )
            if (canTranslate) DropdownMenuItem(
                text = { Text("Translate page…") },
                leadingIcon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
                enabled = hasSession && !runtime.crashed,
                onClick = { run(actions.onTranslate) },
            )
            ublockAction?.let { action ->
                DropdownMenuItem(
                    text = { Text(action.title) },
                    leadingIcon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
                    trailingIcon = { if (action.badgeText.isNotBlank()) Text(action.badgeText) },
                    enabled = hasSession && !runtime.crashed && action.enabled,
                    onClick = { run(actions.onUblock) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Settings") },
                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                onClick = { run(actions.onSettings) },
            )
        }
        }
    }
}

@Composable
private fun RowScope.MenuPageAction(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Column(
        Modifier.weight(1f).heightIn(min = ZenSize.touchTarget)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = ZenSpacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun AddressHint(intent: AddressIntent, top: Boolean) {
    val colors = MaterialTheme.colorScheme
    val isSearch = intent is AddressIntent.Search
    val container by animateColorAsState(
        if (isSearch) colors.primaryContainer else colors.tertiaryContainer,
        ZenTheme.motion.fast(), label = "hintBg",
    )
    val content = if (isSearch) colors.onPrimaryContainer else colors.onTertiaryContainer
    val text = when (intent) {
        is AddressIntent.Search -> buildString {
            append("Search ${intent.engine.label} for “${intent.query}”")
            if (intent.fellBack) append(" (custom engine invalid, using DuckDuckGo)")
        }
        is AddressIntent.Navigate -> "Go to ${intent.url}"
        AddressIntent.Empty -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ZenSpacing.m, end = ZenSpacing.m,
                top = if (top) ZenSpacing.s else 0.dp, bottom = if (top) 0.dp else ZenSpacing.s,
            )
            .clip(RoundedCornerShape(ZenRadius.m))
            .background(container)
            .padding(horizontal = ZenSpacing.m, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isSearch) Icons.Default.Search else Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(ZenSize.iconSmall),
        )
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What the engine knows about the page's connection and blocked trackers, in plain words. */
@Composable
fun SiteInfoSheet(
    url: String,
    runtime: TabRuntime,
    protectionLabel: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val security = runtime.security
    val insecure = "Connection isn't secure" to
        "This page wasn't loaded over HTTPS. People on the same network could see or change what you send and receive."
    val (title, body) = when {
        security == null && isSecureUrl(url) -> "Secure connection" to "This page was loaded over HTTPS."
        security == null -> insecure
        security.isException -> "Security exception" to "You chose to trust this site's certificate even though it couldn't be verified."
        security.isSecure && security.mixedContent -> "Partly secure" to "The page is encrypted, but some of its content was loaded without encryption."
        security.isSecure -> "Secure connection" to "Verified by ${security.issuer ?: "a trusted certificate authority"}."
        else -> insecure
    }
    val secureIcon = security?.isSecure == true || (security == null && isSecureUrl(url))
    val trackers = when (runtime.trackersBlocked) {
        0 -> "No trackers blocked on this page so far."
        1 -> "1 tracker blocked on this page."
        else -> "${runtime.trackersBlocked} trackers blocked on this page."
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = ZenSpacing.xl)) {
            Text(
                displayHost(url),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(ZenSpacing.s))
            InfoRow(if (secureIcon) Icons.Default.Lock else Icons.Outlined.Info, title, body)
            InfoRow(Icons.Outlined.Shield, "Tracking protection: $protectionLabel", trackers)
            TextButton(onClick = onOpenSettings) { Text("Privacy and security settings") }
            Spacer(Modifier.height(ZenSpacing.l))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = ZenSpacing.m)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(ZenSpacing.l))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(ZenSpacing.xxs))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
