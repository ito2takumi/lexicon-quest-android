package io.github.ito2takumi.lexiconquest.core.legacy

import io.github.ito2takumi.lexiconquest.core.components.ComponentsData
import io.github.ito2takumi.lexiconquest.core.rewards.RewardCatalog
import io.github.ito2takumi.lexiconquest.core.srs.ReviewState
import io.github.ito2takumi.lexiconquest.core.vocab.VocabData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Uses the fictional sample in tools/fixtures/ (contents are in tools/fixtures/legacy_backup_sample.json) */
class LegacyImportTest {
    private fun asset(name: String) = File("../app/src/main/assets/$name").readText()
    private val components = ComponentsData.parse(asset("components.json"))
    private val vocab = VocabData.parse(asset("vocab_words.json"), asset("vocab_packs.json"), asset("context_items.json"))
    private val sample = File("../tools/fixtures/legacy_backup_sample.txt").readText()
    private val plan = LegacyImport.convert(sample, components, vocab)

    @Test
    fun statsAreCarriedOver() {
        val s = plan.stats
        assertEquals(412, s.xp)
        assertEquals(3, s.streak)
        assertEquals(9, s.best)
        assertEquals(LocalDate.of(2026, 11, 30).toEpochDay().toInt(), s.lastActiveDay)
        assertEquals(1, s.freezeCount)
        assertEquals(setOf("st7"), s.grantedFreezeKeys)
        assertEquals("ocean", s.theme)
        assertEquals("dolphin", s.avatar)
    }

    @Test
    fun elementReviewKeysMapThroughLegacyKeys() {
        assertEquals(ReviewState(20770, 2, 20790), plan.reviews["el:el_ab"])
        assertEquals(ReviewState(20771, 4, 20787), plan.reviews["el:el_circum"])
        assertEquals(5, plan.reviews.getValue("el:el_un").stage)
        assertTrue("el:el_ance" in plan.reviews)
    }

    @Test
    fun wordReviewKeysIncludingPhrasesAndUserWords() {
        assertEquals(3, plan.reviews.getValue("wd:wd_kinship").stage)
        assertTrue("wd:wd_take_issue_with" in plan.reviews)
        assertTrue("wd:uw_zephyrine" in plan.reviews)
        assertEquals(emptyList<UnmappedReview>(), plan.unmapped)
    }

    @Test
    fun wordBankKeepsBackupDefinitions() {
        val byId = plan.wordBank.associateBy { it.wordId }
        assertEquals(4, byId.size)
        assertEquals("light and breezy (my own note)", byId.getValue("uw_zephyrine").definition)
        assertNull(byId.getValue("wd_taboo").example)
    }

    @Test
    fun unitsCheckpointsAndPacksMapDirectly() {
        val un = components.units.associateBy { it.legacyIndex }
        assertEquals(5, plan.unitCompletions[un.getValue(10).id])
        assertEquals(1, plan.unitCompletions[un.getValue(0).id])
        assertEquals(setOf(1), plan.passedLevels)
        // m0-0 / mx-0 (diagnostic packs) are not carried over. ielts-context-1 -> pk_context lesson 1
        assertEquals(setOf("pk_steel" to 0, "pk_context" to 1), plan.packLessons)
    }

    @Test
    fun legacyDiagnosticAnswersMapByIndex() {
        val d = plan.diagnostic!!
        assertEquals(LegacyImport.LEGACY_SESSION, d.sessionId)
        assertEquals(10, d.answers.size)
        assertEquals("wd_kinship", d.answers[0].wordId)
        assertEquals("c", d.answers[0].answer)
        assertEquals("marriage to more than one spouse", d.answers[3].answer)
    }

    @Test
    fun duplicateKeysKeepHigherStageThenEarlierDue() {
        assertEquals(ReviewState(1, 3, 50), LegacyImport.preferred(ReviewState(1, 3, 50), ReviewState(1, 2, 10)))
        assertEquals(ReviewState(1, 2, 10), LegacyImport.preferred(ReviewState(1, 2, 40), ReviewState(1, 2, 10)))
    }

    @Test
    fun rejectsInvalidCodes() {
        val bad = File("../tools/fixtures/legacy_backup_invalid_prefix.txt").readText()
        assertThrows(IllegalArgumentException::class.java) { LegacyImport.decode(bad) }
        assertThrows(IllegalArgumentException::class.java) { LegacyImport.decode("LQ1.notbase64!!") }
        assertNull(LegacyImport.parseLastDay(""))
    }

    @Test
    fun rewardCatalog() {
        assertEquals("Novice", RewardCatalog.rankOf(0).name)
        assertEquals("Scholar", RewardCatalog.rankOf(412).name)
        assertEquals(700, RewardCatalog.nextRank(412)?.minXp)
        assertNull(RewardCatalog.nextRank(6000))
        assertEquals(setOf("meadow", "ocean", "violet", "teal"), RewardCatalog.unlockedThemes(412, 9))
        assertEquals(setOf("whale", "dolphin"), RewardCatalog.unlockedAvatars(412, 9))
    }
}
