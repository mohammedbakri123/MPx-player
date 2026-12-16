package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Android 13+ (API 33+) AGSL RuntimeShader implementing mpvRx's `AmbientStyle.Glow`
 * and `AmbientStyle.YouTube` per-pixel border-clamped Poisson-disk blur:
 *
 * - `edge_origin = clamp(coverUv, 0.0, 1.0)` with up to 12 golden-angle spiral taps
 * - Luma-weighted taps: `weight = tapWeight * (1.0 + luma(sample) * 2.0)`
 * - Dual-phase emitter falloff: `pow(1 - dn, fadeCurve * 1.4) * (0.6 + 0.4 * exp(-5 * dn))`
 * - Selective saturation boost, multiplicative warmth (preserves true black),
 *   highlight roll-off `c / (1 + 0.55 * luma(c))`, multiplicative vignette on the glow
 *   itself, and IGN screen-space dithering.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object MusicAmbientGlowShader {

    private const val AGSL_SOURCE = """
        uniform shader uArtwork;
        uniform float2 uResolution;
        uniform float2 uArtSize;
        uniform float4 uCoverRect;
        uniform float uBlurSamples;
        uniform float uMaxRadius;
        uniform float uGlowIntensity;
        uniform float uSatBoost;
        uniform float uVignetteStrength;
        uniform float uWarmth;
        uniform float uFadeCurve;
        uniform float uOpacity;
        uniform float uIsYouTube;
        uniform float uIsImmersive;
        uniform float uIsLandscape;

        const float GOLDEN_ANGLE = 2.3999632;

        float ign(float2 p) {
            float3 magic = float3(0.06711056, 0.00583715, 52.9829189);
            return fract(magic.z * fract(dot(p, magic.xy)));
        }

        float luma(float3 rgb) {
            return dot(rgb, float3(0.2126, 0.7152, 0.0722));
        }

        float3 adjustSaturation(float3 rgb, float amount) {
            float l = luma(rgb);
            return max(float3(l) + (rgb - float3(l)) * amount, float3(0.0));
        }

        float3 applyWarmth(float3 rgb, float amount) {
            float3 gain = float3(1.0 + amount * 0.12, 1.0 + amount * 0.05, 1.0 - amount * 0.15);
            return clamp(rgb * gain, 0.0, 1.0);
        }

        float3 rolloff(float3 c, float k) {
            return c * (1.0 / (1.0 + k * luma(c)));
        }

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;

            // Portrait immersive mode radiates below the artwork fade (35%..100%).
            float immersiveEnv = 1.0;
            if (uIsImmersive > 0.5 && uIsLandscape < 0.5) {
                immersiveEnv = smoothstep(0.35, 0.52, uv.y) * (1.0 - 0.25 * smoothstep(0.82, 1.0, uv.y));
            }
            if (immersiveEnv <= 0.001 || uOpacity <= 0.001) {
                return half4(0.0);
            }

            float2 coverSize = max(uCoverRect.zw - uCoverRect.xy, float2(0.01));
            float2 coverUv = (uv - uCoverRect.xy) / coverSize;
            float2 edgeOrigin = clamp(coverUv, float2(0.0), float2(1.0));
            float edgeDist = length(coverUv - edgeOrigin);

            float reachScale = (uIsYouTube > 0.5)
                ? (uMaxRadius * 4.5 + 0.55)
                : max(uMaxRadius * 2.4, 0.14);
            float dn = clamp(edgeDist / reachScale, 0.0, 1.0);
            if (dn >= 1.0) {
                return half4(0.0);
            }

            float effFadeCurve = (uIsYouTube > 0.5) ? max(uFadeCurve * 0.65, 0.6) : uFadeCurve;
            float edgeFade = pow(1.0 - dn, effFadeCurve * 1.4) * (0.6 + 0.4 * exp(-5.0 * dn)) * immersiveEnv;

            float insetMix = (uIsYouTube > 0.5) ? 0.28 : 0.015;
            float2 sampleOrigin = mix(edgeOrigin, float2(0.5), insetMix);

            float jitter = ign(fragCoord) * 6.2831853;
            float jitterC = cos(jitter);
            float jitterS = sin(jitter);

            float count = clamp(uBlurSamples, 4.0, 12.0);
            float tapMaxR = (uIsYouTube > 0.5) ? min(uMaxRadius * 1.6, 0.45) : uMaxRadius;

            float3 accColor = float3(0.0);
            float accWeight = 0.0;

            for (int i = 0; i < 12; i++) {
                float fi = float(i);
                if (fi >= count) {
                    break;
                }
                float r = sqrt((fi + 0.5) / count) * tapMaxR;
                float theta = (fi + 0.5) * GOLDEN_ANGLE;
                float2 baseTap = float2(cos(theta) * r, sin(theta) * r);
                float2 rotatedOffset = float2(
                    baseTap.x * jitterC - baseTap.y * jitterS,
                    baseTap.x * jitterS + baseTap.y * jitterC
                );
                float2 sampleUv = clamp(sampleOrigin + rotatedOffset, float2(0.01), float2(0.99));
                float3 sampleRgb = uArtwork.eval(sampleUv * uArtSize).rgb;
                float distWeight = pow(1.0 / (1.0 + r * 40.0), uFadeCurve);
                float weight = distWeight * (1.0 + luma(sampleRgb) * 2.0);
                accColor += sampleRgb * weight;
                accWeight += weight;
            }

            float3 ambientRgb = (accColor / max(accWeight, 1e-5)) * uGlowIntensity;
            ambientRgb = adjustSaturation(ambientRgb, uSatBoost);
            ambientRgb = applyWarmth(ambientRgb, uWarmth);
            ambientRgb = rolloff(ambientRgb, 0.55);

            float vigR = length(uv - float2(0.5)) * 2.0;
            float vigGain = mix(1.0, 1.0 - smoothstep(0.1, 1.3, vigR), uVignetteStrength);

            float alpha = clamp(edgeFade * vigGain * uOpacity, 0.0, 1.0);
            float3 finalRgb = clamp(ambientRgb * alpha, 0.0, 1.0);

            // Screen-space IGN dither to dissolve 8-bit OLED banding
            float peak = max(finalRgb.r, max(finalRgb.g, finalRgb.b));
            float ditherAmp = clamp(peak * 255.0, 0.0, 1.0);
            finalRgb = clamp(finalRgb + (ign(fragCoord) - 0.5) * (ditherAmp / 255.0), 0.0, 1.0);

            // Return premultiplied RGBA so dark areas stay pure transparent over the base surface
            return half4(half3(finalRgb), half(alpha));
        }
    """

    fun createBrush(
        bitmap: Bitmap,
        widthPx: Float,
        heightPx: Float,
        config: MusicAmbientConfig,
        isLandscape: Boolean,
        isImmersiveArtwork: Boolean,
    ): ShaderBrush? = runCatching {
        val shader = RuntimeShader(AGSL_SOURCE)
        val artShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val bounds = computeAmbientCoverBounds(isLandscape, isImmersiveArtwork)

        shader.setInputShader("uArtwork", artShader)
        shader.setFloatUniform("uResolution", widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
        shader.setFloatUniform("uArtSize", bitmap.width.toFloat().coerceAtLeast(1f), bitmap.height.toFloat().coerceAtLeast(1f))
        shader.setFloatUniform("uCoverRect", bounds.left, bounds.top, bounds.right, bounds.bottom)
        shader.setFloatUniform("uBlurSamples", config.blurSamples.coerceIn(4, 12).toFloat())
        shader.setFloatUniform("uMaxRadius", config.maxRadius.coerceIn(0.05f, 0.35f))
        shader.setFloatUniform("uGlowIntensity", config.glowIntensity.coerceIn(0.2f, 2.0f))
        shader.setFloatUniform("uSatBoost", config.satBoost.coerceIn(0.0f, 2.0f))
        shader.setFloatUniform("uVignetteStrength", config.vignetteStrength.coerceIn(0.0f, 1.0f))
        shader.setFloatUniform("uWarmth", config.warmth.coerceIn(-1.0f, 1.0f))
        shader.setFloatUniform("uFadeCurve", config.fadeCurve.coerceIn(0.6f, 3.0f))
        shader.setFloatUniform("uOpacity", config.opacity.coerceIn(0.0f, 1.0f))
        shader.setFloatUniform("uIsYouTube", if (config.style == MusicAmbientStyle.YouTube) 1f else 0f)
        shader.setFloatUniform("uIsImmersive", if (isImmersiveArtwork) 1f else 0f)
        shader.setFloatUniform("uIsLandscape", if (isLandscape) 1f else 0f)
        ShaderBrush(shader)
    }.getOrNull()
}
