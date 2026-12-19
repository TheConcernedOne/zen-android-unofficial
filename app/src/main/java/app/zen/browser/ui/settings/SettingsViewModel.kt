/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import app.zen.browser.ZenBrowserApp
import app.zen.browser.db.ZenDatabase
import app.zen.browser.gecko.CookiePolicy
import app.zen.browser.gecko.EngineConfig
import app.zen.browser.gecko.TrackingProtection
import app.zen.browser.gecko.StoredSitePermissions
import app.zen.browser.gecko.groupStoredPermissions
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import app.zen.browser.prefs.PrefKeys
import app.zen.browser.prefs.CloseInactiveTabs
import app.zen.browser.prefs.OpenLinksInApps
import app.zen.browser.prefs.PASSCODE_UNREADABLE
import app.zen.browser.prefs.readPasscodeFailClosed
import app.zen.browser.prefs.PreferencesRepository
import app.zen.browser.ui.main.DEFAULT_WORKSPACE_ID
import app.zen.browser.ui.main.SearchEngine
import app.zen.browser.ui.main.ToolbarPosition
import app.zen.browser.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.StorageController
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Settings that the app actually honours. Every value here has a consumer: the engine ([EngineConfig]),
 * the theme, or the browser screen.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    application: Application,
    private val prefs: PreferencesRepository,
    private val database: ZenDatabase,
    val passwords: app.zen.browser.passwords.LoginRepository,
) : AndroidViewModel(application) {

    val extensionManager = getApplication<ZenBrowserApp>().let { app ->
        app.geckoRuntime
        app.extensions
    }

    val releaseUpdates = getApplication<ZenBrowserApp>().releaseUpdates
    val translations = getApplication<ZenBrowserApp>().translations
    val offerTranslation = state(PrefKeys.OFFER_TRANSLATION, true)
    private val _translationModels = MutableStateFlow<List<app.zen.browser.gecko.TranslationModel>>(emptyList())
    val translationModels = _translationModels.asStateFlow()
    private val _modelsBusy = MutableStateFlow(false)
    val modelsBusy = _modelsBusy.asStateFlow()
    private val _modelsError = MutableStateFlow<String?>(null)
    val modelsError = _modelsError.asStateFlow()

    fun refreshTranslationModels() = modelOperation { }
    fun deleteTranslationModel(code: String) = modelOperation { translations.deleteModel(code) }

    private fun modelOperation(action: suspend () -> Unit) {
        if (_modelsBusy.value || !translations.supported.value) return
        _modelsBusy.value = true
        _modelsError.value = null
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withTimeout(60_000) {
                    action()
                    _translationModels.value = translations.models()
                }
            } catch (cancelled: CancellationException) {
                if (cancelled is kotlinx.coroutines.TimeoutCancellationException) {
                    _modelsError.value = "Language model operation timed out. Try again."
                } else throw cancelled
            } catch (_: Exception) {
                _modelsError.value = "Couldn't load or delete language models. Check your connection and try again."
            } finally {
                _modelsBusy.value = false
            }
        }
    }
    val checkForUpdates = state(PrefKeys.CHECK_FOR_UPDATES, true)
    private val _sites = MutableStateFlow<List<StoredSitePermissions>>(emptyList())
    val sites = _sites.asStateFlow()
    private val _permissionsBusy = MutableStateFlow(false)
    val permissionsBusy = _permissionsBusy.asStateFlow()
    private val _permissionsError = MutableStateFlow<String?>(null)
    val permissionsError = _permissionsError.asStateFlow()
    private val storage get() = getApplication<ZenBrowserApp>().geckoRuntime.storageController

    fun refreshSitePermissions() = permissionOperation { }

    fun setSitePermission(permission: ContentPermission, value: Int) = permissionOperation {
        if (!permission.privateMode) storage.setPermission(permission, value)
    }

    /** Gecko's clear APIs remove records entirely, including tracking exceptions that reject VALUE_PROMPT. */
    fun resetSitePermissions(host: String? = null) = permissionOperation {
        if (host == null) storage.clearData(StorageController.ClearFlags.PERMISSIONS).awaitPermissions()
        else storage.clearDataFromHost(host, StorageController.ClearFlags.PERMISSIONS).awaitPermissions()
    }

    private fun permissionOperation(action: suspend () -> Unit) {
        if (_permissionsBusy.value) return
        _permissionsBusy.value = true
        _permissionsError.value = null
        viewModelScope.launch {
            try {
                action()
                _sites.value = groupStoredPermissions(storage.allPermissions.awaitPermissions().orEmpty())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _permissionsError.value = "Couldn't load or change site permissions. Try again."
            } finally {
                _permissionsBusy.value = false
            }
        }
    }

    private fun <T> state(key: String, default: T): StateFlow<T> =
        prefs.observe(key, default).asFlow().stateIn(viewModelScope, SharingStarted.Eagerly, default)

    // General
    val playMediaInBackground = state(PrefKeys.PLAY_MEDIA_IN_BACKGROUND, true)
    val searchEngine = state(PrefKeys.SEARCH_ENGINE, SearchEngine.DUCKDUCKGO.prefValue)
    val searchCustomTemplate = state(PrefKeys.SEARCH_CUSTOM_TEMPLATE, "")
    val openLinksInApps = state(PrefKeys.OPEN_LINKS_IN_APPS, OpenLinksInApps.ASK.pref)

    // Tabs and workspaces
    val closeTabBehavior = state(PrefKeys.CLOSE_TAB_BEHAVIOR, CLOSE_SELECT_PREVIOUS)
    val tabView = state(PrefKeys.TAB_VIEW, TAB_VIEW_GRID)
    val closeInactiveTabs = state(PrefKeys.CLOSE_INACTIVE_TABS, CloseInactiveTabs.NEVER.pref)

    // Appearance
    val theme = state(PrefKeys.THEME, ThemeMode.DEFAULT.pref)
    val toolbarPosition = state(PrefKeys.TOOLBAR_POSITION, ToolbarPosition.BOTTOM.pref)
    val fullscreenBrowsing = state(PrefKeys.FULLSCREEN_BROWSING, true)
    val tabSwipe = state(PrefKeys.TAB_SWIPE, true)

    // Privacy and security
    val trackingProtection = state(PrefKeys.TRACKING_PROTECTION, TrackingProtection.DEFAULT.pref)
    val cookiePolicy = state(PrefKeys.COOKIE_POLICY, CookiePolicy.DEFAULT.pref)
    val httpsOnly = state(PrefKeys.HTTPS_ONLY, false)
    val globalPrivacyControl = state(PrefKeys.GLOBAL_PRIVACY_CONTROL, false)
    private val initialPasscode = runBlocking { prefs.readPasscodeFailClosed() }
    // An unreadable settings file must not look like "no passcode" (it would let Settings replace the hash unasked).
    val privateTabsPasscode = prefs.observe(PrefKeys.PRIVATE_TABS_PASSCODE, "").asFlow()
        .filter { it.isNotEmpty() || initialPasscode != PASSCODE_UNREADABLE }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialPasscode)
    val savePasswords = state(PrefKeys.SAVE_PASSWORDS, true)
    val autofillLogins = state(PrefKeys.AUTOFILL_LOGINS, true)
    val androidAutofill = state(PrefKeys.ANDROID_AUTOFILL, false)
    val savedLogins = passwords.logins.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val loginExceptions = passwords.exceptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Accessibility
    val fontFollowSystem = state(PrefKeys.FONT_FOLLOW_SYSTEM, true)
    val fontScalePercent = state(PrefKeys.FONT_SCALE_PERCENT, 100)
    val forceZoom = state(PrefKeys.FORCE_ZOOM, false)
    val reduceMotion = state(PrefKeys.REDUCE_MOTION, false)

    // For developers
    val remoteDebugging = state(PrefKeys.REMOTE_DEBUGGING, false)

    val normalTabCount = database.tabDao().getTabsByWorkspace(DEFAULT_WORKSPACE_ID)
        .map { tabs -> tabs.count { !it.isIncognito } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val historyCount = database.historyDao().observeCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    private val _deleting = MutableStateFlow(false)
    val deleting = _deleting.asStateFlow()
    private val _clearResult = MutableStateFlow<ClearResult?>(null)
    val clearResult = _clearResult.asStateFlow()

    fun <T> set(key: String, value: T) {
        viewModelScope.launch { prefs.update(key, value) }
    }

    /** Tab deletion is handed back to MainActivity only after the other selected operations succeed. */
    fun clearData(targets: Set<ClearTarget>) {
        if (_deleting.value || targets.isEmpty()) return
        val selected = targets.toSet()
        _deleting.value = true
        viewModelScope.launch {
            val failed = mutableListOf<ClearTarget>()
            try {
                val flags = browsingDataFlags(selected)
                if (flags != 0L) {
                    try {
                        clearEngineData(flags)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed += selected.filter { it.flags != 0L }
                    }
                }
                if (ClearTarget.HISTORY in selected) {
                    try {
                        withContext(Dispatchers.IO) { database.historyDao().deleteAll() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed += ClearTarget.HISTORY
                    }
                }
                if (ClearTarget.PASSWORDS in selected) {
                    try {
                        database.loginDao().deleteAll()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed += ClearTarget.PASSWORDS
                    }
                }
                _clearResult.value = ClearResult(ClearTarget.OPEN_TABS in selected, failed)
            } finally {
                _deleting.value = false
            }
        }
    }

    private suspend fun clearEngineData(flags: Long) = suspendCancellableCoroutine<Unit> { continuation ->
        val runtime = getApplication<ZenBrowserApp>().geckoRuntime
        // Exactly one global engine call, with the union of the selected GeckoView flags.
        runtime.storageController.clearData(flags).accept(
            { if (continuation.isActive) continuation.resume(Unit) },
            { error ->
                if (continuation.isActive) {
                    continuation.resumeWithException(error ?: IllegalStateException("Gecko data deletion failed"))
                }
            },
        )
    }

    fun consumeClearResult() {
        _clearResult.value = null
    }

    data class ClearResult(val closeTabs: Boolean, val failed: List<ClearTarget>) {
        val message: String get() = if (failed.isEmpty()) "Browsing data deleted" else {
            "Couldn't delete: ${failed.joinToString { it.title }}. Try again." +
                if (closeTabs) " Open tabs were kept." else ""
        }
    }

    enum class ClearTarget(val title: String, val flags: Long = 0L) {
        OPEN_TABS("Open tabs (pinned tabs close too)"),
        HISTORY("Browsing history"),
        PASSWORDS("Saved passwords"),
        /** Cookies, local storage, IndexedDB, service workers and other per-site storage. */
        SITE_DATA("Cookies and site data", StorageController.ClearFlags.SITE_DATA),
        CACHE("Cached images and files", StorageController.ClearFlags.ALL_CACHES),
        PERMISSIONS("Site permissions", StorageController.ClearFlags.PERMISSIONS),
    }

    companion object {
        const val CLOSE_SELECT_PREVIOUS = "select_previous"
        const val CLOSE_SELECT_NEXT = "select_next"
        const val TAB_VIEW_GRID = "grid"
        const val TAB_VIEW_LIST = "list"
    }
}

internal fun browsingDataFlags(targets: Set<SettingsViewModel.ClearTarget>): Long =
    targets.fold(0L) { flags, target -> flags or target.flags }

private suspend fun <T> GeckoResult<T>.awaitPermissions(): T? =
    suspendCancellableCoroutine { continuation ->
        accept(
            { if (continuation.isActive) continuation.resume(it) },
            { if (continuation.isActive) continuation.resumeWithException(it ?: IllegalStateException("Permission operation failed")) },
        )
    }
