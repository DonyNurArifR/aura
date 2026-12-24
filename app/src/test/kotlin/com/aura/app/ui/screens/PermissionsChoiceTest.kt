package com.aura.app.ui.screens

import com.aura.core.Policy
import com.aura.core.ToolCatalog
import org.junit.Test
import kotlin.test.assertEquals

class PermissionsChoiceTest {
    private val read = ToolCatalog.byName("notes.search")!!
    private val write = ToolCatalog.byName("notes.create")!!
    private val delete = ToolCatalog.byName("notes.delete")!!

    @Test fun defaultsShowAllowForReadsAndAskForTheRest() {
        assertEquals("allow", choiceOf(read, null))
        assertEquals("ask", choiceOf(write, null))
        assertEquals("ask", choiceOf(delete, null))
    }

    @Test fun offAndAskAreShownAsStored() {
        assertEquals("off", choiceOf(read, Policy.DENIED))
        assertEquals("ask", choiceOf(read, Policy.ASK))
        assertEquals("off", choiceOf(write, Policy.DENIED))
    }

    @Test fun anOldAutonomousPolicyOnAWriteShowsAsAskBecauseItStillAsks() {
        assertEquals("ask", choiceOf(write, Policy.AUTONOMOUS))
    }

    @Test fun choicesMapBackToPolicies() {
        assertEquals(Policy.AUTONOMOUS, policyOf("allow"))
        assertEquals(Policy.ASK, policyOf("ask"))
        assertEquals(Policy.DENIED, policyOf("off"))
    }
}
