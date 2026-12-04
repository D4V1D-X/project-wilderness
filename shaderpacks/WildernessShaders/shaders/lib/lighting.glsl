// Shadows and light colours shared by the deferred and forward passes.
// Caller must declare gbufferModelViewInverse and include settings/common/sky first.

uniform sampler2DShadow shadowtex0;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;
uniform vec3 sunPosition;
uniform vec3 moonPosition;
uniform vec3 shadowLightPosition;
uniform float rainStrength;
uniform float wetness;
uniform ivec2 eyeBrightnessSmooth;

vec3 worldSunDir() { return normalize(mat3(gbufferModelViewInverse) * sunPosition); }
vec3 worldMoonDir() { return normalize(mat3(gbufferModelViewInverse) * moonPosition); }
vec3 worldLightDir() { return normalize(mat3(gbufferModelViewInverse) * shadowLightPosition); }

// Colour of whichever body (sun or moon) is currently casting shadows.
vec3 directLightColor() {
    vec3 s = worldSunDir();
    return s.y > -0.03 ? sunlightColor(s, rainStrength) : moonlightColor(worldMoonDir(), rainStrength);
}

vec3 skyAmbientColor() {
    vec3 s = worldSunDir();
    vec3 up = atmosphere(vec3(0.0, 1.0, 0.0), s, rainStrength);
    vec3 side = atmosphere(normalize(vec3(0.3, 0.25, 0.9)), s, rainStrength);
    vec3 night = vec3(0.02, 0.03, 0.06) * NIGHT_BRIGHTNESS;
    vec3 amb = up * 0.45 + side * 0.4 + night;
    // skylight scattered through foliage loses most of its blue: keep ambient fairly neutral
    amb = mix(amb, vec3(luma(amb)) * vec3(1.0, 1.02, 0.95), 0.4);
    return amb * SKY_AMBIENT;
}

vec3 blockLightColor(float lm) {
    float b = pow(lm, 3.2) * 2.4 + pow(lm, 12.0) * 2.5;
    return vec3(1.0, 0.56, 0.26) * b * BLOCKLIGHT_INTENSITY;
}

vec2 vogelDisk(int i, int n, float phi) {
    float r = sqrt((float(i) + 0.5) / float(n));
    float theta = float(i) * 2.39996323 + phi;
    return r * vec2(cos(theta), sin(theta));
}

// Soft filtered shadow lookup. playerPos is camera-relative world space.
float sampleShadow(vec3 playerPos, vec3 worldNormal, float dither, float extraSoftness) {
    float dist = length(playerPos);
    if (dist > shadowDistance) return 1.0;
    vec3 lightDir = worldLightDir();
    float nl = dot(worldNormal, lightDir);
    // normal offset bias grows with distance and grazing angles
    vec3 p = playerPos + worldNormal * (0.03 + dist * 0.0022) * (1.0 + (1.0 - abs(nl)) * 1.5);
    vec4 sv = shadowModelView * vec4(p, 1.0);
    vec4 clip = shadowProjection * sv;
    float distortion = shadowDistortionFactor(clip.xy);
    vec3 sp = distortShadow(clip.xyz) * 0.5 + 0.5;
    if (any(lessThan(sp.xy, vec2(0.0))) || any(greaterThan(sp.xy, vec2(1.0)))) return 1.0;
    float texel = 1.0 / float(shadowMapResolution);
    float radius = texel * (1.2 + extraSoftness) * SHADOW_SOFTNESS / max(distortion, 0.2) * 0.5;
    float bias = 0.00008 / max(distortion, 0.1);
    float sum = 0.0;
    float phi = dither * TAU;
    for (int i = 0; i < SHADOW_FILTER_SAMPLES; i++) {
        vec2 o = vogelDisk(i, SHADOW_FILTER_SAMPLES, phi) * radius;
        sum += texture(shadowtex0, vec3(sp.xy + o, sp.z - bias));
    }
    float s = sum / float(SHADOW_FILTER_SAMPLES);
    // fade out at the edge of the shadow distance
    return mix(s, 1.0, smoothstep(shadowDistance * 0.85, shadowDistance, dist));
}

// Henyey-Greenstein phase function
float phaseHG(float cosTheta, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (4.0 * PI * pow(1.0 + g2 - 2.0 * g * cosTheta, 1.5));
}

float ggxSpecular(vec3 n, vec3 v, vec3 l, float roughness, float f0) {
    vec3 h = normalize(v + l);
    float nh = max(dot(n, h), 0.0);
    float nl = max(dot(n, l), 0.0);
    float nv = max(dot(n, v), 1e-3);
    float a = max(roughness * roughness, 0.002);
    float a2 = a * a;
    float d = a2 / (PI * sq(nh * nh * (a2 - 1.0) + 1.0));
    float k = a * 0.5;
    float g = (nl / (nl * (1.0 - k) + k)) * (nv / (nv * (1.0 - k) + k));
    float f = f0 + (1.0 - f0) * pow(1.0 - max(dot(h, v), 0.0), 5.0);
    return d * g * f / max(4.0 * nl * nv, 1e-3) * nl;
}

// Simple forward lighting used by translucent / particle passes drawn after the deferred pass.
vec3 forwardLight(vec3 albedo, vec3 viewPos, vec3 viewNormal, vec2 lm, float dither) {
    vec3 playerPos = mat3(gbufferModelViewInverse) * viewPos + gbufferModelViewInverse[3].xyz;
    vec3 wn = normalize(mat3(gbufferModelViewInverse) * viewNormal);
    vec3 ld = worldLightDir();
    float nl = max(dot(wn, ld), 0.0) * 0.7 + 0.3;
    float sh = sampleShadow(playerPos, wn, dither, 1.0);
    vec3 direct = directLightColor() * nl * sh * smoothstep(0.0, 0.3, lm.y + 0.1);
    vec3 amb = skyAmbientColor() * pow(lm.y, 2.0) + blockLightColor(lm.x) + vec3(0.004);
    return albedo * (direct + amb);
}
