package io.github.ito2takumi.lexiconquest.pronunciation

import com.microsoft.cognitiveservices.speech.CancellationDetails
import com.microsoft.cognitiveservices.speech.CancellationErrorCode
import com.microsoft.cognitiveservices.speech.CancellationReason
import com.microsoft.cognitiveservices.speech.PronunciationAssessmentConfig
import com.microsoft.cognitiveservices.speech.PronunciationAssessmentGradingSystem
import com.microsoft.cognitiveservices.speech.PronunciationAssessmentGranularity
import com.microsoft.cognitiveservices.speech.PropertyId
import com.microsoft.cognitiveservices.speech.ResultReason
import com.microsoft.cognitiveservices.speech.SpeechConfig
import com.microsoft.cognitiveservices.speech.SpeechRecognizer
import com.microsoft.cognitiveservices.speech.audio.AudioConfig
import com.microsoft.cognitiveservices.speech.audio.AudioInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Azure connection settings. Given by the app from local.properties (SPEC 4.5). Never logged */
class AzureConfig(val key: String, val region: String) {
    val isSet: Boolean get() = key.isNotBlank() && region.isNotBlank()
}

/** Scores of one phoneme. nBest = the phonemes the recognizer heard and their scores (confusion candidates) */
data class PhonemeScore(val phoneme: String, val accuracy: Double, val nBest: List<Pair<String, Double>>)

/** Scores of one word. errorType = None / Omission / Insertion / Mispronunciation (miscue detection) */
data class WordScore(val word: String, val accuracy: Double, val errorType: String, val phonemes: List<PhonemeScore>)

data class AssessmentResult(
    val recognizedText: String,
    val accuracy: Double,
    val fluency: Double,
    val completeness: Double,
    val pronunciation: Double,
    val words: List<WordScore>,
    /** Length of the recognized speech in seconds */
    val durationSec: Double,
    /** Length of the audio sent to Azure, in seconds: counted toward the monthly limit (SPEC 7.2) */
    val recordedSec: Double = durationSec,
)

/** Why scoring did not happen (SPEC 7.7). The UI shows the reason */
class AssessmentException(val kind: Kind, message: String, val recordedSec: Double = 0.0) : Exception(message) {
    enum class Kind { NO_SPEECH, NETWORK, AUTH, QUOTA, NOT_CONFIGURED, OTHER }

    /** Whether audio probably reached Azure, so the time counts toward the monthly limit (SPEC 7.2) */
    val countsTowardLimit: Boolean get() = recordedSec > 0 && (kind == Kind.NO_SPEECH || kind == Kind.OTHER)
}

/**
 * Azure Pronunciation Assessment (SPEC 7.2). Phoneme granularity, IPA, NBestPhonemeCount, miscue detection on.
 * No prosody assessment. Only the voiced part, cut on the device (SPEC 7.2.2), is sent. Nothing is saved.
 */
class PronunciationAssessor(private val config: AzureConfig) {

    /**
     * Score one trimmed recording (a word or short phrase): 16 kHz, 16-bit, mono PCM.
     * Single-shot recognition over the pushed audio.
     */
    suspend fun assess(referenceText: String, pcm: ShortArray): AssessmentResult = withContext(Dispatchers.IO) {
        if (!config.isSet) throw AssessmentException(AssessmentException.Kind.NOT_CONFIGURED, "Azure key or region is not set")
        val recorded = pcm.size.toDouble() / SpeechTrimmer.SAMPLE_RATE
        val speechConfig = SpeechConfig.fromSubscription(config.key, config.region).apply {
            speechRecognitionLanguage = "en-US"
            // Pauses inside a phrase (up to 0.8 s survive trimming) must not split it
            setProperty(PropertyId.Speech_SegmentationSilenceTimeoutMs, "1500")
        }
        val push = AudioInputStream.createPushStream() // default format: 16 kHz, 16-bit, mono PCM
        // The stream must be attached before it is closed; closing marks the end of the audio
        val audio = AudioConfig.fromStreamInput(push)
        push.write(toLittleEndian(pcm))
        push.close()
        val recognizer = SpeechRecognizer(speechConfig, audio)
        val pa = assessmentConfig(referenceText)
        try {
            pa.applyTo(recognizer)
            val result = recognizer.recognizeOnceAsync().get()
            when (result.reason) {
                ResultReason.RecognizedSpeech -> {
                    val json = result.properties.getProperty(PropertyId.SpeechServiceResponse_JsonResult)
                    parse(json, result.duration.toDouble() / 10_000_000.0).copy(recordedSec = recorded)
                }
                ResultReason.NoMatch ->
                    throw AssessmentException(AssessmentException.Kind.NO_SPEECH, "No speech was recognized", recorded)
                ResultReason.Canceled -> {
                    val d = CancellationDetails.fromResult(result)
                    // Reason and code are shown even when Azure gives no details (never the key)
                    val why = "${d.reason} / ${d.errorCode}" + (d.errorDetails?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                    android.util.Log.w("LQPron", "Canceled: $why (sent ${"%.2f".format(recorded)} s)")
                    throw AssessmentException(kindOf(d.errorCode), why, recorded)
                }
                else -> throw AssessmentException(AssessmentException.Kind.OTHER, result.reason.toString(), recorded)
            }
        } finally {
            recognizer.close()
            pa.close()
            audio.close()
            speechConfig.close()
        }
    }

    /**
     * Score a trimmed passage recording with continuous recognition (SPEC 7.2, 7.2.2).
     * Segment results are combined and aligned with the reference text by [PassageScoring.combine].
     */
    suspend fun assessPassage(referenceText: String, pcm: ShortArray): AssessmentResult = withContext(Dispatchers.IO) {
        if (!config.isSet) throw AssessmentException(AssessmentException.Kind.NOT_CONFIGURED, "Azure key or region is not set")
        val recorded = pcm.size.toDouble() / SpeechTrimmer.SAMPLE_RATE
        val speechConfig = SpeechConfig.fromSubscription(config.key, config.region).apply {
            speechRecognitionLanguage = "en-US"
        }
        val push = AudioInputStream.createPushStream()
        val audio = AudioConfig.fromStreamInput(push)
        push.write(toLittleEndian(pcm))
        push.close()
        val recognizer = SpeechRecognizer(speechConfig, audio)
        val pa = assessmentConfig(referenceText)
        val segments = java.util.Collections.synchronizedList(mutableListOf<AssessmentResult>())
        val finished = java.util.concurrent.CompletableFuture<AssessmentException?>()
        try {
            pa.applyTo(recognizer)
            recognizer.recognized.addEventListener { _, e ->
                if (e.result.reason == ResultReason.RecognizedSpeech) {
                    val json = e.result.properties.getProperty(PropertyId.SpeechServiceResponse_JsonResult)
                    runCatching { parse(json, e.result.duration.toDouble() / 10_000_000.0) }.onSuccess { segments += it }
                }
            }
            recognizer.canceled.addEventListener { _, e ->
                if (e.reason == CancellationReason.EndOfStream) {
                    finished.complete(null)
                } else {
                    val why = "${e.reason} / ${e.errorCode}" + (e.errorDetails?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                    android.util.Log.w("LQPron", "Canceled: $why (sent ${"%.2f".format(recorded)} s)")
                    finished.complete(AssessmentException(kindOf(e.errorCode), why, recorded))
                }
            }
            recognizer.sessionStopped.addEventListener { _, _ -> finished.complete(null) }
            recognizer.startContinuousRecognitionAsync().get()
            val error = try {
                finished.get((recorded + 60).toLong(), java.util.concurrent.TimeUnit.SECONDS)
            } catch (_: java.util.concurrent.TimeoutException) {
                AssessmentException(AssessmentException.Kind.NETWORK, "Azure did not answer in time", recorded)
            }
            runCatching { recognizer.stopContinuousRecognitionAsync().get() }
            if (error != null) throw error
            val segs = segments.toList()
            if (segs.isEmpty()) throw AssessmentException(AssessmentException.Kind.NO_SPEECH, "No speech was recognized", recorded)
            PassageScoring.combine(referenceText, segs, recorded)
        } finally {
            recognizer.close()
            pa.close()
            audio.close()
            speechConfig.close()
        }
    }

    private fun assessmentConfig(referenceText: String) = PronunciationAssessmentConfig(
        referenceText,
        PronunciationAssessmentGradingSystem.HundredMark,
        PronunciationAssessmentGranularity.Phoneme,
        true, // miscue detection
    ).apply {
        setPhonemeAlphabet("IPA")
        setNBestPhonemeCount(NBEST_PHONEMES)
    }

    private fun kindOf(code: CancellationErrorCode?): AssessmentException.Kind = when (code) {
        CancellationErrorCode.AuthenticationFailure, CancellationErrorCode.Forbidden -> AssessmentException.Kind.AUTH
        CancellationErrorCode.TooManyRequests -> AssessmentException.Kind.QUOTA
        CancellationErrorCode.ConnectionFailure, CancellationErrorCode.ServiceTimeout, CancellationErrorCode.ServiceUnavailable ->
            AssessmentException.Kind.NETWORK
        else -> AssessmentException.Kind.OTHER
    }

    companion object {
        const val NBEST_PHONEMES = 5

        fun toLittleEndian(pcm: ShortArray): ByteArray {
            val out = ByteArray(pcm.size * 2)
            for (i in pcm.indices) {
                val v = pcm[i].toInt()
                out[2 * i] = (v and 0xff).toByte()
                out[2 * i + 1] = (v shr 8 and 0xff).toByte()
            }
            return out
        }

        /** Read Azure's JSON (NBest[0]) */
        fun parse(json: String, durationSec: Double): AssessmentResult {
            val root = Json.parseToJsonElement(json).jsonObject
            val best = root["NBest"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: throw AssessmentException(AssessmentException.Kind.OTHER, "Unexpected response")
            val pa = best["PronunciationAssessment"]?.jsonObject
            fun JsonObject.score(key: String) = this[key]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val words = best["Words"]?.jsonArray?.map { w ->
                val o = w.jsonObject
                val wpa = o["PronunciationAssessment"]?.jsonObject ?: JsonObject(emptyMap())
                WordScore(
                    word = o["Word"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    accuracy = wpa.score("AccuracyScore"),
                    errorType = wpa["ErrorType"]?.jsonPrimitive?.contentOrNull ?: "None",
                    phonemes = o["Phonemes"]?.jsonArray?.map { p ->
                        val po = p.jsonObject
                        val ppa = po["PronunciationAssessment"]?.jsonObject ?: JsonObject(emptyMap())
                        PhonemeScore(
                            phoneme = po["Phoneme"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            accuracy = ppa.score("AccuracyScore"),
                            nBest = ppa["NBestPhonemes"]?.jsonArray?.map { n ->
                                val no = n.jsonObject
                                no["Phoneme"]?.jsonPrimitive?.contentOrNull.orEmpty() to no.score("Score")
                            } ?: emptyList(),
                        )
                    } ?: emptyList(),
                )
            } ?: emptyList()
            return AssessmentResult(
                recognizedText = best["Display"]?.jsonPrimitive?.contentOrNull ?: "",
                accuracy = pa?.score("AccuracyScore") ?: 0.0,
                fluency = pa?.score("FluencyScore") ?: 0.0,
                completeness = pa?.score("CompletenessScore") ?: 0.0,
                pronunciation = pa?.score("PronScore") ?: 0.0,
                words = words,
                durationSec = durationSec,
            )
        }
    }
}
