package com.ofit.protocol

import java.text.Normalizer

/**
 * Picks the walking video for a tour session's place from search results (user request
 * 2026-12-11). A search for a small town often returns videos of somewhere else, or drives and
 * drone flights, so a video only counts if its title names the place, and it is not a drive,
 * flight or ride. Among those, a walk that lasts the whole session wins.
 */
object TourVideos {
    data class Hit(val id: String, val title: String, val durationSeconds: Int)

    /** Titles that are not a walk at street level. */
    private val NOT_A_WALK = Regex(
        "\\b(drive|driving|aerial|drone|airport|bus|train|cable car|timelapse|time lapse|hyperlapse|flight|cruise|boat tour|tuk ?tuk|real estate)\\b",
    )
    private val WALK = Regex("\\b(walk|walking|stroll|on foot|virtual run|running|run|treadmill|hike|hiking|trail)\\b")

    /** Shortest video worth using: a short clip would loop or end long before the session. */
    const val MIN_SECONDS = 8 * 60

    /** Lower case, accents taken off ("Óbidos" matches "Obidos"). */
    fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    /** The best hit for [place], or null when none is really of it. */
    fun choose(hits: List<Hit>, place: Series.Place, neededSeconds: Int): Hit? {
        val names = (listOf(place.name) + place.alsoKnownAs).map(::plain)
        val usable = hits.filter { h ->
            val t = plain(h.title)
            names.any { t.contains(it) } && !NOT_A_WALK.containsMatchIn(t) && h.durationSeconds >= MIN_SECONDS
        }
        if (usable.isEmpty()) return null
        // A walk that covers the session first, then any walk, then the longest of the rest;
        // within each, the search's own order (its best match first).
        return usable.firstOrNull { WALK.containsMatchIn(plain(it.title)) && it.durationSeconds >= neededSeconds }
            ?: usable.firstOrNull { WALK.containsMatchIn(plain(it.title)) }
            ?: usable.firstOrNull { it.durationSeconds >= neededSeconds }
            ?: usable.maxBy { it.durationSeconds }
    }
}
