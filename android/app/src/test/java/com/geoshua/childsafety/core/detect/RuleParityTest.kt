package com.geoshua.childsafety.core.detect

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The Kotlin rule layer must give exactly what text-model/rules.py gives. The fixtures are
 * written by text-model/export_parity.py; re-run it after changing cues.json or rules.py.
 */
class RuleParityTest {

    @Test fun publicChatsMatchPython() {
        val stream = javaClass.getResourceAsStream("/parity_public.jsonl")
            ?: error("parity_public.jsonl missing: run text-model/export_parity.py")
        val lines = stream.bufferedReader(Charsets.UTF_8).readLines()
        assertTrue("fixture too small: ${lines.size}", check(lines) >= 200)
    }

    /** The threat and warning-sign chats live in the private data repository. */
    @Test fun privateChatsMatchPython() {
        val candidates = listOfNotNull(
            System.getenv("CSA_PRIVATE_DATA"),
            "../../../child-safety-app-data",
        ).map { File(it, "parity_private.jsonl") }
        val file = candidates.firstOrNull(File::exists)
        assumeTrue("private parity fixture not present", file != null)
        assertTrue(check(file!!.readLines(Charsets.UTF_8)) >= 100)
    }

    private fun check(lines: List<String>): Int {
        val window = realThresholds.windowMessages
        var chats = 0
        for (line in lines.filter(String::isNotBlank)) {
            val chat = JSONObject(line)
            val id = chat.getString("id")
            val texts = chat.getJSONArray("texts")
            val cues = chat.getJSONArray("cues")
            val windows = chat.getJSONArray("windows")
            val mine = ArrayList<Set<String>>()
            for (i in 0 until texts.length()) {
                val got = realCues.match(texts.getString(i))
                assertEquals("$id message $i: ${texts.getString(i)}", strings(cues.getJSONArray(i)), got)
                mine.add(got)
                val s = RuleScorer.score(mine.takeLast(window))
                val want = windows.getJSONArray(i)
                assertEquals("$id window $i sextortion", want.getDouble(0), s.sextortion, 1e-9)
                assertEquals("$id window $i blackmail", want.getDouble(1), s.blackmail, 1e-9)
                assertEquals("$id window $i grooming", want.getDouble(2), s.grooming, 1e-9)
            }
            chats++
        }
        return chats
    }

    private fun strings(a: JSONArray): Set<String> = (0 until a.length()).map(a::getString).toSet()
}
