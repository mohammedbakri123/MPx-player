package com.mpx.player.ui.screens.player.components

import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.PlayerPillStyle
import com.mpx.player.domain.settings.parsePlayerPillStyle
import com.mpx.player.ui.screens.player.components.playbacksheet.SubtitleSettingsSubPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPillSurfaceTest {

    @Test
    fun `shouldUseTextureVideoSurface selects TextureView only for FROSTED`() {
        assertTrue(shouldUseTextureVideoSurface(PlayerPillStyle.FROSTED))
        assertFalse(shouldUseTextureVideoSurface(PlayerPillStyle.FROSTED, allowLiveBlur = false))
        assertFalse(shouldUseTextureVideoSurface(PlayerPillStyle.MINIMAL))
        assertFalse(shouldUseTextureVideoSurface(PlayerPillStyle.SOLID))
    }

    @Test
    fun `parsed pill settings select TextureView for Frosted and SurfaceView otherwise`() {
        assertTrue(shouldUseTextureVideoSurface(parsePlayerPillStyle("Frosted")))
        assertTrue(shouldUseTextureVideoSurface(parsePlayerPillStyle("frosted")))
        assertFalse(shouldUseTextureVideoSurface(parsePlayerPillStyle("Minimal")))
        assertFalse(shouldUseTextureVideoSurface(parsePlayerPillStyle("Solid")))
        assertFalse(shouldUseTextureVideoSurface(parsePlayerPillStyle(null)))
        assertFalse(shouldUseTextureVideoSurface(parsePlayerPillStyle("unknown")))
    }

    @Test
    fun `resolvePlayerPillRenderMode uses live haze blur for FROSTED when HazeState is available`() {
        assertEquals(
            PlayerPillRenderMode.FROSTED_BLUR,
            resolvePlayerPillRenderMode(
                hideBackground = false,
                pillStyle = PlayerPillStyle.FROSTED,
                hasHazeState = true,
            ),
        )
        assertEquals(
            PlayerPillRenderMode.FROSTED_FALLBACK_SCRIM,
            resolvePlayerPillRenderMode(
                hideBackground = false,
                pillStyle = PlayerPillStyle.FROSTED,
                hasHazeState = false,
            ),
        )
    }

    @Test
    fun `resolvePlayerPillRenderMode preserves MINIMAL, SOLID, and hidden modes`() {
        for (hasHaze in listOf(false, true)) {
            assertEquals(
                PlayerPillRenderMode.MINIMAL,
                resolvePlayerPillRenderMode(
                    hideBackground = false,
                    pillStyle = PlayerPillStyle.MINIMAL,
                    hasHazeState = hasHaze,
                ),
            )
            assertEquals(
                PlayerPillRenderMode.SOLID,
                resolvePlayerPillRenderMode(
                    hideBackground = false,
                    pillStyle = PlayerPillStyle.SOLID,
                    hasHazeState = hasHaze,
                ),
            )
            for (style in PlayerPillStyle.entries) {
                assertEquals(
                    PlayerPillRenderMode.HIDDEN,
                    resolvePlayerPillRenderMode(
                        hideBackground = true,
                        pillStyle = style,
                        hasHazeState = hasHaze,
                    ),
                )
            }
        }
    }

    @Test
    fun `frosted pill blur radius and tint match dock frost parameters`() {
        assertEquals(22.dp, PLAYER_PILL_FROST_BLUR_RADIUS)
        assertEquals(0.58f, PLAYER_PILL_FROST_TINT_ALPHA, 0.0001f)
        assertEquals(0.80f, PLAYER_PILL_FROST_FALLBACK_ALPHA, 0.0001f)
        assertEquals(0.24f, PLAYER_PILL_FROST_BORDER_ALPHA, 0.0001f)
    }

    @Test
    fun `resolvePlayerSheetRenderMode uses live blur when HazeState is available and fallback scrim otherwise`() {
        assertEquals(
            PlayerPillRenderMode.FROSTED_BLUR,
            resolvePlayerSheetRenderMode(hasHazeState = true),
        )
        assertEquals(
            PlayerPillRenderMode.FROSTED_FALLBACK_SCRIM,
            resolvePlayerSheetRenderMode(hasHazeState = false),
        )
    }

    @Test
    fun `subtitle settings subpages all expose non-zero title resources`() {
        assertEquals(11, SubtitleSettingsSubPage.entries.size)
        assertTrue(SubtitleSettingsSubPage.entries.all { it.titleRes != 0 })
    }

    @Test
    fun `shouldDisablePillShadow disables drop shadow for frosted theme pills and preserves explicit backdrops`() {
        assertTrue(
            shouldDisablePillShadow(
                hideBackground = false,
                useThemePillStyle = true,
                pillStyle = PlayerPillStyle.FROSTED,
            ),
        )
        assertFalse(
            shouldDisablePillShadow(
                hideBackground = false,
                useThemePillStyle = true,
                pillStyle = PlayerPillStyle.MINIMAL,
            ),
        )
        assertFalse(
            shouldDisablePillShadow(
                hideBackground = false,
                useThemePillStyle = true,
                pillStyle = PlayerPillStyle.SOLID,
            ),
        )
        assertFalse(
            shouldDisablePillShadow(
                hideBackground = false,
                useThemePillStyle = false,
                pillStyle = PlayerPillStyle.FROSTED,
            ),
        )
        assertTrue(
            shouldDisablePillShadow(
                hideBackground = true,
                useThemePillStyle = false,
                pillStyle = PlayerPillStyle.MINIMAL,
            ),
        )
    }
}
