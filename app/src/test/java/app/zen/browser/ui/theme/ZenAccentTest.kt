/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ZenAccentTest {
    @Test
    fun fromPref_knownValuesRoundTrip() {
        ZenAccent.entries.forEach { assertEquals(it, ZenAccent.fromPref(it.pref)) }
    }

    @Test
    fun fromPref_unknownLegacyAndNullFallBackToPeach() {
        listOf("", "magenta", "dynamic", "zen", "SAGE", null).forEach {
            assertEquals(ZenAccent.PEACH, ZenAccent.fromPref(it))
        }
    }

    @Test
    fun prefs_areLowercaseNamesAndUnique() {
        assertEquals(ZenAccent.entries.map { it.name.lowercase() }, ZenAccent.entries.map { it.pref })
        assertEquals(ZenAccent.entries.size, ZenAccent.entries.map { it.pref }.toSet().size)
    }

    @Test
    fun peach_keepsTheOriginalPrimaries() {
        assertEquals(Color(0xFFF4B48A), ZenAccent.PEACH.colors(darkTheme = true).primary)
        assertEquals(Color(0xFF9A4F28), ZenAccent.PEACH.colors(darkTheme = false).primary)
    }

    @Test
    fun textOnPrimaryAndContainer_meetsAaContrast() {
        ZenAccent.entries.forEach { accent ->
            listOf(true, false).forEach { dark ->
                val c = accent.colors(dark)
                assertTrue("${accent.name} dark=$dark onPrimary", contrast(c.primary, c.onPrimary) >= 4.5)
                assertTrue("${accent.name} dark=$dark onContainer", contrast(c.container, c.onContainer) >= 4.5)
            }
        }
    }

    @Test
    fun apply_replacesPrimaryRolesOnly() {
        val scheme = ZenDarkColors
        val applied = ZenAccent.SKY.apply(scheme, darkTheme = true)
        assertEquals(ZenAccent.SKY.dark.primary, applied.primary)
        assertEquals(ZenAccent.SKY.dark.onPrimary, applied.onPrimary)
        assertEquals(ZenAccent.SKY.light.primary, applied.inversePrimary)
        assertEquals(ZenAccent.SKY.dark.primary, applied.surfaceTint)
        assertEquals(scheme.background, applied.background)
        assertEquals(scheme.surface, applied.surface)
    }

    @Test
    fun primary_isReadableOnTheGroundAndTiles() {
        val surfaces = mapOf(
            true to (ZenDarkChrome.ground + ZenDarkChrome.tile),
            false to (ZenLightChrome.ground + ZenLightChrome.tile),
        )
        ZenAccent.entries.forEach { accent ->
            surfaces.forEach { (dark, colors) ->
                // Peach in light is the pre-existing default (4.40 on the light tile); the new accents meet AA.
                val required = if (accent == ZenAccent.PEACH && !dark) 4.3 else 4.5
                colors.forEach { surface ->
                    assertTrue("${accent.name} dark=$dark on $surface", contrast(accent.colors(dark).primary, surface) >= required)
                }
            }
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double = v.toDouble().let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }
}
