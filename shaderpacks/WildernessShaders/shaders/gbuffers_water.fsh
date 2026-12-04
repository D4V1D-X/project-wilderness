#version 330 compatibility
// Water and other translucent blocks. Water: animated wave normals, Fresnel sky reflection,
// sun glints and depth-tinted transparency. Composite adds screen-space reflections on top.
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform int isEyeInWater;

#include "/lib/sky.glsl"
#include "/lib/lighting.glsl"
#include "/lib/wave.glsl"

uniform sampler2D gtexture;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 glcolor;
in vec3 viewPos;
in vec3 worldPos;
in vec3 viewNormal;
flat in int isWater;

/* RENDERTARGETS: 0,1,2 */
layout(location = 0) out vec4 outColor;
layout(location = 1) out vec4 outNormal;
layout(location = 2) out vec4 outLight;

void main() {
    float dither = ign(gl_FragCoord.xy);
    vec3 viewDir = normalize(viewPos);
    vec3 worldDir = normalize(mat3(gbufferModelViewInverse) * viewDir);
    if (isWater == 1) {
        vec3 wn = vec3(0.0, 1.0, 0.0);
        vec3 geomN = normalize(mat3(gbufferModelViewInverse) * viewNormal);
        if (geomN.y > 0.5) {
            wn = waterNormal(worldPos.xz, frameTimeCounter);
            // rain ripples
            if (rainStrength > 0.01) {
                vec2 cell = floor(worldPos.xz * 3.0);
                float t = fract(frameTimeCounter * 0.8 + hash12(cell));
                vec2 center = cell + vec2(hash12(cell + 7.1), hash12(cell + 3.3));
                float d = length(worldPos.xz * 3.0 - center);
                float ring = sin((d - t * 1.2) * 25.0) * smoothstep(0.5, 0.0, abs(d - t * 1.2)) * (1.0 - t);
                wn = normalize(wn + vec3(ring, 0.0, ring) * 0.15 * rainStrength);
            }
        } else {
            wn = geomN;
        }
        if (isEyeInWater == 1) wn = -wn;
        vec3 n = normalize(mat3(gbufferModelView) * wn);
        float nv = max(dot(n, -viewDir), 0.0);
        float fresnel = 0.02 + 0.98 * pow(1.0 - nv, 5.0) * 0.85;

        vec3 sunDir = worldSunDir();
        vec3 r = reflect(worldDir, wn);
        vec3 sky = atmosphere(r, sunDir, rainStrength) * smoothstep(0.0, 0.8, lmcoord.y) * 0.7;
        vec4 cl = clouds(r, sunDir, rainStrength, frameTimeCounter);
        sky = mix(sky, cl.rgb, cl.a * smoothstep(0.0, 0.8, lmcoord.y));
        vec3 playerPos = worldPos - cameraPosition;
        float sh = sampleShadow(playerPos, vec3(0.0, 1.0, 0.0), dither, 0.0);
        float glint = ggxSpecular(n, -viewDir, normalize(shadowLightPosition), 0.06, 0.02);
        vec3 spec = directLightColor() * glint * sh;

        vec3 tint = toLinear(glcolor.rgb);
        vec3 body = tint * vec3(0.05, 0.11, 0.12) * (skyAmbientColor() * pow(lmcoord.y, 2.0) + directLightColor() * 0.15 * sh + blockLightColor(lmcoord.x));
        vec3 col = mix(body, sky, fresnel) + spec;
        float alpha = mix(0.62, 1.0, fresnel);
        outColor = vec4(col, alpha);
        outNormal = vec4(encodeNormal(n), 0.0, 1.0);
        outLight = vec4(lmcoord, float(MAT_WATER) / 255.0, fresnel);
    } else {
        vec4 c = texture(gtexture, texcoord) * glcolor;
        if (c.a < 0.02) discard;
        vec3 col = forwardLight(toLinear(c.rgb), viewPos, viewNormal, lmcoord, dither);
        vec3 n = viewNormal;
        float fres = 0.04 + 0.96 * pow(1.0 - max(dot(n, -viewDir), 0.0), 5.0);
        vec3 refl = atmosphere(reflect(worldDir, normalize(mat3(gbufferModelViewInverse) * n)), worldSunDir(), rainStrength) * lmcoord.y;
        col = mix(col, refl, fres * 0.5);
        outColor = vec4(col, max(c.a, fres * 0.5));
        outNormal = vec4(encodeNormal(n), 0.0, 1.0);
        outLight = vec4(lmcoord, float(MAT_PRELIT) / 255.0, 0.0);
    }
}
