// Forward-lit program for particles, weather, outlines and other non-terrain geometry.
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform float frameTimeCounter;

#ifdef VSH
out vec2 texcoord;
out vec2 lmcoord;
out vec4 glcolor;
out vec3 viewPos;
out vec3 viewNormal;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    lmcoord = clamp((lmcoord * 33.05 / 32.0) - 1.05 / 32.0, 0.0, 1.0);
    glcolor = gl_Color;
    viewPos = (gl_ModelViewMatrix * gl_Vertex).xyz;
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
#ifdef WEATHER
    // slant the rain with the wind
    vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
    float top = gl_MultiTexCoord0.y < 0.5 ? 1.0 : 0.0;
    playerPos.xz += vec2(0.35, 0.12) * top * (1.0 + sin(frameTimeCounter * 0.7) * 0.2);
    viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
#endif
    gl_Position = gl_ProjectionMatrix * vec4(viewPos, 1.0);
}

#else
#include "/lib/sky.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;
uniform float viewWidth;
uniform float viewHeight;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 glcolor;
in vec3 viewPos;
in vec3 viewNormal;

layout(location = 0) out vec4 outColor;
layout(location = 1) out vec4 outLight;

void main() {
    vec4 c = texture(gtexture, texcoord) * glcolor;
#ifdef BASIC
    c = glcolor;
#endif
    if (c.a < 0.02) discard;
    vec3 albedo = toLinear(c.rgb);
#ifdef WEATHER
    // rain streaks: thin, bright, lit by the sky
    vec3 sky = skyAmbientColor();
    vec3 col = sky * 1.6 + directLightColor() * 0.2;
    outColor = vec4(col * albedo, c.a * 0.35);
#elif defined(BASIC)
    outColor = vec4(albedo, c.a);
#else
    vec3 n = viewNormal;
    if (length(n) < 0.5) n = normalize(-viewPos);
    vec3 col = forwardLight(albedo, viewPos, n, lmcoord, ign(gl_FragCoord.xy));
    // emissive particles (flames, lava drips) keep their brightness
    if (lmcoord.x > 0.95) col = max(col, albedo * 2.0);
    outColor = vec4(col, c.a);
#endif
    outLight = vec4(lmcoord, float(MAT_PRELIT) / 255.0, 1.0);
}
#endif
