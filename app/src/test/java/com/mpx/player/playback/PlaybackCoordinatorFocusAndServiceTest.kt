package com.mpx.player.playback

import androidx.room.InvalidationTracker
import com.mpx.player.data.local.dao.FavouriteDao
import com.mpx.player.data.local.dao.PlaybackHistoryDao
import com.mpx.player.data.local.dao.PlaybackResumeDao
import com.mpx.player.data.local.dao.PlaylistDao
import com.mpx.player.data.local.db.MpxDatabase
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.fakes.FakeMediaPersistenceRepository
import com.mpx.player.fakes.FakePlayerEngine
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.playback.engine.PlayerEngine
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests [PlaybackCoordinator] audio focus handling ([PlaybackFocusHandler]),
 * background service gating, history completion, task removal, and explicit
 * collaborator injection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackCoordinatorFocusAndServiceTest {

    private suspend fun createFixture(
        scope: TestScope,
        settings: AppSettings = AppSettings(),
    ): Fixture {
        val engine = FakePlayerEngine()
        val settingsRepo = FakeSettingsRepository(settings)
        val persistence = FakeMediaPersistenceRepository()
        val database = FakeMpxDatabase()
        val store = FakeQueueStore()
        val strings = FakeCoordinatorStrings()
        val backgroundService = FakeBackgroundService()
        val audioFocusManager = FakeAudioFocusManager()
        val workScope = CoroutineScope(scope.backgroundScope.coroutineContext)
        val resumeManager = PlaybackResumeManager(null, workScope)
        resumeManager.awaitPreload()
        val coordinator = PlaybackCoordinator(
            database = database,
            persistenceRepository = persistence,
            resumeManager = resumeManager,
            settingsRepository = settingsRepo,
            engine = engine,
            queueStore = store,
            subtitleFileAccess = SubtitleManager.FileAccess(
                detectCodepage = { null },
                hasAllFilesAccess = { true },
                findSiblings = { emptyList<File>() },
                validateSibling = { null },
            ),
            scope = workScope,
            ioDispatcher = UnconfinedTestDispatcher(),
            strings = strings,
            backgroundService = backgroundService,
            audioFocusManager = audioFocusManager,
            errorLog = { _, _ -> },
            clock = { scope.testScheduler.currentTime },
        )
        return Fixture(
            engine = engine,
            settingsRepo = settingsRepo,
            persistence = persistence,
            backgroundService = backgroundService,
            audioFocusManager = audioFocusManager,
            coordinator = coordinator,
        )
    }

    private class Fixture(
        val engine: FakePlayerEngine,
        val settingsRepo: FakeSettingsRepository,
        val persistence: FakeMediaPersistenceRepository,
        val backgroundService: FakeBackgroundService,
        val audioFocusManager: FakeAudioFocusManager,
        val coordinator: PlaybackCoordinator,
    ) {
        fun video(
            id: String,
            isVideo: Boolean = true,
            durationMs: Long = 0L,
        ) = PlayableMedia(
            id = id,
            title = "Video $id",
            uri = "content://video/$id",
            isVideo = isVideo,
            durationMs = durationMs,
        )

        fun playVideos(vararg ids: String, startIndex: Int = 0) {
            val items = ids.map { video(it) }
            coordinator.playQueue(items, startIndex = startIndex)
            engine.loadCalls.clear()
            engine.playCalls = 0
            engine.seekCalls.clear()
            engine.pauseCalls = 0
        }
    }

    private class FakeQueueStore : QueueStore {
        private var stored: PersistedQueue? = null
        override fun save(items: List<PlayableMedia>, currentIndex: Int) {
            stored = if (items.isEmpty()) null else PersistedQueue(items, currentIndex)
        }
        override fun load(): PersistedQueue? = stored
        override fun clear() {
            stored = null
        }
    }

    private class FakeMpxDatabase : MpxDatabase() {
        override fun createInvalidationTracker(): InvalidationTracker =
            throw UnsupportedOperationException("not used")
        override fun clearAllTables() = throw UnsupportedOperationException("not used")
        override fun favouriteDao(): FavouriteDao = throw UnsupportedOperationException("not used")
        override fun playbackHistoryDao(): PlaybackHistoryDao = throw UnsupportedOperationException("not used")
        override fun playlistDao(): PlaylistDao = throw UnsupportedOperationException("not used")
        override fun playbackResumeDao(): PlaybackResumeDao = throw UnsupportedOperationException("not used")
    }

    private class FakeCoordinatorStrings : CoordinatorStrings {
        override fun codecError(codecName: String): String = "codec:$codecName"
        override fun subtitleLoaded(displayName: String): String = "Loaded subtitle: $displayName"
        override fun subtitleFailed(displayName: String): String = "Failed to load subtitle: $displayName"
        override fun backgroundActiveBanner(): String = "banner:background"
    }

    private class FakeBackgroundService : BackgroundService {
        var startCalls: Int = 0
        var stopCalls: Int = 0
        override fun start() { startCalls++ }
        override fun stop() { stopCalls++ }
    }

    private class FakeAudioFocusManager : AudioFocusManager {
        var focusGranted: Boolean = true
        var requestCount: Int = 0
        var abandonCount: Int = 0
        var activeListener: AudioFocusManager.Listener? = null

        override fun requestAudioFocus(): Boolean {
            requestCount++
            return focusGranted
        }

        override fun abandonAudioFocus() {
            abandonCount++
        }

        override fun setListener(listener: AudioFocusManager.Listener?) {
            this.activeListener = listener
        }
    }

    @Test
    fun `playing with background play starts the service and pause records history`() = runTest {
        val f = createFixture(this, AppSettings(backgroundPlay = true))
        f.playVideos("v1")
        assertEquals(1, f.persistence.historyRecords.size)
        f.engine.currentPosition = 5_000L
        f.engine.duration = 60_000L

        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)
        assertTrue(f.coordinator.playbackState.value.isPlaying)
        assertEquals(1, f.backgroundService.startCalls)

        f.coordinator.engineEventTranslator.onIsPlayingChanged(false)
        assertFalse(f.coordinator.playbackState.value.isPlaying)
        assertEquals(5_000L, f.coordinator.playbackState.value.currentPositionMs)
        assertEquals(2, f.persistence.historyRecords.size)
        val pauseRow = f.persistence.historyRecords[1]
        assertEquals("content://video/v1", pauseRow.mediaUri)
        assertEquals(5_000L, pauseRow.playbackPositionMs)
        assertEquals(60_000L, pauseRow.durationMs)
    }

    @Test
    fun `completion flag marks on ENDED and 95 percent pause, survives replay at 10s, and clears on clearHistory`() = runTest {
        val f = createFixture(this)
        f.playVideos("v1")
        f.engine.duration = 100_000L

        f.engine.currentPosition = 50_000L
        f.coordinator.engineEventTranslator.onIsPlayingChanged(false)
        assertFalse("content://video/v1" in f.persistence.observeCompletedUris().first())

        f.engine.currentPosition = 95_000L
        f.coordinator.engineEventTranslator.onIsPlayingChanged(false)
        assertTrue("content://video/v1" in f.persistence.observeCompletedUris().first())

        f.playVideos("v1")
        f.engine.duration = 100_000L
        f.engine.currentPosition = 10_000L
        f.coordinator.engineEventTranslator.onIsPlayingChanged(false)
        assertTrue("content://video/v1" in f.persistence.observeCompletedUris().first())

        f.persistence.clearHistory()
        assertTrue(f.persistence.observeCompletedUris().first().isEmpty())
        assertTrue(f.persistence.observePlayedUris().first().isEmpty())

        f.playVideos("v1")
        f.engine.duration = 100_000L
        f.coordinator.engineEventTranslator.onPlaybackStateChanged(PlayerEngine.STATE_ENDED)
        assertTrue("content://video/v1" in f.persistence.observeCompletedUris().first())
    }

    @Test
    fun `foreground video playback does not start background service until app leaves foreground`() = runTest {
        val f = createFixture(this, AppSettings(backgroundPlay = true))
        f.coordinator.setPlayerActivityVisible(true)
        f.playVideos("v1")

        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)
        assertEquals(0, f.backgroundService.startCalls)

        f.coordinator.setPlayerActivityVisible(false)
        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)
        assertEquals(1, f.backgroundService.startCalls)
    }

    @Test
    fun `foreground audio playback still starts background service`() = runTest {
        val f = createFixture(this, AppSettings(backgroundPlay = false))
        val audio = PlayableMedia(
            id = "a1",
            title = "Track 1",
            subtitle = "Artist",
            uri = "content://audio/a1",
            isVideo = false,
            durationMs = 180_000L,
        )
        f.coordinator.playQueue(listOf(audio), startIndex = 0)

        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)
        assertEquals(1, f.backgroundService.startCalls)
    }

    @Test
    fun `play requests audio focus and respects rejection`() = runTest {
        val f = createFixture(this)
        f.audioFocusManager.focusGranted = false

        f.coordinator.play()

        assertEquals(1, f.audioFocusManager.requestCount)
        assertEquals(0, f.engine.playCalls)

        f.audioFocusManager.focusGranted = true
        f.coordinator.play()

        assertEquals(2, f.audioFocusManager.requestCount)
        assertEquals(1, f.engine.playCalls)
    }

    @Test
    fun `permanent focus loss pauses playback and abandons focus`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        assertEquals(1, f.engine.playCalls)

        f.audioFocusManager.activeListener?.onAudioFocusLost(isTransient = false, canDuck = false)

        assertEquals(1, f.engine.pauseCalls)
        assertTrue(f.audioFocusManager.abandonCount >= 1)
    }

    @Test
    fun `transient focus loss pauses playback and regain resumes playback`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        assertEquals(1, f.engine.playCalls)

        f.audioFocusManager.activeListener?.onAudioFocusLost(isTransient = true, canDuck = false)
        assertEquals(1, f.engine.pauseCalls)

        f.audioFocusManager.activeListener?.onAudioFocusGained()
        assertEquals(2, f.engine.playCalls)
    }

    @Test
    fun `user pause during transient focus loss cancels auto-resume`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        assertEquals(1, f.engine.playCalls)

        f.audioFocusManager.activeListener?.onAudioFocusLost(isTransient = true, canDuck = false)
        assertEquals(1, f.engine.pauseCalls)

        f.coordinator.pause()

        f.audioFocusManager.activeListener?.onAudioFocusGained()
        assertEquals(1, f.engine.playCalls)
    }

    @Test
    fun `audio becoming noisy pauses playback and abandons focus`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        assertEquals(1, f.engine.playCalls)

        f.audioFocusManager.activeListener?.onAudioBecomingNoisy()
        assertEquals(1, f.engine.pauseCalls)
        assertTrue(f.audioFocusManager.abandonCount >= 1)
    }

    @Test
    fun `sleep timer countdown continues during transient focus loss and auto-resume`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        f.coordinator.setSleepTimer(10)

        advanceTimeBy(60_001L)
        val remainingBefore = f.coordinator.playbackState.value.sleepTimerRemainingSeconds
        assertTrue(remainingBefore != null && remainingBefore <= 540L)

        f.audioFocusManager.activeListener?.onAudioFocusLost(isTransient = true, canDuck = false)
        assertEquals(1, f.engine.pauseCalls)

        advanceTimeBy(60_001L)
        val remainingDuring = f.coordinator.playbackState.value.sleepTimerRemainingSeconds
        assertTrue(remainingDuring != null && remainingDuring <= 480L)

        f.audioFocusManager.activeListener?.onAudioFocusGained()
        assertEquals(2, f.engine.playCalls)

        advanceTimeBy(60_001L)
        val remainingAfter = f.coordinator.playbackState.value.sleepTimerRemainingSeconds
        assertTrue(remainingAfter != null && remainingAfter <= 420L)
    }

    @Test
    fun `sleep timer expiry during transient focus loss cancels auto-resume on focus regain`() = runTest {
        val f = createFixture(this)
        f.coordinator.play()
        f.coordinator.setSleepTimer(1)

        advanceTimeBy(30_000L)
        f.audioFocusManager.activeListener?.onAudioFocusLost(isTransient = true, canDuck = false)
        assertEquals(1, f.engine.pauseCalls)

        advanceTimeBy(31_000L)
        assertNull(f.coordinator.playbackState.value.sleepTimerMinutes)
        assertNull(f.coordinator.playbackState.value.sleepTimerRemainingSeconds)

        f.audioFocusManager.activeListener?.onAudioFocusGained()
        assertEquals(1, f.engine.playCalls)
    }

    @Test
    fun `coordinator connects queue and index provider to engine as single source of truth`() = runTest {
        val f = createFixture(this)
        assertNotNull(f.engine.capturedQueueProvider)
        assertNotNull(f.engine.capturedIndexProvider)

        assertTrue(f.engine.capturedQueueProvider!!.invoke().isEmpty())
        assertEquals(-1, f.engine.capturedIndexProvider!!.invoke())

        f.playVideos("v1", "v2", startIndex = 1)

        val queue = f.engine.capturedQueueProvider!!.invoke()
        assertEquals(2, queue.size)
        assertEquals("v1", queue[0].id)
        assertEquals("v2", queue[1].id)
        assertEquals(1, f.engine.capturedIndexProvider!!.invoke())

        f.coordinator.stop()
        assertTrue(f.engine.capturedQueueProvider!!.invoke().isEmpty())
        assertEquals(-1, f.engine.capturedIndexProvider!!.invoke())
    }

    @Test
    fun `onTaskRemoved with backgroundPlay false pauses playback and returns true`() = runTest {
        val f = createFixture(this, AppSettings(backgroundPlay = false))
        f.coordinator.play()
        f.coordinator.engineEventTranslator.onPlaybackStateChanged(PlayerEngine.STATE_READY)
        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)

        val shouldStop = f.coordinator.onTaskRemoved()

        assertTrue(shouldStop)
        assertEquals(1, f.engine.pauseCalls)
        assertFalse(f.coordinator.playbackState.value.isBackgroundPlaying)
    }

    @Test
    fun `onTaskRemoved with backgroundPlay true and isPlaying true returns false without pausing`() = runTest {
        val f = createFixture(this, AppSettings(backgroundPlay = true))
        f.coordinator.play()
        f.coordinator.engineEventTranslator.onPlaybackStateChanged(PlayerEngine.STATE_READY)
        f.coordinator.engineEventTranslator.onIsPlayingChanged(true)

        val shouldStop = f.coordinator.onTaskRemoved()

        assertFalse(shouldStop)
        assertEquals(0, f.engine.pauseCalls)
    }

    @Test
    fun `narrow settings accessors return fresh values from settings repository`() = runTest {
        val f = createFixture(
            this,
            AppSettings(
                backgroundPlay = true,
                doubleTapSeekSeconds = 15,
                resumePlayback = true,
            ),
        )

        assertTrue(f.coordinator.isBackgroundPlayEnabled())
        assertEquals(15_000L, f.coordinator.getDoubleTapSeekDurationMs())
        assertTrue(f.coordinator.isResumePlaybackEnabled())

        f.settingsRepo.stored = f.settingsRepo.stored.copy(
            backgroundPlay = false,
            doubleTapSeekSeconds = 30,
            resumePlayback = false,
        )

        assertFalse(f.coordinator.isBackgroundPlayEnabled())
        assertEquals(30_000L, f.coordinator.getDoubleTapSeekDurationMs())
        assertFalse(f.coordinator.isResumePlaybackEnabled())
    }

    @Test
    fun `coordinator accepts injected subtitleManager, playbackQueue, and engineEventTranslator via constructor`() = runTest {
        val engine = FakePlayerEngine()
        val settingsRepo = FakeSettingsRepository()
        val persistence = FakeMediaPersistenceRepository()
        val database = FakeMpxDatabase()
        val workScope = CoroutineScope(backgroundScope.coroutineContext)
        val resumeManager = PlaybackResumeManager(null, workScope)

        val stubHost = object : SubtitleHost, QueueHost, EngineEventHost {
            override val state: PlaybackState = PlaybackState()
            override val currentItem: PlayableMedia? = null
            override val liveQueue: List<PlayableMedia> = emptyList()
            override val subtitleTracks: List<SubtitleTrackInfo> = emptyList()
            override fun commitSubtitleItem(index: Int, updatedItem: PlayableMedia, notification: String?) = Unit
            override fun subtitleLoadedMessage(displayName: String): String = ""
            override fun subtitleFailedMessage(displayName: String): String = ""
            override fun showNotification(message: String) = Unit
            override fun refreshTracksState() = Unit
            override fun publishSession(
                items: List<PlayableMedia>,
                targetIndex: Int,
                targetItem: PlayableMedia,
                resumedFromMs: Long?,
                speed: Float,
                shuffleEnabled: Boolean,
                hasPrevious: Boolean,
                hasNext: Boolean,
            ) = Unit
            override fun publishQueueOrder(
                items: List<PlayableMedia>,
                currentIndex: Int,
                shuffleEnabled: Boolean,
                hasPrevious: Boolean,
                hasNext: Boolean,
            ) = Unit
            override fun publishShuffleEnabled(enabled: Boolean) = Unit
            override fun publishRepeatMode(mode: RepeatMode) = Unit
            override fun recordHistory(item: PlayableMedia, positionMs: Long) = Unit
            override fun clearAutoDetectAttempts() = Unit
            override fun refreshPositionAndTracks() = Unit
            override fun refreshPosition() = Unit
            override fun startPositionTicker() = Unit
            override fun armLoadWatchdog() = Unit
            override fun publishIsPlaying(isPlaying: Boolean) = Unit
            override fun startBackgroundService() = Unit
            override fun stopPositionTicker() = Unit
            override fun flushPosition() = Unit
            override fun recordPauseHistory(item: PlayableMedia, positionMs: Long, durationMs: Long) = Unit
            override fun markHistoryCompleted(item: PlayableMedia, durationMs: Long) = Unit
            override fun cancelLoadWatchdog() = Unit
            override fun publishEngineState(playbackState: Int, isPreparing: Boolean, userNotification: String?) = Unit
            override fun maybeAutoDetectSubtitles() = Unit
            override fun publishTransition(
                item: PlayableMedia?,
                index: Int,
                hasPrevious: Boolean,
                hasNext: Boolean,
                resumedFromMs: Long?,
            ) = Unit
            override fun publishSpeed(speed: Float) = Unit
            override fun publishVideoSize(width: Int, height: Int) = Unit
            override fun publishDecoderInitialized(decoderName: String, fallbackNote: String?) = Unit
            override fun publishEngineError(error: Exception) = Unit
        }

        val customSubtitleManager = SubtitleManager(
            engine = engine,
            host = stubHost,
            scope = workScope,
            fileAccess = SubtitleManager.FileAccess(
                detectCodepage = { null },
                hasAllFilesAccess = { true },
                findSiblings = { emptyList() },
                validateSibling = { null },
            ),
        )
        val customQueue = PlaybackQueue(
            engine = engine,
            queueStore = FakeQueueStore(),
            resumeManager = resumeManager,
            settingsRepository = settingsRepo,
            host = stubHost,
            scope = workScope,
        )
        val customTranslator = EngineEventTranslator(
            engine = engine,
            queue = customQueue,
            subtitleManager = customSubtitleManager,
            resumeManager = resumeManager,
            settingsRepository = settingsRepo,
            host = stubHost,
            scope = workScope,
        )

        val coordinator = PlaybackCoordinator(
            database = database,
            persistenceRepository = persistence,
            resumeManager = resumeManager,
            settingsRepository = settingsRepo,
            engine = engine,
            scope = workScope,
            strings = FakeCoordinatorStrings(),
            backgroundService = FakeBackgroundService(),
            audioFocusManager = FakeAudioFocusManager(),
            subtitleManager = customSubtitleManager,
            playbackQueue = customQueue,
            engineEventTranslator = customTranslator,
        )

        assertSame(customSubtitleManager, coordinator.subtitleManager)
        assertSame(customQueue, coordinator.playbackQueue)
        assertSame(customTranslator, coordinator.engineEventTranslator)
        assertSame(customTranslator, engine.capturedListener)
    }
}
