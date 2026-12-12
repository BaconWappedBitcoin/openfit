package com.ofit.protocol

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TourVideosTest {
    private val porto = Series.Place("Porto", "Portugal", "")
    private fun hit(id: String, title: String, minutes: Int) = TourVideos.Hit(id, title, minutes * 60)

    @Test
    fun `picks a walk of the place that covers the session`() {
        val hits = listOf(
            hit("a", "Porto Airport Walking Tour | 4K", 60),
            hit("b", "PORTO: IF NOSTALGIA WERE A PLACE", 35),
            hit("c", "Porto Walking Tour 4K", 12),
            hit("d", "PORTO Walking Tour - classic Porto", 52),
        )
        assertEquals("d", TourVideos.choose(hits, porto, 30 * 60)!!.id)
    }

    @Test
    fun `another city's video is never picked`() {
        val batalha = Series.Place("Batalha", "Portugal", "")
        val hits = listOf(hit("p", "PORTO Walking Tour", 52), hit("l", "Lisbon walk 4K", 40))
        assertNull(TourVideos.choose(hits, batalha, 25 * 60))
    }

    @Test
    fun `accents do not matter and drives and drone flights are skipped`() {
        val obidos = Series.Place("Óbidos", "Portugal", "")
        val hits = listOf(
            hit("drive", "Scenic drive to Obidos 4K", 50),
            hit("drone", "Óbidos drone 4K", 20),
            hit("walk", "OBIDOS Portugal walking tour", 22),
        )
        assertEquals("walk", TourVideos.choose(hits, obidos, 25 * 60)!!.id)
    }

    @Test
    fun `a place's other name counts`() {
        val lisbon = Series.PORTUGAL_WALK_TO_RUN.workouts.last().place!!
        val hits = listOf(hit("l", "LISBOA walking tour, Alfama 4K", 45))
        assertEquals("l", TourVideos.choose(hits, lisbon, 30 * 60)!!.id)
    }

    @Test
    fun `short clips are not used, and without a walk the longest video of the place is`() {
        assertNull(TourVideos.choose(listOf(hit("s", "Porto walking tour", 3)), porto, 25 * 60))
        val hits = listOf(hit("x", "Porto in the rain", 15), hit("y", "Porto at night 4K", 28))
        assertEquals("y", TourVideos.choose(hits, porto, 30 * 60)!!.id)
    }
}
