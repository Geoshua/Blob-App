package com.geoshua.childsafety.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ContactKeyerTest {
    @Test fun sameContactGivesSameKey() {
        assertEquals(
            testKeyer.keyFor(AppId.WHATSAPP, "Lena  M."),
            testKeyer.keyFor(AppId.WHATSAPP, " lena m. "),
        )
    }

    @Test fun keyDiffersPerAppAndPerContact() {
        val a = testKeyer.keyFor(AppId.WHATSAPP, "Lena")
        assertNotEquals(a, testKeyer.keyFor(AppId.INSTAGRAM, "Lena"))
        assertNotEquals(a, testKeyer.keyFor(AppId.WHATSAPP, "Lena2"))
    }

    @Test fun keyDiffersPerDeviceSecret() {
        val other = HmacContactKeyer("another-device".toByteArray())
        assertNotEquals(testKeyer.keyFor(AppId.WHATSAPP, "Lena"), other.keyFor(AppId.WHATSAPP, "Lena"))
    }

    @Test fun keyDoesNotContainTheTitle() {
        val key = testKeyer.keyFor(AppId.WHATSAPP, "Lena")
        assertEquals(32, key.length)
        assertFalse(key.contains("lena", ignoreCase = true))
    }
}
