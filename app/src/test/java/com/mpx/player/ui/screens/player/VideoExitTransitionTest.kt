package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoExitTransitionTest {

    @Test
    fun `pre-rotates to portrait when leaving a landscape video launched from portrait`() {
        assertTrue(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
    }

    @Test
    fun `skips pre-rotation when already portrait, audio, PiP, TV, or launched from landscape`() {
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_PORTRAIT,
            ),
        )
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = false,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = true,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = true,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = true,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
    }

    @Test
    fun `pre-rotates to portrait when re-entering within portrait hold window`() {
        assertTrue(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
    }

    @Test
    fun `skips pre-rotation when host activity had explicit landscape lock`() {
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
        assertFalse(
            shouldPreRotateToPortrait(
                isTv = false,
                isInPipMode = false,
                isAudioMode = false,
                enteredFromPortrait = true,
                prePlayerRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE,
            ),
        )
    }

    @Test
    fun `detaches SurfaceView once closing and opaque exit scrim is reached`() {
        assertFalse(shouldDetachVideoSurfaceForExit(isClosing = false, exitScrimAlpha = 0f))
        assertFalse(shouldDetachVideoSurfaceForExit(isClosing = false, exitScrimAlpha = 1f))
        assertFalse(shouldDetachVideoSurfaceForExit(isClosing = true, exitScrimAlpha = 0.5f))
        assertTrue(shouldDetachVideoSurfaceForExit(isClosing = true, exitScrimAlpha = 0.99f))
        assertTrue(shouldDetachVideoSurfaceForExit(isClosing = true, exitScrimAlpha = 1f))
    }

    @Test
    fun `pre-rotation timeout gives slow window transitions at least two seconds`() {
        assertEquals(2000L, PRE_ROTATE_PORTRAIT_TIMEOUT_MS)
    }
}
