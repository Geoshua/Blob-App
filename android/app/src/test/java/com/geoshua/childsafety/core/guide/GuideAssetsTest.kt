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
                            assertTrue("loop in ${s.key}.$lang", guard++ < 60)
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

    /**
     * Every text of the dialog with the place it sits at. `tools/voice/generate.py`
     * (dialog_texts) builds the same places; "voiced" in voices.json selects among them.
     */
    private fun dialogTexts(lang: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (s in shipped) {
            for ((id, node) in tree(s, lang).nodes) when (node) {
                is Node.Question -> {
                    out += "questionnaire/${s.key}/$id/text" to node.text
                    node.answers.forEachIndexed { i, a -> out += "questionnaire/${s.key}/$id/answer/$i" to a.label }
                }
                is Node.End -> node.lines.forEachIndexed { i, line -> out += "questionnaire/${s.key}/${node.outcome}/$i" to line }
            }
            for (step in guide(s, lang).steps) {
                out += "guide/${s.key}/${step.id}/title" to step.title
                out += "guide/${s.key}/${step.id}/body" to step.body
                step.extraText?.let { out += "guide/${s.key}/${step.id}/extra" to it }
                step.frontTitle?.let { out += "guide/${s.key}/${step.id}/front_title" to it }
            }
        }
        val o = openers(lang)
        out += listOf("yes" to o.yes, "no" to o.no, "unsure" to o.unsure, "no_end" to o.noEnd, "finished" to o.finished)
            .map { (k, t) -> "guide/openers/$k" to t }
        out += o.byScenario.map { (k, t) -> "guide/openers/opener/$k" to t }
        return out.map { (p, t) -> p to t.trim() }.filter { it.second.isNotEmpty() }
    }

    /** The "voiced" patterns of tools/voice/voices.json; `*` stands for any run of characters. */
    private fun voicedPatterns(): List<Regex> {
        val config = org.json.JSONObject(File("../../tools/voice/voices.json").readText(Charsets.UTF_8))
        val list = config.getJSONArray("voiced")
        return (0 until list.length()).map { i ->
            Regex(list.getString(i).split("*").joinToString(".*") { Regex.escape(it) })
        }
    }

    /**
     * SPEC-v2.1.md 2.4: voice is a bonus for chosen calming lines. A language with a voice has a
     * current clip for every chosen text and none for any other, so changed wording without a
     * new recording fails here, and so does a clip nobody chose.
     */
    @Test
    fun voiceManifestHoldsExactlyTheChosenTexts() {
        val file = File(assets, "voice/manifest.json")
        if (!file.exists()) return // no clips recorded yet
        val manifest = VoiceManifest.fromJson(file.readText(Charsets.UTF_8))
        val patterns = voicedPatterns()
        for (lang in languages) {
            if (!manifest.hasLanguage(lang)) continue
            val all = dialogTexts(lang)
            val chosen = all.filter { (place, _) -> patterns.any { it.matches(place) } }.map { it.second }.toSet()
            assertTrue("$lang: nothing chosen for voice", chosen.isNotEmpty())
            val missing = chosen.filter { text ->
                val clip = manifest.fileFor(lang, text)
                clip == null || !File(assets, "voice/$clip").exists()
            }
            assertTrue("$lang: ${missing.size} chosen texts without a current clip, e.g. ${missing.take(3)}. Run tools/voice/generate.py --write", missing.isEmpty())
            val unchosen = all.map { it.second }.toSet().filter { it !in chosen && manifest.fileFor(lang, it) != null }
            assertTrue("$lang: clips for texts that are not chosen: ${unchosen.take(3)}", unchosen.isEmpty())
        }
    }

    /** The lines kept out of the voice on purpose must never be chosen by a pattern. */
    @Test
    fun voiceNeverReadsOpenersQuestionsOrPhoneNumbers() {
        val patterns = voicedPatterns()
        for (lang in languages) {
            for ((place, text) in dialogTexts(lang)) {
                if (patterns.none { it.matches(place) }) continue
                assertFalse("$lang $place: Urgent opener is voiced", place.startsWith("guide/openers/opener/"))
                assertFalse("$lang $place: question or answer is voiced", place.endsWith("/text") || "/answer/" in place)
                assertFalse("$lang $place: voiced text has a phone number: $text", Regex("\\d{3}").containsMatchIn(text))
            }
        }
    }
}
