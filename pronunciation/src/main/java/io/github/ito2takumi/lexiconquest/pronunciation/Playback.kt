package io.github.ito2takumi.lexiconquest.pronunciation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** Plays a recording kept in memory (16 kHz, 16-bit, mono) through the speaker (SPEC 7.4-3) */
class PcmPlayer {
    @Volatile private var track: AudioTrack? = null

    /** Play [pcm] to the end (or until [stop] or cancellation) */
    suspend fun play(pcm: ShortArray) = withContext(Dispatchers.IO) {
        stop()
        if (pcm.isEmpty()) return@withContext
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(SpeechTrimmer.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track = t
        try {
            t.write(pcm, 0, pcm.size)
            t.play()
            // Wait until the last sample has been played
            while (coroutineContext.isActive && track === t && t.playbackHeadPosition < pcm.size &&
                t.playState == AudioTrack.PLAYSTATE_PLAYING
            ) {
                delay(30)
            }
        } finally {
            runCatching { t.stop() }
            t.release()
            if (track === t) track = null
        }
    }

    fun stop() {
        track?.let { runCatching { it.pause(); it.flush() } }
        track = null
    }
}

/** The model pronunciation: the device's text-to-speech engine in US English (SPEC 7.4-3) */
class ModelVoice(context: Context) {
    @Volatile var ready: Boolean? = null // null: starting, false: not available
        private set
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS && configure()
    }

    private fun configure(): Boolean {
        val r = tts.setLanguage(Locale.US)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return false
        tts.setSpeechRate(0.85f) // a little slower than normal, to hear each sound
        return true
    }

    /** Say [text]; false if the engine is not ready or has no US English voice */
    fun speak(text: String): Boolean {
        if (ready != true) return false
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "model")
        return true
    }

    fun stop() {
        if (ready == true) tts.stop()
    }

    fun shutdown() {
        tts.shutdown()
    }
}
