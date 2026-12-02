package io.github.ito2takumi.lexiconquest.pronunciation

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds the voiced part of a recording on the device and cuts the silence before and after it (SPEC 7.2.2),
 * so that only that part is sent to Azure. Feed 16-bit mono frames of [frameSamples] samples with [feed].
 */
class SpeechTrimmer(
    sampleRate: Int = SAMPLE_RATE,
    frameMs: Int = 20,
    calibrationMs: Int = 100,
    startMs: Int = 60,
    endSilenceMs: Int = 800,
    padMs: Int = 240,
    noSpeechTimeoutMs: Int = 6_000,
    maxMs: Int = 15_000,
    /** Pauses inside the speech longer than this are shortened to [gapKeepMs] (0 = keep pauses as they are) */
    gapMaxMs: Int = 0,
    gapKeepMs: Int = 300,
    private val minRms: Double = 200.0,
    private val noiseFactor: Double = 3.0,
) {
    val frameSamples = sampleRate * frameMs / 1000
    private val calibrationFrames = calibrationMs / frameMs
    private val startFrames = startMs / frameMs
    private val endSilenceFrames = endSilenceMs / frameMs
    private val padFrames = padMs / frameMs
    private val noSpeechFrames = noSpeechTimeoutMs / frameMs
    private val maxFrames = maxMs / frameMs
    private val gapMaxFrames = gapMaxMs / frameMs
    private val gapKeepFrames = gapKeepMs / frameMs

    private val frames = ArrayList<ShortArray>()
    private val loudFlags = ArrayList<Boolean>()
    @Volatile private var stopRequested = false
    private var noise = 0.0
    private var loudRun = 0
    private var speechStart = -1
    private var lastLoud = -1

    val threshold: Double get() = max(minRms, noise * noiseFactor)
    val heardSpeech: Boolean get() = speechStart >= 0

    /** True once recording should stop (end of speech, no speech, or the length limit) */
    var done = false
        private set

    /** Stop at the next frame (the Stop button). Safe to call from another thread */
    fun requestStop() {
        stopRequested = true
    }

    fun feed(frame: ShortArray) {
        if (done) return
        val i = frames.size
        frames += frame.copyOf()
        val r = rms(frame)
        loudFlags += i >= calibrationFrames && r > threshold
        if (i < calibrationFrames) {
            noise = (noise * i + r) / (i + 1) // mean noise level of the first 100 ms
        } else {
            val loud = r > threshold
            if (!heardSpeech) {
                loudRun = if (loud) loudRun + 1 else 0
                if (loudRun >= startFrames) {
                    speechStart = i - startFrames + 1
                    lastLoud = i
                } else if (!loud) {
                    noise = noise * 0.95 + r * 0.05 // follow slow changes of the room noise
                }
            } else if (loud) {
                lastLoud = i
            }
        }
        val n = frames.size
        done = (heardSpeech && n - 1 - lastLoud >= endSilenceFrames) ||
            (!heardSpeech && n >= noSpeechFrames) ||
            n >= maxFrames || stopRequested
    }

    /** The voiced part with padding, or null if no speech was heard (then nothing is sent) */
    fun trimmed(): ShortArray? {
        if (!heardSpeech) return null
        val from = max(0, speechStart - padFrames)
        val to = min(frames.size, lastLoud + 1 + padFrames)
        val keep = keptFrames(from, to)
        val out = ShortArray(keep.sumOf { frames[it].size })
        var pos = 0
        for (k in keep) {
            frames[k].copyInto(out, pos)
            pos += frames[k].size
        }
        return out
    }

    /** Frame indexes to send: long quiet runs inside the speech keep only their first and last halves of [gapKeepFrames] */
    private fun keptFrames(from: Int, to: Int): List<Int> {
        if (gapMaxFrames <= 0) return (from until to).toList()
        val out = ArrayList<Int>(to - from)
        var k = from
        while (k < to) {
            if (k in speechStart..lastLoud && !loudFlags[k]) {
                var e = k
                while (e < to && !loudFlags[e]) e++
                val run = e - k
                if (run > gapMaxFrames && e <= lastLoud) {
                    val head = gapKeepFrames / 2
                    for (j in k until k + head) out += j
                    for (j in e - (gapKeepFrames - head) until e) out += j
                } else {
                    for (j in k until e) out += j
                }
                k = e
            } else {
                out += k
                k++
            }
        }
        return out
    }

    companion object {
        const val SAMPLE_RATE = 16_000

        /** Words and short phrases: stop 0.8 s after the speech ends (SPEC 7.2.2) */
        fun forWord() = SpeechTrimmer()

        /** Passages: Stop button or 3 s of silence, up to 60 s, pauses over 0.6 s shortened to 0.3 s (SPEC 7.2.2) */
        fun forPassage() = SpeechTrimmer(endSilenceMs = 3_000, maxMs = 60_000, gapMaxMs = 600, gapKeepMs = 300)

        fun rms(frame: ShortArray): Double {
            if (frame.isEmpty()) return 0.0
            var sum = 0.0
            for (s in frame) sum += s.toDouble() * s
            return sqrt(sum / frame.size)
        }
    }
}
