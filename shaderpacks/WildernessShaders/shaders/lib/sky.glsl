// Analytic atmosphere: Rayleigh-like sky gradient, Mie sun glow, warm sunsets, cold dark nights,
// overcast darkening with rain, procedural clouds and stars. All directions are world space.
// Requires uniforms: rainStrength, frameTimeCounter, worldTime (via caller), sunDir/moonDir passed in.

float sunElevationFactor(vec3 sunDir) {
    return sunDir.y;
}

// Colour of direct sunlight reaching the ground (already includes atmospheric reddening).
vec3 sunlightColor(vec3 sunDir, float rain) {
    float e = sunDir.y;
    float horizon = smoothstep(-0.05, 0.35, e);
    vec3 noon = vec3(1.0, 0.97, 0.92);
    vec3 golden = vec3(1.0, 0.55, 0.25);
    vec3 c = mix(golden, noon, horizon);
    c *= smoothstep(-0.07, 0.06, e);
    return c * (1.0 - rain * 0.75) * 2.7 * SUN_INTENSITY;
}

vec3 moonlightColor(vec3 moonDir, float rain) {
    return vec3(0.45, 0.6, 1.0) * 0.12 * smoothstep(-0.05, 0.15, moonDir.y) * (1.0 - rain * 0.6) * NIGHT_BRIGHTNESS;
}

// Sky radiance in direction v.
vec3 atmosphere(vec3 v, vec3 sunDir, float rain) {
    float vy = max(v.y, 0.0);
    float e = sunDir.y;
    float day = smoothstep(-0.12, 0.25, e);
    float twilight = smoothstep(-0.25, 0.0, e) * (1.0 - smoothstep(0.0, 0.35, e));

    vec3 zenithDay = vec3(0.16, 0.34, 0.78);
    vec3 horizonDay = vec3(0.62, 0.76, 0.95);
    vec3 zenithNight = vec3(0.006, 0.010, 0.025) * NIGHT_BRIGHTNESS * 2.0;
    vec3 horizonNight = vec3(0.012, 0.018, 0.035) * NIGHT_BRIGHTNESS * 2.0;

    float grad = pow(1.0 - vy, 3.0);
    vec3 sky = mix(mix(zenithNight, zenithDay, day), mix(horizonNight, horizonDay, day), grad);

    // sunset band around the horizon, strongest towards the sun
    float towardsSun = max(dot(normalize(vec3(v.x, 0.0, v.z) + 1e-5), normalize(vec3(sunDir.x, 0.0, sunDir.z) + 1e-5)), 0.0);
    vec3 sunsetCol = mix(vec3(0.9, 0.42, 0.18), vec3(1.0, 0.62, 0.32), towardsSun);
    sky += sunsetCol * twilight * pow(1.0 - vy, 6.0) * (0.35 + 0.9 * pow(towardsSun, 3.0));

    // Mie forward scattering around the sun
    float mu = max(dot(v, sunDir), 0.0);
    float mie = pow(mu, 12.0) * 0.35 + pow(mu, 120.0) * 0.8;
    sky += sunlightColor(sunDir, rain) * mie * 0.25 * smoothstep(-0.1, 0.05, e);

    // overcast
    vec3 overcast = vec3(0.55, 0.58, 0.62) * (0.05 + 0.55 * day);
    sky = mix(sky, overcast, rain * 0.85);

    // below the horizon: fade to a darker ground-bounce colour
    float below = smoothstep(0.0, -0.25, v.y);
    sky = mix(sky, sky * vec3(0.35, 0.38, 0.4), below);
    return sky * 1.4;
}

vec3 sunDisc(vec3 v, vec3 sunDir, float rain) {
    float d = dot(v, sunDir);
    float disc = smoothstep(0.99975, 0.9999, d);
    return sunlightColor(sunDir, rain) * disc * 40.0 * (1.0 - rain);
}

float stars(vec3 v, vec3 sunDir) {
#ifdef STARS
    if (v.y <= 0.0) return 0.0;
    vec3 p = floor(v * 420.0);
    float h = hash13(p);
    float s = step(0.9975, h) * (h - 0.9975) * 400.0;
    return s * smoothstep(0.0, -0.2, sunDir.y) * smoothstep(0.0, 0.3, v.y);
#else
    return 0.0;
#endif
}

// 2D procedural cloud layer; returns (lit colour, coverage alpha)
vec4 clouds(vec3 v, vec3 sunDir, float rain, float time) {
#ifdef CLOUDS
    if (v.y <= 0.02) return vec4(0.0);
    float h = 1200.0;
    vec2 p = v.xz / v.y * h;
    vec2 wind = vec2(time * 3.0, time * 1.2);
    int oct = CLOUD_QUALITY == 0 ? 3 : (CLOUD_QUALITY == 1 ? 5 : 7);
    float n = fbm2((p + wind) * 0.0011, oct);
    float coverage = mix(0.55, 0.25, rain);
    float dens = smoothstep(coverage, coverage + 0.25, n);
    // fake self-shadowing: sample again offset towards the sun
    float n2 = fbm2((p + wind + sunDir.xz * 60.0) * 0.0011, max(oct - 2, 2));
    float shade = 1.0 - smoothstep(coverage, coverage + 0.35, n2) * 0.6;
    vec3 sunCol = sunlightColor(sunDir, rain) * 0.35;
    vec3 ambient = atmosphere(vec3(0.0, 1.0, 0.0), sunDir, rain) * 0.6;
    vec3 col = ambient + sunCol * shade;
    // silver lining toward the sun
    col += sunCol * pow(max(dot(v, sunDir), 0.0), 8.0) * (1.0 - dens) * 2.0;
    col = mix(col, vec3(luma(col)) * 0.55, rain * 0.7);
    float fade = smoothstep(0.02, 0.2, v.y);
    return vec4(col, dens * fade);
#else
    return vec4(0.0);
#endif
}

vec3 fullSky(vec3 v, vec3 sunDir, vec3 moonDir, float rain, float time) {
    vec3 c = atmosphere(v, sunDir, rain);
    c += vec3(0.9, 0.95, 1.0) * stars(v, sunDir) * (1.0 - rain);
    c += sunDisc(v, sunDir, rain);
    // moon glow
    float md = max(dot(v, moonDir), 0.0);
    c += vec3(0.6, 0.7, 0.9) * (pow(md, 400.0) * 1.2 + pow(md, 16.0) * 0.03) * smoothstep(-0.05, 0.1, moonDir.y) * (1.0 - rain);
    vec4 cl = clouds(v, sunDir, rain, time);
    c = mix(c, cl.rgb, cl.a);
    return c;
}
