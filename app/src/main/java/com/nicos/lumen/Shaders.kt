package com.nicos.lumen

/**
 * AGSL shaders. They all share ONE light model ([LIGHT_FN]) so the exact same
 * falloff that lights the scene also decides where the scene goes out of focus.
 *
 *   lit  -> sharp
 *   dark -> blurred (via BlurRadiusSpec.shader, Compose 1.13)
 */
private const val LIGHT_FN = """
float lightAt(float2 p) {
    float d = distance(p, lightPos) / reach;
    return intensity / (1.0 + 3.0 * d * d);
}
"""

/**
 * Blur mask for BlurRadiusSpec.shader: the alpha channel is the 0..1 blur amount.
 * Darkness = blur. "caustic" adds rings that ripple out from the light, so the
 * focus plane itself breathes.
 */
const val BLUR_MASK_SHADER = """
uniform float2 lightPos;
uniform float reach;
uniform float intensity;
uniform float time;
uniform float caustic;
$LIGHT_FN
half4 main(float2 p) {
    float l = clamp(lightAt(p), 0.0, 1.0);
    float dark = 1.0 - smoothstep(0.18, 0.85, l);
    float d = distance(p, lightPos);
    float wave = 0.5 + 0.5 * sin(d * 0.045 - time * 3.0);
    float m = mix(dark, dark * (0.45 + 0.55 * wave), caustic);
    return half4(0.0, 0.0, 0.0, half(clamp(m, 0.0, 1.0)));
}
"""

/** Ambient darkness drawn over the scene: black, thinned out where the light reaches. */
const val DARKNESS_SHADER = """
uniform float2 lightPos;
uniform float reach;
uniform float intensity;
uniform float ambient;
$LIGHT_FN
half4 main(float2 p) {
    float l = clamp(lightAt(p), 0.0, 1.0);
    float a = ambient * (1.0 - l);
    return half4(0.0, 0.0, 0.0, half(a));
}
"""

/** Additive bloom: hot white core, coloured halo and slowly turning god-rays. */
const val GLOW_SHADER = """
uniform float2 lightPos;
uniform float reach;
uniform float intensity;
uniform float time;
uniform float3 color;
$LIGHT_FN
half4 main(float2 p) {
    float2 v = p - lightPos;
    float d = length(v);
    float s = reach * 0.07;
    float core = exp(-(d * d) / (2.0 * s * s));
    float halo = lightAt(p);
    float ang = atan(v.y, v.x);
    float rays = 0.5 + 0.5 * sin(ang * 9.0 + time * 0.7) * sin(ang * 5.0 - time * 0.45);
    float rayFall = exp(-d / (reach * 0.9));
    float g = core * 1.2 + halo * 0.16 + rays * rayFall * 0.22 * intensity;
    g = clamp(g, 0.0, 1.0);
    float3 c = mix(color, float3(1.0), clamp(core, 0.0, 1.0)) * g;
    return half4(half3(c), half(g));
}
"""

/**
 * Rim light for a card edge: the edge whose outward normal faces the light glows,
 * the far edge stays dark. Stroked along the card's outline.
 */
const val RIM_SHADER = """
uniform float2 size;
uniform float2 lightLocal;
uniform float reach;
uniform float strength;
uniform float3 color;
half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 q = (p - c) / max(size, float2(1.0));
    float2 n = normalize(q + float2(0.0001));
    float2 L = normalize(lightLocal - p + float2(0.0001));
    float ndl = max(dot(n, L), 0.0);
    float spec = pow(ndl, 5.0);
    float d = distance(p, lightLocal) / reach;
    float fall = 1.0 / (1.0 + 3.0 * d * d);
    float v = (0.10 + 1.4 * spec) * fall * strength;
    float3 col = mix(color, float3(1.0), spec * 0.5) * v;
    return half4(half3(col), half(clamp(v, 0.0, 1.0)));
}
"""

/** Slowly shifting iridescent edge for the frosted settings sheet (Modifier.border + ShaderBrush). */
const val IRIDESCENT_SHADER = """
uniform float2 size;
half4 main(float2 p) {
    float2 uv = p / size;
    float t = uv.x * 2.2 + uv.y * 1.3;
    float3 c = 0.55 + 0.45 * cos(6.2831 * (t + float3(0.0, 0.33, 0.67)));
    float a = 0.35 + 0.45 * smoothstep(0.0, 1.0, 1.0 - uv.y);
    return half4(half3(c * a), half(a));
}
"""