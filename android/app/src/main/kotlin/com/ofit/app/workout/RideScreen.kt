package com.ofit.app.workout

import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.app.settings.LocalUnits
import com.ofit.protocol.BikeReading
import com.ofit.protocol.CyclingCoachTalk
import com.ofit.protocol.PowerZones
import com.ofit.protocol.RideEngine
import com.ofit.protocol.RideProgram
import com.ofit.protocol.RideStats
import com.ofit.protocol.SimulatedBike
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Riding a cycling workout (cyclist support, 2026-11-26): a 3D ride that moves at the bike's speed with
 * your cyclist coach on a bike, power and cadence cards, the workout's targets against your power, the
 * cycling coach's captions, and a summary with an FTP estimate after the tests. The bike is the
 * simulator for now; the + and - buttons change the simulated rider's effort and cadence.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RideScreen(program: RideProgram, ftpWatts: Int?, weightKg: Double?, onSaveFtp: (Int) -> Unit, onBack: () -> Unit, land: String? = null, youtubeId: String? = null,
    /** The live heart rate from a strap or the console's grips, for the heart-rate tile and the summary; null when none. */
    heartRate: com.ofit.app.heart.ShownHeartRate? = null,
    /** A real smart bike or trainer when one is connected (FTMS); the simulated bike otherwise. */
    liveBike: com.ofit.protocol.LiveBike? = null,
) {
    val context = LocalContext.current
    val units = LocalUnits.current
    val ftp = ftpWatts ?: 200
    val zones = remember(ftp) { PowerZones(ftp) }
    val mass = (weightKg ?: 75.0) + 9.0
    val simulatedBike = remember(program) { SimulatedBike(mass) }
    val bike: com.ofit.protocol.Bike = liveBike ?: simulatedBike
    val currentBike by rememberUpdatedState(bike)
    // A real bike is eased off when the ride screen closes.
    androidx.compose.runtime.DisposableEffect(liveBike) { onDispose { liveBike?.stop() } }
    val engine = remember(program) { RideEngine(program) }
    val stats = remember(program, ftp) { RideStats(zones) }
    val talk = remember(program, ftp) { CyclingCoachTalk(zones = zones) }
    // The coach can be changed, turned off or designed here, as on the treadmill screens.
    var activeCoach by remember { mutableStateOf(CoachRoster.active(context)) }
    var coaches by remember { mutableStateOf(CoachRoster.list(context)) }
    var coachOn by remember { mutableStateOf(true) }
    var designingCoach by remember { mutableStateOf(false) }
    // The coach's voice, with the same on/off and volume as on the treadmill screens.
    val videoPrefs = remember { context.getSharedPreferences("ofit_videos", android.content.Context.MODE_PRIVATE) }
    // The video's sound and the user's music, as on the run screen: the video is muted while another app's music plays.
    var videoVolume by remember { mutableStateOf(videoPrefs.getInt("volume", 100)) }
    var mutedForMusic by remember { mutableStateOf(false) }
    var videoSeek by remember { mutableStateOf(0) }
    LaunchedEffect(mutedForMusic) {
        // Only a music app that is really paused or stopped, twice in a row, gives the sound back to the video.
        var stoppedChecks = 0
        while (mutedForMusic) {
            delay(2_000)
            val state = runCatching { OutsideMusic.controller(context) }.getOrNull()?.playbackState?.state
            stoppedChecks = if (state != android.media.session.PlaybackState.STATE_PLAYING && state != android.media.session.PlaybackState.STATE_BUFFERING) stoppedChecks + 1 else 0
            if (stoppedChecks >= 2) mutedForMusic = false
        }
    }
    var coachSpeaks by remember { mutableStateOf(videoPrefs.getBoolean("coach_speaks", true)) }
    var coachCaptions by remember { mutableStateOf(videoPrefs.getBoolean("coach_captions", true)) }
    var coachVolume by remember { mutableStateOf(videoPrefs.getFloat("coach_volume", 1f)) }
    val voice = remember(activeCoach, coachSpeaks) {
        if (coachSpeaks) CoachVoice(context, male = activeCoach.male, voiceName = activeCoach.voice) else null
    }
    voice?.volume = coachVolume
    androidx.compose.runtime.DisposableEffect(voice) { onDispose { voice?.shutdown() } }

    var snap by remember(program) { mutableStateOf(engine.snapshot) }
    var reading by remember(program) { mutableStateOf<BikeReading?>(null) }
    // What the cards show: a three-second average, refreshed once a second, so the numbers are calm
    // (the raw reading changes ten times a second, and the pedals and 3D scene use that one).
    var shownPower by remember(program) { mutableStateOf(0) }
    var shownCadence by remember(program) { mutableStateOf(0) }
    var shownSpeed by remember(program) { mutableStateOf(0.0) }
    var powerOffset by remember(program) { mutableStateOf(0) }
    var cadenceOffset by remember(program) { mutableStateOf(0) }
    // Resistance levels above or below what the workout asks for (each one about 4 % of FTP), and incline
    // added to the workout's own grade in half-percent steps (the S15i's range is -10 to +20 %).
    var resistanceTrim by remember(program) { mutableStateOf(0) }
    var gradeTrim by remember(program) { mutableStateOf(0.0) }
    val history = remember(program) { mutableStateListOf<Int>() }
    val testPowers = remember(program) { mutableListOf<Int>() }
    var caption by remember { mutableStateOf<String?>(null) }
    var statsTick by remember { mutableStateOf(0) }
    var sceneryOpen by remember { mutableStateOf(false) }
    // Which stats the top bar shows (tap it to change, as on the treadmill screens), and the extra series they need.
    var tiles by remember { mutableStateOf(videoPrefs.getString("ride_tiles", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("remaining", "elapsed", "step", "power", "kcal")) }
    var editTiles by remember { mutableStateOf(false) }
    val hrHist = remember(program) { mutableStateListOf<Int>() }
    var vertGain by remember(program) { mutableStateOf(0.0) }
    val liveHeart by rememberUpdatedState(heartRate)
    // Parity with the treadmill screens: Back and End ask first while a ride is going, and Start counts 3-2-1.
    var askEnd by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(0) }
    val active = snap.phase == RideEngine.Phase.RUNNING || snap.phase == RideEngine.Phase.PAUSED
    val seekBy: (Long) -> Unit = { delta -> engine.seekTo(engine.snapshot.totalElapsedMillis + delta); snap = engine.snapshot; videoSeek++ }
    androidx.activity.compose.BackHandler(enabled = true) { if (active) askLeave = true else onBack() }
    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1_000); if (countdown == 1) { countdown = 0; engine.start() } else countdown -= 1 }
    }
    // The coach's size and pace, as on the treadmill screens (the same size setting; pace scales her pedalling).
    var coachSize by remember { mutableStateOf(videoPrefs.getFloat("coach_size", 1f)) }
    var coachPace by remember { mutableStateOf(videoPrefs.getFloat("coach_pace:ride", 1f)) }
    // One series per metric, a second at a time, for the graphs; which graphs show is the rider's pick.
    val cadHist = remember(program) { mutableStateListOf<Int>() }
    val gradeHist = remember(program) { mutableStateListOf<Double>() }
    val resHist = remember(program) { mutableStateListOf<Int>() }
    var shownMetrics by remember { mutableStateOf(setOf("power", "incline")) }
    var worldChoices by remember { mutableStateOf(WorldLook.choices(context).let { if (land != null) it.copy(land = land) else it }) }
    val draw = remember(program) { Random(program.name.hashCode()).nextInt() }
    val worldLook = remember(worldChoices, draw) { WorldLook.resolve(worldChoices, Random(draw)) }

    // The course's own hills, on top of the workout's grades: they change the bike's speed, the incline card and the graph.
    val hillAmp = remember(land) { RoadProfile.amplitudeFor(land) }
    val hillPhase = remember(program) { (program.name.hashCode() and 0xffff) / 65535.0 * 6.2832 }
    val livePower by rememberUpdatedState(powerOffset)
    val liveCadence by rememberUpdatedState(cadenceOffset)
    val liveResistance by rememberUpdatedState(resistanceTrim)
    val liveGrade by rememberUpdatedState(gradeTrim)
    LaunchedEffect(program, ftp) {
        var sinceSecond = 0
        val recent = ArrayDeque<BikeReading>()
        while (true) {
            delay(100)
            if (engine.snapshot.phase == RideEngine.Phase.RUNNING) engine.tick(100)
            val s = engine.snapshot
            snap = s
            val step = s.step
            val riding = s.phase == RideEngine.Phase.RUNNING
            val target = if (step != null && riding) (step.watts(ftp) + livePower + liveResistance * ftp / 24).coerceIn(0, 800) else 0
            val cadence = if (step != null) ((step.cadenceRpm ?: 88) + liveCadence).coerceIn(40, 140) else 0
            val courseGrade = RoadProfile.course(reading?.distanceMeters ?: 0.0, hillAmp, hillPhase)
            val r = currentBike.step(0.1, SimulatedBike.Input(target, cadence, ((step?.gradePercent ?: 0.0) + liveGrade + courseGrade).coerceIn(-10.0, 20.0), riding))
            reading = r
            recent.addLast(r); while (recent.size > 30) recent.removeFirst()
            sinceSecond += 100
            if (sinceSecond >= 1000) {
                sinceSecond = 0
                shownPower = recent.map { it.powerWatts }.average().toInt()
                shownCadence = recent.map { it.cadenceRpm }.average().toInt()
                shownSpeed = recent.map { it.speedKph }.average()
                if (riding) {
                    stats.add(s.totalElapsedMillis, r.powerWatts, r.cadenceRpm)
                    history.add(r.powerWatts)
                    cadHist.add(r.cadenceRpm)
                    liveHeart?.bpm?.let { hrHist.add(it) }
                    val g = r.gradePercent
                    if (g > 0) vertGain += r.speedKph / 3.6 * g / 100.0
                    gradeHist.add(r.gradePercent)
                    resHist.add(rideLevel(r.powerWatts, ftp, r.cadenceRpm))
                    if (program.testStepIndex != null && s.stepIndex == program.testStepIndex) testPowers.add(r.powerWatts)
                    statsTick++
                }
                fun target(st: com.ofit.protocol.RideStep?) = st?.let {
                    CyclingCoachTalk.Target(it.watts(ftp), it.cadenceRpm, it.gradePercent, it.standing)
                }
                talk.update(
                    CyclingCoachTalk.State(
                        running = riding, coolingDown = s.coolingDown && riding, elapsedMillis = s.totalElapsedMillis,
                        remainingMillis = s.totalRemainingMillis, stepIndex = s.stepIndex, stepRemainingMillis = s.stepRemainingMillis,
                        powerWatts = r.powerWatts, cadenceRpm = r.cadenceRpm, target = target(step), next = target(s.next),
                    ),
                    s.totalElapsedMillis,
                )?.let { caption = it }
            }
        }
    }
    LaunchedEffect(caption) { if (caption != null) { voice?.say(caption!!); delay(9_000); caption = null } }

    @Suppress("UNUSED_VARIABLE") val tick = statsTick
    val shown = reading
    val power = shownPower
    val zone = zones.zoneOf(power)
    val zoneColour = if (power == 0) Color(0x66FFFFFF) else POWER_ZONE_COLOURS[zone - 1]
    val step = snap.step
    val targetWatts = step?.watts(ftp)
    val phase = snap.phase

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The ride: the same 3D scene as the Virtual trails, moving at the bike's speed.
        if (youtubeId != null) {
            // A video ride: the YouTube video plays behind, its clock the workout's; a shield stops its own controls.
            val pos by rememberUpdatedState(snap.totalElapsedMillis)
            YouTubePlayer(
                videoId = youtubeId,
                playing = snap.phase == RideEngine.Phase.RUNNING,
                positionMillis = { pos.toInt() },
                modifier = Modifier.fillMaxSize(),
                volume = if (mutedForMusic) 0 else videoVolume,
                seekRequest = videoSeek,
                onTakenOver = { mutedForMusic = true },
            )
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                    onClick = { if (snap.phase == RideEngine.Phase.NOT_STARTED) engine.start() },
                ),
            )
        } else WorldScene(
            look = worldLook,
            distanceMeters = program.totalDurationSeconds * 8.0,
            miles = units == com.ofit.protocol.UnitSystem.IMPERIAL,
            speedKph = { reading?.speedKph ?: 0.0 },
            inclinePercent = { (reading?.gradePercent ?: 0.0) },
            running = { snap.phase == RideEngine.Phase.RUNNING },
            seed = (program.name.hashCode() and 0x7fff) + 1,
            mapCorner = true,
            profile = remember(program, ftp, mass, hillAmp) { RoadProfile.forRide(program, ftp, mass, hillAmp, hillPhase) },
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99050810), 0.18f to Color(0x22050810), 0.7f to Color(0x22050810), 1f to Color(0xCC050810))))

        // The cyclist coach on her bike.
        CoachFigure(
            choice = if (coachOn) activeCoach.choice else CoachChoice.OFF,
            look = activeCoach.look,
            speedKph = { reading?.speedKph ?: 0.0 },
            running = { snap.phase == RideEngine.Phase.RUNNING },
            // Feet at the bottom edge of the screen, as the runner stands (the view hangs 35 dp below the edge at full size).
            modifier = Modifier.align(Alignment.BottomCenter).offset(x = (-150).dp, y = (35 * coachSize).dp).size(width = (340 * coachSize).dp, height = (430 * coachSize).dp),
            ride = RideFeed(
                bikeColour = activeCoach.look.bikeColour,
                cadenceRpm = { (reading?.cadenceRpm ?: 0).toDouble() * coachPace },
                standing = { snap.step?.standing == true },
                riding = { snap.phase == RideEngine.Phase.RUNNING && (reading?.powerWatts ?: 0) > 0 },
            ),
        )

        // Top: the chosen stats. Tap the bar to pick which.
        fun tileOf(key: String): Pair<String, String> {
            val dist = shown?.distanceMeters ?: 0.0
            val elapsedS = (snap.totalElapsedMillis / 1000.0).coerceAtLeast(1.0)
            return when (key) {
                "remaining" -> "REMAINING" to clock(snap.totalRemainingMillis)
                "elapsed" -> "ELAPSED" to clock(snap.totalElapsedMillis)
                "step" -> ((if (snap.coolingDown) "COOL-DOWN" else step?.label?.uppercase() ?: "RIDE") + "  ${snap.stepIndex + 1}/${snap.stepCount}") to clock(snap.stepRemainingMillis)
                "power" -> "AVG POWER" to "${stats.averagePowerWatts} W"
                "np" -> "NORMALIZED" to (stats.normalizedPowerWatts?.let { "$it W" } ?: "--")
                "kcal" -> "CALORIES" to "${stats.kcal}"
                "kj" -> "WORK" to "%.0f kJ".format(stats.kilojoules)
                "distance" -> units.distanceUnit.uppercase() to "%.2f".format(units.distanceFromMeters(dist))
                "speed" -> ("SPEED " + units.speedUnit.uppercase()) to "%.1f".format(units.speedFromKph(shownSpeed))
                "avgspeed" -> ("AVG " + units.speedUnit.uppercase()) to "%.1f".format(units.speedFromKph(dist / elapsedS * 3.6))
                "vert" -> "VERT GAIN" to ("%.0f ".format(if (units == com.ofit.protocol.UnitSystem.IMPERIAL) vertGain * 3.281 else vertGain) + if (units == com.ofit.protocol.UnitSystem.IMPERIAL) "ft" else "m")
                "cadence" -> "AVG CADENCE" to "${stats.averageCadenceRpm} rpm"
                "tss" -> "TRAINING STRESS" to (stats.trainingStress()?.toString() ?: "--")
                "heart" -> ("HEART" + (liveHeart?.zone?.let { "  ZONE $it" } ?: "")) to (liveHeart?.bpm?.let { "$it bpm" } ?: "--")
                "avgheart" -> "AVG HEART" to (if (hrHist.isNotEmpty()) "${hrHist.average().toInt()} bpm" else "--")
                else -> key.uppercase() to ""
            }
        }
        Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xB30A0E17))
                .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(20.dp)).clickable { editTiles = true }.padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            tiles.forEach { key -> val (label, value) = tileOf(key); TopStat(label, value) }
        }
        Box(Modifier.statusBarsPadding().padding(10.dp).size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xB30A0E17)).clickable { if (active) askLeave = true else onBack() }, contentAlignment = Alignment.Center) {
            Text("←", fontSize = 26.sp, color = Color.White)
        }

        // The cards: power on the left, cadence on the right, each a fixed size so nothing moves.
        RideCard(
            "POWER", "$power", "watts", zoneColour, Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
            up = "+5", down = "-5", onUp = { powerOffset += 5 }, onDown = { powerOffset -= 5 },
            canUp = phase == RideEngine.Phase.RUNNING && powerOffset < 150, canDown = phase == RideEngine.Phase.RUNNING && powerOffset > -150,
            footer = {
                Text(
                    if (targetWatts != null) "Target $targetWatts W" + if (powerOffset != 0) "\n${"%+d".format(powerOffset)} W" else "" else "",
                    fontSize = 12.sp, color = Color(0xB3FFFFFF), textAlign = TextAlign.Center, lineHeight = 14.sp,
                )
            },
            sub = if (power == 0) "not pedalling" else "Z$zone ${PowerZones.zone(zone).name}",
        )
        RideCard(
            "CADENCE", "$shownCadence", "rpm", Color(0xFF38BDF8), Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
            up = "+5", down = "-5", onUp = { cadenceOffset += 5 }, onDown = { cadenceOffset -= 5 },
            canUp = phase == RideEngine.Phase.RUNNING && cadenceOffset < 40, canDown = phase == RideEngine.Phase.RUNNING && cadenceOffset > -40,
            footer = {
                Text(
                    step?.cadenceRpm?.let { "Target $it rpm" } ?: "Free cadence",
                    fontSize = 12.sp, color = Color(0xB3FFFFFF), textAlign = TextAlign.Center,
                )
            },
            sub = "%.1f %s".format(units.speedFromKph(shownSpeed), units.speedUnit),
        )
        // The bike's resistance: the level it would be set to for the power and cadence now, 1 to 20.
        val level = if (phase == RideEngine.Phase.RUNNING && power > 0) rideLevel(power, ftp, shownCadence) else 0
        RideCard(
            "RESISTANCE", if (level == 0) "--" else "$level", "of 20", Color(0xFFA78BFA), Modifier.align(Alignment.CenterEnd).padding(end = 144.dp),
            up = "+1", down = "-1", onUp = { resistanceTrim += 1 }, onDown = { resistanceTrim -= 1 },
            canUp = phase == RideEngine.Phase.RUNNING && resistanceTrim < 6, canDown = phase == RideEngine.Phase.RUNNING && resistanceTrim > -6,
            footer = { Text(if (resistanceTrim != 0) "${"%+d".format(resistanceTrim)} from workout" else "As the workout asks", fontSize = 11.sp, color = Color(0xB3FFFFFF), textAlign = TextAlign.Center, lineHeight = 13.sp) },
            sub = "", width = 104.dp,
        )
        // The incline: the workout's grade plus the rider's own change.
        val grade = (shown?.gradePercent ?: ((step?.gradePercent ?: 0.0) + gradeTrim)).coerceIn(-10.0, 20.0)
        RideCard(
            "INCLINE", "%+.1f".format(grade), "%", Color(0xFF34D399), Modifier.align(Alignment.CenterStart).padding(start = 144.dp),
            up = "+.5", down = "-.5", onUp = { gradeTrim += 0.5 }, onDown = { gradeTrim -= 0.5 },
            canUp = grade < 20.0, canDown = grade > -10.0,
            footer = { Text(if (gradeTrim != 0.0) "workout ${"%+.1f".format(step?.gradePercent ?: 0.0)} %" else "Course hills", fontSize = 11.sp, color = Color(0xB3FFFFFF), textAlign = TextAlign.Center, lineHeight = 13.sp) },
            sub = "", width = 104.dp,
        )

        // The coach's caption, then the chart and the controls.
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (caption != null && coachCaptions) {
                Text(
                    "${activeCoach.name}: $caption", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    // Only as wide as the gap between the side cards, so the captions never cover the controls at the edges (user 2026-11-26).
                    modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 340.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xCC000000)).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            if (sceneryOpen) {
                Box(Modifier.align(Alignment.CenterHorizontally)) {
                    SceneryPicker(
                        choices = worldChoices, showing = worldLook,
                        onChoices = { c -> worldChoices = c; WorldLook.save(context, c) },
                        modifier = Modifier.padding(horizontal = 150.dp),
                        wrap = true,
                    )
                }
            }
            RideGraphs(program, ftp, snap, shownMetrics, { m -> shownMetrics = if (m in shownMetrics) (if (shownMetrics.size > 1) shownMetrics - m else shownMetrics) else shownMetrics + m }, history, cadHist, gradeHist, resHist, Modifier.fillMaxWidth().height(150.dp))
            // The bottom bar, built from the treadmill screens' own buttons and menus so both screens work the same way.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xB30A0E17)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoachMenuButton(
                        runCoach = if (coachOn) activeCoach.choice else CoachChoice.OFF, coaches = coaches, activeCoachId = activeCoach.id,
                        onPickCoach = { c -> if (c == null) coachOn = false else { coachOn = true; activeCoach = c; CoachRoster.setActive(context, c.id) } },
                        coachSpeaks = coachSpeaks, onCoachSpeaks = { coachSpeaks = it; videoPrefs.edit().putBoolean("coach_speaks", it).apply() },
                        coachCaptions = coachCaptions, onCoachCaptions = { coachCaptions = it; videoPrefs.edit().putBoolean("coach_captions", it).apply() },
                        coachVolume = coachVolume, onCoachVolume = { coachVolume = it; videoPrefs.edit().putFloat("coach_volume", it).apply() },
                        coachPace = coachPace, onCoachPace = { coachPace = it; videoPrefs.edit().putFloat("coach_pace:ride", it).apply() },
                        coachSize = coachSize, onCoachSize = { coachSize = it; videoPrefs.edit().putFloat("coach_size", it).apply() },
                        onDesignCoach = { designingCoach = true },
                        title = "Ride with a coach", rowDetail = "rides ahead at your speed and cheers you on", paceDetail = "match the coach's pedalling to the bike", noCoachDetail = "no coach on the ride",
                    )
                    if (youtubeId == null) HudSquareButton(Icons.Filled.Landscape, "Scenery: landscape, time of day and weather", true, { sceneryOpen = !sceneryOpen })
                    if (powerOffset != 0 || cadenceOffset != 0 || resistanceTrim != 0 || gradeTrim != 0.0) {
                        HudActionButton(Icons.Filled.Refresh, "Rejoin", true, { powerOffset = 0; cadenceOffset = 0; resistanceTrim = 0; gradeTrim = 0.0 }, background = Color(0x33F59E0B))
                    }
                }
                Text(
                    program.name, fontSize = 13.sp, color = Color(0x88FFFFFF), maxLines = 1,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp), textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SoundMenuButton(
                        volume = videoVolume, onVolume = { videoVolume = it; videoPrefs.edit().putInt("volume", it).apply() },
                        videoMutedForMusic = mutedForMusic,
                        onMusicStarts = { mutedForMusic = true },
                        onVideoSoundInstead = { mutedForMusic = false; OutsideMusic.pause(context) },
                        hasVideoAudio = youtubeId != null,
                        runCoach = if (coachOn) activeCoach.choice else CoachChoice.OFF, coachSpeaks = coachSpeaks, coachVolume = coachVolume,
                        onCoachVolume = { coachVolume = it; videoPrefs.edit().putFloat("coach_volume", it).apply() },
                    )
                    HudSquareButton(Icons.Filled.FastRewind, "Back 30 seconds", active, { seekBy(-30_000) })
                    HudSquareButton(Icons.Filled.FastForward, "Forward 30 seconds", active, { seekBy(30_000) })
                    HudActionButton(
                        icon = if (phase == RideEngine.Phase.RUNNING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        label = when (phase) {
                            RideEngine.Phase.NOT_STARTED -> if (countdown > 0) "$countdown" else "Start"
                            RideEngine.Phase.RUNNING -> "Pause"; RideEngine.Phase.PAUSED -> "Resume"; RideEngine.Phase.DONE -> "Done"
                        },
                        background = if (phase == RideEngine.Phase.RUNNING) Color(0x33FFFFFF) else Color(0xFF2563EB),
                        enabled = true,
                        onClick = {
                            when (phase) {
                                RideEngine.Phase.NOT_STARTED -> if (countdown == 0) countdown = 3
                                RideEngine.Phase.RUNNING -> engine.pause()
                                RideEngine.Phase.PAUSED -> engine.resume()
                                RideEngine.Phase.DONE -> onBack()
                            }
                        },
                    )
                    HudActionButton(Icons.Filled.SkipNext, "Skip", active, { engine.skip() })
                    HudActionButton(Icons.Filled.Stop, "End", active, { askEnd = true }, background = Color(0x33F87171))
                }
            }
        }

        // What comes next, as the ribbon's "Next:" pill does on the treadmill screens.
        val next = snap.next
        if (next != null && phase == RideEngine.Phase.RUNNING) {
            Text(
                "Next: ${next.label.ifBlank { "Ride" }} · ${next.watts(ftp)} W" + (if (next.gradePercent != 0.0) " · ${"%+.1f".format(next.gradePercent)} %" else ""),
                fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 100.dp).clip(RoundedCornerShape(50)).background(Color(0xB30A0E17)).padding(horizontal = 14.dp, vertical = 5.dp),
            )
        }
        if (countdown > 0) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                Text("$countdown", fontSize = 160.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        if (editTiles) {
            val all = listOf("remaining" to "Time remaining", "elapsed" to "Time elapsed", "step" to "Step", "power" to "Average power", "np" to "Normalized power", "kcal" to "Calories", "kj" to "Work (kJ)",
                "distance" to "Distance", "speed" to "Speed", "avgspeed" to "Average speed", "vert" to "Vertical gain", "cadence" to "Average cadence", "tss" to "Training stress", "heart" to "Heart rate", "avgheart" to "Average heart rate")
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editTiles = false },
                title = { Text("Top bar stats (up to 6)") },
                text = {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        all.forEach { (key, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = key in tiles,
                                onClick = {
                                    tiles = if (key in tiles) (if (tiles.size > 1) tiles - key else tiles) else if (tiles.size < 6) tiles + key else tiles
                                    videoPrefs.edit().putString("ride_tiles", tiles.joinToString(",")).apply()
                                },
                                label = { Text(label, fontSize = 13.sp) },
                            )
                        }
                    }
                },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { editTiles = false }) { Text("Done") } },
            )
        }
        if (designingCoach) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { designingCoach = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            ) {
                CoachRosterDesigner(
                    onDone = { designingCoach = false },
                    onSaved = { c -> coaches = CoachRoster.list(context); activeCoach = c; coachOn = true },
                )
            }
        }
        // Cooling down: how long is left, and a way to stop early, as the run screen's banner has.
        if (snap.coolingDown && phase == RideEngine.Phase.RUNNING) {
            Row(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 138.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0F3D2E)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("COOLING DOWN · ${clock(snap.totalRemainingMillis)} left · easy spin", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                androidx.compose.material3.TextButton(onClick = { engine.end() }) { Text("End cool-down") }
            }
        }
        if (askEnd) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askEnd = false },
                title = { Text("End the ride?") },
                text = { Text("You will see your numbers so far.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { askEnd = false; engine.end() }) { Text("End ride") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askEnd = false }) { Text("Keep going") } },
            )
        }
        if (askLeave) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askLeave = false },
                title = { Text("Leave the ride?") },
                text = { Text("The ride so far is not saved.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { askLeave = false; onBack() }) { Text("Leave") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askLeave = false }) { Text("Keep going") } },
            )
        }

        // The summary.
        if (phase == RideEngine.Phase.DONE) {
            val bestMinute = history.windowed(60) { it.average() }.maxOrNull()
            val isRamp = program.name.startsWith("Ramp test")
            val estimate = when {
                program.testStepIndex != null && testPowers.size >= 10 -> PowerZones.ftpFromTwentyMinuteTest(testPowers.average().toInt())
                isRamp && bestMinute != null -> (bestMinute * 0.75).toInt()
                else -> null
            }
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(640.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF16181D)).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("Ride complete", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(program.name, color = Color(0xAAFFFFFF))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("TIME", clock(snap.totalElapsedMillis))
                        Stat("AVG POWER", "${stats.averagePowerWatts} W")
                        Stat("NORMALIZED", stats.normalizedPowerWatts?.let { "$it W" } ?: "--")
                        Stat("MAX POWER", "${stats.maxPowerWatts} W")
                        Stat("WORK", "%.0f kJ".format(stats.kilojoules))
                        Stat("CALORIES", "${stats.kcal}")
                        Stat("AVG CADENCE", "${stats.averageCadenceRpm} rpm")
                        Stat("TRAINING STRESS", stats.trainingStress()?.toString() ?: "--")
                        Stat(units.distanceUnit.uppercase(), "%.2f".format(units.distanceFromMeters(shown?.distanceMeters ?: 0.0)))
                        Stat("VERT GAIN", "%.0f %s".format(if (units == com.ofit.protocol.UnitSystem.IMPERIAL) vertGain * 3.281 else vertGain, if (units == com.ofit.protocol.UnitSystem.IMPERIAL) "ft" else "m"))
                        if (hrHist.isNotEmpty()) Stat("HEART RATE", "${hrHist.average().toInt()} avg · ${hrHist.max()} max")
                    }
                    Text("Time in each power zone", fontSize = 12.sp, color = Color(0x99FFFFFF))
                    Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        (1..7).forEach { z ->
                            val secs = stats.secondsInZone(z)
                            Box(Modifier.weight(maxOf(secs, 1).toFloat()).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(POWER_ZONE_COLOURS[z - 1].copy(alpha = if (secs > 0) 1f else 0.15f)), contentAlignment = Alignment.Center) {
                                if (secs >= 90) Text("Z$z ${secs / 60}m", fontSize = 11.sp, color = Color(0xFF111111), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (estimate != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                (if (isRamp) "Estimated FTP from your best minute: " else "Estimated FTP from your 20-minute block: ") + "$estimate W",
                                modifier = Modifier.weight(1f), fontSize = 16.sp,
                            )
                            Tile("Save as my FTP", true) { onSaveFtp(estimate) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) { Tile("Done", true) { onBack() } }
                }
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).toInt().coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun TopStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 10.sp, letterSpacing = 1.sp, color = Color(0x99FFFFFF))
    }
}

/**
 * A control card, the same fixed size as the treadmill's (128 x 326 dp): a header, a + button, the
 * reading, a - button and a footer slot, so no button ever moves.
 */
@Composable
private fun RideCard(
    title: String, value: String, unit: String, accent: Color, modifier: Modifier,
    up: String, down: String, onUp: () -> Unit, onDown: () -> Unit, canUp: Boolean, canDown: Boolean,
    footer: @Composable () -> Unit, sub: String, width: androidx.compose.ui.unit.Dp = 128.dp,
) {
    Column(
        modifier.width(width).height(326.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xB30A0E17)).border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) { Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = accent) }
        CardButton(up, accent, canUp, onUp)
        Column(Modifier.fillMaxWidth().height(64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(value, fontSize = if (value.length > 3) 28.sp else 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(unit, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xCCFFFFFF))
        }
        CardButton(down, accent, canDown, onDown)
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(sub, fontSize = 11.sp, color = accent, textAlign = TextAlign.Center, maxLines = 1, fontWeight = FontWeight.SemiBold)
                footer()
            }
        }
    }
}

@Composable
private fun CardButton(text: String, accent: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(if (enabled) accent.copy(alpha = 0.22f) else Color(0x1AFFFFFF))
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .border(1.dp, if (enabled) accent.copy(alpha = 0.55f) else Color(0x22FFFFFF), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (enabled) Color.White else Color(0x66FFFFFF)) }
}

/** The resistance level (1 to 20) a bike would be set to for this power and cadence. */
private fun rideLevel(power: Int, ftp: Int, cadence: Int): Int =
    if (power <= 0) 0 else (1 + 19.0 * (power / (ftp * 1.5)) * (90.0 / (if (cadence > 0) cadence else 90).coerceAtLeast(40))).toInt().coerceIn(1, 20)

private val GRAPH_COLOURS = mapOf("power" to Color.White, "cadence" to Color(0xFF38BDF8), "incline" to Color(0xFF34D399), "resistance" to Color(0xFFA78BFA))
private val GRAPH_NAMES = listOf("power" to "Power", "cadence" to "Cadence", "incline" to "Incline", "resistance" to "Resistance")

/**
 * Independent graphs for the ride's metrics, as the treadmill screens' ribbon has speed and incline: each metric is its own line
 * over the whole workout with its own scale (the first picked on the left axis, the last on the right), the plan drawn as steps and
 * what the rider did as a line. Power's plan is also drawn as zone-coloured bars. The chips choose which graphs show.
 */
@Composable
private fun RideGraphs(
    program: RideProgram, ftp: Int, snap: RideEngine.Snapshot, shown: Set<String>, onToggle: (String) -> Unit,
    power: List<Int>, cadence: List<Int>, grade: List<Double>, resistance: List<Int>, modifier: Modifier,
) {
    val zones = remember { PowerZones(100) }
    val total = program.totalDurationSeconds.toFloat().coerceAtLeast(1f)
    // Each metric's range.
    val powerMax = (program.hardestPercent.coerceAtLeast(110) + 15) * ftp / 100f
    val gradeMin = minOf(0.0, program.steps.minOf { it.gradePercent }, grade.minOrNull() ?: 0.0).toFloat()
    val gradeMax = maxOf(gradeMin + 2.0, program.steps.maxOf { it.gradePercent }, grade.maxOrNull() ?: 0.0).toFloat()
    val ranges = mapOf("power" to (0f to powerMax), "cadence" to (40f to 120f), "incline" to (gradeMin to gradeMax), "resistance" to (0f to 20f))
    val order = GRAPH_NAMES.map { it.first }.filter { it in shown }
    fun axis(metric: String, f: Float): String {
        val (lo, hi) = ranges.getValue(metric)
        val v = lo + (hi - lo) * f
        return when (metric) { "power" -> "%.0f W".format(v); "cadence" -> "%.0f rpm".format(v); "incline" -> "%.1f %%".format(v); else -> "%.0f".format(v) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
            GRAPH_NAMES.forEach { (key, label) ->
                val on = key in shown
                val c = GRAPH_COLOURS.getValue(key)
                androidx.compose.material3.FilterChip(
                    selected = on, onClick = { onToggle(key) },
                    label = { Text(label, fontSize = 13.sp, color = if (on) Color(0xFF111111) else Color.White) },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = c, containerColor = Color(0xB30A0E17)),
                    shape = RoundedCornerShape(50),
                )
            }
        }
        Row(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xB30A0E17)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.fillMaxHeight().width(56.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                val m = order.first()
                listOf(1f, 0.5f, 0f).forEach { Text(axis(m, it), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = GRAPH_COLOURS.getValue(m)) }
            }
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                val pad = 6f
                val w = size.width
                val h = size.height - 2 * pad
                fun x(seconds: Float) = w * seconds / total
                fun y(metric: String, v: Float): Float { val (lo, hi) = ranges.getValue(metric); return pad + h - h * ((v - lo) / (hi - lo)).coerceIn(0f, 1f) }
                for (gy in listOf(pad, pad + h / 2, pad + h)) drawLine(Color(0x1FFFFFFF), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                fun plan(metric: String, value: (com.ofit.protocol.RideStep) -> Float?, colour: Color, dashed: Boolean) {
                    val path = Path(); var cursor = 0; var started = false
                    for (st in program.steps) {
                        val v = value(st)
                        if (v != null) {
                            if (!started) { path.moveTo(x(cursor.toFloat()), y(metric, v)); started = true } else path.lineTo(x(cursor.toFloat()), y(metric, v))
                            path.lineTo(x((cursor + st.durationSeconds).toFloat()), y(metric, v))
                        }
                        cursor += st.durationSeconds
                    }
                    val dash = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null
                    drawPath(path, colour, style = Stroke(width = 3f, pathEffect = dash))
                }
                fun actual(metric: String, series: List<Float>, colour: Color) {
                    if (series.size < 2) return
                    val path = Path()
                    series.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i.toFloat()), y(metric, v)) else path.lineTo(x(i.toFloat()), y(metric, v)) }
                    drawPath(path, colour, style = Stroke(width = 3.5f))
                }
                if ("power" in shown) {
                    var cx = 0f
                    for (st in program.steps) {
                        val sw = x(st.durationSeconds.toFloat())
                        val top = y("power", st.watts(ftp).toFloat())
                        drawRect(POWER_ZONE_COLOURS[zones.zoneOf(st.powerPercentFtp) - 1].copy(alpha = 0.4f), Offset(cx, top), Size(sw + 0.5f, pad + h - top))
                        cx += sw
                    }
                    actual("power", power.map { it.toFloat() }, GRAPH_COLOURS.getValue("power"))
                }
                if ("cadence" in shown) {
                    plan("cadence", { it.cadenceRpm?.toFloat() }, GRAPH_COLOURS.getValue("cadence").copy(alpha = 0.6f), true)
                    actual("cadence", cadence.map { it.toFloat() }, GRAPH_COLOURS.getValue("cadence"))
                }
                if ("incline" in shown) {
                    plan("incline", { it.gradePercent.toFloat() }, GRAPH_COLOURS.getValue("incline").copy(alpha = 0.6f), true)
                    actual("incline", grade.map { it.toFloat() }, GRAPH_COLOURS.getValue("incline"))
                }
                if ("resistance" in shown) actual("resistance", resistance.map { it.toFloat() }, GRAPH_COLOURS.getValue("resistance"))
                val nowX = x(snap.totalElapsedMillis / 1000f)
                drawLine(Color(0xFFFFD54F), Offset(nowX, pad), Offset(nowX, pad + h), strokeWidth = 3f)
            }
            if (order.size > 1) {
                Spacer(Modifier.width(8.dp))
                Column(Modifier.fillMaxHeight().width(56.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.Start) {
                    val m = order.last()
                    listOf(1f, 0.5f, 0f).forEach { Text(axis(m, it), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = GRAPH_COLOURS.getValue(m)) }
                }
            }
        }
    }
}
