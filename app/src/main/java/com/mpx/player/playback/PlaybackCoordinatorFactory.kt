package com.mpx.player.playback

import android.content.Context
import com.mpx.player.R
import com.mpx.player.data.local.db.MpxDatabase
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.engine.MpvPlayerEngine
import com.mpx.player.playback.engine.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

internal fun buildProductionPlaybackCoordinator(
    context: Context,
    database: MpxDatabase,
    persistenceRepository: MediaPersistenceRepository,
    settingsRepository: AppSettingsRepository,
): PlaybackCoordinator {
    val appContext = context.applicationContext
    val resumeManager = PlaybackResumeManager(persistenceRepository)
    val queueStore = PlaybackQueueStore(appContext)
    val initialDecoderMode = resolveInitialDecoderModeFrom(settingsRepository)
    val engine: PlayerEngine = MpvPlayerEngine(appContext, initialDecoderMode, settingsRepository)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val strings = ProductionStrings(appContext)
    val stateStore = PlaybackStateStore(
        initialDecoderMode = initialDecoderMode,
        strings = strings,
    )
    val subtitleManager = SubtitleManager(
        engine = engine,
        host = stateStore,
        scope = scope,
        fileAccess = SubtitleManager.productionFileAccess(appContext),
    )
    val playbackQueue = PlaybackQueue(
        engine = engine,
        queueStore = queueStore,
        resumeManager = resumeManager,
        settingsRepository = settingsRepository,
        host = stateStore,
        scope = scope,
    )
    val engineEventTranslator = EngineEventTranslator(
        engine = engine,
        queue = playbackQueue,
        subtitleManager = subtitleManager,
        resumeManager = resumeManager,
        settingsRepository = settingsRepository,
        host = stateStore,
        scope = scope,
    )
    return PlaybackCoordinator(
        database = database,
        persistenceRepository = persistenceRepository,
        resumeManager = resumeManager,
        settingsRepository = settingsRepository,
        engine = engine,
        scope = scope,
        strings = strings,
        backgroundService = ProductionBackgroundService(appContext),
        audioFocusManager = ProductionAudioFocusManager(appContext),
        initialDecoderMode = initialDecoderMode,
        subtitleManager = subtitleManager,
        playbackQueue = playbackQueue,
        engineEventTranslator = engineEventTranslator,
        stateStore = stateStore,
    )
}

internal fun resolveInitialDecoderModeFrom(
    settingsRepository: AppSettingsRepository,
): DecoderMode = try {
    val savedModeStr = settingsRepository.load().decoderMode
    DecoderMode.values().find { it.label == savedModeStr } ?: DecoderMode.HW
} catch (_: Exception) {
    DecoderMode.HW
}

private class ProductionStrings(private val context: Context) : CoordinatorStrings {
    override fun codecError(codecName: String): String =
        context.getString(R.string.player_codec_error, codecName)

    override fun subtitleLoaded(displayName: String): String =
        context.getString(R.string.player_toast_subtitle_loaded, displayName)

    override fun subtitleFailed(displayName: String): String =
        context.getString(R.string.player_subtitle_load_failed, displayName)

    override fun backgroundActiveBanner(): String =
        context.getString(R.string.player_background_active_banner)
}

private class ProductionBackgroundService(private val context: Context) : BackgroundService {
    override fun start() {
        PlaybackService.start(context, allowBackground = true)
    }

    override fun stop() {
        PlaybackService.stop(context)
    }
}
