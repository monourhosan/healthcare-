package com.corewatch.companion.walk

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.corewatch.companion.BuildConfig
import java.util.Locale

/**
 * Speaks sentences one after the other and turns down music for them. The phone's voice is only loaded while somebody
 * needs it. Everything here runs on the main thread.
 */
class Voice(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(how).build()
    private var tts: TextToSpeech? = null
    private var ready = false
    private val waiting = ArrayList<String>()

    /** Sentences that aren't over yet. */
    private var left = 0
    private var leaving = false

    /** The phone's media sound is turned all the way down (with headphones in: theirs), so nobody would hear a word. */
    val silent get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    /** Turns the sound up to half, and shows Android's own slider. */
    fun louder() {
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2).coerceAtLeast(1), AudioManager.FLAG_SHOW_UI) }
    }

    /** The first sentence waits until the phone's voice is ready. */
    fun say(text: String) {
        if (BuildConfig.DEBUG) Log.d(RouteRecorder.TAG, "Voice: $text")
        leaving = false
        left++
        if (tts == null) load()
        if (ready) speak(text) else waiting += text
    }

    /** Lets go of the phone's voice as soon as everything is said. */
    fun finish() { leaving = true; if (left == 0) close() }

    private fun load() {
        var own: TextToSpeech? = null
        // The answer can come after this voice was already let go.
        own = TextToSpeech(context) { status -> main.post { if (tts != null && tts === own) begin(status) } }
        tts = own
    }

    private fun begin(status: Int) {
        // A phone without a voice stays silent.
        if (status != TextToSpeech.SUCCESS) { close(); return }
        tts?.apply {
            language = Locale.ENGLISH
            setAudioAttributes(how)
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { main.post(::said) }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) { main.post(::said) }
            })
        }
        ready = true
        waiting.toList().also { waiting.clear() }.forEach(::speak)
    }

    private fun speak(text: String) {
        audio.requestAudioFocus(focus)
        if (tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "walk") != TextToSpeech.SUCCESS) said()
    }

    private fun said() {
        if (tts == null) return
        left = (left - 1).coerceAtLeast(0)
        if (left > 0) return
        audio.abandonAudioFocusRequest(focus)
        if (leaving) close()
    }

    private fun close() {
        val old = tts
        tts = null; ready = false; left = 0
        waiting.clear()
        audio.abandonAudioFocusRequest(focus)
        runCatching { old?.shutdown() }
    }
}
