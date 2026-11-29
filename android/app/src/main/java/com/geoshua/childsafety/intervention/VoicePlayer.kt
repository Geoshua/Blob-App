package com.geoshua.childsafety.intervention

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityManager
import com.geoshua.childsafety.core.voice.VoiceManifest
import java.io.IOException

/**
 * Plays the pre-recorded voice-over of a dialog screen (SPEC-v2.md 6).
 *
 * The clips are files in the APK, recorded once with ElevenLabs on a developer's machine. This
 * class never synthesises anything and never touches the network. A text without a clip is
 * skipped; a language without clips has no voice at all.
 *
 * The voice talks about blackmail and pictures, so it starts by itself only with headphones
 * connected (or after the child switched reading on), and it stops the moment they are unplugged.
 */
class VoicePlayer(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val prefs = app.getSharedPreferences("buddy", Context.MODE_PRIVATE)
    private val manifest: VoiceManifest = try {
        app.assets.open("voice/manifest.json").bufferedReader(Charsets.UTF_8).use { VoiceManifest.fromJson(it.readText()) }
    } catch (e: IOException) {
        VoiceManifest.EMPTY // no clips recorded yet
    } catch (e: org.json.JSONException) {
        Log.w(TAG, "voice manifest unreadable; no voice")
        VoiceManifest.EMPTY
    }

    private var player: MediaPlayer? = null
    private var queue: ArrayDeque<String> = ArrayDeque()
    private var onDone: (() -> Unit)? = null
    private var focus: AudioFocusRequest? = null
    private var noisyRegistered = false

    /** Headphones pulled out: stop at once, never continue on the loudspeaker. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = stop()
    }

    val playing: Boolean get() = player != null

    fun available(lang: String): Boolean = manifest.hasLanguage(lang)

    /**
     * Whether any of [texts] has a recording. Only chosen calming lines are voiced
     * (tools/voice/voices.json, "voiced"), so most screens have none and show no speaker button.
     */
    fun hasClip(lang: String, texts: List<String>): Boolean = texts.any { manifest.fileFor(lang, it) != null }

    /** The child's own switch: "read everything to me". */
    var readAloud: Boolean
        get() = prefs.getBoolean(KEY_READ_ALOUD, false)
        set(value) = prefs.edit().putBoolean(KEY_READ_ALOUD, value).apply()

    /** Whether a new screen should start talking by itself. */
    fun shouldAutoPlay(lang: String): Boolean {
        if (!available(lang)) return false
        // TalkBack reads the screen itself; two voices at once help nobody.
        if (app.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) return false
        return readAloud || headphonesConnected()
    }

    fun headphonesConnected(): Boolean =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }

    /** Plays the clips of [texts] one after another. [done] runs when they end or are stopped. */
    fun play(lang: String, texts: List<String>, done: () -> Unit) {
        stop()
        val files = texts.mapNotNull { manifest.fileFor(lang, it) }
        if (files.isEmpty()) {
            done()
            return
        }
        queue = ArrayDeque(files)
        onDone = done
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(ATTRIBUTES)
            .setOnAudioFocusChangeListener { change -> if (change < 0) stop() } // a call or another app took over
            .build()
        focus = request
        audio.requestAudioFocus(request)
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED)
        else app.registerReceiver(noisy, filter)
        noisyRegistered = true
        next()
    }

    fun stop() {
        queue.clear()
        player?.let {
            try {
                it.stop()
            } catch (e: IllegalStateException) {
                // not started yet
            }
            it.release()
        }
        player = null
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
        if (noisyRegistered) {
            app.unregisterReceiver(noisy)
            noisyRegistered = false
        }
        onDone?.also { onDone = null }?.invoke()
    }

    private fun next() {
        val file = queue.removeFirstOrNull()
        if (file == null) {
            stop()
            return
        }
        try {
            val fd = app.assets.openFd("voice/$file")
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(ATTRIBUTES)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
                setOnCompletionListener { next() }
                setOnErrorListener { _, _, _ -> next(); true }
                prepare()
                start()
            }
        } catch (e: IOException) {
            Log.w(TAG, "clip missing from the APK: $file")
            next()
        }
    }

    private companion object {
        const val TAG = "VoicePlayer"
        const val KEY_READ_ALOUD = "voice_read_aloud"

        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
    }
}
