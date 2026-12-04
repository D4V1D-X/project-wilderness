#version 330 compatibility
// The sky is drawn analytically in the deferred pass.
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;
void main() { discard; }
