package com.geoshua.childsafety.core.risk

import com.geoshua.childsafety.core.AppId
import org.json.JSONArray
import org.json.JSONObject

/** Per-contact risk row. Content-free: numbers, times and cue names only (SPEC-app.md 3.3, 4). */
class ContactRisk(
    var firstSeenMillis: Long,
    var score: Double = 0.0,
    var scoredAtMillis: Long = firstSeenMillis,
    var lastCues: Set<String> = emptySet(),
    var lastCheckInMillis: Long? = null,
    var trustedUntilMillis: Long = 0,
    var app: AppId? = null,
)

class RiskState(
    val contacts: MutableMap<String, ContactRisk> = LinkedHashMap(),
    /** Times a check-in was shown, last 7 days. */
    val checkIns: MutableList<Long> = ArrayList(),
) {
    fun toJson(): String {
        val contacts = JSONObject()
        for ((key, c) in this.contacts) {
            contacts.put(
                key,
                JSONObject()
                    .put("first_seen", c.firstSeenMillis)
                    .put("score", c.score)
                    .put("scored_at", c.scoredAtMillis)
                    .put("last_cues", JSONArray(c.lastCues.toList()))
                    .put("last_check_in", c.lastCheckInMillis ?: JSONObject.NULL)
                    .put("trusted_until", c.trustedUntilMillis)
                    .put("app", c.app?.name ?: JSONObject.NULL),
            )
        }
        return JSONObject().put("version", 1).put("contacts", contacts).put("check_ins", JSONArray(checkIns)).toString()
    }

    companion object {
        fun fromJson(json: String): RiskState {
            val root = JSONObject(json)
            val state = RiskState()
            val contacts = root.optJSONObject("contacts") ?: JSONObject()
            for (key in contacts.keys()) {
                val o = contacts.getJSONObject(key)
                val cues = o.optJSONArray("last_cues") ?: JSONArray()
                state.contacts[key] = ContactRisk(
                    firstSeenMillis = o.getLong("first_seen"),
                    score = o.optDouble("score", 0.0),
                    scoredAtMillis = o.optLong("scored_at", o.getLong("first_seen")),
                    lastCues = (0 until cues.length()).map(cues::getString).toSet(),
                    lastCheckInMillis = if (o.isNull("last_check_in")) null else o.getLong("last_check_in"),
                    trustedUntilMillis = o.optLong("trusted_until", 0),
                    app = if (o.isNull("app")) null else AppId.entries.firstOrNull { it.name == o.getString("app") },
                )
            }
            val checkIns = root.optJSONArray("check_ins") ?: JSONArray()
            for (i in 0 until checkIns.length()) state.checkIns.add(checkIns.getLong(i))
            return state
        }
    }
}

/** Where the risk rows live between restarts. */
interface RiskStore {
    fun load(): RiskState
    fun save(state: RiskState)

    class InMemory : RiskStore {
        private var json: String? = null
        override fun load(): RiskState = json?.let(RiskState::fromJson) ?: RiskState()
        override fun save(state: RiskState) { json = state.toJson() }
    }
}
