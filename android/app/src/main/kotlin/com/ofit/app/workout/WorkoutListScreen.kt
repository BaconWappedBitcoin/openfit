package com.ofit.app.workout

import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import com.ofit.app.ui.MenuButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ofit.app.data.SavedWorkout

/**
 * The list of saved workout programs.
 *
 * A program is a list of speed and incline steps. It is stored on the device, so it is available
 * with no network and no account.
 */
@Composable
fun WorkoutListScreen(
    workouts: List<SavedWorkout>,
    /** Start a new workout from a template (see WorkoutTemplates), in the editor. */
    onNew: (com.ofit.protocol.WorkoutTemplates.Template) -> Unit,
    onEdit: (SavedWorkout) -> Unit,
    onDelete: (SavedWorkout) -> Unit,
    onRun: (SavedWorkout) -> Unit,
    /** The ride workouts, shown with the runs and filterable by sport (user 2026-11-26). */
    rides: List<com.ofit.protocol.RideProgram> = emptyList(),
    onPickRide: (com.ofit.protocol.RideProgram) -> Unit = {},
    onVirtualRoutes: (() -> Unit)? = null,
    onVideoRides: (() -> Unit)? = null,
    onSimulator: (() -> Unit)? = null,
    onFindVideo: () -> Unit,
    onLibrary: () -> Unit,
    onShare: (SavedWorkout) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    youtubeIdFor: (String) -> String? = { null },
    onDuplicate: (SavedWorkout) -> Unit = {},
) {
    var sport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(lastSport) }
    var ridesMenu by remember { mutableStateOf(false) }
    var confirmShare by remember { mutableStateOf<SavedWorkout?>(null) }
    var choosingTemplate by remember { mutableStateOf(false) }
    // P6: a GPX route file becomes an incline workout, opened in the editor to set the pace.
    val gpxContext = androidx.compose.ui.platform.LocalContext.current
    var pendingRoute by remember { mutableStateOf<com.ofit.protocol.GpxRoute.Route?>(null) }
    fun openRoute(route: com.ofit.protocol.GpxRoute.Route) {
        // Its real shape for the 3D trail map, kept under the workout's name (WorldRoute).
        WorldRoute.save(gpxContext, route.name, com.ofit.protocol.GpxRoute.outline(route))
        onNew(com.ofit.protocol.WorkoutTemplates.Template(route.name, "From a GPX route", com.ofit.protocol.GpxRoute.steps(route, speedKph = 5.0)))
    }
    pendingRoute?.let { route ->
        AlertDialog(
            onDismissRequest = { pendingRoute = null },
            title = { Text("One way, or there and back?") },
            text = {
                Text(
                    "This route ends %.1f km from where it starts. There and back walks it out, turns round and comes home: the hills you climbed on the way out are the ones you come down.".format(
                        java.util.Locale.ROOT, com.ofit.protocol.GpxRoute.endGapMeters(route) / 1000,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingRoute = null; openRoute(com.ofit.protocol.GpxRoute.outAndBack(route)) }) { Text("There and back") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRoute = null; openRoute(route) }) { Text("One way") }
            },
        )
    }
    val pickGpx = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = gpxContext.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported route"
            val route = com.ofit.protocol.GpxRoute.parse(text, fallbackName = fileName)
            com.ofit.protocol.GpxRoute.steps(route, speedKph = 5.0) // fails early on a route too short
            route
        }.onSuccess { route ->
            // A one-way route can be walked out and back (an idea from the STRIDE project).
            if (com.ofit.protocol.GpxRoute.isOneWay(route)) pendingRoute = route else openRoute(route)
        }.onFailure { e ->
            android.widget.Toast.makeText(
                gpxContext,
                (e as? com.ofit.protocol.GpxRoute.GpxException)?.message ?: "Could not read that file as GPX.",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }
    if (choosingTemplate) {
        AlertDialog(
            onDismissRequest = { choosingTemplate = false },
            title = { Text("New workout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Start from one of these, then change anything in the editor.", color = Muted)
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            choosingTemplate = false
                            pickGpx.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "application/octet-stream", "*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("From a GPX route file", fontWeight = FontWeight.Bold)
                            Text("A walk or run you recorded or downloaded: its hills become the incline, at a pace you set.", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                    com.ofit.protocol.WorkoutTemplates.all.forEach { template ->
                        Card(
                            Modifier.fillMaxWidth().clickable { choosingTemplate = false; onNew(template) },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                com.ofit.app.browse.WorkoutArt(
                                    null,
                                    template.steps,
                                    MaterialTheme.colorScheme.primary,
                                    Modifier.width(120.dp).height(56.dp).clip(RoundedCornerShape(8.dp)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(template.name, fontWeight = FontWeight.Bold)
                                    Text(template.description, style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosingTemplate = false }) { Text("Cancel") } },
        )
    }
    var confirmDelete by remember { mutableStateOf<SavedWorkout?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("Recent") }
    // Filters, like Community's: with a video, under 20 minutes, 40 minutes or more.
    var filter by remember { mutableStateOf("All") }
    val listContext = androidx.compose.ui.platform.LocalContext.current
    val favourites by Favourites.ids(listContext).collectAsState()
    var levelFilter by remember { mutableStateOf(LEVEL_FILTERS[0]) }
    var kindFilter by remember { mutableStateOf(KIND_FILTERS[0]) }
    val units = com.ofit.app.settings.LocalUnits.current
    val accent = MaterialTheme.colorScheme.primary

    confirmShare?.let { saved ->
        AlertDialog(
            onDismissRequest = { confirmShare = null },
            title = { Text("Share this workout?") },
            text = {
                Text(
                    "\"${saved.program.name}\" will be visible to everyone using the app, and anyone " +
                        "can save a copy. Only the steps and the YouTube link are shared, not your " +
                        "name or anything else about you. It cannot be taken back from here.",
                )
            },
            confirmButton = { Button(onClick = { confirmShare = null; onShare(saved) }) { Text("Share") } },
            dismissButton = { TextButton(onClick = { confirmShare = null }) { Text("Cancel") } },
        )
    }
    if (ridesMenu) {
        AlertDialog(
            onDismissRequest = { ridesMenu = false },
            title = { Text("Routes and rides") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOfNotNull(
                        onVirtualRoutes?.let { Triple("Virtual routes", "3D landscapes to run or ride through", it) },
                        onVideoRides?.let { Triple("Video rides", "Ride along with a cycling video, power targets over it", it) },
                        onSimulator?.let { Triple("Bike simulator", "A made-up bike to try the screens", it) },
                    ).forEach { (t, d, go) ->
                        Card(Modifier.fillMaxWidth().clickable { ridesMenu = false; go() }, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(12.dp)) { Text(t, fontWeight = FontWeight.Bold); Text(d, style = MaterialTheme.typography.bodySmall, color = Muted) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { ridesMenu = false }) { Text("Close") } },
        )
    }
    confirmDelete?.let { saved ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${saved.program.name}\"?") },
            text = { Text("It is removed from this tablet. Your history of runs is kept.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDelete(saved) }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep") } },
        )
    }

    val shownRuns = if (sport == "Ride") emptyList() else workouts
        .filter { query.isBlank() || it.program.name.contains(query.trim(), ignoreCase = true) }
        .filter {
            when (filter) {
                "With video" -> youtubeIdFor(it.id) != null
                "Favourites" -> it.id in favourites
                "Under 20 min" -> it.program.totalDurationSeconds < 20 * 60
                "40 min +" -> it.program.totalDurationSeconds >= 40 * 60
                else -> true
            }
        }
        .filter { com.ofit.protocol.WorkoutRating.of(it.program).matches(levelFilter, kindFilter) }
    val shownRides = if (sport == "Run" || filter == "With video" || filter == "Favourites" || kindFilter != KIND_FILTERS[0]) emptyList() else rides
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        .filter {
            when (filter) {
                "Under 20 min" -> it.totalDurationSeconds < 20 * 60
                "40 min +" -> it.totalDurationSeconds >= 40 * 60
                else -> true
            }
        }
        .filter { levelFilter == LEVEL_FILTERS[0] || levelFilter == rideLevel(it) }
    val shown: List<Any> = (shownRuns + shownRides).let { list ->
        fun nameOf(x: Any) = (if (x is SavedWorkout) x.program.name else (x as com.ofit.protocol.RideProgram).name).lowercase()
        fun secs(x: Any) = if (x is SavedWorkout) x.program.totalDurationSeconds else (x as com.ofit.protocol.RideProgram).totalDurationSeconds
        when (sort) {
            "Name" -> list.sortedBy { nameOf(it) }
            "Shortest" -> list.sortedBy { secs(it) }
            "Longest" -> list.sortedByDescending { secs(it) }
            else -> list.sortedByDescending { (it as? SavedWorkout)?.updatedAtMillis ?: Long.MIN_VALUE }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header: title, count and the main actions, kept compact.
        com.ofit.app.ui.ScreenHeader(
            "Workouts",
            "${workouts.size} runs · ${rides.size} rides",
            onBack = onBack,
        ) {
            Button(onClick = { choosingTemplate = true }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("New")
            }
            OutlinedButton(onClick = onFindVideo) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("From a video")
            }
            OutlinedButton(onClick = onLibrary) {
                Icon(Icons.Filled.Public, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Community")
            }
            if (onVirtualRoutes != null) OutlinedButton(onClick = { ridesMenu = true }) {
                Icon(Icons.Filled.Terrain, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Routes")
            }
        }

        // Search and sort.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search your workouts") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.width(260.dp),
            )
            listOf("All", "Favourites", "With video", "Under 20 min", "40 min +").forEach { option ->
                androidx.compose.material3.FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
            }
            Spacer(Modifier.weight(1f))
            listOf("Recent", "Name", "Shortest", "Longest").forEach { option ->
                val on = option == sort
                Text(
                    option,
                    maxLines = 1,
                    softWrap = false,
                    color = if (on) Ink else Color.White,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) accent else Color(0x1AFFFFFF))
                        .clickable { sort = option }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        // Sport, effort and type.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("All", "Run", "Ride").forEach { option ->
                androidx.compose.material3.FilterChip(selected = sport == option, onClick = { sport = option; lastSport = option }, label = { Text(option) })
            }
            Spacer(Modifier.width(14.dp))
            LEVEL_FILTERS.forEach { option ->
                androidx.compose.material3.FilterChip(selected = levelFilter == option, onClick = { levelFilter = option }, label = { Text(option) })
            }
            Spacer(Modifier.width(14.dp))
            KIND_FILTERS.forEach { option ->
                androidx.compose.material3.FilterChip(selected = kindFilter == option, onClick = { kindFilter = option }, label = { Text(option) })
            }
        }

        if (workouts.isEmpty() && sport == "Run") {
            Column(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("No workouts yet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Build one on the timeline, make one from a video, or save one from the community.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { choosingTemplate = true }) { Text("New workout") }
                    OutlinedButton(onClick = onFindVideo) { Text("From a video") }
                }
            }
            return@Column
        }
        if (shown.isEmpty()) {
            Text(if (query.isBlank()) "No workouts match these filters." else "Nothing matches \"$query\".", style = MaterialTheme.typography.bodyLarge)
            return@Column
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 340.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            gridItems(shown, key = { if (it is SavedWorkout) it.id else "ride:" + (it as com.ofit.protocol.RideProgram).name }) { item ->
                if (item is com.ofit.protocol.RideProgram) { RideCard(item, Modifier.fillMaxWidth()) { onPickRide(item) }; return@gridItems }
                val saved = item as SavedWorkout
                WorkoutCard(
                    saved = saved,
                    videoId = youtubeIdFor(saved.id),
                    speedText = { units.speedText(it) },
                    onRun = { onRun(saved) },
                    onEdit = { onEdit(saved) },
                    onShare = { confirmShare = saved },
                    onDelete = { confirmDelete = saved },
                    onDuplicate = { onDuplicate(saved) },
                    favourite = saved.id in favourites,
                    onFavourite = { Favourites.toggle(listContext, saved.id) },
                )
            }
        }
    }
}

private var lastSport = "All"

/** A ride's effort as the same Easy / Medium / Hard words the runs use. */
private fun rideLevel(r: com.ofit.protocol.RideProgram): String = LEVEL_FILTERS.getOrElse(when { r.hardestPercent < 80 -> 1; r.hardestPercent < 100 -> 2; else -> 3 }) { LEVEL_FILTERS[0] }

private val Danger = Color(0xFFF87171)
private val Muted = Color(0x99FFFFFF)
private val Ink = Color(0xFF111111)

@Composable
private fun WorkoutCard(
    saved: SavedWorkout,
    videoId: String?,
    speedText: (Double) -> String,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit = {},
    favourite: Boolean = false,
    onFavourite: () -> Unit = {},
) {
    val p = saved.program
    val accent = MaterialTheme.colorScheme.primary
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onRun), shape = RoundedCornerShape(18.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            com.ofit.app.browse.WorkoutArt(videoId, p.steps, accent, Modifier.fillMaxSize())
            Badge(formatClock(p.totalDurationSeconds), Modifier.align(Alignment.BottomEnd))
            RatingBadges(com.ofit.protocol.WorkoutRating.of(p), Modifier.align(Alignment.BottomStart).padding(10.dp))
            if (videoId != null) {
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Video", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val maxSpeed = p.steps.maxOfOrNull { it.speedKph } ?: 0.0
            val maxIncline = p.steps.maxOfOrNull { it.inclinePercent } ?: 0.0
            Text(
                "${p.steps.size} step${if (p.steps.size == 1) "" else "s"} · up to ${speedText(maxSpeed)} · ${"%.0f".format(maxIncline)} %",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xB3FFFFFF),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRun,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Start", maxLines = 1, softWrap = false)
                }
                CardIcon(
                    if (favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    if (favourite) "Remove ${p.name} from favourites" else "Add ${p.name} to favourites",
                    tint = if (favourite) Color(0xFFFF6B8A) else null,
                    onClick = onFavourite,
                )
                CardIcon(Icons.Filled.Edit, "Edit ${p.name}", onClick = onEdit)
                CardIcon(Icons.Filled.ContentCopy, "Duplicate ${p.name}", onClick = onDuplicate)
                CardIcon(Icons.Filled.Share, "Share ${p.name} with the community", onClick = onShare)
                CardIcon(Icons.Filled.Delete, "Delete ${p.name}", danger = true, onClick = onDelete)
            }
        }
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier) {
    Text(
        text,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .padding(10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xCC000000))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** A square icon button for a workout card. */
@Composable
private fun CardIcon(icon: ImageVector, description: String, danger: Boolean = false, tint: Color? = null, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x1AFFFFFF))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint ?: if (danger) Danger else Color.White)
    }
}

/**
 * The bar at the top of a screen, with a way back.
 */
@Composable
fun HeaderBar(title: String, onBack: () -> Unit, subtitle: String? = null) {
    com.ofit.app.ui.ScreenHeader(title, subtitle, onBack = onBack)
}

/** A duration as minutes and seconds. */
internal fun formatClock(seconds: Int): String {
    val minutes = seconds / 60
    val rest = seconds % 60
    return "%d:%02d".format(minutes, rest)
}
