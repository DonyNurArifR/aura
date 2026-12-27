package com.aura.app.data

import com.aura.core.Decision
import com.aura.core.Policy
import com.aura.core.ToolCatalog
import org.junit.Assert.assertEquals
import org.junit.Test

class RuntimePolicyTest {
    private val all = setOf("notes", "calendar", "alarm", "timer", "contacts", "phone", "messaging", "memory", "knowledge", "web")
    private fun state(s: Settings, policies: Map<String, Policy> = emptyMap()) =
        StoreState(models = emptyList(), installs = emptyMap(), activeModelId = null, settings = s, policies = policies, memories = emptyList(), sources = emptyList())
    private fun decide(engine: com.aura.core.PolicyEngine, tool: String) = engine.decide(ToolCatalog.byName(tool)!!)

    @Test fun anAppThatIsSwitchedOffHasEveryToolDenied() {
        val engine = runtimePolicyFor(state(Settings(useNotes = false)), all)
        assertEquals(Decision.DENY, decide(engine, "notes.search"))
        assertEquals(Decision.DENY, decide(engine, "calendar.get_events"))
    }

    @Test fun switchingAnAppOnAllowsItsReadsAndAsksForChanges() {
        val engine = runtimePolicyFor(state(Settings(useNotes = true)), all)
        assertEquals(Decision.ALLOW, decide(engine, "notes.search"))
        assertEquals(Decision.ASK, decide(engine, "notes.delete"))
    }

    @Test fun confirmAllWritesTurnsAnAutonomousWriteIntoAsk() {
        val s = state(Settings(useNotes = true, confirmAllWrites = true), mapOf("notes.create" to Policy.AUTONOMOUS))
        assertEquals(Decision.ASK, decide(runtimePolicyFor(s, all), "notes.create"))
        val loose = state(Settings(useNotes = true, confirmAllWrites = false), mapOf("notes.create" to Policy.AUTONOMOUS))
        assertEquals(Decision.ALLOW, decide(runtimePolicyFor(loose, all), "notes.create"))
    }

    @Test fun aToolTheBuildDoesNotHaveIsDeniedEvenWhenItsSwitchIsOn() {
        val engine = runtimePolicyFor(state(Settings(useCalendar = true)), setOf("notes", "memory", "knowledge"))
        assertEquals(Decision.DENY, decide(engine, "calendar.get_events"))
    }

    @Test fun theFilesToolsAreNeverOffered() {
        assertEquals(Decision.DENY, decide(runtimePolicyFor(state(Settings(useNotes = true)), all), "files.search"))
    }

    @Test fun storedRefusalsStayRefused() {
        val s = state(Settings(useNotes = true), mapOf("notes.search" to Policy.DENIED))
        assertEquals(Decision.DENY, decide(runtimePolicyFor(s, all), "notes.search"))
    }

    @Test fun theWebIsOffUntilItsSwitchIsOnAndThenOnlyEverAsks() {
        val off = runtimePolicyFor(state(Settings()), all)
        assertEquals(Decision.DENY, decide(off, "web.search"))
        assertEquals(Decision.DENY, decide(off, "web.read_page"))
        val on = runtimePolicyFor(state(Settings(useWeb = true)), all)
        assertEquals(Decision.ASK, decide(on, "web.search"))
        assertEquals(Decision.ASK, decide(on, "web.read_page"))
        // A stored "allow" does not make a request to the network silent.
        val allowed = runtimePolicyFor(state(Settings(useWeb = true, confirmAllWrites = false), mapOf("web.search" to Policy.AUTONOMOUS)), all)
        assertEquals(Decision.ASK, decide(allowed, "web.search"))
    }

    @Test fun aBuildWithoutTheWebLibraryDeniesTheWebEvenWhenItsSwitchIsOn() {
        val engine = runtimePolicyFor(state(Settings(useWeb = true)), setOf("notes", "memory", "knowledge"))
        assertEquals(Decision.DENY, decide(engine, "web.search"))
    }

    @Test fun theWebSwitchAndTheAddressDefaultToOffAndEmpty() {
        assertEquals(false, Settings().useWeb)
        assertEquals("", Settings().searchAddress)
    }
}
