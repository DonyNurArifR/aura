package com.aura.core

enum class Decision { ALLOW, ASK, DENY }

/** Decides whether a tool may run. The model has no way to influence this. */
class PolicyEngine(private val overrides: Map<String, Policy> = emptyMap()) {
    fun policyFor(spec: ToolSpec): Policy = overrides[spec.name] ?: spec.defaultPolicy

    fun decide(spec: ToolSpec): Decision = when (policyFor(spec)) {
        Policy.DENIED -> Decision.DENY
        // Anything that leaves the device needs a human every time, whatever the stored policy says: the query or address is
        // shown on the card, and "read only" or "autonomous" must not turn it into a silent request.
        else -> if (spec.network) Decision.ASK else decideLocal(spec)
    }

    private fun decideLocal(spec: ToolSpec): Decision = when (policyFor(spec)) {
        Policy.DENIED -> Decision.DENY
        Policy.READ_ONLY -> if (spec.sideEffect == SideEffect.READ) Decision.ALLOW else Decision.DENY
        Policy.ASK -> Decision.ASK
        // Sending and deleting always need a human, whatever the stored policy says. So does saving a memory: it goes into the
        // prompt of every later chat, so text planted in a note or a document must not be able to save itself.
        Policy.AUTONOMOUS ->
            if (spec.sideEffect == SideEffect.COMMUNICATE || spec.sideEffect == SideEffect.DELETE || spec.name == "memory.save") Decision.ASK
            else Decision.ALLOW
    }
}
