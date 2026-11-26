package com.ofit.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.protocol.RideProgram
import com.ofit.protocol.RideTrailProgram
import com.ofit.protocol.TrailProgram

/**
 * Virtual rides (user request 2026-11-26): the cyclist's virtual trails. Pick a 3D landscape, how long and
 * how hard (a share of FTP), the time of day and the weather, and ride it. On a tablet it is one screen
 * like [TrailsScreen]: landscapes on the left, options on the right, Go along the bottom.
 */
@Composable
fun RideTrailsScreen(
    ftpWatts: Int?,
    onGo: (TrailProgram.Trail, RideProgram) -> Unit,
    onBack: () -> Unit,
    /** Cross over to the running version of this screen (Virtual trails). */
    onRun: (() -> Unit)? = null,
) {
    var key by rememberSaveable { mutableStateOf(TrailProgram.TRAILS.first().key) }
    var minutes by rememberSaveable { mutableStateOf(30) }
    var effortName by rememberSaveable { mutableStateOf(RideTrailProgram.Effort.STEADY.name) }
    val trail = TrailProgram.trail(key)
    val effort = RideTrailProgram.Effort.valueOf(effortName)
    val program = remember(key, minutes, effortName) { RideTrailProgram.program(trail, minutes, effort) }
    val ftp = ftpWatts ?: 200
    val context = LocalContext.current
    var look by remember { mutableStateOf(WorldLook.choices(context)) }
    val setLook: (WorldLook) -> Unit = { look = it; WorldLook.save(context, it) }

    val options: @Composable (Dp) -> Unit = { tile ->
        Group("HOW LONG") {
            listOf(20, 30, 45, 60).forEach { m -> Square("$m", "min", m == minutes, tile) { minutes = m } }
        }
        Group("HOW HARD") {
            RideTrailProgram.Effort.entries.forEach { e ->
                Square(e.label, "${(ftp * e.percentFtp / 100.0).toInt()} W", e == effort, tile) { effortName = e.name }
            }
        }
        Group("TIME OF DAY") {
            (listOf(WorldLook.SURPRISE to "Surprise") + WorldLook.TIMES).forEach { (k, label) ->
                Square(label, if (k == WorldLook.SURPRISE) "any" else "", look.time == k, tile) { setLook(look.copy(time = k)) }
            }
        }
        Group("WEATHER") {
            (listOf(WorldLook.SURPRISE to "Surprise") + WorldLook.WEATHERS).forEach { (k, label) ->
                Square(label, if (k == WorldLook.SURPRISE) "any" else "", look.weather == k, tile) { setLook(look.copy(weather = k)) }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.ofit.app.ui.ScreenHeader("Virtual routes", "Ride through a 3D landscape on the simulated bike", onBack = onBack) { onRun?.let { RunRideSwitch(true, it, {}) } }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TrailProgram.TRAILS.chunked(4).forEach { row ->
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { t -> TrailCard(t, selected = t.key == key, onClick = { key = t.key }, modifier = Modifier.weight(1f), compact = true) }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceBetween) { options(72.dp) }
                }
                RideGoBar(program, trail, ftp, Modifier.fillMaxWidth().height(104.dp), onGo)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                com.ofit.app.ui.ScreenHeader("Virtual routes", "Ride through a 3D landscape on the simulated bike", onBack = onBack) { onRun?.let { RunRideSwitch(true, it, {}) } }
                TrailProgram.TRAILS.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { t -> TrailCard(t, selected = t.key == key, onClick = { key = t.key }, modifier = Modifier.weight(1f)) }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { options(80.dp) }
                RideGoBar(program, trail, ftp, Modifier.fillMaxWidth().height(150.dp), onGo)
            }
        }
    }
}

/** The ride as it will go: its shape, what the landscape is, and a square Go button. */
@Composable
private fun RideGoBar(program: RideProgram, trail: TrailProgram.Trail, ftp: Int, modifier: Modifier, onGo: (TrailProgram.Trail, RideProgram) -> Unit) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF1A1A1A))) {
        RideShape(program, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color(0xF00D0D0D), 0.6f to Color(0x990D0D0D), 1f to Color(0x000D0D0D))))
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(program.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                Text(trail.blurb, color = Color(0xDDFFFFFF), fontSize = 14.sp, maxLines = 1)
                Text(
                    "Hills up to ${"%.1f".format(program.steps.maxOf { it.gradePercent }).removeSuffix(".0")} % · up to ${program.hardestPercent} % of your FTP ($ftp W) · warm-up and cool-down",
                    color = Color(0xAAFFFFFF), fontSize = 13.sp, maxLines = 1,
                )
            }
            Box(
                Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFFF5F7F8)).clickable { onGo(trail, program) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Open the ride", tint = Color(0xFF0D0D0D), modifier = Modifier.size(34.dp))
                    Text("Go", fontWeight = FontWeight.Bold, color = Color(0xFF0D0D0D))
                }
            }
        }
    }
}
