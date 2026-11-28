package com.geoshua.childsafety

import android.app.Application
import com.geoshua.childsafety.capture.CaptureHub

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CaptureHub.init(this)
    }
}
