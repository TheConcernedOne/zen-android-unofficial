/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WelcomeStepTest {
    @Test
    fun tourRunsInOrder() {
        assertEquals(
            listOf(WelcomeStep.MEET, WelcomeStep.CUSTOMISE, WelcomeStep.TIPS, WelcomeStep.READY),
            WelcomeStep.entries,
        )
        assertEquals(4, WelcomeStep.COUNT)
    }

    @Test
    fun nextAndPrevious_stopAtTheEnds() {
        assertEquals(WelcomeStep.CUSTOMISE, WelcomeStep.MEET.next())
        assertEquals(WelcomeStep.READY, WelcomeStep.TIPS.next())
        assertNull(WelcomeStep.READY.next())
        assertNull(WelcomeStep.MEET.previous())
        assertEquals(WelcomeStep.TIPS, WelcomeStep.READY.previous())
    }

    @Test
    fun numbersAreOneBased() {
        assertEquals(listOf(1, 2, 3, 4), WelcomeStep.entries.map { it.number })
    }

    @Test
    fun fromOrdinal_restoresOrStartsOver() {
        assertEquals(WelcomeStep.TIPS, WelcomeStep.fromOrdinal(2))
        assertEquals(WelcomeStep.MEET, WelcomeStep.fromOrdinal(-1))
        assertEquals(WelcomeStep.MEET, WelcomeStep.fromOrdinal(9))
    }
}
