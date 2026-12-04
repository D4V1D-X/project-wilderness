#version 330 compatibility
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;

in vec4 at_tangent;
in vec3 mc_Entity;

out vec2 texcoord;
out vec2 lmcoord;
out vec4 glcolor;
out vec3 viewPos;
out vec3 worldPos;
out vec3 viewNormal;
flat out int isWater;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    lmcoord = clamp((lmcoord * 33.05 / 32.0) - 1.05 / 32.0, 0.0, 1.0);
    glcolor = gl_Color;
    viewPos = (gl_ModelViewMatrix * gl_Vertex).xyz;
    worldPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz + cameraPosition;
    viewNormal = normalize(gl_NormalMatrix * gl_Normal);
    isWater = mc_Entity.x == 10004.0 ? 1 : 0;
    gl_Position = gl_ProjectionMatrix * vec4(viewPos, 1.0);
}
