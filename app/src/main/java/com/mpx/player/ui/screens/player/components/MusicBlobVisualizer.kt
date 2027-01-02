package com.mpx.player.ui.screens.player.components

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.mpx.player.R
import com.mpx.player.domain.settings.MusicVisualizerSize
import com.mpx.player.playback.AudioSpectrumSnapshot
import com.mpx.player.playback.AudioSpectrumSmoother
import com.mpx.player.playback.sampleSpectrumBand
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class IcosphereMesh(
    val vertices: List<Vec3>,
    val vertexBandU: FloatArray,
    val edges: List<Pair<Int, Int>>,
)


/**
 * Builds a subdivided icosphere mesh (frequency 3 = 162 vertices, 480 edges) once per composition,
 * precomputing each vertex's normalized frequency-band lookup coordinate.
 */
private fun buildIcosphereMesh(subdivisions: Int = 2): IcosphereMesh {
    val phi = (1f + sqrt(5f)) / 2f
    val rawVertices = mutableListOf(
        Vec3(-1f, phi, 0f), Vec3(1f, phi, 0f), Vec3(-1f, -phi, 0f), Vec3(1f, -phi, 0f),
        Vec3(0f, -1f, phi), Vec3(0f, 1f, phi), Vec3(0f, -1f, -phi), Vec3(0f, 1f, -phi),
        Vec3(phi, 0f, -1f), Vec3(phi, 0f, 1f), Vec3(-phi, 0f, -1f), Vec3(-phi, 0f, 1f),
    ).map { normalize(it) }.toMutableList()

    var faces = listOf(
        Triple(0, 11, 5), Triple(0, 5, 1), Triple(0, 1, 7), Triple(0, 7, 10), Triple(0, 10, 11),
        Triple(1, 5, 9), Triple(5, 11, 4), Triple(11, 10, 2), Triple(10, 7, 6), Triple(7, 1, 8),
        Triple(3, 9, 4), Triple(3, 4, 2), Triple(3, 2, 6), Triple(3, 6, 8), Triple(3, 8, 9),
        Triple(4, 9, 5), Triple(2, 4, 11), Triple(6, 2, 10), Triple(8, 6, 7), Triple(9, 8, 1),
    )

    repeat(subdivisions) {
        val midpointCache = HashMap<Long, Int>()
        fun getMidpoint(a: Int, b: Int): Int {
            val lo = minOf(a, b).toLong()
            val hi = maxOf(a, b).toLong()
            val key = (lo shl 32) or hi
            midpointCache[key]?.let { return it }
            val va = rawVertices[a]
            val vb = rawVertices[b]
            val mid = normalize(Vec3((va.x + vb.x) * 0.5f, (va.y + vb.y) * 0.5f, (va.z + vb.z) * 0.5f))
            val idx = rawVertices.size
            rawVertices.add(mid)
            midpointCache[key] = idx
            return idx
        }

        val nextFaces = ArrayList<Triple<Int, Int, Int>>(faces.size * 4)
        for ((i0, i1, i2) in faces) {
            val a = getMidpoint(i0, i1)
            val b = getMidpoint(i1, i2)
            val c = getMidpoint(i2, i0)
            nextFaces.add(Triple(i0, a, c))
            nextFaces.add(Triple(i1, b, a))
            nextFaces.add(Triple(i2, c, b))
            nextFaces.add(Triple(a, b, c))
        }
        faces = nextFaces
    }

    val edgeSet = HashSet<Long>(faces.size * 2)
    val edges = ArrayList<Pair<Int, Int>>(faces.size * 2)
    fun addEdge(a: Int, b: Int) {
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        val key = (lo.toLong() shl 32) or hi.toLong()
        if (edgeSet.add(key)) {
            edges.add(lo to hi)
        }
    }
    for ((i0, i1, i2) in faces) {
        addEdge(i0, i1)
        addEdge(i1, i2)
        addEdge(i2, i0)
    }

    // Map each vertex's spherical latitude + azimuth to a smooth [0, 1] spectrum coordinate
    val vertexBandU = FloatArray(rawVertices.size) { i ->
        val v = rawVertices[i]
        val lat = (v.y * 0.5f + 0.5f).coerceIn(0f, 1f)
        val azim = abs(atan2(v.z, v.x)) / PI.toFloat()
        (lat * 0.68f + azim * 0.32f).coerceIn(0f, 1f)
    }

    return IcosphereMesh(vertices = rawVertices, vertexBandU = vertexBandU, edges = edges)
}

private fun normalize(v: Vec3): Vec3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-6f)
    return Vec3(v.x / len, v.y / len, v.z / len)
}

/**
 * Pure-Compose 3D wireframe icosphere ("Blob") centerpiece driven by real mpv audio spectrum data.
 *
 * Bass drives radial expansion and core glow, per-vertex frequency bands drive organic surface
 * displacement, and audio energy drives rotation momentum. When paused or silent, the sphere
 * settles cleanly to stillness without timer-based wobbling.
 */
@Composable
internal fun MusicBlobVisualizer(
    isPlaying: Boolean,
    playbackSpeed: Float,
    primaryColor: Color,
    secondaryColor: Color,
    onClick: () -> Unit,
    sizeScale: Float = MusicVisualizerSize.SMALL.scale,
    readAudioSpectrum: () -> AudioSpectrumSnapshot = { AudioSpectrumSnapshot.SILENT },
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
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
    val mesh = remember(deviceProfile.visualizerBlobSubdivisions) {
        buildIcosphereMesh(subdivisions = deviceProfile.visualizerBlobSubdivisions)
    }
    val smoother = remember { AudioSpectrumSmoother() }
    val rotState = remember { floatArrayOf(0f, 0.32f, 0f) } // [rotY, rotX, ripplePhase]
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

                    // Advance rotation & surface ripple only when real audio energy is present.
                    // Rates are deliberately about half the original: at typical energy the
                    // sphere spun at ~1 rad/s with a ripple phase up to ~4.4 rad/s, which
                    // read as frantic on a phone. It stays audio-reactive (energy/bass/
                    // treble still drive it) but moves calmly now.
                    val e = smoother.energy
                    if (e > 0.004f) {
                        val spinRate = (0.09f + e * 0.65f + smoother.bass * 0.22f) * speedScale
                        rotState[0] += dt * spinRate
                        rotState[1] = 0.32f + sin(rotState[0] * 0.65f) * (0.10f + smoother.mid * 0.10f)
                        rotState[2] += dt * (0.6f + smoother.treble * 1.6f) * speedScale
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
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick so Compose invalidates the draw phase on each smoothed audio frame
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val bass = smoother.bass
            val mid = smoother.mid
            val treble = smoother.treble
            val energy = smoother.energy
            val effectiveDim = size.minDimension * sizeScale.coerceIn(0.4f, 1.2f)
            val baseRadius = effectiveDim * (0.34f + bass * 0.045f)
            val cameraDistance = 3.2f

            // Atmospheric core glow reacts to bass and overall energy
            val glowRadius = effectiveDim * (0.44f + bass * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.14f + energy * 0.22f),
                        secondaryColor.copy(alpha = 0.06f + bass * 0.10f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = Offset(cx, cy),
            )

            val rotY = rotState[0]
            val rotX = rotState[1]
            val ripplePhase = rotState[2]
            val cosY = cos(rotY)
            val sinY = sin(rotY)
            val cosX = cos(rotX)
            val sinX = sin(rotX)

            val vertexCount = mesh.vertices.size
            val projX = FloatArray(vertexCount)
            val projY = FloatArray(vertexCount)
            val projZ = FloatArray(vertexCount)

            for (i in 0 until vertexCount) {
                val v = mesh.vertices[i]
                val bandLevel = sampleSpectrumBand(smoother.bands, mesh.vertexBandU[i])
                val spatialRipple = if (energy > 0.002f) {
                    val lobe = sin(v.x * 3.2f + ripplePhase) * cos(v.y * 2.8f - ripplePhase * 0.7f)
                    val detail = sin(v.z * 3.8f + ripplePhase * 1.25f) * treble * 0.35f
                    (lobe * (0.55f * bandLevel + 0.45f * mid) + detail)
                } else {
                    0f
                }
                // Dampened surface deformation: still audio-reactive, but the surface
                // no longer bulges as aggressively (was 0.22 band / 0.14 ripple).
                val displacement = 1f + bandLevel * 0.18f + spatialRipple * 0.10f

                val dx = v.x * displacement
                val dy = v.y * displacement
                val dz = v.z * displacement

                // Rotate around Y then X
                val x1 = dx * cosY + dz * sinY
                val z1 = -dx * sinY + dz * cosY
                val y2 = dy * cosX - z1 * sinX
                val z2 = dy * sinX + z1 * cosX

                val perspective = cameraDistance / (cameraDistance - z2)
                projX[i] = cx + x1 * baseRadius * perspective
                projY[i] = cy + y2 * baseRadius * perspective
                projZ[i] = z2
            }

            val frontColor = lerp(primaryColor, Color.White, 0.34f + energy * 0.22f)
            val backColor = lerp(secondaryColor, primaryColor, 0.35f)
            val baseStrokePx = (effectiveDim * 0.0042f).coerceIn(1.1f, 2.5f)

            for ((a, b) in mesh.edges) {
                val avgZ = (projZ[a] + projZ[b]) * 0.5f
                val depth = ((avgZ + 1.15f) / 2.3f).coerceIn(0f, 1f)
                val alpha = 0.14f + depth * depth * (0.58f + energy * 0.24f)
                val strokeColor = lerp(backColor, frontColor, depth).copy(alpha = alpha.coerceIn(0f, 1f))
                val strokeWidth = baseStrokePx * (0.65f + depth * 0.55f + bass * 0.18f)

                drawLine(
                    color = strokeColor,
                    start = Offset(projX[a], projY[a]),
                    end = Offset(projX[b], projY[b]),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
