package com.ofit.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.protocol.RideProgram
import com.ofit.protocol.RideTrailProgram
import com.ofit.protocol.RideVideo
import com.ofit.protocol.RideVideoProgram
import com.ofit.protocol.RideVideos
import com.ofit.protocol.WorkoutStep

/**
 * Video rides (user request 2026-11-26): the cyclist's YouTube workouts. Pick a virtual cycling video (or
 * paste a link), how long and how hard, and ride it with the video behind and your power targets over it.
 */
@Composable
fun RideVideosScreen(ftpWatts: Int?, onGo: (String, RideProgram) -> Unit, onBack: () -> Unit) {
    var pickedId by rememberSaveable { mutableStateOf(RideVideos.ALL.first().id) }
    var custom by rememberSaveable { mutableStateOf<String?>(null) } // a pasted video's id
    var minutes by rememberSaveable { mutableStateOf(45) }
    var effortName by rememberSaveable { mutableStateOf(RideTrailProgram.Effort.STEADY.name) }
    var pasting by remember { mutableStateOf(false) }
    val effort = RideTrailProgram.Effort.valueOf(effortName)
    val ftp = ftpWatts ?: 200
    val video: RideVideo = if (custom != null) RideVideo(custom!!, "Your video", "YouTube", "The video you pasted.")
    else RideVideos.ALL.firstOrNull { it.id == pickedId } ?: RideVideos.ALL.first()
    val program = remember(video.id, minutes, effortName) { RideVideoProgram.program(video.title, minutes, effort) }
    val dummy = remember { listOf(WorkoutStep(8.0, 0.0, 60)) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.ofit.app.ui.ScreenHeader("Video rides", "A real virtual ride from YouTube behind your power targets", onBack = onBack)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1.6f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RideVideos.ALL.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { v ->
                            val on = custom == null && v.id == pickedId
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF16181D))
                                    .border(if (on) 3.dp else 1.dp, if (on) Color.White else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                                    .clickable { custom = null; pickedId = v.id },
                            ) {
                                com.ofit.app.browse.WorkoutArt(v.id, dummy, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(96.dp))
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(v.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, lineHeight = 17.sp, modifier = Modifier.height(36.dp))
                                    Text(v.place, fontSize = 12.sp, color = Color(0xAAFFFFFF), maxLines = 1)
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (custom != null) Color(0xFF3A2E5A) else Color(0xFF1E1E26))
                        .border(if (custom != null) 3.dp else 1.dp, if (custom != null) Color.White else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                        .clickable { pasting = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (custom != null) "Your video: ${custom}  (tap to change)" else "Paste a YouTube link: use any virtual ride", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Group("HOW LONG") { listOf(30, 45, 60).forEach { m -> Square("$m", "min", m == minutes, 72.dp) { minutes = m } } }
                Group("HOW HARD") {
                    RideTrailProgram.Effort.entries.forEach { e ->
                        Square(e.label, "${(ftp * e.percentFtp / 100.0).toInt()} W", e == effort, 72.dp) { effortName = e.name }
                    }
                }
                Text("The video's clock runs with your ride. If the video is shorter than the ride, it ends first.", fontSize = 12.sp, color = Color(0x99FFFFFF))
            }
        }
        Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF1A1A1A))) {
            RideShape(program, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color(0xF00D0D0D), 0.6f to Color(0x990D0D0D), 1f to Color(0x000D0D0D))))
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(program.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    Text(video.blurb, color = Color(0xDDFFFFFF), fontSize = 14.sp, maxLines = 1)
                    Text("Up to ${program.hardestPercent} % of your FTP ($ftp W) · warm-up and cool-down", color = Color(0xAAFFFFFF), fontSize = 13.sp, maxLines = 1)
                }
                Box(
                    Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFFF5F7F8)).clickable { onGo(video.id, program) },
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

    if (pasting) {
        var link by remember { mutableStateOf("") }
        var bad by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pasting = false },
            title = { Text("YouTube link") },
            text = { OutlinedTextField(value = link, onValueChange = { link = it; bad = false }, label = { Text("Link to a virtual ride") }, isError = bad, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val id = parseYouTubeId(link)
                    if (id == null) bad = true else { custom = id; pasting = false }
                }) { Text("Use link") }
            },
            dismissButton = { TextButton(onClick = { pasting = false }) { Text("Cancel") } },
        )
    }
}
