package com.mpx.player.ui.screens.player.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.DragGestureMode
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.PlayerGestureThresholds
import com.mpx.player.ui.screens.player.state.PlayerTapZone
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.isInEdgeExclusionZone
import com.mpx.player.ui.screens.player.state.isValidDoubleTapPair
import com.mpx.player.ui.screens.player.state.resolvePlayerTapZone
import kotlinx.coroutines.CoroutineScope

/**
 * Single gesture detector for the video area (issue #166).
 *
 * NOTE: Key [isLocked] MUST BE PRESERVED: changing keys resets in-flight gestures.
 * Live playback state and settings are read from [viewModel] rather than captured
 * Compose snapshots so gestures never operate on stale positions or flags.
 */
fun Modifier.playerGestureDetector(
    isLocked: Boolean,
    currentDuration: Long,
    gestureState: PlayerGestureState,
    viewModel: PlayerViewModel,
    scope: CoroutineScope,
    context: Context,
    activity: Activity?,
    audioManager: AudioManager?,
    onToggleControls: () -> Unit,
): Modifier = this.pointerInput(isLocked) {
    val env = GestureEnv(
        currentDuration = currentDuration,
        gestureState = gestureState,
        viewModel = viewModel,
        scope = scope,
        context = context,
        activity = activity,
        audioManager = audioManager,
        onToggleControls = onToggleControls,
        dragEdgeMarginPx = PlayerGestureThresholds.DRAG_EDGE_MARGIN_DP.dp.toPx(),
        tapEdgeMarginPx = PlayerGestureThresholds.TAP_EDGE_MARGIN_DP.dp.toPx(),
        verticalSlopPx = maxOf(
            viewConfiguration.touchSlop,
            PlayerGestureThresholds.VERTICAL_SLOP_MIN_DP.dp.toPx(),
        ),
        horizontalSeekSlopPx = maxOf(
            viewConfiguration.touchSlop * 2.5f,
            PlayerGestureThresholds.HORIZONTAL_SEEK_SLOP_MIN_DP.dp.toPx(),
        ),
        doubleTapSlopPx = PlayerGestureThresholds.DOUBLE_TAP_SLOP_DP.dp.toPx(),
    )

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        if (viewModel.playbackState.value.currentItem?.isVideoPlayback != true) {
            return@awaitEachGesture
        }
        gestureState.dragStartOffset = down.position
        gestureState.currentDragMode = DragGestureMode.NONE
        gestureState.totalDragX = 0f
        gestureState.totalDragY = 0f
        val liveAtDown = viewModel.playbackState.value
        gestureState.seekStartMs = liveAtDown.currentPositionMs
        gestureState.seekTargetMs = liveAtDown.currentPositionMs
        gestureState.seekDeltaMs = 0L

        if (isLocked || !viewModel.settings.value.gesturesEnabled) {
            val up = waitForUpOrCancellation()
            if (up != null &&
                !up.isConsumed &&
                (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
            ) {
                onToggleControls()
                gestureState.clearSideSeek()
            }
            return@awaitEachGesture
        }

        val width = size.width.toFloat()
        val height = size.height.toFloat()
        val firstInDragEdge = isInEdgeExclusionZone(down.position, width, height, env.dragEdgeMarginPx)

        when (val firstOutcome = awaitInitialOutcome(down, viewConfiguration.touchSlop)) {
            InitialPointerOutcome.Cancelled -> return@awaitEachGesture
            InitialPointerOutcome.LongPressTimeout -> {
                if (!firstInDragEdge && viewModel.settings.value.holdForMultipleSpeed > 0f) {
                    runLongPress2x(anchorDown = down, env = env)
                } else {
                    waitForUpOrCancellation()
                }
                return@awaitEachGesture
            }
            is InitialPointerOutcome.PinchStart -> {
                runDragAndPinchLoop(anchorDown = down, env = env, initialPinchPressed = firstOutcome.pressed)
                return@awaitEachGesture
            }
            is InitialPointerOutcome.MovedPastSlop -> {
                runDragAndPinchLoop(anchorDown = down, env = env, initialSlopChange = firstOutcome.change)
                return@awaitEachGesture
            }
            is InitialPointerOutcome.QuickTap -> {
                if (!viewModel.settings.value.gesturesEnabled) {
                    onToggleControls()
                    gestureState.clearSideSeek()
                    return@awaitEachGesture
                }

                val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                    awaitFirstDown(requireUnconsumed = true)
                }
                if (secondDown == null) {
                    onToggleControls()
                    gestureState.clearSideSeek()
                    return@awaitEachGesture
                }

                when (val secondOutcome = awaitInitialOutcome(secondDown, viewConfiguration.touchSlop)) {
                    InitialPointerOutcome.Cancelled -> return@awaitEachGesture
                    InitialPointerOutcome.LongPressTimeout -> {
                        if (viewModel.settings.value.holdForMultipleSpeed > 0f) {
                            runLongPress2x(anchorDown = secondDown, env = env)
                        } else {
                            waitForUpOrCancellation()
                        }
                    }
                    is InitialPointerOutcome.PinchStart -> {
                        runDragAndPinchLoop(anchorDown = secondDown, env = env, initialPinchPressed = secondOutcome.pressed)
                    }
                    is InitialPointerOutcome.MovedPastSlop -> {
                        runDragAndPinchLoop(anchorDown = secondDown, env = env, initialSlopChange = secondOutcome.change)
                    }
                    is InitialPointerOutcome.QuickTap -> {
                        val liveState = viewModel.playbackState.value
                        val validDoubleTap = isValidDoubleTapPair(
                            firstPos = down.position,
                            secondPos = secondDown.position,
                            width = width,
                            height = height,
                            edgeMarginPx = env.tapEdgeMarginPx,
                            doubleTapSlopPx = env.doubleTapSlopPx,
                        )
                        if (!validDoubleTap || liveState.currentItem == null || liveState.isPreparing) {
                            onToggleControls()
                            gestureState.clearSideSeek()
                            return@awaitEachGesture
                        }

                        when (resolvePlayerTapZone(secondDown.position.x, width)) {
                            PlayerTapZone.LEFT -> {
                                performSideSeek(SideSeekDirection.BACKWARD, chained = false, env = env)
                                runChainedSideSeek(PlayerTapZone.LEFT, secondDown.position, env = env)
                            }
                            PlayerTapZone.RIGHT -> {
                                performSideSeek(SideSeekDirection.FORWARD, chained = false, env = env)
                                runChainedSideSeek(PlayerTapZone.RIGHT, secondDown.position, env = env)
                            }
                            PlayerTapZone.CENTER -> {
                                viewModel.togglePlayPause()
                                gestureState.clearSideSeek()
                            }
                        }
                    }
                }
            }
        }
    }
}
