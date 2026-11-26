package com.ofit.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.app.settings.LocalUnits
import com.ofit.protocol.BikeReading
import com.ofit.protocol.CyclingCoachTalk
import com.ofit.protocol.PowerZones
import com.ofit.protocol.RideStats
import com.ofit.protocol.SimulatedBike
import kotlinx.coroutines.delay

/** Zone colours, 1 to 7: the same on every cyclist screen. */
val POWER_ZONE_COLOURS = listOf(
    Color(0xFF9AA0A6), Color(0xFF4FC3F7), Color(0xFF66BB6A), Color(0xFFFFD54F), Color(0xFFFFA726), Color(0xFFEF5350), Color(0xFFAB47BC),
)

/**
 * A made-up bike to try the cyclist's screens and coach on (cyclist support, 2026-11-26). It is not a
 * real bike: power, cadence and speed come from [SimulatedBike], driven by the sliders here. The same
 * readings will later come from a real bike over Bluetooth, and the cyclist's workout screen will show them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BikeSimulatorScreen(ftpWatts: Int?, weightKg: Double?, onBack: () -> Unit) {
    val units = LocalUnits.current
    val ftp = ftpWatts ?: 200
    val zones = remember(ftp) { PowerZones(ftp) }
    val mass = (weightKg ?: 75.0) + 9.0 // rider and bike
    val bike = remember(mass) { SimulatedBike(mass) }
    val stats = remember(ftp) { RideStats(zones) }
    val coach = remember(ftp) { CyclingCoachTalk(zones = zones) }

    var running by remember { mutableStateOf(false) }
    var targetWatts by remember(ftp) { mutableStateOf(zones.targetFor(2).toFloat()) }
    var targetCadence by remember { mutableStateOf(90f) }
    var grade by remember { mutableStateOf(0f) }
    var pedalling by remember { mutableStateOf(true) }
    var intervals by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<BikeReading?>(null) }
    var elapsedMs by remember { mutableStateOf(0L) }
    var statsTick by remember { mutableStateOf(0) }
    var caption by remember { mutableStateOf<String?>(null) }
    var captionAt by remember { mutableStateOf(0L) }

    val liveWatts by rememberUpdatedState(targetWatts)
    val liveCadence by rememberUpdatedState(targetCadence)
    val liveGrade by rememberUpdatedState(grade)
    val livePedalling by rememberUpdatedState(pedalling)
    val liveIntervals by rememberUpdatedState(intervals)

    LaunchedEffect(running, ftp) {
        var sinceSecond = 0
        while (running) {
            delay(100)
            // Demo intervals: a minute easy (zone 2), a minute hard (zone 5), over and over.
            val easy = zones.targetFor(2); val hard = zones.targetFor(5)
            val hardNow = (elapsedMs / 60_000) % 2L == 1L
            if (liveIntervals) targetWatts = (if (hardNow) hard else easy).toFloat()
            val r = bike.step(0.1, SimulatedBike.Input(liveWatts.toInt(), liveCadence.toInt(), liveGrade.toDouble(), livePedalling))
            reading = r
            elapsedMs += 100
            sinceSecond += 100
            if (sinceSecond >= 1000) {
                sinceSecond = 0
                stats.add(elapsedMs, r.powerWatts, r.cadenceRpm)
                statsTick++
                val total = 30 * 60_000L
                val nextBlockMs = 60_000 - elapsedMs % 60_000
                val target = CyclingCoachTalk.Target(liveWatts.toInt().takeIf { livePedalling }, liveCadence.toInt(), liveGrade.toDouble())
                val next = if (liveIntervals) CyclingCoachTalk.Target(if (hardNow) easy else hard, liveCadence.toInt(), liveGrade.toDouble()) else null
                coach.update(
                    CyclingCoachTalk.State(
                        running = true, elapsedMillis = elapsedMs, remainingMillis = (total - elapsedMs).coerceAtLeast(1),
                        stepIndex = (elapsedMs / 60_000).toInt(), stepRemainingMillis = nextBlockMs,
                        powerWatts = r.powerWatts, cadenceRpm = r.cadenceRpm, target = target, next = next,
                    ),
                    elapsedMs,
                )?.let { caption = it; captionAt = elapsedMs }
            }
        }
    }
    // A caption stays up for a few seconds.
    val shownCaption = caption?.takeIf { elapsedMs - captionAt < 9_000 }

    fun reset() {
        running = false; bike.reset(); stats.let { }; reading = null; elapsedMs = 0; caption = null; statsTick = 0
    }

    val shown = reading
    val power = shown?.powerWatts ?: 0
    val zone = zones.zoneOf(power)
    val zoneColour = if (power == 0) Color(0x33FFFFFF) else POWER_ZONE_COLOURS[zone - 1]
    @Suppress("UNUSED_VARIABLE") val tick = statsTick // recompose the numbers once a second

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        val wide = maxWidth >= 840.dp
        val content: @Composable (Modifier, Modifier) -> Unit = { readingsModifier, controlsModifier ->
            // ---- readings ----
            Column(readingsModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Reading("POWER", "$power", "watts", zoneColour, Modifier.weight(1f)) {
                        Text(
                            if (power == 0) "not pedalling" else "Zone $zone · ${PowerZones.zone(zone).name}\n${zones.percent(power)} % of FTP",
                            fontSize = 12.sp, lineHeight = 14.sp, color = Color(0xCCFFFFFF), textAlign = TextAlign.Center,
                        )
                    }
                    Reading("CADENCE", "${shown?.cadenceRpm ?: 0}", "rpm", Color(0xFF38BDF8), Modifier.weight(1f)) {
                        Text("target ${targetCadence.toInt()}", fontSize = 13.sp, color = Color(0xCCFFFFFF))
                    }
                    Reading("SPEED", "%.1f".format(units.speedFromKph(shown?.speedKph ?: 0.0)), units.speedUnit, Color(0xFF4ADE80), Modifier.weight(1f)) {
                        Text("road ${"%+.0f".format(grade)} %", fontSize = 13.sp, color = Color(0xCCFFFFFF))
                    }
                }
                // The ride so far.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val t = (elapsedMs / 1000).toInt()
                    Stat("TIME", "%d:%02d".format(t / 60, t % 60))
                    Stat("DISTANCE", "%.2f %s".format(units.distanceFromMeters(shown?.distanceMeters ?: 0.0), units.distanceUnit))
                    Stat("AVG POWER", "${stats.averagePowerWatts} W")
                    Stat("NORMALIZED", stats.normalizedPowerWatts?.let { "$it W" } ?: "--")
                    Stat("W / KG", "%.2f".format(stats.wattsPerKg(power, weightKg ?: 75.0)))
                    Stat("WORK", "%.0f kJ".format(stats.kilojoules))
                    Stat("CALORIES", "${stats.kcal}")
                    Stat("AVG CADENCE", "${stats.averageCadenceRpm}")
                }
                // The coach's caption.
                Box(
                    Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xCC0D0D0D)).padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(shownCaption?.let { "Coach: $it" } ?: "The coach speaks here as you ride.", color = if (shownCaption != null) Color.White else Color(0x77FFFFFF), fontSize = 16.sp, maxLines = 2)
                }
                Text(
                    "Not a real bike: a made-up one, to try the cyclist's screens and coach. FTP ${ftp} W" + if (ftpWatts == null) " (not set: edit it in your profile)." else ".",
                    fontSize = 12.sp, color = Color(0x88FFFFFF),
                )
            }
            // ---- controls ----
            Column(controlsModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label("EFFORT  ${targetWatts.toInt()} W")
                Slider(value = targetWatts, onValueChange = { targetWatts = it; intervals = false }, valueRange = 0f..500f, steps = 99)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..6).forEach { z ->
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(POWER_ZONE_COLOURS[z - 1].copy(alpha = if (zones.zoneOf(targetWatts.toInt()) == z) 1f else 0.35f))
                                .clickable { targetWatts = zones.targetFor(z).toFloat(); intervals = false },
                            contentAlignment = Alignment.Center,
                        ) { Text("Z$z", fontWeight = FontWeight.Bold, color = Color(0xFF111111), fontSize = 16.sp) }
                    }
                }
                Label("CADENCE  ${targetCadence.toInt()} rpm")
                Slider(value = targetCadence, onValueChange = { targetCadence = it }, valueRange = 40f..130f)
                Label("ROAD  ${"%+.0f".format(grade)} %")
                Slider(value = grade, onValueChange = { grade = it }, valueRange = -8f..15f)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(if (running) "Pause" else "Start", true) { running = !running }
                    Tile(if (pedalling) "Pedal" else "Coast", pedalling) { pedalling = !pedalling }
                    Tile("Demo intervals", intervals) { intervals = !intervals }
                    Tile("Reset", false) { reset() }
                }
            }
        }
        if (wide) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.ofit.app.ui.ScreenHeader("Bike simulator", "Try the cyclist's screens and coach with a made-up bike", onBack = onBack)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) { content(Modifier.weight(1.5f), Modifier.weight(1f)) }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                com.ofit.app.ui.ScreenHeader("Bike simulator", "Try the cyclist's screens and coach with a made-up bike", onBack = onBack)
                content(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = Color(0x99FFFFFF))

/** A big reading with a coloured edge, a unit and a line under it; a fixed size so nothing moves. */
@Composable
private fun Reading(title: String, value: String, unit: String, accent: Color, modifier: Modifier, extra: @Composable () -> Unit) {
    Column(
        modifier
            .height(210.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xB30A0E17))
            .border(2.dp, accent, RoundedCornerShape(22.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = accent)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 64.sp, lineHeight = 66.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(unit, fontSize = 16.sp, color = Color(0xCCFFFFFF))
        }
        Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) { extra() }
    }
}

@Composable
internal fun Stat(label: String, value: String) {
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 10.sp, letterSpacing = 1.sp, color = Color(0x99FFFFFF))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** A square control, 72 x 72 dp (the app's standing preference: square, never stretched wide). */
@Composable
internal fun Tile(text: String, on: Boolean, size: Dp = 72.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp))
            .background(if (on) MaterialTheme.colorScheme.primary else Color(0x1AFFFFFF)).clickable(onClick = onClick).padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (on) Color(0xFF111111) else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 15.sp)
    }
}
