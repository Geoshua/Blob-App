package com.geoshua.childsafety.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.geoshua.childsafety.BuildConfig
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.NotificationNormaliser
import com.geoshua.childsafety.core.RawMessage
import com.geoshua.childsafety.core.RawNotification

/**
 * Capture source 1: message notifications of allowlisted chat apps (incoming messages, plus
 * the child's own replies where the app includes them in the notification history).
 */
class NotificationReaderService : NotificationListenerService() {

    private val normaliser by lazy {
        CaptureHub.init(this)
        NotificationNormaliser(CaptureHub.keyer, includeDebugTitle = BuildConfig.SHOW_CONTENT)
    }

    override fun onListenerConnected() {
        Log.i(TAG, "connected")
        // Pick up what is already in the shade.
        val active = try {
            activeNotifications
        } catch (e: SecurityException) {
            null
        }
        active?.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let(::handle)
    }

    private fun handle(sbn: StatusBarNotification) {
        if (AppId.fromPackage(sbn.packageName) == null) return
        try {
            CaptureHub.submit(normaliser.normalise(toRaw(sbn)))
        } catch (e: RuntimeException) {
            // A malformed notification of another app must never take the listener down.
            Log.w(TAG, "could not read a notification from ${sbn.packageName}: ${e.javaClass.simpleName}")
        }
    }

    private fun toRaw(sbn: StatusBarNotification): RawNotification {
        val n = sbn.notification
        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        return RawNotification(
            packageName = sbn.packageName,
            conversationTitle = style?.conversationTitle?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString(),
            messages = style?.messages.orEmpty().map { m ->
                RawMessage(
                    sender = m.person?.name?.toString(),
                    text = m.text?.toString(),
                    timestampMillis = m.timestamp,
                )
            },
            isGroupConversation = style?.isGroupConversation
                ?: extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false),
            isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            isOngoing = sbn.isOngoing,
            selfName = style?.user?.name?.toString(),
            postTimeMillis = sbn.postTime,
        )
    }

    private companion object {
        const val TAG = "NotificationReader"
    }
}
