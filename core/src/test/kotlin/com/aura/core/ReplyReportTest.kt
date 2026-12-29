package com.aura.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReplyReportTest {
    @Test fun theNoteNamesTheReasonTheModelAndTheReply() {
        val note = ReplyReport.build(ReplyReport.Reason.UNSAFE, "  Here is the reply.  ", "Gemma 4 E2B", "2.1.0")
        assertTrue("Reason: Harmful or unsafe" in note)
        assertTrue("Model: Gemma 4 E2B" in note && "App version: 2.1.0" in note)
        assertTrue("Reply:\nHere is the reply.\n" in note)
        assertTrue(ReplyReport.ISSUES_URL in note)
    }

    @Test fun aLongReplyIsCutAndSaysSo() {
        val note = ReplyReport.build(ReplyReport.Reason.FALSE, "x".repeat(5_000), null, "")
        assertTrue("[cut: 3000 more characters not included]" in note)
        assertTrue(note.length < ReplyReport.MAX_REPLY + 600)
        assertTrue("Model: unknown" in note && "App version: unknown" in note)
    }

    @Test fun nothingButTheReplyIsIncluded() {
        val note = ReplyReport.build(ReplyReport.Reason.OTHER, "reply", "m", "1")
        assertFalse("user" in note.lowercase().replace("the user", ""))
        assertTrue("not the rest of the chat" in note)
    }
}
