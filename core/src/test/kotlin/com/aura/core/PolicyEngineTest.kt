package com.aura.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PolicyEngineTest {
    private val read = ToolSpec("calendar.get_events", "", SideEffect.READ)
    private val write = ToolSpec("calendar.create_event", "", SideEffect.WRITE)
    private val send = ToolSpec("messaging.prepare_message", "", SideEffect.COMMUNICATE)
    private val delete = ToolSpec("notes.delete", "", SideEffect.DELETE)

    private fun decide(spec: ToolSpec, policy: Policy?) =
        PolicyEngine(if (policy == null) emptyMap() else mapOf(spec.name to policy)).decide(spec)

    @Test fun defaultsAllowReadsAndAskForEverythingElse() {
        assertEquals(Decision.ALLOW, decide(read, null))
        for (s in listOf(write, send, delete)) assertEquals(Decision.ASK, decide(s, null))
    }

    @Test fun deniedBlocksEveryTool() {
        for (s in listOf(read, write, send, delete)) assertEquals(Decision.DENY, decide(s, Policy.DENIED))
    }

    @Test fun readOnlyBlocksAnySideEffect() {
        assertEquals(Decision.ALLOW, decide(read, Policy.READ_ONLY))
        for (s in listOf(write, send, delete)) assertEquals(Decision.DENY, decide(s, Policy.READ_ONLY))
    }

    @Test fun autonomousNeverCoversSensitiveActions() {
        assertEquals(Decision.ALLOW, decide(write, Policy.AUTONOMOUS))
        assertEquals(Decision.ASK, decide(send, Policy.AUTONOMOUS))
        assertEquals(Decision.ASK, decide(delete, Policy.AUTONOMOUS))
    }

    @Test fun savingAMemoryAlwaysAsksEvenWhenWritesAreAutonomous() {
        val memory = ToolCatalog.byName("memory.save")!!
        assertEquals(Decision.ASK, decide(memory, Policy.AUTONOMOUS))
        assertEquals(Decision.DENY, decide(memory, Policy.DENIED))
    }
}
