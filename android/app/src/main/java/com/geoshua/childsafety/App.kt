package com.geoshua.childsafety

import android.app.Application
import com.geoshua.childsafety.capture.CaptureHub
import com.geoshua.childsafety.intervention.InterventionHub

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CaptureHub.init(this)
        InterventionHub.init(this)
    }
}
