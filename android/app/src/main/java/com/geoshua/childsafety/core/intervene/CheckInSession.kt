package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.Facilitator
import com.geoshua.childsafety.core.guide.Guide
import com.geoshua.childsafety.core.guide.GuideOrder
import com.geoshua.childsafety.core.guide.GuideSituation
import com.geoshua.childsafety.core.guide.RuleFacilitator
import com.geoshua.childsafety.core.guide.GuideAction
import com.geoshua.childsafety.core.guide.GuideStep
import com.geoshua.childsafety.core.guide.Openers
import com.geoshua.childsafety.core.questionnaire.Node
import com.geoshua.childsafety.core.questionnaire.Outcome
import com.geoshua.childsafety.core.questionnaire.QFlag
import com.geoshua.childsafety.core.questionnaire.Session
import com.geoshua.childsafety.core.questionnaire.Tree

/** One screen of the dialog. The overlay draws exactly this; it decides nothing itself. */
sealed interface Screen {
    /** Urgent only: "Hey, this looks like it could be ___. Is that right?" */
    data class Opener(val text: String, val yes: String, val no: String, val unsure: String) : Screen

    data class Question(val number: Int, val node: Node.Question, val canGoBack: Boolean) : Screen

    /** ALL_OK or UNSURE. NEEDS_HELP has no ending screen: it goes straight into the guide. */
    data class Ending(val outcome: Outcome, val lines: List<String>) : Screen

    data class Step(
        val index: Int,
        val count: Int,
        val step: GuideStep,
        /** The deadline note, if the cue was seen. */
        val extra: String?,
        val canGoBack: Boolean,
        /** A long step is spread over several short cards; this is card [page] of [pages]. */
        val page: Int = 0,
        val pages: Int = 1,
        /** The part of the body (or the note) this card shows. */
        val text: String = step.body,
        /** This card shows the [extra] note. */
        val isNote: Boolean = false,
    ) : Screen {
        /** The step's buttons are on its last card only. */
        val lastPage: Boolean get() = page == pages - 1
    }

    data class Finished(val text: String) : Screen
}

enum class OpenerAnswer { YES, NO, UNSURE }

/**
 * One check-in from the first screen to the last (SPEC-v2.md 5): the Urgent opener, the
 * questionnaire, its ending, and the guide steps picked by the answers. Lives in memory only
 * and survives the dialog being put away.
 */
class CheckInSession(
    tree: Tree,
    private val guide: Guide,
    private val openers: Openers,
    scenarioKey: String,
    urgent: Boolean,
    /** Cue names seen in the chat. */
    private val cues: Set<String> = emptySet(),
    /** Chooses the order of the guide; every plan is checked by [GuideOrder.enforce]. */
    private val facilitator: Facilitator = RuleFacilitator,
    /** Whether the flagged chat is the app in front, asked when the guide starts. */
    private val chatOnScreen: () -> Boolean = { false },
) {
    private val questions = Session(tree)
    private val extraFlags = HashSet<QFlag>()
    private var steps: List<GuideStep> = emptyList()
    private var stepIndex = 0
    private var page = 0

    /** The side topic on screen, if the child opened one from the current step. */
    private var topic: GuideStep? = null
    private val seenTopics = HashSet<String>()

    /** Buttons that opened something outside the guide (the Take It Down site, a call), by step. */
    private val used = HashSet<Pair<String, ActionKind>>()

    /** "Just show me the steps": the plain backbone, no side topics offered any more. */
    var compact = false
        private set

    var screen: Screen = openers.byScenario[scenarioKey]?.takeIf { urgent }
        ?.let { Screen.Opener(it, openers.yes, openers.no, openers.unsure) }
        ?: questionScreen()
        private set

    val flags: Set<QFlag> get() = questions.flags + extraFlags

    fun answerOpener(answer: OpenerAnswer) {
        if (screen !is Screen.Opener) return
        screen = when (answer) {
            OpenerAnswer.YES -> {
                extraFlags += QFlag.THREAT_MADE
                startSteps()
            }
            OpenerAnswer.NO -> Screen.Ending(Outcome.ALL_OK, listOf(openers.noEnd))
            OpenerAnswer.UNSURE -> questionScreen()
        }
    }

    fun answer(index: Int) {
        if (screen !is Screen.Question) return
        questions.answer(index)
        screen = afterQuestions()
    }

    /** A guide step (or one of its side topics) is on screen. */
    val inGuide: Boolean get() = screen is Screen.Step

    /**
     * "Show me what to do" in the blob's menu: the guide from its first step, picked with the
     * answers given so far. Inside the guide nothing changes.
     */
    fun showGuide() {
        if (!inGuide) screen = startSteps()
    }

    /** "Show me what to do" on the UNSURE ending. */
    fun startGuide() {
        if ((screen as? Screen.Ending)?.outcome == Outcome.UNSURE) screen = startSteps()
    }

    /** Returns false if there is nowhere to go back to. */
    fun back(): Boolean {
        when (val s = screen) {
            is Screen.Question -> {
                if (!questions.canGoBack) return false
                questions.back()
                screen = questionScreen()
            }
            is Screen.Step -> {
                if (page > 0) page--
                else if (topic != null) leaveTopic()
                else {
                    if (s.index == 0) return false
                    stepIndex--
                    page = 0
                }
                screen = stepScreen()
            }
            else -> return false
        }
        return true
    }

    /**
     * Applies a guide button. NEXT, JUMP and DONE move inside the guide and return null; every
     * other kind is returned for the caller to carry out (dial, open an app), the step stays.
     * NEXT first turns to the step's next card, if it has one.
     */
    fun act(action: GuideAction): GuideAction? {
        val current = screen as? Screen.Step ?: return null
        when (action.kind) {
            ActionKind.TOPIC -> {
                val opened = guide.topic(action.to) ?: return null
                topic = opened
                page = 0
                screen = stepScreen()
            }
            ActionKind.NEXT, ActionKind.COMPACT -> {
                if (action.kind == ActionKind.COMPACT) compact = true
                if (!current.lastPage) {
                    page++
                    screen = stepScreen()
                } else if (topic != null) {
                    // Back to the step the child came from, at its buttons.
                    leaveTopic()
                    screen = stepScreen()
                } else if (stepIndex < steps.lastIndex) {
                    stepIndex++
                    page = 0
                    screen = stepScreen()
                } else screen = Screen.Finished(openers.finished)
            }
            ActionKind.JUMP -> {
                val i = steps.indexOfFirst { it.id == action.to }
                if (i >= 0) {
                    topic?.let { seenTopics += it.id }
                    topic = null
                    stepIndex = i
                    page = 0
                    screen = stepScreen()
                }
            }
            ActionKind.DONE -> screen = Screen.Finished(openers.finished)
            else -> {
                // Remembered, so the step can ask afterwards how it went.
                used += current.step.id to action.kind
                screen = stepScreen()
                return action
            }
        }
        return null
    }

    private fun questionScreen(): Screen =
        Screen.Question(questions.questionNumber, questions.node as Node.Question, questions.canGoBack)

    private fun afterQuestions(): Screen = when (val node = questions.node) {
        is Node.Question -> questionScreen()
        is Node.End -> if (node.outcome == Outcome.NEEDS_HELP) startSteps() else Screen.Ending(node.outcome, node.lines)
    }

    private fun startSteps(): Screen {
        // A question that was never asked (an Urgent "yes" skips them all) is not a "no": steps
        // that depend on it, like Take It Down, are shown as for "I don't know".
        val unasked = questions.tree.nodes.filterValues { it is Node.Question }.keys - questions.answered
        val backbone = guide.select(flags, questions.unsureOn + unasked)
        val saveFirst = backbone.firstOrNull { it.id == "evidence" }?.let { openers.saveFirst(it.icon) }
        val situation = GuideSituation(flags.map { it.key }.toSet(), cues, chatOnScreen())
        val plan = GuideOrder.enforce(facilitator.plan(backbone, saveFirst, guide.topics, situation), backbone, saveFirst, guide.topics)
        steps = plan.steps
        stepIndex = 0
        page = 0
        topic = if (compact) null else guide.topic(plan.openWith)
        return if (steps.isEmpty()) Screen.Finished(openers.finished) else stepScreen()
    }

    /**
     * The child saved the chat from the save-first step: the guide's own evidence step further
     * down has nothing left to ask and is dropped. After "Not now" it stays, so the offer comes
     * back once at its normal place.
     */
    fun evidenceSaved() {
        if ((screen as? Screen.Step)?.step?.id == GuideOrder.SAVE_FIRST) steps = steps.filter { it.id != "evidence" }
    }

    private fun leaveTopic() {
        topic?.let { seenTopics += it.id }
        topic = null
        page = Int.MAX_VALUE // the last card of the step, where its buttons are
    }

    /**
     * The buttons a screen really shows (SPEC-v2.1.md 2.3): a side topic is offered once and not
     * at all in compact mode, and every screen has a way to the support step.
     */
    private fun withChatActions(step: GuideStep): GuideStep {
        val shown = step.actions.filter { a ->
            if (a.after != null && (step.id to a.after) !in used) return@filter false
            when (a.kind) {
                ActionKind.TOPIC -> !compact && a.to !in seenTopics
                ActionKind.COMPACT -> !compact
                else -> true
            }
        }
        val needsTalk = openers.talk.isNotBlank() && step.id != SUPPORT && steps.any { it.id == SUPPORT } &&
            shown.none { it.kind == ActionKind.JUMP && it.to == SUPPORT }
        val talk = if (needsTalk) listOf(GuideAction(ActionKind.JUMP, openers.talk, to = SUPPORT)) else emptyList()
        return step.copy(actions = shown + talk)
    }

    private fun stepScreen(): Screen {
        val side = topic
        val step = withChatActions(side ?: steps[stepIndex])
        val extra = step.extraFor(cues)
        val cards = Cards.split(step.body) + listOfNotNull(extra)
        page = page.coerceIn(0, cards.lastIndex)
        return Screen.Step(
            stepIndex, steps.size, step, extra,
            canGoBack = stepIndex > 0 || page > 0 || side != null,
            page = page, pages = cards.size, text = cards[page],
            isNote = extra != null && page == cards.lastIndex,
        )
    }
}

private const val SUPPORT = "support"

/**
 * Keeps the dialog small: a long text is cut at sentence ends into cards of at most
 * [MAX_CHARS] characters (a single longer sentence stays whole).
 */
object Cards {
    const val MAX_CHARS = 110
    // Sentence ends in Latin, Arabic (\u061F) and Urdu/Persian (\u06D4) punctuation, followed by white space.
    private val sentenceEnd = Regex("(?<=[.!?\u061F\u06D4])\\s+")

    fun split(text: String): List<String> {
        val cards = ArrayList<String>()
        var current = ""
        for (sentence in text.trim().split(sentenceEnd).filter { it.isNotBlank() }) {
            if (current.isNotEmpty() && current.length + 1 + sentence.length > MAX_CHARS) {
                cards += current
                current = sentence
            } else current = if (current.isEmpty()) sentence else "$current $sentence"
        }
        if (current.isNotEmpty()) cards += current
        return cards.ifEmpty { listOf(text) }
    }
}

/** The texts read aloud for a screen, in order. Each is one pre-recorded clip. */
object VoiceScript {
    fun forScreen(screen: Screen): List<String> = when (screen) {
        is Screen.Opener -> listOf(screen.text, screen.yes, screen.no, screen.unsure)
        is Screen.Question -> listOf(screen.node.text) + screen.node.answers.map { it.label }
        is Screen.Ending -> screen.lines
        // The whole step is read on its first card; the following cards of the same step are silent.
        is Screen.Step -> if (screen.page == 0) listOfNotNull(screen.step.title, screen.step.body, screen.extra) else emptyList()
        is Screen.Finished -> listOf(screen.text)
    }
}
