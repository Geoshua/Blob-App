package com.geoshua.childsafety.core.handoff

import com.geoshua.childsafety.core.AppId
import com.geoshua.childsafety.core.questionnaire.QFlag
import com.geoshua.childsafety.core.risk.Scenario
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadBuilderTest {

    @Test
    fun matchesTheSpecExample() {
        val p = Payload(
            scenario = Scenario.SEXTORTION,
            flags = setOf(QFlag.PAYMENT_DEMANDED, QFlag.IMAGE_SENT),
            ageBand = AgeBand.AGE_13_15,
            language = Language.DE,
            region = Region.DE_BY,
            platform = AppId.INSTAGRAM,
        )
        assertEquals(
            "https://wiki.example/help/#v=1&s=sextortion&f=image_sent,payment_demanded&a=13-15&l=de&r=DE-BY&p=instagram",
            PayloadBuilder.url("https://wiki.example/help/", p),
        )
    }

    @Test
    fun minimalPayload() {
        assertEquals("v=1&s=unsure&l=en", PayloadBuilder.fragment(Payload(Scenario.UNSURE)))
    }

    @Test
    fun baseFragmentIsReplaced() {
        assertEquals("https://x/help/#v=1&s=meeting&l=en", PayloadBuilder.url("https://x/help/#old", Payload(Scenario.MEETING)))
    }

    /** Property: whatever the input, every key and value comes from the fixed enums. */
    @Test
    fun onlyEnumValuesEverAppear() {
        val allowed = mapOf(
            "v" to setOf("1"),
            "s" to Scenario.entries.map { it.key }.toSet(),
            "a" to AgeBand.entries.map { it.key }.toSet(),
            "l" to Language.entries.map { it.key }.toSet(),
            "r" to Region.entries.map { it.key }.toSet(),
            "p" to AppId.entries.map { it.name.lowercase() }.toSet(),
        )
        val flagKeys = QFlag.entries.map { it.key }.toSet()
        val rnd = Random(7)
        fun <T> maybe(list: List<T>): T? = if (rnd.nextBoolean()) list.random(rnd) else null
        repeat(2000) {
            val p = Payload(
                scenario = Scenario.entries.random(rnd),
                flags = QFlag.entries.filter { rnd.nextBoolean() }.toSet(),
                ageBand = maybe(AgeBand.entries),
                language = Language.entries.random(rnd),
                region = maybe(Region.entries),
                platform = maybe(AppId.entries),
            )
            val fragment = PayloadBuilder.fragment(p)
            assertTrue(fragment, fragment.matches(Regex("[a-z0-9=&,_-]+", RegexOption.IGNORE_CASE)))
            for (pair in fragment.split('&')) {
                val (k, v) = pair.split('=', limit = 2)
                if (k == "f") assertTrue(v.split(',').all { it in flagKeys })
                else assertTrue("$k=$v", v in allowed.getValue(k))
            }
        }
    }

    @Test
    fun languageFromLocaleTag() {
        assertEquals(Language.DE, Language.fromTag("de-AT"))
        assertEquals(Language.EN, Language.fromTag("fr"))
        assertEquals(Language.EN, Language.fromTag(null))
    }
}
