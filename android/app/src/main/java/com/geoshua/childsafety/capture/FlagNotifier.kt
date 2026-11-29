package com.geoshua.childsafety.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.R
import com.geoshua.childsafety.core.detect.FlagRecord
import com.geoshua.childsafety.ui.DebugActivity
import com.geoshua.childsafety.ui.HomeActivity
import kotlin.math.roundToInt

/**
 * Raises a notification for every flagged message.
 *
 * Demo builds name the type, the confidence, the sender and the cues. Pilot builds show a
 * neutral line only: a notification can be read by whoever is next to the phone.
 */
class FlagNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.flag_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.flag_channel_description) }
        )
    }

    fun notifyFlag(flag: FlagRecord, totalFlagged: Int) {
        if (!manager.areNotificationsEnabled()) {
            Log.w(TAG, "flag raised but notifications are switched off for this app")
            return
        }
        val open = PendingIntent.getActivity(
            context, 0,
            // Demo builds show the flag with its verdict; the pilot build only opens the home screen.
            Intent(context, if (BuildConfig.SHOW_CONTENT) DebugActivity::class.java else HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title: String
        val text: String
        if (BuildConfig.SHOW_CONTENT) {
            val percent = (flag.confidence * 100).roundToInt()
            title = context.getString(R.string.flag_title_demo, flag.category ?: flag.type.key, percent)
            text = context.getString(
                R.string.flag_text_demo,
                flag.senderLabel ?: flag.contactKey.take(8),
                flag.app.name,
                flag.cues.joinToString(", "),
            )
        } else {
            title = context.getString(R.string.app_name)
            text = context.getString(R.string.flag_text_neutral)
        }
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_flag)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setNumber(totalFlagged)
            .setWhen(flag.atMillis)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .build()
        // One notification per sender: a new flag from the same sender replaces and re-alerts.
        manager.notify(flag.contactKey.hashCode(), notification)
    }

    private companion object {
        const val TAG = "FlagNotifier"
        const val CHANNEL = "flags"
    }
}
