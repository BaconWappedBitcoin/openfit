// The cyclist: a road bike (vinish.dev, CC BY 4.0) with a rigged person (vinish.dev, CC BY 4.0) on it.
// The bike's cranks turn with the cadence and its wheels with the speed; the rider's legs follow the
// pedals and her hands stay on the bars, both found with two-bone IK from the rest pose. Standing lifts
// the hips and sways.
import * as THREE from "three";

const V = (x, y, z) => new THREE.Vector3(x, y, z);
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

// The bike in its own units (metres, forward +z, origin on the ground), measured from the model.
const SADDLE_Z = -0.31, SADDLE_Y = 0.975;
const HOOD = V(0.2, 0.86, 0.40); // where the hands rest (the brake hoods); x is the left hand's
const WHEEL_R = 0.335;
const FORK_TILT = 2 * Math.atan2(0.1478, 0.989); // the front wheel's counter-rotation inside the raked fork

// Rider bones: the Quaternius coaches (pelvis, three spine bones, a ball bone on each foot) and the
// 17-bone vinish people (Hips, Spine, Chest), the same keys for both.
const BONES_Q = {
  hips: "pelvis", spine: "spine_01", spine2: "spine_02", chest: "spine_03", neck: "neck_01", head: "Head",
  thigh_l: "thigh_l", calf_l: "calf_l", foot_l: "foot_l", ball_l: "ball_l",
  thigh_r: "thigh_r", calf_r: "calf_r", foot_r: "foot_r", ball_r: "ball_r",
  upper_l: "upperarm_l", lower_l: "lowerarm_l", hand_l: "hand_l",
  upper_r: "upperarm_r", lower_r: "lowerarm_r", hand_r: "hand_r",
};
const BONES_V = {
  hips: "Hips", spine: "Spine", chest: "Chest", neck: "Neck", head: "Head",
  thigh_l: "UpperLeg_L", calf_l: "LowerLeg_L", foot_l: "Foot_L",
  thigh_r: "UpperLeg_R", calf_r: "LowerLeg_R", foot_r: "Foot_R",
  upper_l: "UpperArm_L", lower_l: "LowerArm_L", hand_l: "Hand_L",
  upper_r: "UpperArm_R", lower_r: "LowerArm_R", hand_r: "Hand_R",
};

/** Makes the bike from its loaded glTF: the part nodes to move, and the frame in [colour]. */
export function prepareBike(gltf, colour) {
  const root = new THREE.Group();
  const bike = gltf.scene;
  root.add(bike);
  const part = (n) => bike.getObjectByName(n);
  bike.traverse((o) => {
    if (o.isMesh) {
      o.frustumCulled = false;
      if (o.material && o.material.name === "Paint_Red" && colour) { o.material = o.material.clone(); o.material.color.copy(colour); }
    }
  });
  return { root, bike, front: part("Front_Wheel"), rear: part("Rear_Wheel"), cranks: part("Crank"), pedalL: part("Pedal_L"), pedalR: part("Pedal_R") };
}

/** A road helmet on the head bone, with its blue panels in [colour], squashed to the measured head. */
export function addHelmet(model, gltf, colour) {
  const head = model.getObjectByName("Head");
  if (!head || !gltf) return null;
  const helmet = gltf.scene;
  helmet.traverse((o) => {
    if (o.isMesh) {
      o.frustumCulled = false;
      if (o.material && o.material.name === "Paint_Blue" && colour) { o.material = o.material.clone(); o.material.color.copy(colour); }
    }
  });
  model.updateMatrixWorld(true);
  const headPos = head.getWorldPosition(V(0, 0, 0));
  const ws = head.getWorldScale(V(0, 0, 0)).x;
  // Measure the head in the head bone's own frame: the skinned vertices just above the bone and near the middle.
  const inv = head.matrixWorld.clone().invert(), tv = V(0, 0, 0);
  const lo = V(1e9, 1e9, 1e9), hi = V(-1e9, -1e9, -1e9);
  model.traverse((o) => {
    if (!o.isSkinnedMesh || (o.material && /^Hair/.test(o.material.name))) return;
    const p = o.geometry.attributes.position;
    for (let i = 0; i < p.count; i++) {
      tv.fromBufferAttribute(p, i); o.applyBoneTransform(i, tv); tv.applyMatrix4(o.matrixWorld).applyMatrix4(inv);
      if (tv.y > 0 && tv.y < 0.45 && Math.abs(tv.x) < 0.2 && Math.abs(tv.z) < 0.3) { lo.min(tv); hi.max(tv); }
    }
  });
  const top = hi.y, width = 2 * Math.max(hi.x, -lo.x), depth = hi.z - lo.z, midZ = (hi.z + lo.z) / 2;
  // The helmet is 0.22 wide, 0.25 tall and 0.36 long: wider than the head, lower than its top, a little longer.
  helmet.scale.set(((width + 0.03) / 0.22) * ws, ((0.88 * top) / 0.25) * ws, ((depth + 0.07) / 0.36) * ws);
  model.add(helmet);
  helmet.position.set(0, 0, 0);
  helmet.updateMatrixWorld(true);
  // The shell's exact extent in the world (Box3.setFromObject over-reaches on some of these meshes).
  const mn = V(1e9, 1e9, 1e9), mxv = V(-1e9, -1e9, -1e9);
  helmet.traverse((o) => {
    if (!o.isMesh) return;
    const p = o.geometry.attributes.position;
    for (let i = 0; i < p.count; i += 2) { tv.fromBufferAttribute(p, i).applyMatrix4(o.matrixWorld); mn.min(tv); mxv.max(tv); }
  });
  const centre = mn.clone().add(mxv).multiplyScalar(0.5);
  const want = V(headPos.x, headPos.y + (top + 0.018) * ws, headPos.z + (midZ - 0.01) * ws); // x and z centre, y top
  helmet.position.add(V(want.x - centre.x, want.y - mxv.y, want.z - centre.z).divideScalar(model.getWorldScale(V(0, 0, 0)).x));
  helmet.updateMatrixWorld(true);
  head.attach(helmet);
  // The vinish people's bun would poke through the shell: drop the hair triangles over the crown (the helmet
  // covers that anyway) and keep the hair round the back and sides.
  if (!model.getObjectByName("pelvis")) {
    model.traverse((o) => {
      if (!(o.isMesh && o.material && /^Hair/.test(o.material.name) && o.geometry.index)) return;
      const pos = o.geometry.attributes.position, idx = o.geometry.index.array, kept = [];
      const y = (i) => tv.fromBufferAttribute(pos, i).applyMatrix4(o.matrixWorld).applyMatrix4(inv).y;
      for (let t = 0; t < idx.length; t += 3) {
        if ((y(idx[t]) + y(idx[t + 1]) + y(idx[t + 2])) / 3 < top * 0.64) kept.push(idx[t], idx[t + 1], idx[t + 2]);
      }
      o.geometry.setIndex(kept);
    });
  }
  return helmet;
}

/** Poses a person on the bike each frame. */
export class Rider {
  constructor(model, bike) {
    this.model = model; this.bike = bike;
    this.b = {}; this.restQ = {}; this.restP = {};
    const BONES = model.getObjectByName("pelvis") ? BONES_Q : BONES_V;
    for (const k of Object.keys(BONES)) this.b[k] = model.getObjectByName(BONES[k]);
    this.ok = Object.values(this.b).every(Boolean);
    if (!this.ok) { console.log("cyclist: missing bones " + Object.keys(BONES).filter((k) => !this.b[k]).join(",")); return; }
    this.quat = BONES === BONES_Q;
    model.updateMatrixWorld(true);
    for (const k of Object.keys(this.b)) {
      const o = this.b[k];
      this.restQ[k] = o.getWorldQuaternion(new THREE.Quaternion());
      this.restP[k] = o.getWorldPosition(V(0, 0, 0));
    }
    const dir = (a, b) => this.restP[b].clone().sub(this.restP[a]);
    this.len = {
      thigh: dir("thigh_l", "calf_l").length(), calf: dir("calf_l", "foot_l").length(),
      upper: dir("upper_l", "lower_l").length(), lower: dir("lower_l", "hand_l").length(),
    };
    this.rest = {};
    for (const s of ["l", "r"]) {
      this.rest["thigh_" + s] = dir("thigh_" + s, "calf_" + s).normalize();
      this.rest["calf_" + s] = dir("calf_" + s, "foot_" + s).normalize();
      this.rest["foot_" + s] = this.quat ? dir("foot_" + s, "ball_" + s).normalize() : V(0, 0, 1); // the foot points forward in the rest pose
      this.rest["upper_" + s] = dir("upper_" + s, "lower_" + s).normalize();
      this.rest["lower_" + s] = dir("lower_" + s, "hand_" + s).normalize();
    }
    // The bike is sized to the rider's legs, so the saddle is right for any height.
    this.s = 0.9 * (this.len.thigh + this.len.calf) / 0.81;
    bike.root.scale.setScalar(this.s);
    this.hipOffset = Math.max(this.restP.hips.y - this.restP.thigh_l.y, 0); // the hip joints sit this far below the hips bone
    this.theta = 0; this.wheelRoll = 0; this.stand = 0; this.sway = 0;
  }

  setWorld(name, wq) {
    const o = this.b[name];
    const pq = o.parent.getWorldQuaternion(new THREE.Quaternion());
    o.quaternion.copy(pq.invert().multiply(wq));
    o.updateMatrixWorld(true);
  }

  aim(name, dir) {
    const delta = new THREE.Quaternion().setFromUnitVectors(this.rest[name], dir.clone().normalize());
    this.setWorld(name, delta.multiply(this.restQ[name]));
  }

  lean(name, angle, roll = 0, yaw = 0) {
    const q = new THREE.Quaternion().setFromAxisAngle(V(1, 0, 0), angle);
    if (roll) q.premultiply(new THREE.Quaternion().setFromAxisAngle(V(0, 0, 1), roll));
    if (yaw) q.premultiply(new THREE.Quaternion().setFromAxisAngle(V(0, 1, 0), yaw));
    this.setWorld(name, q.multiply(this.restQ[name]));
  }

  /** Two-bone IK: the upper bone [a] and lower bone [b] reach [target], the middle joint towards [pole]. */
  ik(a, b, lenA, lenB, target, pole) {
    const A = this.b[a].getWorldPosition(V(0, 0, 0));
    const toT = target.clone().sub(A);
    const d = clamp(toT.length(), Math.abs(lenA - lenB) + 1e-3, lenA + lenB - 1e-3);
    const u = toT.normalize();
    const p = pole.clone().sub(u.clone().multiplyScalar(pole.dot(u))).normalize();
    const along = (lenA * lenA - lenB * lenB + d * d) / (2 * d);
    const height = Math.sqrt(Math.max(lenA * lenA - along * along, 0));
    const mid = A.clone().add(u.clone().multiplyScalar(along)).add(p.multiplyScalar(height));
    this.aim(a, mid.clone().sub(A));
    this.aim(b, A.clone().add(u.clone().multiplyScalar(d)).sub(mid));
  }

  /** Advance by [dt] seconds: [cadence] rpm, [speedKph], standing or seated, riding or stopped. */
  update(dt, cadence, speedKph, standing, riding) {
    if (!this.ok) return;
    const s = this.s, bk = this.bike;
    if (riding && cadence > 1) this.theta += cadence * Math.PI * 2 / 60 * dt;
    this.wheelRoll += (speedKph / 3.6) / (WHEEL_R * s) * dt * (riding ? 1 : 0);
    this.stand += ((standing ? 1 : 0) - this.stand) * Math.min(1, dt * 3);
    const st = this.stand;
    this.sway = Math.sin(this.theta) * 0.035 * st;

    // Bike parts: the left pedal is down at angle 0 (the crank node's rest pose has it level, behind).
    const phi = this.theta - Math.PI / 2;
    bk.cranks.rotation.x = phi;
    bk.pedalL.rotation.x = -phi; bk.pedalR.rotation.x = -phi; // pedals stay level
    bk.rear.rotation.x = this.wheelRoll; bk.front.rotation.x = FORK_TILT + this.wheelRoll;
    bk.root.rotation.z = this.sway * 1.6;
    bk.root.updateMatrixWorld(true);

    // Torso: the hips tip forward and the spine leans over the bars (less when standing), the head looks up the road.
    const mix = (seated, standingV) => seated * (1 - st) + standingV * st;
    const k = 1 + 1.6 * st, sn = Math.sin(this.theta), c2 = Math.cos(this.theta * 2);
    this.lean("hips", mix(0.55, 0.3) + 0.015 * c2 * k, 0.035 * sn * k, -0.03 * sn * k);
    this.lean("spine", mix(0.85, 0.55) + 0.02 * c2 * k, 0.03 * sn * k, 0.04 * sn * k);
    if (this.b.spine2) this.lean("spine2", mix(0.95, 0.62) + 0.022 * c2 * k, 0.025 * sn * k, 0.05 * sn * k);
    this.lean("chest", mix(1.05, 0.7) + 0.025 * c2 * k, 0.02 * sn * k, 0.06 * sn * k);
    this.lean("neck", mix(0.85, 0.5) - 0.03 * c2 * k, -0.04 * sn * k, -0.1 * sn * k);
    this.lean("head", mix(0.5, 0.2), -0.02 * sn * k, -0.05 * sn * k);

    // Place the hips on the saddle (or over it, standing), in the bike's frame.
    const want = V(this.sway, s * SADDLE_Y + 0.065 + this.hipOffset + 0.1 * st, s * (SADDLE_Z + 0.015) + 0.06 * st);
    const here = this.b.hips.getWorldPosition(V(0, 0, 0));
    this.model.position.add(want.sub(here));
    this.model.updateMatrixWorld(true);

    // Legs: the ankle follows the pedal (the ball of the foot over its axle), the knee points forward and a little out.
    for (const side of [1, -1]) {
      const sd = side === 1 ? "l" : "r";
      const pedal = (side === 1 ? bk.pedalL : bk.pedalR).getWorldPosition(V(0, 0, 0));
      const a = this.theta + (side === 1 ? 0 : Math.PI);
      const pitch = 0.12 - 0.26 * Math.cos(a - 0.6); // toes up a little over the top, heel dropped at the bottom
      const f = V(0, Math.sin(pitch), Math.cos(pitch)), up = V(0, Math.cos(pitch), -Math.sin(pitch));
      let ankle = pedal.clone().add(f.clone().multiplyScalar(-0.14)).add(up.clone().multiplyScalar(0.095));
      // Two passes when the foot has a ball bone: pose the leg, measure where the ball landed, and move the ankle so it sits on the pedal.
      for (let pass = 0; pass < (this.quat ? 2 : 1); pass++) {
        this.ik("thigh_" + sd, "calf_" + sd, this.len.thigh, this.len.calf, ankle, V(side * 0.18, 0.25, 1));
        this.aim("calf_" + sd, ankle.clone().sub(this.b["calf_" + sd].getWorldPosition(V(0, 0, 0))));
        this.aim("foot_" + sd, f);
        if (pass === 0 && this.quat) {
          this.model.updateMatrixWorld(true);
          const ball = this.b["ball_" + sd].getWorldPosition(V(0, 0, 0));
          ankle = ankle.clone().add(V(0, pedal.y + 0.02 * s - ball.y, pedal.z - ball.z));
        }
      }
    }
    // Arms: the hands on the brake hoods, the elbows out and down.
    for (const side of [1, -1]) {
      const sd = side === 1 ? "l" : "r";
      const hand = V(side * HOOD.x * s, HOOD.y * s, HOOD.z * s);
      this.ik("upper_" + sd, "lower_" + sd, this.len.upper, this.len.lower, hand, V(side * 0.7, -0.55, -0.25));
      this.aim("lower_" + sd, hand.clone().sub(this.b["lower_" + sd].getWorldPosition(V(0, 0, 0))));
    }
  }
}
