package com.geoshua.childsafety.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.geoshua.childsafety.capture.NotificationReaderService
import com.geoshua.childsafety.capture.ScreenReaderService

/** Whether the buddy can do its job: the three switches that live in the system settings. */
data class BuddyStatus(val messages: Boolean, val screens: Boolean, val alerts: Boolean) {
    /** It can see the chats. Alerts are extra: the blob works without them. */
    val ready: Boolean get() = messages && screens

    companion object {
        fun read(context: Context): BuddyStatus {
            val listeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val mine = ComponentName(context, NotificationReaderService::class.java)
            return BuddyStatus(
                messages = listeners.split(':').any { ComponentName.unflattenFromString(it) == mine },
                screens = ScreenReaderService.connected,
                alerts = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
            )
        }
    }
}
