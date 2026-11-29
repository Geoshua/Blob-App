package com.geoshua.childsafety.ui

import android.view.Window
import android.view.WindowManager
import com.geoshua.childsafety.BuildConfig

/**
 * Keeps a screen out of screenshots, screen recordings and the recent-apps picture
 * (`FLAG_SECURE`). Used by the screens that show conversation names, the child's own words or
 * saved chat copies: the saved-chats list and both report pages.
 *
 * On in the pilot build, which real children use. **Off in the demo build**, so the team can
 * record the app for a presentation; the demo build already shows message text on its debug
 * page and must never be given to a child (`app/build.gradle.kts`, flavour `demo`).
 */
object ScreenProtection {
    fun apply(window: Window) {
        if (BuildConfig.SCREEN_PROTECTION) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
