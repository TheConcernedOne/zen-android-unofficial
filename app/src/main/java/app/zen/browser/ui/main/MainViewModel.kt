/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.main

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import androidx.work.WorkManager
import app.zen.browser.R
import app.zen.browser.ZenBrowserApp
import app.zen.browser.db.ZenDatabase
import app.zen.browser.gecko.ExternalLink
import app.zen.browser.gecko.HistoryRecorder
import app.zen.browser.gecko.LinkTarget
import app.zen.browser.gecko.PagePrompt
import app.zen.browser.gecko.LinkContext
import app.zen.browser.gecko.SitePermission
import app.zen.browser.gecko.SitePermissionState
import app.zen.browser.gecko.FindResult
import app.zen.browser.gecko.SiteSecurity
import app.zen.browser.gecko.TrackingProtection
import app.zen.browser.gecko.ZenGeckoSession
import app.zen.browser.gecko.classifyLink
import app.zen.browser.gecko.externalLinkFor
import app.zen.browser.model.Tab
import app.zen.browser.model.Bookmark
import app.zen.browser.model.TabFolder
import app.zen.browser.model.Workspace
import app.zen.browser.prefs.PrefKeys
import app.zen.browser.prefs.hashPasscode
import app.zen.browser.prefs.isValidPasscode
import app.zen.browser.prefs.passcodeNeedsUpgrade
import app.zen.browser.prefs.PreferencesRepository
import app.zen.browser.prefs.CloseInactiveTabs
import app.zen.browser.prefs.OpenLinksInApps
import app.zen.browser.prefs.PASSCODE_UNREADABLE
import app.zen.browser.prefs.readPasscodeFailClosed
import app.zen.browser.prefs.passcodeMatches
import app.zen.browser.service.DownloadOffer
import app.zen.browser.service.Downloads
import app.zen.browser.service.resolveDownloadName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebResponse
import javax.inject.Inject

/** Per-tab state that only matters while the app runs (never persisted). */
data class TabRuntime(
    /** null while not loading; 0 = started, nothing reported yet. */
    val progress: Int? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val failed: Boolean = false,
    val crashed: Boolean = false,
    val security: SiteSecurity? = null,
    val trackersBlocked: Int = 0,
    val desktopMode: Boolean = false,
    /** Sticky for this tab's lifetime, including session suspension. */
    val hasShownPage: Boolean = false,
    val readerView: Boolean = false,
    val readerable: Boolean = false,
) {
    val isLoading: Boolean get() = progress != null
}

enum class ToolbarPosition(val pref: String) {
    BOTTOM("bottom"), TOP("top");

    companion object {
        fun fromPref(value: String?) = entries.firstOrNull { it.pref == value } ?: BOTTOM
    }
}

/** One-off things the screen must show or do. */
sealed interface BrowserEvent {
    data class OpenExternal(val link: ExternalLink, val host: String, val ask: Boolean = true) : BrowserEvent
    data class Message(val text: String) : BrowserEvent
    data class TabClosed(val title: String) : BrowserEvent
    data class TabsClosed(val count: Int, val pinnedKept: Int = 0) : BrowserEvent
    /** [groupId]/[groupTitle]: the group a pinned tab was taken out of. [undoable] shows an Undo action. */
    data class PinChanged(
        val tabId: String, val title: String, val pinned: Boolean,
        val groupId: String?, val groupTitle: String?, val undoable: Boolean,
        /** Tab ids in order before the change, so Undo puts the tab (and its group) back where it was. */
        val previousOrder: List<String> = emptyList(),
    ) : BrowserEvent
    /** A swipe or close hit a pinned tab; the snackbar offers Unpin. */
    data class PinnedStayPut(val tabIds: Set<String>) : BrowserEvent
    data class InactiveTabsClosed(val count: Int) : BrowserEvent
    data class TabOpened(val tabId: String, val isPrivate: Boolean) : BrowserEvent
    data class PermissionBlocked(val notice: PermissionNotice) : BrowserEvent
    data class BookmarkChanged(val bookmark: Bookmark, val added: Boolean) : BrowserEvent
    /** A blank tab was opened: put the cursor in the address field. */
    data object FocusAddress : BrowserEvent
}

const val NEW_TAB_URL = "about:blank"
const val DEFAULT_WORKSPACE_ID = "default"
private const val THUMBNAIL_DELAY_MS = 600L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    application: Application,
    private val prefs: PreferencesRepository,
) : AndroidViewModel(application) {

    private val db = ZenDatabase.getInstance(application)
    private val tabDao = db.tabDao()
    private val workspaceDao = db.workspaceDao()
    private val folderDao = db.folderDao()
    private val historyDao = db.historyDao()
    private val bookmarkDao = db.bookmarkDao()
    private val bookmarkWrites = Mutex()
    private val tabWrites = Mutex()
    // Acquire on Main in callback order, then write on IO so a title cannot overtake its visit insert.
    private val historyWrites = Mutex()
    private val historyRecorder = object : HistoryRecorder {
        override fun onVisit(url: String) {
            val visitedAt = System.currentTimeMillis()
            viewModelScope.launch {
                historyWrites.withLock {
                    withContext(Dispatchers.IO) { historyDao.recordVisit(url, visitedAt) }
                }
            }
        }

        override fun onTitle(url: String, title: String) {
            viewModelScope.launch {
                historyWrites.withLock {
                    withContext(Dispatchers.IO) { historyDao.updateTitle(url, title) }
                }
            }
        }
    }

    /** Normal tabs, in tab manager order. Room remains their source of truth. */
    val tabs: StateFlow<List<Tab>> = tabDao.getTabsByWorkspace(DEFAULT_WORKSPACE_ID)
        .map { pinnedFirst(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Private tabs and their metadata live only in this ViewModel, never in a DAO or saved instance state. */
    private val _privateTabs = MutableStateFlow<List<Tab>>(emptyList())
    val privateTabs: StateFlow<List<Tab>> = _privateTabs.asStateFlow()

    // Read the small local preference before chrome can expose any private-tab controls on startup.
    // An unreadable settings file keeps the lock on (PASSCODE_UNREADABLE never matches) until the next start.
    private var privatePasscode = runBlocking { prefs.readPasscodeFailClosed() }
    private val passcodeUnreadable = privatePasscode == PASSCODE_UNREADABLE
    private val _privateLockEnabled = MutableStateFlow(privatePasscode.isNotEmpty())
    val privateLockEnabled: StateFlow<Boolean> = _privateLockEnabled.asStateFlow()
    private val _privateUnlocked = MutableStateFlow(false)
    val privateUnlocked: StateFlow<Boolean> = _privateUnlocked.asStateFlow()
    private val _privateHidden = MutableStateFlow(_privateLockEnabled.value)
    val privateHidden: StateFlow<Boolean> = _privateHidden.asStateFlow()

    private fun setPrivateUnlocked(unlocked: Boolean) {
        _privateUnlocked.value = unlocked
        _privateHidden.value = _privateLockEnabled.value && !unlocked
    }

    private class PasscodeCheck(val passcode: String, val input: String, val matches: Boolean)
    @Volatile private var lastPasscodeCheck: PasscodeCheck? = null

    /**
     * PBKDF2 is slow on purpose, so the answer for the last typed text is remembered: the suggestions (off the main
     * thread, after a short pause) usually checked exactly the text that is then submitted.
     */
    private fun passcodeMatchesCached(input: String, passcode: String): Boolean {
        if (!isValidPasscode(input)) return false // too short to be the passcode: skip the KDF
        lastPasscodeCheck?.takeIf { it.passcode == passcode && it.input == input }?.let { return it.matches }
        return passcodeMatches(input, passcode).also { lastPasscodeCheck = PasscodeCheck(passcode, input, it) }
    }

    fun tryUnlockPrivate(input: String): Boolean {
        if (!passcodeMatchesCached(input, privatePasscode)) return false
        setPrivateUnlocked(true)
        upgradePasscodeHash(input)
        return true
    }

    /** A legacy (single SHA-256) or weaker hash is re-hashed with the current KDF right after a successful unlock. */
    private fun upgradePasscodeHash(input: String) {
        val stored = privatePasscode
        if (!passcodeNeedsUpgrade(stored)) return
        viewModelScope.launch(Dispatchers.Default) {
            // Skip if the passcode was changed in Settings meanwhile.
            val upgraded = hashPasscode(input) // slow: hash first, then check nothing changed
            if (privatePasscode == stored) prefs.update(PrefKeys.PRIVATE_TABS_PASSCODE, upgraded)
        }
    }

    fun lockPrivate() {
        if (!_privateLockEnabled.value) return
        setPrivateUnlocked(false)
        if (currentTab()?.isIncognito == true) {
            showTab(tabs.value.filterNot { it.isIncognito }.maxByOrNull { it.lastAccessed })
        }
    }

    /** Tab groups (see TabGroups.kt). One without tabs is hidden by the tab manager. */
    val groups: StateFlow<List<TabFolder>> = folderDao.getAllFolders(DEFAULT_WORKSPACE_ID)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentTabId = MutableStateFlow<String?>(null)
    val currentTabId: StateFlow<String?> = _currentTabId.asStateFlow()

    val isBookmarked: StateFlow<Boolean> = combine(tabs, privateTabs, currentTabId) { normal, private, id ->
        findOpenTab(normal, private, id)?.url.orEmpty()
    }.distinctUntilChanged().flatMapLatest { bookmarkDao.isBookmarked(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _currentSession = MutableStateFlow<ZenGeckoSession?>(null)
    /** The engine session on screen; null for a new-tab page that hasn't loaded anything. */
    val currentSession: StateFlow<ZenGeckoSession?> = _currentSession.asStateFlow()

    val mediaPlayback = getApplication<ZenBrowserApp>().mediaPlayback
    val translations = getApplication<ZenBrowserApp>().translations
    val offerTranslation = prefs.observe(PrefKeys.OFFER_TRANSLATION, true).asFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    private var browserVisible = true

    fun setBrowserVisible(visible: Boolean) {
        browserVisible = visible
        sessions.values.toList().forEach { it.setBrowserVisible(visible) }
    }

    fun setPictureInPicture(enabled: Boolean) { _currentSession.value?.setPictureInPicture(enabled) }

    /** Notification taps respect the existing private-tab lock; locked tabs require the passcode. */
    fun openMediaTab(tabId: String) {
        viewModelScope.launch {
            startup.join()
            selectTab(tabId)
        }
    }

    private val runtime = MutableStateFlow<Map<String, TabRuntime>>(emptyMap())
    val currentRuntime: StateFlow<TabRuntime> = combine(runtime, _currentTabId) { map, id ->
        id?.let { map[it] } ?: TabRuntime()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TabRuntime())

    private val _fullscreen = MutableStateFlow(false)
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    private val _events = MutableSharedFlow<BrowserEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BrowserEvent> = _events

    /** A download Gecko handed over, waiting for the user's Download/Cancel (DECISIONS 2026-12-14: ask first). */
    private val _downloadOffer = MutableStateFlow<DownloadOffer?>(null)
    val downloadOffer: StateFlow<DownloadOffer?> = _downloadOffer.asStateFlow()

    /** FIFO per tab, in memory only (including private prompts and entered credentials). */
    private val pendingPagePrompts = mutableMapOf<String, List<PagePrompt>>()
    private val _pagePrompt = MutableStateFlow<PagePrompt?>(null)
    val pagePrompt: StateFlow<PagePrompt?> = _pagePrompt.asStateFlow()
    private val _launchedPagePrompt = MutableStateFlow<PagePrompt?>(null)
    val launchedPagePrompt: StateFlow<PagePrompt?> = _launchedPagePrompt.asStateFlow()

    private val _linkContext = MutableStateFlow<LinkContext?>(null)
    val linkContext = _linkContext.asStateFlow()
    fun dismissLinkContext() { _linkContext.value = null }
    fun downloadContextUrl(url: String) { _currentSession.value?.download(url) }

    private val _findOpen = MutableStateFlow(false)
    val findOpen = _findOpen.asStateFlow()
    private val _findResult = MutableStateFlow(FindResult())
    val findResult = _findResult.asStateFlow()
    fun openFind() { if (_currentSession.value != null) { _findResult.value = FindResult(); _findOpen.value = true } }
    fun closeFind() { _currentSession.value?.clearFind(); _findOpen.value = false; _findResult.value = FindResult() }
    fun find(text: String) { _currentSession.value?.find(text) { _findResult.value = it } }
    fun findNext(backwards: Boolean) { _currentSession.value?.findNext(backwards) { _findResult.value = it } }

    private val sitePermissions = mutableMapOf<String, SitePermissionState>()
    private val androidRequests = ArrayDeque<AndroidPermissionRequest>()
    private val _androidPermissionRequest = MutableStateFlow<AndroidPermissionRequest?>(null)
    val androidPermissionRequest = _androidPermissionRequest.asStateFlow()
    var androidPermissionLaunched = false
    private fun requestAndroid(permissions: List<String>, complete: (Map<String, Boolean>) -> Unit) {
        val app = getApplication<Application>()
        if (permissions.all { app.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            complete(permissions.associateWith { true }); return
        }
        androidRequests.addLast(AndroidPermissionRequest(permissions, complete))
        if (_androidPermissionRequest.value == null) _androidPermissionRequest.value = androidRequests.first()
    }
    fun androidPermissionsReturned(result: Map<String, Boolean>) {
        val finished = androidRequests.removeFirstOrNull() ?: return
        androidPermissionLaunched = false
        _androidPermissionRequest.value = androidRequests.firstOrNull()
        finished.complete(result)
    }
    fun permissionNoticeCurrent(notice: PermissionNotice): Boolean = _currentTabId.value == notice.tabId &&
        sitePermissions[notice.tabId]?.page == notice.page

    fun permissionActionLabel(notice: PermissionNotice): String =
        if (currentTab()?.isIncognito != true && notice.permission.canRemember) "Always allow" else "Allow once"

    fun allowPermission(notice: PermissionNotice) {
        if (!permissionNoticeCurrent(notice)) return
        requestAndroid(notice.permission.androidPermissions) { result ->
            val granted = if (notice.permission == SitePermission.LOCATION)
                result[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true
            else notice.permission.androidPermissions.all { result[it] == true }
            if (granted && permissionNoticeCurrent(notice)) {
                sessions[notice.tabId]?.allowSitePermission(notice.host, notice.permission)
            }
        }
    }

    suspend fun suggestAddress(query: String): AddressSuggestionResult {
        val open = tabs.value + if (privateHidden.value) emptyList() else _privateTabs.value
        val private = currentTab()?.isIncognito == true
        val passcode = privatePasscode // plain var: read it on the caller's thread
        return withContext(Dispatchers.IO) {
            // One PBKDF2 per pause in typing (the caller debounces 100 ms and cancels): off the main thread.
            if (passcodeMatchesCached(query, passcode)) return@withContext AddressSuggestionResult()
            val bookmarks = bookmarkDao.search(query.trim()).first()
            addressSuggestions(query, open, historyDao.suggest(query.trim(), 6 + open.size + bookmarks.size), private,
                bookmarks = bookmarks)
        }
    }

    fun markPagePromptLaunched(prompt: PagePrompt) { _launchedPagePrompt.value = prompt }
    fun pagePromptReturned(id: String) {
        if (_launchedPagePrompt.value?.id == id) _launchedPagePrompt.value = null
    }

    private fun refreshPagePrompt() {
        _pagePrompt.value = pendingPagePrompts[_currentTabId.value]?.firstOrNull()
    }

    /** System picker results belong to the launching request, even after rotation or switching tabs. */
    fun pagePromptById(id: String): PagePrompt? = pendingPagePrompts.values.asSequence().flatten().firstOrNull { it.id == id }

    val searchEngine: StateFlow<String> = prefState(PrefKeys.SEARCH_ENGINE, "duckduckgo")
    val searchCustomTemplate: StateFlow<String> = prefState(PrefKeys.SEARCH_CUSTOM_TEMPLATE, "")
    val androidAutofill: StateFlow<Boolean> = prefState(PrefKeys.ANDROID_AUTOFILL, false)
    val hideToolbarWhileScrolling: StateFlow<Boolean> = prefState(PrefKeys.HIDE_TOOLBAR_WHILE_SCROLLING, true)
    val fullscreenBrowsing: StateFlow<Boolean> = prefState(PrefKeys.FULLSCREEN_BROWSING, true)
    val tabSwipe: StateFlow<Boolean> = prefState(PrefKeys.TAB_SWIPE, true)
    private val tabSwipeHintSeen: StateFlow<Boolean> = prefState(PrefKeys.TAB_SWIPE_HINT_SEEN, false)
    private var trayPicks = 0
    private val _tabSwipeHint = MutableStateFlow(false)
    /** The one-time "swipe the address bar" card: shown from the third tab picked in the tab manager, with 3+ tabs. */
    val tabSwipeHint: StateFlow<Boolean> = _tabSwipeHint

    fun onTrayPick(openTabs: Int) {
        if (++trayPicks >= 3 && openTabs >= 3 && tabSwipe.value && !tabSwipeHintSeen.value) _tabSwipeHint.value = true
    }

    /** [turnOff] is the card's "Turn off" button. Either way the card never shows again. */
    fun dismissTabSwipeHint(turnOff: Boolean) {
        _tabSwipeHint.value = false
        viewModelScope.launch {
            prefs.update(PrefKeys.TAB_SWIPE_HINT_SEEN, true)
            if (turnOff) prefs.update(PrefKeys.TAB_SWIPE, false)
        }
    }
    val toolbarPosition: StateFlow<ToolbarPosition> = prefs.observe(PrefKeys.TOOLBAR_POSITION, ToolbarPosition.BOTTOM.pref)
        .asFlow().map { ToolbarPosition.fromPref(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ToolbarPosition.BOTTOM)
    /** Tab manager layout, "grid" or "list". */
    val tabView: StateFlow<String> = prefState(PrefKeys.TAB_VIEW, "grid")
    private val closeBehavior: StateFlow<String> = prefState(PrefKeys.CLOSE_TAB_BEHAVIOR, "select_previous")
    val trackingProtection: StateFlow<TrackingProtection> = prefs.observe(PrefKeys.TRACKING_PROTECTION, TrackingProtection.DEFAULT.pref)
        .asFlow().map { TrackingProtection.fromPref(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, TrackingProtection.DEFAULT)

    // Live engine sessions in least-recently-used order. Hidden tabs beyond the budget are suspended:
    // their history is kept in savedStates and the session is recreated when the tab is shown again.
    private val sessions = LinkedHashMap<String, ZenGeckoSession>(16, 0.75f, true)
    private val savedStates = mutableMapOf<String, GeckoSession.SessionState>()
    // Holds the cookie jar if closing loaded private tabs leaves only suspended/blank private tabs.
    // It has no page, listeners or saved state, so blank tabs still show the private new-tab page.
    private var privateCookieKeeper: ZenGeckoSession? = null
    private val maxLiveSessions: Int = run {
        val am = application.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.isLowRamDevice) 2 else 5
    }

    private var lastClosed: List<Pair<Tab, GeckoSession.SessionState?>> = emptyList()
    private val _recentlyClosed = RecentlyClosedStore.tabs
    val recentlyClosed: StateFlow<List<Tab>> = _recentlyClosed.asStateFlow()
    private val recentlyClosedStates = RecentlyClosedStore.states
    // Only tabs created here can be download-only: restored tabs may already have displayed a page.
    private val downloadTabCandidates = mutableSetOf<String>()
    private val previousTabs = mutableMapOf<String, String?>()
    private val thumbnails = ThumbnailStore(application)
    private var autoSelectOnLoad = true
    /** Converts old workspaces, tidies groups and restores the last tab; anything that creates tabs waits for it. */
    private val startup: Job

    init {
        // Run the hardware capability check even when startup restores only the new-tab page.
        getApplication<ZenBrowserApp>().geckoRuntime
        viewModelScope.launch {
            prefs.observe(PrefKeys.PRIVATE_TABS_PASSCODE, "").asFlow().collect { stored ->
                // After a failed read the observer only reports the default "": that must not switch the lock off.
                if (passcodeUnreadable && stored.isEmpty()) return@collect
                val wasEnabled = _privateLockEnabled.value
                privatePasscode = stored
                _privateLockEnabled.value = stored.isNotEmpty()
                // A stored passcode starts locked, including right after it is first saved in Settings.
                // Changing an existing passcode keeps the current state (the user just typed the old one).
                setPrivateUnlocked(stored.isNotEmpty() && wasEnabled && _privateUnlocked.value &&
                    !getApplication<ZenBrowserApp>().isInBackground)
                if (privateHidden.value) lockPrivate()
            }
        }
        viewModelScope.launch {
            getApplication<ZenBrowserApp>().backgroundEvents.drop(1).collect { lockPrivate() }
        }
        startup = viewModelScope.launch {
            // Old requests had no unique name/custom tag. WorkRequest.Builder automatically tagged
            // them with the worker's fully qualified class name; retain the string for upgrade cleanup.
            WorkManager.getInstance(application)
                .cancelAllWorkByTag("app.zen.browser.service.LiveFolderRefreshWorker")
            if (workspaceDao.getAllWorkspaces().first().isEmpty()) {
                // First run, or an install from before workspaces had UI: existing tabs already use "default".
                workspaceDao.insertWorkspace(
                    Workspace(id = DEFAULT_WORKSPACE_ID, name = "Personal", icon = "🌿", isDefault = true)
                )
            }
            convertWorkspacesToGroups()
            folderDao.deleteEmptyFolders()
            selectMostRecentTab()
        }
        viewModelScope.launch {
            startup.join()
            // Startup closures need their Undo notice to reach the first browser screen.
            _events.subscriptionCount.first { it > 0 }
            prefs.observe(PrefKeys.CLOSE_INACTIVE_TABS, CloseInactiveTabs.NEVER.pref).asFlow()
                .distinctUntilChanged().collect { value ->
                    val list = tabDao.getTabsByWorkspace(DEFAULT_WORKSPACE_ID).first()
                    val ids = inactiveTabIds(list, _currentTabId.value, CloseInactiveTabs.fromPref(value), System.currentTimeMillis()) - playingSessionIds()
                    closeTabsInternal(ids, normalTabs = list, inactive = true)?.join()
                }
        }
        viewModelScope.launch {
            // If the selected tab disappears from the database (closed elsewhere) fall back to another one.
            tabs.collect { list ->
                val current = _currentTabId.value
                if (current != null && _privateTabs.value.none { it.id == current } &&
                    list.none { it.id == current } && !autoSelectOnLoad &&
                    tabDao.getTab(current).first() == null
                ) {
                    showTab(list.maxByOrNull { it.lastAccessed })
                }
            }
        }
    }

    private fun <T> prefState(key: String, default: T): StateFlow<T> =
        prefs.observe(key, default).asFlow().stateIn(viewModelScope, SharingStarted.Eagerly, default)

    private suspend fun selectMostRecentTab() {
        val list = tabDao.getTabsByWorkspace(DEFAULT_WORKSPACE_ID).first()
        showTab(list.maxByOrNull { it.lastAccessed })
        autoSelectOnLoad = false
    }

    // ---------------------------------------------------------------------------------------------------------
    // Tabs
    // ---------------------------------------------------------------------------------------------------------

    private fun openTab(tabId: String?): Tab? = findOpenTab(tabs.value, _privateTabs.value, tabId)

    private fun normalTab(tabId: String): Tab? = tabs.value.firstOrNull { it.id == tabId && !it.isIncognito }

    /** Tabs that may join a group: normal and not pinned (a pinned tab belongs to the pinned section). */
    private fun normalIds(ids: Set<String>): Set<String> =
        tabs.value.filter { it.id in ids && !it.isIncognito && !it.isPinned }.mapTo(HashSet()) { it.id }

    private fun updatePrivateTab(tabId: String, change: (Tab) -> Tab) {
        _privateTabs.update { list -> list.map { if (it.id == tabId) change(it) else it } }
    }

    fun currentTab(): Tab? = openTab(_currentTabId.value)

    /** Loads [url] in the current tab, or in a new one when the new-tab page shows no tab. */
    fun loadUrl(url: String) {
        val tab = currentTab()
        if (tab == null) {
            createNewTab(url)
        } else {
            if (tab.url == NEW_TAB_URL && tab.id !in sessions && tab.id !in savedStates) {
                downloadTabCandidates.add(tab.id)
            } else {
                downloadTabCandidates.remove(tab.id)
            }
            val session = sessionFor(tab)
            if (_currentSession.value !== session) {
                session.setVisible(true)
                _currentSession.value = session
            }
            session.loadUrl(url)
        }
    }

    /** A link or text from another app. Reads the engine setting directly: the StateFlows hold defaults until DataStore loads on a cold start. */
    fun openIncoming(target: IncomingTarget) {
        when (target) {
            is IncomingTarget.Open -> createNewTab(target.url)
            is IncomingTarget.Search -> viewModelScope.launch {
                // The passcode is never searched (the address bar treats it the same way).
                val passcode = privatePasscode
                if (withContext(Dispatchers.IO) { passcodeMatchesCached(target.text, passcode) }) return@launch
                val engine = SearchEngine.fromPref(prefs.get(PrefKeys.SEARCH_ENGINE, "duckduckgo"))
                val template = prefs.get(PrefKeys.SEARCH_CUSTOM_TEMPLATE, "")
                createNewTab(searchUrl(target.text, engine, template))
            }
            IncomingTarget.Ignore -> Unit
        }
    }

    fun createNewTab(
        url: String = NEW_TAB_URL,
        select: Boolean = true,
        isPrivate: Boolean = false,
        announce: Boolean = false,
        afterTabId: String? = null,
        onCreated: () -> Unit = {},
    ) {
        viewModelScope.launch {
            startup.join()
            if (isPrivate && privateHidden.value) return@launch
            val tab = tabWrites.withLock {
                val list = if (isPrivate) _privateTabs.value else tabDao.getTabsByWorkspace(DEFAULT_WORKSPACE_ID).first()
                val anchor = list.firstOrNull { it.id == afterTabId }
                val insertion = anchor?.let { list.indexOf(it) + 1 } ?: list.size
                val newTab = Tab(
                    workspaceId = DEFAULT_WORKSPACE_ID,
                    parentId = anchor?.parentId,
                    url = url,
                    title = if (url == NEW_TAB_URL) { if (isPrivate) "New private tab" else "New tab" } else displayHost(url),
                    isIncognito = isPrivate,
                    sortOrder = insertion,
                )
                val ordered = list.toMutableList().apply { add(insertion, newTab) }
                if (isPrivate) {
                    _privateTabs.value = ordered.mapIndexed { i, t -> t.copy(sortOrder = i) }
                } else db.withTransaction {
                    ordered.forEachIndexed { i, t ->
                        if (t.id == newTab.id) tabDao.insertTab(t.copy(sortOrder = i))
                        else if (t.sortOrder != i) tabDao.updateTabOrder(t.id, i)
                    }
                }
                newTab
            }
            if (url != NEW_TAB_URL) downloadTabCandidates.add(tab.id)
            previousTabs[tab.id] = _currentTabId.value
            if (select) {
                showTab(tab)
                if (url == NEW_TAB_URL) _events.tryEmit(BrowserEvent.FocusAddress)
            }
            if (announce && !(isPrivate && privateHidden.value)) _events.tryEmit(BrowserEvent.TabOpened(tab.id, isPrivate))
            onCreated()
        }
    }

    fun selectTab(tabId: String) {
        val tab = openTab(tabId) ?: return
        if (tab.isIncognito && privateHidden.value) return
        showTab(tab)
    }

    private fun showTab(tab: Tab?) {
        if (tab?.isIncognito == true && privateHidden.value) {
            showTab(null)
            return
        }
        if (_currentTabId.value != tab?.id) { closeFind(); dismissLinkContext() }
        val previous = _currentTabId.value?.let { sessions[it] }
        val next = tab?.let { t ->
            // A new-tab page needs no engine session until something loads in it.
            if (t.url == NEW_TAB_URL && t.id !in sessions && t.id !in savedStates) null else sessionFor(t)
        }
        if (previous !== next) {
            previous?.setVisible(false)
            next?.setVisible(true)
        }
        _currentTabId.value = tab?.id
        refreshPagePrompt()
        _currentSession.value = next
        if (_fullscreen.value) _fullscreen.value = false
        tab?.let { t ->
            val now = System.currentTimeMillis()
            if (t.isIncognito) updatePrivateTab(t.id) { it.copy(lastAccessed = now) }
            else viewModelScope.launch { tabDao.updateLastAccessed(t.id, now) }
        }
        trimSessions()
    }

    fun closeTab(tabId: String) = closeTabs(setOf(tabId))

    /** Closes the shown mode; the tray can show a different mode from the current page. */
    fun closeAllTabs(isPrivate: Boolean = currentTab()?.isIncognito == true) =
        closeTabs(closeAllIds(if (isPrivate) _privateTabs.value else tabs.value, isPrivate))

    /** Browsing-data deletion: no Undo, no close event, and private tabs remain in memory. */
    fun deleteAllNormalTabs(onDone: (Boolean) -> Unit) {
        // Invalidate Undo immediately, including a previous batch whose rows have already been deleted.
        val pendingThumbnails = (lastClosed.map { it.first } + _recentlyClosed.value)
            .filterNot { it.isIncognito }.map { it.id }
        lastClosed = emptyList()
        _recentlyClosed.value = emptyList()
        recentlyClosedStates.clear()
        viewModelScope.launch {
            val success = try {
                startup.join()
                val closing = db.withTransaction {
                    tabDao.allTabs().filterNot { it.isIncognito }.also { tabs ->
                        tabs.forEach { tabDao.deleteTab(it.id) }
                    }
                }
                val privateIds = _privateTabs.value.mapTo(HashSet()) { it.id }
                val ids = (closing.map { it.id } + sessions.keys + savedStates.keys + pendingThumbnails)
                    .filterNot { it in privateIds }.toSet()
                // Always return to the empty normal new-tab page, even if a private tab was selected.
                showTab(null)
                ids.forEach { id ->
                    downloadTabCandidates.remove(id)
                    previousTabs.remove(id)
                    sitePermissions.remove(id)
                    sessions.remove(id)?.destroy()
                    savedStates.remove(id)
                }
                runtime.update { it - ids }
                // Try every picture even if one file cannot be removed.
                ids.map { thumbnails.delete(it) }.all { it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onDone(success)
        }
    }

    /** Closes [ids]; one Undo restores all of them with their history. */
    fun closeTabs(ids: Set<String>) {
        // Pinned tabs never close from here: unpin first. Deleting browsing data is the one path that closes them.
        val pinned = tabs.value.filter { it.id in ids && it.isPinned }
        if (pinned.isEmpty()) { closeTabsInternal(ids); return }
        val allowed = closableIds(tabs.value, ids)
        if (allowed.isEmpty()) _events.tryEmit(BrowserEvent.PinnedStayPut(pinned.mapTo(HashSet()) { it.id }))
        else closeTabsInternal(allowed, pinnedKept = pinned.size)
    }

    private fun closeTabsInternal(
        ids: Set<String>,
        rememberClosed: Boolean = true,
        returnToPrevious: Boolean = false,
        justOpened: Tab? = null,
        normalTabs: List<Tab>? = null,
        inactive: Boolean = false,
        pinnedKept: Int = 0,
    ): Job? {
        // A cached download can finish before Room's tab-list flow observes the new insert.
        val normal = (normalTabs ?: tabs.value).let { list ->
            if (justOpened != null && !justOpened.isIncognito && list.none { it.id == justOpened.id }) list + justOpened else list
        }
        val privateList = _privateTabs.value
        val list = normal + privateList
        val closing = list.filter { it.id in ids }
        if (closing.isEmpty()) return null
        val currentId = _currentTabId.value
        val previous = if (returnToPrevious) openTab(currentId?.let { previousTabs[it] })?.takeUnless { it.id in ids } else null
        val next = previous ?: tabAfterClosing(normal, privateList, currentId, ids,
            !returnToPrevious && closeBehavior.value == "select_next")
        if (rememberClosed) {
            val old = lastClosed.map { it.first } + _recentlyClosed.value
            lastClosed = closing.map { tab -> tab to (sessions[tab.id]?.saveState() ?: savedStates[tab.id]) }
            _recentlyClosed.value = recentlyClosedTabs(_recentlyClosed.value, closing)
            val retained = _recentlyClosed.value.mapTo(HashSet()) { it.id }
            recentlyClosedStates.keys.retainAll(retained)
            lastClosed.filter { it.first.id in retained }.forEach { (tab, state) -> recentlyClosedStates[tab.id] = state }
            val undoIds = lastClosed.mapTo(HashSet()) { it.first.id }
            old.distinctBy { it.id }.filter { !it.isIncognito && it.id !in retained && it.id !in undoIds }.forEach { tab ->
                viewModelScope.launch { thumbnails.delete(tab.id) }
            }
        }
        val remainingPrivate = privateList.filterNot { it.id in ids }
        _privateTabs.value = remainingPrivate
        // Keep the jar before destroying the last live private session. Do not load a hidden page just for this.
        if (privateCookieKeeper == null && needsPrivateCookieKeeper(
                privateList.mapTo(HashSet()) { it.id }, remainingPrivate.mapTo(HashSet()) { it.id }, sessions.keys,
            )
        ) privateCookieKeeper = ZenGeckoSession(getApplication(), tabId = "private-cookie-keeper", isIncognito = true)
        closing.forEach { tab ->
            downloadTabCandidates.remove(tab.id)
            previousTabs.remove(tab.id)
            sitePermissions.remove(tab.id)
            sessions.remove(tab.id)?.destroy()
            savedStates.remove(tab.id)
        }
        if (remainingPrivate.isEmpty()) {
            privateCookieKeeper?.destroy()
            privateCookieKeeper = null
        }
        runtime.update { it - ids }

        if (currentId != null && currentId in ids) {
            showTab(next)
        }
        val persistent = closing.filterNot { it.isIncognito }
        val deletion = if (persistent.isNotEmpty()) viewModelScope.launch {
            tabWrites.withLock { db.withTransaction { persistent.forEach { tabDao.deleteTab(it.id) } } }
        } else null
        if (rememberClosed && !(privateHidden.value && closing.any { it.isIncognito })) _events.tryEmit(
            if (inactive) BrowserEvent.InactiveTabsClosed(closing.size)
            else if (closing.size == 1 && pinnedKept == 0) BrowserEvent.TabClosed(closing.single().title)
            else BrowserEvent.TabsClosed(closing.size, pinnedKept)
        )
        return deletion
    }

    /** Restore a chosen recent normal tab, or Undo the last batch (including private tabs). */
    fun restoreClosedTab(tabId: String? = null) {
        val batch = if (tabId == null) lastClosed else _recentlyClosed.value.firstOrNull { it.id == tabId }
            ?.let { listOf(it to recentlyClosedStates[it.id]) }.orEmpty()
        if (batch.isEmpty()) return
        val ids = batch.mapTo(HashSet()) { it.first.id }
        lastClosed = lastClosed.filterNot { it.first.id in ids }
        _recentlyClosed.update { list -> list.filterNot { it.id in ids } }
        ids.forEach { recentlyClosedStates.remove(it) }
        viewModelScope.launch {
            val restored = batch.map { (tab, state) ->
                state?.let { savedStates[tab.id] = it }
                tab.copy(workspaceId = DEFAULT_WORKSPACE_ID)
            }
            _privateTabs.update { (it + restored.filter { tab -> tab.isIncognito }).sortedBy { tab -> tab.sortOrder } }
            val persistent = restored.filterNot { it.isIncognito }
            if (persistent.isNotEmpty()) tabWrites.withLock {
                db.withTransaction { persistent.forEach { tabDao.insertTab(it) } }
            }
            // A single tab comes back on screen, as before; after "Close all" the one that was showing does.
            val show = restored.singleOrNull() ?: restored.maxByOrNull { it.lastAccessed }
            show?.let { showTab(it.copy(lastAccessed = System.currentTimeMillis())) }
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Thumbnails (tab manager grid)
    // ---------------------------------------------------------------------------------------------------------

    val thumbnailVersions: StateFlow<Map<String, Long>> get() = thumbnails.versions

    suspend fun thumbnail(tabId: String) = normalTab(tabId)?.let { thumbnails.load(it.id) }

    /** Pictures the tab on screen, like Firefox does when the tab counter is tapped or a page finishes loading. */
    fun captureThumbnail() {
        val tab = currentTab()?.takeUnless { it.isIncognito } ?: return
        val tabId = tab.id
        val session = _currentSession.value ?: return
        // A tab being restored passes through about:blank first; picturing that would replace the real page.
        val url = session.getUrl()
        if (url.isNullOrEmpty() || url == "about:blank") return
        session.captureBitmap { bitmap ->
            if (bitmap != null && normalTab(tabId) != null && sessions[tabId] === session) {
                viewModelScope.launch { thumbnails.save(tabId, bitmap) }
            }
        }
    }

    fun duplicateTab(tabId: String) {
        val tab = normalTab(tabId) ?: return
        createNewTab(sessions[tabId]?.getUrl() ?: tab.url)
    }

    /**
     * Pins or unpins a normal tab. Pinned tabs sit first and leave their group ([withPinned]). [announce] shows the
     * snackbar; [undoable] adds Undo. [regroupId] puts an unpinned tab back in the group it was taken from.
     */
    fun setPinned(
        tabId: String, pinned: Boolean, announce: Boolean = true, undoable: Boolean = false,
        regroupId: String? = null, restoreOrder: List<String> = emptyList(),
    ) {
        if (tabs.value.none { it.id == tabId && !it.isIncognito }) return
        viewModelScope.launch {
            // Under the write lock, from the database: two quick taps each see the other's result, not a stale list.
            val event = tabWrites.withLock {
                db.withTransaction {
                    val list = freshNormalTabs()
                    val tab = list.firstOrNull { it.id == tabId } ?: return@withTransaction null
                    if (tab.isPinned == pinned) return@withTransaction null
                    val ordered = if (restoreOrder.isEmpty()) withPinned(list, tabId, pinned)
                    else list.sortedBy { t -> restoreOrder.indexOf(t.id).let { if (it < 0) Int.MAX_VALUE else it } }
                    val group = if (pinned) groups.value.firstOrNull { it.id == tab.parentId } else null
                    tabDao.setTabPinned(tabId, pinned)
                    if (pinned) tabDao.setTabParent(tabId, null)
                    else if (regroupId != null && groups.value.any { it.id == regroupId }) tabDao.setTabParent(tabId, regroupId)
                    ordered.forEachIndexed { i, t -> tabDao.updateTabOrder(t.id, i) }
                    BrowserEvent.PinChanged(
                        tabId, tab.title.ifBlank { displayHost(tab.url) }, pinned, group?.id, group?.title,
                        undoable || group != null, list.map { it.id },
                    )
                }
            }
            if (announce && event != null) _events.tryEmit(event)
        }
    }

    /** Normal tabs as stored, in tab manager order (pinned first). Call inside the write lock. */
    private suspend fun freshNormalTabs(): List<Tab> = pinnedFirst(
        tabDao.allTabs().filter { !it.isIncognito && it.workspaceId == DEFAULT_WORKSPACE_ID }
            .sortedWith(compareBy<Tab> { it.sortOrder }.thenByDescending { it.lastAccessed }),
    )

    /** Unpins every pinned tab in [ids] in one write (selection mode); the first selected stays the first unpinned. */
    fun unpinTabs(ids: Set<String>) {
        if (tabs.value.none { it.id in ids && it.isPinned }) return
        viewModelScope.launch {
            val count = tabWrites.withLock {
                db.withTransaction {
                    var list = freshNormalTabs()
                    val targets = list.filter { it.id in ids && it.isPinned }.map { it.id }
                    targets.reversed().forEach { list = withPinned(list, it, false) }
                    targets.forEach { tabDao.setTabPinned(it, false) }
                    if (targets.isNotEmpty()) list.forEachIndexed { i, t -> tabDao.updateTabOrder(t.id, i) }
                    targets.size
                }
            }
            if (count > 0) _events.tryEmit(BrowserEvent.Message(
                getApplication<Application>().resources.getQuantityString(R.plurals.tabs_unpinned_count, count, count)))
        }
    }

    /** Undo for the pin snackbar: the opposite change, quietly, back in the group it left. */
    fun undoPin(event: BrowserEvent.PinChanged) =
        setPinned(
            event.tabId, !event.pinned, announce = false,
            regroupId = if (event.pinned) event.groupId else null, restoreOrder = event.previousOrder,
        )

    /** Moves [tabId] to [targetId]'s position within the same section (pinned or not). */
    fun moveTab(tabId: String, targetId: String) {
        val list = tabs.value.filterNot { it.isIncognito }
        val dragged = list.firstOrNull { it.id == tabId } ?: return
        val target = list.firstOrNull { it.id == targetId } ?: return
        if (dragged.isPinned != target.isPinned || tabId == targetId) return
        val ordered = reorderedTabs(list, dragged, target)
        // One transaction, so the list observes a single reordering instead of one emission per row.
        viewModelScope.launch { db.withTransaction { ordered.forEachIndexed { i, t -> tabDao.updateTabOrder(t.id, i) } } }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Tab groups (Firefox-style; see TabGroups.kt)
    // ---------------------------------------------------------------------------------------------------------

    /** Puts [tabIds] in a new group. Firefox names it "Group N" unless the user typed a name. */
    fun createGroup(name: String, color: GroupColor, tabIds: Set<String>) {
        val ids = normalIds(tabIds)
        if (ids.isEmpty()) return
        val clean = name.trim().ifEmpty { nextGroupName(groups.value) }
        viewModelScope.launch {
            val group = TabFolder(
                workspaceId = DEFAULT_WORKSPACE_ID,
                title = clean,
                color = color.name,
                sortOrder = (groups.value.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            )
            db.withTransaction {
                folderDao.insertFolder(group)
                tabDao.setTabsParent(ids.toList(), group.id)
            }
            _events.tryEmit(BrowserEvent.Message(if (ids.size == 1) "Added to $clean" else "${ids.size} tabs added to $clean"))
        }
    }

    fun addToGroup(tabIds: Set<String>, groupId: String) {
        val ids = normalIds(tabIds)
        if (ids.isEmpty()) return
        val group = groups.value.firstOrNull { it.id == groupId } ?: return
        viewModelScope.launch {
            tabDao.setTabsParent(ids.toList(), groupId)
            _events.tryEmit(BrowserEvent.Message("Added to ${group.title}"))
        }
    }

    fun removeFromGroup(tabId: String) {
        if (normalTab(tabId) == null) return
        viewModelScope.launch { tabDao.setTabParent(tabId, null) }
    }

    fun editGroup(groupId: String, name: String, color: GroupColor) {
        if (groups.value.none { it.id == groupId }) return
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch { folderDao.setFolderInfo(groupId, clean, color.name) }
    }

    /** Keeps the tabs, without the group. */
    fun ungroup(groupId: String) {
        if (groups.value.none { it.id == groupId }) return
        viewModelScope.launch {
            db.withTransaction {
                tabDao.clearGroup(groupId)
                folderDao.deleteFolder(groupId)
            }
        }
    }

    /**
     * Closes the group's tabs, with Undo. The group row stays until the next start, so Undo brings the group back
     * with them; until then a group without tabs simply isn't shown.
     */
    fun deleteGroup(groupId: String) {
        closeTabs(tabs.value.filter { it.parentId == groupId }.mapTo(HashSet()) { it.id })
    }

    /** One-time move from workspaces to tab groups; does nothing once every tab is in the default list. */
    private suspend fun convertWorkspacesToGroups() {
        val plan = planGroupConversion(
            tabs = tabDao.allTabs(),
            workspaces = workspaceDao.getAllWorkspaces().first(),
            defaultId = DEFAULT_WORKSPACE_ID,
            newId = { java.util.UUID.randomUUID().toString() },
        )
        if (plan.isEmpty) return
        db.withTransaction {
            plan.groups.forEach { folderDao.insertFolder(it) }
            plan.moves.forEach { move ->
                tabDao.moveTabToWorkspace(move.tabId, DEFAULT_WORKSPACE_ID)
                tabDao.setTabParent(move.tabId, move.groupId)
                tabDao.updateTabOrder(move.tabId, move.sortOrder)
            }
            plan.workspacesToDelete.forEach { workspaceDao.deleteWorkspace(it) }
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Page actions
    // ---------------------------------------------------------------------------------------------------------

    fun goBack() = _currentSession.value?.goBack()
    fun goForward() = _currentSession.value?.goForward()
    fun reload() = _currentSession.value?.reload()
    fun stop() = _currentSession.value?.stop()
    fun exitFullscreen() = _currentSession.value?.session?.exitFullScreen()
    fun toggleReaderView() { _currentSession.value?.toggleReaderView() }

    fun currentUrl(): String? = currentTab()?.let { sessions[it.id]?.getUrl() ?: it.url }?.takeUnless { it == NEW_TAB_URL }

    fun toggleBookmark() {
        val url = currentUrl() ?: return
        val title = currentTab()?.title?.ifBlank { displayHost(url) } ?: displayHost(url)
        viewModelScope.launch {
            bookmarkWrites.withLock {
                val existing = bookmarkDao.get(url)
                val bookmark = existing ?: Bookmark(url, title, System.currentTimeMillis())
                if (existing == null) bookmarkDao.add(bookmark) else bookmarkDao.delete(url)
                _events.emit(BrowserEvent.BookmarkChanged(bookmark, added = existing == null))
            }
        }
    }

    fun undoBookmark(change: BrowserEvent.BookmarkChanged) {
        viewModelScope.launch {
            bookmarkWrites.withLock {
                if (change.added) bookmarkDao.delete(change.bookmark.url) else bookmarkDao.add(change.bookmark)
            }
        }
    }

    fun toggleDesktopMode() {
        val tab = currentTab() ?: return
        val session = sessions[tab.id] ?: return
        val enabled = !session.isDesktopMode()
        session.setDesktopMode(enabled)
        updateRuntime(tab.id) { it.copy(desktopMode = enabled) }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Sessions
    // ---------------------------------------------------------------------------------------------------------

    private fun sessionFor(tab: Tab): ZenGeckoSession {
        sessions[tab.id]?.let { return it }
        val session = ZenGeckoSession(
            context = getApplication(),
            tabId = tab.id,
            isIncognito = tab.isIncognito,
            userAgent = tab.userAgent,
            historyRecorder = historyRecorder.takeUnless { tab.isIncognito },
            sitePermissions = sitePermissions.getOrPut(tab.id) { SitePermissionState() },
        )
        session.setBrowserVisible(browserVisible)
        if (tab.isIncognito) {
            // The new private session is open before the temporary cookie keeper closes.
            privateCookieKeeper?.destroy()
            privateCookieKeeper = null
        }
        session.navigationListener = listenerFor(tab)
        session.selectionSearchListener = { text ->
            if (_currentTabId.value == tab.id) {
                selectionSearchUrl(text, searchEngine.value, searchCustomTemplate.value)?.let { url ->
                    createNewTab(url, isPrivate = tab.isIncognito, afterTabId = tab.id)
                }
            }
        }
        session.contentListener = object : ZenGeckoSession.ContentListener {
            override fun onFullscreenChange(fullscreen: Boolean) {
                if (_currentTabId.value == tab.id) _fullscreen.value = fullscreen
            }

            override fun onContextMenu(context: LinkContext) {
                if (_currentTabId.value == tab.id) _linkContext.value = context
            }
            override fun onPermissionBlocked(host: String, permission: SitePermission, page: Long) {
                val state = sitePermissions[tab.id] ?: return
                if (_currentTabId.value == tab.id && state.shouldNotify(host, permission))
                    _events.tryEmit(BrowserEvent.PermissionBlocked(PermissionNotice(tab.id, host, permission, page)))
            }
            override fun onAndroidPermissionsRequest(permissions: List<String>, result: (Boolean) -> Unit) {
                if (_currentTabId.value != tab.id) { result(false); return }
                val page = sitePermissions[tab.id]?.page
                requestAndroid(permissions) { granted ->
                    result(_currentTabId.value == tab.id && sitePermissions[tab.id]?.page == page && permissions.all { granted[it] == true })
                }
            }
            override fun onDownloadFailed() { _events.tryEmit(BrowserEvent.Message("Download failed")) }
        }
        session.promptListener = object : ZenGeckoSession.PromptListener {
            override fun onPrompt(prompt: PagePrompt) {
                pendingPagePrompts[tab.id] = pendingPagePrompts[tab.id].orEmpty() + prompt
                refreshPagePrompt()
            }

            override fun onPromptDismissed(prompt: PagePrompt) {
                val remaining = pendingPagePrompts[tab.id].orEmpty().filterNot { it === prompt }
                if (remaining.isEmpty()) pendingPagePrompts.remove(tab.id) else pendingPagePrompts[tab.id] = remaining
                refreshPagePrompt()
            }

            override fun onPromptUpdated(previous: PagePrompt, updated: PagePrompt) {
                pendingPagePrompts[tab.id] = pendingPagePrompts[tab.id].orEmpty().map { if (it === previous) updated else it }
                refreshPagePrompt()
            }
        }
        session.progressListener = object : ZenGeckoSession.ProgressListener {
            override fun onProgress(progress: Float) {
                updateRuntime(tab.id) { if (it.progress == null) it else it.copy(progress = progress.toInt().coerceIn(0, 100)) }
            }
        }
        session.downloadListener = object : ZenGeckoSession.DownloadListener {
            override fun onDownloadRequest(request: WebResponse, fromNavigation: Boolean) {
                offerDownload(tab, session, request, fromNavigation)
            }
        }
        sessions[tab.id] = session
        val saved = savedStates.remove(tab.id)
        when {
            saved != null -> session.restoreState(saved)
            tab.url != NEW_TAB_URL -> session.loadUrl(tab.url)
        }
        return session
    }

    // Capture the mode too: late callbacks after a private tab closes must never fall through to Room.
    private fun listenerFor(tab: Tab) = object : ZenGeckoSession.NavigationListener {
        private val tabId = tab.id
        private var lastUrl: String? = null

        override fun onLocationChange(url: String) {
            lastUrl = url
            val now = System.currentTimeMillis()
            if (tab.isIncognito) updatePrivateTab(tabId) { it.copy(url = url, lastAccessed = now) }
            else viewModelScope.launch { tabDao.setTabUrl(tabId, url, now) }
        }

        override fun onTitleChange(title: String) {
            // A page without a <title> must not keep the previous page's title.
            val shown = tabTitleFor(title, lastUrl) ?: return
            if (tab.isIncognito) updatePrivateTab(tabId) { it.copy(title = shown) }
            else viewModelScope.launch { tabDao.setTabTitle(tabId, shown) }
        }

        override fun onLoadRequest(request: GeckoSession.NavigationDelegate.LoadRequest): Boolean {
            return when (classifyLink(request.uri)) {
                LinkTarget.WEB -> false
                LinkTarget.BLOCKED -> true
                LinkTarget.EXTERNAL_APP -> {
                    // Only a tap by the user may leave the browser; pages can't launch apps on their own.
                    if (request.hasUserGesture && _currentTabId.value == tabId) {
                        val link = externalLinkFor(request.uri)
                        viewModelScope.launch {
                            val setting = OpenLinksInApps.fromPref(prefs.get(PrefKeys.OPEN_LINKS_IN_APPS, OpenLinksInApps.ASK.pref))
                            when (val decision = decideAppLink(
                                setting, request.hasUserGesture, _currentTabId.value == tabId,
                                link?.fallbackUrl, link?.intent?.dataString,
                            )) {
                                AppLinkDecision.Ignore -> Unit
                                AppLinkDecision.Ask, AppLinkDecision.OpenApp -> if (link != null) {
                                    val host = currentTab()?.url?.let(::displayHost).orEmpty()
                                    _events.emit(BrowserEvent.OpenExternal(link, host, ask = decision == AppLinkDecision.Ask))
                                }
                                is AppLinkDecision.LoadWeb -> sessions[tabId]?.loadUrl(decision.url)
                                AppLinkDecision.NoWebPage -> _events.emit(BrowserEvent.Message("No web page for this link"))
                            }
                        }
                    }
                    true
                }
            }
        }

        override fun onPageStart(url: String) {
            if (_currentTabId.value == tabId) {
                dismissLinkContext()
                if (_findOpen.value) closeFind()
            }
            updateRuntime(tabId) { it.copy(progress = 0, security = null) }
        }

        override fun onPageStop(success: Boolean) {
            updateRuntime(tabId) { it.copy(progress = null) }
            // Refresh the tab manager picture once the page has had a moment to paint.
            if (success && !tab.isIncognito) viewModelScope.launch {
                delay(THUMBNAIL_DELAY_MS)
                if (_currentTabId.value == tabId) captureThumbnail()
            }
        }

        override fun onHistoryChange(canGoBack: Boolean, canGoForward: Boolean) {
            updateRuntime(tabId) { it.copy(canGoBack = canGoBack || it.readerView, canGoForward = canGoForward) }
        }

        override fun onReaderChange(readerable: Boolean, active: Boolean) {
            updateRuntime(tabId) { it.copy(readerable = readerable, readerView = active,
                canGoBack = active || sessions[tabId]?.canGoBack() == true) }
        }

        override fun onReaderFailed() {
            if (_currentTabId.value == tabId) _events.tryEmit(BrowserEvent.Message("This page can't be shown in reader view"))
        }

        override fun onFirstContentfulPaint() {
            updateRuntime(tabId) { it.copy(hasShownPage = true) }
            downloadTabCandidates.remove(tabId)
        }

        override fun onLoadFailed(failed: Boolean) {
            updateRuntime(tabId) { it.copy(failed = failed) }
        }

        override fun onSecurityChange(security: SiteSecurity) {
            updateRuntime(tabId) { it.copy(security = security) }
        }

        override fun onTrackersBlocked(count: Int) {
            updateRuntime(tabId) { it.copy(trackersBlocked = count) }
        }

        override fun onCrashChange(crashed: Boolean) {
            updateRuntime(tabId) { it.copy(crashed = crashed) }
        }
    }

    private inline fun updateRuntime(tabId: String, crossinline change: (TabRuntime) -> TabRuntime) {
        runtime.update { map -> map + (tabId to change(map[tabId] ?: TabRuntime())) }
    }

    private fun playingSessionIds(): Set<String> = sessions.entries.filter { it.value.isPlayingMedia }.mapTo(HashSet()) { it.key }

    /** Suspends the least recently used hidden sessions beyond the memory budget, excluding playback. */
    private fun trimSessions() {
        val current = _currentTabId.value
        val excess = sessions.size - maxLiveSessions
        if (excess <= 0) return
        suspendableSessionIds(sessions.keys.toList(), current, _privateTabs.value.mapTo(HashSet()) { it.id }, playingSessionIds())
            .filterNot { it in pendingPagePrompts }
            .take(excess).forEach { id ->
                val session = sessions.remove(id) ?: return@forEach
                session.saveState()?.let { savedStates[id] = it }
                session.destroy()
                runtime.update { map -> map[id]?.let { map + (id to it.copy(progress = null)) } ?: map }
            }
    }

    fun trimThumbnails() = thumbnails.trimMemory()

    /** Keep playback, the visible session, and a private cookie keeper through memory pressure. */
    fun onTrimMemory() {
        val current = _currentTabId.value
        suspendableSessionIds(sessions.keys.toList(), current, _privateTabs.value.mapTo(HashSet()) { it.id }, playingSessionIds())
            .filterNot { it in pendingPagePrompts }.forEach { id ->
                sessions.remove(id)?.let { session ->
                    session.saveState()?.let { savedStates[id] = it }
                    session.destroy()
                }
            }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Downloads
    // ---------------------------------------------------------------------------------------------------------

    private fun offerDownload(tab: Tab, session: ZenGeckoSession, response: WebResponse, fromNavigation: Boolean) {
        val tabId = tab.id
        val body = response.body
        if (body == null) {
            _events.tryEmit(BrowserEvent.Message("Download failed"))
            return
        }
        val headers = response.headers
        fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        val name = resolveDownloadName(response.uri, header("Content-Disposition"), header("Content-Type"), Downloads.mimeLookup)
        val size = header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
        val offer = DownloadOffer(Downloads.newId(), name.fileName, name.mimeType, size, body)
        // A newer download replaces an unanswered prompt; the old response is dropped.
        _downloadOffer.getAndUpdate { offer }?.discard()
        if (sessions[tabId] === session && shouldCloseDownloadTab(
                openedForUrl = tabId in downloadTabCandidates,
                canGoBack = session.canGoBack(),
                hasShownPage = runtime.value[tabId]?.hasShownPage == true,
                fromNavigation = fromNavigation,
            )
        ) {
            // The response belongs to the offer now; don't add an empty download tab to Recently closed.
            closeTabsInternal(setOf(tabId), rememberClosed = false, returnToPrevious = true, justOpened = tab)
        }
    }

    /** The user tapped Download: stream the response to the Downloads folder. */
    fun confirmDownload() {
        val offer = _downloadOffer.getAndUpdate { null } ?: return
        Downloads.start(getApplication(), offer)
        _events.tryEmit(BrowserEvent.Message("Downloading ${offer.fileName}…"))
    }

    fun cancelDownload() {
        _downloadOffer.getAndUpdate { null }?.discard()
    }

    override fun onCleared() {
        super.onCleared()
        cancelDownload()
        sessions.values.forEach { it.destroy() }
        sessions.clear()
        sitePermissions.clear()
        androidRequests.clear()
        _androidPermissionRequest.value = null
        pendingPagePrompts.clear()
        _launchedPagePrompt.value = null
        refreshPagePrompt()
        privateCookieKeeper?.destroy()
        privateCookieKeeper = null
    }
}

/** The visible new-tab page counts as one even before a persistent tab exists. Saved blank tabs count normally. */
internal fun visibleTabCount(tabs: List<Tab>): Int = tabs.size.coerceAtLeast(1)

/** The page's title, or its host when the page has none; null when there's nothing to show yet. */
internal fun tabTitleFor(title: String, url: String?): String? = when {
    title.isNotBlank() -> title
    url.isNullOrBlank() -> null
    else -> displayHost(url).ifBlank { null }
}

/** Normal metadata only, retained until process death even if the browser activity is finished and reopened. */
private object RecentlyClosedStore {
    val tabs = MutableStateFlow<List<Tab>>(emptyList())
    val states = mutableMapOf<String, GeckoSession.SessionState?>()
}

/** Newest close batch first; within a batch, the most recently used tab first. Private metadata never enters it. */
internal fun recentlyClosedTabs(previous: List<Tab>, closing: List<Tab>): List<Tab> =
    (closing.sortedByDescending { it.lastAccessed } + previous).filterNot { it.isIncognito }.distinctBy { it.id }.take(10)

/** Only a fresh tab's initial document download may remove the tab; explicit Save link/image never does. */
internal fun shouldCloseDownloadTab(
    openedForUrl: Boolean,
    canGoBack: Boolean,
    hasShownPage: Boolean,
    fromNavigation: Boolean,
): Boolean = openedForUrl && !canGoBack && !hasShownPage && fromNavigation

/**
 * Sidebar order after dragging [dragged] onto [target]: the tab takes the target's place within its own section
 * (pinned tabs stay above the others). Pure, so it is unit-tested.
 */
fun reorderedTabs(list: List<Tab>, dragged: Tab, target: Tab): List<Tab> {
    if (dragged.isPinned != target.isPinned || dragged.id == target.id) return list
    val section = list.filter { it.isPinned == dragged.isPinned }.toMutableList()
    val to = section.indexOfFirst { it.id == target.id }
    section.removeAll { it.id == dragged.id }
    section.add(to.coerceIn(0, section.size), dragged)
    val pinned = if (dragged.isPinned) section else list.filter { it.isPinned }
    val others = if (dragged.isPinned) list.filter { !it.isPinned } else section
    return pinned + others
}
