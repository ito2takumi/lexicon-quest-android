package io.github.ito2takumi.lexiconquest.core.vocab

import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64
import kotlin.random.Random

class VocabTest {
    private val data: VocabData = run {
        fun read(name: String) = File("../app/src/main/assets/$name").readText()
        VocabData.parse(read("vocab_words.json"), read("vocab_packs.json"), read("context_items.json"))
    }

    private fun encode(json: String) = DiagnosticResult.PREFIX + Base64.getEncoder().encodeToString(json.toByteArray())

    @Test
    fun loadsGeneratedData() {
        assertEquals(25, data.domains.size)
        assertEquals(800, data.words.count { it.inDiagnosticPool })
        assertEquals(17, data.packs.size)
        assertEquals(18, data.context.size)
        assertEquals("Anthropology", data.domainName["anthropology"])
    }

    // ---- Diagnostic result ----

    @Test
    fun parsesResultString() {
        val r = DiagnosticResult.parse(encode(
            """{"v":2,"sessionId":"abc","takenAt":"2026-12-01T00:00:00Z","finished":false,
               "domainLevels":{"anthropology":"weak"},
               "answers":[["wd_kinship",1,"c"],["wd_taboo",1,"u"],["wd_clan",2,"wd_totem"]]}""",
        ) + "\n")
        assertEquals("abc", r.sessionId)
        assertFalse(r.finished)
        assertEquals(listOf("wd_taboo", "wd_clan"), r.missedWordIds)
        assertEquals(mapOf("anthropology" to 1), r.stage1Correct { data.wordById[it]?.domain })
    }

    @Test
    fun rejectsInvalidResults() {
        assertThrows(IllegalArgumentException::class.java) { DiagnosticResult.parse("LQ1.abc") }
        assertThrows(IllegalArgumentException::class.java) { DiagnosticResult.parse("LQD2.%%%") }
        assertThrows(IllegalArgumentException::class.java) { DiagnosticResult.parse(encode("""{"v":1,"sessionId":"a"}""")) }
        assertThrows(IllegalArgumentException::class.java) { DiagnosticResult.parse(encode("""{"v":2,"sessionId":""}""")) }
        assertThrows(IllegalArgumentException::class.java) {
            DiagnosticResult.parse(encode("""{"v":2,"sessionId":"a","answers":[["wd_x",3,"c"]]}"""))
        }
    }

    // ---- Pack order ----

    @Test
    fun packOrderWithoutResult() {
        val sections = VocabPlanner.packList(data, null).map { it.section }.distinct()
        assertEquals(listOf("context", "academic", "field", "foundation"), sections)
    }

    @Test
    fun missedPacksByDomainOrScatteredLowestScoreFirst() {
        val anth = data.words.filter { it.domain == "anthropology" && it.inDiagnosticPool }.map { it.id }
        val geo = data.words.filter { it.domain == "geology" && it.inDiagnosticPool }.map { it.id }
        // anthropology: 4 missed, 0 correct in stage 1 / geology: 1 missed, 3 correct in stage 1
        val answers = anth.take(4).map { DiagnosticAnswer(it, 1, "u") } +
            geo.take(3).map { DiagnosticAnswer(it, 1, "c") } + DiagnosticAnswer(geo[3], 1, "u")
        val r = DiagnosticResult("s", "html", null, true, mapOf("anthropology" to "weak"), answers)
        val list = VocabPlanner.packList(data, r)
        assertEquals("dg_anthropology", list[0].id)
        assertTrue(list[0].weak)
        assertEquals("0/4", list[0].score)
        assertEquals(VocabPlanner.SCATTERED_ID, list[1].id)
        assertEquals(listOf(geo[3]), list[1].wordIds)
        assertEquals("context", list[2].section)
    }

    @Test
    fun legacyResultWeakDomainIsOneThirdOrLess() {
        val anth = data.words.filter { it.domain == "anthropology" && it.inDiagnosticPool }.map { it.id }
        val answers = anth.take(3).mapIndexed { i, id -> DiagnosticAnswer(id, 1, if (i == 0) "c" else "u") }
        val r = DiagnosticResult("legacy", "legacy", null, true, emptyMap(), answers)
        assertEquals(setOf("anthropology"), VocabPlanner.weakDomains(data, r))
    }

    @Test
    fun lessonsAreChunksOfSix() {
        val p = PackEntry("x", "x", "x", "field", (1..13).map { "w$it" })
        assertEquals(3, p.lessonCount)
        assertEquals(listOf("w13"), p.lessonWords(2))
    }

    // ---- Questions ----

    @Test
    fun everyWordCanBeAskedWithFourDistinctOptions() {
        val gen = VocabQuestionGenerator(data, random = Random(1))
        for (w in data.words) {
            val q = gen.make(w, emptyList())
            assertEquals(w.id, 4, q.options.size)
            assertEquals(4, q.options.toSet().size)
            assertTrue(q.correct in q.options)
        }
    }

    @Test
    fun contextWordsUseParaphrase() {
        val cx = data.context.first()
        val q = VocabQuestionGenerator(data, random = Random(1)).make(data.wordById.getValue(cx.wordId), emptyList())
        assertEquals(VocabQuestionType.PARAPHRASE, q.type)
        assertEquals(cx.correct, q.correct)
    }

    @Test
    fun clozeOnlyWithExampleAndBlanksTheBracket() {
        val w = data.words.first { it.example != null }
        val q = VocabQuestionGenerator(data, random = Random(1)).make(w, emptyList(), VocabQuestionType.CLOZE)
        assertEquals(VocabQuestionType.CLOZE, q.type)
        assertTrue(q.prompt.contains("＿＿＿"))
        assertFalse(q.prompt.contains("["))
        val noEx = w.copy(example = null)
        assertEquals(VocabQuestionType.WORD_TO_MEANING,
            VocabQuestionGenerator(data, random = Random(1)).make(noEx, emptyList(), VocabQuestionType.WORD_TO_MEANING).type)
    }

    @Test
    fun packLessonAsksEachWordTwiceExceptContext() {
        val gen = VocabQuestionGenerator(data, random = Random(2))
        val pack = data.packs.first { it.group == "field" }
        val lesson = pack.wordIds.take(6)
        assertEquals(12, gen.packLesson(lesson, pack.wordIds, isContext = false).size)
        val cx = data.packs.first { it.group == "context" }
        assertEquals(6, gen.packLesson(cx.wordIds.take(6), cx.wordIds, isContext = true).size)
    }

    @Test
    fun reviewIncludesUserWords() {
        val user = VocabWord("uw_zephyrine", "zephyrine", "adj", "light and breezy")
        val gen = VocabQuestionGenerator(data, listOf(user), Random(3))
        val qs = gen.review(listOf("wd:uw_zephyrine", "wd:nope", "wd:wd_kinship"))
        assertEquals(listOf("uw_zephyrine", "wd_kinship"), qs.map { it.word.id })
    }

    // ---- Word bank ----

    @Test
    fun wordBankOrderByDueThenUnregisteredLast() {
        val reviews = mapOf(
            "wd:a" to ReviewState(1, 1, 30), "wd:b" to ReviewState(1, 0, 10), "wd:c" to ReviewState(1, 5, 5),
        )
        assertEquals(listOf("b", "a", "c", "d"), VocabPlanner.wordBankOrder(listOf("a", "b", "c", "d"), reviews))
    }

    @Test
    fun userWordIdAndBracketing() {
        assertEquals("uw_take_off", VocabPlanner.userWordId("Take off", emptySet()))
        assertEquals("uw_take_off_2", VocabPlanner.userWordId("take off", setOf("uw_take_off")))
        assertEquals("The [tensile] test", VocabPlanner.bracketExample("The tensile test", "tensile"))
        assertEquals("Prices [surged].", VocabPlanner.bracketExample("Prices surged.", "surge"))
        assertNull(VocabPlanner.bracketExample("No match here", "tensile"))
        assertEquals("Keep [this]", VocabPlanner.bracketExample("Keep [this]", "tensile"))
    }
}
