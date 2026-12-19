/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.onboarding

/** The first-run welcome tour, in order. A returning user (WELCOME_BACK) only ever sees [MEET]. */
enum class WelcomeStep {
    MEET, CUSTOMISE, TIPS, READY;

    /** 1-based position for "Step x of y". */
    val number: Int get() = ordinal + 1

    fun next(): WelcomeStep? = entries.getOrNull(ordinal + 1)
    fun previous(): WelcomeStep? = entries.getOrNull(ordinal - 1)

    companion object {
        val COUNT: Int get() = entries.size

        /** Restores a saved ordinal; anything out of range starts the tour again. */
        fun fromOrdinal(value: Int): WelcomeStep = entries.getOrNull(value) ?: MEET
    }
}
