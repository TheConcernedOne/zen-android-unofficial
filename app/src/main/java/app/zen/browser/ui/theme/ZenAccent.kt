/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import app.zen.browser.R

/** The colour of the one live accent. Stored in [app.zen.browser.prefs.PrefKeys.PALETTE] as [pref]. */
enum class ZenAccent(
    val pref: String,
    @StringRes val labelRes: Int,
    val dark: AccentColors,
    val light: AccentColors,
) {
    PEACH(
        "peach", R.string.accent_peach,
        AccentColors(Color(0xFFF4B48A), Color(0xFF4A2612), Color(0xFF6B3B20), Color(0xFFFFDCC6)),
        AccentColors(Color(0xFF9A4F28), Color(0xFFFFFFFF), Color(0xFFFFDCC6), Color(0xFF3A1906)),
    ),
    SAGE(
        "sage", R.string.accent_sage,
        AccentColors(Color(0xFFA8D5A2), Color(0xFF17361A), Color(0xFF2F4F32), Color(0xFFC4F0BE)),
        AccentColors(Color(0xFF356239), Color(0xFFFFFFFF), Color(0xFFC7EFC0), Color(0xFF0D2A10)),
    ),
    SKY(
        "sky", R.string.accent_sky,
        AccentColors(Color(0xFF9CCBF5), Color(0xFF0A2F4D), Color(0xFF244A69), Color(0xFFCFE5FF)),
        AccentColors(Color(0xFF275C88), Color(0xFFFFFFFF), Color(0xFFD0E6FF), Color(0xFF001D35)),
    ),
    LAVENDER(
        "lavender", R.string.accent_lavender,
        AccentColors(Color(0xFFC8B6F5), Color(0xFF2B1A57), Color(0xFF43307A), Color(0xFFE8DDFF)),
        AccentColors(Color(0xFF6143A8), Color(0xFFFFFFFF), Color(0xFFE8DDFF), Color(0xFF1E0A4D)),
    ),
    ROSE(
        "rose", R.string.accent_rose,
        AccentColors(Color(0xFFF5A9C0), Color(0xFF4E1428), Color(0xFF6F2B40), Color(0xFFFFD9E3)),
        AccentColors(Color(0xFF983857), Color(0xFFFFFFFF), Color(0xFFFFD9E3), Color(0xFF3E0519)),
    );

    fun colors(darkTheme: Boolean): AccentColors = if (darkTheme) dark else light

    /** Replaces the primary roles of a light or dark Zen scheme. The private plum scheme never goes through here. */
    fun apply(scheme: ColorScheme, darkTheme: Boolean): ColorScheme {
        val c = colors(darkTheme)
        // Inverse primary is the other theme's primary, so snackbar actions stay readable.
        val inverse = colors(!darkTheme).primary
        return scheme.copy(
            primary = c.primary,
            surfaceTint = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.container,
            onPrimaryContainer = c.onContainer,
            inversePrimary = inverse,
        )
    }

    companion object {
        val DEFAULT = PEACH

        /** Unknown, legacy ("zen", "dynamic") or missing values fall back to peach. */
        fun fromPref(value: String?): ZenAccent = entries.firstOrNull { it.pref == value } ?: DEFAULT
    }
}

class AccentColors(val primary: Color, val onPrimary: Color, val container: Color, val onContainer: Color)
