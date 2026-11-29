package com.geoshua.childsafety.core.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryTest {
    @Test
    fun everyContactHasExactlyOneChannel() {
        for (c in Directory.ALL) assertTrue(c.id, (c.number == null) != (c.url == null))
    }

    @Test
    fun numbersAreDigitsAndAddressesAreHttps() {
        for (n in Directory.NUMBERS) assertTrue(n, n.all(Char::isDigit))
        for (u in Directory.URLS) assertTrue(u, u.startsWith("https://") && u.endsWith("/"))
    }

    @Test
    fun idsAreUnique() {
        assertEquals(Directory.ALL.size, Directory.ALL.map { it.id }.toSet().size)
    }

    @Test
    fun emergencyIsPinnedOutsideTheListAndPoliceReportIsNeverFirst() {
        assertFalse(Directory.EMERGENCY in Directory.HELP)
        assertEquals("110", Directory.EMERGENCY.number)
        assertEquals(ContactKind.COUNSELLING, Directory.HELP.first().kind)
        assertEquals(ContactKind.POLICE, Directory.HELP.last().kind)
    }

    @Test
    fun aCallToAHelplineWarnsAboutTheNumberButTheEmergencyCallDoesNot() {
        assertTrue(Directory.NUMMER_GEGEN_KUMMER.revealsNumber)
        assertFalse(Directory.EMERGENCY.revealsNumber)
        assertFalse(Directory.KRISENCHAT.revealsNumber)
    }
}
