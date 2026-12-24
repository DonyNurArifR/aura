package com.aura.core

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpeechTextTest {
    @Test fun marksAreDroppedAndLinksKeepTheirWords() {
        assertEquals("Hello world and docs.", SpeechText.forSpeech("**Hello** _world_ and [docs](https://x.y/z)."))
    }

    @Test fun codeBlocksAreNotReadAndBareLinksAreShortened() {
        val out = SpeechText.forSpeech("Run this:\n```\nrm -rf /\n```\nThen see https://example.com/a/b?c=d now")
        assertFalse("rm -rf" in out, out)
        assertTrue("code not read aloud" in out, out)
        assertTrue("a link" in out && "example.com" !in out, out)
    }

    @Test fun listsBecomeSentencesWithoutBulletSymbols() {
        val out = SpeechText.forSpeech("Tips:\n- First\n- Second\n1. Third")
        assertEquals("Tips: First Second Third", out)
    }

    @Test fun emptyStaysEmpty() = assertEquals("", SpeechText.forSpeech("  ```\n```  "). replace("(code not read aloud)", "").trim())
}

class EndpointerTest {
    private val rate = 16_000
    private val frame = rate * 30 / 1000
    private fun tone(amp: Float) = FloatArray(frame) { (amp * sin(2 * PI * 220 * it / rate)).toFloat() }
    private fun quiet() = FloatArray(frame) { 0.001f * sin(it.toFloat()) }
    private fun Endpointer.feed(frames: Int, make: () -> FloatArray) { repeat(frames) { accept(make()) } }

    @Test fun stopsAfterSilenceFollowingSpeech() {
        val e = Endpointer(rate)
        e.feed(10, ::quiet)
        e.feed(40, { tone(0.3f) })
        assertEquals(Endpointer.State.SPEAKING, e.state)
        e.feed(50, ::quiet) // 1.5 s
        assertEquals(Endpointer.State.DONE_SPOKE, e.state)
        assertTrue(e.audio().size >= 90 * frame)
    }

    @Test fun givesUpWhenNobodySpeaks() {
        val e = Endpointer(rate, startTimeoutSeconds = 2f)
        e.feed(100, ::quiet)
        assertEquals(Endpointer.State.DONE_SILENT, e.state)
    }

    @Test fun stopsAtTheTimeLimitEvenIfSomeoneKeepsTalking() {
        val e = Endpointer(rate, maxSeconds = 3f)
        e.feed(200, { tone(0.3f) })
        assertEquals(Endpointer.State.DONE_LIMIT, e.state)
        assertTrue(e.audio().size <= 3 * rate + frame)
    }

    @Test fun aBriefPauseDoesNotEndTheSentence() {
        val e = Endpointer(rate)
        e.feed(30, { tone(0.3f) }); e.feed(20, ::quiet); e.feed(30, { tone(0.3f) })
        assertEquals(Endpointer.State.SPEAKING, e.state)
    }

    @Test fun noisyRoomsDoNotCountAsSpeech() {
        val e = Endpointer(rate, startTimeoutSeconds = 2f)
        e.feed(100, { tone(0.015f) }) // steady hum, below the speech floor
        assertEquals(Endpointer.State.DONE_SILENT, e.state)
    }

    @Test fun framesAfterTheEndAreIgnored() {
        val e = Endpointer(rate, startTimeoutSeconds = 1f)
        e.feed(60, ::quiet)
        val size = e.audio().size
        e.accept(tone(0.5f))
        assertEquals(size, e.audio().size)
    }
}
