package com.geoshua.childsafety.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AllowlistSyncTest {
    @Test fun accessibilityConfigListsExactlyTheAllowlistedPackages() {
        val xml = File("src/main/res/xml/accessibility_service_config.xml").readText()
        val declared = Regex("android:packageNames=\"([^\"]+)\"").find(xml)!!.groupValues[1]
            .split(',').map(String::trim).toSet()
        assertEquals(AppId.allPackages, declared)
    }

    @Test fun unknownPackagesAreNotCaptured() {
        assertNull(AppId.fromPackage("com.bank.app"))
        assertNull(AppId.fromPackage(null))
        assertEquals(AppId.TIKTOK, AppId.fromPackage("com.ss.android.ugc.trill"))
    }
}
