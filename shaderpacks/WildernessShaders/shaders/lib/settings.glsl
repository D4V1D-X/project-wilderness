// ============================================================================================
// Wilderness Shaders - user options (edited through the Iris shader options screen)
// ============================================================================================

// ---- Shadows ----
const int shadowMapResolution = 2048; // [1024 2048 3072 4096 6144 8192]
const float shadowDistance = 128.0; // [64.0 80.0 96.0 128.0 160.0 192.0 256.0]
const float shadowDistanceRenderMul = 1.0;
const float sunPathRotation = -28.0; // [-45.0 -40.0 -35.0 -30.0 -28.0 -25.0 -20.0 -15.0 -10.0 0.0 10.0 20.0 30.0]
const bool shadowHardwareFiltering = true;
const bool shadowtex0Nearest = false;
const float ambientOcclusionLevel = 1.0;

#define SHADOW_FILTER_SAMPLES 16 // [4 8 16 24 32]
#define SHADOW_SOFTNESS 1.0 // [0.5 0.75 1.0 1.5 2.0 3.0]
#define CONTACT_SHADOWS // Short screen-space rays that add fine contact shadows under objects

// ---- Light ----
#define SUN_INTENSITY 1.0 // [0.5 0.75 1.0 1.25 1.5 2.0]
#define SKY_AMBIENT 1.0 // [0.5 0.75 1.0 1.25 1.5]
#define BLOCKLIGHT_INTENSITY 1.0 // [0.5 0.75 1.0 1.25 1.5 2.0]
#define NIGHT_BRIGHTNESS 0.35 // [0.1 0.2 0.35 0.5 0.75 1.0]
#define SUBSURFACE_SCATTERING // Light glows through leaves and grass when the sun is behind them
#define SSAO // Screen-space ambient occlusion
#define SSAO_SAMPLES 8 // [4 6 8 12 16]

// ---- Atmosphere ----
#define VOLUMETRIC_LIGHT_STEPS 12 // [0 6 8 12 16 24 32]
#define VL_STRENGTH 1.0 // [0.25 0.5 0.75 1.0 1.5 2.0 3.0]
#define FOG_DENSITY 1.0 // [0.0 0.25 0.5 0.75 1.0 1.25 1.5 2.0 3.0]
#define MORNING_FOG 1.0 // [0.0 0.5 1.0 1.5 2.0]
#define CLOUDS // Procedural sky clouds
#define CLOUD_QUALITY 1 // [0 1 2]
#define STARS

// ---- Water & weather ----
#define WATER_WAVES 1.0 // [0.0 0.5 1.0 1.5 2.0]
#define SSR // Screen-space reflections on water and wet ground
#define SSR_STEPS 24 // [12 16 24 32 48]
#define WET_SURFACES // Rain makes surfaces darker and glossy, with puddles
#define PUDDLES 1.0 // [0.0 0.5 1.0 1.5]

// ---- Vegetation ----
#define WAVING_FOLIAGE
#define WIND_STRENGTH 1.0 // [0.0 0.25 0.5 0.75 1.0 1.5 2.0 3.0]

// ---- Camera ----
#define EXPOSURE 1.0 // [0.5 0.75 0.9 1.0 1.1 1.25 1.5 2.0]
#define AUTO_EXPOSURE // Adjust exposure to how much sky the camera can see
#define BLOOM
#define BLOOM_STRENGTH 0.6 // [0.2 0.4 0.6 0.8 1.0 1.5]
#define SATURATION 1.0 // [0.6 0.8 0.9 1.0 1.1 1.2 1.4]
#define CONTRAST 1.05 // [0.9 1.0 1.05 1.1 1.2]
#define COLOR_TEMPERATURE 0.0 // [-1.0 -0.5 -0.25 0.0 0.25 0.5 1.0]
#define VIGNETTE 0.25 // [0.0 0.1 0.25 0.4 0.6]
#define FILM_GRAIN 0.0 // [0.0 0.01 0.02 0.04]
