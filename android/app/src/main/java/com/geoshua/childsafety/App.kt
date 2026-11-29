package com.geoshua.childsafety

import android.app.Application
import com.geoshua.childsafety.capture.CaptureHub
import com.geoshua.childsafety.intervention.InterventionHub
import com.geoshua.childsafety.report.ReportExporter
import com.geoshua.childsafety.ui.ReportActivity

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CaptureHub.init(this)
        InterventionHub.init(this)
        ReportActivity.wipeOldExports(this)
        ReportExporter.wipeExpired(this) // exports of the evidence report: gone after 24 h as well
    }
}
