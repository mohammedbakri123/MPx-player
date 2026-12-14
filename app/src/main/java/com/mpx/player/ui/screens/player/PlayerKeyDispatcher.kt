package com.mpx.player.ui.screens.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.PlayerKeyCommand
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.resolvePlayerKeyCommand
import com.mpx.player.ui.screens.player.state.triggerSideSeek
import kotlinx.coroutines.CoroutineScope

/**
 * Translates hardware/DPAD [KeyEvent]s on [PlayerScreen] into player commands,
 * sheet navigation, or tutorial actions.
 */
internal fun handlePlayerPreviewKeyEvent(
    keyEvent: KeyEvent,
    controlsVisible: Boolean,
    isLocked: Boolean,
    isSheetOrDialogOpen: Boolean,
    showTutorial: Boolean,
    tutorialStep: Int,
    currentDuration: Long,
    gestureState: PlayerGestureState,
    viewModel: PlayerViewModel,
    scope: CoroutineScope,
    onShowControls: () -> Unit,
    onBumpKeyInteraction: () -> Unit,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onAdvanceTutorial: () -> Unit,
    onDismissTutorial: () -> Unit,
    onStopAndClose: (() -> Unit)?,
    onClose: () -> Unit,
): Boolean {
    val native = keyEvent.nativeKeyEvent
    val command = resolvePlayerKeyCommand(
        keyCode = native.keyCode,
        isKeyDown = native.action == AndroidKeyEvent.ACTION_DOWN,
        repeatCount = native.repeatCount,
        controlsVisible = controlsVisible,
        isLocked = isLocked,
        isSheetOrDialogOpen = isSheetOrDialogOpen,
        isTutorialOpen = showTutorial,
    )
    if (controlsVisible && native.action == AndroidKeyEvent.ACTION_DOWN) {
        onBumpKeyInteraction()
    }
    return when (command) {
        PlayerKeyCommand.PASS_THROUGH -> false
        PlayerKeyCommand.CONSUME_NO_OP -> true
        PlayerKeyCommand.TOGGLE_PLAY_PAUSE -> {
            viewModel.togglePlayPause()
            true
        }
        PlayerKeyCommand.TOGGLE_PLAY_PAUSE_AND_SHOW_CONTROLS -> {
            viewModel.togglePlayPause()
            onShowControls()
            true
        }
        PlayerKeyCommand.PLAY -> {
            viewModel.play()
            true
        }
        PlayerKeyCommand.PAUSE -> {
            viewModel.pause()
            true
        }
        PlayerKeyCommand.STOP_AND_CLOSE -> {
            if (onStopAndClose != null) {
                onStopAndClose()
            } else {
                viewModel.stop()
                onClose()
            }
            true
        }
        PlayerKeyCommand.SKIP_NEXT -> {
            viewModel.skipNext()
            true
        }
        PlayerKeyCommand.SKIP_PREVIOUS -> {
            viewModel.skipPrevious()
            true
        }
        PlayerKeyCommand.SEEK_FORWARD -> {
            triggerSideSeek(
                direction = SideSeekDirection.FORWARD,
                chained = gestureState.sideSeekDirection == SideSeekDirection.FORWARD,
                fallbackDurationMs = currentDuration,
                gestureState = gestureState,
                viewModel = viewModel,
                scope = scope,
            )
            true
        }
        PlayerKeyCommand.SEEK_BACKWARD -> {
            triggerSideSeek(
                direction = SideSeekDirection.BACKWARD,
                chained = gestureState.sideSeekDirection == SideSeekDirection.BACKWARD,
                fallbackDurationMs = currentDuration,
                gestureState = gestureState,
                viewModel = viewModel,
                scope = scope,
            )
            true
        }
        PlayerKeyCommand.SHOW_CONTROLS -> {
            onShowControls()
            true
        }
        PlayerKeyCommand.OPEN_PLAYBACK_MENU -> {
            onOpenSheet(PlaybackSheetPage.Main)
            true
        }
        PlayerKeyCommand.OPEN_SUBTITLES -> {
            onOpenSheet(PlaybackSheetPage.SubtitleTracks)
            true
        }
        PlayerKeyCommand.OPEN_AUDIO_TRACKS -> {
            onOpenSheet(PlaybackSheetPage.AudioTracks)
            true
        }
        PlayerKeyCommand.ADVANCE_TUTORIAL -> {
            if (tutorialStep >= 3) onDismissTutorial() else onAdvanceTutorial()
            true
        }
        PlayerKeyCommand.DISMISS_TUTORIAL -> {
            onDismissTutorial()
            true
        }
    }
}
