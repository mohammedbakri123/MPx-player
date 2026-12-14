package com.mpx.player.ui.theme

internal const val LIQUID_GLASS_REFRACT_AGSL = """
uniform shader backdrop;
uniform float2 uSize;
uniform float uOutset;
uniform float uCornerRadius;
uniform float uDensity;
uniform float uRefractionHeight;
uniform float uRefractionAmount;
uniform float uChromaticAberration;
uniform float uSaturation;
uniform float4 uTintColor;
uniform float uIsLight;
uniform float uShowRim;
uniform float uHighlightStrength;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float2 center = halfSize + float2(uOutset);
    float2 p = fragCoord - center;
    float radius = clamp(uCornerRadius, 0.0, min(halfSize.x, halfSize.y));

    float dist = sdRoundBox(p, halfSize, radius);
    float coverage = 1.0 - smoothstep(-0.6, 0.4, dist);
    if (coverage <= 0.001) {
        return half4(0.0);
    }

    float eps = 1.0;
    float nx = sdRoundBox(p + float2(eps, 0.0), halfSize, radius)
             - sdRoundBox(p - float2(eps, 0.0), halfSize, radius);
    float ny = sdRoundBox(p + float2(0.0, eps), halfSize, radius)
             - sdRoundBox(p - float2(0.0, eps), halfSize, radius);
    float2 n = normalize(float2(nx, ny) + float2(0.0001));

    float depth = max(-dist, 0.0);
    float lensH = max(min(uRefractionHeight, min(halfSize.x, halfSize.y) * 0.85), 1.0);
    float t = clamp(depth / lensH, 0.0, 1.0);
    float edgeFactor = 1.0 - t;

    // Circular-bevel optical refraction profile: steep light bending along the curved edge,
    // relaxing smoothly to undistorted transparency across the flat interior.
    float dome = sqrt(max(1.0 - edgeFactor * edgeFactor, 0.04));
    float bevelBend = pow(max(edgeFactor, 0.0001), 1.55) / max(dome, 0.25);
    float centerBow = (1.0 - smoothstep(0.0, min(halfSize.x, halfSize.y), depth)) * 0.08;
    float maxOffset = max(uOutset * 0.90, 0.0);
    float2 refractDir = -n * clamp(bevelBend * uRefractionAmount * 0.44, 0.0, maxOffset)
                      - p * clamp(centerBow * (uRefractionAmount / max(lensH, 1.0)) * 0.07, 0.0, maxOffset * 0.35);

    half3 refracted;
    if (uChromaticAberration > 0.5 && edgeFactor > 0.01 && uRefractionAmount > 0.5) {
        half rVal = backdrop.eval(fragCoord + refractDir * 0.84).r;
        half gVal = backdrop.eval(fragCoord + refractDir * 1.00).g;
        half bVal = backdrop.eval(fragCoord + refractDir * 1.18).b;
        refracted = half3(rVal, gVal, bVal);
    } else {
        refracted = backdrop.eval(fragCoord + refractDir).rgb;
    }

    // Vibrancy keeps refracted highlights vivid rather than desaturated grey.
    half luma = dot(refracted, half3(0.2126, 0.7152, 0.0722));
    refracted = clamp(mix(half3(luma), refracted, half(uSaturation)), 0.0, 1.0);

    // Smoked/frosted glass body tint without washing dark backgrounds into flat grey.
    half3 glassColor = mix(refracted, uTintColor.rgb, half(uTintColor.a));

    // Physics-based Fresnel specular rim + subtle bottom internal caustic bounce.
    float dirDot = max(dot(n, float2(-0.35, -0.94)), 0.0);
    float topRim = 0.14 + 0.86 * pow(dirDot, 0.85);
    float bottomBounce = pow(max(n.y, 0.0), 1.8) * 0.40;
    float depthDp = depth / max(uDensity, 1.0);
    float innerBevelGlow = exp(-depthDp * 0.30) * 0.20;
    float specularPeak = exp(-pow((depthDp - 0.50) / 0.72, 2.0));

    float lightWeight = (topRim + bottomBounce) * uHighlightStrength;
    half3 highlightTint = mix(half3(0.86, 0.93, 1.0), half3(1.0), half(uIsLight));
    half rimLight = half(uShowRim * specularPeak * lightWeight * mix(0.36, 0.68, uIsLight));
    half bevelLight = half(innerBevelGlow * lightWeight * mix(0.26, 0.40, uIsLight));

    glassColor = clamp(glassColor + highlightTint * (rimLight + bevelLight), 0.0, 1.0);
    return half4(glassColor * half(coverage), half(coverage));
}
"""

internal const val LIQUID_GLASS_FALLBACK_AGSL = """
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uDensity;
uniform float uIsLight;
uniform float uShowRim;
uniform float uTintAlpha;
uniform float uHighlightStrength;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float radius = clamp(uCornerRadius, 0.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float dist = sdRoundBox(p, halfSize, radius);
    if (dist > 0.5) {
        return half4(0.0);
    }

    float eps = 1.0;
    float nx = sdRoundBox(p + float2(eps, 0.0), halfSize, radius)
             - sdRoundBox(p - float2(eps, 0.0), halfSize, radius);
    float ny = sdRoundBox(p + float2(0.0, eps), halfSize, radius)
             - sdRoundBox(p - float2(0.0, eps), halfSize, radius);
    float2 n = normalize(float2(nx, ny) + float2(0.0001));

    float depthDp = max(-dist, 0.0) / max(uDensity, 1.0);
    float dirDot = max(dot(n, float2(-0.35, -0.94)), 0.0);
    float topRim = 0.14 + 0.86 * pow(dirDot, 0.85);
    float bottomBounce = pow(max(n.y, 0.0), 1.8) * 0.40;
    float innerBevelGlow = exp(-depthDp * 0.30) * 0.22;
    float specularPeak = exp(-pow((depthDp - 0.50) / 0.72, 2.0));

    half3 darkBase = half3(0.038, 0.052, 0.088);
    half3 lightBase = half3(0.955, 0.968, 0.992);
    half3 baseColor = mix(darkBase, lightBase, half(uIsLight));

    float lightWeight = (topRim + bottomBounce) * uHighlightStrength;
    half3 highlightTint = mix(half3(0.86, 0.93, 1.0), half3(1.0), half(uIsLight));
    float rim = uShowRim * specularPeak * lightWeight * mix(0.36, 0.65, uIsLight);
    float bevel = innerBevelGlow * lightWeight * mix(0.24, 0.38, uIsLight);

    float alpha = clamp(uTintAlpha + rim * 0.75 + bevel * 0.5, 0.0, 0.94);
    half3 rgb = baseColor * half(uTintAlpha) + highlightTint * half(rim + bevel);
    rgb = min(rgb, half3(alpha));
    return half4(rgb, half(alpha));
}
"""
