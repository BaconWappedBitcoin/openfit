package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class SeriesTest {
    private val show = Series.PORTUGAL_WALK_TO_RUN

    private fun entry(name: String, outcome: String = "COMPLETED") =
        HistoryEntry(Instant.parse("2026-12-01T08:00:00Z").toEpochMilli(), name, 1200, 2000.0, null, 0.0, null, null, outcome)

    @Test
    fun `Portugal is 30 numbered workouts, a different place each`() {
        assertEquals(30, show.size)
        assertEquals((1..30).toList(), show.workouts.map { it.number })
        assertEquals(30, show.workouts.map { it.place!!.name }.toSet().size)
        assertTrue(show.workouts.all { it.place!!.country == "Portugal" })
        assertEquals("Walk to run: Portugal · 1. Porto", show.workouts.first().program.name)
        assertEquals("Walk to run: Portugal · 30. Lisbon", show.workouts.last().program.name)
        assertEquals("Lisbon Portugal walking tour 4K", show.workouts.last().place!!.videoQuery)
    }

    @Test
    fun `every built-in series is sensible`() {
        assertTrue(Series.BUILT_IN.size >= 6)
        assertEquals(Series.BUILT_IN.size, Series.BUILT_IN.map { it.id }.toSet().size)
        assertEquals(Series.BUILT_IN.size, Series.BUILT_IN.map { it.name }.toSet().size)
        Series.Kind.entries.forEach { k -> assertTrue(Series.BUILT_IN.any { it.kind == k }, "no $k series") }
        Series.BUILT_IN.forEach { s ->
            assertTrue(s.size in 10..40, s.name)
            assertEquals(s.size, s.workouts.map { it.title }.toSet().size, "${s.name}: titles repeat")
            s.workouts.forEach { w ->
                val minutes = w.program.totalDurationSeconds / 60
                assertTrue(minutes in 15..70, "${w.program.name}: $minutes min")
                assertTrue(w.program.steps.all { it.speedKph in 3.0..12.5 && it.inclinePercent in 0.0..10.0 && it.durationSeconds > 0 }, w.program.name)
                assertEquals(w.number, s.numberOf(w.program.name))
                assertEquals(w.place, Series.placeOf(w.program.name))
            }
        }
    }

    @Test
    fun `every built-in series comes with its videos`() {
        Series.BUILT_IN.forEach { s ->
            val ids = s.workouts.mapNotNull { it.videoId }
            assertEquals(s.size, ids.size, "${s.name}: a workout has no video")
            assertTrue(ids.all { Regex("^[A-Za-z0-9_-]{11}$").matches(it) })
            assertEquals(ids.size, ids.toSet().size, "${s.name}: a video is used twice")
        }
        assertEquals("Zs7Lzv2aawY", show.workouts.first().videoId)
    }

    @Test
    fun `a workout's name leads back to its number and place`() {
        assertNull(show.numberOf("Walk to run: Portugal · 31. Nowhere"))
        assertNull(show.numberOf("Walk to run · Week 1, session 1"))
        assertNull(Series.placeOf("Walk to run · Week 1, session 1"))
    }

    @Test
    fun `done and up next come from History, in any order`() {
        val w = show.workouts
        val history = listOf(
            entry(w[0].program.name),
            entry(w[4].program.name), // done out of order
            entry(w[0].program.name), // done twice counts once
            entry(w[1].program.name, outcome = "STOPPED"), // not finished
            entry("Something else"),
        )
        val done = show.done(history)
        assertEquals(setOf(1, 5), done)
        assertEquals(2, show.upNext(done)!!.number)
        assertNull(show.upNext((1..30).toSet()))
    }

    @Test
    fun `it builds from run-walk to 20 minutes of running`() {
        fun longestRun(n: Int) = show.workouts[n - 1].program.steps.filter { it.speedKph >= 8.0 }.maxOf { it.durationSeconds }
        assertEquals(60, longestRun(1))
        assertEquals(1200, longestRun(30))
        val firsts = (0 until 6).map { longestRun(it * 5 + 1) }
        assertEquals(firsts.sorted(), firsts)
        (0 until 6).forEach { b -> assertTrue(show.workouts[b * 5 + 2].program.steps.all { it.speedKph < 8.0 }) }
        assertEquals("Brisk walk", show.workouts[2].kind)
        assertEquals("Run", show.workouts[29].kind)
    }

    @Test
    fun `search matches names, places and types, accents ignored`() {
        assertTrue(show.matches(""))
        assertTrue(show.matches("portugal"))
        assertTrue(show.matches("obidos")) // a place in it, written without the accent
        assertTrue(show.matches("walk to run beginner"))
        assertFalse(show.matches("japan"))
        assertTrue(Series.RUN_JAPAN.matches("kyoto"))
        assertTrue(Series.SWISS_HIKES.matches("hiking"))
    }

    @Test
    fun `a series reads back as it was written`() {
        val again = SeriesCodec.decode(SeriesCodec.encode(Series.RUN_JAPAN), "copy", Series.Source.MINE)
        assertEquals(Series.RUN_JAPAN.name, again.name)
        assertEquals(Series.RUN_JAPAN.kind, again.kind)
        assertEquals(Series.RUN_JAPAN.level, again.level)
        assertEquals(Series.RUN_JAPAN.country, again.country)
        assertEquals(Series.Source.MINE, again.source)
        assertEquals(Series.RUN_JAPAN.workouts.map { it.program }, again.workouts.map { it.program })
        assertEquals(Series.RUN_JAPAN.workouts.map { it.place }, again.workouts.map { it.place })
    }

    @Test
    fun `a series with fixed videos and odd text is cleaned up`() {
        val text = """
            {"name": "  My\u0007 runs ", "kind": "NOPE", "workouts": [
              {"title": "Lake loop", "videoId": "Zs7Lzv2aawY", "steps": [{"speedKph": 8, "inclinePercent": 1, "durationSeconds": 600}]},
              {"title": "Bad video", "videoId": "not a video", "place": null, "steps": [{"speedKph": 5, "inclinePercent": 0, "durationSeconds": 900}]}
            ]}
        """.trimIndent()
        val s = SeriesCodec.decode(text, "x", Series.Source.COMMUNITY, communityId = "abc123")
        assertEquals("My  runs", s.name)
        assertEquals(Series.Kind.WALKING, s.kind)
        assertEquals("Zs7Lzv2aawY", s.workouts[0].videoId)
        assertNull(s.workouts[1].videoId)
        assertEquals("My  runs · 2. Bad video", s.workouts[1].program.name)
        assertEquals("abc123", s.communityId)
    }

    @Test
    fun `broken series are refused whole`() {
        fun bad(text: String) = assertThrows(WorkoutCodecException::class.java) { SeriesCodec.decode(text, "x", Series.Source.COMMUNITY) }
        bad("[]")
        bad("""{"name": "x", "workouts": []}""")
        bad("""{"workouts": [{"title": "a", "steps": [{"speedKph": 5, "inclinePercent": 0, "durationSeconds": 60}]}]}""")
        bad("""{"name": "x", "workouts": [{"title": "a", "steps": []}]}""")
        bad("""{"name": "x", "workouts": [{"title": "a", "steps": [{"speedKph": -1, "inclinePercent": 0, "durationSeconds": 60}]}]}""")
        val many = (1..61).joinToString(",") { """{"title": "w$it", "steps": [{"speedKph": 5, "inclinePercent": 0, "durationSeconds": 60}]}""" }
        bad("""{"name": "x", "workouts": [$many]}""")
    }
}
