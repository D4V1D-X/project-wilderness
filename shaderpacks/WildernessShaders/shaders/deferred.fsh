#version 330 compatibility
// Deferred lighting of all opaque geometry + sky.

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float viewWidth;
uniform float viewHeight;
uniform float near;
uniform float far;
uniform int isEyeInWater;

#include "/lib/sky.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D colortex2;
uniform sampler2D colortex3;
uniform sampler2D depthtex0;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;

/*
const int colortex0Format = RGBA16F;
const int colortex1Format = RGBA16;
const int colortex2Format = RGBA8;
const int colortex3Format = RGBA8;
const bool colortex0Clear = true;
const vec4 colortex0ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const bool colortex2Clear = true;
const vec4 colortex2ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
*/

vec3 viewFromDepth(vec2 uv, float depth) {
    return projectAndDivide(gbufferProjectionInverse, vec3(uv, depth) * 2.0 - 1.0);
}

vec2 viewToScreen(vec3 v) {
    vec3 s = projectAndDivide(gbufferProjection, v);
    return s.xy * 0.5 + 0.5;
}

float ssao(vec3 viewPos, vec3 n, float dither) {
#ifdef SSAO
    float occ = 0.0;
    float radius = 0.6;
    for (int i = 0; i < SSAO_SAMPLES; i++) {
        vec2 d = vogelDisk(i, SSAO_SAMPLES, dither * TAU);
        // hemisphere sample oriented around the normal
        vec3 t = normalize(cross(n, abs(n.y) < 0.9 ? vec3(0, 1, 0) : vec3(1, 0, 0)));
        vec3 b = cross(n, t);
        float h = fract(dither + float(i) * 0.618);
        vec3 s = viewPos + (t * d.x + b * d.y + n * (0.15 + h * 0.85)) * radius;
        vec2 uv = viewToScreen(s);
        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) continue;
        float sd = texture(depthtex0, uv).r;
        vec3 sp = viewFromDepth(uv, sd);
        float diff = sp.z - s.z;
        occ += step(0.02, diff) * smoothstep(1.5, 0.0, abs(sp.z - viewPos.z));
    }
    return 1.0 - occ / float(SSAO_SAMPLES) * 0.85;
#else
    return 1.0;
#endif
}

float contactShadow(vec3 viewPos, vec3 lightView, float dither) {
#ifdef CONTACT_SHADOWS
    vec3 p = viewPos;
    vec3 step_ = lightView * (0.35 / 8.0);
    p += step_ * dither;
    for (int i = 0; i < 8; i++) {
        p += step_;
        vec2 uv = viewToScreen(p);
        if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return 1.0;
        vec3 sp = viewFromDepth(uv, texture(depthtex0, uv).r);
        float d = sp.z - p.z;
        if (d > 0.01 && d < 0.3) return 0.25;
    }
#endif
    return 1.0;
}

void main() {
    float depth = texture(depthtex0, texcoord).r;
    vec4 c0 = texture(colortex0, texcoord);
    vec3 viewPos = viewFromDepth(texcoord, depth);
    vec3 viewDir = normalize(viewPos);
    vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
    vec3 sunDir = worldSunDir();
    vec3 moonDir = worldMoonDir();

    if (depth >= 1.0) {
        // sky: analytic atmosphere + vanilla moon (written by skytextured)
        vec3 sky = fullSky(worldDir, sunDir, moonDir, rainStrength, frameTimeCounter);
        outColor = vec4(sky + c0.rgb, 1.0);
        return;
    }

    vec4 c2 = texture(colortex2, texcoord);
    int material = int(c2.b * 255.0 + 0.5);
    if (material == MAT_PRELIT) {
        outColor = c0;
        return;
    }
    vec4 c1 = texture(colortex1, texcoord);
    vec4 spec = texture(colortex3, texcoord);
    vec3 albedo = toLinear(c0.rgb);
    vec3 n = decodeNormal(c1.xy);
    bool flatLit = c1.z > 0.5;
    vec2 lm = c2.xy;
    float ao = c2.a;
    float dither = ign(gl_FragCoord.xy);

    vec3 playerPos = mat3(gbufferModelViewInverse) * viewPos + gbufferModelViewInverse[3].xyz;
    vec3 wn = normalize(mat3(gbufferModelViewInverse) * n);
    vec3 lightDir = worldLightDir();
    vec3 lightView = normalize(shadowLightPosition);

    float smoothness = spec.r;
    float f0 = spec.g * 255.0 < 229.5 ? spec.g : 0.5;
    float sssAmount = spec.b * 255.0 > 64.5 ? (spec.b * 255.0 - 65.0) / 190.0 : 0.0;
    if (material == MAT_FOLIAGE || material == MAT_PLANT) sssAmount = max(sssAmount, 0.6);
    f0 = max(f0, 0.02);

    // ---- rain: darker, glossier surfaces and puddles on exposed flat ground ----
#ifdef WET_SURFACES
    float exposure = smoothstep(0.85, 0.97, lm.y);
    float wet = wetness * exposure;
    if (wet > 0.001 && material != MAT_FOLIAGE && material != MAT_PLANT) {
        vec3 wp = playerPos + cameraPosition;
        float puddle = smoothstep(0.55, 0.75, fbm2(wp.xz * 0.12, 3)) * smoothstep(0.9, 0.99, wn.y) * PUDDLES;
        float porosity = spec.b * 255.0 < 64.5 ? spec.b * 4.0 : 0.0;
        albedo *= mix(1.0, mix(0.85, 0.55, porosity), wet);
        smoothness = mix(smoothness, 0.75, wet * 0.6);
        smoothness = mix(smoothness, 0.97, wet * puddle);
        f0 = mix(f0, 0.02, wet * puddle);
        if (puddle * wet > 0.2) { wn = normalize(mix(wn, vec3(0, 1, 0), puddle * wet)); n = normalize(mat3(gbufferModelView) * wn); }
    }
#endif

    // ---- direct light ----
    float nl = dot(wn, lightDir);
    float lambert = flatLit ? (0.55 + 0.45 * max(nl, 0.0)) : max(nl, 0.0);
    float shadow = 0.0;
    if (lambert > 0.0 || sssAmount > 0.0) {
        shadow = sampleShadow(playerPos, flatLit ? vec3(0, 1, 0) : wn, dither, sssAmount > 0.0 ? 1.5 : 0.0);
        if (lambert > 0.0 && material != MAT_HAND && !flatLit) shadow *= contactShadow(viewPos, lightView, dither);
    }
    // skylight-starved places (caves, under dense roofs) get no sun even outside shadow range
    float skyAccess = smoothstep(0.05, 0.45, lm.y);
    vec3 lightCol = directLightColor();
    vec3 direct = lightCol * lambert * shadow * skyAccess;

#ifdef SUBSURFACE_SCATTERING
    if (sssAmount > 0.0) {
        float back = phaseHG(dot(-viewDir, -lightView), 0.55) * 4.0;
        direct += lightCol * albedo * shadow * skyAccess * sssAmount * (0.25 + back) * 0.8;
    }
#endif

    // ---- indirect ----
    float occlusion = ao * ssao(viewPos, n, dither);
    vec3 skyAmb = skyAmbientColor() * pow(lm.y, flatLit ? 1.5 : 2.0) * (flatLit ? 1.0 : (0.75 + 0.25 * wn.y));
    // forest bounce: green-tinted fill under canopy during the day
    skyAmb += vec3(0.10, 0.13, 0.06) * smoothstep(0.05, 0.4, lm.y) * smoothstep(0.0, 0.3, sunDir.y) * (1.0 - lm.y * 0.7) * (1.0 - rainStrength * 0.5);
    // light bounced and filtered down through a closed canopy: forests are dim, never pitch black by day
    float dayAmt = smoothstep(-0.05, 0.25, sunDir.y) * (1.0 - rainStrength * 0.4);
    skyAmb += vec3(0.055, 0.065, 0.045) * dayAmt * smoothstep(0.0, 0.25, lm.y);
    vec3 block = blockLightColor(lm.x);
    vec3 minLight = vec3(0.0035, 0.004, 0.005) * (isEyeInWater == 1 ? 2.0 : 1.0);
    vec3 indirect = (skyAmb + block + minLight) * occlusion;

    vec3 color = albedo * (direct + indirect);

    // ---- specular ----
    float roughness = pow(1.0 - smoothness, 2.0);
    vec3 v = -viewDir;
    float specSun = ggxSpecular(n, v, lightView, max(roughness, 0.05), f0);
    color += lightCol * specSun * shadow * skyAccess;
    // sky reflection approximation for glossy surfaces (SSR refines water/puddles in composite)
    if (smoothness > 0.5) {
        vec3 r = reflect(worldDir, wn);
        float fres = f0 + (1.0 - f0) * pow(1.0 - max(dot(n, v), 0.0), 5.0);
        vec3 skyRef = atmosphere(r, sunDir, rainStrength) * pow(lm.y, 3.0);
        color = mix(color, skyRef, fres * smoothstep(0.5, 1.0, smoothness));
    }

    if (material == MAT_EMISSIVE) {
        float glow = smoothstep(0.45, 0.9, luma(albedo) * 2.0);
        color = max(color, albedo * (1.5 + glow * 6.0));
    }

    outColor = vec4(color, 1.0);
}
