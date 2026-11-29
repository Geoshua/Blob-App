package com.geoshua.childsafety.core.settings

import com.geoshua.childsafety.core.handoff.Language
import com.geoshua.childsafety.core.handoff.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileTest {
    @Test
    fun sixteenStatesInAlphabeticalOrderWithoutTheCountry() {
        assertEquals(16, States.ALL.size)
        assertFalse(Region.DE in States.ALL)
        assertEquals("Baden-Württemberg", States.nameOf(States.ALL.first()))
        assertEquals("Thüringen", States.nameOf(States.ALL.last()))
        assertEquals(16, States.ALL.map(States::nameOf).toSet().size)
    }

    @Test
    fun keysRoundTripAndUnknownKeysMeanNotChosen() {
        for (l in Language.entries) assertEquals(l, Profile.languageFromKey(l.key))
        for (r in Region.entries) assertEquals(r, Profile.regionFromKey(r.key))
        for (g in Gender.entries) assertEquals(g, Gender.fromKey(g.key))
        assertNull(Profile.languageFromKey("xx"))
        assertNull(Profile.regionFromKey(null))
        assertNull(Gender.fromKey(""))
    }

    @Test
    fun nothingIsChosenByDefault() {
        assertEquals(Profile(null, null, null), Profile())
    }
}
