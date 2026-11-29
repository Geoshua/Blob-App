package com.geoshua.childsafety.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** SPEC-v2.md 7 "Log" and "Time, offline": hash chain, signature, and the phone's own clock values. */
class EvidenceLogTest {

    private class SoftwareSigner : Signer {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        override val publicKey: PublicKey get() = pair.public
        override fun sign(data: ByteArray): ByteArray =
            Signature.getInstance("SHA256withECDSA").run { initSign(pair.private); update(data); sign() }
    }

    /** A phone clock for tests: every call is one second later, in the same boot. */
    private class FakeClock(var utc: Long = 1_795_896_000_000, var elapsed: Long = 50_000, var boot: Int = 7) : TimeSource {
        override fun now() = CaptureTime(utc, "Europe/Berlin", autoTime = true, elapsedRealtimeMs = elapsed, bootCount = boot)
            .also { utc += 1_000; elapsed += 1_000 }
    }

    private fun draft(text: String, shot: String, at: CaptureTime): EvidenceEntry {
        val messages = listOf(VisibleMessage("OTHER", text, "21:41"))
        return EvidenceEntry(
            index = 0, caseId = "c_test",
            capturedAtUtc = EvidenceLog.utc(at.utcMillis), timeZone = at.timeZoneId, autoTime = at.autoTime,
            elapsedRealtimeMs = at.elapsedRealtimeMs, bootCount = at.bootCount,
            app = "com.instagram.android", conversationTitle = "lena.x_22", messagesVisible = messages,
            screenshotSha256 = shot, textSha256 = EvidenceLog.textHash(messages),
            maskedRegions = listOf(listOf(64, 880, 1016, 1620)), keptRegions = emptyList(),
            maskPolicy = Masking.POLICY_MEDIA, cueNames = listOf("threat_expose"), prevEntryHash = "",
        )
    }

    private fun shots(i: Int): String = EvidenceLog.sha256Hex(byteArrayOf(i.toByte()))

    private fun chain(signer: Signer, n: Int, clock: TimeSource = FakeClock()): List<EvidenceEntry> {
        val out = ArrayList<EvidenceEntry>()
        repeat(n) { out.add(EvidenceLog.seal(draft("message $it", shots(it), clock.now()), out.lastOrNull(), signer)) }
        return out
    }

    @Test fun canonicalJsonIsSortedAndStable() {
        assertEquals(
            """{"a":[1,2],"b":"x\"y","c":null,"d":true,"e":1795896000000}""",
            CanonicalJson.write(mapOf("e" to 1_795_896_000_000L, "c" to null, "d" to true, "b" to "x\"y", "a" to listOf(1, 2))),
        )
    }

    @Test fun intactChainVerifies() {
        val signer = SoftwareSigner()
        val entries = chain(signer, 4)
        assertEquals(VerifyResult.Ok(4), EvidenceLog.verify(entries, signer.publicKey, ::shots))
        assertEquals(EvidenceLog.GENESIS, entries[0].prevEntryHash)
        assertEquals(entries[2].entryHash, entries[3].prevEntryHash)
        assertEquals(VerifyResult.Ok(0), EvidenceLog.verify(emptyList(), signer.publicKey, ::shots))
    }

    @Test fun entryRecordsThePhoneClockAndWhatAClockChangeCannotTouch() {
        val e = chain(SoftwareSigner(), 2)[1]
        assertEquals("2026-11-28T20:00:01.000Z", e.capturedAtUtc)
        assertEquals("Europe/Berlin", e.timeZone)
        assertTrue(e.autoTime)
        assertEquals(51_000L, e.elapsedRealtimeMs)
        assertEquals(7, e.bootCount)
        // All of it is inside the signed part.
        val body = EvidenceLog.body(e)
        for (key in listOf("capturedAtUtc", "timeZone", "autoTime", "elapsedRealtimeMs", "bootCount", "cueNames")) {
            assertTrue(key, body.containsKey(key))
        }
        assertFalse(body.containsKey("entryHash"))
        assertFalse(body.containsKey("signature"))
    }

    @Test fun jsonRoundTripKeepsTheChainValid() {
        val signer = SoftwareSigner()
        val original = chain(signer, 3)
        val entries = original.map { EvidenceLog.fromJson(EvidenceLog.toJson(it)) }
        assertEquals(original, entries)
        assertEquals(VerifyResult.Ok(3), EvidenceLog.verify(entries, signer.publicKey, ::shots))
    }

    @Test fun anyTamperingIsDetected() {
        val signer = SoftwareSigner()
        val good = chain(signer, 4)
        fun broken(entries: List<EvidenceEntry>, shot: (Int) -> String? = ::shots) =
            EvidenceLog.verify(entries, signer.publicKey, shot) as VerifyResult.Broken

        // message text edited
        val edited = good.toMutableList().also {
            it[1] = it[1].copy(messagesVisible = listOf(VisibleMessage("OTHER", "something else", "21:41")))
        }
        assertEquals(1, broken(edited).index)
        // one byte of a screenshot changed on disk, or the file gone
        assertEquals("screenshot", broken(good) { i -> if (i == 2) shots(99) else shots(i) }.reason)
        assertEquals("screenshot", broken(good) { i -> if (i == 2) null else shots(i) }.reason)
        // an entry removed from the middle
        assertEquals(1, broken(good.filterIndexed { i, _ -> i != 1 }).index)
        // chain rebuilt from scratch by someone without the Keystore key
        assertEquals("signature", broken(chain(SoftwareSigner(), 4)).reason)
        // masked region list altered after the fact
        val remasked = good.toMutableList().also { it[0] = it[0].copy(maskedRegions = emptyList()) }
        assertEquals("entry hash", broken(remasked).reason)
        // the capture time moved, or "automatic time" claimed afterwards
        val redated = good.toMutableList().also { it[3] = it[3].copy(capturedAtUtc = "2026-01-01T00:00:00.000Z") }
        assertEquals(3, broken(redated).index)
        val reclaimed = good.toMutableList().also { it[0] = it[0].copy(autoTime = false) }
        assertEquals("entry hash", broken(reclaimed).reason)
    }

    @Test fun orderIsFixedByTimeSinceBootAndBootCount() {
        val signer = SoftwareSigner()
        // The wall clock is set back a year between two captures: still a valid chain, because
        // the time since boot went on.
        val clock = FakeClock()
        val first = EvidenceLog.seal(draft("a", shots(0), clock.now()), null, signer)
        clock.utc -= 365L * 24 * 3600 * 1000
        val second = EvidenceLog.seal(draft("b", shots(1), clock.now()), first, signer)
        assertEquals(VerifyResult.Ok(2), EvidenceLog.verify(listOf(first, second), signer.publicKey, ::shots))

        // After a restart the time since boot starts again, and the boot count is higher.
        clock.boot = 8; clock.elapsed = 1_000
        val third = EvidenceLog.seal(draft("c", shots(2), clock.now()), second, signer)
        assertEquals(VerifyResult.Ok(3), EvidenceLog.verify(listOf(first, second, third), signer.publicKey, ::shots))

        // A properly signed entry that claims to be from before its predecessor is not accepted.
        clock.boot = 8; clock.elapsed = 10
        val early = EvidenceLog.seal(draft("d", shots(3), clock.now()), third, signer)
        assertEquals(VerifyResult.Broken(3, "order"), EvidenceLog.verify(listOf(first, second, third, early), signer.publicKey, ::shots))
        clock.boot = 6
        val earlierBoot = EvidenceLog.seal(draft("d", shots(3), clock.now()), third, signer)
        assertEquals(VerifyResult.Broken(3, "order"), EvidenceLog.verify(listOf(first, second, third, earlierBoot), signer.publicKey, ::shots))
    }
}
