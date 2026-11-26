# 010: Bike support (NordicTrack S15i and indoor bikes in general)

Requested 2026-11-25 by a community user: "NordicTrack S15i bike and adding bike support in general".

## What is known

- OpenFit's protocol layer already carries the FitPro field ids that bikes use (`RESISTANCE`,
  `WATTS`, `RPM`, `GRADE`, `GEAR`, see `FieldModel.kt`), and the console names list already has
  `BIKE`. Nothing drives a bike yet: the app assumes a treadmill (speed and incline) everywhere.
- Most modern indoor bikes, and (per their owners and Zwift's own pairing lists) iFit bikes such as the
  S15i and S22i, also speak the **standard Bluetooth Fitness Machine Service (FTMS, 0x1826)** for
  third-party apps. That is a published specification, so it can be built and tested without the bike.
- `references.md` notes the S22i family uses an Android console; whether the S15i exposes the same
  FitPro Bluetooth service as the T 6.5's `I_TL` is **not known** and needs a capture from a real S15i.

## What is not known (do not guess)

- The S15i's advertised name, whether FTMS is enabled by default or only after the console's own
  pairing screen, and its resistance scale (iFit's 1 to 24 levels vs FTMS 0.1 steps) and incline range
  (about -10 % to +20 %). A user with an S15i needs to tell us, or run the capture guide.

## Plan, in order

1. **Wire formats (done 2026-11-25):** `protocol/Ftms.kt` + `FtmsTest`: Indoor Bike Data, Features,
   supported ranges, Control Point commands (target resistance, power, inclination, speed, simulation
   grade, start/stop/pause) and the machine's responses. No radio, no app change.
2. **Machine type:** `MachineKind { TREADMILL, BIKE }` chosen by what the device offers (FTMS Indoor Bike
   Data vs Treadmill Data, or the FitPro field set). Safety limits for a bike: a resistance ceiling and a
   power ceiling the user sets, checked in the protocol layer like speed and incline (constitution, Art. IV).
3. **Bluetooth layer:** an FTMS client in the app (scan for 0x1826, subscribe to Indoor Bike Data, take
   control with the Control Point, write targets). Same rule as for treadmills: connect only while a
   workout runs, let go when idle, never take over a machine someone is using by hand.
4. **Bike workouts:** steps in resistance or power (and grade for simulation) instead of speed and
   incline, cadence targets as a coach cue; the editor, quick start and training plans get a bike
   flavour; the HUD cards show resistance/power and cadence in place of speed/incline.
5. **Virtual rides:** the 3D trail for a bike (speed from the bike, grade drives the simulation grade).
6. **S15i specifics:** only after a capture or a user report: name prefix, FitPro vs FTMS, level mapping.

## Safety

A bike is a machine too: nothing is written until a workout the user started, limits are checked first,
and a stop is always one tap away (FTMS `stop`/`pause`).


## Cycling first (decided 2026-11-26)

Order changed: build everything a cyclist sees and hears first, driven by a **simulated bike**, so that
real bike support (FTMS) plugs into a finished experience instead of the other way round. Nobody on
this project has a bike yet, so every step below is testable without one.

**Done (protocol, tested):** `PowerZones` (seven zones as a share of FTP, FTP from a 20-minute test),
`RideStats` (average, max and normalized power, kilojoules and kcal, cadence, time in zone, IF and TSS,
W/kg), `CyclingCoachTalk` (cadence, power, climbing, standing, fuelling and block-change cues, shuffled so
nothing repeats), `RidePhysics` (power and gradient to speed, for 3D rides and a simulated bike).

**The cyclist's HUD (design):**
- Two cards the same fixed size as the treadmill's, so no button moves: **POWER** (watts big, zone colour
  and number, % of FTP, a 3-second average) and **CADENCE** (rpm, with the target band shown). A
  **RESISTANCE** card with + and - and hard caps replaces them when the bike takes resistance targets.
- Top bar tiles: speed, distance, heart rate, kcal/kJ, average power, W/kg. Grade (+4 %) when riding a route.
- The chart shows the target (power or resistance) as steps and the rider's actual power as a line, with
  the power zones as coloured bands; the cool-down is the last ten minutes, as for videos.
- Summary: average / normalized / max power, kJ, average cadence, time in each zone, IF and TSS.

**The cycling coach:** voice and captions done (`CyclingCoachTalk`). The 3D coach becomes a cyclist seen
from behind on a road bike: a bike built in code, legs turning with the cadence, seated or standing as the
step says, a helmet in place of hair, kit colours from the designer (a "Ride" tab: bike colour, helmet).

**Bike workouts:** a ride step is a duration plus a target (power as % of FTP or watts, or a resistance
level), an optional cadence, an optional grade and seated/standing. Builders: endurance, tempo, sweet
spot, threshold and VO2 intervals, climbs, pyramids, a 20-minute FTP test and a ramp test; training plans
for them. A rider profile gets FTP and weight (weight is used for W/kg).

**Build order:** machine kind and rider profile -> simulated bike -> ride steps and builders -> cyclist HUD
and summary -> cyclist avatar and designer tab -> 3D rides on a bike (speed from power) -> FTMS client,
read-only first (see the plan above) -> control.
