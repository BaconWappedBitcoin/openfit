// OpenFit virtual trails (user ideas 2026-11-24/25): an endless first-person trail for workouts
// without a video, in one of nine real-world biomes, at a time of day and in a weather, with a small
// trail map. The path ahead rises or falls with the workout's incline and the world moves at the
// runner's speed; trees, rocks and plants are recycled as they pass. The app calls
// window.ofitWorld(speedKph, inclinePercent, running) about twice a second.
// Page parameters: seed, land, time, weather, dist (metres), units.
// The look follows the owner's wicklight art notes: solid textured crowns (not paper cards), depth
// haze, macro ground variation fading to a far colour, rooted grass, faceted noise rocks, wind sway.
// Credits: CREDITS.txt.
import * as THREE from "three";
import { mergeGeometries } from "three/addons/utils/BufferGeometryUtils.js";
import { RGBELoader } from "three/addons/loaders/RGBELoader.js";
import { GLTFLoader } from "three/addons/loaders/GLTFLoader.js";

const params = new URLSearchParams(location.search);
const seed = Number(params.get("seed") || 1);
const LAND = params.get("land") || "forest";
const TIME = params.get("time") || "day"; // morning, day, sunset, night
const WEATHER = params.get("weather") || "clear"; // clear, overcast, fog, rain, snow
const TOTAL = Math.max(400, Number(params.get("dist") || 5000)); // the workout's distance, metres
const START = Math.max(0, Number(params.get("at") || 0)); // metres already covered when the scene was (re)loaded: the map only
const MILES = params.get("units") === "mi";

// ---- a small seeded random, so each workout gets the same trail every time ----
let s = (seed * 9301 + 49297) % 233280;
const rand = () => ((s = (s * 9301 + 49297) % 233280) / 233280);
const pick = (list) => list[Math.floor(rand() * list.length)];

// ---- the biomes ----
// ground: texture set; tile: metres per tile; path/verge/field/far: colours multiplied with it
// (wicklight's palettes); trees: weighted kinds; count/near: how many and how far from the trail;
// rocks; clumps: grass kinds and how many; extras: crops, hedges, sea, peaks.
const BIOMES = {
  // Trees and props named g_* are real models (assets/world/models, vinish.dev, CC BY 4.0); the others are drawn in code.
  forest: { ground: "forest_floor", tile: 3.15, path: 0xf2e6d6, verge: 0xa9c27a, field: 0x9cbb72, far: 0x6c7d58, sky: "forest", fog: 0x9fb0a8,
    trees: ["g_oak", "g_oak", "g_oak", "g_birch", "g_birch", "g_pine", "g_boxwood", "g_hydrangea", "g_sword", "g_stump", "g_berry"], count: 150, near: 5,
    rocks: 14, rockKinds: ["g_granite", "g_mossy"], clumps: ["lush", "lush", "flower", "heather"], clumpN: 120, hills: 1 },
  pine: { ground: "forest_floor", tile: 3.15, path: 0xe6d8c4, verge: 0xa3b47c, field: 0x8fa070, far: 0x55664c, sky: "forest", fog: 0x8f9f98,
    trees: ["g_pine", "g_pine", "g_pine", "g_pine", "g_dead", "g_sword", "g_stump", "g_juniper"], count: 85, near: 5,
    rocks: 18, rockKinds: ["g_granite", "g_mossy", "g_pile"], clumps: ["dry", "heather", "lush"], clumpN: 100, hills: 1.6 },
  mountains: { ground: "rock", tile: 6, path: 0xd8d2c8, verge: 0xb8bfa4, field: 0xa9ad9c, far: 0x8c9296, sky: "mountain", fog: 0xc8d2e0,
    trees: ["g_spruce", "g_spruce", "g_spruce", "g_dead", "g_juniper"], count: 45, near: 9, rocks: 60, rockKinds: ["g_snowyrocks", "g_granite", "g_pile"],
    clumps: ["dry", "heather"], clumpN: 70, hills: 2.0, peaks: true, fogFar: 300 },
  autumn: { ground: "leaf_litter", tile: 3, path: 0xf0dcc0, verge: 0xd8b67a, field: 0xd2ad74, far: 0x8a6a48, sky: "clear", fog: 0xc9b79c,
    trees: ["g_maple", "g_maple", "g_maple", "g_maple", "g_birch", "g_birch", "g_sword", "g_stump", "g_redbush"], count: 140, near: 5,
    rocks: 10, rockKinds: ["g_granite", "g_mossy"], clumps: ["dry", "flower", "dry"], clumpN: 100, hills: 1.2, autumn: true },
  meadow: { ground: "grass", tile: 4, path: 0xe8dcc6, verge: 0x8aa462, field: 0x7f9c5a, far: 0x667a52, sky: "clear", fog: 0xb8c8d4,
    trees: ["g_oak", "g_apple", "g_apple", "g_birch", "g_berry", "g_wildflower", "g_hydrangea"], count: 70, near: 14,
    rocks: 6, rockKinds: ["g_granite"], clumps: ["lush", "flower", "flower", "lush"], clumpN: 190, hills: 0.8 },
  fields: { ground: "grass", tile: 4, path: 0xe0d0b2, verge: 0x88a060, field: 0x7c9658, far: 0x74805a, sky: "clear", fog: 0xc2ccd4,
    trees: ["g_oak", "g_apple", "g_cypress", "g_cypress", "g_bale", "g_bale", "g_bale", "g_barn", "g_silo"], count: 40, near: 16, rocks: 0, clumps: ["lush", "flower"], clumpN: 90,
    hills: 0.5, crops: true, hedges: true },
  moor: { ground: "moss", tile: 3, path: 0xd8c8b0, verge: 0xc0a8a0, field: 0xb89c94, far: 0x6a5a62, sky: "clear", fog: 0xa8a4a8,
    trees: ["g_pine", "g_dead", "g_dead", "g_juniper"], count: 36, near: 12, rocks: 40, rockKinds: ["g_granite", "g_mossy"],
    clumps: ["heather", "heather", "heather", "dry"], clumpN: 230, hills: 1.6 },
  desert: { ground: "sand", tile: 15, path: 0xf2e2c8, verge: 0xeed8b8, field: 0xf0d6ae, far: 0xd8b48a, sky: "desert", fog: 0xe6d4bc,
    trees: ["g_saguaro", "g_saguaro", "g_saguaro", "g_acacia", "g_dead", "g_berry"], count: 70, near: 6, rocks: 45, rockKinds: ["g_granite", "g_pile"],
    clumps: ["dry"], clumpN: 60, hills: 1.4, fogFar: 300 },
  coast: { ground: "sand", tile: 15, path: 0xf6ead6, verge: 0xe8dcc0, field: 0xd8d0a8, far: 0xbfb68e, sky: "beach", fog: 0xc8d8e4,
    trees: ["g_pine", "g_palm", "g_palm", "g_juniper", "g_berry"], count: 50, near: 7, rocks: 30, rockKinds: ["g_granite", "g_mossy"],
    clumps: ["dry", "lush"], clumpN: 80, hills: 0.7, sea: true, fogFar: 300 },
  // Tuscany (new 2026-11-26): rolling golden hills, cypresses in rows, farmhouses, olive-like apples.
  tuscany: { ground: "grass", tile: 4, path: 0xefe0c4, verge: 0xc4b070, field: 0xcfb878, far: 0x9a8a5a, sky: "clear", fog: 0xd4ccb4,
    trees: ["g_cypress", "g_cypress", "g_cypress", "g_cypress", "g_oak", "g_apple", "g_berry", "g_wildflower"], count: 90, near: 10,
    rocks: 6, rockKinds: ["g_granite"], clumps: ["dry", "flower", "dry"], clumpN: 140, hills: 1.3 },
  // Tropics (new 2026-11-26): palms, banana plants and bamboo over mossy boulders.
  tropics: { ground: "moss", tile: 3.15, path: 0xe8d8b8, verge: 0x7fb050, field: 0x5f9a3c, far: 0x3d6a3a, sky: "forest", fog: 0xa4c0b0,
    trees: ["g_coconut", "g_coconut", "g_coconut", "g_banana", "g_banana", "g_bamboo", "g_monstera", "g_sword", "g_palm", "g_log"], count: 110, near: 5,
    rocks: 16, rockKinds: ["g_mossy"], clumps: ["lush", "lush", "flower"], clumpN: 150, hills: 0.9 },
};
// The old town: a paved street between terraces, built in code below (townRows).
BIOMES.town = { ground: "rock", tile: 3, path: 0xcfc6b8, verge: 0xb4ada2, field: 0xaaa398, far: 0x8c8882, sky: "clear", fog: 0xbcc4cc,
  trees: ["oak"], count: 0, near: 4.5, rocks: 0, clumps: [], clumpN: 0, hills: 0.1, town: true };
const B = BIOMES[LAND] || BIOMES.forest;
const night = TIME === "night";
const wet = WEATHER === "rain";
const snowy = WEATHER === "snow";
const grey = WEATHER === "overcast" || WEATHER === "fog" || wet || snowy;

// ---- renderer, scene, camera ----
// The scene is drawn to an HDR texture first and graded in one pass (below); needs float targets.
// Developer overrides (?fx=sh0,pr1,ms2,sm1024,post0,ldr): effect settings to try on a device.
const FX = (params.get("fx") || "").split(",");
const fxNum = (k, d) => { for (const t of FX) if (t.startsWith(k)) { const v = parseFloat(t.slice(k.length)); if (!Number.isNaN(v)) return v; } return d; };
const probeGl = document.createElement("canvas").getContext("webgl2");
const USE_POST = !FX.includes("post0") && !!(probeGl && (probeGl.getExtension("EXT_color_buffer_float") || probeGl.getExtension("EXT_color_buffer_half_float")));
const renderer = new THREE.WebGLRenderer({ antialias: !USE_POST });
const PIXEL_RATIO = Math.min(window.devicePixelRatio, fxNum("pr", 1.25));
renderer.setPixelRatio(PIXEL_RATIO);
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
document.body.appendChild(renderer.domElement);

// Light by time of day (wicklight's sun, dusk and moon colours).
const LOOK = {
  morning: { exposure: 0.95, sun: 0xffe0b8, sunI: 1.15, sunPos: [38, 20, -85] },
  day: { exposure: 1.05, sun: 0xfff2cc, sunI: 1.25, sunPos: [-50, 38, -80] }, // low enough to be in view (user 2026-11-26: "Where are the sun and moon?")
  sunset: { exposure: 0.85, sun: 0xff9e59, sunI: 1.3, sunPos: [-35, 14, -90] },
  night: { exposure: 0.55, sun: 0x738cd9, sunI: 0.3, sunPos: [-50, 26, -80] },
}[TIME] || { exposure: 1.05, sun: 0xfff2cc, sunI: 1.25, sunPos: [-50, 38, -80] };
renderer.toneMappingExposure = LOOK.exposure;
const sunDir = new THREE.Vector3(...LOOK.sunPos).normalize();
let moonGlowPos = null;

// Depth haze: from ~12 m to ~115 m in a forest, further in open country; colour per biome.
const fogColour = new THREE.Color(
  night ? 0x121722 : snowy ? 0xd8dde2 : WEATHER === "fog" ? 0xb9bfc2 : grey ? 0xa9b0b4 : TIME === "sunset" ? 0xc9a58e : B.fog,
);
const scene = new THREE.Scene();
const far = B.fogFar || 230;
const [fogNear, fogFar] = WEATHER === "fog" ? [6, 70] : wet ? [20, 150] : snowy ? [18, 130] : WEATHER === "overcast" ? [25, far * 0.8] : night ? [15, 130] : [30, far];
scene.fog = new THREE.Fog(fogColour, fogNear, fogFar);
scene.background = fogColour.clone();

const camera = new THREE.PerspectiveCamera(62, window.innerWidth / window.innerHeight, 0.1, 900);
const EYE = 1.65;
camera.position.set(0, EYE, 0);

// The sky: a real photo panorama (Poly Haven, CC0) and its HDR for the light. Grey weather uses
// the overcast sky; night is drawn here (stars and a moon).
const skyName = grey ? "overcast" : TIME === "sunset" ? "sunset" : TIME === "morning" && !["desert", "beach", "mountain"].includes(B.sky) ? "clear" : B.sky;
const pmrem = new THREE.PMREMGenerator(renderer);
new RGBELoader().load("sky/" + (night ? "overcast" : skyName) + ".hdr", (hdr) => {
  scene.environment = pmrem.fromEquirectangular(hdr).texture;
  hdr.dispose();
});
// Inland landscapes get a drawn sky: gradient, a sun glow that follows the time of day, and clouds
// that drift. (The old photo sky for these was a dark storm cloud on a clear day.)
const PROC_SKY = !night && !["forest", "coast", "desert", "mountains"].includes(LAND);
const skyUniforms = { uTime: { value: 0 } };
function buildProcSky() {
  const cloudy = WEATHER === "overcast" || WEATHER === "fog" || wet || snowy;
  const pal = cloudy
    ? { zenith: 0x7e8794, horizon: 0xb4bcc4, sun: 0xdfe3e8, cloud: 0.92, sunK: 0.25 }
    : TIME === "sunset"
      ? { zenith: 0x2a3d78, horizon: 0xf29a5a, sun: 0xff9a50, cloud: 0.5, sunK: 1.0 }
      : TIME === "morning"
        ? { zenith: 0x4a7cc0, horizon: 0xf6cfa8, sun: 0xffcf98, cloud: 0.45, sunK: 0.9 }
        : { zenith: 0x2f6cc2, horizon: 0xc2dcf2, sun: 0xfff2d0, cloud: 0.5, sunK: 0.8 };
  Object.assign(skyUniforms, {
    zenith: { value: new THREE.Color(pal.zenith) }, horizon: { value: new THREE.Color(pal.horizon) }, sunCol: { value: new THREE.Color(pal.sun) },
    sunDir: { value: sunDir.clone() }, cloud: { value: pal.cloud }, sunK: { value: pal.sunK }, warm: { value: TIME === "sunset" ? 1 : TIME === "morning" ? 0.5 : 0 },
  });
  const dome = new THREE.Mesh(
    new THREE.SphereGeometry(800, 32, 16),
    new THREE.ShaderMaterial({
      side: THREE.BackSide, depthWrite: false, fog: false, uniforms: skyUniforms,
      vertexShader: "varying vec3 p; void main(){ p = normalize(position); gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }",
      fragmentShader: `
        uniform vec3 zenith, horizon, sunCol, sunDir; uniform float cloud, sunK, warm, uTime; varying vec3 p;
        float hash(vec2 q){ return fract(sin(dot(q, vec2(127.1, 311.7))) * 43758.5453); }
        float noise(vec2 q){ vec2 i = floor(q), f = fract(q); f = f * f * (3.0 - 2.0 * f);
          return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y); }
        float fbm(vec2 q){ float v = 0.0, a = 0.5; for (int i = 0; i < 5; i++) { v += a * noise(q); q = q * 2.03 + 11.7; a *= 0.5; } return v; }
        void main() {
          vec3 d = normalize(p);
          float h = clamp(d.y, 0.0, 1.0);
          vec3 col = mix(horizon, zenith, pow(h, 0.45));
          float sd = max(dot(d, sunDir), 0.0);
          col += sunCol * (pow(sd, 6.0) * 0.22 * sunK + pow(sd, 60.0) * 0.5 * sunK + pow(sd, 700.0) * 6.0 * sunK);
          if (d.y > 0.0) {
            vec2 uv = d.xz / (d.y + 0.2) * 0.8 + vec2(uTime * 0.006, uTime * 0.002);
            float f = fbm(uv * 1.5);
            float c = smoothstep(1.0 - cloud, 1.0 - cloud + 0.3, f) * smoothstep(0.0, 0.18, d.y);
            // Lit from the sun's side; the undersides darker; a warm edge when the sun is low.
            float lit = 0.72 + 0.28 * smoothstep(0.3, 0.9, fbm(uv * 1.5 + sunDir.xz * 0.35));
            vec3 cc = mix(vec3(1.0), sunCol * 0.9 + 0.2, warm * 0.8) * lit;
            col = mix(col, cc, c * 0.92);
          }
          gl_FragColor = vec4(col, 1.0);
        }`,
    }),
  );
  dome.userData.fx = true;
  scene.add(dome);
}
if (night) buildNightSky();
else if (PROC_SKY) buildProcSky();
else if (WEATHER !== "fog") {
  new THREE.TextureLoader().load("sky/" + skyName + ".jpg", (t) => {
    t.mapping = THREE.EquirectangularReflectionMapping;
    t.colorSpace = THREE.SRGBColorSpace;
    scene.background = t;
  });
}

function buildNightSky() {
  const dome = new THREE.Mesh(
    new THREE.SphereGeometry(800, 32, 16),
    new THREE.ShaderMaterial({
      side: THREE.BackSide, depthWrite: false, fog: false, toneMapped: false,
      uniforms: { top: { value: new THREE.Color(0x02040b) }, bottom: { value: new THREE.Color(0x1a2438) } },
      vertexShader: "varying vec3 p; void main(){ p = normalize(position); gl_Position = projectionMatrix * modelViewMatrix * vec4(position,1.0); }",
      fragmentShader: "uniform vec3 top; uniform vec3 bottom; varying vec3 p; void main(){ float h = clamp(p.y*2.2+0.1,0.0,1.0); gl_FragColor = vec4(mix(bottom, top, h), 1.0); }",
    }),
  );
  scene.add(dome);
  if (grey) return;
  const n = 2200, pts = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    const a = rand() * Math.PI * 2, y = 0.08 + rand() * 0.92, r = Math.sqrt(1 - y * y);
    pts.set([Math.cos(a) * r * 750, y * 750, Math.sin(a) * r * 750], i * 3);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute("position", new THREE.BufferAttribute(pts, 3));
  scene.add(new THREE.Points(g, new THREE.PointsMaterial({ color: 0xdfe8ff, size: 1.6, sizeAttenuation: false, fog: false, toneMapped: false })));
  const moon = new THREE.Mesh(new THREE.CircleGeometry(24, 40), new THREE.MeshBasicMaterial({ color: 0xf4f1e3, fog: false, toneMapped: false, side: THREE.DoubleSide }));
  moon.position.copy(sunDir).multiplyScalar(700); // where the moonlight comes from, low enough to see
  moon.lookAt(0, 0, 0);
  scene.add(moon);
  moonGlowPos = moon.position.clone();
}

scene.add(new THREE.HemisphereLight(night ? 0x5a6a90 : 0xdcecff, night ? 0x0d1018 : 0x4a5a32, night ? 0.5 : grey ? 0.8 : 0.68));
const sun = new THREE.DirectionalLight(LOOK.sun, grey ? LOOK.sunI * 0.4 : LOOK.sunI);
sun.position.set(...LOOK.sunPos);
scene.add(sun);

// ---- shadows: the sun's shadow box follows the runner; none at night (moonlight shows none) ----
let shadowsOn = !night && !FX.includes("sh0");
if (shadowsOn) {
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = FX.includes("soft") ? THREE.PCFSoftShadowMap : THREE.PCFShadowMap;
  sun.castShadow = true;
  sun.shadow.mapSize.set(fxNum("sm", 2048), fxNum("sm", 2048));
  const sc = sun.shadow.camera;
  sc.left = -42; sc.right = 42; sc.top = 42; sc.bottom = -42; sc.near = 1; sc.far = 300;
  sun.shadow.bias = -0.0004; sun.shadow.normalBias = 0.5;
  scene.add(sun.target);
}
function updateSun() { // the shadow box sits 22 m ahead of the runner
  sun.target.position.set(0, 0, -22);
  sun.position.copy(sun.target.position).addScaledVector(sunDir, 130);
}

// ---- grade: tone mapping, a little more colour, cool shadows and warm lights, soft vignette ----
const GRADE = night
  ? { sat: 0.95, con: 1.05, vig: 0.42, shadow: [0.92, 0.98, 1.1], high: [0.92, 0.98, 1.08] }
  : TIME === "sunset"
    ? { sat: 1.16, con: 1.07, vig: 0.3, shadow: [0.92, 0.96, 1.1], high: [1.12, 0.98, 0.84] }
    : grey
      ? { sat: 0.98, con: 1.05, vig: 0.3, shadow: [0.95, 1.0, 1.05], high: [1.0, 1.0, 1.0] }
      : { sat: 1.12, con: 1.06, vig: 0.26, shadow: [0.94, 1.0, 1.08], high: [1.05, 1.0, 0.92] };
const postMat = new THREE.ShaderMaterial({
  depthTest: false, depthWrite: false,
  uniforms: {
    tDiffuse: { value: null }, uRes: { value: new THREE.Vector2(1280, 800) }, uAA: { value: FX.includes("noaa") ? 0 : 1 }, uTime: { value: 0 }, uSat: { value: GRADE.sat }, uCon: { value: GRADE.con }, uVig: { value: GRADE.vig },
    uShadow: { value: new THREE.Vector3(...GRADE.shadow) }, uHigh: { value: new THREE.Vector3(...GRADE.high) },
  },
  vertexShader: "varying vec2 vUv; void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }",
  fragmentShader: `
    uniform sampler2D tDiffuse; uniform vec2 uRes; uniform float uAA, uTime, uSat, uCon, uVig; uniform vec3 uShadow, uHigh; varying vec2 vUv;
    float lum3(vec3 c) { c = clamp(c, 0.0, 1.0); return dot(c, vec3(0.299, 0.587, 0.114)); }
    void main() {
      vec3 rgbM = texture2D(tDiffuse, vUv).rgb;
      if (uAA > 0.5) {
        // FXAA (edge-aware blur along the edge), in place of multisampling, which this GPU cannot afford.
        vec2 px = 1.0 / uRes;
        vec3 nw = texture2D(tDiffuse, vUv + vec2(-1.0, -1.0) * px).rgb, ne = texture2D(tDiffuse, vUv + vec2(1.0, -1.0) * px).rgb;
        vec3 sw = texture2D(tDiffuse, vUv + vec2(-1.0, 1.0) * px).rgb, se = texture2D(tDiffuse, vUv + vec2(1.0, 1.0) * px).rgb;
        float lM = lum3(rgbM), lNW = lum3(nw), lNE = lum3(ne), lSW = lum3(sw), lSE = lum3(se);
        float lMin = min(lM, min(min(lNW, lNE), min(lSW, lSE))), lMax = max(lM, max(max(lNW, lNE), max(lSW, lSE)));
        if (lMax - lMin > max(0.04, lMax * 0.125)) {
          vec2 dir = vec2(-((lNW + lNE) - (lSW + lSE)), (lNW + lSW) - (lNE + lSE));
          float reduce = max((lNW + lNE + lSW + lSE) * 0.03125, 0.0078125);
          dir = clamp(dir / (min(abs(dir.x), abs(dir.y)) + reduce), -8.0, 8.0) * px;
          vec3 a = 0.5 * (texture2D(tDiffuse, vUv + dir * (1.0 / 3.0 - 0.5)).rgb + texture2D(tDiffuse, vUv + dir * (2.0 / 3.0 - 0.5)).rgb);
          vec3 b = a * 0.5 + 0.25 * (texture2D(tDiffuse, vUv + dir * -0.5).rgb + texture2D(tDiffuse, vUv + dir * 0.5).rgb);
          float lB = lum3(b);
          rgbM = (lB < lMin || lB > lMax) ? a : b;
        }
      }
      gl_FragColor = vec4(rgbM, 1.0);
      #if defined( TONE_MAPPING )
        gl_FragColor.rgb = toneMapping( gl_FragColor.rgb );
      #endif
      vec3 col = clamp(gl_FragColor.rgb, 0.0, 1.0);
      float l = dot(col, vec3(0.2126, 0.7152, 0.0722));
      col = mix(vec3(l), col, uSat);
      col *= mix(uShadow, uHigh, smoothstep(0.08, 0.75, l));
      gl_FragColor = linearToOutputTexel(vec4(col, 1.0));
      vec3 d = (gl_FragColor.rgb - 0.5) * uCon + 0.5;
      d *= 1.0 - uVig * smoothstep(0.35, 1.05, length(vUv - 0.5) * 1.35);
      d += (fract(sin(dot(vUv * 640.0 + uTime, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.012;
      gl_FragColor = vec4(d, 1.0);
    }`,
});
const postScene = new THREE.Scene();
const postCam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
postScene.add(new THREE.Mesh(new THREE.PlaneGeometry(2, 2), postMat));
let rt = null;
function makeTarget(samples) {
  const size = renderer.getDrawingBufferSize(new THREE.Vector2());
  if (rt) rt.dispose();
  rt = new THREE.WebGLRenderTarget(Math.max(2, size.x), Math.max(2, size.y), { type: FX.includes("ldr") ? THREE.UnsignedByteType : THREE.HalfFloatType, samples });
  postMat.uniforms.tDiffuse.value = rt.texture;
  postMat.uniforms.uRes.value.set(rt.width, rt.height);
}
if (USE_POST) makeTarget(fxNum("ms", 0));
function renderFrame(now) {
  if (!USE_POST) { renderer.render(scene, camera); return; }
  renderer.setRenderTarget(rt);
  renderer.render(scene, camera);
  renderer.setRenderTarget(null);
  postMat.uniforms.uTime.value = (now / 1000) % 100;
  renderer.render(postScene, postCam);
}
if (night) {
  const torch = new THREE.PointLight(0xfff2d8, LAND === "town" ? 5 : 18, 26, 1.6) // the town has street lamps;
  torch.position.set(0, 2.2, -3);
  scene.add(torch);
}

// ---- wind: one clock for every swaying material ----
const wind = { value: 0 };
function sway(material, strength, height) {
  material.onBeforeCompile = (shader) => {
    shader.uniforms.uTime = wind;
    shader.vertexShader = "uniform float uTime;\n" + shader.vertexShader.replace(
      "#include <begin_vertex>",
      `#include <begin_vertex>
      #ifdef USE_INSTANCING
        vec3 swayAt = instanceMatrix[3].xyz;
      #else
        vec3 swayAt = modelMatrix[3].xyz;
      #endif
      float swayH = clamp(position.y / ${height.toFixed(1)}, 0.0, 1.0);
      float swayP = dot(floor(swayAt.xz * 0.5), vec2(0.7, 1.3));
      transformed.x += sin(uTime * 1.6 + swayP) * ${strength.toFixed(3)} * swayH * swayH;
      transformed.z += sin(uTime * 1.33 + swayP * 1.1) * ${(strength * 0.7).toFixed(3)} * swayH * swayH;`,
    );
  };
  return material;
}

// The road bends (user 2026-11-26: "I'd like turns in both run and bike modes"): a sway of tens of metres, so the road leans up to about 35
// degrees off straight and the view turns to follow it. How bendy depends on the landscape; the old town's streets are nearly straight.
const TURN = { town: 0.1, fields: 0.55, meadow: 0.8, desert: 0.85, coast: 0.8, mountains: 1.0, tuscany: 1.0, tropics: 0.9 }[LAND] ?? 1.0;
const WA1 = 38 * TURN, WK1 = 0.0105, WA2 = 12 * TURN, WK2 = 0.027, WP1 = seed, WP2 = seed * 1.7;
const windPath = (wz) => WA1 * Math.sin(wz * WK1 + WP1) + WA2 * Math.sin(wz * WK2 + WP2);
const windSlope = (wz) => WA1 * WK1 * Math.cos(wz * WK1 + WP1) + WA2 * WK2 * Math.cos(wz * WK2 + WP2);
const roadHeading = (wz) => Math.atan(windSlope(wz)); // radians off straight ahead, towards +x
// ---- the ground: a wide strip that travels with the runner ----
const WIDTH = 900, LENGTH = 340, SEG_X = 100, SEG_Z = 116; // wide, so the ground still fills the view when the road turns
const groundGeo = new THREE.PlaneGeometry(WIDTH, LENGTH, SEG_X, SEG_Z);
groundGeo.rotateX(-Math.PI / 2);
groundGeo.translate(0, 0, -LENGTH / 2 + 20);
// Fine columns near the road, coarse far out (user 2026-11-26: "the street in the distance isn't aligned to the street in the
// foreground"): with even 3 m columns the 3 m road was drawn one vertex wide and its bends stepped; now the columns are about 0.7 m
// wide at the road's edge and widen with distance from it. The texture keeps its world scale.
{
  const p = groundGeo.attributes.position, uv = groundGeo.attributes.uv;
  for (let i = 0; i < p.count; i++) {
    const t = 2 * (i % (SEG_X + 1)) / SEG_X - 1;
    const x = Math.sign(t) * t * t * (WIDTH / 2);
    p.setX(i, x);
    uv.setX(i, (x + WIDTH / 2) / WIDTH);
  }
}
const colors = new Float32Array(groundGeo.attributes.position.count * 3);
groundGeo.setAttribute("color", new THREE.BufferAttribute(colors, 3));
// Per vertex: how far the ground's tint replaces the texture's own colour (0 multiply, 1 use only
// its light and shade), the across-trail position for crop rows, and how strong the rows are.
// A plain multiply left a sandy path or ripe wheat green on the grass texture.
const gInfo = new Float32Array(groundGeo.attributes.position.count * 3);
groundGeo.setAttribute("gInfo", new THREE.BufferAttribute(gInfo, 3));
const texLoader = new THREE.TextureLoader();
function groundMap(file, srgb) {
  const t = texLoader.load("ground/" + file);
  t.wrapS = t.wrapT = THREE.RepeatWrapping;
  t.repeat.set(WIDTH / B.tile, LENGTH / B.tile);
  t.anisotropy = 4;
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  return t;
}
const groundMaps = [groundMap(B.ground + "_baseColor.jpg", true), groundMap(B.ground + "_normal.jpg", false)];
const GROUND_LIFT = { autumn: 1.9, moor: 1.8, pine: 1.95, forest: 1.5, meadow: 1.15, fields: 1.15, desert: 0.95, coast: 1.0, mountains: 1.1, town: 1.2 };
const groundMat = new THREE.MeshStandardMaterial({
  color: new THREE.Color().setScalar(GROUND_LIFT[LAND] || 1.3),
  vertexColors: true, map: groundMaps[0], normalMap: groundMaps[1],
  normalScale: new THREE.Vector2(0.55, 0.55), roughness: wet ? 0.5 : 0.9, metalness: 0,
  envMapIntensity: 0.55, // the sky light washed grass out to neon
});
// The road and its verge are drawn per pixel (user 2026-11-26: "edge of the road gets splotchy and shifts"): as vertex colours the edge
// was blended across whole triangles and crawled as the road wound past the vertices. The shader works out each pixel's distance
// from the road's centre line, so the edge is crisp and steady; the vertex colours carry only the field.
const groundU = { uWindA: { value: new THREE.Vector4() }, uWindP: { value: new THREE.Vector2() }, uSW: { value: 0 }, uTravelled: { value: 0 }, uWindNow: { value: 0 }, uSeed: { value: seed }, uPathC: { value: null }, uVergeC: { value: null }, uFarC: { value: null }, uPathW: { value: 1.6 } };
groundMat.onBeforeCompile = (shader) => {
  Object.assign(shader.uniforms, groundU);
  shader.vertexShader = "attribute vec3 gInfo;\nvarying vec3 vGInfo;\nvarying vec2 vXZ;\n" +
    shader.vertexShader.replace("#include <begin_vertex>", "#include <begin_vertex>\n vGInfo = gInfo; vXZ = vec2(position.x, position.z);");
  shader.fragmentShader = `varying vec3 vGInfo; varying vec2 vXZ;
    uniform float uSW, uTravelled, uWindNow, uSeed, uPathW; uniform vec3 uPathC, uVergeC, uFarC;
    uniform vec4 uWindA; uniform vec2 uWindP;
    float windPathG(float wz) { return uWindA.x * sin(wz * uWindA.y + uWindP.x) + uWindA.z * sin(wz * uWindA.w + uWindP.y); }
    ` + shader.fragmentShader.replace("#include <map_fragment>", `
    float gWz = uTravelled - vXZ.y;
    float gAx = abs(vXZ.x - (windPathG(gWz) - uWindNow));
    float gPath = 1.0 - smoothstep(uPathW - 0.1, uPathW + 0.1, gAx);
    float gVerge = 1.0 - smoothstep(uPathW + 1.3, uPathW + 1.5, gAx);
    float gFar = clamp((length(vXZ) - 45.0) / 75.0, 0.0, 1.0);
    float gRoad = max(gPath, 0.5 * gVerge);
    // The town's pavement: paved slabs with joints between the kerb (4.1 m) and the building fronts (8.8 m), a pale kerb edge.
    float gWalk = uSW * smoothstep(4.0, 4.1, gAx) * (1.0 - smoothstep(8.7, 8.85, gAx));
    float gKerb = uSW * (smoothstep(4.0, 4.05, gAx) - smoothstep(4.22, 4.28, gAx));
    gRoad = max(gRoad, gWalk);
    #ifdef USE_MAP
      vec4 sampledDiffuseColor = texture2D( map, vMapUv );
      float lum = dot(sampledDiffuseColor.rgb, vec3(0.299, 0.587, 0.114));
      sampledDiffuseColor.rgb = mix(sampledDiffuseColor.rgb, vec3(lum * 1.35), max(vGInfo.x, gRoad));
      sampledDiffuseColor.rgb *= mix(1.0, 0.7 + 0.3 * sin(vGInfo.y * 5.0), vGInfo.z);
      diffuseColor *= sampledDiffuseColor;
    #endif`).replace("#include <color_fragment>", `
    vec3 gTint = mix(vColor, mix(uVergeC, uFarC, gFar), gVerge);
    gTint = mix(gTint, mix(uPathC, uFarC, gFar), gPath);
    float gEdge = 0.5 - max(abs(fract(gAx / 1.4) - 0.5), abs(fract(gWz / 1.4) - 0.5));
    float gJoint = 1.0 - smoothstep(0.0, 0.035, gEdge);
    vec3 gSlab = vec3(1.55, 1.52, 1.44) * (1.0 - 0.2 * gJoint) * (0.94 + 0.06 * sin(floor(gAx / 1.4) * 7.0 + floor(gWz / 1.4) * 13.0));
    gTint = mix(gTint, gSlab, gWalk);
    gTint = mix(gTint, vec3(1.9, 1.88, 1.8), gKerb);
    diffuseColor.rgb *= gTint;`);
};
const ground = new THREE.Mesh(groundGeo, groundMat);
scene.add(ground);
const baseX = Float32Array.from({ length: groundGeo.attributes.position.count }, (_, i) => groundGeo.attributes.position.getX(i));
const baseZ = Float32Array.from({ length: groundGeo.attributes.position.count }, (_, i) => groundGeo.attributes.position.getZ(i));

const PATH = 1.6;
const wetK = wet ? 0.7 : 1;
const col = (hex) => new THREE.Color(hex).multiplyScalar(wetK);
const cPath = snowy ? new THREE.Color(0xe8ebef) : col(B.path);
const cVerge = snowy ? new THREE.Color(0xf4f6f9) : col(B.verge);
const cField = snowy ? new THREE.Color(0xfafbfd) : col(B.field);
const cFar = snowy ? new THREE.Color(0xe6eaef) : col(B.far).lerp(fogColour, 0.15);
groundU.uSW.value = B.town ? 1 : 0; groundU.uWindA.value.set(WA1, WK1, WA2, WK2); groundU.uWindP.value.set(WP1, WP2); groundU.uPathC.value = cPath; groundU.uVergeC.value = cVerge; groundU.uFarC.value = cFar;
const tmp = new THREE.Color();
const cropGold = col(0xd8b860), cropGreen = col(0x8fae58);

// Two scales of gentle noise for big colour patches (wicklight: fbm 0.045 and 0.11).
const macro = (x, z) => 0.62 * (0.5 + 0.5 * Math.sin(x * 0.045 + z * 0.031 + seed) * Math.cos(z * 0.045 - x * 0.02)) +
  0.38 * (0.5 + 0.5 * Math.sin(x * 0.11 - z * 0.09 + seed * 2.1));

// Rolling hills away from the trail; the coast falls away to the sea on the right.
function hills(x, wz) {
  const ax = Math.abs(x);
  const away = Math.min(1, Math.max(0, (ax - PATH - 2) / 25));
  let h = B.hills * away * (2.2 * Math.sin(wz * 0.021 + x * 0.05 + seed) + 1.4 * Math.sin(wz * 0.047 - x * 0.08) + 3.5 * away * Math.sin(x * 0.03 + wz * 0.01));
  if (B.sea && x > 9) h = Math.max(-2.6, -(x - 9) * 0.22) + Math.min(0, h) * 0.2;
  return h;
}
// Where a thing at distance wz along the road and x metres to its right stands in the view, and the turn to give it so it follows the road.
const RP = { X: 0, Y: 0, Z: 0, h: 0 };
function roadPos(wz, x) {
  const h = roadHeading(wz);
  RP.X = windPath(wz) - windPath(travelled) + x * Math.cos(h);
  RP.Z = -(wz - travelled) + x * Math.sin(h);
  RP.h = h;
  // The ground under the thing's real spot: its sideways offset also moves it along the road, which on a slope changes the height.
  const slope = elevTable ? (elevAt(wz + 1) - elevAt(wz)) * HILL_GAIN : grade;
  RP.Y = terrainY(x, wz) - x * Math.sin(h) * slope;
  return RP;
}

// ---- state from the app ----
let targetSpeed = 0, speed = 0;
let targetGrade = 0, grade = 0;
let running = false;
let travelled = 0;

// ---- the road's real hills (user 2026-11-26) ----
// With ?prof=start,grade;start,grade;... (the workout's incline plan: metres from the start, percent) the
// road really climbs and falls ahead of you where the workout will ask for it, so a hill is seen coming and
// then climbed. Grades blend over 30 m. Without it (videos, manual) the whole view tilts with the current
// incline, as before.
const PROF = (params.get("prof") || "").split(";").filter(Boolean).map((x) => x.split(",").map(Number)).filter((p) => p.length === 2 && p.every(Number.isFinite)).map((p) => [p[0] - START, p[1]]); // a reload mid-run starts where the runner is
const ELEV_STEP = 2;
let elevTable = null, elevEndGrade = 0, elevNow = 0;
function profGrade(d) { // percent at distance d
  let i = -1;
  for (let k = 0; k < PROF.length; k++) { if (PROF[k][0] <= d) i = k; else break; }
  if (i < 0) return PROF.length ? PROF[0][1] : 0;
  const prev = i > 0 ? PROF[i - 1][1] : PROF[0][1];
  const t = Math.min(1, Math.max(0, (d - PROF[i][0]) / 30));
  return prev + (PROF[i][1] - prev) * t * t * (3 - 2 * t);
}
if (PROF.length) {
  const end = PROF[PROF.length - 1][0] + 1500;
  elevTable = new Float32Array(Math.ceil(end / ELEV_STEP) + 2);
  for (let k = 1; k < elevTable.length; k++) elevTable[k] = elevTable[k - 1] + profGrade((k - 0.5) * ELEV_STEP) / 100 * ELEV_STEP;
  elevEndGrade = PROF[PROF.length - 1][1] / 100;
}
function elevAt(d) {
  if (d <= 0) return d * (profGrade(0) / 100);
  const f = d / ELEV_STEP, k = Math.floor(f);
  if (k >= elevTable.length - 1) return elevTable[elevTable.length - 1] + (d - (elevTable.length - 1) * ELEV_STEP) * elevEndGrade;
  return elevTable[k] + (elevTable[k + 1] - elevTable[k]) * (f - k);
}
/** Metres the road at distance wz is above (or below) the road under the runner. */
// The rise is exaggerated (user 2026-11-26: "I want hills on the course itself"): a 5 % climb read as a gentle slope from a
// rider's eye, so the road climbs HILL_GAIN times its real grade, as a film would show it.
const HILL_GAIN = 2.6;
const rise = (wz) => (elevTable ? (elevAt(wz) - elevNow) * HILL_GAIN : (wz - travelled) * grade);
// Level ground under buildings (user 2026-11-26): the terrain round each building is flattened to the height at its
// centre, over r0 metres, easing back to the hills by r1. Every height in the scene goes through terrainY.
const pads = [];
// The old town's pavements stand 14 cm above the street, from the kerb at 4.1 m out to the building fronts.
const sidewalkLift = (x) => { if (!B.town) return 0; const a = Math.abs(x); return 0.14 * Math.min(1, Math.max(0, (a - 4.0) / 0.25)); };
function terrainY(x, wz) {
  let y = rise(wz) + hills(x, wz) + sidewalkLift(x);
  for (const pad of pads) {
    const dx = x - pad.p.x, dz = wz - pad.p.wz;
    const d2 = dx * dx + dz * dz;
    if (d2 >= pad.r1 * pad.r1) continue;
    const t = Math.min(1, Math.max(0, (Math.sqrt(d2) - pad.r0) / (pad.r1 - pad.r0)));
    y += (pad.y - y) * (1 - t * t * (3 - 2 * t));
  }
  return y;
}
function refreshPads() { for (const pad of pads) pad.y = rise(pad.p.wz) + hills(pad.p.x, pad.p.wz); }
let bob = 0, camYaw = 0;
window.ofitWorld = function (kph, inclinePercent, run) {
  targetSpeed = Math.max(0, Number(kph) || 0) / 3.6;
  if (!elevTable) targetGrade = Math.max(-0.15, Math.min(0.4, (Number(inclinePercent) || 0) / 100));
  running = !!run;
};

function updateGround() {
  const pos = groundGeo.attributes.position;
  const wzNow = travelled;
  for (let i = 0; i < pos.count; i++) {
    const x = baseX[i], z = baseZ[i];
    const ahead = -z;
    const wz = wzNow + ahead;
    const dx = x - (windPath(wz) - windPath(wzNow));
    pos.setY(i, terrainY(dx, wz));
    const ax = Math.abs(dx);
    // Vertex colours are the field only; the road and verge are drawn per pixel in the shader.
    tmp.copy(cField).multiplyScalar(0.82 + 0.3 * macro(x, wz)); // big colour patches
    // Far ground reads as grass, not grey mist (wicklight: blend to a far colour 45-120 m).
    const d = Math.hypot(x, ahead);
    tmp.lerp(cFar, Math.min(1, Math.max(0, (d - 45) / 75)));
    // Farm fields: crop rows beyond the hedges, ripe wheat on the left, green crops on the right.
    if (B.crops && ax > 5.2 && !snowy) {
      tmp.copy(dx < 0 ? cropGold : cropGreen).multiplyScalar(0.9 + 0.2 * macro(x, wz)); // rows: in the shader
      tmp.lerp(cFar, Math.min(1, Math.max(0, (d - 60) / 90)));
    }
    if (B.sea && dx > 14) tmp.lerp(new THREE.Color(0xc8b994), Math.min(1, (dx - 14) / 6)); // wet sand by the water
    colors[i * 3] = tmp.r; colors[i * 3 + 1] = tmp.g; colors[i * 3 + 2] = tmp.b;
    const crop = B.crops && ax > 5.2 && !snowy ? 1 - Math.min(1, Math.max(0, (d - 60) / 90)) : 0;
    gInfo[i * 3] = crop * 0.9;
    gInfo[i * 3 + 1] = dx;
    gInfo[i * 3 + 2] = crop;
  }
  pos.needsUpdate = true;
  groundGeo.attributes.color.needsUpdate = true;
  groundGeo.attributes.gInfo.needsUpdate = true;
  groundGeo.computeVertexNormals();
}

// ---- trees, built once per kind (three variants each), from the owner's wicklight textures ----
const tex = (file, srgb = true) => {
  const t = texLoader.load("flora/" + file);
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  t.anisotropy = 4;
  return t;
};
const barkTex = tex("bark.png"); barkTex.wrapS = barkTex.wrapT = THREE.RepeatWrapping; barkTex.repeat.set(1, 2);
const birchBarkTex = tex("birch_bark.png"); birchBarkTex.wrapS = birchBarkTex.wrapT = THREE.RepeatWrapping; birchBarkTex.repeat.set(1, 2);
const leafTex = { oak: tex("oak_foliage_leaf.png"), birch: tex("birch_foliage_leaf.png"), pine: tex("pine_foliage_leaf.png") };
// wicklight's mapping: the sheet wraps twice round a lobe and once from bottom to top.
for (const t of Object.values(leafTex)) { t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(2, 1); }

// The leaf sheets are already painted their colour, so wicklight tints them white: a tint on top
// is what made crowns dark and splotchy. Only a small per-tree variation here; autumn and snow
// recolour (lightened, so the sheet's own shading stays).
function leafColour(base, autumnHex) {
  const c = new THREE.Color(0xffffff);
  if (B.autumn && autumnHex) c.set(autumnHex).lerp(new THREE.Color(0xffffff), 0.5);
  if (snowy) c.lerp(new THREE.Color(0xeef2f6), 0.5);
  c.offsetHSL((rand() - 0.5) * 0.03, 0, (rand() - 0.5) * 0.08);
  return c;
}
// wicklight's foliage shader: lambert wrap lighting, no specular, both sides, alpha scissor 0.5.
// Lambert (no specular or environment glints) plus a little self-light from the sheet itself
// stands in for the wrap, so the shaded side reads as deep leaves, not black patches.
const leafMaterial = (map, colour, height) => sway(new THREE.MeshLambertMaterial({
  map, color: colour, alphaTest: 0.5, side: THREE.DoubleSide,
  emissive: new THREE.Color(colour).multiplyScalar(night ? 0.04 : 0.22), emissiveMap: map,
}), 0.06 * height / 8, height);

// A trunk: 8 sides, 3 segments, tapering to 55 %, a little bowed and uneven.
function trunk(h, r, birch) {
  const g = new THREE.CylinderGeometry(r * 0.55, r, h, 8, 3);
  const p = g.attributes.position;
  const bowX = (rand() - 0.5) * 0.36, bowZ = (rand() - 0.5) * 0.36;
  for (let i = 0; i < p.count; i++) {
    const y = p.getY(i) / h + 0.5;
    const k = 1 + (rand() - 0.5) * 0.12;
    p.setXYZ(i, p.getX(i) * k + bowX * Math.sin(y * Math.PI), p.getY(i), p.getZ(i) * k + bowZ * Math.sin(y * Math.PI));
  }
  g.translate(0, h / 2, 0);
  g.computeVertexNormals();
  return new THREE.Mesh(g, new THREE.MeshStandardMaterial({ map: birch ? birchBarkTex : barkTex, color: snowy ? 0xdfe3e8 : 0xffffff, roughness: 1 }));
}
// A jittered spheroid lobe for a broadleaf crown.
function lobe(r, squash, x, y, z) {
  const g = new THREE.SphereGeometry(r, 9, 5);
  const p = g.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const k = 1 + (rand() - 0.5) * 0.2;
    p.setXYZ(i, p.getX(i) * k, p.getY(i) * k * squash, p.getZ(i) * k);
  }
  g.translate(x, y, z);
  return g;
}
// A faceted conifer crown: a cone of bands, each a little wider or narrower.
function cone(h, r, base) {
  const g = new THREE.ConeGeometry(r, h, 9, 6, true);
  const p = g.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const t = p.getY(i) / h + 0.5;
    const k = (0.88 + rand() * 0.26) * (t > 0.98 ? 1 : 1);
    const a = (rand() - 0.5) * 0.18;
    const x = p.getX(i) * k, z = p.getZ(i) * k;
    p.setXYZ(i, x * Math.cos(a) - z * Math.sin(a), p.getY(i), x * Math.sin(a) + z * Math.cos(a));
  }
  g.translate(0, base + h / 2, 0);
  return g;
}

const KINDS = {
  // Real sizes (an oak is 12-20 m): from a runner's eye at 1.65 m, smaller trees read as shrubs.
  oak: () => broadleaf(11, 0.4, 3.6, 0.8, leafTex.oak, 0x8cb860, 0xd8a040, false),
  bigOak: () => broadleaf(15, 0.6, 5.0, 0.75, leafTex.oak, 0x7ea85a, 0xc88a38, false),
  maple: () => broadleaf(12, 0.36, 3.6, 0.9, leafTex.oak, 0x86b45c, 0xd0582c, false),
  birch: () => broadleaf(10.5, 0.2, 3.1, 1.15, leafTex.birch, 0xa8c868, 0xe8c84a, true), // a broad crown low on a shorter trunk: the 13 m stick with a ball on top read as a telephone pole
  poplar: () => column(18, 0.3, leafTex.birch, 0x8cb45a),
  sapling: () => broadleaf(3.5, 0.08, 1.2, 0.9, leafTex.oak, 0x9cc468, 0xe0a848, false),
  bush: () => shrub(1.1, leafTex.oak, 0x7ea456),
  shrub: () => shrub(0.7, leafTex.pine, 0x8a9a5e),
  pine: () => conifer(13, 0.3, 3.5, 0.22, leafTex.pine, 0x4e8050), // fuller and lower-skirted: the old 16 m with a bare lower half read as telephone poles (user 2026-11-26)
  spruce: () => conifer(18, 0.4, 3.0, 0.2, leafTex.pine, 0x3a6a46),
  fir: () => conifer(12, 0.34, 3.0, 0.15, leafTex.pine, 0x4a7a4a),
  dead: () => deadTree(),
  cactus: () => cactus(),
};
// ---- real models (vinish.dev, CC BY 4.0; credits in CREDITS.txt), simplified for the tablet ----
// Loaded once per page for the kinds this biome uses; each tree is a clone sharing the model's geometry
// and materials. Leaves sway like the drawn trees' leaves do. If a model fails to load the kind is dropped.
const GLB_FILES = {
  g_oak: "oak-tree", g_birch: "birch-tree", g_pine: "pine-tree", g_maple: "autumn-maple", g_cypress: "italian-cypress", g_acacia: "acacia-tree",
  g_saguaro: "saguaro-cactus", g_dead: "dead-tree", g_roundbush: "round-bush", g_fern: "fern", g_shrub: "flowering-shrub", g_wildflower: "wildflower-patch",
  g_palm: "fan-palm", g_spruce: "snowy-spruce", g_apple: "apple-tree", g_stump: "tree-stump", g_coconut: "coconut-palm", g_banana: "banana-plant",
  g_bamboo: "bamboo-clump", g_monstera: "monstera", g_log: "fallen-log", g_cottage: "stone-cottage", g_barn: "barn", g_silo: "silo", g_bale: "round-bale",
  g_beachhouse: "beach-house", g_cabin: "log-cabin", g_aframe: "a-frame-cabin", g_family: "family-house", g_tiny: "tiny-house",
  g_grass: "grass-tuft", g_tallgrass: "tall-grass", g_drygrass: "dry-grass", g_clover: "clover-patch", g_lavender: "lavender", g_poppies: "poppies", g_daisies: "daisies",
  g_daffodils: "daffodils", g_meadow: "meadow-patch", g_sword: "sword-fern", g_bracken: "bracken-fern",
  g_townhouses: "townhouses", g_victorian: "victorian-house", g_pastel: "pastel-townhouses", g_flowershop: "flower-shop", g_apt1: "apartment-block-01",
  g_apt2: "apartment-block-02", g_clock: "clock-tower", g_cherry: "cherry-blossom-tree", g_streetlight: "street-light", g_hydrant: "fire-hydrant",
  g_bikerack: "bike-rack", g_bin: "litter-bin", g_busstop: "bus-stop", g_sailboat: "sailboat", g_fishing: "fishing-boat", g_rowboat: "rowboat",
  g_lighthouse: "red-and-white-lighthouse", g_stonewall: "moss-covered-stone-wall", g_mossrock: "moss-covered-rock", g_mosslog: "moss-covered-log",
  g_mossstump: "mossy-tree-stump", g_fence: "fence", g_mesa: "desert-mesa", g_arch: "rock-arch",
  g_boxwood: "boxwood-ball", g_berry: "berry-bush", g_redbush: "red-autumn-bush", g_hedge: "tall-privet-hedge", g_juniper: "spreading-juniper", g_hydrangea: "hydrangea-bush",
  g_granite: "granite-boulder", g_mossy: "mossy-boulders", g_pile: "rock-pile", g_snowyrocks: "snowy-rocks",
};
// The ground cover (the old crossed-card clumps) is now models: each clump name is a mix of these.
const CLUMP_MODELS = { lush: ["g_grass", "g_tallgrass", "g_clover"], dry: ["g_drygrass", "g_tallgrass"], flower: ["g_daisies", "g_poppies", "g_meadow", "g_daffodils"], heather: ["g_lavender"] };
const CLUMP_HEIGHT = { g_grass: 0.45, g_tallgrass: 0.9, g_drygrass: 0.7, g_clover: 0.25, g_lavender: 0.7, g_poppies: 0.75, g_daisies: 0.5, g_daffodils: 0.6, g_meadow: 0.5, g_sword: 0.8, g_bracken: 1.0 };
const ROCK_KINDS = new Set(["g_granite", "g_mossy", "g_pile", "g_snowyrocks"]);
// Set dressing, the town, the coast: more models a biome loads (the old code-drawn logs, fences, walls, barns, boats and houses are gone).
const EXTRA = {
  forest: ["g_mosslog", "g_mossstump"], pine: ["g_mosslog", "g_mossstump"], autumn: ["g_mosslog", "g_mossstump"],
  meadow: ["g_fence", "g_barn", "g_silo", "g_bale"], fields: ["g_barn", "g_silo", "g_bale"], moor: ["g_stonewall", "g_mossrock", "g_pile"], mountains: ["g_pile"],
  desert: ["g_mesa", "g_arch"], coast: ["g_lighthouse", "g_sailboat", "g_fishing", "g_rowboat", "g_mosslog"],
  town: ["g_townhouses", "g_victorian", "g_pastel", "g_flowershop", "g_apt1", "g_apt2", "g_clock", "g_cherry", "g_oak", "g_maple", "g_streetlight", "g_hydrant", "g_bikerack", "g_bin", "g_busstop"],
};
// Size each model is shown at (a multiplier on its own real-world size).
const GLB_SCALE = { g_oak: 1.2, g_birch: 1.3, g_pine: 1.1, g_maple: 1.25, g_cypress: 1.1, g_acacia: 1.2, g_spruce: 1.1, g_palm: 1.0, g_apple: 1.3, g_coconut: 1.1, g_banana: 1.3, g_bamboo: 1.2, g_cottage: 1.0, g_barn: 1.0, g_cabin: 1.0, g_aframe: 1.0, g_family: 1.0, g_tiny: 1.0 };
// How many buildings each landscape has, and which models (a few, spread along the road, never the same one twice running).
const HOUSE_SETS = {
  forest: [["g_cabin", "g_cottage"], 3], pine: [["g_cabin", "g_aframe"], 3], mountains: [["g_aframe", "g_cabin"], 2], autumn: [["g_cottage", "g_cabin"], 4],
  meadow: [["g_cottage", "g_family", "g_tiny"], 4], fields: [["g_family", "g_cottage", "g_tiny"], 4], moor: [["g_cottage"], 3], coast: [["g_beachhouse", "g_tiny"], 4],
  tuscany: [["g_cottage", "g_family", "g_tiny"], 4],
};
const HOUSE_KINDS = new Set(["g_townhouses", "g_victorian", "g_pastel", "g_flowershop", "g_apt1", "g_apt2", "g_clock", "g_cottage", "g_barn", "g_silo", "g_beachhouse", "g_cabin", "g_aframe", "g_family", "g_tiny"]);
const BUILDING_PROPS = new Set(["g_streetlight", "g_busstop", "g_hydrant", "g_bikerack", "g_bin", "g_fence", "g_lighthouse", "g_sailboat", "g_fishing", "g_rowboat"]);
const LEAFY = /leaf|leaves|needle|crown|frond|flower|petal|spray/i;
const GLB = {};
{
  const need = new Set([...B.trees, ...(B.rockKinds || []), ...B.clumps.flatMap((c) => CLUMP_MODELS[c] || []), ...(EXTRA[LAND] || []), ...((HOUSE_SETS[LAND] || [[]])[0])].filter((k) => GLB_FILES[k]));
  if (B.town) need.add("g_oak");
  if (B.hedges) need.add("g_hedge");
  await Promise.all([...need].map(async (k) => {
    try {
      const gltf = await new GLTFLoader().loadAsync("models/" + GLB_FILES[k] + ".glb");
      const model = gltf.scene;
      const box = new THREE.Box3().setFromObject(model);
      const height = Math.max(box.max.y - box.min.y, 0.5), size = box.getSize(new THREE.Vector3());
      model.traverse((o) => {
        if (!o.isMesh) return;
        const m = o.material.clone();
        const building = HOUSE_KINDS.has(k) || BUILDING_PROPS.has(k);
        // Buildings are solid (user 2026-11-26: "a lot of the town buildings are semi transparent"): their glass is not blended or cut away.
        if (building) { m.transparent = false; m.opacity = 1; m.alphaTest = 0; m.depthWrite = true; if (/glass|window|pane/i.test(m.name || "")) m.color.multiplyScalar(0.45); }
        const leafy = !building && (LEAFY.test(o.name + " " + (o.parent ? o.parent.name : "")) || m.alphaTest > 0 || m.transparent);
        if (leafy) {
          m.side = THREE.DoubleSide; m.alphaTest = Math.max(m.alphaTest, 0.5); m.transparent = false; m.depthWrite = true;
          sway(m, 0.06 * height / 8, height);
        }
        if (snowy && !ROCK_KINDS.has(k)) m.color.lerp(new THREE.Color(0xdfe5ea), 0.4);
        o.material = m;
      });
      if (ROCK_KINDS.has(k)) model.scale.setScalar(2.2 / Math.max(size.x, size.y, size.z, 0.1)); // rocks are sized like the drawn ones
      else if (GLB_SCALE[k]) model.scale.setScalar(GLB_SCALE[k]);
      const wrap = new THREE.Group(); wrap.add(model);
      GLB[k] = wrap;
    } catch (e) { console.log("model " + k + " failed: " + e); }
  }));
  for (const k of Object.keys(GLB)) KINDS[k] = () => { const o = GLB[k].clone(); if (HOUSE_KINDS.has(k)) o.userData.house = true; return o; };
  // A biome never asks for a kind that did not load.
  if (HOUSE_SETS[LAND]) HOUSE_SETS[LAND][0] = HOUSE_SETS[LAND][0].filter((k) => GLB[k]);
  B.trees = B.trees.filter((k) => !GLB_FILES[k] || GLB[k]);
  if (B.rockKinds) B.rockKinds = B.rockKinds.filter((k) => GLB[k]);
  if (!B.trees.length) B.trees = ["oak"];
}

function broadleaf(h, r, cr, squash, map, colour, autumn, birch) {
  // Autumn: a green sheet cannot be tinted orange (it turned muddy), so every broadleaf wears the
  // golden birch sheet, warmed toward its own autumn colour by leafColour.
  if (B.autumn) map = leafTex.birch;
  const g = new THREE.Group();
  const th = h * 0.7;
  g.add(trunk(th, r, birch));
  // wicklight's crowns: a core lobe and one to three side lobes (birch two, slimmer), each a
  // jittered spheroid wearing the whole leaf sheet. Many small overlapping lobes looked splotchy.
  const lobes = [];
  const cy = h - cr * 1.1;
  lobes.push(lobe(cr, squash, 0, cy, 0));
  const n = birch ? 2 : 2 + (h > 13 ? 1 : 0);
  const a0 = rand() * Math.PI * 2;
  for (let i = 0; i < n; i++) {
    const a = a0 + (i / n) * Math.PI * 2 + (rand() - 0.5) * 0.8, off = cr * (0.5 + rand() * 0.4);
    lobes.push(lobe(cr * (0.62 + rand() * 0.18), squash, Math.cos(a) * off, cy + (rand() - 0.35) * cr * 0.6, Math.sin(a) * off));
  }
  g.add(new THREE.Mesh(mergeGeometries(lobes), leafMaterial(map, leafColour(colour, autumn), h)));
  // The dark heart (see coreMaterial): one lobe just inside the main one.
  g.add(new THREE.Mesh(lobe(cr * 0.82, squash, 0, cy, 0), coreMaterial(B.autumn ? 0x5a3a18 : birch ? 0x3a4a22 : 0x26401e, h)));
  return g;
}
function column(h, r, map, colour) {
  const g = new THREE.Group();
  g.add(trunk(h * 0.4, r, false));
  const lobes = [lobe(2.0, 3.4, 0, h * 0.55, 0), lobe(1.5, 2.6, 0.4, h * 0.78, 0.3), lobe(1.3, 2.4, -0.4, h * 0.4, -0.2)];
  g.add(new THREE.Mesh(mergeGeometries(lobes), leafMaterial(map, leafColour(colour, 0xe0c040), h)));
  return g;
}
function shrub(r, map, colour) {
  const g = new THREE.Group();
  const lobes = [];
  for (let i = 0; i < 3; i++) lobes.push(lobe(r * (0.7 + rand() * 0.4), 0.75, (rand() - 0.5) * r, r * 0.55, (rand() - 0.5) * r));
  g.add(new THREE.Mesh(mergeGeometries(lobes), leafMaterial(map, leafColour(colour, 0xb87838), 2)));
  return g;
}
// A solid, dark heart inside every crown, so the gaps in the carved leaf sheet show deeper
// foliage, not sky straight through (user 2026-11-25: "too thin, like a cheap fake Christmas
// tree"). Dark, matte, no texture: it is only ever seen through the leaves.
function coreMaterial(hex, height) {
  const c = new THREE.Color(hex);
  if (snowy) c.lerp(new THREE.Color(0xc8d0d8), 0.35);
  return sway(new THREE.MeshLambertMaterial({ color: c }), 0.06 * height / 8, height);
}
// Conifers as real spruces and pines grow: tiers of drooping branch skirts, overlapping, each
// narrower than the one below, round a solid dark core.
function conifer(h, r, cr, start, map, colour) {
  const g = new THREE.Group();
  g.add(trunk(h * 0.8, r, false));
  const base = h * start, H = h - base + 0.4;
  const width = cr * (0.9 + rand() * 0.3);
  const tiers = [];
  const n = 5 + Math.floor(rand() * 2);
  for (let i = 0; i < n; i++) {
    const t = i / n;
    tiers.push(cone(H * 0.36, width * (1 - t * 0.78) * (0.92 + rand() * 0.16), base + H * t * 0.72));
  }
  g.add(new THREE.Mesh(mergeGeometries(tiers), leafMaterial(map, leafColour(colour, null), h)));
  const core = new THREE.ConeGeometry(width * 0.62, H * 0.95, 8, 1);
  core.translate(0, base + H * 0.95 / 2, 0);
  g.add(new THREE.Mesh(core, coreMaterial(0x1c3322, h)));
  return g;
}
function deadTree() {
  const g = new THREE.Group();
  const h = 3.5 + rand() * 2.5;
  g.add(trunk(h, 0.2, false));
  const parts = [];
  // Gnarled, not a pole: many long limbs that fork, from low on the trunk to the top, and a lean.
  for (let i = 0; i < 8; i++) {
    const len = 1.3 + rand() * 1.5, lean = (rand() < 0.5 ? -1 : 1) * (0.6 + rand() * 0.7), spin = rand() * Math.PI * 2;
    const y = h * (0.3 + rand() * 0.65);
    const b = new THREE.CylinderGeometry(0.025, 0.08, len, 5);
    b.translate(0, len / 2, 0); b.rotateZ(lean); b.rotateY(spin); b.translate(0, y, 0);
    parts.push(b);
    // A fork growing from the end of the limb.
    const tip = new THREE.Vector3(0, len, 0).applyAxisAngle(new THREE.Vector3(0, 0, 1), lean).applyAxisAngle(new THREE.Vector3(0, 1, 0), spin);
    const flen = len * 0.55;
    const f = new THREE.CylinderGeometry(0.012, 0.035, flen, 4);
    f.translate(0, flen / 2, 0); f.rotateZ((rand() < 0.5 ? -1 : 1) * (0.5 + rand() * 0.6)); f.rotateY(rand() * Math.PI * 2);
    f.translate(tip.x, tip.y + y, tip.z);
    parts.push(f);
  }
  g.add(new THREE.Mesh(mergeGeometries(parts), new THREE.MeshStandardMaterial({ map: barkTex, color: 0xb8a898, roughness: 1 })));
  g.rotation.z = (rand() - 0.5) * 0.25; g.rotation.x = (rand() - 0.5) * 0.25;
  return g;
}
// A saguaro: a ribbed column with one to three upturned arms.
const cactusTex = (() => {
  const c = document.createElement("canvas"); c.width = 64; c.height = 8;
  const x = c.getContext("2d");
  for (let i = 0; i < 64; i++) { const v = 0.75 + 0.25 * Math.cos(i / 64 * Math.PI * 2 * 12); x.fillStyle = `rgb(${Math.round(98 * v)},${Math.round(128 * v)},${Math.round(70 * v)})`; x.fillRect(i, 0, 1, 8); }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
})();
function cactus() {
  const h = 2.5 + rand() * 2.5;
  const parts = [];
  const body = new THREE.CapsuleGeometry(0.28, h, 4, 12); body.translate(0, h / 2 + 0.28, 0); parts.push(body);
  const arms = 1 + Math.floor(rand() * 3);
  for (let i = 0; i < arms; i++) {
    const side = i % 2 ? -1 : 1, y = h * (0.4 + rand() * 0.3), len = 0.7 + rand() * 1.2;
    const across = new THREE.CapsuleGeometry(0.18, 0.5, 3, 10); across.rotateZ(Math.PI / 2); across.translate(side * 0.45, y, 0);
    const upArm = new THREE.CapsuleGeometry(0.18, len, 3, 10); upArm.translate(side * 0.75, y + len / 2, 0);
    const rot = rand() * Math.PI * 2;
    across.rotateY(rot); upArm.rotateY(rot);
    parts.push(across, upArm);
  }
  const g = new THREE.Group();
  g.add(new THREE.Mesh(mergeGeometries(parts.map((p) => p.toNonIndexed())), new THREE.MeshStandardMaterial({ map: cactusTex, color: snowy ? 0xdde4e0 : 0xffffff, roughness: 0.8 })));
  return g;
}

const props = [];
function place(p, wz) {
  const side = rand() < 0.5 ? -1 : 1;
  p.x = side * (p.obj.userData.house ? 16 + rand() * 40 : Math.max(B.near, PATH + 2.2) + Math.pow(rand(), 1.2) * 55);
  if (B.sea && p.x > 8) p.x = -p.x; // nothing grows in the sea
  p.wz = wz;
  if (p.obj.userData.house) { // a building faces the street, a little off square
    p.face = -Math.sign(p.x || 1) * Math.PI / 2 + (rand() - 0.5) * 0.35;
    p.obj.rotation.y = p.face;
    p.obj.scale.setScalar(0.95 + rand() * 0.2);
  } else {
    p.obj.rotation.y = rand() * Math.PI * 2;
    p.obj.scale.setScalar(0.75 + rand() * 0.55);
  }
}
// ---- buildings in a few colour variants (walls, roofs, doors, awnings), so the same model is not the same colours twice ----
const WALL_TINTS = [[1, 1, 1], [1, 0.9, 0.74], [0.8, 0.9, 1], [0.86, 1, 0.84], [1, 0.82, 0.88], [0.72, 0.72, 0.76], [1, 0.96, 0.62], [0.66, 0.78, 0.92], [0.92, 0.7, 0.5], [0.8, 0.86, 0.7]];
const ROOF_TINTS = [[1, 1, 1], [0.7, 0.72, 0.8], [1, 0.8, 0.7], [0.62, 0.66, 0.6], [0.9, 0.78, 0.9]];
const DOORS = [0x7a1f1f, 0x1c3f7a, 0x1f5a35, 0x2b2b2b, 0xb0842a, 0x6a2a6a, 0x1e6a6a];
const AWNINGS = [0x8a1f2a, 0x1f4a8a, 0x1f6a3f, 0xb07a1f, 0x5a2a7a, 0x2a2a2a];
const variantCache = new Map();
const variantMat = (k, m, v) => {
  const key = k + "|" + m.uuid + "|" + v;
  let c = variantCache.get(key);
  if (c) return c;
  c = m;
  const n = m.name || "";
  if (/^(Render|Brick|Stucco|Siding|Stone_Wall|Limestone|Fishscale)/.test(n)) { c = m.clone(); c.color.setRGB(...WALL_TINTS[(v * 3 + n.length) % WALL_TINTS.length]); }
  else if (/^(Roof|Slate)/.test(n)) { c = m.clone(); c.color.setRGB(...ROOF_TINTS[(v + n.length) % ROOF_TINTS.length]); }
  else if (/^Door/.test(n) && !m.map) { c = m.clone(); c.color.set(DOORS[(v * 2 + n.length) % DOORS.length]).multiplyScalar(0.5); }
  else if (/^Awning/.test(n)) { c = m.clone(); c.color.set(AWNINGS[(v + n.length) % AWNINGS.length]); }
  variantCache.set(key, c);
  return c;
};
const colouredBuilding = (k, v) => {
  const o = GLB[k].clone(); o.userData.house = true;
  o.traverse((m) => { if (m.isMesh && m.material) m.material = variantMat(k, m.material, v); });
  return o;
};

(function buildTrees() {
  const variants = {};
  const kinds = [...new Set(B.trees)];
  for (const k of kinds) variants[k] = [KINDS[k](), KINDS[k](), KINDS[k]()];
  for (let i = 0, n = Math.round(B.count * 0.85); i < n; i++) {
    const obj = pick(variants[pick(B.trees)]).clone();
    scene.add(obj);
    const p = { obj, x: 0, wz: 0 };
    place(p, rand() * 300 - 15);
    props.push(p);
    if (obj.userData.house) pads.push({ p, r0: 7, r1: 15, y: 0 });
  }
  // A few buildings, spread along the road, each model in its own colours.
  if (HOUSE_SETS[LAND] && HOUSE_SETS[LAND][0].length) {
    const [kinds, n] = HOUSE_SETS[LAND];
    let lastV = -1;
    for (let i = 0; i < n; i++) {
      const k = kinds[i % kinds.length];
      let v = Math.floor(rand() * 10); if (v === lastV) v = (v + 3) % 10; lastV = v;
      const obj = colouredBuilding(k, v);
      scene.add(obj);
      const p = { obj, x: 0, wz: 0 };
      place(p, i * (300 / n) + rand() * 40 - 15);
      props.push(p);
      pads.push({ p, r0: 7, r1: 15, y: 0 });
    }
  }
  // Hedges along the field lanes.
  if (B.hedges && !GLB.g_hedge) {
    const hedge = [KINDS.bush(), KINDS.bush(), KINDS.bush()];
    for (let i = 0; i < 70; i++) {
      const obj = pick(hedge).clone();
      scene.add(obj);
      const p = { obj, x: 0, wz: 0, hedge: true };
      p.x = (i % 2 ? -1 : 1) * (4.2 + rand() * 0.6); p.wz = rand() * 300 - 15;
      obj.scale.setScalar(0.9 + rand() * 0.4);
      props.push(p);
    }
  }
})();

// ---- the old town: real buildings (vinish.dev) in rows on both sides of a paved street, street trees, lamps and street furniture ----
// Each building faces the street and sits end to end with the next one in its row; one that is passed is moved to the far end of its row.
const town = [];
if (B.town && GLB.g_townhouses) {
  // The models' frontage (width) and depth, in metres, and how often each is used.
  const TOWN = [
    ["g_townhouses", 15.1, 12.2, 3], ["g_victorian", 14.5, 13.8, 3], ["g_pastel", 20.9, 15.7, 2], ["g_flowershop", 6.6, 12.7, 1],
    ["g_apt1", 14.7, 13.6, 2], ["g_apt2", 11.2, 12.6, 2], ["g_clock", 13.2, 13.2, 0.4],
  ].filter(([k]) => GLB[k]);
  // Buildings come from a shuffled deck: every model once before any repeats, never the same twice running, and each in colours of its own.
  const deckOf = () => { const d = TOWN.flatMap(([k, w, dd, n]) => Array(Math.max(1, Math.round(n))).fill([k, w, dd])); for (let i = d.length - 1; i > 0; i--) { const j = Math.floor(rand() * (i + 1)); [d[i], d[j]] = [d[j], d[i]]; } return d; };
  let deck = [], lastKind = "";
  const nextBuilding = () => { if (deck.length < 2) deck = deck.concat(deckOf()); let i = 0; while (deck[i][0] === lastKind && i < deck.length - 1) i++; const b = deck.splice(i, 1)[0]; lastKind = b[0]; return b; };
  let lastVariant = -1;
  const S = 0.85; // a little under life size, so the street reads wide
  for (const side of [-1, 1]) {
    let wz = -20;
    for (let i = 0; i < 40; i++) {
      const [k, mw, md] = nextBuilding();
      let v = Math.floor(rand() * 10); if (v === lastVariant) v = (v + 1 + Math.floor(rand() * 8)) % 10; lastVariant = v;
      const obj = colouredBuilding(k, v);
      const w = mw * S, d = md * S;
      obj.scale.setScalar(S);
      obj.rotation.y = -side * Math.PI / 2; // the front (+z in the model) faces the street
      scene.add(obj);
      town.push({ obj, side, x: side * (8.8 + d / 2), wz: wz + w / 2, w, row: side, base: obj.rotation.y });
      wz += w + (rand() < 0.12 ? 2 + rand() * 3 : 0.1);
    }
  }
  // Street trees on the pavement, a street light between them, and street furniture now and then, on both sides.
  const treeKinds = ["g_cherry", "g_oak", "g_maple"].filter((k) => GLB[k]);
  for (let i = 0; i < 26; i++) {
    const side = i % 2 ? -1 : 1;
    const tree = GLB[pick(treeKinds)].clone(); tree.scale.setScalar(0.4 + rand() * 0.12); tree.rotation.y = rand() * 6;
    scene.add(tree);
    town.push({ obj: tree, x: side * (4.9 + rand() * 0.3), wz: i * 13 + rand() * 4, span: 26 * 13 });
    if (GLB.g_streetlight) {
      const l = GLB.g_streetlight.clone(); l.scale.setScalar(0.62); l.rotation.y = -side * Math.PI / 2; // the arm reaches over the street
      scene.add(l);
      town.push({ obj: l, x: -side * 5.6, wz: i * 13 + 6.5, span: 26 * 13, base: l.rotation.y });
    }
  }
  const furniture = [["g_hydrant", 6, 5.6, 1], ["g_bikerack", 5, 5.4, 1], ["g_bin", 6, 5.5, 1.1], ["g_busstop", 2, 6.0, 1]].filter(([k]) => GLB[k]);
  for (const [k, n, x, sc] of furniture) for (let i = 0; i < n; i++) {
    const side = i % 2 ? -1 : 1;
    const o = GLB[k].clone(); o.scale.setScalar(sc); o.rotation.y = -side * Math.PI / 2;
    scene.add(o);
    town.push({ obj: o, x: side * x, wz: rand() * 340, span: 340, base: o.rotation.y });
  }
}
function updateTown() {
  if (!town.length) return;
  const rowEnd = { "-1": -Infinity, "1": -Infinity };
  for (const t of town) if (t.row) rowEnd[t.row] = Math.max(rowEnd[t.row], t.wz + t.w / 2);
  for (const t of town) {
    if (t.row && t.wz + t.w / 2 < travelled - 15) { t.wz = rowEnd[t.row] + 0.05 + t.w / 2; rowEnd[t.row] = t.wz + t.w / 2; }
    if (t.span && t.wz < travelled - 15) t.wz += t.span;
    const ahead = t.wz - travelled;
    roadPos(t.wz, t.x); t.obj.position.set(RP.X, RP.Y, RP.Z); if (t.base !== undefined) t.obj.rotation.y = t.base - RP.h;
    t.obj.visible = ahead < (t.row ? 185 : 260); // the haze hides what is further; fewer buildings drawn
  }
}

// ---- rocks: faceted noise spheres in the rock texture (wicklight's ProcRock) ----
const rockTex = texLoader.load("ground/rock_baseColor.jpg"); rockTex.colorSpace = THREE.SRGBColorSpace; rockTex.wrapS = rockTex.wrapT = THREE.RepeatWrapping;
const rockMat = new THREE.MeshStandardMaterial({ map: rockTex, color: LAND === "desert" ? 0xd8b088 : LAND === "coast" ? 0xb8b4ac : 0xb0b4b8, roughness: 0.95, flatShading: true });
function rockGeo(squash) {
  const g = new THREE.SphereGeometry(1, 9, 7);
  const p = g.attributes.position;
  const ph = rand() * 10;
  for (let i = 0; i < p.count; i++) {
    const x = p.getX(i), y = p.getY(i), z = p.getZ(i);
    const n = 1 + 0.22 * Math.sin(x * 2.1 + ph) * Math.cos(z * 1.9) + 0.1 * Math.sin(y * 4.3 + x * 3.1) + 0.05 * Math.sin(z * 8.2 + ph);
    p.setXYZ(i, x * n, y * n * squash, z * n);
  }
  g.translate(0, 0.35 * squash, 0);
  g.computeVertexNormals();
  return g;
}
const rockShapes = [rockGeo(0.65), rockGeo(0.75), rockGeo(1.3), rockGeo(0.5)];
const rocks = [];
for (let i = 0; i < B.rocks; i++) {
  const m = B.rockKinds && B.rockKinds.length ? GLB[pick(B.rockKinds)].clone() : new THREE.Mesh(pick(rockShapes), rockMat);
  scene.add(m);
  const r = { obj: m, x: 0, wz: 0 };
  placeRock(r, rand() * 300 - 15);
  rocks.push(r);
}
function placeRock(r, wz) {
  const side = rand() < 0.5 ? -1 : 1;
  r.x = side * (PATH + 2.4 + Math.pow(rand(), 1.4) * 60);
  if (B.sea && r.x > 18) r.x = 14 + rand() * 4; // boulders along the shore
  r.wz = wz;
  r.obj.rotation.y = rand() * Math.PI * 2;
  const k = Math.abs(r.x) < 6 ? 0.25 + rand() * 0.35 : 0.5 + Math.pow(rand(), 2) * (LAND === "mountains" ? 4 : 2);
  r.obj.scale.set(k * (0.8 + rand() * 0.4), k, k * (0.8 + rand() * 0.4));
}

// ---- hedgerows (user 2026-11-26: "hedges all render like lego blocks"): the model's sections laid end to end, no gaps, in one
// instanced mesh per part, so a lane's hedge is one continuous clipped hedge rather than a scatter of boxes ----
const hedgeRows = [];
if (B.hedges && GLB.g_hedge) {
  const wrap = GLB.g_hedge;
  wrap.updateMatrixWorld(true);
  const SECTION = 2.18, HS = 0.8; // a section's length, and the size it is shown at
  const L = SECTION * HS, N = Math.ceil(330 / L);
  const meshes = [];
  wrap.traverse((o) => {
    if (!o.isMesh) return;
    const m = new THREE.InstancedMesh(o.geometry.clone().applyMatrix4(o.matrixWorld), o.material, N * 2);
    m.frustumCulled = false; scene.add(m); meshes.push(m);
  });
  const items = [];
  for (const side of [-1, 1]) for (let i = 0; i < N; i++) items.push({ side, wz: -12 + i * L, h: 0.94 + ((i * 7919) % 13) / 13 * 0.12 });
  hedgeRows.push({ meshes, items, span: N * L, HS });
}
const yAxis = new THREE.Vector3(0, 1, 0), hq2 = new THREE.Quaternion(), hm4 = new THREE.Matrix4(), hq = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), Math.PI / 2), hat = new THREE.Vector3(), hs = new THREE.Vector3();
function updateHedges() {
  for (const row of hedgeRows) {
    row.items.forEach((it, i) => {
      if (it.wz < travelled - 15) it.wz += row.span;
      const x = it.side * 4.6, ahead = it.wz - travelled;
      roadPos(it.wz, x); hat.set(RP.X, RP.Y - 0.03, RP.Z);
      hs.set(row.HS, row.HS * it.h, row.HS);
      hq2.setFromAxisAngle(yAxis, Math.PI / 2 - RP.h);
      hm4.compose(hat, hq2, hs);
      for (const m of row.meshes) m.setMatrixAt(i, hm4);
    });
    for (const m of row.meshes) m.instanceMatrix.needsUpdate = true;
  }
}

function updateProps() {
  for (const p of props) {
    if (p.wz < travelled - 15) {
      if (p.hedge) p.wz = travelled + 280 + rand() * 25; else place(p, travelled + 280 + rand() * 25);
    }
    const ahead = p.wz - travelled;
    roadPos(p.wz, p.x); p.obj.position.set(RP.X, RP.Y - 0.05, RP.Z); if (p.obj.userData.house) p.obj.rotation.y = p.face - RP.h;
    p.obj.visible = ahead < 320;
  }
  for (const r of rocks) {
    if (r.wz < travelled - 15) placeRock(r, travelled + 280 + rand() * 25);
    const ahead = r.wz - travelled;
    roadPos(r.wz, r.x); r.obj.position.set(RP.X, RP.Y - 0.15 * r.obj.scale.y, RP.Z);
    r.obj.visible = ahead < 320;
  }
}

// ---- grass, flowers and crops: three crossed cards per clump, coloured per clump, rooted ----
const clumpGeo = (() => {
  const parts = [];
  for (let i = 0; i < 3; i++) { const a = new THREE.PlaneGeometry(1.1, 0.7); a.translate(0, 0.35, 0); a.rotateY(i * Math.PI / 3); parts.push(a); }
  return mergeGeometries(parts);
})();
function clumpMaterial(file, colour) {
  const m = new THREE.MeshStandardMaterial({ map: tex(file), color: colour, alphaTest: 0.4, side: THREE.DoubleSide, roughness: 1 });
  // Darker at the root, lighter at the tips, so clumps sit in the ground.
  m.onBeforeCompile = (shader) => {
    shader.uniforms.uTime = wind;
    shader.vertexShader = "uniform float uTime;\nvarying float vH;\n" + shader.vertexShader.replace("#include <begin_vertex>",
      `#include <begin_vertex>
      vH = clamp(position.y / 0.7, 0.0, 1.0);
      vec3 at = instanceMatrix[3].xyz;
      transformed.x += sin(uTime * 1.6 + at.x * 0.16 + at.z * 0.16) * 0.14 * vH * vH;`);
    shader.fragmentShader = "varying float vH;\n" + shader.fragmentShader.replace("#include <color_fragment>",
      "#include <color_fragment>\n diffuseColor.rgb *= mix(0.58, 1.14, pow(vH, 0.6));");
  };
  return m;
}
const clumps = [];
// A clump of one model: an instanced mesh for each part of the model, all sharing the same placements.
function addModelClumps(kind, n, xFn, scale) {
  const wrap = GLB[kind];
  if (!wrap) return;
  wrap.updateMatrixWorld(true);
  const box = new THREE.Box3().setFromObject(wrap);
  const base = (CLUMP_HEIGHT[kind] || 0.6) / Math.max(box.max.y - box.min.y, 0.05);
  const meshes = [];
  wrap.traverse((o) => {
    if (!o.isMesh) return;
    const geo = o.geometry.clone().applyMatrix4(o.matrixWorld);
    const m = new THREE.InstancedMesh(geo, o.material, n);
    m.frustumCulled = false;
    scene.add(m); meshes.push(m);
  });
  const items = [];
  for (let i = 0; i < n; i++) items.push({ x: xFn(), wz: rand() * 120 - 10, s: base * (scale[0] + rand() * (scale[1] - scale[0])), r: rand() * Math.PI * 2, xFn });
  clumps.push({ meshes, items });
}
function addClumps(file, n, xFn, colour, scale) {
  const mesh = new THREE.InstancedMesh(clumpGeo, clumpMaterial(file, colour), n);
  const items = [];
  const c = new THREE.Color();
  for (let i = 0; i < n; i++) {
    items.push({ x: xFn(), wz: rand() * 120 - 10, s: scale[0] + rand() * (scale[1] - scale[0]), r: rand() * Math.PI, xFn });
    c.setHSL(0, 0, 0.78 + rand() * 0.3);
    mesh.setColorAt(i, c);
  }
  scene.add(mesh);
  clumps.push({ meshes: [mesh], items });
}
// Nothing grows on the road or its verge (user 2026-11-26): ground cover starts well beyond the path's edge.
const trailSide = () => (rand() < 0.5 ? -1 : 1) * (PATH + 1.5 + Math.pow(rand(), 1.6) * 16);
const perKind = Math.round(B.clumpN * (snowy ? 0.4 : 1));
for (const name of B.clumps) {
  const kinds = (CLUMP_MODELS[name] || []).filter((k) => GLB[k]);
  if (!kinds.length) { addClumps("clump_" + name + ".png", perKind, trailSide, snowy ? 0xdde2e8 : 0xffffff, [0.7, 1.5]); continue; }
  for (const k of kinds) addModelClumps(k, Math.max(6, Math.round(perKind * 0.3 / kinds.length)), trailSide, [0.7, 1.5]); // ground cover is sparse: it cost frames (user 2026-11-26)
}
// Fields: rows of ripe crops on both sides of the lane, beyond the hedges.
if (B.crops && !snowy) {
  addClumps("clump_dry.png", 520, () => (rand() < 0.5 ? -1 : 1) * (6 + Math.floor(rand() * 40) * 0.9), 0xf0d070, [0.9, 1.2]);
  addClumps("clump_lush.png", 260, () => (rand() < 0.5 ? -1 : 1) * (6 + Math.floor(rand() * 40) * 0.9), 0xc8d880, [0.9, 1.2]);
}
const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), up = new THREE.Vector3(0, 1, 0), at = new THREE.Vector3(), scl = new THREE.Vector3();
function updateClumps() {
  for (const c of clumps) {
    c.items.forEach((it, i) => {
      if (it.wz < travelled - 8) { it.wz = travelled + 110 + rand() * 10; it.x = it.xFn(); }
      if (B.sea && it.x > 12) it.x = -it.x;
      const ahead = it.wz - travelled;
      // Clumps grow out of the ground in the last stretch, so nothing pops in.
      const grow = Math.min(1, Math.max(0, (118 - ahead) / 8));
      roadPos(it.wz, it.x); at.set(RP.X, RP.Y - 0.06, RP.Z);
      q.setFromAxisAngle(up, it.r);
      scl.setScalar(it.s * grow);
      m4.compose(at, q, scl);
      for (const m of c.meshes) m.setMatrixAt(i, m4);
    });
    for (const m of c.meshes) m.instanceMatrix.needsUpdate = true;
  }
}

// ---- the sea, for the coast ----
let sea = null;
if (B.sea) {
  const g = new THREE.PlaneGeometry(900, 900, 1, 1);
  g.rotateX(-Math.PI / 2);
  sea = new THREE.Mesh(g, new THREE.MeshStandardMaterial({ color: night ? 0x0a1420 : grey ? 0x4a5a62 : 0x2a6f8a, roughness: 0.12, metalness: 0.1, transparent: true, opacity: 0.92 }));
  sea.position.set(470, -1.3, -300);
  scene.add(sea);
  // Surf: a pale band where the waves break.
  const surf = new THREE.Mesh(new THREE.PlaneGeometry(3, 900), new THREE.MeshBasicMaterial({ color: 0xf4f6f6, transparent: true, opacity: 0.55 }));
  surf.rotation.x = -Math.PI / 2;
  surf.position.set(20.5, -1.25, -300);
  scene.add(surf);
  sea.userData.surf = surf;
}

// ---- a mountain range all round the horizon, for the mountains ----
// One ring, not separate cones (they read as tents): a ridged noise profile round the compass
// gives peaks, saddles and cols; each ridge rises from its foot to a crest and falls behind it.
// Rock below, snow only on the high crests, hazed toward the sky colour, matte.
if (B.peaks) {
  const A = 360, R = 9, inner = 330, outer = 560;
  const ph = rand() * 10;
  const ridge = (a) => {
    let h = 0, amp = 1, f = 3;
    for (let o = 0; o < 4; o++) { h += amp * Math.pow(1 - Math.abs(Math.sin(a * f + ph * (o + 1))), 2); amp *= 0.5; f *= 2.3; }
    return h / 1.875; // 0..1
  };
  const pos = [], cols = [], idx = [];
  const rockC = new THREE.Color(0x8a8e98), darkC = new THREE.Color(0x585c66), snowC = new THREE.Color(0xeef2f7), c = new THREE.Color();
  for (let i = 0; i <= A; i++) {
    const a = (i / A) * Math.PI * 2;
    const top = 90 + 270 * ridge(a);
    for (let r = 0; r <= R; r++) {
      const t = r / R; // 0 near foot, 1 far foot
      const prof = Math.pow(Math.sin(Math.PI * Math.min(1, t * 1.15)), 0.7);
      const detail = 1 + 0.08 * Math.sin(a * 61 + r * 1.7) + 0.05 * Math.sin(a * 137 + r * 3.1);
      const y = -25 + top * prof * detail;
      const rad = inner + (outer - inner) * t;
      pos.push(Math.cos(a) * rad, y, Math.sin(a) * rad);
      const hRel = (y + 25) / 360;
      const snowLine = 0.4 + 0.05 * Math.sin(a * 23 + ph);
      if (snowy || hRel > snowLine) c.copy(snowC); else c.copy(rockC).lerp(darkC, 0.5 + 0.5 * Math.sin(a * 41 + r));
      c.lerp(fogColour, WEATHER === "fog" ? 0.92 : grey ? 0.55 : 0.38);
      cols.push(c.r, c.g, c.b);
    }
  }
  for (let i = 0; i < A; i++) for (let r = 0; r < R; r++) {
    const p0 = i * (R + 1) + r, p1 = (i + 1) * (R + 1) + r;
    idx.push(p0, p1, p0 + 1, p1, p1 + 1, p0 + 1);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute("color", new THREE.Float32BufferAttribute(cols, 3));
  g.setIndex(idx);
  g.computeVertexNormals();
  // Out of the fog's reach (it would wash them out); the haze is in their colours instead.
  const range = new THREE.Mesh(g, new THREE.MeshBasicMaterial({ vertexColors: true, fog: false, side: THREE.DoubleSide }));
  range.userData.fx = true;
  scene.add(range);
}

// ---- rain and snow: particles in a box that travels with the runner ----
let precip = null;
if (wet || snowy) {
  const n = wet ? 1600 : 2200;
  const box = { x: 40, y: 22, z: 60 };
  const p = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) p.set([(rand() - 0.5) * box.x, rand() * box.y, -rand() * box.z + 6], i * 3);
  if (wet) {
    const segs = new Float32Array(n * 6);
    const g = new THREE.BufferGeometry();
    g.setAttribute("position", new THREE.BufferAttribute(segs, 3));
    scene.add(new THREE.LineSegments(g, new THREE.LineBasicMaterial({ color: night ? 0x8090a8 : 0xc4ccd6, transparent: true, opacity: 0.55 })));
    precip = { kind: "rain", p, n, box, g, segs };
  } else {
    const g = new THREE.BufferGeometry();
    g.setAttribute("position", new THREE.BufferAttribute(p, 3));
    scene.add(new THREE.Points(g, new THREE.PointsMaterial({ color: 0xffffff, size: 0.09, transparent: true, opacity: 0.9 })));
    precip = { kind: "snow", p, n, box, g };
  }
}
function updatePrecip(dt) {
  if (!precip) return;
  const { p, n, box } = precip;
  const fall = precip.kind === "rain" ? 16 : 1.3;
  for (let i = 0; i < n; i++) {
    let x = p[i * 3], y = p[i * 3 + 1], z = p[i * 3 + 2];
    y -= fall * dt;
    z += speed * dt;
    if (precip.kind === "snow") x += Math.sin((y + i) * 0.7) * 0.3 * dt; else x += 1.2 * dt;
    if (y < 0 || z > 8) { y = box.y * (0.6 + rand() * 0.4); z = -rand() * box.z + 6; x = (rand() - 0.5) * box.x; }
    p[i * 3] = x; p[i * 3 + 1] = y; p[i * 3 + 2] = z;
    if (precip.kind === "rain") precip.segs.set([x, y, z, x - 0.05, y + 0.55, z], i * 6);
  }
  precip.g.attributes.position.needsUpdate = true;
}

// ---- the trail map ----
const mapCanvas = document.getElementById("map");
if (params.get("preview")) mapCanvas.style.display = "none"; // card pictures (preview/*.jpg) have no map
if (params.get("mapcorner")) { mapCanvas.style.top = "12px"; mapCanvas.style.right = "12px"; } // rides: the very upper right
const mapCtx = mapCanvas.getContext("2d");
// A workout made from a GPX file passes its real route (route=x,y;x,y..., GpxRoute.outline);
// anything else gets a winding route drawn from the seed.
const realRoute = (() => {
  const pts = (params.get("route") || "").split(";").map((p) => p.split(",").map(Number)).filter((p) => p.length === 2 && p.every(Number.isFinite));
  return pts.length >= 2 ? pts : null;
})();
const route = realRoute || (() => {
  // The map shows the road the 3D world really has (user 2026-11-26: "it's all straight"): a straight line, with the road's gentle
  // sway (a few metres either side) drawn larger so it is not a ruler.
  const pts = [];
  const step = TOTAL / 240;
  for (let i = 0; i <= 240; i++) {
    const d = i * step;
    pts.push([(windPath(d) - windPath(0)) * 1.5, -d]);
  }
  const xs = pts.map((p) => p[0]), ys = pts.map((p) => p[1]);
  const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys);
  const span = Math.max(maxX - minX, maxY - minY) || 1;
  return pts.map(([px, py]) => [(px - (minX + maxX) / 2) / span, (py - (minY + maxY) / 2) / span]);
})();
function drawMap() {
  const w = mapCanvas.width, h = mapCanvas.height, pad = 16;
  const toX = (u) => w / 2 + u * (w - pad * 2), toY = (v) => h / 2 + v * (h - pad * 2) - 8;
  mapCtx.clearRect(0, 0, w, h);
  const done = Math.min(1, (travelled + START) / TOTAL);
  const cut = Math.round(done * (route.length - 1));
  const line = (from, to, colour, width) => {
    mapCtx.beginPath();
    for (let i = from; i <= to; i++) { const [u, v] = route[i]; i === from ? mapCtx.moveTo(toX(u), toY(v)) : mapCtx.lineTo(toX(u), toY(v)); }
    mapCtx.strokeStyle = colour; mapCtx.lineWidth = width; mapCtx.lineCap = "round"; mapCtx.lineJoin = "round"; mapCtx.stroke();
  };
  line(0, route.length - 1, "rgba(255,255,255,0.35)", 5);
  if (cut > 0) line(0, cut, "#d0bcff", 5);
  const dot = (i, colour, r) => { const [u, v] = route[i]; mapCtx.beginPath(); mapCtx.arc(toX(u), toY(v), r, 0, Math.PI * 2); mapCtx.fillStyle = colour; mapCtx.fill(); };
  dot(0, "#4ade80", 5);
  dot(route.length - 1, "#f87171", 5);
  dot(cut, "#ffffff", 7);
  const unit = MILES ? 1609.344 : 1000;
  mapCtx.fillStyle = "#ffffff"; mapCtx.font = "600 13px sans-serif"; mapCtx.textAlign = "center";
  mapCtx.fillText((Math.min(travelled + START, TOTAL) / unit).toFixed(2) + " / " + (TOTAL / unit).toFixed(1) + (MILES ? " mi" : " km"), w / 2, h - 8);
}

// ======================================================================================
// Polish (user 2026-11-25: "ours look pretty sad"). From how other apps and game artists do it:
// depth in layers (hazed ridgelines behind the near scene), real shadows, a colour grade, set
// dressing scattered along the path, and a little life in the air (pollen, leaves, birds, light).
// ======================================================================================

// ---- layered horizon: rings of hills (or mesas) behind the near scene, each hazier than the last ----
function hillRing({ inner, outer, top, colour, haze, flat = false, serrate = 0.02, colourFn = null, y0 = -6 }) {
  const A = 300, R = 6, ph = rand() * 10;
  const pos = [], cols = [], idx = [];
  const base = new THREE.Color(colour), c = new THREE.Color();
  const shade = night ? 0.28 : TIME === "sunset" ? 0.85 : TIME === "morning" ? 0.95 : 1;
  const sunset = new THREE.Color(0xff9a5a);
  for (let i = 0; i <= A; i++) {
    const a = (i / A) * Math.PI * 2;
    const n = 0.5 + 0.5 * (0.55 * Math.sin(a * 3 + ph) + 0.3 * Math.sin(a * 7 + ph * 2.3) + 0.15 * Math.sin(a * 17 + ph * 1.7));
    const h = top(a, n) * (1 + serrate * (Math.sin(a * 83 + ph) + 0.6 * Math.sin(a * 197 + ph * 3)));
    for (let r = 0; r <= R; r++) {
      const t = r / R;
      let prof = Math.max(0, Math.sin(Math.PI * Math.min(1, t * 1.1)));
      prof = Math.pow(prof, flat ? 0.45 : 0.8);
      const y = y0 + h * prof;
      const rad = inner + (outer - inner) * t;
      pos.push(Math.cos(a) * rad, y, Math.sin(a) * rad);
      if (colourFn) c.copy(colourFn(a, t, prof, n, y)); else c.copy(base).multiplyScalar(0.8 + 0.4 * n * (0.4 + 0.6 * prof));
      c.multiplyScalar(shade);
      if (TIME === "sunset") c.lerp(sunset, 0.12 * (0.5 + 0.5 * Math.cos(a + 0.7)));
      if (snowy) c.lerp(new THREE.Color(0xf2f5fa), 0.75 * Math.min(1, prof * 1.3));
      c.lerp(fogColour, WEATHER === "fog" ? 0.93 : haze + (grey ? 0.12 : 0));
      cols.push(c.r, c.g, c.b);
    }
  }
  for (let i = 0; i < A; i++) for (let r = 0; r < R; r++) {
    const p0 = i * (R + 1) + r, p1 = (i + 1) * (R + 1) + r;
    idx.push(p0, p1, p0 + 1, p1, p1 + 1, p0 + 1);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute("color", new THREE.Float32BufferAttribute(cols, 3));
  g.setIndex(idx);
  g.computeVertexNormals();
  const m = new THREE.Mesh(g, new THREE.MeshBasicMaterial({ vertexColors: true, fog: false, side: THREE.DoubleSide }));
  m.userData.fx = true;
  scene.add(m);
  return m;
}
const seaSide = (a) => 1 - 0.88 * Math.min(1, Math.max(0, (Math.cos(a) + 0.2) / 0.7)); // coast: low on the sea side
const HORIZON = {
  forest: [
    { inner: 290, outer: 370, top: (a, n) => 20 + 30 * n, colour: 0x2f4c33, haze: 0.42, serrate: 0.12 },
    { inner: 420, outer: 540, top: (a, n) => 45 + 55 * n, colour: 0x4f6e62, haze: 0.66, serrate: 0.05 },
  ],
  pine: [
    { inner: 290, outer: 370, top: (a, n) => 26 + 34 * n, colour: 0x1d3a2c, haze: 0.4, serrate: 0.16 },
    { inner: 420, outer: 540, top: (a, n) => 55 + 60 * n, colour: 0x3c5c52, haze: 0.64, serrate: 0.06 },
  ],
  autumn: [
    { inner: 290, outer: 370, top: (a, n) => 20 + 30 * n, colour: 0x9a5c26, haze: 0.4, serrate: 0.12 },
    { inner: 420, outer: 540, top: (a, n) => 45 + 55 * n, colour: 0x8a7a6a, haze: 0.66, serrate: 0.05 },
  ],
  meadow: [
    { inner: 300, outer: 380, top: (a, n) => 10 + 26 * n, colour: 0x6f9250, haze: 0.38 },
    { inner: 430, outer: 560, top: (a, n) => 30 + 55 * n, colour: 0x7f9f94, haze: 0.64 },
  ],
  fields: [
    {
      inner: 300, outer: 380, top: (a, n) => 8 + 22 * n, haze: 0.36,
      // A patchwork of crops and pasture on the near hills.
      colourFn: (a, t, prof, n) => new THREE.Color(Math.sin(a * 23) + Math.sin(a * 41 + t * 4) > 0.3 ? 0xc6b062 : Math.sin(a * 17 + t * 6) > -0.2 ? 0x7f9c52 : 0x9aa85a),
    },
    { inner: 430, outer: 560, top: (a, n) => 28 + 45 * n, colour: 0x8a9c90, haze: 0.62 },
  ],
  moor: [
    { inner: 290, outer: 380, top: (a, n) => 22 + 42 * n, colour: 0x5c4c58, haze: 0.4 },
    { inner: 430, outer: 560, top: (a, n) => 45 + 60 * n, colour: 0x6c6a80, haze: 0.66 },
  ],
  desert: [
    {
      // Flat-topped mesas with bands of rock.
      inner: 300, outer: 380, flat: true, haze: 0.2, serrate: 0.012,
      // Separate mesas with gaps between, not one long wall.
      top: (a, n) => ((Math.sin(a * 6 + 1.3) + 0.7 * Math.sin(a * 11 + 0.4)) > 0.45 ? 38 + 46 * n : 6 + 8 * n),
      colourFn: (a, t, prof, n, y) => new THREE.Color(0xb85a30).lerp(new THREE.Color(0xe8a470), 0.5 + 0.5 * Math.sin(y * 0.55 + a * 3 + n * 4)).multiplyScalar(0.75 + 0.45 * prof),
    },
    { inner: 430, outer: 560, top: (a, n) => 25 + 55 * n, colour: 0xc89a78, haze: 0.62, flat: true },
  ],
  coast: [], // the beach panorama already has its cliffs
  mountains: [
    { inner: 250, outer: 340, top: (a, n) => 24 + 34 * n, colour: 0x38503a, haze: 0.4, serrate: 0.14 },
  ],
  town: [
    { inner: 320, outer: 420, top: (a, n) => 18 + 32 * n, colour: 0x6a7a68, haze: 0.55, serrate: 0.05 },
    { inner: 450, outer: 560, top: (a, n) => 40 + 50 * n, colour: 0x8a98aa, haze: 0.7 },
  ],
};
for (const layer of HORIZON[LAND] || HORIZON.forest) hillRing(layer);

// ---- the sun's glow near a low sun, and slanting light shafts through woodland ----
const glowTex = (() => {
  const c = document.createElement("canvas"); c.width = c.height = 128;
  const g = c.getContext("2d"), gr = g.createRadialGradient(64, 64, 0, 64, 64, 64);
  gr.addColorStop(0, "rgba(255,255,255,1)"); gr.addColorStop(0.18, "rgba(255,255,255,0.55)"); gr.addColorStop(0.5, "rgba(255,255,255,0.12)"); gr.addColorStop(1, "rgba(255,255,255,0)");
  g.fillStyle = gr; g.fillRect(0, 0, 128, 128);
  return new THREE.CanvasTexture(c);
})();
if (!night && !grey && (TIME === "sunset" || TIME === "morning")) {
  const glow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: LOOK.sun, blending: THREE.AdditiveBlending, depthWrite: false, fog: false, toneMapped: false, opacity: 0.7 }));
  glow.position.copy(sunDir).multiplyScalar(700);
  glow.scale.set(520, 520, 1);
  scene.add(glow);
}
// The sun itself, a bright disc with a soft glow (the sky photos' own suns are mostly out of view), and a glow round the moon.
if (!night && !grey) {
  // A sprite with a hard bright core and a soft rim, so it reads as the sun whichever way it is seen.
  const core = (() => {
    const c = document.createElement("canvas"); c.width = c.height = 128;
    const g = c.getContext("2d"), gr = g.createRadialGradient(64, 64, 0, 64, 64, 64);
    gr.addColorStop(0, "rgba(255,255,255,1)"); gr.addColorStop(0.42, "rgba(255,252,235,1)"); gr.addColorStop(0.5, "rgba(255,240,200,0.55)"); gr.addColorStop(1, "rgba(255,230,170,0)");
    g.fillStyle = gr; g.fillRect(0, 0, 128, 128);
    return new THREE.CanvasTexture(c);
  })();
  const disc = new THREE.Sprite(new THREE.SpriteMaterial({ map: core, color: 0xffffff, blending: THREE.AdditiveBlending, fog: false, toneMapped: false, depthWrite: false, transparent: true }));
  disc.position.copy(sunDir).multiplyScalar(690); disc.scale.set(TIME === "day" ? 110 : 140, TIME === "day" ? 110 : 140, 1); scene.add(disc);
  if (TIME === "day") {
    const g = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: LOOK.sun, blending: THREE.AdditiveBlending, depthWrite: false, fog: false, toneMapped: false, opacity: 0.55 }));
    g.position.copy(sunDir).multiplyScalar(700); g.scale.set(420, 420, 1); scene.add(g);
  }
}
if (night && moonGlowPos) {
  const g = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: 0xaebfe8, blending: THREE.AdditiveBlending, depthWrite: false, fog: false, toneMapped: false, opacity: 0.45 }));
  g.position.copy(moonGlowPos).multiplyScalar(0.99); g.scale.set(300, 300, 1); scene.add(g);
}
const shafts = [];
let shaftMat = null;
if (!night && !wet && !snowy && ["forest", "pine", "autumn"].includes(LAND) && WEATHER !== "overcast") {
  const tex = (() => {
    const c = document.createElement("canvas"); c.width = 64; c.height = 256;
    const g = c.getContext("2d");
    const v = g.createLinearGradient(0, 0, 0, 256); v.addColorStop(0, "rgba(255,255,255,0.0)"); v.addColorStop(0.25, "rgba(255,255,255,0.7)"); v.addColorStop(1, "rgba(255,255,255,0.0)");
    g.fillStyle = v; g.fillRect(0, 0, 64, 256);
    g.globalCompositeOperation = "destination-in";
    const h = g.createLinearGradient(0, 0, 64, 0); h.addColorStop(0, "rgba(0,0,0,0)"); h.addColorStop(0.5, "rgba(0,0,0,1)"); h.addColorStop(1, "rgba(0,0,0,0)");
    g.fillStyle = h; g.fillRect(0, 0, 64, 256);
    return new THREE.CanvasTexture(c);
  })();
  const mat = shaftMat = new THREE.MeshBasicMaterial({ map: tex, color: LOOK.sun, transparent: true, opacity: WEATHER === "fog" ? 0.3 : 0.2, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide });
  for (let i = 0; i < 9; i++) {
    const g = new THREE.Group();
    for (let k = 0; k < 2; k++) {
      const p = new THREE.Mesh(new THREE.PlaneGeometry(2.5 + rand() * 4, 44), mat);
      p.rotation.y = k * Math.PI / 2 + rand();
      p.userData.fx = true;
      g.add(p);
    }
    // The shaft runs along the sun's direction, its foot on the ground.
    g.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), sunDir);
    scene.add(g);
    shafts.push({ obj: g, x: (rand() - 0.5) * 36, wz: 12 + i * 22 + rand() * 10, tw: rand() * 6 });
  }
}
function updateShafts(now) {
  if (shaftMat) shaftMat.opacity = (WEATHER === "fog" ? 0.3 : 0.2) * (0.8 + 0.2 * Math.sin(now / 1800));
  for (const s of shafts) {
    if (s.wz < travelled + 6) { s.wz = travelled + 190 + rand() * 20; s.x = (rand() - 0.5) * 36; }
    const ahead = s.wz - travelled;
    roadPos(s.wz, s.x); s.obj.position.set(RP.X, RP.Y + 20 * sunDir.y, RP.Z);
    s.obj.visible = ahead < 200;
  }
}

// ---- set dressing: logs, stumps, fences, walls, stones, hay, barns, a lighthouse, boats ----
const woodMat = new THREE.MeshStandardMaterial({ map: barkTex, color: 0x9a8268, roughness: 1 });
const plankMat = new THREE.MeshStandardMaterial({ color: 0x9c8a74, roughness: 1 });
const stoneMat = new THREE.MeshStandardMaterial({ map: rockTex, color: 0xa4a6a4, roughness: 1, flatShading: true });
const grp = (...m) => { const g = new THREE.Group(); g.add(...m); return g; };
const BUILD = {
  log() {
    const len = 2.6 + rand() * 3, r = 0.2 + rand() * 0.18;
    const g = new THREE.CylinderGeometry(r, r * 1.08, len, 10, 4); g.rotateZ(Math.PI / 2); g.translate(0, r * 0.85, 0);
    const p = g.attributes.position; for (let i = 0; i < p.count; i++) p.setY(i, p.getY(i) + (rand() - 0.5) * 0.05);
    g.computeVertexNormals();
    return grp(new THREE.Mesh(g, woodMat));
  },
  stump() {
    const r = 0.3 + rand() * 0.22, h = 0.35 + rand() * 0.45;
    const m = new THREE.Mesh(new THREE.CylinderGeometry(r * 0.9, r * 1.2, h, 10, 2), woodMat); m.position.y = h / 2;
    const top = new THREE.Mesh(new THREE.CircleGeometry(r * 0.9, 10), new THREE.MeshStandardMaterial({ color: 0xc8a878, roughness: 1 })); top.rotation.x = -Math.PI / 2; top.position.y = h + 0.003;
    return grp(m, top);
  },
  fence() { // 6 m of post-and-rail
    const post = (x) => { const m = new THREE.Mesh(new THREE.BoxGeometry(0.13, 1.15, 0.13), plankMat); m.position.set(x, 0.57, 0); return m; };
    const rail = (y) => { const m = new THREE.Mesh(new THREE.BoxGeometry(6.1, 0.09, 0.06), plankMat); m.position.set(0, y, 0); return m; };
    return grp(post(-3), post(0), post(3), rail(0.5), rail(0.9));
  },
  wall() { // 4 m of dry-stone wall
    const g = new THREE.BoxGeometry(4.05, 0.85, 0.5, 6, 2, 1); const p = g.attributes.position;
    for (let i = 0; i < p.count; i++) p.setXYZ(i, p.getX(i) + (rand() - 0.5) * 0.06, p.getY(i) + (rand() - 0.5) * 0.06, p.getZ(i) + (rand() - 0.5) * 0.05);
    g.computeVertexNormals(); const m = new THREE.Mesh(g, stoneMat); m.position.y = 0.42; return grp(m);
  },
  stone() { // a standing stone
    const h = 2.2 + rand() * 1.6, m = new THREE.Mesh(new THREE.BoxGeometry(0.7 + rand() * 0.3, h, 0.4 + rand() * 0.2, 2, 3, 2), stoneMat);
    const p = m.geometry.attributes.position; for (let i = 0; i < p.count; i++) p.setX(i, p.getX(i) + (rand() - 0.5) * 0.12 + p.getY(i) * 0.03);
    m.geometry.computeVertexNormals(); m.position.y = h / 2 - 0.1; m.rotation.z = (rand() - 0.5) * 0.12; return grp(m);
  },
  cairn() { // a stack of flat stones
    const g = new THREE.Group(); let y = 0, r = 0.55 + rand() * 0.2;
    for (let i = 0; i < 4; i++) { const s = new THREE.Mesh(rockShapes[i % 2], stoneMat); s.scale.set(r * 1.3, r * 0.55, r * 1.2); s.position.set((rand() - 0.5) * 0.12, y + r * 0.2, (rand() - 0.5) * 0.12); s.rotation.y = rand() * 6; g.add(s); y += r * 0.42; r *= 0.78; }
    return g;
  },
  hay() { // a round bale
    const g = new THREE.CylinderGeometry(0.75, 0.75, 1.3, 16); g.rotateZ(Math.PI / 2);
    const m = new THREE.Mesh(g, new THREE.MeshStandardMaterial({ color: 0xcfae58, roughness: 1 })); m.position.y = 0.75; return grp(m);
  },
  pillar() { // a desert rock tower
    const g = new THREE.Group(); let y = 0, r = 2.6 + rand() * 1.6;
    const mat = new THREE.MeshStandardMaterial({ map: rockTex, color: 0xc08258, roughness: 1, flatShading: true });
    for (let i = 0; i < 4; i++) { const s = new THREE.Mesh(rockShapes[(i + 2) % 4], mat); s.scale.set(r, r * (1.2 + rand() * 0.6), r); s.position.y = y + r * 0.5; s.rotation.y = rand() * 6; g.add(s); y += r * 1.1; r *= 0.82; }
    return g;
  },
  barn() {
    const w = 6.5, h = 4.6, L = 10;
    const wallC = document.createElement("canvas"); wallC.width = 128; wallC.height = 128;
    const x = wallC.getContext("2d"); x.fillStyle = "#8c2f24"; x.fillRect(0, 0, 128, 128); x.fillStyle = "rgba(0,0,0,0.25)"; for (let i = 0; i < 128; i += 8) x.fillRect(i, 0, 1.5, 128);
    const wt = new THREE.CanvasTexture(wallC); wt.colorSpace = THREE.SRGBColorSpace; wt.wrapS = wt.wrapT = THREE.RepeatWrapping; wt.repeat.set(3, 1);
    const body = new THREE.Mesh(new THREE.BoxGeometry(w, h, L), new THREE.MeshStandardMaterial({ map: wt, roughness: 0.95 })); body.position.y = h / 2;
    const sh = new THREE.Shape(); sh.moveTo(-w / 2 - 0.3, 0); sh.lineTo(w / 2 + 0.3, 0); sh.lineTo(0, 2.6); sh.closePath();
    const rg = new THREE.ExtrudeGeometry(sh, { depth: L + 0.6, bevelEnabled: false }); rg.translate(0, 0, -(L + 0.6) / 2);
    const roof = new THREE.Mesh(rg, new THREE.MeshStandardMaterial({ color: 0x4a4540, roughness: 0.9 })); roof.position.y = h;
    const door = new THREE.Mesh(new THREE.BoxGeometry(2.4, 3, 0.1), new THREE.MeshStandardMaterial({ color: 0xe8e0d0, roughness: 1 })); door.position.set(0, 1.5, L / 2 + 0.05);
    const silo = new THREE.Mesh(new THREE.CylinderGeometry(1.5, 1.5, 9, 14), new THREE.MeshStandardMaterial({ color: 0xc9c9c4, roughness: 0.7 })); silo.position.set(w / 2 + 2.4, 4.5, -2);
    const dome = new THREE.Mesh(new THREE.SphereGeometry(1.5, 14, 8, 0, Math.PI * 2, 0, Math.PI / 2), new THREE.MeshStandardMaterial({ color: 0x8a8a88, roughness: 0.6 })); dome.position.set(w / 2 + 2.4, 9, -2);
    return grp(body, roof, door, silo, dome);
  },
  lighthouse() {
    const c = document.createElement("canvas"); c.width = 16; c.height = 128; const g2 = c.getContext("2d");
    for (let i = 0; i < 4; i++) { g2.fillStyle = i % 2 ? "#f4f0ea" : "#b3262a"; g2.fillRect(0, i * 32, 16, 32); }
    const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace;
    const tower = new THREE.Mesh(new THREE.CylinderGeometry(1.4, 2.4, 22, 20), new THREE.MeshStandardMaterial({ map: t, roughness: 0.8 })); tower.position.y = 11;
    const gallery = new THREE.Mesh(new THREE.CylinderGeometry(2.1, 2.1, 0.4, 20), new THREE.MeshStandardMaterial({ color: 0x2c2f33 })); gallery.position.y = 22.2;
    const lamp = new THREE.Mesh(new THREE.CylinderGeometry(1.0, 1.0, 2, 14), new THREE.MeshStandardMaterial({ color: 0xfff1c8, emissive: 0xffd070, emissiveIntensity: night ? 2.5 : 0.25 })); lamp.position.y = 23.4;
    const cap = new THREE.Mesh(new THREE.ConeGeometry(1.4, 1.6, 14), new THREE.MeshStandardMaterial({ color: 0xb3262a })); cap.position.y = 25.2;
    return grp(tower, gallery, lamp, cap);
  },
  boat() {
    const hull = new THREE.Mesh(new THREE.BoxGeometry(5, 0.9, 1.8), new THREE.MeshStandardMaterial({ color: 0xf0eee8, roughness: 0.7 })); hull.position.y = 0.3;
    const stripe = new THREE.Mesh(new THREE.BoxGeometry(5.02, 0.18, 1.82), new THREE.MeshStandardMaterial({ color: 0x2a5a8a })); stripe.position.y = 0.55;
    const mast = new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.05, 6, 6), plankMat); mast.position.y = 3.6;
    const sh = new THREE.Shape(); sh.moveTo(0, 0); sh.lineTo(0, 5.2); sh.lineTo(2.6, 0.2); sh.closePath();
    const sail = new THREE.Mesh(new THREE.ShapeGeometry(sh), new THREE.MeshStandardMaterial({ color: 0xfaf8f2, side: THREE.DoubleSide, roughness: 0.9 })); sail.position.set(-0.8, 0.9, 0.05);
    return grp(hull, stripe, mast, sail);
  },
};
const wrapModel = (k, c = 1) => () => { const g = new THREE.Group(); const m = GLB[k].clone(); m.scale.multiplyScalar(c); g.add(m); return g; };
if (GLB.g_mosslog) BUILD.log = wrapModel("g_mosslog", 1.5);
if (GLB.g_mossstump) BUILD.stump = wrapModel("g_mossstump", 1.3);
if (GLB.g_fence) BUILD.fence = wrapModel("g_fence", 1);
if (GLB.g_stonewall) BUILD.wall = wrapModel("g_stonewall", 1);
if (GLB.g_mossrock) BUILD.stone = wrapModel("g_mossrock", 2.4);
if (GLB.g_pile) BUILD.cairn = wrapModel("g_pile", 0.5);
if (GLB.g_bale) BUILD.hay = wrapModel("g_bale", 1);
if (GLB.g_arch || GLB.g_mesa) BUILD.pillar = () => wrapModel(GLB.g_mesa && (!GLB.g_arch || rand() < 0.4) ? "g_mesa" : "g_arch", 1)();
if (GLB.g_barn) BUILD.barn = () => { const g = new THREE.Group(); g.add(GLB.g_barn.clone()); if (GLB.g_silo) { const sl = GLB.g_silo.clone(); sl.position.set(9, 0, -3); g.add(sl); } return g; };
if (GLB.g_lighthouse) BUILD.lighthouse = wrapModel("g_lighthouse", 1);
if (GLB.g_sailboat || GLB.g_fishing || GLB.g_rowboat) BUILD.boat = () => wrapModel(pick(["g_sailboat", "g_fishing", "g_rowboat"].filter((k) => GLB[k])), 0.7)();
const decor = [];
// A scatter: [builder, count, x range]. Passed items come round again far ahead.
function scatter(name, count, xmin, xmax, { span = 0, scale = [0.9, 1.2] } = {}) {
  for (let i = 0; i < count; i++) {
    const obj = BUILD[name](); scene.add(obj);
    const d = { obj, scatter: true, name, xmin, xmax, scale, span, x: 0, wz: rand() * 300 - 20 };
    rollDecor(d);
    decor.push(d);
  }
}
function rollDecor(d) {
  const side = rand() < 0.5 ? -1 : 1;
  d.x = side * (d.xmin + rand() * (d.xmax - d.xmin));
  if (B.sea && d.x > 8 && d.name !== "boat") d.x = -d.x;
  if (d.name === "boat") d.x = 70 + rand() * 120;
  d.obj.rotation.y = d.name === "boat" ? (rand() - 0.5) * 0.5 : rand() * Math.PI * 2;
  d.obj.scale.setScalar(d.scale[0] + rand() * (d.scale[1] - d.scale[0]));
}
// A row: one object after another along a side of the path, end to end.
function row(name, spacing, x, count, len = spacing) {
  for (let i = 0; i < count; i++) {
    const obj = BUILD[name](); scene.add(obj);
    decor.push({ obj, row: true, name, x, wz: i * spacing + 6, spacing, count, face: x < 0 ? Math.PI / 2 : Math.PI / 2 });
    obj.rotation.y = Math.PI / 2;
  }
}
if (["forest", "pine", "autumn"].includes(LAND)) { scatter("log", 12, 4, 34); scatter("stump", 12, 3.5, 30); }
if (LAND === "meadow") { const fs = GLB.g_fence ? 2.5 : 6; row("fence", fs, -5.6, Math.round(300 / fs)); row("fence", fs, 5.6, Math.round(300 / fs)); scatter("barn", 2, 45, 90, { span: 400 }); scatter("hay", 6, 9, 36); }
if (LAND === "fields") { scatter("barn", 3, 40, 80, { span: 400 }); scatter("hay", 26, 8, 44); }
if (LAND === "moor") { const ws = GLB.g_stonewall ? 2.4 : 4; row("wall", ws, -5.2, Math.round(280 / ws)); row("wall", ws, 5.2, Math.round(280 / ws)); scatter("stone", 10, 6, 40); scatter("cairn", 6, 5, 30); }
if (LAND === "mountains") scatter("cairn", 12, 3.5, 30);
if (LAND === "desert") scatter("pillar", 7, 22, 80, { scale: [0.8, 1.7] });
if (LAND === "coast") { scatter("lighthouse", 1, 55, 70, { span: 700, scale: [1.5, 1.5] }); scatter("boat", 5, 70, 190); scatter("log", 8, 3.5, 12); }
function updateDecor(now) {
  const ends = {};
  for (const d of decor) if (d.row) ends[d.x] = Math.max(ends[d.x] ?? -Infinity, d.wz);
  for (const d of decor) {
    if (d.wz < travelled - 15) {
      if (d.row) { d.wz = ends[d.x] + d.spacing; ends[d.x] = d.wz; }
      else { d.wz = travelled + 280 + rand() * 25 + (d.span ? rand() * d.span : 0); rollDecor(d); }
    }
    const ahead = d.wz - travelled;
    roadPos(d.wz, d.x); const y = RP.Y - 0.04; d.obj.position.set(RP.X, d.name === "boat" ? -1.15 + Math.sin(now / 900 + d.wz) * 0.12 : y, RP.Z); if (d.row) d.obj.rotation.y = Math.PI / 2 - RP.h;
    d.obj.visible = ahead < 320;
  }
}

// ---- life in the air: pollen, falling leaves, desert dust, and birds ----
const dust = (() => {
  if (night || wet || snowy || WEATHER === "fog") return null;
  let kind = null, n = 0, col = 0xfff4cc, size = 2.2, op = 0.55;
  if (["forest", "pine", "meadow", "fields", "coast", "town"].includes(LAND)) { kind = "pollen"; n = 260; }
  if (LAND === "autumn") { kind = "leaves"; n = 140; col = 0xd8782a; size = 5; op = 0.9; }
  if (LAND === "desert") { kind = "sand"; n = 220; col = 0xe8c898; size = 1.8; op = 0.5; }
  if (!kind) return null;
  const box = { x: 36, y: 12, z: 48 };
  const p = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) p.set([(rand() - 0.5) * box.x, rand() * box.y, -rand() * box.z + 4], i * 3);
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.BufferAttribute(p, 3));
  const pts = new THREE.Points(g, new THREE.PointsMaterial({ color: col, size, sizeAttenuation: false, transparent: true, opacity: op, depthWrite: false, blending: kind === "leaves" ? THREE.NormalBlending : THREE.AdditiveBlending }));
  scene.add(pts);
  return { kind, p, n, box, g };
})();
function updateDust(dt, now) {
  if (!dust) return;
  const { p, n, box, kind } = dust;
  for (let i = 0; i < n; i++) {
    let x = p[i * 3], y = p[i * 3 + 1], z = p[i * 3 + 2];
    z += speed * dt; // the runner moves through them
    if (kind === "leaves") { y -= 0.8 * dt; x += Math.sin(now / 700 + i) * 0.6 * dt; z += Math.cos(now / 900 + i * 2) * 0.4 * dt; }
    else if (kind === "sand") { x -= 2.2 * dt; y += Math.sin(now / 800 + i) * 0.05 * dt; }
    else { x += Math.sin(now / 1500 + i) * 0.12 * dt; y += Math.sin(now / 1100 + i * 1.7) * 0.15 * dt; }
    if (z > 4 || y < 0 || y > box.y || x < -box.x / 2 || x > box.x / 2) { z = -rand() * box.z + 4; x = (rand() - 0.5) * box.x; y = kind === "leaves" ? box.y * (0.5 + rand() * 0.5) : rand() * box.y; }
    p[i * 3] = x; p[i * 3 + 1] = y; p[i * 3 + 2] = z;
  }
  dust.g.attributes.position.needsUpdate = true;
}
const flock = [];
if (!night && !wet && !snowy && WEATHER !== "fog") {
  const birdMat = new THREE.MeshBasicMaterial({ color: night ? 0x000000 : 0x2a2d33, side: THREE.DoubleSide });
  const wing = new THREE.BufferGeometry();
  wing.setAttribute("position", new THREE.Float32BufferAttribute([0, 0, 0, 1.1, 0.05, 0.3, 0.9, 0, -0.35], 3));
  wing.computeVertexNormals();
  const count = ["coast", "meadow", "fields", "desert", "moor", "mountains"].includes(LAND) ? 9 : 5;
  const lead = { x: -160, y: 60, z: -120, vx: 7 + rand() * 3 };
  for (let i = 0; i < count; i++) {
    const g = new THREE.Group();
    const l = new THREE.Mesh(wing, birdMat), r = new THREE.Mesh(wing, birdMat);
    r.scale.x = -1; g.add(l, r); g.userData.fx = true; l.userData.fx = r.userData.fx = true;
    g.scale.setScalar(1.6 + rand() * 0.6);
    scene.add(g);
    flock.push({ g, l, r, dx: -Math.abs(i - count / 2) * 6 - rand() * 3, dy: (rand() - 0.5) * 6, dz: (i - count / 2) * 5 + rand() * 4, ph: rand() * 6 });
  }
  flock.lead = lead;
}
function updateBirds(dt, now) {
  if (!flock.length) return;
  const L = flock.lead;
  L.x += L.vx * dt;
  if (L.x > 190) { L.x = -190 - rand() * 200; L.y = 40 + rand() * 50; L.z = -90 - rand() * 120; L.vx = 6 + rand() * 4; }
  for (const b of flock) {
    const f = Math.sin(now / 130 + b.ph) * 0.7;
    b.l.rotation.z = f; b.r.rotation.z = -f;
    b.g.position.set(L.x + b.dx, L.y + b.dy + Math.sin(now / 700 + b.ph) * 0.8, L.z + b.dz);
    b.g.rotation.y = 0.5 * Math.PI * 0 + Math.PI / 2;
  }
}

// Everything solid casts and receives shadow (the sky, sea, effects and the ground's own do not cast).
scene.traverse((o) => {
  if (!o.isMesh || o === ground || o === sea || o.userData.fx || (o.material && (o.material.transparent || o.material.isShaderMaterial))) return;
  o.castShadow = true; o.receiveShadow = true;
});
// The town's buildings are big and many: they receive shadow but do not cast it (that doubled the triangles drawn).
for (const t of town) if (t.row) t.obj.traverse((o) => { if (o.isMesh) o.castShadow = false; });
ground.receiveShadow = true;
// Ground cover receives shadow but does not cast it: hundreds of grass and flower instances doubled the triangles in the shadow pass.
for (const c of clumps) for (const m of c.meshes) { m.receiveShadow = true; m.castShadow = false; }

// ---- the loop ----
let last = performance.now();
let frames = 0;
// Frame rate, logged every 5 s (and used below to drop effects on a slow device).
let fpsFrames = 0, fpsStart = performance.now();
function fpsTick(now) {
  fpsFrames++;
  if (now - fpsStart >= 5000) {
    const fps = fpsFrames * 1000 / (now - fpsStart);
    console.log("world fps " + fps.toFixed(1));
    fpsFrames = 0; fpsStart = now;
  }
}
// A slow device (under ~42 fps over its first 4 s): no shadows, lighter target, one pixel per pixel.
let slowChecked = false, slowStart = 0, slowFrames = 0;
function checkSpeed(now) {
  if (slowChecked) return;
  if (!slowStart) { slowStart = now + 7000; return; } // let it settle: loading and shader compiling make the first seconds slow
  if (now < slowStart) return;
  slowFrames++;
  if (now - slowStart < 4000) return;
  slowChecked = true;
  const fps = slowFrames * 1000 / (now - slowStart);
  console.log("world steady fps " + fps.toFixed(1));
  if (fps < 40 && !FX.includes("nodegrade")) {
    console.log("world slow (" + fps.toFixed(1) + " fps): effects reduced");
    if (shadowsOn) { sun.castShadow = false; shadowsOn = false; }
    renderer.setPixelRatio(1);
    renderer.setSize(window.innerWidth, window.innerHeight);
    if (USE_POST) makeTarget(0);
  }
}
function tick(now) {
  fpsTick(now);
  const dt = Math.min(0.1, (now - last) / 1000);
  last = now;
  wind.value = now / 1000;
  speed += ((running ? targetSpeed : 0) - speed) * Math.min(1, dt * 4); // close behind the belt (and the coach)
  grade += (targetGrade - grade) * Math.min(1, dt * 0.8);
  travelled += speed * dt;
  if (elevTable) { elevNow = elevAt(travelled); targetGrade = Math.max(-0.3, Math.min(0.5, profGrade(travelled + 10) / 100 * HILL_GAIN)); }
  // No camera bob (user 2026-11-26): the view glides, level.
  camera.position.y = EYE;
  camera.position.x = 0;
  camYaw += (roadHeading(travelled + 4) - camYaw) * Math.min(1, dt * 4);
  camera.lookAt(12 * Math.sin(camYaw), EYE - 0.35 + grade * 12, -12 * Math.cos(camYaw));
  const v = (travelled / B.tile) % 1;
  const vx = ((windPath(travelled) - windPath(0)) / B.tile) % 1; // the road sways sideways, and the world with it
  for (const t of groundMaps) { t.offset.y = v; t.offset.x = vx; }
  if (sea) sea.userData.surf.material.opacity = 0.4 + 0.2 * Math.sin(now / 900);
  refreshPads();
  groundU.uTravelled.value = travelled; groundU.uWindNow.value = windPath(travelled);
  if (frames++ % 2 === 0) updateGround();
  if (frames % 15 === 0) drawMap();
  updateProps();
  updateTown();
  updateClumps();
  updateHedges();
  updatePrecip(dt);
  updateSun();
  skyUniforms.uTime.value = now / 1000;
  updateShafts(now);
  updateDecor(now);
  updateDust(dt, now);
  updateBirds(dt, now);
  renderFrame(now);
  checkSpeed(now);
  requestAnimationFrame(tick);
}
refreshPads();
updateGround();
drawMap();
console.log("world ready: " + LAND + ", " + TIME + ", " + WEATHER + ", " + props.length + " trees, " + rocks.length + " rocks");
requestAnimationFrame(tick);

window.addEventListener("resize", () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
  if (USE_POST) makeTarget(fxNum("ms", 0));
});
