package com.razor.nav2.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.razor.nav2.preview.RouteManeuver
import com.razor.nav2.settings.DistanceUnit
import com.razor.nav2.settings.VoiceGuidanceMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

enum class SpeechTier {
    ROUTE_START,
    FAR_APPROACH,
    NEAR_APPROACH,
    IMMEDIATE,
    REROUTE,
    ARRIVAL,
    TEST
}

class TurnByTurnVoiceEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val spokenKeys = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var isReady = false

    @Volatile
    private var currentMode: VoiceGuidanceMode = VoiceGuidanceMode.NORMAL

    private var activeRouteId: String? = null
    private var activeFocusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val langResult = engine.setLanguage(Locale.US)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        abandonAudioFocus()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonAudioFocus()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        abandonAudioFocus()
                    }
                })
                isReady = true
            }
        }
    }

    private fun ttsInstance(): TextToSpeech? = tts

    fun setMode(mode: VoiceGuidanceMode) {
        currentMode = mode
        if (mode == VoiceGuidanceMode.OFF) {
            stopSpeaking()
        }
    }

    fun resetForRoute(routeId: String?) {
        if (activeRouteId != routeId) {
            activeRouteId = routeId
            spokenKeys.clear()
        }
    }

    fun speakManeuver(
        routeId: String,
        maneuver: RouteManeuver,
        distanceToManeuverMiles: Double,
        tier: SpeechTier,
        unit: DistanceUnit
    ) {
        if (currentMode == VoiceGuidanceMode.OFF) return
        if (!shouldSpeakForMode(currentMode, maneuver, tier)) return

        val key = "$routeId:${maneuver.index}:${tier.name}"
        if (!spokenKeys.add(key)) return

        val text = buildAnnouncement(maneuver, distanceToManeuverMiles, tier, unit)
        if (text.isNotBlank()) {
            speakText(text, key)
        }
    }

    fun speakAlert(routeId: String, tier: SpeechTier, text: String) {
        if (currentMode == VoiceGuidanceMode.OFF) return
        val key = "$routeId:${tier.name}:${System.currentTimeMillis() / 8000L}"
        if (tier != SpeechTier.TEST && !spokenKeys.add(key)) return
        speakText(text, key)
    }

    fun stopSpeaking() {
        ttsInstance()?.stop()
        abandonAudioFocus()
    }

    fun shutdown() {
        stopSpeaking()
        ttsInstance()?.shutdown()
    }

    private fun shouldSpeakForMode(
        mode: VoiceGuidanceMode,
        maneuver: RouteManeuver,
        tier: SpeechTier
    ): Boolean = when (mode) {
        VoiceGuidanceMode.OFF -> false
        VoiceGuidanceMode.ONLY_ALERTS ->
            tier == SpeechTier.REROUTE ||
                tier == SpeechTier.ARRIVAL ||
                tier == SpeechTier.TEST ||
                (tier == SpeechTier.IMMEDIATE && maneuver.exitNumber != null)
        VoiceGuidanceMode.LESS_CHATTY ->
            tier == SpeechTier.IMMEDIATE ||
                tier == SpeechTier.REROUTE ||
                tier == SpeechTier.ARRIVAL ||
                tier == SpeechTier.TEST
        VoiceGuidanceMode.NORMAL -> true
    }

    private fun buildAnnouncement(
        maneuver: RouteManeuver,
        distanceMiles: Double,
        tier: SpeechTier,
        unit: DistanceUnit
    ): String {
        val coreInstruction = maneuver.verbalPreTransition
            .ifBlank { maneuver.instruction }
            .trim()
        val exitPrefix = maneuver.exitNumber?.let { "Take exit $it. " } ?: ""

        return when (tier) {
            SpeechTier.ROUTE_START -> coreInstruction
            SpeechTier.FAR_APPROACH, SpeechTier.NEAR_APPROACH -> {
                val distText = formatSpokenDistance(distanceMiles, unit)
                "In $distText, $exitPrefix$coreInstruction"
            }
            SpeechTier.IMMEDIATE -> {
                val post = maneuver.verbalPostTransition.takeIf { it.isNotBlank() }
                if (post != null) "$coreInstruction. $post" else "$exitPrefix$coreInstruction"
            }
            SpeechTier.REROUTE -> "Rerouting."
            SpeechTier.ARRIVAL -> "You have arrived at your destination."
            SpeechTier.TEST -> coreInstruction
        }
    }

    private fun formatSpokenDistance(miles: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.MILES -> {
                val feet = miles * 5280.0
                when {
                    miles >= 1.5 -> "${(miles * 10).roundToInt() / 10.0} miles"
                    miles >= 0.8 -> "1 mile"
                    feet >= 1200 -> "half a mile"
                    feet >= 500 -> "${((feet / 100.0).roundToInt() * 100)} feet"
                    else -> "200 feet"
                }
            }
            DistanceUnit.KILOMETERS -> {
                val km = miles * 1.60934
                val meters = km * 1000.0
                when {
                    km >= 1.0 -> "${(km * 10).roundToInt() / 10.0} kilometers"
                    else -> "${((meters / 50.0).roundToInt() * 50).coerceAtLeast(50)} meters"
                }
            }
        }
    }

    private fun speakText(text: String, utteranceId: String) {
        if (!isReady) return
        requestAudioFocus()
        val params = Bundle().apply {
            putInt(
                TextToSpeech.Engine.KEY_PARAM_STREAM,
                AudioManager.STREAM_MUSIC
            )
        }
        ttsInstance()?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .build()
            activeFocusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            activeFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }
}
