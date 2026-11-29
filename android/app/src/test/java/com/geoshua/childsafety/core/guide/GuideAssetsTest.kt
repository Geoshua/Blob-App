package com.geoshua.childsafety.core.guide

import com.geoshua.childsafety.core.intervene.CheckInSession
import com.geoshua.childsafety.core.intervene.OpenerAnswer
import com.geoshua.childsafety.core.intervene.Screen
import com.geoshua.childsafety.core.questionnaire.Node
import com.geoshua.childsafety.core.questionnaire.Tree
import com.geoshua.childsafety.core.risk.Scenario
import com.geoshua.childsafety.core.voice.VoiceManifest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled guide, opener and voice files (tests run in android/app). */
class GuideAssetsTest {
    private val assets = File("src/main/assets")
    private val languages = listOf("en", "de")
    private val shipped = Scenario.entries - Scenario.SCAM

    private fun guide(s: Scenario, lang: String) = Guide.fromJson(File(assets, "guide/${s.key}.$lang.json").readText(Charsets.UTF_8))
    private fun openers(lang: String) = Openers.fromJson(File(assets, "guide/openers.$lang.json").readText(Charsets.UTF_8))
    private fun tree(s: Scenario, lang: String) = Tree.fromJson(File(assets, "questionnaire/${s.key}.$lang.json").readText(Charsets.UTF_8))

    @Test
    fun everyGuideExistsAndIsValid() {
        for (s in shipped) for (lang in languages) {
            val g = guide(s, lang)
            assertEquals("${s.key}.$lang", g.id)
            assertEquals(emptyList<String>(), g.validate())
        }
    }

    @Test
    fun languagesHaveTheSameShape() {
        for (s in shipped) {
            val en = guide(s, "en")
            val de = guide(s, "de")
            fun shape(g: Guide) = g.steps.map { st ->
                listOf(st.id, st.icon, st.extraCue, st.showIf, st.frontIfFlag, st.actions.map { Triple(it.kind, it.to, it.number) })
            }
            assertEquals(s.key, shape(en), shape(de))
        }
        assertEquals(openers("en").byScenario.keys, openers("de").byScenario.keys)
    }

    @Test
    fun everyScenarioHasAnOpener() {
        for (lang in languages) {
            val o = openers(lang)
            for (s in shipped) assertTrue("${s.key}.$lang", !o.byScenario[s.key].isNullOrBlank())
            assertTrue(o.finished.isNotBlank() && o.noEnd.isNotBlank())
        }
    }

    @Test
    fun conditionsNameRealQuestions() {
        for (s in shipped) for (lang in languages) {
            val nodes = tree(s, lang).nodes
            for (step in guide(s, lang).steps) {
                val q = step.showIf?.orUnsureOn ?: continue
                assertTrue("${s.key}.$lang ${step.id}: '$q' is not a question", nodes[q] is Node.Question)
            }
        }
    }

    /** Every way through questions and guide ends, never loops, and never shows an empty screen. */
    @Test
    fun everyPathThroughEveryCheckInEnds() {
        for (s in shipped) for (lang in languages) for (urgent in listOf(false, true)) {
            var paths = 0
            fun walk(answers: List<Int>) {
                val session = CheckInSession(tree(s, lang), guide(s, lang), openers(lang), s.key, urgent, setOf("deadline"))
                if (urgent) session.answerOpener(OpenerAnswer.UNSURE)
                answers.forEach(session::answer)
                when (val screen = session.screen) {
                    is Screen.Question -> screen.node.answers.indices.forEach { walk(answers + it) }
                    is Screen.Ending -> { assertTrue(screen.lines.isNotEmpty()); paths++ }
                    is Screen.Step -> {
                        var guard = 0
                        while (session.screen is Screen.Step) {
                            val step = (session.screen as Screen.Step)
                            assertTrue(step.count in 1..Guide.MAX_STEPS)
                            val forward = step.step.actions.first { it.kind == ActionKind.NEXT || it.kind == ActionKind.DONE }
                            session.act(forward)
                            assertTrue("loop in ${s.key}.$lang", guard++ < 20)
                        }
                        assertTrue(session.screen is Screen.Finished)
                        paths++
                    }
                    else -> error("unexpected $screen")
                }
            }
            walk(emptyList())
            assertTrue("${s.key}.$lang", paths > 2)
        }
    }

    @Test
    fun textAvoidsWordsThatJudgeAndShouting() {
        val banned = listOf("abuse", "victim", "offender", "missbrauch", "opfer", "täter")
        for (file in File(assets, "guide").listFiles { f -> f.name.endsWith(".json") }!!) {
            val text = file.readText(Charsets.UTF_8)
            for (w in banned) assertFalse("${file.name} contains '$w'", w in text.lowercase())
            assertFalse("${file.name} has an exclamation mark", '!' in text)
        }
    }

    /** Every text the dialog can read aloud. `tools/voice/generate.py` collects the same list. */
    private fun voicedTexts(lang: String): Set<String> {
        val texts = LinkedHashSet<String>()
        for (s in shipped) {
            for (node in tree(s, lang).nodes.values) when (node) {
                is Node.Question -> { texts += node.text; texts += node.answers.map { it.label } }
                is Node.End -> texts += node.lines
            }
            for (step in guide(s, lang).steps) {
                texts += step.title
                texts += step.body
                step.extraText?.let(texts::add)
                step.frontTitle?.let(texts::add)
            }
        }
        val o = openers(lang)
        texts += listOf(o.yes, o.no, o.unsure, o.noEnd, o.finished)
        texts += o.byScenario.values
        return texts.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    /**
     * SPEC-v2.md 6.4: a language either has no voice at all (speaker button hidden) or a current
     * clip for every text. Changed wording without a new recording fails here.
     */
    @Test
    fun voiceManifestCoversEveryTextOfALanguageItClaims() {
        val file = File(assets, "voice/manifest.json")
        if (!file.exists()) return // no clips recorded yet
        val manifest = VoiceManifest.fromJson(file.readText(Charsets.UTF_8))
        for (lang in languages) {
            if (!manifest.hasLanguage(lang)) continue
            val missing = voicedTexts(lang).filter { text ->
                val clip = manifest.fileFor(lang, text)
                clip == null || !File(assets, "voice/$clip").exists()
            }
            assertTrue("$lang: ${missing.size} texts without a current clip, e.g. ${missing.take(3)}. Run tools/voice/generate.py --write", missing.isEmpty())
        }
    }
}
