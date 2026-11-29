package com.geoshua.childsafety.core.guide

/** What a chooser may know about the moment: flags and cue names, never text. */
data class GuideSituation(
    val flags: Set<String>,
    val cues: Set<String>,
    /** The flagged chat is the app in front right now. */
    val chatOnScreen: Boolean,
)

/** The steps in the order to show them, and a side topic to open with, if any. */
data class GuidePlan(val steps: List<GuideStep>, val openWith: String? = null)

/**
 * Chooses how the guide runs for one child at one moment (SPEC-v2.1.md 2.3). It can put written
 * steps in a different order and pick a written side topic to start with. It cannot write,
 * change or drop a text: [GuideOrder.enforce] checks every plan. The default is a rule table;
 * a local language model could sit behind the same interface (SPEC-v2.1.md 5).
 */
fun interface Facilitator {
    /**
     * @param backbone the steps this child gets, in their fixed order
     * @param saveFirst the "keep a copy of this chat?" step that may be put in front, if the texts have one
     */
    fun plan(backbone: List<GuideStep>, saveFirst: GuideStep?, topics: List<GuideStep>, situation: GuideSituation): GuidePlan
}

/** The rules of SPEC-v2.1.md 2.1 and 4.2. Deterministic. */
object RuleFacilitator : Facilitator {
    override fun plan(backbone: List<GuideStep>, saveFirst: GuideStep?, topics: List<GuideStep>, situation: GuideSituation): GuidePlan {
        // The messages are on screen now and may be deleted any minute: offer to keep them first.
        val steps = if (saveFirst != null && situation.chatOnScreen) listOf(saveFirst) + backbone else backbone
        // A threat of violence: safety before everything else.
        val safety = topics.firstOrNull { it.id == GuideOrder.SAFETY }?.takeIf { GuideOrder.VIOLENCE_CUE in situation.cues }
        return GuidePlan(steps, safety?.id)
    }
}

object GuideOrder {
    const val SAVE_FIRST = "evidence_first"
    const val SAFETY = "safety"
    const val VIOLENCE_CUE = "threat_violence"

    /**
     * Whatever chose the plan, these hold: every step is one of the written ones, unchanged;
     * none of the backbone is missing or doubled; don't-pay and evidence come before block; the
     * save-first step can only be first. A plan that breaks a rule is replaced by the backbone
     * as written. An unknown opening topic is ignored.
     */
    fun enforce(plan: GuidePlan, backbone: List<GuideStep>, saveFirst: GuideStep?, topics: List<GuideStep>): GuidePlan {
        val written = (backbone + listOfNotNull(saveFirst)).associateBy { it.id }
        val ids = plan.steps.map { it.id }
        val valid = ids.toSet().size == ids.size &&
            plan.steps.all { written[it.id] == it } &&
            ids.containsAll(backbone.map { it.id }) &&
            before(ids, "dont_pay", "block") && before(ids, "evidence", "block") &&
            (SAVE_FIRST !in ids || ids.first() == SAVE_FIRST)
        return GuidePlan(
            steps = if (valid) plan.steps else backbone,
            openWith = plan.openWith?.takeIf { id -> topics.any { it.id == id } },
        )
    }

    private fun before(ids: List<String>, first: String, second: String): Boolean {
        val a = ids.indexOf(first)
        val b = ids.indexOf(second)
        return a < 0 || b < 0 || a < b
    }
}
