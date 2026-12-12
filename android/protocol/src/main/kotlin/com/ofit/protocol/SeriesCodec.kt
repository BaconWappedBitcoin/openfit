package com.ofit.protocol

import java.util.Locale

/**
 * Reads and writes a [Series.Show] as JSON: how a series is kept on the tablet and shared with the
 * community library (user request 2026-12-11). The shape:
 * ```
 * {
 *   "name": "Walk to run: Portugal", "detail": "...", "kind": "WALK_TO_RUN", "level": "BEGINNER",
 *   "country": "Portugal",
 *   "workouts": [
 *     { "title": "Porto", "note": "...", "kind": "Run-walk", "videoId": "Zs7Lzv2aawY",
 *       "place": { "name": "Porto", "country": "Portugal", "note": "...", "alsoKnownAs": [], "style": "walking tour" },
 *       "steps": [ { "speedKph": 4.5, "inclinePercent": 0.0, "durationSeconds": 300 } ] }
 *   ]
 * }
 * ```
 * Workouts are numbered and named on reading ([Series.build]), so a file cannot misname them.
 * Anything malformed is refused whole; nothing here asks a machine for anything, and every
 * workout is fitted to the treadmill's own limits before it runs.
 */
object SeriesCodec {
    const val MAX_WORKOUTS = 60
    private const val MAX_STEPS = 300

    fun encode(show: Series.Show): String {
        val t = StringBuilder()
        t.append("{\n")
        t.append("  \"name\": ").append(Json.quote(show.name)).append(",\n")
        t.append("  \"detail\": ").append(Json.quote(show.detail)).append(",\n")
        t.append("  \"kind\": ").append(Json.quote(show.kind.name)).append(",\n")
        t.append("  \"level\": ").append(Json.quote(show.level.name)).append(",\n")
        t.append("  \"country\": ").append(show.country?.let(Json::quote) ?: "null").append(",\n")
        t.append("  \"workouts\": [\n")
        show.workouts.forEachIndexed { i, w ->
            t.append("    {")
            t.append("\"title\": ").append(Json.quote(w.title))
            t.append(", \"note\": ").append(Json.quote(w.note))
            t.append(", \"kind\": ").append(Json.quote(w.kind))
            t.append(", \"videoId\": ").append(w.videoId?.let(Json::quote) ?: "null")
            t.append(", \"place\": ")
            val p = w.place
            if (p == null) t.append("null") else {
                t.append("{\"name\": ").append(Json.quote(p.name))
                t.append(", \"country\": ").append(Json.quote(p.country))
                t.append(", \"note\": ").append(Json.quote(p.note))
                t.append(", \"alsoKnownAs\": [").append(p.alsoKnownAs.joinToString(", ") { Json.quote(it) }).append("]")
                t.append(", \"style\": ").append(Json.quote(p.style)).append("}")
            }
            t.append(", \"steps\": [")
            t.append(w.program.steps.joinToString(", ") {
                "{\"speedKph\": ${number(it.speedKph)}, \"inclinePercent\": ${number(it.inclinePercent)}, \"durationSeconds\": ${it.durationSeconds}}"
            })
            t.append("]}")
            if (i != show.workouts.lastIndex) t.append(",")
            t.append("\n")
        }
        t.append("  ]\n}\n")
        return t.toString()
    }

    /** Read a series. Throws [WorkoutCodecException] when the text is not one. */
    fun decode(
        text: String,
        id: String,
        source: Series.Source,
        communityId: String? = null,
    ): Series.Show {
        val root = try {
            Json.parse(text)
        } catch (e: WorkoutCodecException) {
            throw e
        } catch (e: Exception) {
            throw WorkoutCodecException("The series is not readable: ${e.message}")
        } as? Map<*, *> ?: throw WorkoutCodecException("A series must be an object")
        val name = root.text("name", 80) ?: throw WorkoutCodecException("A series needs a name")
        val kind = Series.Kind.entries.firstOrNull { it.name == root["kind"] } ?: Series.Kind.WALKING
        val level = Series.Level.entries.firstOrNull { it.name == root["level"] } ?: Series.Level.BEGINNER
        val list = root["workouts"] as? List<*> ?: throw WorkoutCodecException("A series needs workouts")
        if (list.isEmpty()) throw WorkoutCodecException("A series needs at least one workout")
        if (list.size > MAX_WORKOUTS) throw WorkoutCodecException("A series can have at most $MAX_WORKOUTS workouts")
        val items = list.mapIndexed { i, raw ->
            val w = raw as? Map<*, *> ?: throw WorkoutCodecException("Workout ${i + 1} is not an object")
            val title = w.text("title", 60) ?: throw WorkoutCodecException("Workout ${i + 1} needs a title")
            val steps = (w["steps"] as? List<*>)?.mapIndexed { j, s ->
                val m = s as? Map<*, *> ?: throw WorkoutCodecException("Workout ${i + 1}, step ${j + 1} is not an object")
                val speed = (m["speedKph"] as? Number)?.toDouble()
                val incline = (m["inclinePercent"] as? Number)?.toDouble()
                val seconds = (m["durationSeconds"] as? Number)?.toDouble()
                if (speed == null || incline == null || seconds == null || !speed.isFinite() || !incline.isFinite() ||
                    !seconds.isFinite() || speed < 0 || seconds < 1 || seconds > 3600
                ) throw WorkoutCodecException("Workout ${i + 1}, step ${j + 1} is not a valid step")
                WorkoutStep(speed, incline, Math.round(seconds).toInt())
            } ?: throw WorkoutCodecException("Workout ${i + 1} needs steps")
            if (steps.isEmpty() || steps.size > MAX_STEPS) throw WorkoutCodecException("Workout ${i + 1} needs 1 to $MAX_STEPS steps")
            val videoId = (w["videoId"] as? String)?.takeIf { VIDEO_ID.matches(it) }
            val place = (w["place"] as? Map<*, *>)?.let { p ->
                val pn = p.text("name", 60) ?: return@let null
                Series.Place(
                    name = pn,
                    country = p.text("country", 60) ?: "",
                    note = p.text("note", 120) ?: "",
                    alsoKnownAs = (p["alsoKnownAs"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.take(60)?.ifEmpty { null } }?.take(5) ?: emptyList(),
                    style = p.text("style", 30) ?: "walking tour",
                )
            }
            Series.Item(title, w.text("note", 120) ?: "", w.text("kind", 30) ?: "Workout", steps, place, videoId)
        }
        return Series.build(id, name, root.text("detail", 500) ?: "", kind, level, root.text("country", 60), items, source, communityId)
    }

    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

    /** A text field with control characters taken out, trimmed and cut to [max]; null when missing or blank. */
    private fun Map<*, *>.text(key: String, max: Int): String? =
        (this[key] as? String)?.replace(Regex("[\\u0000-\\u001f\\u007f]"), " ")?.trim()?.take(max)?.ifEmpty { null }

    private fun number(value: Double): String {
        val text = value.toString()
        return if (text.contains('E') || text.contains('e')) String.format(Locale.US, "%f", value) else text
    }
}
