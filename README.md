# OpenFit

**Free, open-source treadmill and smart-bike control for Android tablets.** Run scenic video workouts, series,
training plans and your own programs on a compatible treadmill over Bluetooth, with a virtual coach, heart-rate zones
and no subscription, no account and no ads.

![The OpenFit workout screen: a Paris running video with the coach, speed and incline cards and the workout profile](docs/screenshots/workout.jpg)

> 🎬 **Launch video:** coming soon.
>
> 💬 **Community:** questions, workouts and ideas on [r/OpenFitHome](https://www.reddit.com/r/OpenFitHome).

## What's new in 0.7.0

- **Standard FTMS treadmills (experimental).** Treadmills that speak the Bluetooth Fitness Machine
  Service, such as many Domyos, Kingsmith, Sole and Horizon models, can now be found, connected and
  driven, with the same safety limits as NordicTrack. OpenFit follows the treadmill's own STOP, pause
  and safety key, and takes control again at each start. Built with a Domyos Run 500 owner
  ([ionflarelabs/openfit#1](https://github.com/ionflarelabs/openfit/issues/1)); not yet tested on hardware.
- **Smart bikes and trainers (experimental).** Connect an FTMS bike or trainer under Devices, and rides
  use it instead of the simulated bike: power, cadence and speed come from the bike, and the workout's
  target power is set in ERG mode.
- **More NordicTrack and ProForm consoles.** OpenFit now talks to the address the console gives, so
  incline trainers such as the X22i can be reached. A console OpenFit hasn't been tested on says so.
- **A supported-machines table** under [Works with](#works-with): what is tested, what should work,
  and what isn't supported yet.

## What's new in 0.6.1

- **Safer Stop on NordicTrack and ProForm consoles.** A Stop (or a speed or incline change) that the
  console blocked for security is now re-sent after unlocking, and reported as failed if it still
  doesn't go through; before, it could be reported as done with the belt still running. Answers from
  the console are matched more strictly, so a late answer can never confirm a later command. Warm-up,
  cool-down and resume now count as the belt moving. Tested on a NordicTrack T 6.5.

## What's new in 0.6.0

- **Series.** Numbered sets of video workouts that belong together, done in any order and at your own
  pace, with no weeks to keep to. Six come built in, each with a hand-checked walking, running or hiking
  video for every stop:
  - **Walk to run: Portugal** (30 workouts, beginner): from walking to 20 minutes of running, Porto to Lisbon.
  - **Italy on foot** (20, beginner): brisk walks from Rome to Turin, some over gentle hills.
  - **Run Japan** (20, intermediate): easy runs, tempo runs and intervals from Tokyo to Okinawa.
  - **5K through Spain** (16, beginner): run-walk building to a full 5 km, Barcelona to Santiago.
  - **Swiss Alps hikes** (15, intermediate): uphill walks at 5 to 10 % incline, Zermatt to Gornergrat.
  - **National parks hikes** (16, advanced): rolling trails and long climbs in the American West.

  Each series shows every video with its number, length and a tick once done, and suggests what's up
  next. Search the Series menu and filter it by type, level and where a series came from.
- **Make and share your own series** from your saved workouts, and find other people's in the
  community library. Keep one on the tablet, or report one. Shared series pass the same automatic checks
  as shared workouts.

### 0.5.0

- **Share with Zwift and other apps.** A switch on Devices makes the tablet show up as a Bluetooth
  treadmill ("OpenFit Treadmill") that Zwift, Kinomap and other fitness apps can pair with. It sends
  speed, incline, distance, time and heart rate, and is **read-only**: it offers no way to set speed or
  incline, so nothing outside OpenFit can move the belt. Tested during a real workout. Needs the
  Bluetooth "advertise" permission, which the switch asks for.
- **Safer starts.** OpenFit notices when the safety key is out (the console only reports it in short
  bursts, so it is held for a few seconds) and will not start the belt until it is back, saying why. A
  treadmill that has gone to sleep on its own is woken before a start. Holding a finger on the video
  never starts or pauses a workout; only a quick tap does.
- **Move the coach.** Press and hold the coach, then drag her anywhere; she turns towards the middle
  the further out she stands, and stays where you put her. "Put the coach back" is in the coach menu.
- **Coach calls out each kilometre or mile** as you pass it.
- **GPX routes there and back.** A route that ends away from its start can be walked out and home; the
  climbs on the way out are the descents on the way back.
- **A steadier graph.** The workout graph is fixed to your treadmill's range, so a harder or easier
  intensity moves the lines, not the scale.
- **End** works before a workout starts (it just closes the screen), and a treadmill you stopped
  using from its own buttons no longer leaves the workout screen stuck in No equipment mode.

### 0.4.0

- **Cycling (simulated bike).** Ride structured workouts (endurance, tempo, sweet spot, threshold,
  VO2 max, over-unders and more) as a share of your FTP, with power zones, cadence, resistance and
  incline cards, independent graphs for each, and a cyclist coach on a road bike. A real bike comes
  later; until then the **Bike simulator** lets you try everything. It is a made-up bike, so nothing
  is sent to a machine.
- **Virtual routes for runs and rides.** Twelve 3D landscapes, now with Tuscan hills and a tropical
  jungle: new trees, bushes, houses, sidewalks and ground textures, a sun and a moon, real hills and
  turns in the road, and a map that follows the road. Pick one for a run or a ride.
- **Video rides.** Ride along with a real cycling video on YouTube with your power targets over it, or
  paste your own link.
- **One Workouts screen.** Runs and rides in one list, with Run and Ride filters, search, sort and
  effort filters. The ride screen has the same controls as the run screen, including the coach and
  sound menus.
- **Coach designer** now has bike and helmet colours.
- The screen no longer dims while the app is open.
- **Heart-rate monitors and equipment in pop-ups.** "Find a monitor" and "Look for equipment" open a
  list you can read at a glance. Watches that share heart rate over Bluetooth work too (tested with a
  Fitbit Air, which needs a few connection retries; OpenFit does them for you). "No equipment" has its
  own card on Devices.

### Earlier (0.3.0)

- **Virtual trails.** No video needed: run through a 3D landscape at the time of day and in the weather
  you pick, with hills that suit the landscape, a trail map and the coach alongside.
- **Change the scenery as you run** with the scenery button beside the coach button.
- **Cool-down inside the video**, GPX routes on the trail map, updates you approve, and coach volume,
  captions, voices and saved coaches.

OpenFit talks to the treadmill console over Bluetooth Low Energy, runs speed-and-incline workouts
(including ones made from YouTube scenery videos), and shows a full-screen workout display over the
video. It was built and tested on a NordicTrack T 6.5 (console `I_TL`), and also speaks the FTMS standard
used by most other treadmills and smart bikes; see [Works with](#works-with) for what is tested.

## What it does

**Workouts**
- **Scenic video runs.** Any YouTube walking or running video becomes a workout: AI reads the video's
  pace and hills and builds the speed and incline steps. "Match my speed" plays the video faster or
  slower with the belt, and a 3-2-1 countdown starts it together.
- **Virtual routes.** Twelve 3D landscapes to run or ride through without a video, each with its own
  trees, ground and sky, from morning to night and from clear to snow. Hills follow the workout's incline
  and the route moves at your speed.
- **Cycling.** Power-based ride workouts, video rides and a bike simulator, with a cyclist coach.
- **Virtual coach.** A 3D runner on screen paces you, checks in every minute, calls out changes and tells
  you about the place you're running through. Design your own in the coach designer.
- **Series.** Six built-in series through Portugal, Italy, Japan, Spain, the Swiss Alps and America's
  national parks, a video for every stop, done in any order; make your own and share them.
- **Training plans.** Walking habit, Walk to run, Hill strength, and 5K, 10K, half-marathon and marathon
  plans, on the days you choose, with a reminder and a "Today's session" card on Home.
- **Intensity.** Any workout, video ones included, at Gentle, Easy, Standard, Hard or Hardest. Each
  profile remembers its level, and "Too easy" or "Too hard" after a run suggests the next one.
- **Quick start, editor and routes.** One-tap presets; a visual timeline editor; import a GPX route
  and its hills become the incline.
- **Pick up where you left off** if the app is closed mid-workout.

**Progress**
- History with charts, personal bests, streaks, 16 achievement badges and a monthly distance challenge.
- Heart rate from any standard Bluetooth strap or watch, with zones, time in zone and calories.
- Rate each workout; export TCX; send workouts to Health Connect (Fitbit, Google Fit and others).
- Optionally share live speed, incline, distance and heart rate with Zwift and similar apps over
  Bluetooth (read-only: nothing they send can move the belt).

**Community**
- A community library of shared workouts and series, with ratings, filters and a pre-scanned set of scenery runs.
- Sharing is moderated automatically (word filter, YouTube safety check, reports), with no one to approve.

**Safety and privacy**
- Every command is checked against the machine's own limits and your ceilings. Stop and E-STOP are always
  one tap away, and ending a workout starts a cool-down.
- OpenFit connects only while a workout runs and lets go when idle, so the console's own buttons keep working.
- Local profiles, no sign-in. Your keys stay encrypted on the tablet. Backups to a file or Google's Android backup.
- **No treadmill yet?** Turn on **No treadmill** in Devices to run workouts on screen only.

## Screenshots

| | |
|---|---|
| ![Home: the featured workout, this week's progress, streak and treadmill status](docs/screenshots/home.jpg) | ![Browse: workouts by scenery, effort and type](docs/screenshots/browse.jpg) |
| **Home** | **Browse** |
| ![The Series menu: built-in series with search and filters by type, level and source](docs/screenshots/series.jpg) | ![The Swiss Alps hikes series: every stop's video, numbered, with one done and the next one up](docs/screenshots/series-detail.jpg) |
| **Series** | **A series: Swiss Alps hikes** |
| ![Training plans from a walking habit to the marathon](docs/screenshots/plans.jpg) | ![History with personal bests, the monthly challenge and achievement badges](docs/screenshots/history.jpg) |
| **Training plans** | **History and achievements** |
| ![Quick start with colour presets, a goal and the workout's shape](docs/screenshots/quickstart.jpg) | ![The community library of shared workouts](docs/screenshots/community.jpg) |
| **Quick start** | **Community** |
| ![Virtual trails: ten 3D landscapes to pick from](docs/screenshots/trails.jpg) | ![Running a virtual trail through the old town with the coach](docs/screenshots/trail.jpg) |
| **Virtual trails** | **On a virtual trail** |
| ![Coach designer: outfit, colours, skin tone and hair](docs/screenshots/coach.jpg) | |
| **Coach designer** | |

### Virtual trails

Run through a 3D landscape with no video: pick the place, the time of day and the weather. These are real runs on a tablet.

| | |
|---|---|
| ![Forest trail, day: sun shafts and shadows through the trees](docs/screenshots/3d-forest.jpg) | ![Pine forest at sunset](docs/screenshots/3d-pine.jpg) |
| **Forest trail, day: sun shafts and shadows through the trees** | **Pine forest at sunset** |
| ![Mountain pass: a ridged range with snow on the crests](docs/screenshots/3d-mountains.jpg) | ![Autumn woods](docs/screenshots/3d-autumn.jpg) |
| **Mountain pass: a ridged range with snow on the crests** | **Autumn woods** |
| ![Meadow in the morning, with fences and a barn on the hill](docs/screenshots/3d-meadow.jpg) | ![Desert: buttes, cacti and drifting dust](docs/screenshots/3d-desert.jpg) |
| **Meadow in the morning, with fences and a barn on the hill** | **Desert: buttes, cacti and drifting dust** |
| ![Coast path with a lighthouse and the sea](docs/screenshots/3d-coast.jpg) | ![Old town at night, with lit windows and street lamps](docs/screenshots/3d-town.jpg) |
| **Coast path with a lighthouse and the sea** | **Old town at night, with lit windows and street lamps** |

## Get started

1. Download `OpenFit-<version>.apk` from the [latest release](../../releases/latest) and install it on an
   Android tablet (Android 9 or later; a 10-inch or larger landscape tablet works best). Android asks you
   to allow installs from your browser or file manager the first time.
2. Clip on the treadmill's safety key, open OpenFit and tap **Devices** to find the console. No pairing is
   needed.
3. Pick a workout on **Home** or **Browse** and tap **Start**.

## No ads

OpenFit never shows ads and never will: an ad popping up while you are on a moving belt is a distraction
you should not have to deal with. Two honest caveats about YouTube videos:

- YouTube's own player may show YouTube's ads on some videos. OpenFit cannot hide or skip them without
  breaking YouTube's terms, so it does not try.
- An ad can never change your workout. When the video stops moving (an ad, or loading), the workout holds:
  speed and incline stay as they are and no step changes until the video is back, so the program stays in
  step with the picture. A hold ends by itself after 2 minutes if the video never comes back.

For a workout with no ads at all, use a video file on the tablet, or no video.

## Use your own Gemini key (optional, free)

Making a workout from a new YouTube video uses Google's Gemini model, on your own key (Google's free tier
covers normal use). Workouts, facts and landmarks others have already made, including a pre-scanned library
of scenery videos, are free without a key.

1. Open **[Google AI Studio → API keys](https://aistudio.google.com/app/apikey)** and sign in with your
   Google account.
2. Tap **Create API key** (pick the default project if asked) and copy the key. It starts with `AIza`.
3. In OpenFit, open the menu → **Keys & services**, paste it and tap **Save key**.

The key is stored encrypted on the tablet (Android Keystore). Keep it private, and delete it in AI Studio
any time.

## No server needed

OpenFit works without any server. In **Keys & services**, turn off **Use the OpenFit server**:

- Video-to-workout and the coach's facts and landmarks run on the tablet with your own Gemini key, which
  then goes only to Google.
- Video search and a video's length use YouTube's API: turn on **YouTube Data API v3** for your Gemini key's
  Google Cloud project, or add a separate YouTube key.
- The community library and AI results already made by others are read straight from this repository's
  [`community/`](community/) folder, so videos someone has analysed before cost nothing.
- Sharing and rating workouts need a server, so they are off in this mode. You can host your own copy of
  `backend/` (see `backend/.env.example`).

## Repository layout

| Path | What it is |
|------|------------|
| `android/protocol` | The console protocol as a plain JVM library, with tests. |
| `android/transport` | Android Bluetooth links (treadmill, heart-rate strap). |
| `android/app` | The Android app (Jetpack Compose). |
| `android/specs` | Feature specs. |
| `backend/` | Vercel functions for video search, video-to-workout and the community library (optional). |
| `community/` | Shared workouts and cached AI results, as JSON; readable by anyone. |
| `docs/screenshots/` | The screenshots on this page. |

## Building

`android/` is a Gradle project: `gradle :protocol:test :app:assembleDebug`. The backend needs its own
keys in `backend/.env.local` (see `.env.example`); none are included. Running your own backend? Put its
address in **Keys & services → Server address**.

More: [DEVELOPMENT.md](DEVELOPMENT.md) (layout, build, rules), [CONTRIBUTING.md](CONTRIBUTING.md), and
[Adding a treadmill](android/docs/adding-a-treadmill.md).

## Works with

OpenFit speaks two protocols: the **iFit console** protocol of NordicTrack and ProForm treadmills, and the
**FTMS** standard (Bluetooth Fitness Machine Service) that most other treadmills, smart bikes and trainers use.
Only one machine has been tested so far, so most rows below are "should work, please tell us".

| Machine | How OpenFit talks to it | Status |
|---------|-------------------------|--------|
| NordicTrack T 6.5 (console `I_TL`) | iFit console | **Tested**: speed, incline, pause, stop, safety key, heart rate |
| Other NordicTrack and ProForm treadmills whose console answers as a treadmill (address 0x04), e.g. T Series 6.5S and 8 | iFit console, unlock computed from the console's own handshake | **Should work, untested.** The computed unlock matches captures of the T 6.5S and T Series 8 shared by the qdomyos-zwift project. |
| NordicTrack and ProForm incline trainers (X7i, X9i, X22i, X32i), which answer as address 0x05 | iFit console, at the address the console gives | **Experimental, untested.** |
| iFit consoles answering as address 0x07 | iFit console | **Probably not yet**: their unlock is different and nobody has worked it out. OpenFit tries, and if the console refuses it says the model is untested and asks for a report. |
| GlassOS consoles reachable only over USB (e.g. Commercial 1750) | – | **Not supported**: OpenFit uses Bluetooth only. |
| Treadmills that offer FTMS (many recent models, from brands such as Domyos, Kingsmith, Sole, Horizon and Echelon; check yours lists FTMS or "Zwift compatible") | FTMS | **Experimental, untested on hardware.** Built from the FTMS specification with help from a Domyos Run 500 owner ([ionflarelabs/openfit#1](https://github.com/ionflarelabs/openfit/issues/1)). Follows the treadmill's own STOP, pause and safety key. |
| Domyos treadmills that advertise FTMS but speak Domyos's own protocol | – | **Not supported yet**; OpenFit recognises them and says so. |
| Smart bikes and trainers that offer FTMS (for example from Wahoo, Tacx, Elite, Saris and Zwift) | FTMS, target power in ERG mode | **Experimental, untested on hardware.** Connect one under Devices, and rides use it instead of the simulated bike. |
| Bluetooth heart-rate straps, and watches that share heart rate | Heart Rate Service | Tested with a Fitbit Air; any standard strap should work. |

Anything without a connected machine runs in **No treadmill** mode, and the **Bike simulator** lets you try rides.

### 🙋 Help test other treadmills

OpenFit has only been tested on one machine so far. **If you have any treadmill, smart bike or trainer
from the table above, you can help bring it to everyone**, even without writing code:

1. Install OpenFit and open **Devices**. Does your console show up, and under what name?
2. Standing beside the belt with the safety key on, follow the checks in
   [Adding a treadmill](android/docs/adding-a-treadmill.md): stop, speed, incline, a short workout.
3. [Open an issue](../../issues/new) with your machine's model, the console name, and what worked
   and what didn't. Bluetooth captures help a lot (remove serial numbers first).

Developers: the protocol lives in `android/protocol` with unit tests, so most of the work can be done
on a desktop. See [CONTRIBUTING.md](CONTRIBUTING.md). Every machine that works gets added to the table
above.

## Safety

> **Read [DISCLAIMER.md](DISCLAIMER.md) before using OpenFit.** You use it at your own risk; it is not a
> medical device and is not affiliated with iFit or any manufacturer.

A treadmill can hurt you. OpenFit checks every command against the machine's limits and your ceilings, but
software fails: always use the safety key and know where the console's own STOP button is. You use this at
your own risk; see the warranty disclaimer in the licence.

## Not affiliated, and trademarks

OpenFit is an independent project. It is not made, endorsed or supported by iFit, NordicTrack or ProForm.
Those names are trademarks of their owners and are used here only to say which machines OpenFit works with.
No iFit code, apps or content are included in this repository.

iFIT, NordicTrack and ProForm are trademarks of their owner; Bluetooth® is a registered trademark of
Bluetooth SIG, Inc.; YouTube and Android are trademarks of Google LLC; other names are trademarks of
their respective owners. They are used only to describe compatibility. See [DISCLAIMER.md](DISCLAIMER.md).

## Support OpenFit

OpenFit is free and has no ads. If it helps your training, donations keep it going:

- **Bitcoin:** `bc1qh82ncrxc0pjszjugmk29gpyswnd0cfsklwr800`
- **Ethereum:** `0x16979A3283Ff840C2dD12Ea30d0e40a9508f81DA`

The same addresses are in the app under **About & legal**.

## Licence

OpenFit is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, version 3 or (at your option) any later
version. See [LICENSE](LICENSE).

Layout ideas for the profile picker and the browse screen were taken from
[NuvioMobile](https://github.com/NuvioMedia/NuvioMobile) (GPL-3.0); no code was copied.

The Bluetooth sharing for Zwift and other apps is adapted from the console app of
[STRIDE](https://github.com/keranm/strideApp) (Apache-2.0, copyright The Idea Works), whose notes on
the same motor-board protocol also helped cross-check ours. Apache-2.0 code can be used in a GPL-3.0
project; the original notice is kept in the source file headers.
