package com.mpx.player.playback.engine

import android.graphics.SurfaceTexture
import android.view.Surface
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.DecoderMode
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.playback.PlayableMedia
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests [MpvCoreEngine] event ordering ([MpvEventDispatcher]) and property update handling
 * (time-pos, duration, demuxer-cache-time, dwidth/dheight, video-out-params, speed, idle/pause).
 */
class MpvCoreEngineEventsAndPropertiesTest {

    private lateinit var testContext: TestContext
    private lateinit var fakePort: FakeMpvPort
    private lateinit var directHandler: DirectEngineHandler
    private lateinit var fakeHost: TestHost
    private lateinit var fakeListener: TestListener
    private lateinit var surface: Surface

    private class TestHost : MpvCoreEngine.Host {
        var queue = mutableListOf<PlayableMedia>()
        var mediaIndex = 0
        val fileLoadedEvents = mutableListOf<Unit>()
        var settings: AppSettings = AppSettings()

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

        override fun applyHwdecForMode(mode: DecoderMode) {}
        override fun applyPostInitSettings(core: MpvCoreEngine) {}
        override fun onLoadStarted() {}
        override fun onLoadTargetResolved(mediaId: String) {}
        override fun onTrackListChanged() {}
        override fun onFileLoaded() {
            fileLoadedEvents.add(Unit)
        }

        override fun getCurrentQueue(): List<PlayableMedia> = queue
        override fun getCurrentMediaIndex(): Int = mediaIndex
        override fun loadSettings(): AppSettings = settings
    }

    private class TestListener : PlayerEngine.Listener {
        var playbackState: Int? = null
        var isPlaying: Boolean? = null
        val errors = mutableListOf<Exception>()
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
        speedExecutor: java.util.concurrent.Executor? = null,
    ): MpvCoreEngine {
        val engine = MpvCoreEngine(
            context = testContext,
            initialDecoderMode = initialDecoderMode,
            host = fakeHost,
            port = port,
            mainHandler = directHandler,
            speedExecutor = speedExecutor,
        )
        engine.setListener(fakeListener)
        return engine
    }

    @Test
    fun `stale FILE_LOADED dropped when path does not match active item`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)

        engine.load(media, 0L)

        fakePort.recordedProperties["path"] = "http://localhost/old_item.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertFalse(engine.fileLoadedForCurrentItem)
        assertEquals(0, fakeHost.fileLoadedEvents.size)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertTrue(engine.fileLoadedForCurrentItem)
        assertEquals(1, fakeHost.fileLoadedEvents.size)
    }

    @Test
    fun `benign END_FILE with reason stop is dropped without error`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "stop", error = 0L))

        assertEquals(0, fakeListener.errors.size)
    }

    @Test
    fun `premature END_FILE triggers decoder fallback`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        fakePort.emitProperty("duration", 100.0)
        fakePort.emitProperty("time-pos", 10.0)
        fakePort.recordedProperties["eof-reached"] = false

        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "error", error = -1L))

        assertEquals(MpvCoreEngine.DecoderStage.HW_PLUS, engine.currentDecoderStage)
    }

    @Test
    fun `SHUTDOWN event surfaces as playback error`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        fakePort.emitEvent(MpvPort.MPV_EVENT_SHUTDOWN)

        assertEquals(1, fakeListener.errors.size)
        assertTrue(fakeListener.errors.first().message?.contains("MPV player shut down unexpectedly") == true)
    }

    @Test
    fun `END_FILE with fatal error before FILE_LOADED reports startup error`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "error", error = -1L))

        assertEquals(1, fakeListener.errors.size)
        assertTrue(fakeListener.errors.first().message?.contains("MPV could not play this file") == true)
        assertFalse(engine.fileLoadedForCurrentItem)
    }

    @Test
    fun `stale FILE_LOADED arriving after deliberate stop is dropped`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        engine.stop()
        assertNull(engine.activeMediaUri)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertFalse(engine.fileLoadedForCurrentItem)
        assertEquals(0, fakeHost.fileLoadedEvents.size)
        assertNull(fakeListener.playbackState)
    }

    @Test
    fun `rapid consecutive loads with out of order FILE_LOADED drops stale completion`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media1 = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        val media2 = PlayableMedia(id = "item2", uri = "http://localhost/item2.mp4", title = "Item 2")
        fakeHost.queue.addAll(listOf(media1, media2))

        engine.load(media1, 0L)
        val gen1 = engine.currentLoadGeneration
        engine.load(media2, 0L)
        val gen2 = engine.currentLoadGeneration
        assertTrue(gen2 > gen1)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertFalse(engine.fileLoadedForCurrentItem)
        assertEquals(0, fakeHost.fileLoadedEvents.size)

        fakePort.recordedProperties["path"] = "http://localhost/item2.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertTrue(engine.fileLoadedForCurrentItem)
        assertEquals(1, fakeHost.fileLoadedEvents.size)
        assertEquals(PlayerEngine.STATE_READY, fakeListener.playbackState)
    }

    @Test
    fun `out of order property updates before FILE_LOADED do not prematurely ready engine`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.emitProperty("time-pos", 12.0)
        fakePort.emitProperty("duration", 180.0)

        assertEquals(12000L, engine.cachedPositionMs)
        assertEquals(180000L, engine.cachedDurationMs)
        assertFalse(engine.fileLoadedForCurrentItem)
        assertNull(fakeListener.playbackState)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertTrue(engine.fileLoadedForCurrentItem)
        assertEquals(PlayerEngine.STATE_READY, fakeListener.playbackState)
    }

    @Test
    fun `idle-active and pause interleavings reflect playing state accurately`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        fakePort.emitProperty("pause", false)
        fakePort.emitProperty("idle-active", false)
        assertTrue(engine.isPlaying)
        assertEquals(true, fakeListener.isPlaying)

        fakePort.emitProperty("idle-active", true)
        assertFalse(engine.isPlaying)
        assertEquals(false, fakeListener.isPlaying)

        fakePort.emitProperty("idle-active", false)
        assertTrue(engine.isPlaying)
        assertEquals(true, fakeListener.isPlaying)

        fakePort.emitProperty("pause", true)
        assertFalse(engine.isPlaying)
        assertEquals(false, fakeListener.isPlaying)
    }

    @Test
    fun `END_FILE with eof-reached true is normal completion without fallback`() {
        val engine = createEngine(initialDecoderMode = DecoderMode.HW)
        engine.attachSurface(surface)
        val media = PlayableMedia(id = "item1", uri = "http://localhost/item1.mp4", title = "Item 1")
        fakeHost.queue.add(media)
        engine.load(media, 0L)

        fakePort.recordedProperties["path"] = "http://localhost/item1.mp4"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        fakePort.emitProperty("duration", 100.0)
        fakePort.emitProperty("time-pos", 100.0)
        fakePort.recordedProperties["eof-reached"] = true

        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "eof", error = 0L))

        assertEquals(MpvCoreEngine.DecoderStage.HW, engine.currentDecoderStage)
        assertEquals(0, fakeListener.errors.size)
    }

    @Test
    fun `vo property null event restores vo=gpu immediately when surface is attached`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        fakePort.emitProperty("vo", "null")

        assertFalse(engine.voIsNull)
        assertEquals("gpu", fakePort.recordedProperties["vo"])
    }

    @Test
    fun `demuxer-cache-time property update caches buffered position in milliseconds`() {
        val engine = createEngine()
        assertEquals(0L, engine.bufferedPosition)

        fakePort.emitProperty("demuxer-cache-time", 15.25)
        assertEquals(15250L, engine.bufferedPosition)

        fakePort.emitProperty("demuxer-cache-time", -5.0)
        assertEquals(0L, engine.bufferedPosition)
    }

    @Test
    fun `dwidth and dheight property updates notify video size listener and cache dimensions`() {
        val engine = createEngine()
        assertEquals(0, engine.videoWidth)
        assertEquals(0, engine.videoHeight)

        fakePort.emitProperty("dwidth", 1920)
        fakePort.emitProperty("dheight", 1080)

        assertEquals(1920, engine.videoWidth)
        assertEquals(1080, engine.videoHeight)
        assertEquals(1920, fakeListener.videoWidth)
        assertEquals(1080, fakeListener.videoHeight)
    }

    @Test
    fun `dwidth and dheight coerce negative dimensions to zero`() {
        val engine = createEngine()

        fakePort.emitProperty("dwidth", -100)
        fakePort.emitProperty("dheight", -200)

        assertEquals(0, engine.videoWidth)
        assertEquals(0, engine.videoHeight)
    }

    @Test
    fun `dwidth and dheight do not re-notify listener when dimensions are unchanged`() {
        val engine = createEngine()

        fakePort.emitProperty("dwidth", 1280)
        fakePort.emitProperty("dheight", 720)
        assertEquals(1280, fakeListener.videoWidth)
        assertEquals(720, fakeListener.videoHeight)

        fakeListener.videoWidth = null
        fakeListener.videoHeight = null

        fakePort.emitProperty("dwidth", 1280)
        fakePort.emitProperty("dheight", 720)

        assertNull(fakeListener.videoWidth)
        assertNull(fakeListener.videoHeight)
    }

    @Test
    fun `videoWidth and videoHeight return zero after engine is released`() {
        val engine = createEngine()
        fakePort.recordedProperties["dwidth"] = 1920
        fakePort.recordedProperties["dheight"] = 1080

        assertEquals(1920, engine.videoWidth)
        assertEquals(1080, engine.videoHeight)

        engine.release()

        assertEquals(0, engine.videoWidth)
        assertEquals(0, engine.videoHeight)
    }

    @Test
    fun `setSpeed writes speed property to port updates cached speed and notifies listener`() {
        val engine = createEngine()

        engine.setSpeed(1.5f)

        assertEquals(1.5, (fakePort.recordedProperties["speed"] as Number).toDouble(), 0.001)
        assertEquals(1.5f, engine.cachedSpeed)
        assertEquals(1.5f, fakeListener.speed)
    }

    @Test
    fun `speed property event from port updates cached speed and notifies listener`() {
        val engine = createEngine()

        fakePort.emitProperty("speed", 0.75)

        assertEquals(0.75f, engine.cachedSpeed)
        assertEquals(0.75f, fakeListener.speed)
    }

    @Test
    fun `speed property event does not re-notify listener when speed is unchanged`() {
        val engine = createEngine()

        fakePort.emitProperty("speed", 1.25)
        assertEquals(1.25f, fakeListener.speed)

        fakeListener.speed = null
        fakePort.emitProperty("speed", 1.25)

        assertNull(fakeListener.speed)
    }

    @Test
    fun `setSpeed is ignored after engine is released`() {
        val engine = createEngine()
        engine.setSpeed(1.2f)
        assertEquals(1.2, (fakePort.recordedProperties["speed"] as Number).toDouble(), 0.001)

        engine.release()
        engine.setSpeed(2.0f)

        assertEquals(1.2, (fakePort.recordedProperties["speed"] as Number).toDouble(), 0.001)
    }

    @Test
    fun `setSpeed dispatches asynchronously and coalesces rapid updates to latest value`() {
        val queued = mutableListOf<Runnable>()
        val engine = createEngine(speedExecutor = java.util.concurrent.Executor { queued.add(it) })

        engine.setSpeed(2.0f)
        engine.setSpeed(2.5f)
        engine.setSpeed(3.0f)

        assertEquals(3.0f, engine.cachedSpeed)
        assertEquals(3.0f, fakeListener.speed)
        assertNull(fakePort.recordedProperties["speed"])
        assertEquals(1, queued.size)

        queued.removeAt(0).run()
        assertEquals(3.0, (fakePort.recordedProperties["speed"] as Number).toDouble(), 0.001)
    }

    @Test
    fun `videoWidth and videoHeight prefer rotation-adjusted video-out-params over raw dwidth`() {
        val engine = createEngine()
        fakePort.recordedProperties["dwidth"] = 1920
        fakePort.recordedProperties["dheight"] = 1080
        fakePort.recordedProperties["video-out-params/dw"] = 1080
        fakePort.recordedProperties["video-out-params/dh"] = 1920

        assertEquals(1080, engine.videoWidth)
        assertEquals(1920, engine.videoHeight)
    }

    @Test
    fun `FILE_LOADED re-notifies video dimensions for same-resolution next video`() {
        val engine = createEngine()
        val v1 = PlayableMedia(id = "v1", uri = "http://localhost/v1.mp4", title = "V1", isVideo = true)
        val v2 = PlayableMedia(id = "v2", uri = "http://localhost/v2.mp4", title = "V2", isVideo = true)
        fakeHost.queue.addAll(listOf(v1, v2))
        fakeHost.mediaIndex = 0
        engine.attachSurface(surface)

        fakePort.recordedProperties["dwidth"] = 1920
        fakePort.recordedProperties["dheight"] = 1080
        engine.load(fakeHost.queue, 0, 0L)
        fakePort.recordedProperties["path"] = v1.uri
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)
        assertEquals(1920, fakeListener.videoWidth)
        assertEquals(1080, fakeListener.videoHeight)

        fakeListener.videoWidth = 0
        fakeListener.videoHeight = 0
        fakeHost.mediaIndex = 1
        engine.load(fakeHost.queue, 1, 0L)
        fakePort.recordedProperties["path"] = v2.uri
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertEquals(1920, fakeListener.videoWidth)
        assertEquals(1080, fakeListener.videoHeight)
    }

    @Test
    fun `playlist item uses loadlist and accepts FILE_LOADED for expanded entry path`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val playlist = PlayableMedia(
            id = "pl1",
            uri = "http://localhost/radio.m3u",
            title = "radio.m3u",
            isPlaylist = true,
        )
        fakeHost.queue.add(playlist)

        engine.load(playlist, 0L)

        val loadlistCmd = fakePort.recordedCommands.firstOrNull { it.firstOrNull() == "loadlist" }
        assertNotNull("Expected loadlist command for playlist item", loadlistCmd)
        assertEquals(listOf("loadlist", "http://localhost/radio.m3u", "replace"), loadlistCmd)

        fakePort.recordedProperties["path"] = "http://stream.radio.example/ch1.mp3"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertTrue(engine.fileLoadedForCurrentItem)
        assertEquals(PlayerEngine.STATE_READY, fakeListener.playbackState)
        assertEquals(1, fakeHost.fileLoadedEvents.size)
    }

    @Test
    fun `END_FILE redirect allows subsequent FILE_LOADED with redirected entry path`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(
            id = "pl2",
            uri = "http://localhost/channels.m3u8",
            title = "channels.m3u8",
        )
        fakeHost.queue.add(media)

        engine.load(media, 0L)
        fakePort.emitEvent(MpvPort.MPV_EVENT_END_FILE, MpvPort.EndFile(reason = "redirect", error = 0L))

        assertTrue(fakeListener.errors.isEmpty())

        fakePort.recordedProperties["path"] = "http://stream.radio.example/ch2.aac"
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertTrue(engine.fileLoadedForCurrentItem)
        assertEquals(PlayerEngine.STATE_READY, fakeListener.playbackState)
        assertEquals(1, fakeHost.fileLoadedEvents.size)
    }

    @Test
    fun `stream item with custom HTTP headers applies user-agent and referrer on load`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val media = PlayableMedia(
            id = "stream_hdr",
            uri = "https://cdn.example.com/live.m3u8",
            title = "Channel 1",
            httpUserAgent = "CustomAgent/1.0",
            httpReferrer = "https://origin.example.com/",
        )
        fakeHost.queue.add(media)

        engine.load(media, 0L)

        assertEquals("CustomAgent/1.0", fakePort.recordedProperties["user-agent"])
        assertEquals("https://origin.example.com/", fakePort.recordedProperties["referrer"])
    }

    @Test
    fun `VISIONOS googlevideo stream applies visionOS user-agent and clears referrer`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val visionOsVideo = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=999&c=VISIONOS&itag=137"
        val visionOsAudio = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=999&c=VISIONOS&itag=140"
        val media = PlayableMedia(
            id = "yt_visionos",
            uri = visionOsVideo,
            title = "YouTube Video",
            audioUri = visionOsAudio,
        )
        fakeHost.queue.add(media)

        engine.load(media, 0L)

        assertEquals(
            YoutubeParsingHelper.getVisionOsUserAgent(null),
            fakePort.recordedProperties["user-agent"],
        )
        assertEquals("", fakePort.recordedProperties["referrer"])

        fakePort.recordedProperties["path"] = visionOsVideo
        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        assertEquals(PlayerEngine.STATE_READY, fakeListener.playbackState)
        val audioAdd = fakePort.recordedCommands.firstOrNull { it.firstOrNull() == "audio-add" }
        assertEquals(listOf("audio-add", visionOsAudio, "select"), audioAdd)
    }

    @Test
    fun `WEB googlevideo stream applies desktop user-agent and youtube referrer`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        val webVideo = "https://rr2---sn-test.googlevideo.com/videoplayback?expire=999&c=WEB&itag=18"
        val media = PlayableMedia(
            id = "yt_web",
            uri = webVideo,
            title = "YouTube Web Video",
        )
        fakeHost.queue.add(media)

        engine.load(media, 0L)

        assertEquals(YouTubeStreamExtractor.USER_AGENT, fakePort.recordedProperties["user-agent"])
        assertEquals("https://www.youtube.com/", fakePort.recordedProperties["referrer"])
    }
}
