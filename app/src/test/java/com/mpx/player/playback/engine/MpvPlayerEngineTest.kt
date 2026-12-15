package com.mpx.player.playback.engine

import android.graphics.SurfaceTexture
import android.view.Surface
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.playback.PlayableMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [MpvPlayerEngine] subtitle setting re-application on
 * subtitle track selection and file-loaded events.
 */
class MpvPlayerEngineTest {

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

    private fun populateEmbeddedSubtitleTrack() {
        fakePort.recordedProperties["track-list/count"] = 1
        fakePort.recordedProperties["track-list/0/type"] = "sub"
        fakePort.recordedProperties["track-list/0/id"] = 1
        fakePort.recordedProperties["track-list/0/title"] = "ASS Signs"
        fakePort.recordedProperties["track-list/0/lang"] = "eng"
        fakePort.recordedProperties["track-list/0/external"] = false
        fakePort.recordedProperties["track-list/0/default"] = true
        fakePort.recordedProperties["track-list/0/selected"] = false
    }

    @Test
    fun `selectSubtitleTrack reapplies pushed subtitle settings before setting sid`() {
        val engine = createEngine()
        engine.applySubtitleSettings(
            AppSettings(
                subtitleSize = "Large",
                subtitleBackgroundColor = "SemiBlack",
            ),
        )
        populateEmbeddedSubtitleTrack()
        fakePort.propertyHistory.clear()

        engine.selectSubtitleTrack(0, 1)

        val assOverrideIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-ass-override" }
        val fontSizeIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-font-size" }
        val borderStyleIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-border-style" }
        val sidIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sid" }

        assertTrue(assOverrideIndex >= 0)
        assertTrue(fontSizeIndex >= 0)
        assertTrue(borderStyleIndex >= 0)
        assertTrue(sidIndex > assOverrideIndex)
        assertTrue(sidIndex > fontSizeIndex)
        assertTrue(sidIndex > borderStyleIndex)
        assertEquals("force", fakePort.recordedProperties["sub-ass-override"])
        assertEquals("70", fakePort.recordedProperties["sub-font-size"])
        assertEquals("background-box", fakePort.recordedProperties["sub-border-style"])
        assertEquals("1", fakePort.recordedProperties["sid"])
    }

    @Test
    fun `selectSubtitleTrack falls back to saved settings when settings have not been pushed`() {
        settingsRepository.settings = AppSettings(
            subtitleSize = "Small",
            subtitleTypeface = "Mono",
        )
        val engine = createEngine()
        populateEmbeddedSubtitleTrack()
        fakePort.propertyHistory.clear()

        engine.selectSubtitleTrack(0, 1)

        val assOverrideIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-ass-override" }
        val fontIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-font" }
        val sidIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sid" }

        assertTrue(assOverrideIndex >= 0)
        assertTrue(fontIndex >= 0)
        assertTrue(sidIndex > assOverrideIndex)
        assertTrue(sidIndex > fontIndex)
        assertEquals("40", fakePort.recordedProperties["sub-font-size"])
        assertEquals("monospace", fakePort.recordedProperties["sub-font"])
        assertEquals("force", fakePort.recordedProperties["sub-ass-override"])
        assertEquals("1", fakePort.recordedProperties["sid"])
    }

    @Test
    fun `selectSubtitleTrack with null turns subtitles off without reapplying subtitle settings`() {
        val engine = createEngine()
        engine.applySubtitleSettings(AppSettings(subtitleSize = "Large"))
        fakePort.propertyHistory.clear()

        engine.selectSubtitleTrack(null, null)

        assertEquals(listOf("sid" to "no"), fakePort.propertyHistory)
    }

    @Test
    fun `selectTrack with SUBTITLE type reapplies subtitle settings before setting sid`() {
        val engine = createEngine()
        engine.applySubtitleSettings(AppSettings(subtitleSize = "Large"))
        populateEmbeddedSubtitleTrack()
        fakePort.propertyHistory.clear()

        engine.selectTrack(TrackType.SUBTITLE, "0:1")

        val assOverrideIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-ass-override" }
        val sidIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sid" }
        assertTrue(assOverrideIndex >= 0)
        assertTrue(sidIndex > assOverrideIndex)
        assertEquals("70", fakePort.recordedProperties["sub-font-size"])
        assertEquals("1", fakePort.recordedProperties["sid"])
    }

    @Test
    fun `selectSecondarySubtitleTrack reapplies subtitle settings before setting secondary-sid`() {
        val engine = createEngine()
        engine.applySubtitleSettings(AppSettings(subtitleSize = "Large"))
        populateEmbeddedSubtitleTrack()
        fakePort.propertyHistory.clear()

        engine.selectSecondarySubtitleTrack(0, 1)

        val assOverrideIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-ass-override" }
        val secondarySidIndex = fakePort.propertyHistory.indexOfFirst { it.first == "secondary-sid" }
        assertTrue(assOverrideIndex >= 0)
        assertTrue(secondarySidIndex > assOverrideIndex)
        assertEquals("70", fakePort.recordedProperties["sub-font-size"])
        assertEquals("1", fakePort.recordedProperties["secondary-sid"])
    }

    @Test
    fun `FILE_LOADED event reapplies pushed subtitle settings before auto-selecting embedded subtitle`() {
        val engine = createEngine()
        val media = PlayableMedia(id = "m1", uri = "http://localhost/video.mkv", title = "Video")
        engine.setQueueSource(queue = { listOf(media) }, currentIndex = { 0 })
        engine.attachSurface(surface)
        engine.load(media, 0L)

        engine.applySubtitleSettings(
            AppSettings(
                subtitleSize = "Large",
                subtitleTextColor = "Cyan",
            ),
        )
        populateEmbeddedSubtitleTrack()
        fakePort.recordedProperties["path"] = media.uri
        fakePort.propertyHistory.clear()

        fakePort.emitEvent(MpvPort.MPV_EVENT_FILE_LOADED)

        val assOverrideIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-ass-override" }
        val colorIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sub-color" }
        val sidIndex = fakePort.propertyHistory.indexOfFirst { it.first == "sid" }

        assertTrue(assOverrideIndex >= 0)
        assertTrue(colorIndex >= 0)
        assertTrue(sidIndex > assOverrideIndex)
        assertTrue(sidIndex > colorIndex)
        assertEquals("force", fakePort.recordedProperties["sub-ass-override"])
        assertEquals("70", fakePort.recordedProperties["sub-font-size"])
        assertEquals("#FF00FFFF", fakePort.recordedProperties["sub-color"])
        assertEquals("1", fakePort.recordedProperties["sid"])
    }
}
