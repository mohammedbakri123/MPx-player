package com.mpx.player.ui.screens.player.components

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.theme.MpxBackdropState

/**
 * Video renderer with mpv attach/detach lifecycle (§6).
 *
 * Uses [SurfaceView] by default for direct HWC/overlay efficiency, and switches to
 * a GPU-recordable [TextureView] when [useTextureSurface] is true (e.g. Liquid Glass
 * player pills on Android 12+) so live video frames can refract through floating pills
 * at display cadence without CPU readback.
 *
 * Structural-equality guard on [lastMpvSubtitleSettings] is PRESERVED:
 * passing a new AppSettings instance per recomposition would re-push
 * to mpv every frame.
 */
@Composable
fun PlayerVideoSurface(
    viewModel: PlayerViewModel,
    currentSettings: AppSettings,
    lastMpvSubtitleSettings: Array<AppSettings?>,
    modifier: Modifier = Modifier,
    useTextureSurface: Boolean = false,
    backdropState: MpxBackdropState? = null,
    onTextureFrameReadyChanged: (Boolean) -> Unit = {},
) {
    key(useTextureSurface) {
        if (useTextureSurface) {
            AndroidView(
                factory = { ctx ->
                    var frameReadyReported = false
                    TextureView(ctx).apply {
                        isOpaque = true
                        isClickable = false
                        isFocusable = false
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int,
                            ) {
                                frameReadyReported = false
                                onTextureFrameReadyChanged(false)
                                val surface = Surface(surfaceTexture)
                                tag = surface
                                viewModel.attachSurface(surface)
                                if (width > 0 && height > 0) {
                                    viewModel.surfaceChanged(width, height)
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int,
                            ) {
                                viewModel.surfaceChanged(width, height)
                            }

                            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                frameReadyReported = false
                                onTextureFrameReadyChanged(false)
                                val surface = tag as? Surface
                                tag = null
                                // SYNCHRONOUS barrier: detach vo=null before releasing SurfaceTexture.
                                if (surface != null) {
                                    viewModel.detachSurface(surface)
                                    surface.release()
                                } else {
                                    viewModel.detachSurface()
                                }
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
                                if (!frameReadyReported) {
                                    frameReadyReported = true
                                    onTextureFrameReadyChanged(true)
                                }
                                backdropState?.notifyContentUpdated()
                            }
                        }
                    }
                },
                update = {
                    if (lastMpvSubtitleSettings[0] != currentSettings) {
                        viewModel.applySubtitleSettings(currentSettings)
                        viewModel.applyPlaybackTweaks(currentSettings)
                        lastMpvSubtitleSettings[0] = currentSettings
                    }
                },
                // Sub-1f alpha keeps TextureView composited through RenderNode so GraphicsLayer
                // records live video frames without getBitmap/PixelCopy.
                modifier = modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.999f },
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                viewModel.attachSurface(holder.surface)
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                viewModel.surfaceChanged(width, height)
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                // SYNCHRONOUS barrier:
                                // Set vo=null and detach before surfaceDestroyed returns.
                                viewModel.detachSurface(holder.surface)
                            }
                        })
                    }
                },
                update = {
                    // Push subtitle style changes to a running mpv engine (issue #75),
                    // plus audio delay + video zoom (issue #153).
                    if (lastMpvSubtitleSettings[0] != currentSettings) {
                        viewModel.applySubtitleSettings(currentSettings)
                        viewModel.applyPlaybackTweaks(currentSettings)
                        lastMpvSubtitleSettings[0] = currentSettings
                    }
                },
                modifier = modifier.fillMaxSize(),
            )
        }
    }
}
