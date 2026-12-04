// Opaque G-buffer program (terrain, entities, block entities, hand).
// Writes: colortex0 = albedo (sRGB, alpha), colortex1 = encoded view normal + flat-normal flag,
//         colortex2 = lightmap.xy, material id, vanilla AO, colortex3 = LabPBR specular.

#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;

#ifdef VSH
// ============================================================================================
in vec4 at_tangent;
in vec3 mc_Entity;
in vec2 mc_midTexCoord;
in vec4 at_midBlock;

out vec2 texcoord;
out vec2 lmcoord;
out vec4 glcolor;
out mat3 tbn;
flat out int material;

#include "/lib/wave.glsl"

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    lmcoord = clamp((lmcoord * 33.05 / 32.0) - 1.05 / 32.0, 0.0, 1.0);
    glcolor = gl_Color;

    vec3 viewPos = (gl_ModelViewMatrix * gl_Vertex).xyz;
    material = MAT_DEFAULT;

#ifdef TERRAIN
    float id = mc_Entity.x;
    if (id == 10001.0) material = MAT_FOLIAGE;
    else if (id == 10002.0 || id == 10003.0 || id == 10013.0) material = MAT_PLANT;
    else if (id == 10006.0) material = MAT_EMISSIVE;
    else if (id == 10007.0) material = MAT_GROUND;
    else if (id == 10030.0) material = MAT_PLANT;
    if (id >= 10001.0 && id <= 10013.0 && id != 10004.0 && id != 10006.0 && id != 10007.0) {
        vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
        vec3 worldPos = playerPos + cameraPosition;
        playerPos += vegetationWave(worldPos, id, texcoord, mc_midTexCoord, frameTimeCounter, rainStrength);
        viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
    }
    if (id == 10030.0) {
        vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
        playerPos += grassWave(playerPos + cameraPosition, at_midBlock.xyz, frameTimeCounter, rainStrength);
        viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
    }
    if (id == 10020.0) {
        vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
        playerPos += modelTreeWave(playerPos + cameraPosition, at_midBlock.xyz, frameTimeCounter, rainStrength);
        viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
    }
#endif
#ifdef ENTITIES
    material = MAT_ENTITY;
#endif
#ifdef HAND
    material = MAT_HAND;
#endif

    vec3 n = normalize(gl_NormalMatrix * gl_Normal);
    vec3 t = normalize(gl_NormalMatrix * at_tangent.xyz);
    vec3 b = normalize(cross(t, n) * sign(at_tangent.w));
    tbn = mat3(t, b, n);

    gl_Position = gl_ProjectionMatrix * vec4(viewPos, 1.0);
}

#else
// ============================================================================================
uniform sampler2D gtexture;
uniform sampler2D normals;
uniform sampler2D specular;
uniform vec4 entityColor;
uniform int entityId;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 glcolor;
in mat3 tbn;
flat in int material;

layout(location = 0) out vec4 outAlbedo;
layout(location = 1) out vec4 outNormal;
layout(location = 2) out vec4 outLight;
layout(location = 3) out vec4 outSpecular;

void main() {
    vec4 albedo = texture(gtexture, texcoord);
    if (albedo.a < 0.1) discard;
    // vanilla vertex colour holds biome tint and baked AO; split AO out so lighting can use it
    // with separateAo=true, Iris puts vanilla ambient occlusion in the vertex colour alpha
    float vanillaAO = 1.0;
#ifdef TERRAIN
    albedo.rgb *= glcolor.rgb;
    vanillaAO = glcolor.a;
#else
    albedo *= glcolor;
#endif
#ifdef ENTITIES
    albedo.rgb = mix(albedo.rgb, entityColor.rgb, entityColor.a);
#endif

    vec3 normal = tbn[2];
    vec4 nTex = texture(normals, texcoord);
    if (dot(nTex.rgb, nTex.rgb) > 0.01) {
        vec2 nxy = nTex.rg * 2.0 - 1.0;
        vec3 nt = vec3(nxy, sqrt(max(1.0 - dot(nxy, nxy), 0.0)));
        normal = normalize(tbn * nt);
        vanillaAO *= mix(1.0, nTex.b, 0.8);
    }
    // plants: light them as if facing up/towards light so thin geometry doesn't look flat-dark
    float flatFlag = (material == MAT_PLANT || material == MAT_FOLIAGE) ? 1.0 : 0.0;

    vec4 spec = texture(specular, texcoord);

    outAlbedo = vec4(albedo.rgb, 1.0);
    outNormal = vec4(encodeNormal(normal), flatFlag, 1.0);
    outLight = vec4(lmcoord, float(material) / 255.0, vanillaAO);
    outSpecular = spec;
}
#endif
