// Wind animation for vegetation. Gusts travel across the world so neighbouring plants move together.
// Requires: frameTimeCounter, rainStrength

vec3 windOffset(vec3 worldPos, float amount, float time, float rain) {
#ifdef WAVING_FOLIAGE
    float strength = WIND_STRENGTH * (0.6 + rain * 1.4);
    vec2 dir = normalize(vec2(1.0, 0.35));
    float gust = 0.5 + 0.5 * sin(dot(worldPos.xz, dir) * 0.06 - time * 0.9) * sin(time * 0.37 + worldPos.x * 0.01);
    float t = time * (1.6 + rain * 1.2);
    float sway = sin(t + dot(worldPos, vec3(0.7, 0.3, 0.5))) * 0.6 + sin(t * 2.3 + worldPos.z * 1.3) * 0.25;
    float flutter = sin(t * 6.0 + worldPos.x * 3.1 + worldPos.y * 2.7) * 0.12;
    vec3 off = vec3(dir.x, 0.0, dir.y) * (sway + gust * 0.8) + vec3(flutter, flutter * 0.4, -flutter);
    return off * amount * strength * 0.06;
#else
    return vec3(0.0);
#endif
}

// Returns world-space displacement for a vertex given its block id.
vec3 vegetationWave(vec3 worldPos, float id, vec2 texcoord, vec2 midTexCoord, float time, float rain) {
    bool topVertex = texcoord.y < midTexCoord.y;
    if (id == 10001.0) {
        return windOffset(worldPos, 1.0, time, rain);
    }
    if (id == 10002.0 || id == 10003.0) {
        return topVertex ? windOffset(worldPos, id == 10003.0 ? 0.9 : 1.6, time, rain) : vec3(0.0);
    }
    if (id == 10013.0) {
        return windOffset(worldPos, topVertex ? 2.2 : 0.9, time, rain);
    }
    if (id == 10020.0) {
        return vec3(0.0); // handled with at_midBlock by modelTreeWave()
    }
    if (id == 10005.0) {
        return windOffset(worldPos, 0.35, time, rain);
    }
    return vec3(0.0);
}

// Water surface height field used for wave normals.
float waterHeight(vec2 p, float time) {
    float h = 0.0;
    h += sin(dot(p, vec2(0.8, 0.6)) * 0.9 + time * 1.3) * 0.35;
    h += sin(dot(p, vec2(-0.5, 0.9)) * 1.7 + time * 1.9) * 0.18;
    h += sin(dot(p, vec2(0.3, -1.0)) * 3.1 + time * 2.7) * 0.08;
    h += (noise2(p * 1.5 + time * 0.6) - 0.5) * 0.25;
    h += (noise2(p * 4.0 - time * 0.9) - 0.5) * 0.08;
    return h * WATER_WAVES;
}

vec3 waterNormal(vec2 p, float time) {
    float e = 0.08;
    float h0 = waterHeight(p, time);
    float hx = waterHeight(p + vec2(e, 0.0), time);
    float hz = waterHeight(p + vec2(0.0, e), time);
    return normalize(vec3(-(hx - h0) / e * 0.32, 1.0, -(hz - h0) / e * 0.32));
}

// 3D model trees: midBlock is the vertex offset to its block centre (in 1/64 block); vertices far from
// the trunk axis (branch tips) sway, the trunk stays put. Higher slices sway more.
vec3 modelTreeWave(vec3 worldPos, vec3 midBlock, float time, float rain) {
    float r = length(midBlock.xz) / 64.0;
    float w = smoothstep(0.25, 2.2, r);
    return windOffset(worldPos, w * 1.3, time, rain);
}

// Grass tufts: height of the vertex above the block floor comes from at_midBlock (offset to block centre).
vec3 grassWave(vec3 worldPos, vec3 midBlock, float time, float rain) {
    float h = clamp(0.5 - midBlock.y / 64.0, 0.0, 2.0);
    return windOffset(worldPos, pow(h, 1.4) * 1.6, time, rain);
}
