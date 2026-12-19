/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

@file:OptIn(ExperimentalMaterial3Api::class)

package app.zen.browser.ui.settings

import app.zen.browser.ui.main.MainActivity
import app.zen.browser.R
import app.zen.browser.ui.main.ExtensionPromptUi
import app.zen.browser.ui.history.HistoryActivity
import app.zen.browser.ui.bookmarks.BookmarksActivity
import app.zen.browser.gecko.UBLOCK_EXTENSION_ID
import app.zen.browser.ui.main.PageCardRadius
import app.zen.browser.ui.main.PageCardInset
import app.zen.browser.ui.main.zenGround
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.app.Activity
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Card
import app.zen.browser.gecko.storedPermissionName
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zen.browser.gecko.CookiePolicy
import app.zen.browser.gecko.EngineConfig
import app.zen.browser.gecko.TrackingProtection
import app.zen.browser.prefs.PrefKeys
import app.zen.browser.prefs.hashPasscode
import app.zen.browser.prefs.isValidPasscode
import app.zen.browser.prefs.passcodeMatches
import app.zen.browser.prefs.CloseInactiveTabs
import app.zen.browser.prefs.OpenLinksInApps
import app.zen.browser.ui.main.SearchEngine
import app.zen.browser.ui.main.ToolbarPosition
import app.zen.browser.ui.main.isValidCustomTemplate
import app.zen.browser.ui.theme.AccentSwatches
import app.zen.browser.ui.theme.ThemeMode
import app.zen.browser.ui.theme.ZenAccent
import app.zen.browser.ui.theme.ZenSize
import app.zen.browser.ui.theme.ZenSpacing
import app.zen.browser.ui.theme.ZenTheme
import androidx.compose.foundation.border
import dagger.hilt.android.AndroidEntryPoint
import app.zen.browser.prefs.PreferencesRepository
import javax.inject.Inject
import androidx.lifecycle.asFlow
import kotlin.math.roundToInt

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {

    companion object {
        /** Opens straight into one section, e.g. [SECTION_TABS] from the tab manager. */
        const val EXTRA_SECTION = "section"
        const val SECTION_TABS = "TABS"
        const val EXTRA_CLOSE_ALL_TABS = "close_all_normal_tabs"
    }

    private val viewModel: SettingsViewModel by viewModels()
    @Inject lateinit var preferences: PreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ZenTheme {
                ExtensionPromptUi(viewModel.extensionManager)
                val hideToolbar by remember { preferences.observe(PrefKeys.HIDE_TOOLBAR_WHILE_SCROLLING, true).asFlow() }
                    .collectAsStateWithLifecycle(initialValue = true)
                SettingsScreen(
                    viewModel = viewModel,
                    hideToolbarWhileScrolling = hideToolbar,
                    onClose = ::finish,
                    initialSection = intent.getStringExtra(EXTRA_SECTION),
                    onDeleteOpenTabs = {
                        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_CLOSE_ALL_TABS, true))
                        finish()
                    },
                )
            }
        }
    }
}

/** Top-level settings categories. Only features that exist in this build are listed. */
private enum class Section(val title: String, val summary: String, val icon: ImageVector) {
    GENERAL("General", "Search engine, default browser, app links", Icons.Outlined.Tune),
    TRANSLATIONS("Translation languages", "Downloaded on-device language models", Icons.Outlined.Tune),
    TABS("Tabs", "Grid or list, closing tabs", Icons.Outlined.Tab),
    APPEARANCE("Appearance", "Accent colour, toolbar position", Icons.Outlined.Palette),
    PRIVACY("Privacy and security", "Tracking protection, cookies, HTTPS-Only", Icons.Outlined.Security),
    PASSWORDS("Passwords", "Saved logins and exceptions", Icons.Outlined.Security),
    EXTENSIONS("Extensions", "Find and manage Firefox add-ons", Icons.Outlined.Extension),
    PERMISSIONS("Site settings", "Stored website permissions", Icons.Outlined.VerifiedUser),
    DATA("Browsing data", "Delete tabs, history and site data", Icons.Outlined.DeleteSweep),
    ACCESSIBILITY("Accessibility", "Text size, zoom, motion", Icons.Outlined.Accessibility),
    MISC("Miscellaneous", "Light colours", Icons.Outlined.MoreHoriz),
    ABOUT("About", "Version, engine and license", Icons.Outlined.Info),
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onClose: () -> Unit,
    initialSection: String? = null,
    onDeleteOpenTabs: () -> Unit,
    hideToolbarWhileScrolling: Boolean = true,
) {
    // Opened into a section from elsewhere (the tab manager's "Tab settings"): Back leaves Settings directly.
    val deepLinked = remember { Section.entries.firstOrNull { it.name == initialSection } }
    var section by rememberSaveable { mutableStateOf(deepLinked) }
    val snackbar = remember { SnackbarHostState() }
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val clearResult by viewModel.clearResult.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val release by viewModel.releaseUpdates.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    BackHandler(enabled = deleting || (section != null && deepLinked == null)) {
        if (!deleting) section = when (section) {
            Section.PASSWORDS, Section.PERMISSIONS -> Section.PRIVACY
            Section.TRANSLATIONS -> Section.GENERAL
            else -> null
        }
    }
    LaunchedEffect(clearResult) {
        clearResult?.let { result ->
            if (result.closeTabs && result.failed.isEmpty()) {
                viewModel.consumeClearResult()
                onDeleteOpenTabs()
            } else {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(result.message)
                viewModel.consumeClearResult()
            }
        }
    }

    Scaffold(
        modifier = Modifier.zenGround().nestedScroll(scrollBehavior.nestedScrollConnection),
        // Transparent so the Zen ground shows; the content colour must then be set, or text defaults to black.
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = { Text(section?.title ?: "Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (deepLinked != null || section == null) onClose()
                            else section = when (section) {
                                Section.PASSWORDS, Section.PERMISSIONS -> Section.PRIVACY
                                Section.TRANSLATIONS -> Section.GENERAL
                                else -> null
                            }
                        },
                        enabled = !deleting,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(start = PageCardInset, end = PageCardInset, bottom = PageCardInset)
                .clip(RoundedCornerShape(PageCardRadius))
                // The same hairline as the page card, so the card still reads against the dark ground.
                .border(1.dp, ZenTheme.chrome.cardEdge, RoundedCornerShape(PageCardRadius))
                .background(MaterialTheme.colorScheme.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val content = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            when (val current = section) {
                null -> LazyColumn(content, contentPadding = PaddingValues(vertical = ZenSpacing.s)) {
                    release?.let { available ->
                        item(key = "update") {
                            Card(Modifier.padding(ZenSpacing.m).fillMaxWidth()) {
                                NavRow(null, "Zen ${available.tag} is available", "Open release page") {
                                    openSettingsTab(context, available.url)
                                }
                            }
                        }
                    }
                    Section.entries.filter { it !in setOf(Section.PASSWORDS, Section.PERMISSIONS, Section.TRANSLATIONS) }.forEach { s ->
                        item(key = s.name) { NavRow(s.icon, s.title, s.summary) { section = s } }
                    }
                }
                Section.PASSWORDS -> PasswordSettings(viewModel, content)
                else -> Column(content.verticalScroll(rememberScrollState()).padding(bottom = ZenSpacing.xl)) {
                    when (current) {
                        Section.GENERAL -> GeneralSettings(viewModel, onLanguages = { section = Section.TRANSLATIONS })
                        Section.TRANSLATIONS -> TranslationSettings(viewModel)
                        Section.TABS -> TabsSettings(viewModel)
                        Section.APPEARANCE -> AppearanceSettings(viewModel, hideToolbarWhileScrolling)
                        Section.PRIVACY -> PrivacySettings(viewModel,
                            onPasswords = { section = Section.PASSWORDS },
                            onSiteSettings = { section = Section.PERMISSIONS })
                        Section.PASSWORDS -> Unit
                        Section.EXTENSIONS -> ExtensionsSettings(viewModel)
                        Section.PERMISSIONS -> PermissionsSettings(viewModel)
                        Section.DATA -> DataSettings(viewModel)
                        Section.ACCESSIBILITY -> AccessibilitySettings(viewModel)
                        Section.MISC -> MiscSettings(viewModel)
                        Section.ABOUT -> AboutSettings(viewModel)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------------------
// Sections
// -------------------------------------------------------------------------------------------------------------

@Composable
private fun GeneralSettings(viewModel: SettingsViewModel, onLanguages: () -> Unit) {
    val context = LocalContext.current
    val backgroundMedia by viewModel.playMediaInBackground.collectAsStateWithLifecycle()
    val enginePref by viewModel.searchEngine.collectAsStateWithLifecycle()
    val template by viewModel.searchCustomTemplate.collectAsStateWithLifecycle()
    val appLinks by viewModel.openLinksInApps.collectAsStateWithLifecycle()
    val translationsSupported by viewModel.translations.supported.collectAsStateWithLifecycle()
    val offerTranslation by viewModel.offerTranslation.collectAsStateWithLifecycle()
    val engine = SearchEngine.fromPref(enginePref)
    var picker by rememberSaveable { mutableStateOf(false) }

    NavRow(null, "Import from Firefox", "Passwords, bookmarks and browsing history") {
        context.startActivity(Intent(context, ImportFirefoxActivity::class.java))
    }
    NavRow(null, "Search engine", engine.label) { picker = true }
    NavRow(null, "Default browser app", "Choose Zen in Android's default apps settings") {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
    }
    SwitchRow(
        title = "Play media in background",
        summary = "Keep audio playing when you switch tabs or leave Zen.",
        checked = backgroundMedia,
        onChange = { viewModel.set(PrefKeys.PLAY_MEDIA_IN_BACKGROUND, it) },
    )
    if (translationsSupported) {
        SwitchRow(
            title = "Offer to translate pages",
            summary = "Suggest on-device translation for pages in another language.",
            checked = offerTranslation,
            onChange = { viewModel.set(PrefKeys.OFFER_TRANSLATION, it) },
        )
        NavRow(null, "Translation languages", "Manage downloaded language models", onLanguages)
    }
    Divider()
    GroupLabel("Open links in apps")
    RadioGroup(
        options = OpenLinksInApps.entries.map { it.pref to it.label },
        selected = OpenLinksInApps.fromPref(appLinks).pref,
        onSelect = { viewModel.set(PrefKeys.OPEN_LINKS_IN_APPS, it) },
    )
    Note("Applies when you tap a link to another app. With Never selected, Zen uses a web page when one is available.")
    Divider()
    NavRow(null, "Show welcome screen again", "Your tabs and settings stay as they are") {
        context.startActivity(
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_REPLAY_WELCOME),
        )
        (context as? Activity)?.finish()
    }
    if (picker) {
        SearchEngineDialog(
            currentEngine = engine,
            savedTemplate = template,
            onDismiss = { picker = false },
            onSave = { selected, newTemplate ->
                if (selected == SearchEngine.CUSTOM) viewModel.set(PrefKeys.SEARCH_CUSTOM_TEMPLATE, newTemplate)
                viewModel.set(PrefKeys.SEARCH_ENGINE, selected.prefValue)
                picker = false
            },
        )
    }
}

@Composable
private fun TabsSettings(viewModel: SettingsViewModel) {
    val close by viewModel.closeTabBehavior.collectAsStateWithLifecycle()
    val view by viewModel.tabView.collectAsStateWithLifecycle()
    val inactive by viewModel.closeInactiveTabs.collectAsStateWithLifecycle()
    GroupLabel("Tab view")
    RadioGroup(
        options = listOf(
            SettingsViewModel.TAB_VIEW_GRID to "Grid",
            SettingsViewModel.TAB_VIEW_LIST to "List",
        ),
        summaries = mapOf(
            SettingsViewModel.TAB_VIEW_GRID to "A picture of each page",
            SettingsViewModel.TAB_VIEW_LIST to "Compact rows with title and site",
        ),
        selected = view,
        onSelect = { viewModel.set(PrefKeys.TAB_VIEW, it) },
    )
    Divider()
    GroupLabel("After closing the current tab, show")
    RadioGroup(
        options = listOf(
            SettingsViewModel.CLOSE_SELECT_PREVIOUS to "The previous tab",
            SettingsViewModel.CLOSE_SELECT_NEXT to "The next tab",
        ),
        selected = close,
        onSelect = { viewModel.set(PrefKeys.CLOSE_TAB_BEHAVIOR, it) },
    )
    Note("Closed tabs by mistake? Tap Undo in the message that appears.")
    Divider()
    GroupLabel("Close inactive tabs")
    RadioGroup(
        options = CloseInactiveTabs.entries.map { it.pref to it.label },
        selected = CloseInactiveTabs.fromPref(inactive).pref,
        onSelect = { viewModel.set(PrefKeys.CLOSE_INACTIVE_TABS, it) },
    )
    Note("Checked when Zen starts and when you change this setting. Keeps your current tab and private tabs. A month is 30 days.")
}

@Composable
private fun AppearanceSettings(viewModel: SettingsViewModel, hideToolbarWhileScrolling: Boolean) {
    val toolbar by viewModel.toolbarPosition.collectAsStateWithLifecycle()
    val fullscreenBrowsing by viewModel.fullscreenBrowsing.collectAsStateWithLifecycle()
    val accent by viewModel.accent.collectAsStateWithLifecycle()
    GroupLabel(stringResource(R.string.onboarding_accent_label))
    AccentSwatches(
        selected = ZenAccent.fromPref(accent),
        onSelect = { viewModel.set(PrefKeys.PALETTE, it.pref) },
        modifier = Modifier.padding(horizontal = ZenSpacing.m),
    )
    Divider()
    GroupLabel("Toolbar position")
    RadioGroup(
        options = listOf(ToolbarPosition.BOTTOM.pref to "Bottom (easier to reach)", ToolbarPosition.TOP.pref to "Top"),
        selected = ToolbarPosition.fromPref(toolbar).pref,
        onSelect = { viewModel.set(PrefKeys.TOOLBAR_POSITION, it) },
    )
    SwitchRow(
        title = "Hide toolbar while scrolling",
        summary = "Scroll down to see more of the page. Scroll up to show the toolbar.",
        checked = hideToolbarWhileScrolling,
        onChange = { viewModel.set(PrefKeys.HIDE_TOOLBAR_WHILE_SCROLLING, it) },
    )
    SwitchRow(
        title = stringResource(R.string.fullscreen_browsing),
        summary = stringResource(R.string.fullscreen_browsing_summary),
        checked = fullscreenBrowsing,
        onChange = { viewModel.set(PrefKeys.FULLSCREEN_BROWSING, it) },
    )
}

@Composable
private fun MiscSettings(viewModel: SettingsViewModel) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    GroupLabel("Light colours")
    RadioGroup(
        options = ThemeMode.entries.map { it.pref to it.label },
        selected = ThemeMode.fromPref(theme).pref,
        onSelect = { viewModel.set(PrefKeys.THEME, it) },
    )
    Note("Zen is dark unless you turn light colours on. Websites get the same light or dark preference.")
}

@Composable
private fun PrivacySettings(viewModel: SettingsViewModel, onPasswords: () -> Unit, onSiteSettings: () -> Unit) {
    val tracking by viewModel.trackingProtection.collectAsStateWithLifecycle()
    val cookies by viewModel.cookiePolicy.collectAsStateWithLifecycle()
    val httpsOnly by viewModel.httpsOnly.collectAsStateWithLifecycle()
    val gpc by viewModel.globalPrivacyControl.collectAsStateWithLifecycle()
    val privatePasscode by viewModel.privateTabsPasscode.collectAsStateWithLifecycle()
    var passcodeDialog by remember { mutableStateOf(false) }
    NavRow(icon = null, title = "Passwords", summary = "Save, fill and manage logins", onClick = onPasswords)
    NavRow(null, "Site settings", "Review, change or reset stored website permissions", onSiteSettings)
    GroupLabel("Tracking protection")
    RadioGroup(
        options = TrackingProtection.entries.map { it.pref to it.label },
        summaries = TrackingProtection.entries.associate { it.pref to it.summary },
        selected = TrackingProtection.fromPref(tracking).pref,
        onSelect = { viewModel.set(PrefKeys.TRACKING_PROTECTION, it) },
    )
    Divider()
    GroupLabel("Third-party cookies")
    RadioGroup(
        options = CookiePolicy.entries.map { it.pref to it.label },
        summaries = CookiePolicy.entries.associate { it.pref to it.summary },
        selected = CookiePolicy.fromPref(cookies).pref,
        onSelect = { viewModel.set(PrefKeys.COOKIE_POLICY, it) },
    )
    Divider()
    SwitchRow(
        title = "HTTPS-Only mode",
        summary = "Connects to every site securely. If a site doesn't support HTTPS, Zen explains that instead of loading it insecurely.",
        checked = httpsOnly,
        onChange = { viewModel.set(PrefKeys.HTTPS_ONLY, it) },
    )
    SwitchRow(
        title = "Tell websites not to sell or share my data",
        summary = "Sends the Global Privacy Control signal. Sites decide whether to honour it.",
        checked = gpc,
        onChange = { viewModel.set(PrefKeys.GLOBAL_PRIVACY_CONTROL, it) },
    )
    NavRow(
        icon = null,
        title = "Hide private tabs with a passcode",
        summary = if (privatePasscode.isEmpty()) "Off"
            else "On. Type the passcode in the address bar to show private tabs.",
        onClick = { passcodeDialog = true },
    )
    Note("Changes apply to pages you load from now on.")
    if (passcodeDialog) PrivatePasscodeDialog(
        stored = privatePasscode,
        onDismiss = { passcodeDialog = false },
        onSave = { hash ->
            viewModel.set(PrefKeys.PRIVATE_TABS_PASSCODE, hash)
            passcodeDialog = false
        },
    )
}

@Composable
private fun ExtensionsSettings(viewModel: SettingsViewModel) {
    val manager = viewModel.extensionManager
    val extensions by manager.extensions.collectAsStateWithLifecycle()
    val installing by manager.installing.collectAsStateWithLifecycle()
    val installError by manager.installError.collectAsStateWithLifecycle()
    val refreshing by manager.refreshing.collectAsStateWithLifecycle()
    val listError by manager.listError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    val busy = installing || refreshing || extensions.any { it.isBusy }

    NavRow(null, "Find more add-ons", "addons.mozilla.org") {
        openSettingsTab(context, "https://addons.mozilla.org/android/")
    }

    if (refreshing) {
        Row(
            Modifier.fillMaxWidth().padding(ZenSpacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZenSpacing.m),
        ) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Text("Loading extensions")
        }
    }
    listError?.let { error ->
        Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = ZenSpacing.l))
        TextButton(onClick = manager::refresh, enabled = !busy, modifier = Modifier.padding(horizontal = ZenSpacing.l)) {
            Text("Retry")
        }
    }
    if (!refreshing && listError == null && extensions.none { it.id == UBLOCK_EXTENSION_ID }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZenSpacing.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text("uBlock Origin", style = MaterialTheme.typography.bodyLarge)
                Text("Block ads and trackers", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (installing) CircularProgressIndicator(Modifier.size(24.dp))
            Button(onClick = manager::installUblock, enabled = !busy) {
                Text(if (installing) "Installing" else "Install")
            }
        }
        installError?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.s))
        }
    }
    extensions.forEach { extension ->
        GroupLabel(extension.name)
        InfoRow("Version", extension.version)
        if (extension.isBusy) {
            CircularProgressIndicator(Modifier.padding(horizontal = ZenSpacing.l).size(24.dp))
        }
        SwitchRow("Enabled", null, extension.enabled,
            onChange = { manager.setEnabled(extension.id, it) }, enabled = !busy)
        SwitchRow("Allow in private tabs", null, extension.allowedInPrivate,
            onChange = { manager.setAllowedInPrivate(extension.id, it) }, enabled = !busy)
        Row(Modifier.padding(horizontal = ZenSpacing.l), horizontalArrangement = Arrangement.spacedBy(ZenSpacing.s)) {
            extension.optionsPageUrl?.let { url ->
                TextButton(onClick = {
                    // Use the same activity result contract as History/Bookmarks, always in a normal tab.
                    (context as? Activity)?.let { activity ->
                        activity.setResult(Activity.RESULT_OK, Intent()
                            .putExtra(HistoryActivity.EXTRA_URL, url)
                            .putExtra(BookmarksActivity.EXTRA_NEW_TAB, true)
                            .putExtra(HistoryActivity.EXTRA_PRIVATE_TAB, false))
                        activity.finish()
                    }
                }, enabled = !busy) { Text("Settings") }
            }
            TextButton(onClick = { removeId = extension.id }, enabled = !busy) {
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        }
        extension.error?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.s))
        }
        Divider()
    }
    extensions.firstOrNull { it.id == removeId }?.let { extension ->
        AlertDialog(
            onDismissRequest = { removeId = null },
            title = { Text("Remove ${extension.name}?") },
            text = { Text("This removes the extension and its saved settings.") },
            confirmButton = {
                TextButton(onClick = { removeId = null; manager.uninstall(extension.id) }, enabled = !busy) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removeId = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PrivatePasscodeDialog(stored: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var changing by remember(stored) { mutableStateOf(stored.isEmpty()) }
    var current by remember(stored) { mutableStateOf("") }
    var passcode by remember(stored) { mutableStateOf("") }
    var confirm by remember(stored) { mutableStateOf("") }
    var wrong by remember(stored) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hide private tabs with a passcode") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ZenSpacing.s)) {
                if (changing) {
                    PasscodeField("Passcode", passcode, { passcode = it })
                    PasscodeField("Confirm", confirm, { confirm = it })
                    Text("Use at least 4 characters. Letters, digits and symbols are allowed.",
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    PasscodeField("Current passcode", current, { current = it; wrong = false }, isError = wrong)
                    if (wrong) Text("Wrong passcode", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (changing) {
                TextButton(
                    enabled = isValidPasscode(passcode) && passcode.trim() == confirm.trim(),
                    onClick = { onSave(hashPasscode(passcode)) },
                ) { Text("Save") }
            } else {
                Row {
                    TextButton(onClick = {
                        if (passcodeMatches(current, stored)) {
                            changing = true
                            current = ""
                            wrong = false
                        } else wrong = true
                    }) { Text("Change") }
                    TextButton(onClick = {
                        if (passcodeMatches(current, stored)) onSave("") else wrong = true
                    }) { Text("Turn off") }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasscodeField(label: String, value: String, onChange: (String) -> Unit, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PermissionsSettings(viewModel: SettingsViewModel) {
    val sites by viewModel.sites.collectAsStateWithLifecycle()
    val busy by viewModel.permissionsBusy.collectAsStateWithLifecycle()
    val error by viewModel.permissionsError.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var clearAll by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refreshSitePermissions() }

    Note("Changes apply when you reload a site. Ask lets the site request permission again. Private sites aren't listed.")
    Note("Camera and microphone access lasts until the tab closes.")
    if (busy) CircularProgressIndicator(Modifier.padding(ZenSpacing.l).size(24.dp))
    error?.let {
        Note(it)
        TextButton(onClick = viewModel::refreshSitePermissions, enabled = !busy) { Text("Retry") }
    }
    if (!busy && error == null && sites.isEmpty()) Note("No saved site permissions yet.")
    sites.forEach { site ->
        NavRow(null, site.host, if (expanded == site.host) "Hide permissions" else "Show permissions") {
            expanded = if (expanded == site.host) null else site.host
        }
        if (expanded == site.host) {
            site.permissions.forEach { permission ->
                GroupLabel(storedPermissionName(permission.permission))
                Note(permission.uri)
                permission.thirdPartyOrigin?.takeIf { it.isNotBlank() }?.let { Note("Embedded site: $it") }
                permission.contextId?.takeIf { it.isNotBlank() }?.let { Note("Container: $it") }
                Row(Modifier.fillMaxWidth().padding(horizontal = ZenSpacing.m).selectableGroup()) {
                    val choices = listOf(ContentPermission.VALUE_ALLOW to "Allow", ContentPermission.VALUE_DENY to "Block") +
                        if (permission.permission == PermissionDelegate.PERMISSION_TRACKING) emptyList()
                        else listOf(ContentPermission.VALUE_PROMPT to "Ask")
                    choices.forEach { (value, label) ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 64.dp)
                                .selectable(permission.value == value, enabled = !busy, role = Role.RadioButton,
                                    onClick = { viewModel.setSitePermission(permission, value) }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            RadioButton(permission.value == value, onClick = null, enabled = !busy)
                            Text(label)
                        }
                    }
                }
            }
            TextButton(onClick = { viewModel.resetSitePermissions(site.host) }, enabled = !busy,
                modifier = Modifier.padding(horizontal = ZenSpacing.m)) { Text("Reset") }
        }
        Divider()
    }
    TextButton(onClick = { clearAll = true }, enabled = !busy && sites.isNotEmpty(),
        modifier = Modifier.padding(horizontal = ZenSpacing.m)) { Text("Clear all site permissions") }
    if (clearAll) AlertDialog(
        onDismissRequest = { clearAll = false },
        title = { Text("Clear all site permissions?") },
        text = { Text("All saved site permissions will be reset. Sites can request permission again.") },
        confirmButton = { TextButton(onClick = { clearAll = false; viewModel.resetSitePermissions() }) { Text("Clear all") } },
        dismissButton = { TextButton(onClick = { clearAll = false }) { Text("Cancel") } },
    )
}

@Composable
private fun DataSettings(viewModel: SettingsViewModel) {
    val tabCount by viewModel.normalTabCount.collectAsStateWithLifecycle()
    val historyCount by viewModel.historyCount.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    var selected by remember {
        mutableStateOf(setOf(
            SettingsViewModel.ClearTarget.HISTORY,
            SettingsViewModel.ClearTarget.SITE_DATA,
            SettingsViewModel.ClearTarget.CACHE,
        ))
    }
    var confirm by remember { mutableStateOf(false) }
    SettingsViewModel.ClearTarget.entries.forEach { target ->
        val summary = when (target) {
            SettingsViewModel.ClearTarget.OPEN_TABS -> if (tabCount == 1) "1 tab" else "$tabCount tabs"
            SettingsViewModel.ClearTarget.HISTORY -> if (historyCount == 1) "1 address" else "$historyCount addresses"
            SettingsViewModel.ClearTarget.PASSWORDS -> "Deletes all saved logins from this device"
            SettingsViewModel.ClearTarget.SITE_DATA -> "You'll be signed out of most sites"
            SettingsViewModel.ClearTarget.CACHE -> "Frees up storage space"
            SettingsViewModel.ClearTarget.PERMISSIONS -> null
        }
        Row(
            Modifier.fillMaxWidth().toggleable(
                value = target in selected,
                enabled = !deleting,
                role = Role.Checkbox,
                onValueChange = { checked -> selected = if (checked) selected + target else selected - target },
            ).padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZenSpacing.m),
        ) {
            Checkbox(checked = target in selected, onCheckedChange = null, enabled = !deleting)
            Column(Modifier.weight(1f)) {
                Text(target.title, style = MaterialTheme.typography.bodyLarge)
                summary?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    Button(
        onClick = { confirm = true },
        enabled = selected.isNotEmpty() && !deleting,
        modifier = Modifier.padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m).fillMaxWidth(),
    ) { Text("Delete browsing data") }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete browsing data?") },
            text = {
                Text(
                    "Delete the following for all sites?\n\n" +
                        SettingsViewModel.ClearTarget.entries.filter { it in selected }.joinToString("\n") { it.title } +
                        "\n\nThis can't be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    viewModel.clearData(selected)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AccessibilitySettings(viewModel: SettingsViewModel) {
    val follow by viewModel.fontFollowSystem.collectAsStateWithLifecycle()
    val scale by viewModel.fontScalePercent.collectAsStateWithLifecycle()
    val forceZoom by viewModel.forceZoom.collectAsStateWithLifecycle()
    val reduceMotion by viewModel.reduceMotion.collectAsStateWithLifecycle()

    SwitchRow(
        title = "Use Android's text size for websites",
        summary = "Websites follow the font size in your device settings.",
        checked = follow,
        onChange = { viewModel.set(PrefKeys.FONT_FOLLOW_SYSTEM, it) },
    )
    if (!follow) {
        var draft by remember(scale) { mutableFloatStateOf(scale.toFloat()) }
        val percent = (draft / 10f).roundToInt() * 10
        Column(Modifier.padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.s)) {
            Text("Website text size: $percent%", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { viewModel.set(PrefKeys.FONT_SCALE_PERCENT, percent) },
                valueRange = EngineConfig.MIN_FONT_PERCENT.toFloat()..EngineConfig.MAX_FONT_PERCENT.toFloat(),
                steps = (EngineConfig.MAX_FONT_PERCENT - EngineConfig.MIN_FONT_PERCENT) / 10 - 1,
                modifier = Modifier.semantics { stateDescription = "$percent percent" },
            )
            Text(
                "The quick brown fox jumps over the lazy dog.",
                fontSize = (16 * percent / 100f).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Divider()
    SwitchRow(
        title = "Allow zooming on all websites",
        summary = "Pinch to zoom even where a site tries to prevent it.",
        checked = forceZoom,
        onChange = { viewModel.set(PrefKeys.FORCE_ZOOM, it) },
    )
    SwitchRow(
        title = "Reduce motion",
        summary = "Turns off Zen's animations. Android's \"Remove animations\" setting does this too.",
        checked = reduceMotion,
        onChange = { viewModel.set(PrefKeys.REDUCE_MOTION, it) },
    )
}

@Composable
private fun AboutSettings(viewModel: SettingsViewModel) {
    val remote by viewModel.remoteDebugging.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        }.getOrNull() ?: "unknown"
    }
    InfoRow("Zen Android (unofficial)", "Version $version")
    InfoRow("Web engine", "GeckoView ${org.mozilla.geckoview.BuildConfig.MOZILLA_VERSION}")
    val updatesEnabled by viewModel.checkForUpdates.collectAsStateWithLifecycle()
    val checking by viewModel.releaseUpdates.checking.collectAsStateWithLifecycle()
    val updateResult by viewModel.releaseUpdates.result.collectAsStateWithLifecycle()
    val release by viewModel.releaseUpdates.available.collectAsStateWithLifecycle()
    SwitchRow("Check for updates", "Check GitHub once a day when you open Zen. No usage data is sent.",
        updatesEnabled, onChange = { viewModel.set(PrefKeys.CHECK_FOR_UPDATES, it) })
    TextButton(onClick = { viewModel.releaseUpdates.check(manual = true) }, enabled = !checking,
        modifier = Modifier.padding(horizontal = ZenSpacing.m)) {
        Text(if (checking) "Checking for updates…" else "Check for updates")
    }
    updateResult?.let { Note(it) }
    release?.let { available ->
        NavRow(null, "Zen ${available.tag} is available", "Open release page") {
            openSettingsTab(context, available.url)
        }
    }
    NavRow(null, "Website", "zen-android.j4515415.workers.dev") { openSettingsTab(context, WEBSITE_URL) }
    Note("Zen has no account and sends no usage data. Searches go to the search engine you choose.")
    Note("An unofficial community project. It is not made, endorsed or supported by the Zen Browser team or Mozilla. Open source under the Mozilla Public License 2.0.")
    Divider()
    GroupLabel("For developers")
    SwitchRow(
        title = "Remote debugging via USB",
        summary = "Lets Firefox on a connected computer inspect pages open in Zen. Leave it off when you're not using it.",
        checked = remote,
        onChange = { viewModel.set(PrefKeys.REMOTE_DEBUGGING, it) },
    )
}

// -------------------------------------------------------------------------------------------------------------
// Building blocks
// -------------------------------------------------------------------------------------------------------------

@Composable
private fun NavRow(icon: ImageVector?, title: String, summary: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(ZenSpacing.l))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = ZenSpacing.l)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun RadioGroup(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    summaries: Map<String, String> = emptyMap(),
) {
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ZenSize.touchTarget + ZenSpacing.s)
                    .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = value == selected, onClick = null)
                Column(Modifier.padding(start = ZenSpacing.l)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    summaries[value]?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        // Labels are not pressable, so they stay out of the accent colour.
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = ZenSpacing.l, end = ZenSpacing.l, top = ZenSpacing.l, bottom = ZenSpacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.s),
    )
}

@Composable
private fun InfoRow(title: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ZenSpacing.l, vertical = ZenSpacing.m)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(vertical = ZenSpacing.s))

private const val WEBSITE_URL = "https://zen-android.j4515415.workers.dev/"

private fun openSettingsTab(context: Context, url: String) {
    (context as? Activity)?.let { activity ->
        activity.setResult(Activity.RESULT_OK, Intent()
            .putExtra(HistoryActivity.EXTRA_URL, url)
            .putExtra(BookmarksActivity.EXTRA_NEW_TAB, true)
            .putExtra(HistoryActivity.EXTRA_PRIVATE_TAB, false))
        activity.finish()
    }
}

@Composable
private fun SearchEngineDialog(
    currentEngine: SearchEngine,
    savedTemplate: String,
    onDismiss: () -> Unit,
    onSave: (SearchEngine, String) -> Unit,
) {
    var selected by rememberSaveable(currentEngine) { mutableStateOf(currentEngine) }
    var template by rememberSaveable(savedTemplate) { mutableStateOf(savedTemplate) }
    var showError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search engine") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ZenSpacing.xs)) {
                Column(Modifier.selectableGroup()) {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected == engine,
                                    role = Role.RadioButton,
                                    onClick = { selected = engine; showError = false },
                                )
                                .heightIn(min = ZenSize.touchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected == engine, onClick = null)
                            Text(engine.label, modifier = Modifier.padding(start = ZenSpacing.m))
                        }
                    }
                }
                if (selected == SearchEngine.CUSTOM) {
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it; showError = false },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search address") },
                        placeholder = { Text("https://example.com/search?q=%s", style = MaterialTheme.typography.bodySmall) },
                        isError = showError,
                        supportingText = {
                            Text(if (showError) "Must start with https:// and contain %s" else "%s is replaced by what you type")
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (selected == SearchEngine.CUSTOM && !isValidCustomTemplate(template)) showError = true
                else onSave(selected, template.trim())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
