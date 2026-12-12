package com.ofit.app.workout

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ofit.app.browse.WorkoutArt
import com.ofit.app.data.SavedWorkout
import com.ofit.app.library.LibraryApi
import com.ofit.app.library.LibraryException
import com.ofit.app.library.SeriesEntry
import com.ofit.protocol.HistoryEntry
import com.ofit.protocol.Series
import com.ofit.protocol.WorkoutRating
import kotlinx.coroutines.launch

/**
 * The id a series workout runs under, and so the key of the video found for it ("yt:" + id in
 * ofit_videos). "plan:" because the Portugal workouts began as a training plan; kept so videos
 * already found stay with their workout.
 */
fun seriesWorkoutId(workout: Series.Workout) = "plan:" + workout.program.name

private fun videoOf(context: Context, workout: Series.Workout): String? =
    context.getSharedPreferences("ofit_videos", Context.MODE_PRIVATE).getString("yt:" + seriesWorkoutId(workout), null)
        ?: workout.videoId

/** A card in the menu: a series on the tablet, or one in the community library not fetched yet. */
private sealed interface Tile {
    val key: String
    data class Local(val show: Series.Show) : Tile { override val key get() = show.id }
    data class Remote(val entry: SeriesEntry) : Tile { override val key get() = "remote-" + entry.id }
}

/**
 * Series (user request 2026-12-11): a menu of series with a search and filters (type, level,
 * where from); then a dedicated screen listing every video of the one picked, numbered, done or
 * not, any of them a tap away. People can make their own from their saved workouts and share them
 * with the community; community series can be kept on the tablet or reported.
 */
@Composable
fun SeriesScreen(
    history: List<HistoryEntry>,
    saved: List<SavedWorkout>,
    onStart: (Series.Workout) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<Series.Show?>(null) }
    var creating by remember { mutableStateOf(false) }
    var kept by remember { mutableStateOf(SeriesStore.list(context)) }
    fun reload() { kept = SeriesStore.list(context) }

    var community by remember { mutableStateOf<List<SeriesEntry>>(emptyList()) }
    var communityNote by remember { mutableStateOf<String?>("Loading community series…") }
    var reloadCommunity by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadCommunity) {
        val api = LibraryApi.shared
        if (api == null) { communityNote = "Community series need a connection."; return@LaunchedEffect }
        communityNote = "Loading community series…"
        communityNote = try {
            community = api.listSeries()
            if (community.isEmpty()) "No community series yet. Make one with New series and share it." else null
        } catch (e: LibraryException) {
            if (e.message.orEmpty().contains("404")) "The OpenFit server does not have community series yet: it needs an update."
            else "Community series could not be loaded: ${e.message}"
        }
    }

    BackHandler(enabled = open != null || creating) { open = null; creating = false }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val show = open
        when {
            creating -> {
                com.ofit.app.ui.ScreenHeader("New series", "From your saved workouts", onBack = { creating = false })
                SeriesCreator(saved) { made ->
                    SeriesStore.save(context, made)
                    reload()
                    creating = false
                    open = made
                }
            }
            show != null -> {
                com.ofit.app.ui.ScreenHeader("Series", show.name, onBack = { open = null })
                val isKept = kept.any { it.id == show.id }
                SeriesDetail(show, history, onStart) {
                    SeriesActions(show, isKept, scope) { changed ->
                        reload()
                        open = changed
                        reloadCommunity++
                    }
                }
            }
            else -> {
                com.ofit.app.ui.ScreenHeader("Series", "Video workouts to do in any order", onBack = onBack)
                SeriesMenu(
                    builtIn = Series.BUILT_IN,
                    kept = kept,
                    community = community.filter { e -> kept.none { it.communityId == e.id } },
                    communityNote = communityNote,
                    history = history,
                    onOpen = { open = it },
                    onFetch = { entry ->
                        val api = LibraryApi.shared
                        if (api != null) scope.launch {
                            try {
                                open = api.getSeries(entry.id)
                            } catch (e: LibraryException) {
                                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onNew = { creating = true },
                )
            }
        }
    }
}

// ---- The menu ---------------------------------------------------------------------------------

private val KIND_CHOICES: List<Series.Kind?> = listOf(null) + Series.Kind.entries
private val LEVEL_CHOICES: List<Series.Level?> = listOf(null) + Series.Level.entries
private val SOURCE_CHOICES: List<Series.Source?> = listOf(null) + Series.Source.entries

@Composable
private fun SeriesMenu(
    builtIn: List<Series.Show>,
    kept: List<Series.Show>,
    community: List<SeriesEntry>,
    communityNote: String?,
    history: List<HistoryEntry>,
    onOpen: (Series.Show) -> Unit,
    onFetch: (SeriesEntry) -> Unit,
    onNew: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<Series.Kind?>(null) }
    var level by remember { mutableStateOf<Series.Level?>(null) }
    var source by remember { mutableStateOf<Series.Source?>(null) }

    val locals = kept.filter { it.source == Series.Source.MINE } + builtIn + kept.filter { it.source == Series.Source.COMMUNITY }
    val tiles: List<Tile> =
        locals.filter { s -> s.matches(query) && (kind == null || s.kind == kind) && (level == null || s.level == level) && (source == null || s.source == source) }
            .map { Tile.Local(it) } +
            community.filter { e -> e.matches(query) && (kind == null || e.kind == kind) && (level == null || e.level == level) && (source == null || source == Series.Source.COMMUNITY) }
                .map { Tile.Remote(it) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Search series, countries and places") },
            shape = RoundedCornerShape(20.dp),
        )
        SquareAction(Icons.Filled.Add, "New series", filled = true, onClick = onNew)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(KIND_CHOICES) { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k?.label ?: "All types") }) }
        item { Spacer(Modifier.width(14.dp)) }
        items(LEVEL_CHOICES) { l -> FilterChip(selected = level == l, onClick = { level = l }, label = { Text(l?.label ?: "Any level") }) }
        item { Spacer(Modifier.width(14.dp)) }
        items(SOURCE_CHOICES) { s -> FilterChip(selected = source == s, onClick = { source = s }, label = { Text(s?.label ?: "Everywhere") }) }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (tiles.isEmpty()) {
            item(span = { GridItemSpan(3) }) {
                Text("No series match. Try fewer words or another filter.", color = Color(0x99FFFFFF), modifier = Modifier.padding(top = 24.dp))
            }
        }
        items(tiles, key = { it.key }) { tile ->
            when (tile) {
                is Tile.Local -> SeriesCard(tile.show, tile.show.done(history).size) { onOpen(tile.show) }
                is Tile.Remote -> RemoteCard(tile.entry) { onFetch(tile.entry) }
            }
        }
        if (communityNote != null && (source == null || source == Series.Source.COMMUNITY)) {
            item(span = { GridItemSpan(3) }) { Text(communityNote, color = Color(0x99FFFFFF), fontSize = 14.sp) }
        }
    }
}

@Composable
private fun SeriesCard(show: Series.Show, done: Int, onOpen: () -> Unit) {
    val context = LocalContext.current
    val cover = show.workouts.firstOrNull { videoOf(context, it) != null } ?: show.workouts.first()
    SeriesTile(
        videoId = videoOf(context, cover),
        steps = cover.program.steps,
        badge = "${show.size} WORKOUTS",
        corner = if (show.source == Series.Source.BUILT_IN) null else show.source.label.uppercase(),
        status = if (done == 0) "Not started" else if (done == show.size) "All done" else "$done of ${show.size} done",
        title = show.name,
        line = listOfNotNull(show.kind.label, show.level.label, show.country).joinToString(" · "),
        detail = show.detail,
        onClick = onOpen,
    )
}

@Composable
private fun RemoteCard(entry: SeriesEntry, onOpen: () -> Unit) {
    SeriesTile(
        videoId = entry.videoId,
        steps = emptyList(),
        badge = "${entry.workouts} WORKOUTS",
        corner = "COMMUNITY",
        status = "${entry.minutes / 60} h ${entry.minutes % 60} min in all",
        title = entry.name,
        line = listOfNotNull(entry.kind.label, entry.level.label, entry.country).joinToString(" · "),
        detail = entry.detail,
        onClick = onOpen,
    )
}

@Composable
private fun SeriesTile(
    videoId: String?, steps: List<com.ofit.protocol.WorkoutStep>, badge: String, corner: String?, status: String,
    title: String, line: String, detail: String, onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp))) {
            WorkoutArt(videoId, steps, accent, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))
            Pill(badge, accent, Color.Black, Modifier.padding(12.dp))
            if (corner != null) Pill(corner, Color(0xCC000000), Color.White, Modifier.align(Alignment.TopEnd).padding(12.dp))
            Text(status, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(line, color = accent, fontSize = 14.sp)
        Text(detail, color = Color(0xCCFFFFFF), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pill(text: String, background: Color, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(background).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** A square button about 72 dp, its word under the icon (house style: never stretched wide). */
@Composable
private fun SquareAction(icon: ImageVector, label: String, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (filled) accent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val tint = if (filled) Color.Black else if (enabled) Color.White else Color(0x66FFFFFF)
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Text(label, color = tint, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 12.sp)
    }
}

// ---- One series -------------------------------------------------------------------------------

/** Share or delete a series of mine; keep, remove or report a community one. */
@Composable
private fun SeriesActions(
    show: Series.Show,
    isKept: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    onChanged: (Series.Show?) -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (show.source) {
            Series.Source.MINE -> {
                if (show.communityId == null) {
                    SquareAction(Icons.Filled.Share, if (sharing) "Sharing…" else "Share", enabled = !sharing) {
                        val api = LibraryApi.shared ?: return@SquareAction
                        sharing = true
                        scope.launch {
                            try {
                                val id = api.publishSeries(show)
                                val shared = Series.Show(show.id, show.name, show.detail, show.kind, show.level, show.country, show.workouts, show.source, id)
                                SeriesStore.save(context, shared)
                                Toast.makeText(context, "Shared with the community.", Toast.LENGTH_LONG).show()
                                onChanged(shared)
                            } catch (e: LibraryException) {
                                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                            } finally {
                                sharing = false
                            }
                        }
                    }
                } else {
                    SquareAction(Icons.Filled.Check, "Shared", enabled = false) {}
                }
                SquareAction(Icons.Filled.Delete, "Delete") { confirmDelete = true }
            }
            Series.Source.COMMUNITY -> {
                if (isKept) {
                    SquareAction(Icons.Filled.Delete, "Remove") { SeriesStore.remove(context, show); onChanged(null) }
                } else {
                    SquareAction(Icons.Filled.Download, "Keep") {
                        SeriesStore.save(context, show)
                        Toast.makeText(context, "Kept on this tablet.", Toast.LENGTH_SHORT).show()
                        onChanged(show)
                    }
                }
                SquareAction(Icons.Filled.Flag, "Report") { reporting = true }
            }
            Series.Source.BUILT_IN -> Unit
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${show.name}\"?") },
            text = {
                Text(
                    "It is taken off this tablet. Your History keeps the workouts you did." +
                        if (show.communityId != null) " The shared copy stays in the community library." else "",
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; SeriesStore.remove(context, show); onChanged(null) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (reporting) {
        val reasons = listOf(
            "broken" to "Videos don't play", "spam" to "Spam", "adult" to "Adult content",
            "violent" to "Violent", "hateful" to "Hateful", "other" to "Something else",
        )
        AlertDialog(
            onDismissRequest = { reporting = false },
            title = { Text("Report this series") },
            text = {
                Column {
                    reasons.forEach { (code, label) ->
                        Text(
                            label,
                            fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                reporting = false
                                val api = LibraryApi.shared
                                val id = show.communityId
                                if (api != null && id != null) scope.launch {
                                    try {
                                        val hidden = api.reportSeries(id, code)
                                        Toast.makeText(context, if (hidden) "Thanks. It is now hidden." else "Thanks for the report.", Toast.LENGTH_LONG).show()
                                    } catch (e: LibraryException) {
                                        Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }.padding(vertical = 14.dp, horizontal = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reporting = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SeriesDetail(
    show: Series.Show,
    history: List<HistoryEntry>,
    onStart: (Series.Workout) -> Unit,
    actions: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val done = remember(show, history) { show.done(history) }
    val next = show.upNext(done)
    // Read once per visit: a video found for a workout shows as its picture from then on.
    val videos = remember(show, history) { show.workouts.associate { it.number to videoOf(context, it) } }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.width(560.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val hero = next ?: show.workouts.last()
            WorkoutArt(videos[hero.number], hero.program.steps, accent,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)), hiRes = true)
            Text(show.name, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(show.kind.label, show.level.label, show.country, show.source.takeIf { it != Series.Source.BUILT_IN }?.label).joinToString(" · "),
                color = accent,
            )
            if (show.detail.isNotBlank()) Text(show.detail, color = Color(0xCCFFFFFF))
            Text("${show.size} workouts · about ${show.totalMinutes / 60} h ${show.totalMinutes % 60} min in all", color = Color(0x99FFFFFF))
            Text(
                if (done.size == show.size) "All ${show.size} done. Well done!" else "${done.size} of ${show.size} done",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
            )
            LinearProgressIndicator(
                progress = { done.size.toFloat() / show.size },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                // A plain grey track, so an empty bar does not read as a full one.
                trackColor = Color(0x33FFFFFF),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            if (next != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)).background(accent).clickable { onStart(next) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Start ${next.number}. ${next.title}", tint = Color.Black, modifier = Modifier.size(40.dp))
                    }
                    Column {
                        Text(if (done.isEmpty()) "START WITH" else "UP NEXT", fontSize = 12.sp, color = Color(0x99FFFFFF), fontWeight = FontWeight.Bold)
                        Text("${next.number}. ${next.title}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${next.kind} · ${next.program.totalDurationSeconds / 60} min", color = Color(0xCCFFFFFF))
                    }
                }
            }
            Text("Or tap any workout in the list: they can be done in any order.", color = Color(0x99FFFFFF), fontSize = 14.sp)
            actions()
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(show.workouts, key = { it.number }) { w ->
                EpisodeCard(w, videos[w.number], finished = w.number in done, isNext = w == next) { onStart(w) }
            }
        }
    }
}

@Composable
private fun EpisodeCard(workout: Series.Workout, videoId: String?, finished: Boolean, isNext: Boolean, onStart: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onStart),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .then(if (isNext) Modifier.border(3.dp, accent, RoundedCornerShape(16.dp)) else Modifier),
        ) {
            WorkoutArt(videoId, workout.program.steps, accent, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
            Box(
                Modifier.padding(10.dp).size(40.dp).clip(CircleShape).background(if (finished) accent else Color(0xCC000000)),
                contentAlignment = Alignment.Center,
            ) {
                if (finished) Icon(Icons.Filled.Check, contentDescription = "Done", tint = Color.Black, modifier = Modifier.size(24.dp))
                else Text("${workout.number}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Text(
                "${workout.program.totalDurationSeconds / 60} min",
                color = Color.White, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
            )
            if (isNext) Pill("UP NEXT", accent, Color.Black, Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        Text("${workout.number}. ${workout.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (workout.note.isNotBlank()) Text(workout.note, color = Color(0xCCFFFFFF), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(workout.kind + if (finished) " · done" else "", color = if (finished) accent else Color(0x99FFFFFF), fontSize = 13.sp)
        Spacer(Modifier.height(2.dp))
    }
}

// ---- Making a series --------------------------------------------------------------------------

/** Make a series from saved workouts: a name, a type and level, and the workouts in order. */
@Composable
private fun SeriesCreator(saved: List<SavedWorkout>, onSave: (Series.Show) -> Unit) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var name by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Series.Kind.WALKING) }
    var level by remember { mutableStateOf(Series.Level.BEGINNER) }
    val picked = remember { mutableStateListOf<String>() }
    val prefs = remember { context.getSharedPreferences("ofit_videos", Context.MODE_PRIVATE) }
    val byId = saved.associateBy { it.id }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.width(560.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(detail, { detail = it.take(500) }, label = { Text("What it is (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(country, { country = it.take(60) }, label = { Text("Country (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Type", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Series.Kind.entries) { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) }) }
            }
            Text("Level", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Series.Level.entries) { l -> FilterChip(selected = level == l, onClick = { level = l }, label = { Text(l.label) }) }
            }
            Text(
                if (picked.isEmpty()) "Tap workouts on the right to add them, in order."
                else "${picked.size} workouts. Tap one again to take it out.",
                color = Color(0xCCFFFFFF),
            )
            val ready = name.isNotBlank() && picked.isNotEmpty() && picked.size <= com.ofit.protocol.SeriesCodec.MAX_WORKOUTS
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SquareAction(Icons.Filled.Check, "Save", filled = ready, enabled = ready) {
                    val items = picked.mapNotNull { byId[it] }.map { w ->
                        val rating = WorkoutRating.of(w.program)
                        Series.Item(
                            title = w.program.name.take(60),
                            note = rating.label.replaceFirstChar { it.uppercase() },
                            kind = rating.kind.label,
                            steps = w.program.steps,
                            videoId = prefs.getString("yt:" + w.id, null),
                        )
                    }
                    onSave(Series.build(SeriesStore.newId(), name.trim(), detail.trim(), kind, level, country.trim().ifEmpty { null }, items, Series.Source.MINE))
                }
                Text("Saved on this tablet. You can share it from its page.", color = Color(0x99FFFFFF), fontSize = 14.sp)
            }
        }

        if (saved.isEmpty()) {
            Text("No saved workouts yet. Save some under Workouts, then make a series of them.", color = Color(0x99FFFFFF))
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(saved, key = { it.id }) { w ->
                    val order = picked.indexOf(w.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (order >= 0) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable { if (order >= 0) picked.remove(w.id) else picked.add(w.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(Modifier.width(160.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
                            WorkoutArt(prefs.getString("yt:" + w.id, null), w.program.steps, accent, Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f)) {
                            Text(w.program.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${w.program.totalDurationSeconds / 60} min · ${WorkoutRating.of(w.program).label}", color = Color(0xCCFFFFFF), fontSize = 14.sp)
                        }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(if (order >= 0) accent else Color(0x33FFFFFF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (order >= 0) Text("${order + 1}", color = Color.Black, fontWeight = FontWeight.Bold)
                            else Icon(Icons.Filled.Add, contentDescription = "Add", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
