package io.github.ito2takumi.lexiconquest.pronunciation

import io.github.ito2takumi.lexiconquest.pronunciation.db.AttemptEntity
import io.github.ito2takumi.lexiconquest.pronunciation.db.PhonemeResultEntity
import io.github.ito2takumi.lexiconquest.pronunciation.db.PracticeItemEntity
import io.github.ito2takumi.lexiconquest.pronunciation.db.PronSettingEntity
import io.github.ito2takumi.lexiconquest.pronunciation.db.PronunciationDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** Recording time in the current billing month (SPEC 7.2) */
data class UsageSummary(val usedSec: Double, val resetDay: Int, val nextReset: LocalDate) {
    val ratio: Double get() = usedSec / Usage.LIMIT_SEC
    val level: Usage.Level get() = Usage.level(usedSec)
}

/** Saves attempts and phoneme scores, and reads the monthly usage (SPEC 7.2, 7.2.1) */
class PronunciationStore(
    private val dao: PronunciationDao,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    val resetDay: Flow<Int> = dao.setting(KEY_RESET_DAY).map { v ->
        Usage.clampResetDay(v?.toIntOrNull() ?: Usage.DEFAULT_RESET_DAY)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val usage: Flow<UsageSummary> = resetDay.flatMapLatest { day ->
        val z = zone()
        val today = java.time.Instant.ofEpochMilli(now()).atZone(z).toLocalDate()
        val start = Usage.periodStart(today, day)
        dao.recordedSecSince(start.atStartOfDay(z).toInstant().toEpochMilli()).map { sec ->
            UsageSummary(sec, day, Usage.nextPeriodStart(today, day))
        }
    }

    /** Scored attempts per reference text (SPEC 7.6) */
    suspend fun passageAttempts(): Map<String, Int> =
        dao.scoredCounts(KIND_PASSAGE).associate { it.referenceText to it.n }

    /** Weak-sound figures of every phoneme with records (SPEC 7.4-2, 7.5). Small reads: 39 x 20 rows at most */
    suspend fun phonemeStats(): List<PhonemeStat> = WeakPhonemes.stats(
        Phonemes.ARPABET_TO_AZURE.keys.associateWith { arpa ->
            dao.latestPhonemes(arpa, WeakPhonemes.WINDOW * 2).map {
                PhonemeSample(it.arpabet, it.word, it.azure, it.accuracy, it.heard, it.at)
            }
        },
    )

    /** Practice items (words got wrong) for phoneme practice (SPEC 7.5) */
    suspend fun practiceItems(): List<PracticeItem> = dao.practiceItems().map { it.toItem() }

    /** Words already offered in phoneme practice, to prefer new ones (SPEC 7.5.1) */
    suspend fun drilledWords(): Set<String> = dao.referenceTexts(KIND_DRILL).map { it.lowercase() }.toSet()

    /** Track the recent mistakes of a weak phoneme as practice items, unless already tracked (SPEC 7.5.1) */
    suspend fun seedMistakes(stat: PhonemeStat) {
        for (e in stat.recentErrors) {
            if (dao.practiceItem(e.word) == null) {
                dao.putPracticeItem(PracticeItem(e.word, stat.arpabet, 0, ItemState.LEARNING, 0, now()).toEntity())
            }
        }
    }

    /** Apply one scored practice try (SPEC 7.5). Returns the item after it, or null when it is not tracked */
    suspend fun applyPractice(word: String, arpabet: String, score: Double): PracticeItem? {
        val key = word.lowercase()
        val before = dao.practiceItem(key)?.toItem()
        val after = Mastery.apply(before, key, before?.arpabet ?: arpabet, score, now())
        if (after != null) dao.putPracticeItem(after.toEntity())
        return after
    }

    suspend fun setResetDay(day: Int) {
        dao.putSetting(PronSettingEntity(KEY_RESET_DAY, Usage.clampResetDay(day).toString()))
    }

    /** Save a scored attempt and its phonemes */
    suspend fun saveScored(referenceText: String, kind: String, result: AssessmentResult) {
        val at = now()
        dao.insertAttemptWithPhonemes(
            AttemptEntity(
                at = at, referenceText = referenceText, kind = kind, recordedSec = result.recordedSec,
                scored = true, pronScore = result.pronunciation, accuracy = result.accuracy,
            ),
        ) { id -> phonemeRows(result, id, at) }
    }

    /** Save an attempt that was sent to Azure but could not be scored (it still counts toward the limit) */
    suspend fun saveUnscored(referenceText: String, kind: String, recordedSec: Double) {
        dao.insertAttempt(
            AttemptEntity(
                at = now(), referenceText = referenceText, kind = kind, recordedSec = recordedSec,
                scored = false, pronScore = null, accuracy = null,
            ),
        )
    }

    companion object {
        const val KIND_WORD = "word"
        const val KIND_PASSAGE = "passage"
        const val KIND_DRILL = "drill"

        private fun PracticeItemEntity.toItem() =
            PracticeItem(word, arpabet, passes, ItemState.valueOf(state.uppercase()), dueAt, updatedAt)

        private fun PracticeItem.toEntity() =
            PracticeItemEntity(word, arpabet, passes, state.name.lowercase(), dueAt, updatedAt)
        private const val KEY_RESET_DAY = "quotaResetDay"

        /** Phoneme rows of one result. Inserted words (not in the reference text) are skipped */
        fun phonemeRows(result: AssessmentResult, attemptId: Long, at: Long): List<PhonemeResultEntity> =
            result.words.filter { it.errorType != "Insertion" }.flatMap { w ->
                w.phonemes.mapIndexed { i, p ->
                    PhonemeResultEntity(
                        attemptId = attemptId,
                        word = w.word.lowercase(),
                        index = i,
                        azure = p.phoneme,
                        arpabet = Phonemes.toArpabet(p.phoneme) ?: "",
                        accuracy = p.accuracy,
                        heard = StrictScore.misheardAs(p) ?: "",
                        at = at,
                    )
                }
            }
    }
}
