package com.mpx.player.playback.engine

import android.graphics.SurfaceTexture
import android.view.Surface
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.PlayableMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MpvCoreEngineTest {

    private lateinit var testContext: TestContext
    private lateinit var fakePort: FakeMpvPort
    private lateinit var directHandler: DirectEngineHandler
    private lateinit var fakeHost: TestHost
    private lateinit var fakeListener: TestListener
    private lateinit var surface: Surface

    private class TestHost : MpvCoreEngine.Host {
        var queue = mutableListOf<PlayableMedia>()
        var mediaIndex = 0
        var currentHwdecMode: DecoderMode = DecoderMode.HW
        var currentHwdecVal: String = "mediacodec"
        val loadStartedEvents = mutableListOf<Unit>()
        val loadResolvedEvents = mutableListOf<String>()
        val trackListChangedEvents = mutableListOf<Unit>()
        val fileLoadedEvents = mutableListOf<Unit>()

        override fun hwdecValueFor(mode: DecoderMode): String = when (mode) {
            DecoderMode.HW -> "mediacodec"
            DecoderMode.HW_PLUS -> "mediacodec-copy"
            DecoderMode.SW -> "no"
        }

        override fun hwdecValueForStage(stage: MpvCoreEngine.DecoderStage): String = when (stage) {
            MpvCoreEngine.DecoderStage.HW -> "mediacodec"
            MpvCoreEngine.DecoderStage.HW_PLUS -> "mediacodec-copy"
            MpvCoreEngine.DecoderStage.SW -> "no"
        }

        override fun applyHwdecForMode(mode: DecoderMode) {
            currentHwdecMode = mode
            currentHwdecVal = hwdecValueFor(mode)
        }

        override fun applyPostInitSettings(core: MpvCoreEngine) {}

        override fun onLoadStarted() {
            loadStartedEvents.add(Unit)
        }

        override fun onLoadTargetResolved(mediaId: String) {
            loadResolvedEvents.add(mediaId)
        }

        override fun onTrackListChanged() {
            trackListChangedEvents.add(Unit)
        }

        override fun onFileLoaded() {
            fileLoadedEvents.add(Unit)
        }

        override fun getCurrentQueue(): List<PlayableMedia> = queue

        override fun getCurrentMediaIndex(): Int = mediaIndex

        var settings: AppSettings = AppSettings()
        override fun loadSettings(): AppSettings = settings
    }

    private class TestListener : PlayerEngine.Listener {
        var playbackState: Int? = null
        var isPlaying: Boolean? = null
        val errors = mutableListOf<Exception>()
        var transitionIndex: Int? = null
        var speed: Float? = null
        var videoDecoderInitialized: String? = null
        var videoWidth: Int? = null
        var videoHeight: Int? = null

        override fun onPlaybackStateChanged(playbackState: Int) {
            this.playbackState = playbackState
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this.isPlaying = isPlaying
        }

        override fun onMediaItemTransition(index: Int) {
            transitionIndex = index
        }

        override fun onPlaybackParametersChanged(speed: Float) {
            this.speed = speed
        }

        override fun onVideoSizeChanged(width: Int, height: Int) {
            this.videoWidth = width
            this.videoHeight = height
        }

        override fun onError(error: Exception) {
            errors.add(error)
        }

        override fun onVideoDecoderInitialized(decoderName: String) {
            videoDecoderInitialized = decoderName
        }
    }

    @Before
    fun setUp() {
        testContext = TestContext()
        fakePort = FakeMpvPort()
        directHandler = DirectEngineHandler()
        fakeHost = TestHost()
        fakeListener = TestListener()
        surface = Surface(SurfaceTexture(0))
    }

    private fun createEngine(
        initialDecoderMode: DecoderMode = DecoderMode.HW,
        port: MpvPort = fakePort,
    ): MpvCoreEngine {
        val engine = MpvCoreEngine(
            context = testContext,
            initialDecoderMode = initialDecoderMode,
            host = fakeHost,
            port = port,
            mainHandler = directHandler,
        )
        engine.setListener(fakeListener)
        return engine
    }

    // --- 1. Init failure capture ---

    @Test
    fun `init failure captured when port init fails`() {
        val failingPort = FakeMpvPort(initException = RuntimeException("libmpv crash"))
        val engine = MpvCoreEngine(
            context = testContext,
            host = fakeHost,
            port = failingPort,
            mainHandler = directHandler,
        )

        assertFalse(engine.mpvInitialized)
        assertNotNull(engine.pendingInitError)
        assertEquals("libmpv crash", engine.pendingInitError?.message)

        // Setting listener flushes pendingInitError
        engine.setListener(fakeListener)
        assertEquals(1, fakeListener.errors.size)
        assertEquals("libmpv crash", fakeListener.errors.first().message)
        assertNull(engine.pendingInitError)
    }

    @Test
    fun `init success registers observers and configures options`() {
        val engine = createEngine()

        assertTrue(engine.mpvInitialized)
        assertNull(engine.pendingInitError)
        assertTrue(fakePort.isCreated)
        assertTrue(fakePort.isInitialized)
        assertEquals(1, fakePort.eventObservers.size)
        assertEquals(1, fakePort.logObservers.size)
    }

    // --- 2. Full load sequence incl. deferred-for-no-surface + pendingLoad flush ---

    @Test
    fun `load without surface is deferred until attachSurface`() {
        val engine = createEngine()
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)

        engine.load(media, resumeMs = 0L)

        // Deferred: no loadfile command issued yet
        assertNotNull(engine.pendingLoad)
        assertTrue(fakePort.recordedCommands.none { it.firstOrNull() == "loadfile" })

        // Attach surface flushes the load
        engine.attachSurface(surface)

        assertNull(engine.pendingLoad)
        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertNotNull("Expected loadfile command after attachSurface", loadCmd)
        assertEquals("http://localhost/video.mp4", loadCmd?.get(1))
    }

    @Test
    fun `play intent preserved during surface deferral`() {
        val engine = createEngine()
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)

        engine.load(media, resumeMs = 0L)
        // User pressed play while load was deferred
        engine.play()

        assertTrue(engine.playRequested)

        // Attaching surface flushes load AND resumes play
        engine.attachSurface(surface)

        // Verifies pause=false was sent to port
        assertEquals(false, fakePort.recordedProperties["pause"])
    }

    @Test
    fun `paused intent preserved during surface deferral`() {
        val engine = createEngine()
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)

        engine.load(media, resumeMs = 0L)
        engine.pause() // User paused

        assertFalse(engine.playRequested)

        engine.attachSurface(surface)

        // Should NOT call play
        assertFalse(engine.playRequested)
    }

    // --- 3. Play / Pause transitions & cachedIsPlaying ---

    @Test
    fun `play sends pause false without lying about cachedIsPlaying`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        engine.play()

        assertEquals(false, fakePort.recordedProperties["pause"])
        // Deliberately false until mpv property observer confirms real playback
        assertFalse(engine.isPlaying)

        // mpv reports pause=false
        fakePort.emitProperty("pause", false)
        assertTrue(engine.isPlaying)
        assertEquals(true, fakeListener.isPlaying)
    }

    @Test
    fun `pause immediately updates cachedIsPlaying and notifies listener`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        // Simulate playing
        fakePort.emitProperty("pause", false)
        assertTrue(engine.isPlaying)

        engine.pause()

        assertEquals(true, fakePort.recordedProperties["pause"])
        assertFalse(engine.isPlaying)
        assertEquals(false, fakeListener.isPlaying)
    }

    // --- 4. Fallback chain end-to-end ---

    @Test
    fun `decoder fallback chain steps HW to HW_PLUS to SW to hard error`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)
        fakeHost.mediaIndex = 0
        engine.attachSurface(surface)
        engine.load(media, resumeMs = 0L)
        fakePort.recordedProperties["path"] = "http://localhost/video.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertEquals(MpvCoreEngine.DecoderStage.HW, engine.currentDecoderStage)

        // Step 1: Mediacodec error triggers fallback to HW_PLUS
        fakePort.emitLog("mediacodec", 10, "codec error: initialization failed")
        assertEquals(MpvCoreEngine.DecoderStage.HW_PLUS, engine.currentDecoderStage)

        // Clear in-flight reload flag by simulating reload completion
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Step 2: Next error triggers fallback to SW
        fakePort.emitLog("mediacodec", 10, "mediacodec-copy error")
        assertEquals(MpvCoreEngine.DecoderStage.SW, engine.currentDecoderStage)

        // Clear in-flight reload flag
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Step 3: Next error at SW triggers hard error
        fakePort.emitLog("mediacodec", 10, "sw decoder error")
        assertEquals(1, fakeListener.errors.size)
        assertTrue(fakeListener.errors.first() is MpvPlaybackException)
    }

    @Test
    fun `duplicate decoder errors within fallback window are coalesced`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)
        fakeHost.mediaIndex = 0
        engine.attachSurface(surface)
        engine.load(media, resumeMs = 0L)
        fakePort.recordedProperties["path"] = "http://localhost/video.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Fire two identical error logs back-to-back while fallback reload is in-flight
        fakePort.emitLog("mediacodec", 10, "error 1")
        fakePort.emitLog("mediacodec", 10, "error 2")

        // Should only step down once (to HW_PLUS) because fallbackReloadPending coalesces duplicates
        assertEquals(MpvCoreEngine.DecoderStage.HW_PLUS, engine.currentDecoderStage)
    }

    @Test
    fun `deliberate stop drops in-flight fallback override preventing D-5 leak`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        val media = PlayableMedia(id = "1", uri = "http://localhost/video.mp4", title = "Test")
        fakeHost.queue.add(media)
        fakeHost.mediaIndex = 0
        engine.attachSurface(surface)
        engine.load(media, resumeMs = 0L)
        fakePort.recordedProperties["path"] = "http://localhost/video.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Trigger fallback stage (in-flight reload started)
        fakePort.emitLog("mediacodec", 10, "mediacodec error")
        assertTrue(engine.fallbackReloadPending)

        // Stop should drop in-flight fallback state
        engine.stop()

        assertNull(engine.fallbackHwdecStage)
        assertFalse(engine.fallbackReloadPending)
    }

    // --- 5. Media replacement preserving pause & skip navigation ---

    @Test
    fun `seekToNextMediaItem preserves paused state`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        val media2 = PlayableMedia(id = "2", uri = "http://localhost/2.mp4", title = "2")
        fakeHost.queue.addAll(listOf(media1, media2))
        fakeHost.mediaIndex = 0

        engine.load(fakeHost.queue, 0, 0L)

        // Paused state
        engine.pause()
        assertFalse(engine.isPlaying)

        // Move to next
        engine.seekToNextMediaItem()

        assertFalse(engine.playRequested)
    }

    @Test
    fun `seekToNextMediaItem advances index and loads next item when next exists`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media0 = PlayableMedia(id = "0", uri = "http://localhost/0.mp4", title = "0")
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        val media2 = PlayableMedia(id = "2", uri = "http://localhost/2.mp4", title = "2")
        fakeHost.queue.addAll(listOf(media0, media1, media2))
        fakeHost.mediaIndex = 0

        engine.load(fakeHost.queue, 0, 0L)

        // At index 0, hasNextMediaItem is true
        assertTrue(engine.hasNextMediaItem)
        engine.seekToNextMediaItem()

        // Verified next item was loaded (loadfile command with media1's uri)
        val loadCmds = fakePort.recordedCommands.filter { it.firstOrNull() == "loadfile" }
        assertEquals(2, loadCmds.size) // initial load + seekToNext load
        assertEquals("http://localhost/1.mp4", loadCmds.last()[1])
    }

    @Test
    fun `seekToNextMediaItem at last index stops at end and does not wrap or advance`() {
        val engine = createEngine()
        val media0 = PlayableMedia(id = "0", uri = "http://localhost/0.mp4", title = "0")
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.addAll(listOf(media0, media1))
        fakeHost.mediaIndex = 1 // at lastIndex

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 1, 0L)

        // At lastIndex, hasNextMediaItem is false
        assertFalse(engine.hasNextMediaItem)
        val loadCountBefore = fakePort.recordedCommands.count { it.firstOrNull() == "loadfile" }

        engine.seekToNextMediaItem()

        // No new load issued
        val loadCountAfter = fakePort.recordedCommands.count { it.firstOrNull() == "loadfile" }
        assertEquals(loadCountBefore, loadCountAfter)
    }

    @Test
    fun `seekToPreviousMediaItem decrements index and loads previous item`() {
        val engine = createEngine()
        val media0 = PlayableMedia(id = "0", uri = "http://localhost/0.mp4", title = "0")
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.addAll(listOf(media0, media1))
        fakeHost.mediaIndex = 1

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 1, 0L)

        assertTrue(engine.hasPreviousMediaItem)
        engine.seekToPreviousMediaItem()

        val loadCmds = fakePort.recordedCommands.filter { it.firstOrNull() == "loadfile" }
        assertEquals("http://localhost/0.mp4", loadCmds.last()[1])
    }

    @Test
    fun `seekToPreviousMediaItem at index 0 seeks to position zero without changing item`() {
        val engine = createEngine()
        val media0 = PlayableMedia(id = "0", uri = "http://localhost/0.mp4", title = "0")
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.addAll(listOf(media0, media1))
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 0, 0L)

        // Simulate playing at 15s into media 0
        fakePort.recordedProperties["path"] = "http://localhost/0.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        fakePort.emitProperty("time-pos", 15.0)
        assertEquals(15000L, engine.cachedPositionMs)

        assertFalse(engine.hasPreviousMediaItem)
        engine.seekToPreviousMediaItem()

        // Verified seek command issued with position 0.0
        val seekCmd = fakePort.recordedCommands.find { it.firstOrNull() == "seek" }
        assertNotNull(seekCmd)
        assertEquals("0.0", seekCmd?.get(1))
    }

    @Test
    fun `seekToNextMediaItem resumes playback if engine was playing`() {
        val engine = createEngine()
        val media0 = PlayableMedia(id = "0", uri = "http://localhost/0.mp4", title = "0")
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.addAll(listOf(media0, media1))
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 0, 0L)

        // Simulate active playback
        fakePort.emitProperty("pause", false)
        assertTrue(engine.isPlaying)

        engine.seekToNextMediaItem()

        // playRequested stays true, pause=false was sent to port
        assertTrue(engine.playRequested)
        assertEquals(false, fakePort.recordedProperties["pause"])
    }

    @Test
    fun `release cleans up observers, destroys port, and ignores subsequent calls`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        engine.release()

        assertTrue(engine.isReleased)
        assertTrue(fakePort.isDestroyed)
        assertEquals(0, fakePort.eventObservers.size)
        assertEquals(0, fakePort.logObservers.size)

        // Post-release calls must be no-ops
        engine.play()
        engine.pause()
        engine.seekTo(1000L)
        engine.setSpeed(1.5f)
        engine.stop()
        engine.release() // Double-release safety

        assertEquals(0, fakePort.recordedCommands.count { it.firstOrNull() == "seek" || it.firstOrNull() == "stop" })
    }

    @Test
    fun `getPlaybackMetrics returns tracked metrics through tracker`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.recordedProperties["path"] = "http://localhost/1.mp4"
        fakePort.recordedProperties["hwdec-current"] = "mediacodec"
        fakePort.recordedProperties["video-codec"] = "h264"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        fakePort.emitEvent(MpvPort.MPV_EVENT_VIDEO_RECONFIG)

        val metrics = engine.getPlaybackMetrics()
        assertNotNull(metrics.lastTimeToReadyMs)
        assertNotNull(metrics.lastTimeToFirstFrameMs)
        assertEquals(0, metrics.decoderFallbackCount)
        assertEquals(0, metrics.hardErrorCount)
    }

    @Test
    fun `log observer message after destroy does not crash or dispatch (D-4)`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        val logObserver = fakePort.logObservers.firstOrNull()
        assertNotNull(logObserver)

        engine.release()

        // If a lingering log arrives after release
        logObserver?.logMessage("mediacodec", 10, "error after release")

        // No fallback or errors triggered
        assertEquals(0, fakeListener.errors.size)
    }

    // --- 8. pendingSeekMs apply ---

    @Test
    fun `seekTo before FILE_LOADED parks seek and applies it on FILE_LOADED`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        // Scrub during prepare
        engine.seekTo(45000L)

        assertEquals(45000L, engine.pendingSeekMs)
        // Command not sent to mpv yet
        assertTrue(fakePort.recordedCommands.none { it.firstOrNull() == "seek" })

        // FILE_LOADED arrives
        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitProperty("duration", 120.0)
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Pending seek applied
        assertNull(engine.pendingSeekMs)
        val seekCmd = fakePort.recordedCommands.find { it.firstOrNull() == "seek" }
        assertNotNull("Expected seek command on FILE_LOADED", seekCmd)
        assertEquals("45.0", seekCmd?.get(1))
        // Default mpv.conf uses Constant Seeking (hr-seek=no -> keyframe seeks)
        assertEquals("absolute+keyframes", seekCmd?.get(2))
    }

    // --- 9. voIsNull restore ---

    @Test
    fun `voIsNull restored to gpu on attachSurface`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        // Detach surface sets vo=null and voIsNull=true
        engine.detachSurface()
        assertTrue(engine.voIsNull)
        assertEquals("null", fakePort.recordedProperties["vo"])

        // Reattach restores vo=gpu
        engine.attachSurface(surface)
        assertFalse(engine.voIsNull)
        assertEquals("gpu", fakePort.recordedProperties["vo"])
    }

    @Test
    fun `voIsNull restored to gpu on surfaceChanged`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        engine.detachSurface()
        assertTrue(engine.voIsNull)

        // Re-attach surface but simulate voIsNull remaining true
        engine.attachSurface(surface)
        engine.voIsNull = true

        engine.onSurfaceChanged(1920, 1080)
        assertFalse(engine.voIsNull)
        assertEquals("gpu", fakePort.recordedProperties["vo"])
    }

    // --- 10. Phase 1 defect verification ---

    @Test
    fun `attachSurface does not reload when load is already in flight (D-6)`() {
        val engine = createEngine()
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.attachSurface(surface)
        engine.load(media, 0L)

        assertTrue(engine.loadIssued)
        val loadCountBefore = fakePort.recordedCommands.count { it.firstOrNull() == "loadfile" }

        // Second attachSurface while load is still in flight (e.g. rapid configuration change)
        engine.attachSurface(surface)

        val loadCountAfter = fakePort.recordedCommands.count { it.firstOrNull() == "loadfile" }
        assertEquals("Should not issue duplicate loadfile while in flight", loadCountBefore, loadCountAfter)
    }

    @Test
    fun `load generation increments and stale events are ignored (D-7)`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media1 = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        val media2 = PlayableMedia(id = "2", uri = "http://localhost/2.mp4", title = "2")
        fakeHost.queue.addAll(listOf(media1, media2))

        engine.load(media1, 0L)
        val gen1 = engine.currentLoadGeneration

        engine.load(media2, 0L)
        val gen2 = engine.currentLoadGeneration

        assertTrue(gen2 > gen1)
    }

    @Test
    fun `decoder stage published on transition and video reconfig (D-9)`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.recordedProperties["path"] = "http://localhost/1.mp4"
        fakePort.recordedProperties["hwdec-current"] = "mediacodec"
        fakePort.recordedProperties["video-codec"] = "h264"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Video reconfig triggers first frame rendered and publishes decoder
        fakePort.emitEvent(MpvPort.MPV_EVENT_VIDEO_RECONFIG)

        assertTrue(engine.firstFrameRecorded)
        assertNotNull(fakeListener.videoDecoderInitialized)
        assertTrue(fakeListener.videoDecoderInitialized?.contains("mediacodec") == true)
    }

    @Test
    fun `pre-load and blank hwdec property updates do not emit fake software decoder`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        engine.attachSurface(surface)

        // Initial property observation before any file is loaded
        fakePort.emitProperty("hwdec-current", "")
        fakePort.emitProperty("video-codec", "")
        assertNull(fakeListener.videoDecoderInitialized)

        val media = PlayableMedia(id = "1", uri = "http://localhost/1.mp4", title = "1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        // Pre-FILE_LOADED property update with blank hwdec must not emit "software"
        fakePort.emitProperty("video-codec", "h264")
        fakePort.emitProperty("hwdec-current", "")
        assertNull(fakeListener.videoDecoderInitialized)

        // Audio-only / blank video-codec after FILE_LOADED must not emit "software"
        fakePort.recordedProperties["path"] = "http://localhost/1.mp4"
        fakePort.recordedProperties["video-codec"] = ""
        fakePort.recordedProperties["hwdec-current"] = "no"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        assertNull(fakeListener.videoDecoderInitialized)

        // Genuine SW video decoding (hwdec-current="no" + non-empty video-codec) DOES emit
        fakePort.recordedProperties["video-codec"] = "h264"
        fakePort.emitProperty("hwdec-current", "no")
        assertEquals("software (H.264)", fakeListener.videoDecoderInitialized)
    }

    // --- Path match tests (preserved) ---

    @Test
    fun `identical paths match`() {
        assertTrue(MpvCoreEngine.isPathMatch("/a/b.mp4", "/a/b.mp4"))
    }

    @Test
    fun `file scheme prefix is ignored on one side`() {
        assertTrue(MpvCoreEngine.isPathMatch("file:///a/b.mp4", "/a/b.mp4"))
    }

    @Test
    fun `file scheme prefix is ignored on both sides`() {
        assertTrue(MpvCoreEngine.isPathMatch("file:///a/b.mp4", "file:///a/b.mp4"))
    }

    @Test
    fun `different paths do not match`() {
        assertFalse(MpvCoreEngine.isPathMatch("/a/b.mp4", "/a/c.mp4"))
    }

    @Test
    fun `null path never matches`() {
        assertFalse(MpvCoreEngine.isPathMatch(null, "/a/b.mp4"))
        assertFalse(MpvCoreEngine.isPathMatch("/a/b.mp4", null))
        assertFalse(MpvCoreEngine.isPathMatch(null, null))
    }

    @Test
    fun `fd uri only matches itself`() {
        assertTrue(MpvCoreEngine.isPathMatch("fd://12", "fd://12"))
        assertFalse(MpvCoreEngine.isPathMatch("fd://12", "fd://13"))
    }

    @Test
    fun `loadSavedSubtitleSettings delegates to host loadSettings fresh on each call`() {
        val engine = createEngine()

        fakeHost.settings = AppSettings(subtitleSize = "Large")
        assertEquals("Large", engine.loadSavedSubtitleSettings().subtitleSize)

        fakeHost.settings = AppSettings(subtitleSize = "Small")
        assertEquals("Small", engine.loadSavedSubtitleSettings().subtitleSize)
    }

    @Test
    fun `background video skipNext loads immediately in audio-only mode and restores video on reattach`() {
        val engine = createEngine()
        val video1 = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "Video 1", isVideo = true)
        val video2 = PlayableMedia(id = "v2", uri = "http://localhost/v2.mp4", title = "Video 2", isVideo = true)
        fakeHost.queue.addAll(listOf(video1, video2))
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 0, 0L)
        fakePort.recordedProperties["path"] = video1.uri
        fakePort.recordedProperties["vid"] = "1"
        fakePort.recordedProperties["pause"] = false
        fakePort.recordedProperties["idle-active"] = false
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        fakePort.emitProperty("pause", false)
        assertTrue(engine.cachedIsPlaying)

        // Detach surface (entering MiniPlayer / background audio playback)
        engine.detachSurface()
        assertTrue(engine.voIsNull)
        assertEquals("null", fakePort.recordedProperties["vo"])
        assertEquals("no", fakePort.recordedProperties["vid"])

        // Skip to next video while surfaceless — must issue loadfile immediately, not defer
        fakePort.recordedCommands.clear()
        engine.seekToNextMediaItem()

        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertNotNull("Expected immediate background loadfile for next video", loadCmd)
        assertEquals(video2.uri, loadCmd?.get(1))
        assertNull("Background video load must not be parked in pendingLoad", engine.pendingLoad)
        assertEquals("null", fakePort.recordedProperties["vo"])
        assertEquals("no", fakePort.recordedProperties["vid"])
        assertEquals("no", fakePort.recordedProperties["force-window"])

        // Reattaching surface restores video track and GPU VO
        engine.attachSurface(surface)
        assertFalse(engine.voIsNull)
        assertEquals("gpu", fakePort.recordedProperties["vo"])
        assertEquals("auto", fakePort.recordedProperties["vid"])
    }

    @Test
    fun `play syncs cachedIsPlaying when file is already loaded and unpaused`() {
        val engine = createEngine()
        val video = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "Video 1", isVideo = true)
        fakeHost.queue.add(video)
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(video, 0L)
        fakePort.recordedProperties["path"] = video.uri
        fakePort.recordedProperties["idle-active"] = false
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        engine.pause()
        assertFalse(engine.cachedIsPlaying)

        // Simulate port updating pause=false without emitting a separate property event
        fakeListener.isPlaying = null
        engine.play()

        assertTrue(engine.cachedIsPlaying)
        assertEquals(true, fakeListener.isPlaying)
    }

    // --- 11. Issue #689: Video with no audio track after another video ---

    @Test
    fun `video load after stop and surface detach defers until attachSurface instead of loading vid no`() {
        val engine = createEngine()
        val video1 = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "Video 1", isVideo = true)
        val noAudioVideo = PlayableMedia(id = "v2", uri = "http://localhost/silent.mp4", title = "Silent", isVideo = true)
        fakeHost.queue.add(video1)
        fakeHost.mediaIndex = 0

        // Play first video normally
        engine.attachSurface(surface)
        engine.load(video1, 0L)
        fakePort.recordedProperties["path"] = video1.uri
        fakePort.recordedProperties["vid"] = "1"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        // Simulate PlayerActivity exit: prepareAsyncStop -> detachSurface -> executeAsyncStop
        val stopGen = engine.prepareAsyncStop()
        engine.detachSurface()
        engine.executeAsyncStop(stopGen)
        assertTrue(engine.voIsNull)
        assertEquals("no", fakePort.recordedProperties["vid"])

        // Now start a second video (e.g. H.264 with no audio track) before PlayerActivity attaches its surface
        fakeHost.queue.clear()
        fakeHost.queue.add(noAudioVideo)
        fakeHost.mediaIndex = 0
        fakePort.recordedCommands.clear()
        engine.load(noAudioVideo, 0L)
        engine.play()

        // Must defer to pendingLoad rather than issuing loadfile with vid=no
        assertNotNull("Expected new video after stop to defer until surface attaches", engine.pendingLoad)
        assertTrue(
            "Must not issue surfaceless loadfile with vid=no after a stopped session",
            fakePort.recordedCommands.none { it.firstOrNull() == "loadfile" },
        )

        // PlayerActivity attaches surface -> restores vid=auto and vo=gpu, then loads cleanly
        engine.attachSurface(surface)
        assertNull(engine.pendingLoad)
        assertEquals("auto", fakePort.recordedProperties["vid"])
        assertEquals("gpu", fakePort.recordedProperties["vo"])
        assertFalse(engine.voIsNull)
        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertNotNull("Expected loadfile after attachSurface", loadCmd)
        assertEquals(noAudioVideo.uri, loadCmd?.get(1))
        assertTrue(fakeListener.errors.isEmpty())
    }

    @Test
    fun `normal video load after audio-only video song defers until attachSurface`() {
        val engine = createEngine()
        val videoSong = PlayableMedia(
            id = "mv1",
            uri = "http://localhost/mv1.mp4",
            title = "Music Video",
            isVideo = true,
            playAsAudioOnly = true,
        )
        val normalVideo = PlayableMedia(id = "v2", uri = "http://localhost/silent.mp4", title = "Silent", isVideo = true)

        fakeHost.queue.add(videoSong)
        fakeHost.mediaIndex = 0
        engine.load(videoSong, 0L)
        assertTrue(engine.voIsNull)
        assertEquals("no", fakePort.recordedProperties["vid"])

        // Switch to a normal video before PlayerActivity attaches its surface
        fakeHost.queue.clear()
        fakeHost.queue.add(normalVideo)
        fakeHost.mediaIndex = 0
        fakePort.recordedCommands.clear()
        engine.load(normalVideo, 0L)

        assertNotNull("Expected normal video after audio-only video song to defer until surface attaches", engine.pendingLoad)
        assertTrue(fakePort.recordedCommands.none { it.firstOrNull() == "loadfile" })

        engine.attachSurface(surface)
        assertEquals("auto", fakePort.recordedProperties["vid"])
        assertEquals("gpu", fakePort.recordedProperties["vo"])
        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertEquals(normalVideo.uri, loadCmd?.get(1))
    }

    @Test
    fun `background surfaceless no-audio video defers to attachSurface instead of erroring`() {
        val engine = createEngine()
        val video1 = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "Video 1", isVideo = true)
        val noAudioVideo = PlayableMedia(id = "v2", uri = "http://localhost/silent.mp4", title = "Silent", isVideo = true)
        fakeHost.queue.addAll(listOf(video1, noAudioVideo))
        fakeHost.mediaIndex = 0

        // Play video 1 and enter active background playback (detach without stop)
        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 0, 0L)
        fakePort.recordedProperties["path"] = video1.uri
        fakePort.recordedProperties["vid"] = "1"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        engine.detachSurface()

        // Load silent video while background video is still active (e.g. MiniPlayer Next or Library tap)
        fakeHost.mediaIndex = 1
        fakePort.recordedCommands.clear()
        engine.load(fakeHost.queue, 1, 0L)
        engine.play()
        assertEquals("no", fakePort.recordedProperties["vid"])

        // libmpv rejects loadfile because vid=no and the file has no audio track
        fakePort.emitLog("cplayer", 10, "No video or audio streams selected.")
        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "error", error = -1L))

        // Must NOT surface a hard error; must defer for surface attach instead
        assertTrue("Expected no error for surfaceless no-audio video", fakeListener.errors.isEmpty())
        assertFalse(engine.loadFailedForCurrentItem)
        assertNotNull(engine.pendingLoad)

        // When PlayerActivity attaches surface, video loads cleanly with vid=auto
        fakePort.recordedCommands.clear()
        engine.attachSurface(surface)
        assertNull(engine.pendingLoad)
        assertEquals("auto", fakePort.recordedProperties["vid"])
        assertEquals("gpu", fakePort.recordedProperties["vo"])
        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertEquals(noAudioVideo.uri, loadCmd?.get(1))
    }

    @Test
    fun `background surfaceless no-audio video reloads immediately if surface attached before END_FILE`() {
        val engine = createEngine()
        val video1 = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "Video 1", isVideo = true)
        val noAudioVideo = PlayableMedia(id = "v2", uri = "http://localhost/silent.mp4", title = "Silent", isVideo = true)
        fakeHost.queue.addAll(listOf(video1, noAudioVideo))
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(fakeHost.queue, 0, 0L)
        fakePort.recordedProperties["path"] = video1.uri
        fakePort.recordedProperties["vid"] = "1"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        engine.detachSurface()

        // Start silent video while surfaceless, then PlayerActivity attaches surface before END_FILE arrives
        fakeHost.mediaIndex = 1
        engine.load(fakeHost.queue, 1, 0L)
        engine.play()
        engine.attachSurface(surface)

        fakePort.recordedCommands.clear()
        fakePort.emitLog("cplayer", 10, "No video or audio streams selected.")
        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "error", error = -1L))

        assertTrue(fakeListener.errors.isEmpty())
        assertEquals("auto", fakePort.recordedProperties["vid"])
        val loadCmd = fakePort.recordedCommands.find { it.firstOrNull() == "loadfile" }
        assertNotNull("Expected immediate reload once surface is attached", loadCmd)
        assertEquals(noAudioVideo.uri, loadCmd?.get(1))
    }

    @Test
    fun `surfaced video with genuinely no streams still reports playback error`() {
        val engine = createEngine()
        val emptyFile = PlayableMedia(id = "e1", uri = "http://localhost/empty.mp4", title = "Empty", isVideo = true)
        fakeHost.queue.add(emptyFile)
        fakeHost.mediaIndex = 0

        engine.attachSurface(surface)
        engine.load(emptyFile, 0L)
        fakePort.emitLog("cplayer", 10, "No video or audio streams selected.")
        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "error", error = -1L))

        assertEquals(1, fakeListener.errors.size)
        assertTrue(engine.loadFailedForCurrentItem)
    }
}
