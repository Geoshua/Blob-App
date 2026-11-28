package com.geoshua.childsafety.core.questionnaire

import com.geoshua.childsafety.core.risk.Scenario
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionnaireTest {
    private val dir = File("src/main/assets/questionnaire")
    private val languages = listOf("en", "de")

    /** SPEC-app.md 3.6: trees shipped in v1. SCAM goes to the "unsure" tree. */
    private val shipped = Scenario.entries - Scenario.SCAM

    private fun tree(scenario: Scenario, lang: String) =
        Tree.fromJson(File(dir, "${scenario.key}.$lang.json").readText(Charsets.UTF_8))

    @Test
    fun everyShippedTreeExistsAndIsValid() {
        for (s in shipped) for (lang in languages) {
            val t = tree(s, lang)
            assertEquals("${s.key}.$lang", t.id)
            assertEquals(emptyList<String>(), t.validate())
        }
    }

    @Test
    fun languagesHaveTheSameShape() {
        for (s in shipped) {
            val en = tree(s, "en")
            val de = tree(s, "de")
            assertEquals(en.start, de.start)
            assertEquals(en.nodes.keys, de.nodes.keys)
            for ((id, n) in en.nodes) {
                val other = de.nodes.getValue(id)
                when (n) {
                    is Node.Question -> {
                        other as Node.Question
                        assertEquals(n.answers.map { Triple(it.icon, it.next, it.set) }, other.answers.map { Triple(it.icon, it.next, it.set) })
                    }
                    is Node.End -> assertEquals(n.outcome, (other as Node.End).outcome)
                }
            }
        }
    }

    @Test
    fun textAvoidsWordsThatJudge() {
        val banned = listOf("abuse", "victim", "missbrauch", "opfer", "danger score", "risk")
        for (s in shipped) for (lang in languages) {
            val text = File(dir, "${s.key}.$lang.json").readText(Charsets.UTF_8).lowercase()
            for (w in banned) assertFalse("${s.key}.$lang contains '$w'", w in text)
        }
    }

    @Test
    fun validatorCatchesBrokenTrees() {
        val broken = Tree.fromJson(
            """{"id":"x","version":1,"start":"q1","nodes":{
              "q1":{"text":"?","answers":[{"label":"Ja","icon":"yes","next":"nowhere","set":["made_up"]}]}}}""",
        )
        val errors = broken.validate()
        assertTrue(errors.any { "answers" in it })
        assertTrue(errors.any { "missing node" in it })
        assertTrue(errors.any { "unknown flag" in it })
        assertTrue(errors.any { "don't know" in it })
    }

    @Test
    fun sessionCollectsFlagsAndGoesBack() {
        val s = Session(tree(Scenario.SEXTORTION, "en"))
        assertEquals(1, s.questionNumber)
        s.answer(0) // yes, pressure -> threat_made
        s.answer(0) // asked for money -> payment_demanded
        s.answer(1) // did not send a picture
        assertEquals(setOf(QFlag.THREAT_MADE, QFlag.PAYMENT_DEMANDED), s.flags)
        s.back()
        s.answer(0) // changed mind: sent a picture
        assertEquals(setOf(QFlag.THREAT_MADE, QFlag.PAYMENT_DEMANDED, QFlag.IMAGE_SENT), s.flags)
        assertNull(s.outcome)
        s.answer(2)
        assertEquals(Outcome.NEEDS_HELP, s.outcome)
        val end = s.node as Node.End
        assertEquals(3, end.lines.size)
    }

    @Test
    fun noEndsTheCheckInWithoutConsequence() {
        val s = Session(tree(Scenario.SEXTORTION, "de"))
        s.answer(1)
        assertEquals(Outcome.ALL_OK, s.outcome)
        assertTrue(s.flags.isEmpty())
    }
}
