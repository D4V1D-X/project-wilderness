#version 330 compatibility
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 shadowModelView;
uniform mat4 shadowModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;

in vec3 mc_Entity;
in vec2 mc_midTexCoord;
in vec4 at_midBlock;

out vec2 texcoord;
out vec4 glcolor;
flat out int skip;

#include "/lib/wave.glsl"

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    glcolor = gl_Color;
    skip = mc_Entity.x == 10004.0 ? 1 : 0;
    vec4 sv = gl_ModelViewMatrix * gl_Vertex;
    float id = mc_Entity.x;
    if (id >= 10001.0 && id <= 10013.0 && id != 10004.0 && id != 10006.0 && id != 10007.0) {
        vec3 playerPos = (shadowModelViewInverse * sv).xyz;
        playerPos += vegetationWave(playerPos + cameraPosition, id, texcoord, mc_midTexCoord, frameTimeCounter, rainStrength);
        sv = shadowModelView * vec4(playerPos, 1.0);
    }
    if (id == 10020.0) {
        vec3 playerPos = (shadowModelViewInverse * sv).xyz;
        playerPos += modelTreeWave(playerPos + cameraPosition, at_midBlock.xyz, frameTimeCounter, rainStrength);
        sv = shadowModelView * vec4(playerPos, 1.0);
    }
    if (id == 10030.0) {
        vec3 playerPos = (shadowModelViewInverse * sv).xyz;
        // grass only casts shadows near the camera (decided per block so a tuft is all-or-nothing)
        vec3 blockCentre = playerPos + at_midBlock.xyz / 64.0;
        if (length(blockCentre) > 20.0) {
            gl_Position = vec4(10.0, 10.0, 10.0, 1.0);
            return;
        }
        playerPos += grassWave(playerPos + cameraPosition, at_midBlock.xyz, frameTimeCounter, rainStrength);
        sv = shadowModelView * vec4(playerPos, 1.0);
    }
    gl_Position = gl_ProjectionMatrix * sv;
    gl_Position.xyz = distortShadow(gl_Position.xyz);
}
