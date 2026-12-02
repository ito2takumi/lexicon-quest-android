package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PassagesTest {
    private fun p(id: String) = Passage(id, id, "daily", "narrative", "text of $id", 70, emptyMap())

    @Test
    fun parsesTheBundledFile() {
        // Unit tests run in the module directory
        val list = Passages.parse(File("src/main/assets/passages.json").readText())
        assertEquals(10, list.size)
        assertEquals("ps_001", list.first().id)
        assertEquals(5, list.count { it.topic == "science" })
        list.forEach { assertEquals(true, it.wordCount in 65..80) }
    }

    @Test
    fun fewestAttemptsFirstInOrder() {
        val ps = listOf(p("a"), p("b"), p("c"))
        assertEquals("a", Passages.pickNext(ps, emptyMap(), null)!!.id)
        assertEquals("b", Passages.pickNext(ps, mapOf("text of a" to 1), null)!!.id)
        assertEquals("c", Passages.pickNext(ps, mapOf("text of a" to 2, "text of b" to 1, "text of c" to 1), "b")!!.id)
    }

    @Test
    fun neverTheSameTwiceUnlessOnlyOne() {
        val ps = listOf(p("a"), p("b"))
        assertEquals("b", Passages.pickNext(ps, emptyMap(), "a")!!.id)
        assertEquals("a", Passages.pickNext(listOf(p("a")), emptyMap(), "a")!!.id)
    }
}
