package com.latticeward.musiccopilot.app.di

import android.content.Context
import com.latticeward.musiccopilot.BuildConfig
import com.latticeward.musiccopilot.quality.api.TelemetryEvent
import com.latticeward.musiccopilot.voice.api.VoiceOrigin
import com.latticeward.musiccopilot.voice.api.SpeechEndpointQuality
import com.latticeward.musiccopilot.core.dispatchers.DispatcherProvider
import com.latticeward.musiccopilot.data.api.LibraryRepository
import com.latticeward.musiccopilot.playback.api.PlaybackGateway
import com.latticeward.musiccopilot.playback.api.VoiceDuckingPort
import com.latticeward.musiccopilot.playback.api.UnavailableVoiceDuckingPort
import com.latticeward.musiccopilot.voice.android.AndroidOfflineTextToSpeechEngine
import com.latticeward.musiccopilot.voice.android.AndroidVoiceFeedbackCatalog
import com.latticeward.musiccopilot.voice.feedback.EnglishVoiceFeedbackCatalog
import com.latticeward.musiccopilot.voice.android.TinyAsrSileroSpeechToTextEngine
import com.latticeward.musiccopilot.voice.android.UnavailableSpeechToTextEngine
import com.latticeward.musiccopilot.voice.android.UnavailableTextToSpeechEngine
import com.latticeward.musiccopilot.voice.api.SpeechToTextEngine
import com.latticeward.musiccopilot.voice.api.TextToSpeechEngine
import com.latticeward.musiccopilot.voice.session.DefaultVoiceSessionCoordinator
import com.latticeward.musiccopilot.voice.intent.ArtistDecisionPolicy
import com.latticeward.musiccopilot.voice.intent.RestrictedVoiceIntentMapper
import kotlinx.coroutines.CoroutineScope

/**
 * Production selects ONLY bundled local TinyASR English + Silero, otherwise fail
 * closed to manual. Tests with no Context retain synthetic disabled providers.
 * No remote provider registration, cloud key, streaming, or network fallback.
 */
internal object VoiceBindings {
    fun speechToText(context: Context?, dispatchers: DispatcherProvider): SpeechToTextEngine =
        if (context == null) UnavailableSpeechToTextEngine()
        else TinyAsrSileroSpeechToTextEngine(context, dispatchers)

    fun textToSpeech(context: Context?): TextToSpeechEngine =
        if (context == null) UnavailableTextToSpeechEngine()
        else AndroidOfflineTextToSpeechEngine(context)

    /**
     * Issue #11 P05 pure admission policy factory. P07 injects it into
     * the existing application-scoped coordinator without changing the five
     * #10 transport command policies. Local bounded BuildConfig only.
     */
    fun artistDecisionPolicy(): ArtistDecisionPolicy =
        ArtistDecisionPolicy(BuildConfig.VOICE_ARTIST_DIRECT_CONFIDENCE_THRESHOLD)

    fun coordinator(
        scope: CoroutineScope, stt: SpeechToTextEngine, tts: TextToSpeechEngine,
        playback: PlaybackGateway, enabled: Boolean,
        context: Context? = null,
        canBeginSession: () -> Boolean = { true },
        artistLibrary: LibraryRepository? = null,
        tryRecordVoiceOutcome: (TelemetryEvent.VoiceIntentOutcome) -> Unit = {},
        tryRecordApprovedVoiceEvent: (TelemetryEvent) -> Unit = {},
        onAcknowledgedDrivingCommand: (VoiceOrigin) -> Unit = {},
        onTerminalDrawLatencyProxy: (SpeechEndpointQuality?, Long?) -> Unit = { _, _ -> },
    ): DefaultVoiceSessionCoordinator = DefaultVoiceSessionCoordinator(
        scope, stt, tts, playback = playback,
        intentMapper = RestrictedVoiceIntentMapper(
            BuildConfig.VOICE_DIRECT_CONFIDENCE_THRESHOLD
        ),
        recognitionEnabled = enabled,
        // No fake success in production: if this app lost its Media3
        // controller, STT fails closed and manual Player remains usable.
        ducking = (playback as? VoiceDuckingPort) ?: UnavailableVoiceDuckingPort,
        feedbackCatalog = if (context == null) EnglishVoiceFeedbackCatalog
            else AndroidVoiceFeedbackCatalog(context),
        canBeginSession = canBeginSession,
        // Only production with the real local Room/MediaStore port enables
        // PLAY_ARTIST. No backend, second Player or synthetic confidence.
        artistLibrary = if (enabled) artistLibrary else null,
        artistAdmission = artistDecisionPolicy(),
        tryRecordVoiceOutcome = tryRecordVoiceOutcome,
        tryRecordApprovedVoiceEvent = tryRecordApprovedVoiceEvent,
        onAcknowledgedDrivingCommand = onAcknowledgedDrivingCommand,
        // Same source clock as Android STT's onEndpointSignal.
        elapsedRealtimeNanos = {
            android.os.SystemClock.elapsedRealtimeNanos()
        },
        onTerminalDrawLatencyProxy = onTerminalDrawLatencyProxy,
    )
}
