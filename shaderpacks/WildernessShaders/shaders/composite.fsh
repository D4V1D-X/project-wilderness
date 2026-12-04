#version 330 compatibility
// Screen-space reflections (water / puddles), volumetric sunlight shafts, atmospheric and
// height fog, rain haze, and underwater fog.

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
uniform float far;
uniform int isEyeInWater;
uniform int worldTime;

#include "/lib/sky.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D colortex2;
uniform sampler2D depthtex0;
uniform sampler2D depthtex1;

in vec2 texcoord;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;

vec3 viewFromDepth(vec2 uv, float depth) {
    return projectAndDivide(gbufferProjectionInverse, vec3(uv, depth) * 2.0 - 1.0);
}

vec3 viewToScreen3(vec3 v) {
    return projectAndDivide(gbufferProjection, v) * 0.5 + 0.5;
}

// returns hit uv in xy, confidence in z
vec3 raymarchSSR(vec3 origin, vec3 dir, float dither) {
#ifdef SSR
    float stepLen = 0.6;
    vec3 p = origin + dir * stepLen * dither;
    for (int i = 0; i < SSR_STEPS; i++) {
        p += dir * stepLen;
        stepLen *= 1.25;
        vec3 s = viewToScreen3(p);
        if (any(lessThan(s.xy, vec2(0.0))) || any(greaterThan(s.xy, vec2(1.0))) || p.z > 0.0) break;
        float d = texture(depthtex1, s.xy).r;
        if (d >= 1.0) continue;
        vec3 sp = viewFromDepth(s.xy, d);
        float diff = sp.z - p.z;
        if (diff > 0.0 && diff < stepLen * 1.5 + 0.5) {
            // refine with a short binary search
            vec3 a = p - dir * stepLen;
            vec3 b = p;
            for (int k = 0; k < 5; k++) {
                vec3 m = (a + b) * 0.5;
                vec3 ms = viewToScreen3(m);
                vec3 mp = viewFromDepth(ms.xy, texture(depthtex1, ms.xy).r);
                if (mp.z - m.z > 0.0) b = m; else a = m;
            }
            vec3 hs = viewToScreen3(b);
            vec2 edge = smoothstep(vec2(0.0), vec2(0.08), hs.xy) * smoothstep(vec2(1.0), vec2(0.92), hs.xy);
            return vec3(hs.xy, edge.x * edge.y);
        }
    }
#endif
    return vec3(0.0);
}

float fogDensityAt(float worldY, float morning, float rain) {
    float base = 0.0018 * FOG_DENSITY * (1.0 + rain * 5.0 + morning * 6.0 * MORNING_FOG);
    float h = exp(-max(worldY - 62.0, 0.0) / mix(45.0, 22.0, morning));
    return base * (0.25 + 0.75 * h);
}

void main() {
    vec3 color = texture(colortex0, texcoord).rgb;
    float depth0 = texture(depthtex0, texcoord).r;
    vec3 viewPos = viewFromDepth(texcoord, depth0);
    vec3 viewDir = normalize(viewPos);
    vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
    vec3 sunDir = worldSunDir();
    vec3 lightDir = worldLightDir();
    float dither = ign(gl_FragCoord.xy);
    bool isSky = depth0 >= 1.0;
    float dist = isSky ? far * 1.5 : length(viewPos);

    vec4 c2 = texture(colortex2, texcoord);
    int material = int(c2.b * 255.0 + 0.5);

    // ---- screen-space reflections on water ----
    if (material == MAT_WATER && isEyeInWater == 0) {
        vec3 n = decodeNormal(texture(colortex1, texcoord).xy);
        vec3 r = reflect(viewDir, n);
        vec3 hit = raymarchSSR(viewPos, r, dither);
        if (hit.z > 0.0) {
            vec3 refl = texture(colortex0, hit.xy).rgb;
            color = mix(color, refl, c2.a * hit.z * 0.95);
        }
    }

    // time of day helpers
    float t = float(worldTime);
    float morning = (smoothstep(22000.0, 23500.0, t) + (1.0 - smoothstep(0.0, 2500.0, t))) * (t > 22000.0 || t < 2500.0 ? 1.0 : 0.0);
    morning = clamp(morning, 0.0, 1.0);
    float eyeSky = float(eyeBrightnessSmooth.y) / 240.0;

    if (isEyeInWater == 1) {
        // ---- underwater ----
        vec3 amb = skyAmbientColor() * (0.3 + 0.7 * eyeSky) + directLightColor() * 0.08;
        vec3 waterFog = vec3(0.02, 0.09, 0.10) * amb;
        float tr = exp(-dist * 0.075);
        color = mix(waterFog, color * vec3(0.7, 0.92, 0.95), tr);
        outColor = vec4(color, 1.0);
        return;
    }
    if (isEyeInWater == 2) {
        color = mix(vec3(1.2, 0.35, 0.05), color, exp(-dist * 0.8));
        outColor = vec4(color, 1.0);
        return;
    }

    vec3 lightCol = directLightColor();
    vec3 playerEnd = worldDir * min(dist, far);

    // ---- volumetric light (sun shafts through the canopy) ----
#if VOLUMETRIC_LIGHT_STEPS > 0
    {
        float vlLen = min(dist, shadowDistance * 0.8);
        float stepSize = vlLen / float(VOLUMETRIC_LIGHT_STEPS);
        float scatter = 0.0;
        float optical = 0.0;
        for (int i = 0; i < VOLUMETRIC_LIGHT_STEPS; i++) {
            float ti = (float(i) + dither) / float(VOLUMETRIC_LIGHT_STEPS);
            ti *= ti; // more samples close to the camera
            vec3 p = worldDir * vlLen * ti;
            float dens = fogDensityAt(p.y + cameraPosition.y, morning, rainStrength) * 2.2 + 0.0006;
            vec4 sv = shadowModelView * vec4(p, 1.0);
            vec3 sp = distortShadow((shadowProjection * sv).xyz) * 0.5 + 0.5;
            float vis = texture(shadowtex0, vec3(sp.xy, sp.z - 0.0002));
            scatter += vis * dens * exp(-optical);
            optical += dens * stepSize;
        }
        scatter *= stepSize;
        float cosT = dot(worldDir, lightDir);
        float phase = phaseHG(cosT, 0.72) * 0.75 + phaseHG(cosT, -0.2) * 0.25;
        vec3 vl = lightCol * scatter * phase * 4.0 * VL_STRENGTH * smoothstep(0.1, 0.5, eyeSky);
        color += vl;
    }
#endif

    // ---- distance & height fog (aerial perspective) ----
    {
        float midY = cameraPosition.y + playerEnd.y * 0.5;
        float dens = fogDensityAt(midY, morning, rainStrength);
        float fogDist = isSky ? far * 0.35 : dist;
        float tr = exp(-dens * fogDist);
        vec3 horizonDir = normalize(vec3(worldDir.x, max(worldDir.y, 0.0) * 0.4 + 0.03, worldDir.z));
        vec3 fogCol = atmosphere(horizonDir, sunDir, rainStrength) * 0.85;
        fogCol += lightCol * phaseHG(dot(worldDir, lightDir), 0.6) * 0.4;
        // fog inside a dark forest is darker - it isn't lit by the open sky
        fogCol *= mix(0.3, 1.0, eyeSky);
        if (isSky) tr = mix(tr, 1.0, smoothstep(0.0, 0.25, worldDir.y));
        color = mix(fogCol, color, tr);
        // rain haze softens distant terrain
        color = mix(color, fogCol, rainStrength * (1.0 - exp(-dist * 0.012)) * 0.6 * (isSky ? 0.0 : 1.0));
    }

    outColor = vec4(color, 1.0);
}
