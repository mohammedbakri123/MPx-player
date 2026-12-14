package com.mpx.player.playback

import com.mpx.player.fakes.FakePlayerEngine
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.playback.engine.MpvPlaybackException
import com.mpx.player.playback.engine.PlayerEngine
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests [EngineEventTranslator] media-item transitions, subtitle confirmations,
 * playback parameter/video-size/decoder-init events, error publishing, and completion history.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EngineEventTranslatorMetadataTest {

    private suspend fun createFixture(scope: CoroutineScope): Fixture {
        val engine = FakePlayerEngine()
        val settings = FakeSettingsRepository()
        val store = FakeQueueStore()
        val queueHost = FakeQueueHost()
        val subHost = FakeSubtitleHost()
        val eventHost = FakeEngineEventHost()
        val resumeManager = PlaybackResumeManager(null, scope)
        resumeManager.awaitPreload()
        val queue = PlaybackQueue(
            engine = engine,
            queueStore = store,
            resumeManager = resumeManager,
            settingsRepository = settings,
            host = queueHost,
            scope = scope,
        )
        val subtitleManager = SubtitleManager(
            engine = engine,
            host = subHost,
            scope = scope,
            fileAccess = SubtitleManager.FileAccess(
                detectCodepage = { null },
                hasAllFilesAccess = { true },
                findSiblings = { emptyList<File>() },
                validateSibling = { null },
            ),
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        val translator = EngineEventTranslator(
            engine = engine,
            queue = queue,
            subtitleManager = subtitleManager,
            resumeManager = resumeManager,
            settingsRepository = settings,
            host = eventHost,
            scope = scope,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        return Fixture(
            engine = engine,
            settings = settings,
            store = store,
            queueHost = queueHost,
            subHost = subHost,
            eventHost = eventHost,
            resumeManager = resumeManager,
            queue = queue,
            subtitleManager = subtitleManager,
            translator = translator,
        )
    }

    private class Fixture(
        val engine: FakePlayerEngine,
        val settings: FakeSettingsRepository,
        val store: FakeQueueStore,
        val queueHost: FakeQueueHost,
        val subHost: FakeSubtitleHost,
        val eventHost: FakeEngineEventHost,
        val resumeManager: PlaybackResumeManager,
        val queue: PlaybackQueue,
        val subtitleManager: SubtitleManager,
        val translator: EngineEventTranslator,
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

        fun playQueue(vararg ids: String, startIndex: Int = 0, repeatMode: RepeatMode = RepeatMode.OFF) {
            val items = ids.map { video(it) }
            queue.playQueue(items, startIndex = startIndex)
            eventHost.state = queueHost.state.copy(repeatMode = repeatMode)
            engine.loadCalls.clear()
            engine.playCalls = 0
            engine.seekCalls.clear()
        }

        fun armPendingSubtitle(item: PlayableMedia = video("v1")) {
            subHost.currentItem = item
            subHost.queue = listOf(item)
            subtitleManager.loadExternalSubtitle("file:///sub.srt", "sub.srt", "application/x-subrip")
        }
    }

    @Test
    fun `transition publishes the new item refreshes and persists the index`() = runTest {
        val f = createFixture(this)
        f.playQueue("v1", "v2", "v3", startIndex = 0)
        f.resumeManager.saveResumePosition("v2", 7_000L, "content://video/v2")
        f.engine.hasNextMediaItem = true
        f.engine.hasPreviousMediaItem = true

        f.translator.onMediaItemTransition(1)

        assertEquals("v2", f.eventHost.state.currentItem?.id)
        assertEquals(1, f.eventHost.state.currentIndex)
        assertTrue(f.eventHost.state.hasNext)
        assertTrue(f.eventHost.state.hasPrevious)
        assertEquals(0, f.eventHost.state.videoWidth)
        assertEquals(0, f.eventHost.state.videoHeight)
        assertEquals(1, f.eventHost.refreshPositionAndTracksCalls)
        assertEquals(2, f.store.saveCalls)
        assertEquals(1, f.store.savedIndex)
        assertEquals(listOf("v2" to 7_000L), f.eventHost.historyCalls)
    }

    @Test
    fun `transition to the same item keeps the resume banner`() = runTest {
        val f = createFixture(this)
        f.playQueue("v1", "v2", startIndex = 0)
        f.eventHost.state = f.eventHost.state.copy(resumedFromMs = 5_000L)

        f.translator.onMediaItemTransition(0)

        assertEquals(5_000L, f.eventHost.state.resumedFromMs)
        assertEquals("v1", f.eventHost.state.currentItem?.id)
    }

    @Test
    fun `transition to another item clears the resume banner`() = runTest {
        val f = createFixture(this)
        f.playQueue("v1", "v2", startIndex = 0)
        f.eventHost.state = f.eventHost.state.copy(resumedFromMs = 5_000L)

        f.translator.onMediaItemTransition(1)

        assertNull(f.eventHost.state.resumedFromMs)
        assertEquals("v2", f.eventHost.state.currentItem?.id)
    }

    @Test
    fun `transition to no item clears the banner and the current item`() = runTest {
        val f = createFixture(this)
        f.playQueue("v1", "v2", startIndex = 0)
        f.eventHost.state = f.eventHost.state.copy(resumedFromMs = 5_000L)

        f.translator.onMediaItemTransition(9)

        assertNull(f.eventHost.state.currentItem)
        assertNull(f.eventHost.state.resumedFromMs)
        assertEquals(9, f.eventHost.state.currentIndex)
        assertEquals(2, f.store.saveCalls)
        assertEquals(9, f.store.savedIndex)
    }

    @Test
    fun `tracks-changed refreshes tracks and re-selects the pending subtitle`() = runTest {
        val f = createFixture(this)
        f.armPendingSubtitle()
        f.subHost.tracks = listOf(
            SubtitleTrackInfo(0, 0, "embedded", "en", isSelected = false),
            SubtitleTrackInfo(0, 1, "srt", "en", isSelected = false, isExternal = true),
            SubtitleTrackInfo(0, 2, "srt", "en", isSelected = false, isExternal = true),
        )

        f.translator.onTracksChanged()

        assertEquals(1, f.eventHost.refreshTracksCalls)
        assertEquals(listOf(0 to 2), f.engine.selectSubtitleCalls)
    }

    @Test
    fun `external subtitle confirmation reaches the subtitle manager`() = runTest {
        val f = createFixture(this)
        f.armPendingSubtitle()

        f.translator.onExternalSubtitleConfirmed("v1", success = true)

        assertEquals(listOf("Loaded subtitle: sub.srt"), f.subHost.notifications)
    }

    @Test
    fun `external subtitle confirmation for an unknown id is ignored`() = runTest {
        val f = createFixture(this)

        f.translator.onExternalSubtitleConfirmed("v1", success = true)

        assertTrue(f.subHost.notifications.isEmpty())
    }

    @Test
    fun `playback parameters publish the speed`() = runTest {
        val f = createFixture(this)

        f.translator.onPlaybackParametersChanged(1.5f)

        assertEquals(1.5f, f.eventHost.state.speed)
        assertEquals(listOf(1.5f), f.eventHost.speedCalls)
    }

    @Test
    fun `video size publishes width and height`() = runTest {
        val f = createFixture(this)

        f.translator.onVideoSizeChanged(1920, 1080)

        assertEquals(1920, f.eventHost.state.videoWidth)
        assertEquals(1080, f.eventHost.state.videoHeight)
    }

    @Test
    fun `decoder init notes a hardware-to-software fallback`() = runTest {
        val f = createFixture(this)
        f.eventHost.state = PlaybackState(decoderMode = DecoderMode.HW)

        f.translator.onVideoDecoderInitialized("OMX.google.h264.decoder")

        assertEquals("OMX.google.h264.decoder", f.eventHost.state.activeDecoderName)
        assertEquals(
            "Platform override: Hardware decoder unavailable for this format on this device. Fallback to OMX.google.h264.decoder.",
            f.eventHost.state.decoderFallbackNote,
        )
    }

    @Test
    fun `decoder init notes a software-to-hardware fallback`() = runTest {
        val f = createFixture(this)
        f.eventHost.state = PlaybackState(decoderMode = DecoderMode.SW)

        f.translator.onVideoDecoderInitialized("c2.qti.avc.decoder")

        assertEquals(
            "Platform override: Software decoder unavailable for this format. Fallback to c2.qti.avc.decoder.",
            f.eventHost.state.decoderFallbackNote,
        )
    }

    @Test
    fun `decoder init with a matching decoder leaves no note`() = runTest {
        val f = createFixture(this)
        f.eventHost.state = PlaybackState(decoderMode = DecoderMode.HW)

        f.translator.onVideoDecoderInitialized("c2.qti.avc.decoder")

        assertEquals("c2.qti.avc.decoder", f.eventHost.state.activeDecoderName)
        assertNull(f.eventHost.state.decoderFallbackNote)
    }

    @Test
    fun `error cancels the watchdog ends preparing and publishes the banner`() = runTest {
        val f = createFixture(this)
        f.eventHost.state = PlaybackState(isPreparing = true)

        f.translator.onError(Exception("boom"))

        assertEquals(1, f.eventHost.watchdogCancelCalls)
        assertFalse(f.eventHost.state.isPreparing)
        assertEquals("Playback error: boom", f.eventHost.state.userNotification)
        assertEquals(1, f.eventHost.errorCalls.size)
    }

    @Test
    fun `codec error takes the codec branch`() = runTest {
        val f = createFixture(this)

        f.translator.onError(MpvPlaybackException("codec boom", codecName = "H.265"))

        assertEquals("codec:H.265", f.eventHost.state.userNotification)
    }

    @Test
    fun `engineEventTranslator writes directly to PlaybackStateStore without proxy`() = runTest {
        val store = PlaybackStateStore()
        val dispatchedEvents = mutableListOf<PlaybackEvent>()
        store.setEventListener { dispatchedEvents.add(it) }

        val fixture = createFixture(this)
        val translator = EngineEventTranslator(
            engine = fixture.engine,
            queue = fixture.queue,
            subtitleManager = fixture.subtitleManager,
            resumeManager = fixture.resumeManager,
            settingsRepository = fixture.settings,
            host = store,
            scope = this,
            ioDispatcher = UnconfinedTestDispatcher(),
        )

        translator.onPlaybackStateChanged(PlayerEngine.STATE_READY)
        assertEquals(PlayerEngine.STATE_READY, store.state.playbackState)
        assertFalse(store.state.isPreparing)

        translator.onIsPlayingChanged(true)
        assertTrue(store.state.isPlaying)
        assertTrue(dispatchedEvents.contains(PlaybackEvent.StartPositionTicker))
    }

    @Test
    fun `STATE_ENDED marks current item completed`() = runTest {
        val f = createFixture(this)
        val item = f.video("v1", durationMs = 100_000L)
        f.queue.playQueue(listOf(item), 0)
        f.eventHost.state = PlaybackState(currentItem = item)
        f.engine.duration = 100_000L

        f.translator.onPlaybackStateChanged(PlayerEngine.STATE_ENDED)

        assertEquals(listOf("v1" to 100_000L), f.eventHost.completedHistoryCalls)
    }

    @Test
    fun `pause at 95 percent marks completed and pause at 50 percent does not`() = runTest {
        val f = createFixture(this)
        val item = f.video("v1", durationMs = 100_000L)
        f.queue.playQueue(listOf(item), 0)
        f.eventHost.state = PlaybackState(currentItem = item, isPlaying = true)
        f.engine.duration = 100_000L

        f.engine.currentPosition = 50_000L
        f.translator.onIsPlayingChanged(false)
        assertTrue(f.eventHost.completedHistoryCalls.isEmpty())

        f.engine.currentPosition = 95_000L
        f.translator.onIsPlayingChanged(false)
        assertEquals(listOf("v1" to 100_000L), f.eventHost.completedHistoryCalls)
    }

    private class FakeQueueStore : QueueStore {
        var saveCalls: Int = 0
        var savedIndex: Int = 0
        private var stored: PersistedQueue? = null
        override fun save(items: List<PlayableMedia>, currentIndex: Int) {
            saveCalls++
            savedIndex = currentIndex
            stored = if (items.isEmpty()) null else PersistedQueue(items, currentIndex)
        }
        override fun load(): PersistedQueue? = stored
        override fun clear() { stored = null; savedIndex = 0 }
    }

    private class FakeQueueHost : QueueHost {
        override var state: PlaybackState = PlaybackState()
        override fun publishSession(
            items: List<PlayableMedia>,
            targetIndex: Int,
            targetItem: PlayableMedia,
            resumedFromMs: Long?,
            speed: Float,
            shuffleEnabled: Boolean,
            hasPrevious: Boolean,
            hasNext: Boolean,
        ) {
            state = state.copy(
                currentItem = targetItem,
                queue = items,
                currentIndex = targetIndex,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                resumedFromMs = resumedFromMs,
                speed = speed,
                shuffleEnabled = shuffleEnabled,
                isPreparing = targetItem.isVideo,
                videoWidth = 0,
                videoHeight = 0,
            )
        }
        override fun publishQueueOrder(items: List<PlayableMedia>, currentIndex: Int, shuffleEnabled: Boolean, hasPrevious: Boolean, hasNext: Boolean) {}
        override fun publishShuffleEnabled(enabled: Boolean) {}
        override fun publishRepeatMode(mode: RepeatMode) {}
        override fun recordHistory(item: PlayableMedia, positionMs: Long) {}
        override fun clearAutoDetectAttempts() {}
        override fun refreshPositionAndTracks() {}
        override fun refreshPosition() {}
        override fun startPositionTicker() {}
        override fun armLoadWatchdog() {}
    }

    private class FakeSubtitleHost : SubtitleHost {
        override var currentItem: PlayableMedia? = null
        var queue: List<PlayableMedia> = emptyList()
        var tracks: List<SubtitleTrackInfo> = emptyList()
        val notifications = mutableListOf<String>()
        override val liveQueue: List<PlayableMedia> get() = queue
        override val subtitleTracks: List<SubtitleTrackInfo> get() = tracks
        override fun commitSubtitleItem(index: Int, updatedItem: PlayableMedia, notification: String?) {
            queue = queue.toMutableList().also { it[index] = updatedItem }
            currentItem = updatedItem
        }
        override fun subtitleLoadedMessage(displayName: String) = "Loaded subtitle: $displayName"
        override fun subtitleFailedMessage(displayName: String) = "Failed to load subtitle: $displayName"
        override fun showNotification(message: String) { notifications.add(message) }
        override fun refreshTracksState() {}
    }

    private class FakeEngineEventHost : EngineEventHost {
        override var state: PlaybackState = PlaybackState()
        val historyCalls = mutableListOf<Pair<String, Long>>()
        val completedHistoryCalls = mutableListOf<Pair<String, Long>>()
        val speedCalls = mutableListOf<Float>()
        val errorCalls = mutableListOf<Exception>()
        var watchdogCancelCalls: Int = 0
        var refreshPositionAndTracksCalls: Int = 0
        var refreshTracksCalls: Int = 0

        override fun publishIsPlaying(isPlaying: Boolean) { state = state.copy(isPlaying = isPlaying) }
        override fun startBackgroundService() {}
        override fun startPositionTicker() {}
        override fun stopPositionTicker() {}
        override fun flushPosition() {}
        override fun recordHistory(item: PlayableMedia, positionMs: Long) { historyCalls.add(item.id to positionMs) }
        override fun recordPauseHistory(item: PlayableMedia, positionMs: Long, durationMs: Long) {}
        override fun markHistoryCompleted(item: PlayableMedia, durationMs: Long) { completedHistoryCalls.add(item.id to durationMs) }
        override fun cancelLoadWatchdog() { watchdogCancelCalls++ }
        override fun publishEngineState(playbackState: Int, isPreparing: Boolean, userNotification: String?) {
            state = state.copy(playbackState = playbackState, isPreparing = isPreparing, userNotification = userNotification)
        }
        override fun refreshPositionAndTracks() { refreshPositionAndTracksCalls++ }
        override fun maybeAutoDetectSubtitles() {}
        override fun publishTransition(item: PlayableMedia?, index: Int, hasPrevious: Boolean, hasNext: Boolean, resumedFromMs: Long?) {
            state = state.copy(
                currentItem = item,
                currentIndex = index,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                resumedFromMs = resumedFromMs,
                videoWidth = 0,
                videoHeight = 0,
            )
        }
        override fun refreshTracksState() { refreshTracksCalls++ }
        override fun publishSpeed(speed: Float) { speedCalls.add(speed); state = state.copy(speed = speed) }
        override fun publishVideoSize(width: Int, height: Int) { state = state.copy(videoWidth = width, videoHeight = height) }
        override fun publishDecoderInitialized(decoderName: String, fallbackNote: String?) {
            state = state.copy(activeDecoderName = decoderName, decoderFallbackNote = fallbackNote)
        }
        override fun publishEngineError(error: Exception) {
            errorCalls.add(error)
            state = state.copy(
                isPreparing = false,
                userNotification = if (error is MpvPlaybackException && error.codecName != null) {
                    "codec:${error.codecName}"
                } else {
                    "Playback error: ${error.message}"
                },
            )
        }
    }
}
