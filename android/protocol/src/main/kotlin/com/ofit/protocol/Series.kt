package com.ofit.protocol

import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * Series (user request 2026-12-11): a numbered list of video workouts that belong together, like a
 * trainer's run through one country. Not a schedule: no weeks, no training days. Any workout can be
 * done at any time and in any order; the list shows which are done (from History, by name) and
 * suggests the first one not done yet as "up next".
 *
 * A few are built in ([BUILT_IN]); people can also make their own from their saved workouts and
 * share them with the community (the app keeps those; this file only describes the shape).
 */
object Series {
    /**
     * Where a workout is, and what to search for to find a video of it ([videoQuery]).
     * [note] is a line about the place for the series screen.
     */
    data class Place(
        val name: String,
        val country: String,
        val note: String,
        /** Other names a video title may use ("Lisboa" for Lisbon). */
        val alsoKnownAs: List<String> = emptyList(),
        /** What kind of video to look for: "walking tour", "running tour", "hike". */
        val style: String = "walking tour",
    ) {
        val videoQuery: String get() = "$name $country $style 4K"
    }

    enum class Kind(val label: String) { WALKING("Walking"), WALK_TO_RUN("Walk to run"), RUNNING("Running"), HIKING("Hiking") }
    enum class Level(val label: String) { BEGINNER("Beginner"), INTERMEDIATE("Intermediate"), ADVANCED("Advanced") }

    /** Where a series came from: built into OpenFit, the community library, or made on this tablet. */
    enum class Source(val label: String) { BUILT_IN("OpenFit"), COMMUNITY("Community"), MINE("Mine") }

    data class Workout(
        /** 1-based number in the series. */
        val number: Int,
        /** What the card says: the place, or the workout's own title. */
        val title: String,
        /** A line under the title. */
        val note: String,
        /** "Run-walk", "Brisk walk", "Hills"...: what kind of workout it is. */
        val kind: String,
        val program: WorkoutProgram,
        /** A place to find a video of, when the workout has no fixed video. */
        val place: Place? = null,
        /** A fixed YouTube video, when the series names one. */
        val videoId: String? = null,
    )

    /** One workout of a series before it is numbered and named. */
    data class Item(
        val title: String,
        val note: String,
        val kind: String,
        val steps: List<WorkoutStep>,
        val place: Place? = null,
        val videoId: String? = null,
    )

    class Show(
        val id: String,
        val name: String,
        val detail: String,
        val kind: Kind,
        val level: Level,
        /** The country it goes through, if it is one. */
        val country: String?,
        val workouts: List<Workout>,
        val source: Source = Source.BUILT_IN,
        /** The community library's id, once shared or when it came from there. */
        val communityId: String? = null,
    ) {
        val size: Int get() = workouts.size
        val totalMinutes: Int get() = workouts.sumOf { it.program.totalDurationSeconds } / 60

        /** The 1-based number of the workout called [entryName] ("Series · 8. Place"), or null. */
        fun numberOf(entryName: String): Int? {
            if (!entryName.startsWith("$name · ")) return null
            val k = Regex("^${Regex.escape(name)} · (\\d+)\\.").find(entryName)?.groupValues?.get(1)?.toInt() ?: return null
            return k.takeIf { it in 1..size }
        }

        /** Numbers of the workouts finished at least once, at any time. */
        fun done(history: List<HistoryEntry>): Set<Int> =
            history.filter { it.outcome == "COMPLETED" }.mapNotNullTo(sortedSetOf()) { numberOf(it.name) }

        /** The first workout not done yet, or null when all are. */
        fun upNext(done: Set<Int>): Workout? = workouts.firstOrNull { it.number !in done }

        /** Whether every word of [query] is in the name, description, country, type or a workout's title. */
        fun matches(query: String): Boolean {
            val words = plain(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return true
            val text = plain(
                listOfNotNull(name, detail, country, kind.label, level.label, source.label).joinToString(" ") + " " +
                    workouts.joinToString(" ") { it.title + " " + it.note },
            )
            return words.all { text.contains(it) }
        }
    }

    /** Lower case, accents taken off, for searching. */
    fun plain(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    /** Numbers and names the items: each workout is "Series · N. Title", so History can find it. */
    fun build(
        id: String, name: String, detail: String, kind: Kind, level: Level, country: String?, items: List<Item>,
        source: Source = Source.BUILT_IN, communityId: String? = null,
        /** Videos by workout title, for items that do not name their own. */
        videos: Map<String, String> = emptyMap(),
    ) = Show(
        id, name, detail, kind, level, country,
        items.mapIndexed { i, it ->
            Workout(i + 1, it.title, it.note, it.kind, WorkoutProgram(name = "$name · ${i + 1}. ${it.title}", steps = it.steps), it.place, it.videoId ?: videos[it.title])
        },
        source, communityId,
    )

    /** The place of a series workout, found by its History name, or null. */
    fun placeOf(entryName: String, shows: List<Show> = BUILT_IN): Place? =
        shows.firstNotNullOfOrNull { show -> show.numberOf(entryName)?.let { show.workouts[it - 1].place } }

    // ---- Building blocks ---------------------------------------------------------------------

    private const val WALK = 5.5
    private const val EASY = 4.5
    private const val JOG = 8.0

    private fun min(m: Double) = (m * 60).roundToInt()

    /** Run/walk blocks repeated to fill [mainSeconds], between a 5-minute warm-up and cool-down walk. */
    private fun runWalk(runSec: Int, walkSec: Int, mainSeconds: Int, runKph: Double = JOG): List<WorkoutStep> = buildList {
        add(WorkoutStep(EASY, 0.0, min(5.0)))
        if (walkSec == 0) {
            add(WorkoutStep(runKph, 1.0, mainSeconds))
        } else {
            var left = mainSeconds
            while (left > 0) {
                val r = minOf(runSec, left); add(WorkoutStep(runKph, 1.0, r)); left -= r
                if (left <= 0) break
                val w = minOf(walkSec, left); add(WorkoutStep(WALK, 1.0, w)); left -= w
            }
        }
        add(WorkoutStep(EASY, 0.0, min(5.0)))
    }

    /** A steady effort of [mainMin] minutes between an easy warm-up and cool-down. */
    private fun steady(kph: Double, incline: Double, mainMin: Double, warm: Double = 3.0, cool: Double = 2.0) = listOf(
        WorkoutStep(EASY, 0.0, min(warm)),
        WorkoutStep(kph, incline, min(mainMin)),
        WorkoutStep(EASY, 0.0, min(cool)),
    )

    /** Repeats of [onMin] at ([onKph], [onIncline]) and [offMin] easier, between warm-up and cool-down. */
    private fun repeats(
        reps: Int, onKph: Double, onIncline: Double, onMin: Double, offKph: Double, offIncline: Double, offMin: Double,
        warm: List<WorkoutStep>, cool: List<WorkoutStep>,
    ) = buildList {
        addAll(warm)
        repeat(reps) {
            add(WorkoutStep(onKph, onIncline, min(onMin)))
            add(WorkoutStep(offKph, offIncline, min(offMin)))
        }
        addAll(cool)
    }

    // ---- Walk to run: Portugal ----------------------------------------------------------------

    private fun pt(name: String, note: String, vararg aka: String) = Place(name, "Portugal", note, aka.toList())

    /** Thirty stops, north to south and out to the islands, ending in Lisbon. */
    private val PORTUGAL = listOf(
        pt("Porto", "Ribeira's riverfront and the Dom Luís I bridge", "Oporto"),
        pt("Vila Nova de Gaia", "Port lodges along the Douro"),
        pt("Guimarães", "Cobbled lanes below the castle"),
        pt("Braga", "Old town squares and gardens"),
        pt("Viana do Castelo", "The Lima river and the seafront"),
        pt("Peso da Régua", "Terraced vineyards of the Douro"),
        pt("Aveiro", "Canals and striped Costa Nova houses"),
        pt("Coimbra", "Steep streets up to the old university"),
        pt("Viseu", "Granite old town and cathedral square"),
        pt("Figueira da Foz", "A long Atlantic promenade"),
        pt("Nazaré", "The beach and the big-wave cliffs"),
        pt("Óbidos", "Inside the medieval walls"),
        pt("Tomar", "The river park and the old town"),
        pt("Leiria", "The castle and the river Lis"),
        pt("Peniche", "Fishing harbour and sea cliffs"),
        pt("Ericeira", "A surf village on the cliffs"),
        pt("Sintra", "Palaces and forest lanes"),
        pt("Cascais", "Bays and the seafront path"),
        pt("Setúbal", "The waterfront by the Arrábida hills"),
        pt("Évora", "Roman temple and whitewashed streets"),
        pt("Monsaraz", "A hilltop village above the lake"),
        pt("Vila Nova de Milfontes", "Where the river meets the sea"),
        pt("Sagres", "Clifftops at the corner of Europe"),
        pt("Lagos", "Old town and golden rock coves"),
        pt("Albufeira", "Old town lanes and beaches"),
        pt("Tavira", "The Roman bridge and riverside"),
        pt("Faro", "The walled old town and the lagoon"),
        pt("Funchal", "Madeira's harbour and gardens"),
        pt("Ponta Delgada", "Black-stone streets of the Azores"),
        pt("Lisbon", "Alfama, the river and Commerce Square: the finish", "Lisboa"),
    )

    /**
     * A video chosen for each stop (2026-12-11): found with the server search and Gemini, then
     * checked on YouTube to exist, be embeddable, be filmed on foot in that place, and last at
     * least about as long as the workout. A stop with none here still searches when started.
     */
    private val PORTUGAL_VIDEOS = mapOf(
        "Porto" to "Zs7Lzv2aawY",
        "Vila Nova de Gaia" to "vSX6bAIq2Ik",
        "Guimarães" to "FUrGRq5Jb6E",
        "Braga" to "EniAYaNX_MA",
        "Viana do Castelo" to "ZFkDdVE-I2g",
        "Peso da Régua" to "SiDLx0-kXZw",
        "Aveiro" to "Izi4LhIRfT0",
        "Coimbra" to "wt-NbYns6mc",
        "Viseu" to "BQKxOm0ZYcI",
        "Figueira da Foz" to "jrQUheQAVcI",
        "Nazaré" to "poed6KIe5MA",
        "Óbidos" to "F8C69Zqm7LM",
        "Tomar" to "70Bj3vKfqOc",
        "Leiria" to "V5oBGvUoCCw",
        "Peniche" to "t3YRFBBlulQ",
        "Ericeira" to "mI3-yLNx3mk",
        "Sintra" to "fDInTSu8jXI",
        "Cascais" to "zDHFYjET1pE",
        "Setúbal" to "gSZo5bG_ICE",
        "Évora" to "NA7LgbTUuCo",
        "Monsaraz" to "X4rn8sH1HdE", // 25 min: the nature trail; the village walks found were 18 min or less
        "Vila Nova de Milfontes" to "knybv8dWWHE",
        "Sagres" to "BJV7isU2G14",
        "Lagos" to "64ZZY0qOjio",
        "Albufeira" to "cp7XPi9Bg3k",
        "Tavira" to "YHyOH71qqSI",
        "Faro" to "HPNJ-AlcftY",
        "Funchal" to "8O30abxPaw4",
        "Ponta Delgada" to "r9lHoOZzBKw",
        "Lisbon" to "aqevs6jLdJI",
    )

    /**
     * Thirty workouts from walking to 20 minutes of steady running, a different place in Portugal
     * each (user request 2026-12-11, after a trainer's Portugal series). They build in blocks of
     * five: four run-walks around a brisk walk with a little incline, the runs growing block by
     * block. The last is the finish in Lisbon: 20 minutes running without a break.
     */
    val PORTUGAL_WALK_TO_RUN: Show = build(
        id = "portugal-walk-to-run",
        name = "Walk to run: Portugal",
        detail = "30 video workouts from walking to 20 minutes of running, a different place in Portugal each time. " +
            "Do them in any order, at your own pace.",
        kind = Kind.WALK_TO_RUN, level = Level.BEGINNER, country = "Portugal",
        items = PORTUGAL.mapIndexed { i, place ->
            val block = i / 5 + 1
            val n = i % 5 + 1
            val (kind, steps) = when {
                n == 3 -> "Brisk walk" to steady(5.8, 2.0, 18.0 + 2.0 * block)
                i == PORTUGAL.lastIndex -> "Run" to runWalk(1200, 0, min(20.0))
                else -> {
                    val run = intArrayOf(60, 90, 120, 180, 300, 480)[block - 1]
                    val walk = intArrayOf(120, 120, 90, 90, 60, 60)[block - 1]
                    "Run-walk" to runWalk(run, walk, min((18.0 + block) + if (n == 5) 2.0 else 0.0))
                }
            }
            Item(place.name, place.note, kind, steps, place, PORTUGAL_VIDEOS[place.name])
        },
    )


    // Videos for the other series (2026-12-11): found by Gemini, checked on YouTube to exist, be
    // embeddable and as long as Gemini said; see PORTUGAL_VIDEOS.
    private val ITALY_VIDEOS = mapOf(
        "Rome" to "uOJkVLwnCNI",
        "Florence" to "2aZlTVnq2eQ",
        "Venice" to "2BfHMnDOteA",
        "Siena" to "SDTIreuH0-A",
        "Lucca" to "Srflzjy8f20",
        "Pisa" to "k6bs2fwbUlI",
        "Bologna" to "-l3ZLLemjvk",
        "Verona" to "kGiZ9HsCh9Q",
        "Milan" to "npbU7nex0HM",
        "Bellagio" to "CVN51hrczUc",
        "Vernazza" to "qwxEyy_CwUo",
        "Portofino" to "vqcuUiA0qiU",
        "Naples" to "NON14NgRTC4",
        "Sorrento" to "ugK4uFs_E1g",
        "Positano" to "iDM6peobBSE",
        "Matera" to "dh_5LEDBuEo",
        "Assisi" to "rveI5d_nqoQ",
        "Palermo" to "ECO7AYe_tJI",
        "Taormina" to "4CqfiWuEOzM",
        "Turin" to "72I9LUT-VkU",
    )
    private val JAPAN_VIDEOS = mapOf(
        "Tokyo" to "RblcuRMzPoQ",
        "Yokohama" to "VoTzB3T2P_w",
        "Kamakura" to "Us7JD9s8wLU",
        "Hakone" to "vvzVXHlqw48",
        "Nagoya" to "UO0tphqnr2w",
        "Kyoto" to "g1EON-GsX3k",
        "Nara" to "ydlywffzJFY",
        "Osaka" to "xP-wJbQcMOc",
        "Kobe" to "v8kltZvN0F0",
        "Himeji" to "rUYvEQQJcbw",
        "Hiroshima" to "ztla1E-3v_4",
        "Miyajima" to "C-iWxcKo9JI",
        "Fukuoka" to "KawckQyUdV0",
        "Kanazawa" to "u2I2n2_APqI",
        "Takayama" to "ce_-vTQxzSA",
        "Matsumoto" to "vaLi5FO5w8I",
        "Nikko" to "KYzCg0y3tys",
        "Sapporo" to "z69YqFviio4",
        "Naha" to "JBiFQcPJZkM",
        "Asakusa" to "SHROcYPrdk4",
    )
    private val SPAIN_VIDEOS = mapOf(
        "Barcelona" to "a1vNTcA0lZI",
        "Girona" to "o0WKh-MTXEw",
        "Valencia" to "A-eMiEiTdc4",
        "Alicante" to "FERnDatL9ZY",
        "Granada" to "2Uv-j4s482U",
        "Málaga" to "SDrqloSJDCo",
        "Ronda" to "FVACl_o2PPc",
        "Seville" to "QVkVZlf1TSM",
        "Córdoba" to "mcqtvSt_Wwg",
        "Toledo" to "QGC5T9hhYPE",
        "Madrid" to "UN1mTDUtEyA",
        "Segovia" to "VpDAmFhp0iI",
        "Salamanca" to "t6tAWdp5h8c",
        "Bilbao" to "W2_Olc4jDuA",
        "San Sebastián" to "pnxY6Rh1HzQ",
        "Santiago de Compostela" to "cpbQ6odfvzM",
    )
    private val PARKS_VIDEOS = mapOf(
        "Zion" to "_Jn0p9YpMCI",
        "Bryce Canyon" to "xvmPsxDVip4",
        "Grand Canyon" to "qLaLmEW0hWg",
        "Arches" to "ijbIVfV9OXw",
        "Canyonlands" to "nkn6J1UA-KM",
        "Yosemite" to "KjznsaTvMn4",
        "Sequoia" to "ztyl3UBBXx8",
        "Joshua Tree" to "CJcq3biVXR4",
        "Death Valley" to "ejXdeCTGwZI",
        "Yellowstone" to "z8LPdYvn5LA",
        "Grand Teton" to "Jfo5cSm2jW4",
        "Glacier" to "9f7eBlA3Gpo",
        "Rocky Mountain" to "y0YC1Nmaa7Q",
        "Mount Rainier" to "MUg7Ay3w4OU",
        "Olympic" to "9frdQgL9WlQ",
        "Crater Lake" to "E4B9xDEkTk4",
    )

    // ---- Italy on foot: brisk walks ------------------------------------------------------------

    private fun ita(name: String, note: String, vararg aka: String) = Place(name, "Italy", note, aka.toList())

    private val ITALY = listOf(
        ita("Rome", "The Forum, the Pantheon and Piazza Navona", "Roma"),
        ita("Florence", "The Duomo and the Ponte Vecchio", "Firenze"),
        ita("Venice", "Canals, bridges and St Mark's Square", "Venezia"),
        ita("Siena", "The shell-shaped Piazza del Campo"),
        ita("Lucca", "A walk on the Renaissance walls"),
        ita("Pisa", "The Field of Miracles and the Arno"),
        ita("Bologna", "Miles of porticoes"),
        ita("Verona", "The arena and Juliet's lanes"),
        ita("Milan", "The cathedral and the Navigli canals", "Milano"),
        ita("Bellagio", "Lake Como's lakeside lanes"),
        ita("Vernazza", "A Cinque Terre harbour village"),
        ita("Portofino", "The little harbour and the coast path"),
        ita("Naples", "Spaccanapoli and the bay", "Napoli"),
        ita("Sorrento", "Lemon groves above the sea"),
        ita("Positano", "Stairs down to the beach"),
        ita("Matera", "Cave houses of the Sassi"),
        ita("Assisi", "Pink stone streets on the hill"),
        ita("Palermo", "Markets and baroque squares"),
        ita("Taormina", "Above the sea, below Etna"),
        ita("Turin", "Arcades and royal squares", "Torino"),
    )

    /** Twenty brisk walks, 25 minutes growing to 40, every fourth one over gentle hills. */
    val ITALY_ON_FOOT: Show = build(
        id = "italy-on-foot",
        name = "Italy on foot",
        detail = "20 brisk walks from Rome to Turin, 25 minutes growing to 40. Every fourth one goes over gentle hills.",
        kind = Kind.WALKING, level = Level.BEGINNER, country = "Italy",
        videos = ITALY_VIDEOS,
        items = ITALY.mapIndexed { i, place ->
            val main = 20.0 + (15.0 * i / (ITALY.size - 1)).roundToInt()
            if (i % 4 == 3) {
                Item(place.name, place.note, "Hills", repeats(((main / 4).toInt()), 5.4, 5.0, 2.0, 5.4, 1.0, 2.0,
                    listOf(WorkoutStep(EASY, 0.0, min(3.0))), listOf(WorkoutStep(EASY, 0.0, min(2.0)))), place)
            } else {
                Item(place.name, place.note, "Brisk walk", steady(5.8, 1.0, main), place)
            }
        },
    )

    // ---- Run Japan: easy runs, tempo and intervals ---------------------------------------------

    private fun jp(name: String, note: String, vararg aka: String) = Place(name, "Japan", note, aka.toList(), style = "running tour")

    private val JAPAN = listOf(
        jp("Tokyo", "Shibuya, Harajuku and the Meiji shrine"),
        jp("Yokohama", "The harbour and Minato Mirai"),
        jp("Kamakura", "Temples, bamboo and the Great Buddha"),
        jp("Hakone", "Lakes and hot springs below Fuji"),
        jp("Nagoya", "The castle and wide boulevards"),
        jp("Kyoto", "Shrines, gardens and the Kamo river"),
        jp("Nara", "The deer park and Todai-ji"),
        jp("Osaka", "Dotonbori and the castle park"),
        jp("Kobe", "The port and the mountain behind"),
        jp("Himeji", "Around the white castle"),
        jp("Hiroshima", "The Peace Park and the river"),
        jp("Miyajima", "The floating torii gate"),
        jp("Fukuoka", "Ohori Park and the riverside"),
        jp("Kanazawa", "Kenroku-en and the old quarters"),
        jp("Takayama", "Old merchant streets in the Alps"),
        jp("Matsumoto", "The black castle and the river"),
        jp("Nikko", "Cedar avenues and shrines"),
        jp("Sapporo", "Odori Park in the north"),
        jp("Naha", "Okinawa's streets and seafront"),
        jp("Asakusa", "Back to Tokyo: Senso-ji and the Sumida river"),
    )

    /** Twenty runs: two easy, then one quality session (tempo or intervals) in turn, growing. */
    val RUN_JAPAN: Show = build(
        id = "run-japan",
        name = "Run Japan",
        detail = "20 runs from Tokyo to Okinawa and back: easy runs with tempo runs and intervals in between. For runners who can jog 20 minutes.",
        kind = Kind.RUNNING, level = Level.INTERMEDIATE, country = "Japan",
        videos = JAPAN_VIDEOS,
        items = JAPAN.mapIndexed { i, place ->
            val t = i.toDouble() / (JAPAN.size - 1)
            val warm = listOf(WorkoutStep(EASY, 0.0, min(3.0)), WorkoutStep(7.5, 1.0, min(4.0)))
            val cool = listOf(WorkoutStep(EASY, 0.0, min(3.0)))
            when {
                i % 6 == 2 -> Item(place.name, place.note, "Tempo", buildList {
                    addAll(warm); add(WorkoutStep(10.5, 1.0, min(12.0 + 10.0 * t))); addAll(cool)
                }, place)
                i % 6 == 5 -> Item(place.name, place.note, "Intervals",
                    repeats(4 + (3 * t).roundToInt(), 11.5, 1.0, 2.0, 6.5, 1.0, 2.0, warm, cool), place)
                else -> Item(place.name, place.note, "Easy run", steady(9.0, 1.0, 20.0 + 15.0 * t, warm = 3.0, cool = 3.0), place)
            }
        },
    )

    // ---- Swiss Alps hikes: walking uphill -------------------------------------------------------

    private fun ch(name: String, note: String, vararg aka: String) = Place(name, "Switzerland", note, aka.toList(), style = "hike")

    private val SWITZERLAND = listOf(
        ch("Zermatt", "Trails under the Matterhorn"),
        ch("Grindelwald", "Meadows below the Eiger"),
        ch("Lauterbrunnen", "The valley of waterfalls"),
        ch("Mürren", "A car-free village on a cliff"),
        ch("Wengen", "Paths above the valley"),
        ch("Oeschinensee", "The turquoise lake above Kandersteg", "Oeschinen"),
        ch("Appenzell", "Rolling hills and the Ebenalp"),
        ch("Engelberg", "Lakes below the Titlis"),
        ch("Pilatus", "The ridge above Lucerne"),
        ch("Rigi", "Queen of the mountains"),
        ch("Aletsch Glacier", "Along the longest glacier in the Alps", "Aletsch"),
        ch("Saas-Fee", "Among thirteen four-thousanders"),
        ch("St. Moritz", "Engadin lakes and larch woods", "St Moritz"),
        ch("Lavaux", "Vineyard terraces above Lake Geneva"),
        ch("Gornergrat", "The finish: glaciers all around"),
    )

    /** Videos for the Swiss stops, chosen and checked as for Portugal ([PORTUGAL_VIDEOS]). */
    private val SWISS_VIDEOS = mapOf(
        "Zermatt" to "gjXOu2srqyo",
        "Grindelwald" to "-sM_WxDpdqQ",
        "Lauterbrunnen" to "UWANWI9M13A",
        "Mürren" to "WqFt8e-WVMs",
        "Wengen" to "3ao-nrV27NU",
        "Oeschinensee" to "AKIoFgmKMzM",
        "Appenzell" to "zvBZSJ5A1b8",
        "Engelberg" to "1KRLM4dBO4E",
        "Pilatus" to "dt0KfhXRIZc", // 31 min on foot: no 40-minute hike of Pilatus without lifts or talking exists
        "Rigi" to "6M6lyUJyYb0",
        "Aletsch Glacier" to "eSQ19CVFfC4",
        "Saas-Fee" to "UdHTlQS4CE0", // 20 min: the longest walk of the village found
        "St. Moritz" to "bQDqdVij68w",
        "Lavaux" to "oJeMB51rOBw",
        "Gornergrat" to "20DcnpjNeRc",
    )

    /** Fifteen hikes at walking pace on an incline, 5 % growing to 10 %, with steeper pushes. */
    val SWISS_HIKES: Show = build(
        id = "swiss-alps-hikes",
        name = "Swiss Alps hikes",
        detail = "15 uphill walks through the Swiss Alps: 30 to 45 minutes at a walking pace, the incline growing from 5 to 10 %.",
        kind = Kind.HIKING, level = Level.INTERMEDIATE, country = "Switzerland",
        items = SWITZERLAND.mapIndexed { i, place ->
            val t = i.toDouble() / (SWITZERLAND.size - 1)
            val base = 5.0 + (3.0 * t).roundToInt()
            val push = (base + 2.0).coerceAtMost(10.0)
            val blocks = 5 + (3 * t).roundToInt()
            Item(place.name, place.note, "Climb", repeats(blocks, 4.6, push, 2.0, 5.0, base, 2.0,
                listOf(WorkoutStep(EASY, 1.0, min(5.0))), listOf(WorkoutStep(EASY, 0.0, min(5.0)))), place, SWISS_VIDEOS[place.name])
        },
    )

    // ---- National parks: hikes in the American West ------------------------------------------

    private fun us(name: String, note: String, vararg aka: String) = Place(name, "USA", note, aka.toList(), style = "hike")

    private val PARKS = listOf(
        us("Zion", "The Narrows and Angels Landing"),
        us("Bryce Canyon", "Among the hoodoos"),
        us("Grand Canyon", "Down the South Kaibab trail"),
        us("Arches", "Delicate Arch at sunset"),
        us("Canyonlands", "Island in the Sky"),
        us("Yosemite", "Up to Vernal and Nevada falls"),
        us("Sequoia", "Among the giant trees"),
        us("Joshua Tree", "Desert boulders and yuccas"),
        us("Death Valley", "Golden Canyon and the dunes"),
        us("Yellowstone", "Geysers and the Grand Canyon of the Yellowstone"),
        us("Grand Teton", "Lakes below the peaks"),
        us("Glacier", "The Highline trail"),
        us("Rocky Mountain", "Alpine lakes up high"),
        us("Mount Rainier", "Wildflower meadows of Paradise"),
        us("Olympic", "Rainforest and wild coast"),
        us("Crater Lake", "Around the deepest lake"),
    )

    /** Sixteen hikes from easy rolling trails to long steep climbs, for strong walkers. */
    val NATIONAL_PARKS: Show = build(
        id = "national-parks-hikes",
        name = "National parks hikes",
        detail = "16 hikes through the national parks of the American West: rolling trails at first, then long steep climbs.",
        kind = Kind.HIKING, level = Level.ADVANCED, country = "USA",
        videos = PARKS_VIDEOS,
        items = PARKS.mapIndexed { i, place ->
            val t = i.toDouble() / (PARKS.size - 1)
            val main = 30.0 + 20.0 * t
            if (i % 2 == 0) {
                Item(place.name, place.note, "Rolling trail", repeats((main / 6).toInt(), 5.2, 6.0 + 2 * t, 3.0, 5.4, 2.0, 3.0,
                    listOf(WorkoutStep(EASY, 1.0, min(4.0))), listOf(WorkoutStep(EASY, 0.0, min(4.0)))), place)
            } else {
                Item(place.name, place.note, "Long climb", steady(4.8, (7.0 + 3.0 * t).roundToInt().toDouble(), main, warm = 4.0, cool = 4.0), place)
            }
        },
    )

    // ---- Spain 5K: run-walk to a full 5 km run -----------------------------------------------

    private fun es(name: String, note: String, vararg aka: String) = Place(name, "Spain", note, aka.toList(), style = "running tour")

    private val SPAIN = listOf(
        es("Barcelona", "La Rambla and the seafront", "Barcelone"),
        es("Girona", "Coloured houses on the river"),
        es("Valencia", "The Turia gardens", "València"),
        es("Alicante", "The palm promenade"),
        es("Granada", "Below the Alhambra"),
        es("Málaga", "The port and the old town", "Malaga"),
        es("Ronda", "The bridge over the gorge"),
        es("Seville", "Plaza de España and the river", "Sevilla"),
        es("Córdoba", "Around the Mezquita", "Cordoba"),
        es("Toledo", "The walled hilltop city"),
        es("Madrid", "Retiro Park and the Gran Vía"),
        es("Segovia", "The Roman aqueduct"),
        es("Salamanca", "Golden sandstone squares"),
        es("Bilbao", "The river and the Guggenheim"),
        es("San Sebastián", "La Concha bay", "Donostia", "San Sebastian"),
        es("Santiago de Compostela", "The finish at the cathedral", "Santiago"),
    )

    /** Sixteen workouts from run-walk intervals to a full 5 km run at the end. */
    val SPAIN_5K: Show = build(
        id = "spain-5k",
        name = "5K through Spain",
        detail = "16 workouts from Barcelona to Santiago: run-walk intervals that build to running a full 5 km.",
        kind = Kind.RUNNING, level = Level.BEGINNER, country = "Spain",
        videos = SPAIN_VIDEOS,
        items = SPAIN.mapIndexed { i, place ->
            val steps = when (i) {
                SPAIN.lastIndex -> listOf(WorkoutStep(EASY, 0.0, min(5.0)), WorkoutStep(8.5, 1.0, (5.0 / 8.5 * 3600).roundToInt()), WorkoutStep(EASY, 0.0, min(5.0)))
                else -> {
                    val run = intArrayOf(120, 120, 180, 180, 240, 300, 300, 360, 480, 480, 600, 600, 720, 900, 1200)[i]
                    val walk = if (i < 8) 90 else 60
                    runWalk(run, walk, min(22.0 + i * 0.5), runKph = 8.5)
                }
            }
            Item(place.name, place.note, if (i == SPAIN.lastIndex) "5K run" else "Run-walk", steps, place)
        },
    )

    val BUILT_IN: List<Show> = listOf(PORTUGAL_WALK_TO_RUN, ITALY_ON_FOOT, RUN_JAPAN, SPAIN_5K, SWISS_HIKES, NATIONAL_PARKS)
}
