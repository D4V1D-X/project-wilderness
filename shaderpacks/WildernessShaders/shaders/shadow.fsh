#version 330 compatibility
uniform sampler2D gtexture;
in vec2 texcoord;
in vec4 glcolor;
flat in int skip;
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;
void main() {
    if (skip == 1) discard;
    vec4 c = texture(gtexture, texcoord) * glcolor;
    if (c.a < 0.1) discard;
    outColor = c;
}
