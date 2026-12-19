/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.prefs

/**
 * Preference keys that the app actually reads. Every setting shown in Settings must be listed here and have
 * a consumer; keys from the old desktop-mirroring list (PreferenceKeys.java) that nothing reads are not exposed.
 */
object PrefKeys {
    const val ONBOARDING_DONE = "zen.onboarding.done"

    // General
    const val SEARCH_ENGINE = "zen.general.search_engine"
    const val SEARCH_CUSTOM_TEMPLATE = "zen.general.search_custom_template"
    const val OPEN_LINKS_IN_APPS = "zen.general.open_links_in_apps"
    const val PLAY_MEDIA_IN_BACKGROUND = "zen.general.play_media_in_background"
    const val OFFER_TRANSLATION = "zen.general.offer_translation"

    // Appearance
    /** "dark" (default) | "system" | "light". Shown as Settings > Miscellaneous > Light colours. */
    const val THEME = "zen.general.theme"
    /** Accent colour, a [app.zen.browser.ui.theme.ZenAccent] pref: "peach" (default) | "sage" | "sky" | "lavender" | "rose". */
    const val PALETTE = "zen.appearance.palette"
    /** "bottom" | "top" */
    const val TOOLBAR_POSITION = "zen.appearance.toolbar_position"
    const val HIDE_TOOLBAR_WHILE_SCROLLING = "zen.appearance.hide_toolbar_while_scrolling"
    const val FULLSCREEN_BROWSING = "zen.appearance.fullscreen_browsing"

    // Tabs and workspaces
    /** "select_previous" | "select_next" */
    const val CLOSE_TAB_BEHAVIOR = "zen.tabs.close_behavior"
    const val ACTIVE_WORKSPACE = "zen.workspaces.active"
    /** Tab manager layout: "grid" (default, like Firefox) | "list" */
    const val TAB_VIEW = "zen.tabs.view"
    const val CLOSE_INACTIVE_TABS = "zen.tabs.close_inactive"

    // Privacy and security (applied to the GeckoRuntime by EngineSettings)
    /** "standard" | "strict" */
    const val TRACKING_PROTECTION = "zen.privacy.tracking_protection"
    /** "isolate" (total cookie protection) | "block_third_party" | "allow_all" */
    const val COOKIE_POLICY = "zen.privacy.cookie_policy"
    const val HTTPS_ONLY = "zen.privacy.https_only_mode"
    const val GLOBAL_PRIVACY_CONTROL = "zen.privacy.gpc"
    /** Empty when off; otherwise a salted passcode hash. */
    const val PRIVATE_TABS_PASSCODE = "zen.privacy.private_tabs_passcode"
    const val SAVE_PASSWORDS = "zen.passwords.save"
    const val AUTOFILL_LOGINS = "zen.passwords.autofill"
    /** Lets system autofill services (Google Password Manager, Bitwarden) see page fields. Off: only Zen fills. */
    const val ANDROID_AUTOFILL = "zen.passwords.android_autofill"

    // Accessibility (applied by EngineSettings)
    /** Web content text scale in percent; ignored while FONT_FOLLOW_SYSTEM is on. */
    const val FONT_SCALE_PERCENT = "zen.a11y.font_scale_percent"
    const val FONT_FOLLOW_SYSTEM = "zen.a11y.font_follow_system"
    const val FORCE_ZOOM = "zen.a11y.force_zoom"
    /** App animations; the system "Remove animations" setting also turns them off. */
    const val REDUCE_MOTION = "zen.a11y.reduce_motion"

    // Advanced
    const val CHECK_FOR_UPDATES = "zen.updates.enabled"
    const val UPDATES_LAST_ATTEMPT = "zen.updates.last_attempt"
    const val UPDATE_AVAILABLE_TAG = "zen.updates.available_tag"
    const val UPDATE_AVAILABLE_URL = "zen.updates.available_url"
    const val UPDATES_NOTIFIED_TAG = "zen.updates.notified_tag"
    const val EXTENSIONS_LAST_UPDATE_ATTEMPT = "zen.extensions.last_update_attempt"
    const val REMOTE_DEBUGGING = "zen.developer.remote_debugging"
}
