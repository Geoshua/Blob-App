package com.geoshua.childsafety.evidence

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.geoshua.childsafety.core.evidence.CaptureTime
import com.geoshua.childsafety.core.evidence.TimeSource
import java.util.TimeZone

/**
 * The phone's own view of time (SPEC-v2.md 7): no timestamp server, because the app has no
 * internet permission. Reading these settings needs no permission either.
 */
class DeviceTimeSource(context: Context) : TimeSource {
    private val resolver = context.applicationContext.contentResolver

    override fun now() = CaptureTime(
        utcMillis = System.currentTimeMillis(),
        timeZoneId = TimeZone.getDefault().id,
        autoTime = Settings.Global.getInt(resolver, Settings.Global.AUTO_TIME, 0) == 1,
        elapsedRealtimeMs = SystemClock.elapsedRealtime(),
        bootCount = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, CaptureTime.UNKNOWN_BOOT_COUNT),
    )
}
