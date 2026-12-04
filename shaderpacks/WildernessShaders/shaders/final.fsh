#version 330 compatibility
// Bloom, automatic exposure, filmic tonemapping and colour grading.

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform sampler2D colortex0;
uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform ivec2 eyeBrightnessSmooth;
uniform float viewWidth;
uniform float viewHeight;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform float nightVision;
uniform float blindness;

in vec2 texcoord;

/*
const bool colortex0MipmapEnabled = true;
*/

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;

vec3 acesFilm(vec3 x) {
    const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
    return saturate((x * (a * x + b)) / (x * (c * x + d) + e));
}

void main() {
    vec3 color = texture(colortex0, texcoord).rgb;

#ifdef BLOOM
    vec3 bloom = vec3(0.0);
    float w = 0.0;
    for (int i = 2; i <= 6; i++) {
        float lod = float(i);
        float wi = 1.0 / (lod - 1.0);
        bloom += textureLod(colortex0, texcoord, lod).rgb * wi;
        w += wi;
    }
    bloom /= w;
    bloom = max(bloom - 0.6, 0.0);
    color += bloom * BLOOM_STRENGTH * 0.35;
#endif

    // ---- exposure ----
    vec3 sunDir = normalize(mat3(gbufferModelViewInverse) * sunPosition);
    float day = smoothstep(-0.1, 0.25, sunDir.y);
    float exposure = EXPOSURE;
#ifdef AUTO_EXPOSURE
    float eyeSky = float(eyeBrightnessSmooth.y) / 240.0;
    // under a dense canopy or indoors the eye adapts, but never fully - forests stay moody
    float adapt = mix(1.0, 2.8, pow(1.0 - eyeSky, 1.5) * day);
    float nightAdapt = mix(1.8, 1.0, day);
    exposure *= adapt * nightAdapt;
#endif
    exposure *= 1.0 + nightVision * 3.0;
    exposure *= 1.0 - blindness * 0.9;
    color *= exposure * 0.78;

    // ---- colour temperature & tonemap ----
    color *= vec3(1.0 + COLOR_TEMPERATURE * 0.08, 1.0, 1.0 - COLOR_TEMPERATURE * 0.08);
    color = acesFilm(color);

    // ---- grading ----
    float l = luma(color);
    color = mix(vec3(l), color, SATURATION * mix(1.0, 0.8, rainStrength));
    color = (color - 0.5) * CONTRAST + 0.5;
    // gentle split toning: cool shadows, warm highlights
    color += (vec3(-0.01, 0.0, 0.015) * (1.0 - l) + vec3(0.012, 0.006, -0.01) * l) * 0.8;

    // vignette
    vec2 d = texcoord - 0.5;
    color *= 1.0 - dot(d, d) * VIGNETTE * 1.6;

    color = toSRGB(saturate(color));
    if (FILM_GRAIN > 0.0) {
        color += (hash12(gl_FragCoord.xy + fract(frameTimeCounter) * 100.0) - 0.5) * FILM_GRAIN;
    }
    // dither to avoid banding in fog and sky gradients
    color += (ign(gl_FragCoord.xy) - 0.5) / 255.0;
    outColor = vec4(color, 1.0);
}
