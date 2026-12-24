package com.aura.core

/**
 * What every [VectorStore] must do. No test framework here, so the same checks run as a plain JVM test in `core` and as
 * an instrumented test on a device. A new store gets a test class in each place that calls [all] and passes a way to
 * open a store: [open] is called with a name, and calling it again with the same name must open the same data (a restart). A store that is AutoCloseable is closed first.
 * Names are never reused between checks, so a store can keep each in its own folder.
 *
 * Vectors are unit length and 8 long, like the output of the embedder (it normalises), because some stores use a
 * quantised index that needs a few dimensions to tell vectors apart.
 */
object VectorStoreChecks {
    private const val DIM = 8

    private fun unit(vararg parts: Pair<Int, Float>): FloatArray {
        val v = FloatArray(DIM)
        parts.forEach { (i, x) -> v[i] = x }
        val n = kotlin.math.sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(DIM) { v[it] / n }
    }

    private fun e(key: String, hash: String, vector: FloatArray) = VectorEntry(key, hash, vector)

    class Check(val name: String, val run: suspend (open: (String) -> VectorStore) -> Unit)

    val all: List<Check> = listOf(
        Check("starts empty") { open ->
            val s = open("empty")
            check(s.hashes().isEmpty()) { "not empty" }
            check(s.version() == "") { "version should be empty" }
            check(s.nearest(unit(0 to 1f), 3).isEmpty()) { "nothing to find" }
        },
        Check("nearest is best first and honours the limit") { open ->
            val s = open("near")
            s.put(listOf(e("a", "h", unit(0 to 1f)), e("b", "h", unit(0 to 1f, 1 to 1f)), e("c", "h", unit(1 to 1f))))
            val two = s.nearest(unit(0 to 1f, 1 to 0.1f), 2)
            check(two.map { it.key } == listOf("a", "b")) { "order was ${two.map { it.key }}" }
            check(two[0].score > two[1].score) { "scores not descending" }
            check(s.nearest(unit(0 to 1f), 1).single().score > 0.95f) { "exact match should score about 1" }
            check(s.nearest(unit(0 to 1f), 10).size == 3) { "limit above the count returns all" }
        },
        Check("put replaces the same key and remove forgets") { open ->
            val s = open("replace")
            s.put(listOf(e("a", "one", unit(0 to 1f)), e("b", "h", unit(1 to 1f))))
            s.put(listOf(e("a", "two", unit(1 to 1f))))
            check(s.hashes() == mapOf("a" to "two", "b" to "h")) { "got ${s.hashes()}" }
            s.remove(listOf("a"))
            check(s.hashes() == mapOf("b" to "h")) { "got ${s.hashes()}" }
            s.remove(listOf("not there")) // removing something absent is not an error
        },
        Check("clear empties but keeps the version") { open ->
            val s = open("clear")
            s.setVersion("model-1")
            s.put(listOf(e("a", "h", unit(0 to 1f))))
            s.clear()
            check(s.hashes().isEmpty()) { "not empty after clear" }
            check(s.version() == "model-1") { "version lost" }
            s.put(listOf(e("b", "h", unit(2 to 1f)))) // usable after a clear
            check(s.hashes().keys == setOf("b")) { "not usable after clear" }
        },
        Check("a new vector size after a clear is accepted") { open ->
            val s = open("resize")
            s.put(listOf(e("a", "h", unit(0 to 1f))))
            s.clear()
            s.put(listOf(VectorEntry("b", "h", FloatArray(16) { if (it == 3) 1f else 0f })))
            check(s.nearest(FloatArray(16) { if (it == 3) 1f else 0f }, 1).single().key == "b") { "wrong hit" }
        },
        Check("data survives reopening") { open ->
            val first = open("again")
            first.setVersion("m")
            first.put(listOf(e("a", "h", unit(0 to 0.5f, 1 to 0.25f))))
            (first as? AutoCloseable)?.close() // a store that locks its folder must let go before the next open
            val s = open("again")
            check(s.version() == "m") { "version lost" }
            check(s.hashes() == mapOf("a" to "h")) { "entries lost: ${s.hashes()}" }
            check(s.nearest(unit(0 to 0.5f, 1 to 0.25f), 1).single().key == "a") { "not found after reopening" }
        },
    )
}
