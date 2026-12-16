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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class IcosphereMesh(
    val vertices: List<Vec3>,
    val edges: List<Pair<Int, Int>>,
)

/**
 * Builds a subdivided icosphere mesh (frequency 3 = 162 vertices, 480 edges) once per composition.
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

    return IcosphereMesh(vertices = rawVertices, edges = edges)
}

private fun normalize(v: Vec3): Vec3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-6f)
    return Vec3(v.x / len, v.y / len, v.z / len)
}

/**
 * Pure-Compose 3D wireframe icosphere ("Blob") centerpiece matching mpvRx's Now Playing hero.
 *
 * Uses zero native code and renders cleanly over the warm gradient backdrop and beneath
 * Haze frost overlays. Tapping toggles between the Blob hero and the album artwork card.
 */
@Composable
internal fun MusicBlobVisualizer(
    isPlaying: Boolean,
    playbackSpeed: Float,
    primaryColor: Color,
    secondaryColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val mesh = remember { buildIcosphereMesh(subdivisions = 2) }
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, playbackSpeed, reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        val rate = if (isPlaying) playbackSpeed.coerceIn(0.5f, 2.5f) else 0.18f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase += dt * rate
                }
                lastNanos = frameNanos
            }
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
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val baseRadius = size.minDimension * 0.36f
            val cameraDistance = 3.2f

            // Subtle warm atmospheric core glow behind the wireframe sphere
            val glowRadius = size.minDimension * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.20f),
                        secondaryColor.copy(alpha = 0.09f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = Offset(cx, cy),
            )

            val t = phase
            val rotY = t * 0.42f
            val rotX = 0.32f + sin(t * 0.28f) * 0.18f
            val cosY = cos(rotY)
            val sinY = sin(rotY)
            val cosX = cos(rotX)
            val sinX = sin(rotX)
            val amp = if (isPlaying) 0.14f else 0.045f

            val vertexCount = mesh.vertices.size
            val projX = FloatArray(vertexCount)
            val projY = FloatArray(vertexCount)
            val projZ = FloatArray(vertexCount)

            for (i in 0 until vertexCount) {
                val v = mesh.vertices[i]
                // Smooth 3D harmonic displacement so the sphere breathes organically like mpvRx's Blob
                val wave1 = sin(v.x * 3.1f + t * 1.9f) * cos(v.y * 2.7f - t * 1.4f)
                val wave2 = sin(v.z * 3.5f + t * 2.3f) * cos(v.x * 2.2f + v.y * 2.4f)
                val displacement = 1f + amp * (0.65f * wave1 + 0.35f * wave2)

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

            val frontColor = lerp(primaryColor, Color.White, 0.38f)
            val backColor = lerp(secondaryColor, primaryColor, 0.35f)
            val baseStrokePx = (size.minDimension * 0.0042f).coerceIn(1.2f, 2.4f)

            for ((a, b) in mesh.edges) {
                val avgZ = (projZ[a] + projZ[b]) * 0.5f
                // Normalize z from roughly [-1.2, 1.2] -> [0, 1]
                val depth = ((avgZ + 1.15f) / 2.3f).coerceIn(0f, 1f)
                val alpha = 0.14f + depth * depth * 0.72f
                val strokeColor = lerp(backColor, frontColor, depth).copy(alpha = alpha)
                val strokeWidth = baseStrokePx * (0.65f + depth * 0.55f)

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
