package com.ofit.app.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.protocol.PowerZones
import com.ofit.protocol.RideProgram
import com.ofit.protocol.RideWorkouts

/**
 * The cycling workouts (cyclist support, 2026-11-26): pick one and ride it on the simulated bike. Laid out exactly like My workouts
 * (user 2026-11-26: "it jumps around to different menu experiences"): the same header with action buttons and the Run | Ride switch at the
 * right, then search and sort, filter chips, and a grid of cards.
 */
@Composable
fun RidesScreen(ftpWatts: Int?, onPick: (RideProgram) -> Unit, onBack: () -> Unit, onVirtual: () -> Unit = {}, onVideos: () -> Unit = {},
    /** Cross over to My workouts, and open the bike simulator. */
    onRun: (() -> Unit)? = null, onSimulator: (() -> Unit)? = null) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("Name") }
    var filter by remember { mutableStateOf("All") }
    var levelFilter by remember { mutableStateOf("Any effort") }
    val accent = MaterialTheme.colorScheme.primary
    val all = RideWorkouts.all
    val shown = all
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        .filter {
            when (filter) {
                "Under 40 min" -> it.totalDurationSeconds < 40 * 60
                "40 min +" -> it.totalDurationSeconds >= 40 * 60
                else -> true
            }
        }
        .filter {
            when (levelFilter) {
                "Easy" -> it.hardestPercent < 80
                "Medium" -> it.hardestPercent in 80..99
                "Hard" -> it.hardestPercent >= 100
                else -> true
            }
        }
        .let { list ->
            when (sort) {
                "Shortest" -> list.sortedBy { it.totalDurationSeconds }
                "Longest" -> list.sortedByDescending { it.totalDurationSeconds }
                "Hardest" -> list.sortedByDescending { it.hardestPercent }
                else -> list.sortedBy { it.name.lowercase() }
            }
        }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        com.ofit.app.ui.ScreenHeader(
            "Rides",
            "${all.size} workouts · " + (if (ftpWatts != null) "targets use your FTP of $ftpWatts W" else "no FTP set, targets use 200 W"),
            onBack = onBack,
        ) {
            Button(onClick = onVirtual) {
                Icon(Icons.Filled.Terrain, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Virtual routes")
            }
            OutlinedButton(onClick = onVideos) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Video rides")
            }
            onSimulator?.let {
                OutlinedButton(onClick = it) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsBike, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Simulator")
                }
            }
            onRun?.let { Spacer(Modifier.width(10.dp)); RunRideSwitch(true, it, {}) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search rides") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.width(260.dp),
            )
            listOf("All", "Under 40 min", "40 min +").forEach { option ->
                FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
            }
            Spacer(Modifier.weight(1f))
            listOf("Name", "Shortest", "Longest", "Hardest").forEach { option ->
                val on = option == sort
                Text(
                    option,
                    maxLines = 1,
                    softWrap = false,
                    color = if (on) Color(0xFF111111) else Color.White,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) accent else Color(0x1AFFFFFF))
                        .clickable { sort = option }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Any effort", "Easy", "Medium", "Hard").forEach { option ->
                FilterChip(selected = levelFilter == option, onClick = { levelFilter = option }, label = { Text(option) })
            }
        }
        if (shown.isEmpty()) {
            Text(if (query.isBlank()) "No rides match these filters." else "Nothing matches \"$query\".", style = MaterialTheme.typography.bodyLarge)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 340.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(shown, key = { it.name }) { w -> RideCard(w, Modifier.fillMaxWidth()) { onPick(w) } }
            }
        }
    }
}

@Composable
internal fun RideCard(w: RideProgram, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF16181D)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp)).clickable(onClick = onClick),
    ) {
        RideShape(w, Modifier.fillMaxWidth().height(96.dp))
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(w.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
            Text("hardest ${w.hardestPercent} % of FTP", fontSize = 12.sp, color = Color(0xAAFFFFFF))
            Text(w.description, fontSize = 12.sp, color = Color(0x99FFFFFF), maxLines = 3, lineHeight = 15.sp, modifier = Modifier.height(48.dp))
        }
    }
}

/** A workout's shape: one bar per step, as tall as its power and as wide as its time, coloured by zone. */
@Composable
fun RideShape(program: RideProgram, modifier: Modifier) {
    val zoneOf = PowerZones(100) // a share of FTP is the same as watts at an FTP of 100
    Canvas(modifier.background(Color(0xFF0E1014))) {
        val total = program.totalDurationSeconds.toFloat().coerceAtLeast(1f)
        val top = (program.hardestPercent.coerceAtLeast(100) + 10).toFloat()
        var x = 0f
        for (s in program.steps) {
            val w = size.width * s.durationSeconds / total
            val h = size.height * s.powerPercentFtp / top
            val c = POWER_ZONE_COLOURS[zoneOf.zoneOf(s.powerPercentFtp) - 1]
            drawRect(c.copy(alpha = 0.9f), Offset(x, size.height - h), Size(w + 0.6f, h))
            x += w
        }
    }
}
