#version 330 compatibility
// Keep the vanilla moon (with its phases); the sun disc is drawn by the atmosphere.
uniform sampler2D gtexture;
uniform int renderStage;
in vec2 texcoord;
in vec4 glcolor;
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;
void main() {
    if (renderStage == MC_RENDER_STAGE_SUN) discard;
    vec4 c = texture(gtexture, texcoord) * glcolor;
    outColor = vec4(pow(c.rgb, vec3(2.2)) * 0.8, c.a);
}
