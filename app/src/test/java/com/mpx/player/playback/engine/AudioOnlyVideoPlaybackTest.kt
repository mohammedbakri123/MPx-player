package com.mpx.player.playback.engine

import android.graphics.SurfaceTexture
import android.view.Surface
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.playback.PlayableMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests verifying audio-only playback of video songs (`PlayableMedia.playAsAudioOnly = true`)
 * in [MpvPlayerEngine] and [MpvSurfaceManager], while keeping normal video playback untouched.
 */
class AudioOnlyVideoPlaybackTest {

    private lateinit var testContext: TestContext
    private lateinit var fakePort: FakeMpvPort
    private lateinit var directHandler: DirectEngineHandler
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var surface: Surface

    @Before
    fun setUp() {
        testContext = TestContext()
        fakePort = FakeMpvPort()
        directHandler = DirectEngineHandler()
        settingsRepository = FakeSettingsRepository()
        surface = Surface(SurfaceTexture(0))
    }

    private fun createEngine(): MpvPlayerEngine = MpvPlayerEngine(
        context = testContext,
        settingsRepository = settingsRepository,
        port = fakePort,
        mainHandler = directHandler,
    )

    @Test
    fun `PlayableMedia playback mode helpers distinguish normal video, audio-only video, and audio`() {
        val normalVideo = PlayableMedia(id = "v1", title = "Movie", uri = "/v1.mp4", isVideo = true)
        val videoSong = PlayableMedia(id = "v2", title = "MV", uri = "/v2.mp4", isVideo = true, playAsAudioOnly = true)
        val audioSong = PlayableMedia(id = "a1", title = "Track", uri = "/a1.mp3", isVideo = false)

        assertTrue(normalVideo.isVideoPlayback)
        assertFalse(normalVideo.isAudioPlayback)

        assertFalse(videoSong.isVideoPlayback)
        assertTrue(videoSong.isAudioPlayback)
        assertTrue(videoSong.isVideo)

        assertFalse(audioSong.isVideoPlayback)
        assertTrue(audioSong.isAudioPlayback)
    }

    @Test
    fun `loading a video item with playAsAudioOnly true without a surface loads immediately with vid no`() {
        val engine = createEngine()
        val videoSong = PlayableMedia(
            id = "song_mv_1",
            title = "Concert Song",
            uri = "http://localhost/MusicVideos/song1.mp4",
            isVideo = true,
            playAsAudioOnly = true,
        )

        engine.load(listOf(videoSong), startIndex = 0, resumeMs = 0L)

        assertEquals("no", fakePort.recordedProperties["vid"])
        assertEquals("null", fakePort.recordedProperties["vo"])
        assertEquals("no", fakePort.recordedProperties["force-window"])
        assertTrue(
            "Audio-only video song must issue loadfile without waiting for a video surface",
            fakePort.recordedCommands.any { it.firstOrNull() == "loadfile" && it.getOrNull(1) == videoSong.uri },
        )
    }

    @Test
    fun `loading a video item with playAsAudioOnly true while a surface is attached still sets vid no`() {
        val engine = createEngine()
        engine.attachSurface(surface)
        fakePort.recordedProperties.clear()
        fakePort.recordedCommands.clear()

        val videoSong = PlayableMedia(
            id = "song_mv_2",
            title = "Live Session",
            uri = "http://localhost/MusicVideos/song2.mp4",
            isVideo = true,
            playAsAudioOnly = true,
        )

        engine.load(listOf(videoSong), startIndex = 0, resumeMs = 0L)

        assertEquals("no", fakePort.recordedProperties["vid"])
        assertTrue(
            fakePort.recordedCommands.any { it.firstOrNull() == "loadfile" && it.getOrNull(1) == videoSong.uri },
        )
    }

    @Test
    fun `normal video load after an audio-only video restores vid auto`() {
        val engine = createEngine()
        engine.attachSurface(surface)

        val videoSong = PlayableMedia(
            id = "song_mv_3",
            title = "Music Video",
            uri = "http://localhost/MusicVideos/song3.mp4",
            isVideo = true,
            playAsAudioOnly = true,
        )
        engine.load(listOf(videoSong), startIndex = 0, resumeMs = 0L)
        assertEquals("no", fakePort.recordedProperties["vid"])

        val normalVideo = PlayableMedia(
            id = "movie_1",
            title = "Regular Movie",
            uri = "http://localhost/Movies/movie.mp4",
            isVideo = true,
            playAsAudioOnly = false,
        )
        engine.load(listOf(normalVideo), startIndex = 0, resumeMs = 0L)

        assertEquals("auto", fakePort.recordedProperties["vid"])
        assertTrue(
            fakePort.recordedCommands.any { it.firstOrNull() == "loadfile" && it.getOrNull(1) == normalVideo.uri },
        )
    }

    @Test
    fun `normal video without surface still defers load until surface attaches`() {
        val engine = createEngine()
        val normalVideo = PlayableMedia(
            id = "movie_deferred",
            title = "Deferred Video",
            uri = "http://localhost/Movies/deferred.mp4",
            isVideo = true,
            playAsAudioOnly = false,
        )

        engine.load(listOf(normalVideo), startIndex = 0, resumeMs = 0L)
        assertFalse(
            "Normal video without surface must wait for surface attachment",
            fakePort.recordedCommands.any { it.firstOrNull() == "loadfile" },
        )

        engine.attachSurface(surface)
        assertTrue(
            fakePort.recordedCommands.any { it.firstOrNull() == "loadfile" && it.getOrNull(1) == normalVideo.uri },
        )
    }

    @Test
    fun `audio visualizer filter remains enabled for audio-only video songs`() {
        val engine = createEngine()
        val videoSong = PlayableMedia(
            id = "song_mv_vis",
            title = "Visualizer Song",
            uri = "http://localhost/MusicVideos/vis.mp4",
            isVideo = true,
            playAsAudioOnly = true,
        )

        engine.setAudioVisualizerEnabled(true)
        engine.load(listOf(videoSong), startIndex = 0, resumeMs = 0L)

        val afValue = fakePort.recordedProperties["af"] as? String ?: ""
        assertTrue(
            "Expected @mpxvis lavfi spectrum filter in af='$afValue'",
            afValue.contains("@mpxvis"),
        )
        assertEquals("no", fakePort.recordedProperties["vid"])
    }
}
