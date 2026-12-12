package com.ofit.app.workout

import android.content.Context
import com.ofit.protocol.Series
import com.ofit.protocol.SeriesCodec
import org.json.JSONObject
import java.io.File

/**
 * Series kept on the tablet (user request 2026-12-11): the ones made here ("Mine") and community
 * series someone chose to keep, so they are there without a connection. One JSON file each in
 * files/series/: { "source", "communityId", "series": <SeriesCodec> }. Progress is never stored
 * here: it comes from History, by workout name, like everything else.
 */
object SeriesStore {
    private fun dir(context: Context) = File(context.filesDir, "series").apply { mkdirs() }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun list(context: Context): List<Series.Show> =
        (dir(context).listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
            .mapNotNull { f -> runCatching { read(f) }.getOrNull() }

    private fun read(file: File): Series.Show {
        val o = JSONObject(file.readText())
        val source = Series.Source.entries.firstOrNull { it.name == o.optString("source") } ?: Series.Source.MINE
        val communityId = if (o.isNull("communityId")) null else o.optString("communityId").ifEmpty { null }
        return SeriesCodec.decode(o.getJSONObject("series").toString(), file.nameWithoutExtension, source, communityId)
    }

    /** Keep [show] (a new one of mine, a changed one, or a community series to have offline). */
    fun save(context: Context, show: Series.Show) {
        val o = JSONObject()
            .put("source", show.source.name)
            .put("communityId", show.communityId ?: JSONObject.NULL)
            .put("series", JSONObject(SeriesCodec.encode(show)))
        File(dir(context), safe(show.id) + ".json").writeText(o.toString(2))
    }

    fun remove(context: Context, show: Series.Show) {
        File(dir(context), safe(show.id) + ".json").delete()
    }

    /** A new id for a series made here. */
    fun newId() = "mine-" + java.lang.Long.toString(System.currentTimeMillis(), 36)
}
