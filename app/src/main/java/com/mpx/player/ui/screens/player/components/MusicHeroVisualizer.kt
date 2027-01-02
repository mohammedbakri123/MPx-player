package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.mpx.player.ui.theme.LocalDevicePerformanceProfile
import com.mpx.player.util.DevicePerformanceProfile
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.mpx.player.R
import com.mpx.player.domain.settings.MusicVisualizerSize
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.playback.AudioSpectrumSnapshot
import com.mpx.player.playback.AudioSpectrumSmoother
import com.mpx.player.playback.sampleSpectrumBand
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin


private data class HeroWaveLayer(
    val freq: Float,
    val phaseMul: Float,
    val phaseShift: Float,
    val amp: Float,
    val bandBias: Float,
    val color: Color,
    val strokeWidth: Float,
)

/**
 * Pure-Compose hero visualizer driven by real mpv `lavfi` audio spectrum data across nine styles:
 * - Existing five: [MusicVisualizerStyle.BLOB], [MusicVisualizerStyle.BARS],
 *   [MusicVisualizerStyle.WAVE], [MusicVisualizerStyle.CIRCULAR], [MusicVisualizerStyle.PULSE]
 * - New four: [MusicVisualizerStyle.MIRROR], [MusicVisualizerStyle.ORBIT],
 *   [MusicVisualizerStyle.SPIRAL], [MusicVisualizerStyle.PARTICLES]
 *
 * Requires zero `RECORD_AUDIO` permission, renders cleanly beneath Haze frost overlays,
 * supports tap-to-hide across every style, and settles to stillness when paused or silent.
 */
@Composable
internal fun MusicHeroVisualizer(
    style: MusicVisualizerStyle,
    isPlaying: Boolean,
    playbackSpeed: Float,
    primaryColor: Color,
    secondaryColor: Color,
    onBlobClick: () -> Unit,
    visualizerSize: MusicVisualizerSize = MusicVisualizerSize.SMALL,
    readAudioSpectrum: () -> AudioSpectrumSnapshot = { AudioSpectrumSnapshot.SILENT },
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    // Per-style scale: the Blob is intrinsically larger than the other styles, so a
    // shared scale leaves the others too small on Small/Medium and the Blob too big
    // on Large (see MusicVisualizerSize.effectiveScale).
    val animatedSizeScale by animateFloatAsState(
        targetValue = visualizerSize.effectiveScale(style),
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MpxMotionStandard, easing = MpxEasingStandard)
        },
        label = "musicVisualizerSizeScale",
    )

    if (style == MusicVisualizerStyle.BLOB) {
        MusicBlobVisualizer(
            isPlaying = isPlaying,
            playbackSpeed = playbackSpeed,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            onClick = onBlobClick,
            sizeScale = animatedSizeScale,
            readAudioSpectrum = readAudioSpectrum,
            modifier = modifier,
        )
        return
    }
    val context = LocalContext.current
    val deviceProfile = LocalDevicePerformanceProfile.current
    val isPowerSaveMode = remember(context, isPlaying) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    }
    val minFrameIntervalNs = if (isPowerSaveMode) {
        DevicePerformanceProfile.POWER_SAVE_VISUALIZER_FRAME_NS
    } else {
        deviceProfile.visualizerMinFrameIntervalNs
    }
    val pollIntervalNs = if (isPowerSaveMode) {
        DevicePerformanceProfile.POWER_SAVE_VISUALIZER_POLL_NS
    } else {
        deviceProfile.visualizerPollIntervalNs
    }
    val smoother = remember { AudioSpectrumSmoother() }
    val motionState = remember { floatArrayOf(0f, 0f) } // [energyPhase, pulseCycle]
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isPlaying, playbackSpeed, reducedMotion, minFrameIntervalNs, pollIntervalNs) {
        if (reducedMotion) {
            smoother.reset()
            frameTick++
            return@LaunchedEffect
        }
        var lastDrawNanos = 0L
        var lastPollNanos = 0L
        var latestSample = AudioSpectrumSnapshot.SILENT
        val speedScale = playbackSpeed.coerceIn(0.5f, 2.5f)

        while (true) {
            var shouldStop = false
            withFrameNanos { frameNanos ->
                if (lastDrawNanos == 0L) {
                    lastDrawNanos = frameNanos
                } else if (minFrameIntervalNs == 0L || frameNanos - lastDrawNanos >= minFrameIntervalNs) {
                    val dt = ((frameNanos - lastDrawNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    lastDrawNanos = frameNanos
                    if (isPlaying) {
                        if (frameNanos - lastPollNanos >= pollIntervalNs) {
                            latestSample = readAudioSpectrum()
                            lastPollNanos = frameNanos
                        }
                    } else {
                        latestSample = AudioSpectrumSnapshot.SILENT
                    }

                    smoother.update(latestSample, dt)

                    // Advance visual phase only when real audio energy is present
                    val e = smoother.energy
                    if (e > 0.004f) {
                        motionState[0] += dt * (0.45f + e * 2.1f) * speedScale
                        motionState[1] = (motionState[1] + dt * (0.28f + smoother.bass * 0.85f) * speedScale) % 1000f
                    }

                    frameTick++
                    if (!isPlaying && smoother.isSettled) {
                        shouldStop = true
                    }
                }
            }
            if (shouldStop) break
        }
    }

    val toggleCd = stringResource(R.string.music_visualizer_toggle_cd)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = toggleCd,
                role = Role.Button,
                onClick = onBlobClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val phase = motionState[0]
            val pulseCycle = motionState[1]

            scale(scale = animatedSizeScale, pivot = Offset(cx, cy)) {
                val glowRadius = size.minDimension * (0.44f + smoother.bass * 0.07f)

                // Shared subtle atmospheric core glow matching Blob
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.13f + smoother.energy * 0.18f),
                            secondaryColor.copy(alpha = 0.06f + smoother.bass * 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(cx, cy),
                )

                when (style) {
                    MusicVisualizerStyle.BARS -> drawHeroBars(
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.WAVE -> drawHeroWave(
                        t = phase,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.CIRCULAR -> drawHeroCircular(
                        t = phase,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.PULSE -> drawHeroPulse(
                        cycleBase = pulseCycle,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.MIRROR -> drawHeroMirror(
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.ORBIT -> drawHeroOrbit(
                        t = phase,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.SPIRAL -> drawHeroSpiral(
                        t = phase,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.PARTICLES -> drawHeroParticles(
                        t = phase,
                        smoother = smoother,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                    )
                    MusicVisualizerStyle.BLOB -> Unit
                }
            }
        }
    }
}

private fun DrawScope.drawHeroBars(
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val barCount = 24
    val horizontalPad = size.width * 0.10f
    val usableWidth = size.width - horizontalPad * 2f
    val step = usableWidth / barCount
    val barWidth = (step * 0.56f).coerceAtLeast(3f)
    val maxBarHeight = size.height * 0.64f
    val minBarHeight = size.height * 0.045f
    val cy = size.height * 0.5f
    val brightColor = lerp(primaryColor, Color.White, 0.34f)

    for (i in 0 until barCount) {
        val norm = i.toFloat() / (barCount - 1).toFloat()
        // Low bass on left -> mid center -> high treble on right, softly weighted toward center
        val centerDist = abs(norm - 0.5f) * 2f
        val envelope = (1f - centerDist * centerDist * 0.28f).coerceIn(0.65f, 1f)
        val level = (sampleSpectrumBand(smoother.bands, norm) * envelope).coerceIn(0f, 1f)
        val barHeight = minBarHeight + (maxBarHeight - minBarHeight) * level
        val x = horizontalPad + i * step + (step - barWidth) * 0.5f
        val top = cy - barHeight * 0.5f
        val barColor = lerp(secondaryColor, brightColor, level).copy(alpha = 0.38f + level * 0.58f)

        drawRoundRect(
            color = barColor,
            topLeft = Offset(x, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
        )
    }
}

private fun DrawScope.drawHeroWave(
    t: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val samples = 72
    val horizontalPad = size.width * 0.06f
    val usableWidth = size.width - horizontalPad * 2f
    val cy = size.height * 0.5f
    val maxAmp = size.height * 0.28f
    val brightColor = lerp(primaryColor, Color.White, 0.38f)

    val layers = listOf(
        HeroWaveLayer(1.8f, 1.4f, 0.0f, smoother.bass, 0.0f, secondaryColor.copy(alpha = 0.46f), size.minDimension * 0.011f),
        HeroWaveLayer(2.7f, -1.9f, 1.3f, smoother.mid, 0.45f, primaryColor.copy(alpha = 0.72f), size.minDimension * 0.014f),
        HeroWaveLayer(3.8f, 2.6f, 2.4f, smoother.treble, 0.85f, brightColor.copy(alpha = 0.92f), size.minDimension * 0.016f),
    )

    for (layer in layers) {
        val path = Path()
        for (i in 0..samples) {
            val u = i.toFloat() / samples.toFloat()
            // Smooth Hann window taper so wave meets centerline cleanly at both edges
            val taper = sin(u * PI.toFloat())
            val localBand = sampleSpectrumBand(smoother.bands, (u * 0.75f + layer.bandBias * 0.25f).coerceIn(0f, 1f))
            val localAmp = (layer.amp * 0.55f + localBand * 0.45f)
            val yWave = if (localAmp > 0.002f) {
                sin(u * PI.toFloat() * 2f * layer.freq + t * layer.phaseMul + layer.phaseShift) * 0.70f +
                    cos(u * PI.toFloat() * 2f * (layer.freq * 1.55f) - t * (layer.phaseMul * 0.7f)) * 0.30f
            } else {
                0f
            }
            val x = horizontalPad + u * usableWidth
            val y = cy + yWave * maxAmp * localAmp * taper
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = layer.color,
            style = Stroke(width = layer.strokeWidth, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawHeroCircular(
    t: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val barCount = 48
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val innerRadius = size.minDimension * (0.23f + smoother.bass * 0.025f)
    val maxBarLen = size.minDimension * 0.20f
    val strokeWidth = (size.minDimension * 0.012f).coerceIn(2.5f, 5f)
    val brightColor = lerp(primaryColor, Color.White, 0.35f)

    // Subtle inner reference ring expanding with bass
    drawCircle(
        color = primaryColor.copy(alpha = 0.20f + smoother.bass * 0.25f),
        radius = innerRadius * 0.94f,
        center = Offset(cx, cy),
        style = Stroke(width = strokeWidth * 0.55f),
    )

    val halfCount = barCount / 2
    for (i in 0 until barCount) {
        val angle = (i.toFloat() / barCount.toFloat()) * (2f * PI.toFloat()) - PI.toFloat() * 0.5f + t * 0.18f
        // Mirror spectrum around left/right halves for balanced radial symmetry
        val mirrorIdx = if (i < halfCount) i else barCount - 1 - i
        val u = mirrorIdx.toFloat() / (halfCount - 1).coerceAtLeast(1).toFloat()
        val level = sampleSpectrumBand(smoother.bands, u)
        val barLen = maxBarLen * (0.08f + 0.92f * level)

        val cosA = cos(angle)
        val sinA = sin(angle)
        val start = Offset(cx + cosA * innerRadius, cy + sinA * innerRadius)
        val end = Offset(cx + cosA * (innerRadius + barLen), cy + sinA * (innerRadius + barLen))
        val color = lerp(secondaryColor, brightColor, level).copy(alpha = 0.34f + level * 0.62f)

        drawLine(
            color = color,
            start = start,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawHeroPulse(
    cycleBase: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val maxRadius = size.minDimension * 0.44f
    val coreRadius = size.minDimension * 0.135f
    val brightColor = lerp(primaryColor, Color.White, 0.38f)

    val bass = smoother.bass
    val mid = smoother.mid
    val treble = smoother.treble
    val energy = smoother.energy
    val pulseScale = 1f + bass * 0.34f + energy * 0.12f

    // 4 concentric rings whose expansion, stroke, and opacity respond directly to real audio bands
    val ringCount = 4
    val ringEnergies = floatArrayOf(bass, (bass + mid) * 0.5f, mid, treble)
    for (r in 0 until ringCount) {
        val cycle = ((cycleBase + r.toFloat() / ringCount.toFloat()) % 1f)
        val bandEnergy = ringEnergies[r]
        val radius = coreRadius + (maxRadius - coreRadius) * cycle * (0.78f + 0.26f * pulseScale)
        val fade = (1f - cycle).coerceIn(0f, 1f)
        val ringAlpha = (fade * fade * (energy * 0.55f + bandEnergy * 0.45f)).coerceIn(0f, 0.92f)
        if (ringAlpha > 0.01f) {
            val ringColor = lerp(secondaryColor, brightColor, fade).copy(alpha = ringAlpha)
            val strokeWidth = (size.minDimension * (0.007f + 0.014f * fade * (0.4f + bandEnergy))).coerceIn(1.8f, 6.5f)
            drawCircle(
                color = ringColor,
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = strokeWidth),
            )
        }
    }

    // Glowing inner beat ring & core
    val activeCore = coreRadius * pulseScale
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                brightColor.copy(alpha = 0.18f + energy * 0.54f),
                primaryColor.copy(alpha = 0.10f + bass * 0.24f),
                Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = activeCore * 1.55f,
        ),
        radius = activeCore * 1.55f,
        center = Offset(cx, cy),
    )
    drawCircle(
        color = brightColor.copy(alpha = 0.52f + energy * 0.40f),
        radius = activeCore,
        center = Offset(cx, cy),
        style = Stroke(width = (size.minDimension * (0.012f + bass * 0.006f)).coerceIn(2.2f, 6f)),
    )
}

/**
 * New Style 1 — Mirror: dual-sided horizon equalizer bars with soft lower reflection
 * and floating peak-hold dots driven by real smoothed peaks.
 */
private fun DrawScope.drawHeroMirror(
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val barCount = 28
    val horizontalPad = size.width * 0.08f
    val usableWidth = size.width - horizontalPad * 2f
    val step = usableWidth / barCount
    val barWidth = (step * 0.54f).coerceAtLeast(2.5f)
    val cy = size.height * 0.52f
    val maxUpper = size.height * 0.34f
    val maxLower = size.height * 0.22f
    val minStub = size.height * 0.014f
    val brightColor = lerp(primaryColor, Color.White, 0.40f)

    // Crisp glowing horizon line
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                primaryColor.copy(alpha = 0.35f + smoother.energy * 0.45f),
                brightColor.copy(alpha = 0.55f + smoother.energy * 0.40f),
                primaryColor.copy(alpha = 0.35f + smoother.energy * 0.45f),
                Color.Transparent,
            ),
            startX = horizontalPad,
            endX = size.width - horizontalPad,
        ),
        start = Offset(horizontalPad, cy),
        end = Offset(size.width - horizontalPad, cy),
        strokeWidth = (size.minDimension * 0.005f).coerceIn(1.5f, 2.8f),
        cap = StrokeCap.Round,
    )

    val halfCount = barCount / 2
    for (i in 0 until barCount) {
        // Symmetrical bass-in-center -> treble-at-edges layout
        val distFromCenter = abs((i + 0.5f) - halfCount) / halfCount.toFloat()
        val u = distFromCenter.coerceIn(0f, 1f)
        val level = sampleSpectrumBand(smoother.bands, u)
        val peak = sampleSpectrumBand(smoother.peaks, u)

        val x = horizontalPad + i * step + (step - barWidth) * 0.5f
        val upperH = minStub + maxUpper * level
        val lowerH = minStub * 0.7f + maxLower * level
        val gap = (size.height * 0.010f).coerceAtLeast(2f)

        val upperColor = lerp(primaryColor, brightColor, level).copy(alpha = 0.42f + level * 0.56f)
        val lowerColor = lerp(secondaryColor, primaryColor, level * 0.6f).copy(alpha = 0.16f + level * 0.32f)

        // Upper primary bar
        drawRoundRect(
            color = upperColor,
            topLeft = Offset(x, cy - gap - upperH),
            size = Size(barWidth, upperH),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
        )

        // Lower reflected bar
        drawRoundRect(
            color = lowerColor,
            topLeft = Offset(x, cy + gap),
            size = Size(barWidth, lowerH),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
        )

        // Floating peak-hold dot above upper bar when audio is active
        if (peak > 0.04f) {
            val peakY = cy - gap - (minStub + maxUpper * peak) - barWidth * 0.9f
            drawCircle(
                color = brightColor.copy(alpha = (0.35f + peak * 0.60f).coerceIn(0f, 1f)),
                radius = (barWidth * 0.42f).coerceIn(1.5f, 3.2f),
                center = Offset(x + barWidth * 0.5f, peakY),
            )
        }
    }
}

/**
 * New Style 2 — Orbit: three concentric closed polar spectrum contour rings (bass outer,
 * mid middle, treble inner) with smooth quadratic curves and translucent inner glow.
 */
private fun DrawScope.drawHeroOrbit(
    t: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val brightColor = lerp(primaryColor, Color.White, 0.42f)
    val points = 48

    data class OrbitRing(
        val baseRadiusFrac: Float,
        val ampFrac: Float,
        val rotMul: Float,
        val bandShift: Float,
        val strokeColor: Color,
        val fillColor: Color,
        val strokeWidth: Float,
    )

    val rings = listOf(
        OrbitRing(
            baseRadiusFrac = 0.31f,
            ampFrac = 0.11f,
            rotMul = 0.22f,
            bandShift = 0.0f,
            strokeColor = secondaryColor.copy(alpha = 0.48f + smoother.bass * 0.42f),
            fillColor = secondaryColor.copy(alpha = 0.05f + smoother.bass * 0.09f),
            strokeWidth = (size.minDimension * 0.011f).coerceIn(2f, 4.5f),
        ),
        OrbitRing(
            baseRadiusFrac = 0.24f,
            ampFrac = 0.10f,
            rotMul = -0.32f,
            bandShift = 0.35f,
            strokeColor = primaryColor.copy(alpha = 0.60f + smoother.mid * 0.36f),
            fillColor = primaryColor.copy(alpha = 0.06f + smoother.mid * 0.10f),
            strokeWidth = (size.minDimension * 0.012f).coerceIn(2.2f, 4.8f),
        ),
        OrbitRing(
            baseRadiusFrac = 0.17f,
            ampFrac = 0.085f,
            rotMul = 0.45f,
            bandShift = 0.65f,
            strokeColor = brightColor.copy(alpha = 0.68f + smoother.treble * 0.30f),
            fillColor = brightColor.copy(alpha = 0.05f + smoother.treble * 0.08f),
            strokeWidth = (size.minDimension * 0.010f).coerceIn(2f, 4.2f),
        ),
    )

    val px = FloatArray(points)
    val py = FloatArray(points)

    for (ring in rings) {
        val baseR = size.minDimension * ring.baseRadiusFrac
        val maxDelta = size.minDimension * ring.ampFrac

        for (i in 0 until points) {
            val frac = i.toFloat() / points.toFloat()
            val angle = frac * (2f * PI.toFloat()) + t * ring.rotMul
            // Mirrored polar lookup so seam at 0/2π is completely continuous
            val sym = if (frac <= 0.5f) frac * 2f else (1f - frac) * 2f
            val bandU = ((sym * 0.65f + ring.bandShift) % 1f).coerceIn(0f, 1f)
            val level = sampleSpectrumBand(smoother.bands, bandU)
            val r = baseR + maxDelta * level
            px[i] = cx + cos(angle) * r
            py[i] = cy + sin(angle) * r
        }

        val path = Path()
        val startMidX = (px[points - 1] + px[0]) * 0.5f
        val startMidY = (py[points - 1] + py[0]) * 0.5f
        path.moveTo(startMidX, startMidY)
        for (i in 0 until points) {
            val next = (i + 1) % points
            val midX = (px[i] + px[next]) * 0.5f
            val midY = (py[i] + py[next]) * 0.5f
            path.quadraticTo(px[i], py[i], midX, midY)
        }
        path.close()

        drawPath(path = path, color = ring.fillColor)
        drawPath(
            path = path,
            color = ring.strokeColor,
            style = Stroke(width = ring.strokeWidth, cap = StrokeCap.Round),
        )
    }
}

/**
 * New Style 3 — Spiral: Archimedean frequency spiral radiating from the center where inner
 * turns respond to bass, middle turns to mids, and outer turns to treble.
 */
private fun DrawScope.drawHeroSpiral(
    t: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val minR = size.minDimension * 0.05f
    val maxR = size.minDimension * 0.40f
    val turns = 3.25f
    val nodeCount = 64
    val brightColor = lerp(primaryColor, Color.White, 0.42f)

    val ribbonPath = Path()
    val xs = FloatArray(nodeCount)
    val ys = FloatArray(nodeCount)
    val levels = FloatArray(nodeCount)

    for (i in 0 until nodeCount) {
        val u = i.toFloat() / (nodeCount - 1).toFloat()
        val level = sampleSpectrumBand(smoother.bands, u)
        levels[i] = level

        val theta = u * turns * (2f * PI.toFloat()) + t * 0.55f
        val radialPush = size.minDimension * 0.055f * level
        val r = minR + (maxR - minR) * u + radialPush
        val x = cx + cos(theta) * r
        val y = cy + sin(theta) * r
        xs[i] = x
        ys[i] = y
        if (i == 0) ribbonPath.moveTo(x, y) else ribbonPath.lineTo(x, y)
    }

    // Subtle connecting spiral thread
    drawPath(
        path = ribbonPath,
        color = secondaryColor.copy(alpha = 0.24f + smoother.energy * 0.34f),
        style = Stroke(width = (size.minDimension * 0.006f).coerceIn(1.5f, 3.0f), cap = StrokeCap.Round),
    )

    // Glowing frequency nodes along the spiral
    val baseDot = (size.minDimension * 0.009f).coerceIn(2f, 4f)
    for (i in 0 until nodeCount) {
        val u = i.toFloat() / (nodeCount - 1).toFloat()
        val level = levels[i]
        val dotRadius = baseDot * (0.65f + level * 1.45f)
        val dotColor = lerp(
            lerp(secondaryColor, primaryColor, u),
            brightColor,
            level,
        ).copy(alpha = (0.34f + level * 0.64f).coerceIn(0f, 1f))

        drawCircle(
            color = dotColor,
            radius = dotRadius,
            center = Offset(xs[i], ys[i]),
        )
    }
}

/**
 * New Style 4 — Particles: deterministic radial constellation arranged in three frequency shells
 * (bass inner, mid middle, treble outer) that burst outward, glow, and link on real audio energy.
 */
private fun DrawScope.drawHeroParticles(
    t: Float,
    smoother: AudioSpectrumSmoother,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val brightColor = lerp(primaryColor, Color.White, 0.45f)
    val goldenAngle = 2.3999632f // PI * (3 - sqrt(5))
    val count = 54

    val xs = FloatArray(count)
    val ys = FloatArray(count)
    val levels = FloatArray(count)

    for (i in 0 until count) {
        val u = i.toFloat() / (count - 1).toFloat()
        val bandLevel = sampleSpectrumBand(smoother.bands, u)
        levels[i] = bandLevel

        // Shell radius increases smoothly from inner bass core to outer treble halo
        val shellBase = size.minDimension * (0.10f + u * 0.27f)
        val burst = size.minDimension * (0.095f * bandLevel + 0.025f * smoother.bass * (1f - u))
        val spinDir = if (i % 2 == 0) 1f else -1f
        val angle = i * goldenAngle + t * (0.18f + (1f - u) * 0.22f) * spinDir

        val r = shellBase + burst
        val x = cx + cos(angle) * r
        val y = cy + sin(angle) * r
        xs[i] = x
        ys[i] = y

        // Subtle radial motion trail when energized
        if (bandLevel > 0.12f) {
            val innerR = (r - burst * 0.65f).coerceAtLeast(size.minDimension * 0.04f)
            drawLine(
                color = primaryColor.copy(alpha = (bandLevel * 0.42f).coerceIn(0f, 0.45f)),
                start = Offset(cx + cos(angle) * innerR, cy + sin(angle) * innerR),
                end = Offset(x, y),
                strokeWidth = (size.minDimension * 0.005f).coerceIn(1.2f, 2.5f),
                cap = StrokeCap.Round,
            )
        }
    }

    // Constellation links between nearby energized particles
    val maxLinkDistSq = (size.minDimension * 0.15f).let { it * it }
    if (smoother.energy > 0.04f) {
        val linkStroke = (size.minDimension * 0.0035f).coerceIn(1f, 2f)
        for (i in 0 until count) {
            for (j in i + 1 until minOf(count, i + 10)) {
                val dx = xs[i] - xs[j]
                val dy = ys[i] - ys[j]
                val distSq = dx * dx + dy * dy
                if (distSq < maxLinkDistSq) {
                    val proximity = 1f - distSq / maxLinkDistSq
                    val pairEnergy = (levels[i] + levels[j]) * 0.5f
                    val alpha = (proximity * pairEnergy * 0.42f).coerceIn(0f, 0.38f)
                    if (alpha > 0.02f) {
                        drawLine(
                            color = primaryColor.copy(alpha = alpha),
                            start = Offset(xs[i], ys[i]),
                            end = Offset(xs[j], ys[j]),
                            strokeWidth = linkStroke,
                        )
                    }
                }
            }
        }
    }

    // Particle dots
    val baseRadius = (size.minDimension * 0.0085f).coerceIn(2f, 3.8f)
    for (i in 0 until count) {
        val level = levels[i]
        val radius = baseRadius * (0.70f + level * 1.35f)
        val dotColor = lerp(secondaryColor, brightColor, (0.25f + level * 0.75f).coerceIn(0f, 1f))
            .copy(alpha = (0.36f + level * 0.62f).coerceIn(0f, 1f))
        drawCircle(
            color = dotColor,
            radius = radius,
            center = Offset(xs[i], ys[i]),
        )
    }
}
