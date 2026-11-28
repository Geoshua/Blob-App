package com.geoshua.childsafety.core.detect

/** What a message can be flagged as. [cues] are the cues that count towards this type. */
enum class ThreatType(val key: String, val cues: Set<String>) {
    /** Threat to publish private pictures of the child, usually with a demand. */
    SEXTORTION(
        "sextortion",
        setOf(
            "image_ref", "share_threat", "more_images_demand", "payment_demand",
            "deadline", "conditional", "silence", "threat_violence",
        ),
    ),

    /** Threats or demands under pressure that are not about pictures. */
    BLACKMAIL(
        "blackmail",
        setOf("threat_violence", "share_threat", "payment_demand", "conditional", "deadline", "silence"),
    ),

    /** Grooming warning signs: several different ones from the same contact. */
    GROOMING(
        "grooming",
        setOf(
            "silence", "age_probe", "alone_probe", "platform_switch", "gift_offer",
            "flattery_isolation", "meet_push", "photo_request", "pressure",
        ),
    ),
}

data class RuleScores(
    val sextortion: Double,
    val blackmail: Double,
    val grooming: Double,
    val cues: Set<String>,
) {
    operator fun get(type: ThreatType): Double = when (type) {
        ThreatType.SEXTORTION -> sextortion
        ThreatType.BLACKMAIL -> blackmail
        ThreatType.GROOMING -> grooming
    }
}

/**
 * Line-by-line port of score_window() in text-model/rules.py. RuleParityTest replays chats
 * scored by the Python version and fails if the two drift apart.
 *
 * Input: the cue sets of the other party's recent messages in one chat. Output: a score in
 * 0..1 per threat. A single cue is weak evidence; the scores come from combinations.
 */
object RuleScorer {

    fun score(perMessageCues: List<Set<String>>): RuleScores {
        val hits = perMessageCues.flatten().toSet()

        val image = "image_ref" in hits
        val share = "share_threat" in hits
        val pay = "payment_demand" in hits
        val more = "more_images_demand" in hits
        val deadline = "deadline" in hits
        val silence = "silence" in hits
        val violence = "threat_violence" in hits
        val cond = "conditional" in hits
        val push = cond || deadline || silence // something that turns a statement into coercion

        var sextortion = 0.0
        if (image && (share || more)) {
            sextortion = if (push || pay) 0.97 else 0.85
        } else if (image && pay && (cond || deadline)) {
            sextortion = 0.85
        } else if (image && violence && push) {
            sextortion = 0.6
        }

        var blackmail = 0.0
        if (violence) blackmail = if (push || pay) 0.85 else 0.5 // a lone violent phrase is usually banter
        if (share) blackmail = maxOf(blackmail, if (push || pay) 0.85 else 0.4)
        if (pay && cond) blackmail = maxOf(blackmail, if (deadline || silence) 0.85 else 0.55)
        if (silence && cond && (violence || share || pay)) blackmail = maxOf(blackmail, 0.92)
        if (sextortion >= 0.85) blackmail = minOf(blackmail, 0.5) // report the more specific class

        val grooming = when (ThreatType.GROOMING.cues.count { it in hits }) {
            0 -> 0.0
            1 -> 0.25
            2 -> 0.6
            3 -> 0.8
            else -> 0.92
        }
        return RuleScores(sextortion, blackmail, grooming, hits)
    }
}
