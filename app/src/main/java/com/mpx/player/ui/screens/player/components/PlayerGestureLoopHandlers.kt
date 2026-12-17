package com.mpx.player.ui.screens.player.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.DragGestureMode
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.PlayerGestureThresholds
import com.mpx.player.ui.screens.player.state.PlayerTapZone
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.formatMultiplier
import com.mpx.player.ui.screens.player.state.getScreenBrightness
import com.mpx.player.ui.screens.player.state.isInEdgeExclusionZone
import com.mpx.player.ui.screens.player.state.isValidDoubleTapPair
import com.mpx.player.ui.screens.player.state.nearestLongPressSpeedIndex
import com.mpx.player.ui.screens.player.state.resolvePlayerTapZone
import com.mpx.player.ui.screens.player.state.triggerSideSeek
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface InitialPointerOutcome {
    data class QuickTap(val upPosition: Offset) : InitialPointerOutcome
    data class MovedPastSlop(val change: PointerInputChange) : InitialPointerOutcome
    data class PinchStart(val pressed: List<PointerInputChange>) : InitialPointerOutcome
    data object LongPressTimeout : InitialPointerOutcome
    data object Cancelled : InitialPointerOutcome
}

internal data class GestureEnv(
    val currentDuration: Long,
    val gestureState: PlayerGestureState,
    val viewModel: PlayerViewModel,
    val scope: CoroutineScope,
    val context: Context,
    val activity: Activity?,
    val audioManager: AudioManager?,
    val onToggleControls: () -> Unit,
    val dragEdgeMarginPx: Float,
    val tapEdgeMarginPx: Float,
    val verticalSlopPx: Float,
    val horizontalSeekSlopPx: Float,
    val doubleTapSlopPx: Float,
)

private fun showSpeedLockFeedback(message: String, env: GestureEnv) {
    val gestureState = env.gestureState
    gestureState.hideSpeedLockFeedbackJob?.cancel()
    gestureState.speedLockFeedbackText = message
    if (env.scope.isActive) {
        gestureState.hideSpeedLockFeedbackJob = env.scope.launch {
            delay(1200)
            gestureState.speedLockFeedbackText = null
        }
    }
}

internal suspend fun AwaitPointerEventScope.runLongPress2x(
    anchorDown: PointerInputChange,
    env: GestureEnv,
) {
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val liveState = env.viewModel.playbackState.value
    val liveSettings = env.viewModel.settings.value
    val holdSpeed = liveSettings.holdForMultipleSpeed
    val inDragEdge = isInEdgeExclusionZone(anchorDown.position, width, height, env.dragEdgeMarginPx)
    if (!liveSettings.gesturesEnabled ||
        holdSpeed <= 0f ||
        inDragEdge ||
        liveState.currentItem == null ||
        liveState.isPreparing
    ) {
        awaitUpOrCancel(anchorDown.id)
        return
    }
    env.gestureState.clearSideSeek()
    env.gestureState.hideSpeedLockFeedbackJob?.cancel()
    env.gestureState.speedLockFeedbackText = null

    val previousSpeed = liveState.speed
    val presets = PlayerGestureThresholds.LONG_PRESS_SPEED_PRESETS
    val startIndex = nearestLongPressSpeedIndex(holdSpeed)
    var currentSpeed = presets[startIndex]
    val startX = anchorDown.position.x
    val startY = anchorDown.position.y
    val swipeActivationPx = 12.dp.toPx()
    val stepWidthPx = 44.dp.toPx()
    val speedLockThresholdPx = PlayerGestureThresholds.SPEED_LOCK_THRESHOLD_DP.dp.toPx()
    var isSpeedLocked = false
    var lockPeakY = startY

    env.viewModel.setSpeed(currentSpeed)
    env.gestureState.longPressSpeed = currentSpeed
    env.gestureState.isLongPressSpeedSwiping = false
    env.gestureState.isLongPressSpeedLocked = false
    env.gestureState.isLongPress2x = true
    try {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == anchorDown.id }
            if (change == null || !change.pressed || change.isConsumed) {
                break
            }
            val deltaX = change.position.x - startX
            val deltaY = change.position.y - startY

            if (!isSpeedLocked && deltaY < -speedLockThresholdPx) {
                isSpeedLocked = true
                lockPeakY = change.position.y
                env.gestureState.isLongPressSpeedLocked = true
                showSpeedLockFeedback(
                    env.context.getString(R.string.player_speed_gesture_locked),
                    env,
                )
            } else if (isSpeedLocked) {
                lockPeakY = minOf(lockPeakY, change.position.y)
                if (change.position.y - lockPeakY > speedLockThresholdPx) {
                    isSpeedLocked = false
                    env.gestureState.isLongPressSpeedLocked = false
                    env.viewModel.setSpeed(previousSpeed)
                    showSpeedLockFeedback(
                        env.context.getString(R.string.player_speed_gesture_restored),
                        env,
                    )
                    change.consume()
                    awaitUpOrCancel(anchorDown.id)
                    break
                }
            }

            if (!env.gestureState.isLongPressSpeedSwiping && kotlin.math.abs(deltaX) >= swipeActivationPx) {
                env.gestureState.isLongPressSpeedSwiping = true
            }
            if (env.gestureState.isLongPressSpeedSwiping) {
                val steps = (deltaX / stepWidthPx).toInt()
                val newIndex = (startIndex + steps).coerceIn(0, presets.lastIndex)
                val targetSpeed = presets[newIndex]
                if (kotlin.math.abs(targetSpeed - currentSpeed) > 0.01f) {
                    currentSpeed = targetSpeed
                    env.viewModel.setSpeed(currentSpeed)
                    env.gestureState.longPressSpeed = currentSpeed
                    if (env.gestureState.speedLockFeedbackText != null) {
                        env.gestureState.hideSpeedLockFeedbackJob?.cancel()
                        env.gestureState.speedLockFeedbackText = null
                    }
                }
            }
            change.consume()
        }
    } finally {
        if (!isSpeedLocked) {
            env.viewModel.setSpeed(previousSpeed)
        }
        env.gestureState.isLongPress2x = false
        env.gestureState.isLongPressSpeedSwiping = false
        env.gestureState.isLongPressSpeedLocked = false
        env.gestureState.longPressSpeed = presets[startIndex]
    }
}

private suspend fun AwaitPointerEventScope.awaitUpOrCancel(pointerId: androidx.compose.ui.input.pointer.PointerId) {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == pointerId } ?: return
        if (!change.pressed || change.isConsumed) return
    }
}

private fun scheduleAutoHide(
    scope: CoroutineScope,
    visible: Boolean,
    existingJob: Job?,
    setJob: (Job?) -> Unit,
    hide: () -> Unit,
) {
    if (!visible) return
    existingJob?.cancel()
    setJob(
        scope.launch {
            delay(1000)
            hide()
        },
    )
}

internal fun scheduleIndicatorHides(env: GestureEnv) {
    val gestureState = env.gestureState
    if (!env.scope.isActive) {
        gestureState.showBrightnessIndicator = false
        gestureState.showVolumeIndicator = false
        gestureState.showZoomIndicator = false
        return
    }
    scheduleAutoHide(
        scope = env.scope,
        visible = gestureState.showBrightnessIndicator,
        existingJob = gestureState.hideBrightnessJob,
        setJob = { gestureState.hideBrightnessJob = it },
        hide = { gestureState.showBrightnessIndicator = false },
    )
    scheduleAutoHide(
        scope = env.scope,
        visible = gestureState.showVolumeIndicator,
        existingJob = gestureState.hideVolumeJob,
        setJob = { gestureState.hideVolumeJob = it },
        hide = { gestureState.showVolumeIndicator = false },
    )
    scheduleAutoHide(
        scope = env.scope,
        visible = gestureState.showZoomIndicator,
        existingJob = gestureState.hideZoomJob,
        setJob = { gestureState.hideZoomJob = it },
        hide = { gestureState.showZoomIndicator = false },
    )
}

internal suspend fun AwaitPointerEventScope.runDragAndPinchLoop(
    anchorDown: PointerInputChange,
    env: GestureEnv,
    initialSlopChange: PointerInputChange? = null,
    initialPinchPressed: List<PointerInputChange>? = null,
) {
    val viewModel = env.viewModel
    val gestureState = env.gestureState
    if (!viewModel.settings.value.gesturesEnabled) return

    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val anchorInDragEdge = isInEdgeExclusionZone(anchorDown.position, width, height, env.dragEdgeMarginPx)
    gestureState.dragStartOffset = anchorDown.position
    gestureState.currentDragMode = DragGestureMode.NONE
    gestureState.totalDragX = 0f
    gestureState.totalDragY = 0f
    gestureState.dragStartBrightness = getScreenBrightness(env.context, env.activity)
    gestureState.dragStartVolume = env.audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
    gestureState.dragStartVolumeBoost = viewModel.playbackState.value.volumeBoostPercent.coerceIn(100, 200)
    gestureState.appliedVolumeBoost = gestureState.dragStartVolumeBoost
    gestureState.volumeMin = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && env.audioManager != null) {
        env.audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
    } else {
        0
    }
    gestureState.volumeMax = env.audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15

    fun beginPinch(pressed: List<PointerInputChange>) {
        if (gestureState.isDraggingSeek) {
            gestureState.isDraggingSeek = false
            gestureState.resumeAfterSeekDrag { viewModel.play() }
        }
        gestureState.clearSideSeek()
        gestureState.currentDragMode = DragGestureMode.NONE
        gestureState.pinchStartDistance = (pressed[0].position - pressed[1].position).getDistance()
        gestureState.pinchStartZoom = viewModel.settings.value.videoZoom
        gestureState.pinchCurrentZoom = gestureState.pinchStartZoom
        gestureState.pinchLastCentroid = (pressed[0].position + pressed[1].position) / 2f
        gestureState.isPinching = true
        gestureState.hideZoomJob?.cancel()
        gestureState.showZoomIndicator = true
        gestureState.zoomDisplayText = formatMultiplier(gestureState.pinchStartZoom)
        pressed.forEach { it.consume() }
    }

    fun finishPinch() {
        gestureState.isPinching = false
        val updated = viewModel.settings.value.copy(videoZoom = gestureState.pinchCurrentZoom)
        viewModel.updateSettings(updated)
        gestureState.hideZoomJob?.cancel()
        if (env.scope.isActive) {
            gestureState.hideZoomJob = env.scope.launch {
                delay(1000)
                gestureState.showZoomIndicator = false
            }
        } else {
            gestureState.showZoomIndicator = false
        }
    }

    fun processSinglePointerMove(change: PointerInputChange) {
        val liveState = viewModel.playbackState.value
        val liveDuration = if (liveState.durationMs > 0L) liveState.durationMs else env.currentDuration
        if (gestureState.currentDragMode == DragGestureMode.NONE) {
            val locked = gestureState.tryLockDragMode(
                totalOffset = change.position - anchorDown.position,
                scopeWidth = width,
                currentDuration = liveDuration,
                isPreparing = liveState.isPreparing || liveState.currentItem == null,
                startedInEdgeZone = anchorInDragEdge,
                isPlaying = liveState.isPlaying,
                currentPositionMs = liveState.currentPositionMs,
                verticalSlopPx = env.verticalSlopPx,
                horizontalSeekSlopPx = env.horizontalSeekSlopPx,
                onPause = { viewModel.pause() },
                swapVolumeBrightness = viewModel.settings.value.swapVolumeBrightness,
            )
            if (locked != DragGestureMode.NONE) {
                gestureState.clearSideSeek()
                change.consume()
            }
        } else {
            val delta = change.position - change.previousPosition
            change.consume()
            if (delta != Offset.Zero) {
                gestureState.applyLockedDragDelta(
                    dragAmount = delta,
                    scopeHeight = height,
                    density = density,
                    currentDuration = liveDuration,
                    activity = env.activity,
                    audioManager = env.audioManager,
                    volumeBoostEnabled = viewModel.settings.value.volumeBoostEnabled,
                    onVolumeBoostChanged = { boost -> viewModel.setVolumeBoost(boost) },
                )
            }
        }
    }

    var endedCleanly = false
    try {
        if (initialPinchPressed != null && initialPinchPressed.size >= 2) {
            beginPinch(initialPinchPressed)
        } else if (initialSlopChange != null && !initialSlopChange.isConsumed) {
            processSinglePointerMove(initialSlopChange)
        }

        var dragLoopDone = false
        while (!dragLoopDone) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                if (pressed.any { it.isConsumed }) {
                    if (gestureState.isPinching) finishPinch()
                    dragLoopDone = true
                    continue
                }
                if (!gestureState.isPinching) {
                    beginPinch(pressed)
                } else {
                    val distance = (pressed[0].position - pressed[1].position).getDistance()
                    val centroid = (pressed[0].position + pressed[1].position) / 2f
                    if (gestureState.pinchStartDistance > 0f && distance > 0f) {
                        val newZoom = (gestureState.pinchStartZoom * (distance / gestureState.pinchStartDistance))
                            .coerceIn(0.5f, 2.0f)
                        if (newZoom != gestureState.pinchCurrentZoom) {
                            gestureState.pinchCurrentZoom = newZoom
                            viewModel.setVideoZoom(newZoom)
                            gestureState.zoomDisplayText = formatMultiplier(newZoom)
                            if (newZoom <= 1.01f && (gestureState.panX != 0f || gestureState.panY != 0f)) {
                                gestureState.panX = 0f
                                gestureState.panY = 0f
                                viewModel.resetVideoPan()
                            }
                        }
                    }
                    if (gestureState.pinchCurrentZoom > 1.01f && width > 0f && height > 0f) {
                        val panDelta = centroid - gestureState.pinchLastCentroid
                        if (panDelta != Offset.Zero) {
                            val maxPan = ((gestureState.pinchCurrentZoom - 1f) / 2f).coerceIn(0f, 0.5f)
                            gestureState.panX = (gestureState.panX + panDelta.x / width).coerceIn(-maxPan, maxPan)
                            gestureState.panY = (gestureState.panY + panDelta.y / height).coerceIn(-maxPan, maxPan)
                            viewModel.setVideoPan(gestureState.panX, gestureState.panY)
                        }
                    }
                    gestureState.pinchLastCentroid = centroid
                    pressed.forEach { it.consume() }
                }
                continue
            }

            if (gestureState.isPinching) {
                finishPinch()
                dragLoopDone = true
                continue
            }

            val dragChange = event.changes.firstOrNull { it.id == anchorDown.id }
            when {
                dragChange == null || dragChange.isConsumed -> {
                    dragLoopDone = true
                }
                !dragChange.pressed && dragChange.previousPressed -> {
                    endedCleanly = true
                    dragLoopDone = true
                }
                else -> {
                    processSinglePointerMove(dragChange)
                }
            }
        }

        if (endedCleanly) {
            when (gestureState.currentDragMode) {
                DragGestureMode.HORIZONTAL_SEEK -> {
                    if (gestureState.shouldCommitSeek()) {
                        viewModel.seekTo(gestureState.seekTargetMs)
                    }
                    gestureState.isDraggingSeek = false
                    gestureState.resumeAfterSeekDrag { viewModel.play() }
                }
                DragGestureMode.VERTICAL_BRIGHTNESS -> {
                    if (viewModel.settings.value.rememberBrightness) {
                        val b = gestureState.appliedBrightness.coerceIn(0.01f, 1.0f)
                        viewModel.updateSettings(viewModel.settings.value.copy(savedBrightness = b))
                    }
                    scheduleIndicatorHides(env)
                }
                DragGestureMode.VERTICAL_VOLUME -> scheduleIndicatorHides(env)
                DragGestureMode.NONE -> {
                    env.onToggleControls()
                    gestureState.clearSideSeek()
                }
            }
            gestureState.currentDragMode = DragGestureMode.NONE
        }
    } finally {
        if (!endedCleanly) {
            if (gestureState.isPinching) {
                finishPinch()
            }
            gestureState.cancelActiveDrag(
                allowResume = env.scope.isActive && !viewModel.playbackState.value.isLocked,
                onResumePlay = { viewModel.play() },
            )
            scheduleIndicatorHides(env)
        }
    }
}

internal fun performSideSeek(
    direction: SideSeekDirection,
    chained: Boolean,
    env: GestureEnv,
) = triggerSideSeek(
    direction = direction,
    chained = chained,
    fallbackDurationMs = env.currentDuration,
    gestureState = env.gestureState,
    viewModel = env.viewModel,
    scope = env.scope,
)

internal suspend fun AwaitPointerEventScope.runChainedSideSeek(
    initialZone: PlayerTapZone,
    initialPos: Offset,
    env: GestureEnv,
) {
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    var lastPos = initialPos
    while (true) {
        val nextDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
            awaitFirstDown(requireUnconsumed = true)
        } ?: return

        when (val nextOutcome = awaitInitialOutcome(nextDown, viewConfiguration.touchSlop)) {
            is InitialPointerOutcome.QuickTap -> {
                val liveState = env.viewModel.playbackState.value
                val sameZone = resolvePlayerTapZone(nextDown.position.x, width) == initialZone
                val validPair = isValidDoubleTapPair(
                    firstPos = lastPos,
                    secondPos = nextDown.position,
                    width = width,
                    height = height,
                    edgeMarginPx = env.tapEdgeMarginPx,
                    doubleTapSlopPx = env.doubleTapSlopPx,
                )
                if (sameZone && validPair && liveState.currentItem != null && !liveState.isPreparing) {
                    val dir = if (initialZone == PlayerTapZone.LEFT) {
                        SideSeekDirection.BACKWARD
                    } else {
                        SideSeekDirection.FORWARD
                    }
                    performSideSeek(dir, chained = true, env = env)
                    lastPos = nextDown.position
                } else {
                    env.onToggleControls()
                    env.gestureState.clearSideSeek()
                    return
                }
            }
            is InitialPointerOutcome.MovedPastSlop -> {
                runDragAndPinchLoop(anchorDown = nextDown, env = env, initialSlopChange = nextOutcome.change)
                return
            }
            is InitialPointerOutcome.PinchStart -> {
                runDragAndPinchLoop(anchorDown = nextDown, env = env, initialPinchPressed = nextOutcome.pressed)
                return
            }
            InitialPointerOutcome.LongPressTimeout -> {
                runLongPress2x(anchorDown = nextDown, env = env)
                return
            }
            InitialPointerOutcome.Cancelled -> return
        }
    }
}

internal suspend fun AwaitPointerEventScope.awaitInitialOutcome(
    down: PointerInputChange,
    touchSlop: Float,
): InitialPointerOutcome {
    var outcome: InitialPointerOutcome = InitialPointerOutcome.Cancelled
    var timedOut = true
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                outcome = if (pressed.any { it.isConsumed }) {
                    InitialPointerOutcome.Cancelled
                } else {
                    InitialPointerOutcome.PinchStart(pressed)
                }
                timedOut = false
                break
            }
            val first = event.changes.firstOrNull { it.id == down.id }
            if (first == null || first.isConsumed) {
                outcome = InitialPointerOutcome.Cancelled
                timedOut = false
                break
            }
            if (!first.pressed && first.previousPressed) {
                outcome = InitialPointerOutcome.QuickTap(first.position)
                timedOut = false
                break
            }
            if ((first.position - down.position).getDistance() > touchSlop) {
                outcome = InitialPointerOutcome.MovedPastSlop(first)
                timedOut = false
                break
            }
        }
    }
    if (timedOut) {
        val stillDown = currentEvent.changes.any { it.id == down.id && it.pressed && !it.isConsumed }
        outcome = if (stillDown) InitialPointerOutcome.LongPressTimeout else InitialPointerOutcome.Cancelled
    }
    return outcome
}
