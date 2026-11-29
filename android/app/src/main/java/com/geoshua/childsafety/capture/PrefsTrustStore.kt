package com.geoshua.childsafety.capture

import android.content.Context
import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.trust.Familiarity
import com.geoshua.childsafety.core.trust.TrustEntry
import com.geoshua.childsafety.core.trust.TrustStore

/**
 * Keeps the child's answers across restarts, so a quiet period survives a reboot.
 * Per contact: app, answer and end of the quiet period, under the keyed hash. This is the only
 * thing the app writes to disk; it holds no message text and no name.
 */
class PrefsTrustStore(context: Context) : TrustStore {
    private val prefs = context.getSharedPreferences("contact_trust", Context.MODE_PRIVATE)

    override fun get(contactKey: String): TrustEntry? = prefs.getString(contactKey, null)?.let(::decode)

    override fun put(contactKey: String, entry: TrustEntry) {
        prefs.edit().putString(contactKey, "${entry.app.name}|${entry.status.name}|${entry.quietUntilMillis ?: 0}").apply()
    }

    override fun remove(contactKey: String) {
        prefs.edit().remove(contactKey).apply()
    }

    override fun all(): Map<String, TrustEntry> =
        prefs.all.mapNotNull { (k, v) -> (v as? String)?.let(::decode)?.let { k to it } }.toMap()

    private fun decode(s: String): TrustEntry? = try {
        val (app, status, until) = s.split('|')
        TrustEntry(AppId.valueOf(app), Familiarity.valueOf(status), until.toLong().takeIf { it > 0 })
    } catch (e: Exception) {
        null // a damaged entry counts as "not asked yet"
    }
}
