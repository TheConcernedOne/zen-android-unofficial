/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.onboarding

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import app.zen.browser.db.ZenDatabase
import app.zen.browser.prefs.PrefKeys
import app.zen.browser.prefs.PreferencesRepository
import app.zen.browser.ui.main.SearchEngine
import app.zen.browser.ui.theme.ThemeMode
import app.zen.browser.ui.theme.ZenAccent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class OnboardingError { INVALID_FILE, SAVE_FAILED }

data class OnboardingUiState(
    /** null while loading: the browser can render its first frame immediately. */
    val onboarding: OnboardingState? = null,
    val busy: Boolean = false,
    val error: OnboardingError? = null,
)

/** What the welcome tour shows as selected: the live values of the preferences it writes. */
data class WelcomeChoices(
    val theme: ThemeMode = ThemeMode.DEFAULT,
    val accent: ZenAccent = ZenAccent.DEFAULT,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val prefs: PreferencesRepository,
    private val markerStore: MarkerStore,
    database: ZenDatabase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState = _uiState.asStateFlow()
    /** Theme, accent and search engine, as stored. The tour writes them immediately, so the app restyles behind it. */
    val choices: StateFlow<WelcomeChoices> = combine(
        prefs.observe(PrefKeys.THEME, ThemeMode.DEFAULT.pref).asFlow(),
        prefs.observe(PrefKeys.PALETTE, ZenAccent.DEFAULT.pref).asFlow(),
        prefs.observe(PrefKeys.SEARCH_ENGINE, SearchEngine.DUCKDUCKGO.prefValue).asFlow(),
    ) { theme, accent, engine ->
        WelcomeChoices(ThemeMode.fromPref(theme), ZenAccent.fromPref(accent), SearchEngine.fromPref(engine))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WelcomeChoices())
    private var pickedUri: Uri? = null
    /** Set by [replay]: the existing marker, so finishing a replay keeps the original first-use date. */
    private var replayMarker: ZenMarker? = null

    init {
        viewModelScope.launch {
            try {
                val done = prefs.get(PrefKeys.ONBOARDING_DONE, false)
                val marker = if (done) null else markerStore.readInternal()
                val tabs = if (done || marker != null) 0 else withContext(Dispatchers.IO) {
                    database.tabDao().getTotalTabCount()
                }
                _uiState.value = OnboardingUiState(decideOnboarding(done, marker, tabs))
                if (!done && marker == null && tabs > 0) {
                    // Older installs already have a browser history of use; do not interrupt them.
                    if (markerStore.write(updatedMarker(null))) prefs.update(PrefKeys.ONBOARDING_DONE, true)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not load or migrate Zen onboarding", error)
                if (_uiState.value.onboarding == null) {
                    _uiState.value = OnboardingUiState(OnboardingState.WELCOME)
                }
            }
        }
    }

    /** Launch intents wait for the tab snapshot, so their new tab cannot count as an older install. */
    suspend fun awaitDecision() {
        uiState.first { it.onboarding != null }
    }

    /** Settings > General > "Show welcome screen again": shows the first-run Welcome screen once more. */
    fun replay() {
        val current = _uiState.value
        if (current.onboarding != OnboardingState.NONE || current.busy) return
        viewModelScope.launch {
            replayMarker = markerStore.readInternal()
            pickedUri = null
            _uiState.value = OnboardingUiState(OnboardingState.WELCOME)
        }
    }

    /** Moving on from the first step drops a stale picker error; save failures stay until retried. */
    fun clearError() {
        val current = _uiState.value
        if (!current.busy && current.error == OnboardingError.INVALID_FILE) _uiState.value = current.copy(error = null)
    }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { prefs.update(PrefKeys.THEME, mode.pref) } }

    fun setAccent(accent: ZenAccent) { viewModelScope.launch { prefs.update(PrefKeys.PALETTE, accent.pref) } }

    /** Only the built-in engines are offered here; a custom template lives in Settings. */
    fun setSearchEngine(engine: SearchEngine) {
        if (engine == SearchEngine.CUSTOM) return
        viewModelScope.launch { prefs.update(PrefKeys.SEARCH_ENGINE, engine.prefValue) }
    }

    fun picked(uri: Uri) {
        val current = _uiState.value
        if (current.onboarding != OnboardingState.WELCOME || current.busy) return
        _uiState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            val marker = markerStore.readPicked(uri)
            if (marker == null) {
                _uiState.value = current.copy(error = OnboardingError.INVALID_FILE)
            } else {
                pickedUri = uri
                val updated = updatedMarker(marker)
                // Update the selected document now, retaining its first-use date even across process death.
                markerStore.write(updated, uri)
                _uiState.value = OnboardingUiState(OnboardingState.WELCOME_BACK(updated))
            }
        }
    }

    fun finish() {
        val current = _uiState.value
        val onboarding = current.onboarding ?: return
        if (onboarding == OnboardingState.NONE || current.busy) return
        _uiState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val marker = updatedMarker((onboarding as? OnboardingState.WELCOME_BACK)?.marker ?: replayMarker)
                check(markerStore.write(marker, pickedUri)) { "Internal Zen marker was not saved" }
                prefs.update(PrefKeys.ONBOARDING_DONE, true)
                replayMarker = null
                _uiState.value = OnboardingUiState(OnboardingState.NONE)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Could not finish Zen onboarding", error)
                _uiState.value = current.copy(error = OnboardingError.SAVE_FAILED)
            }
        }
    }

    private fun updatedMarker(existing: ZenMarker?): ZenMarker {
        val now = System.currentTimeMillis()
        val firstUsedAt = existing?.firstUsedAt ?: now
        return ZenMarker(firstUsedAt = firstUsedAt, lastSeenAt = maxOf(now, firstUsedAt))
    }

    private companion object {
        const val TAG = "ZenOnboarding"
    }
}
