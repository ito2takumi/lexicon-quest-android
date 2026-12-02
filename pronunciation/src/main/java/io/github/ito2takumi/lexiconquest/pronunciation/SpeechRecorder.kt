package io.github.ito2takumi.lexiconquest.pronunciation

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Records from the microphone into memory (never to a file) until the speech ends, and returns only the
 * voiced part (SPEC 7.2, 7.2.2). Returns null when no speech was heard. The caller checks the permission.
 */
object SpeechRecorder {
    @SuppressLint("MissingPermission")
    suspend fun recordUntilSilence(trimmer: SpeechTrimmer = SpeechTrimmer()): ShortArray? = withContext(Dispatchers.IO) {
        val rate = SpeechTrimmer.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // VOICE_RECOGNITION: the raw-ish source meant for recognizers (no call-style noise suppression)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, max(minBuf, trimmer.frameSamples * 2 * 8),
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw AssessmentException(AssessmentException.Kind.OTHER, "Could not open the microphone")
        }
        try {
            rec.startRecording()
            val frame = ShortArray(trimmer.frameSamples)
            while (!trimmer.done) {
                ensureActive()
                var off = 0
                while (off < frame.size) {
                    val n = rec.read(frame, off, frame.size - off)
                    if (n < 0) throw AssessmentException(AssessmentException.Kind.OTHER, "Microphone read failed ($n)")
                    off += n
                }
                trimmer.feed(frame)
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
        trimmer.trimmed()
    }
}
