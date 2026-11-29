package com.geoshua.childsafety.core.intervene

import com.geoshua.childsafety.core.guide.ActionKind
import com.geoshua.childsafety.core.guide.Guide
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
    ) : Screen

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
) {
    private val questions = Session(tree)
    private val extraFlags = HashSet<QFlag>()
    private var steps: List<GuideStep> = emptyList()
    private var stepIndex = 0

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
                if (s.index == 0) return false
                stepIndex--
                screen = stepScreen()
            }
            else -> return false
        }
        return true
    }

    /**
     * Applies a guide button. NEXT, JUMP and DONE move inside the guide and return null; every
     * other kind is returned for the caller to carry out (dial, open an app), the step stays.
     */
    fun act(action: GuideAction): GuideAction? {
        if (screen !is Screen.Step) return null
        when (action.kind) {
            ActionKind.NEXT -> {
                if (stepIndex < steps.lastIndex) {
                    stepIndex++
                    screen = stepScreen()
                } else screen = Screen.Finished(openers.finished)
            }
            ActionKind.JUMP -> {
                val i = steps.indexOfFirst { it.id == action.to }
                if (i >= 0) {
                    stepIndex = i
                    screen = stepScreen()
                }
            }
            ActionKind.DONE -> screen = Screen.Finished(openers.finished)
            else -> return action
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
        steps = guide.select(flags, questions.unsureOn)
        stepIndex = 0
        return if (steps.isEmpty()) Screen.Finished(openers.finished) else stepScreen()
    }

    private fun stepScreen(): Screen {
        val step = steps[stepIndex]
        return Screen.Step(stepIndex, steps.size, step, step.extraFor(cues), canGoBack = stepIndex > 0)
    }
}

/** The texts read aloud for a screen, in order. Each is one pre-recorded clip. */
object VoiceScript {
    fun forScreen(screen: Screen): List<String> = when (screen) {
        is Screen.Opener -> listOf(screen.text, screen.yes, screen.no, screen.unsure)
        is Screen.Question -> listOf(screen.node.text) + screen.node.answers.map { it.label }
        is Screen.Ending -> screen.lines
        is Screen.Step -> listOfNotNull(screen.step.title, screen.step.body, screen.extra)
        is Screen.Finished -> listOf(screen.text)
    }
}
