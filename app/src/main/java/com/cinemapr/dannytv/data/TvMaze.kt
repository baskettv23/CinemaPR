package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class MazeEpisode(
    val showId: Int,
    val show: String,
    val imdb: String?,
    val image: String?,
    val season: Int,
    val number: Int,
    val name: String,
    val airdate: String,
    val time: String?,
    val channel: String?,
    val weight: Int,
    val language: String,
    val summary: String
) {
    /** "T2 E5 · Nombre · 9:00 PM · Netflix" */
    val detail: String
        get() = listOfNotNull(
            "T$season E$number",
            name.takeIf { it.isNotBlank() && !it.startsWith("Episode") },
            time,
            channel
        ).joinToString(" · ")
}

/** TVmaze: series y horarios de episodios. Gratis y sin clave. */
object TvMaze {
    private const val API = "https://api.tvmaze.com"
    private val byImdb = ConcurrentHashMap<String, Int>()
    private val stampIn = "yyyy-MM-dd'T'HH:mm:ssXXX"

    private fun localTime(stamp: String): String? = runCatching {
        val d = SimpleDateFormat(stampIn, Locale.US).parse(stamp) ?: return null
        SimpleDateFormat("h:mm a", Locale.US).format(d)
    }.getOrNull()

    private fun localDate(stamp: String): String? = runCatching {
        val d = SimpleDateFormat(stampIn, Locale.US).parse(stamp) ?: return null
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
    }.getOrNull()

    private fun channelOf(show: JSONObject): String? =
        show.optJSONObject("webChannel")?.optString("name")?.ifBlank { null }
            ?: show.optJSONObject("network")?.optString("name")?.ifBlank { null }

    private fun toEpisode(ep: JSONObject, show: JSONObject): MazeEpisode {
        val stamp = ep.optString("airstamp")
        val img = show.optJSONObject("image")
        return MazeEpisode(
            showId = show.optInt("id"),
            show = show.optString("name"),
            imdb = show.optJSONObject("externals")?.optString("imdb")?.ifBlank { null }?.takeIf { it != "null" },
            image = img?.optString("medium")?.ifBlank { null }?.replace("http://", "https://"),
            season = ep.optInt("season"),
            number = ep.optInt("number"),
            name = ep.optString("name"),
            airdate = (if (stamp.isNotBlank()) localDate(stamp) else null) ?: ep.optString("airdate"),
            time = if (stamp.isNotBlank()) localTime(stamp) else null,
            channel = channelOf(show),
            weight = show.optInt("weight"),
            language = show.optString("language"),
            summary = ep.optString("summary").ifBlank { show.optString("summary") }
                .replace(Regex("<[^>]+>"), "").trim()
        )
    }

    private suspend fun showId(imdb: String): Int? {
        byImdb[imdb]?.let { return it }
        val o = runCatching { JSONObject(Net.get("$API/lookup/shows?imdb=$imdb")) }.getOrNull() ?: return null
        val id = o.optInt("id").takeIf { it > 0 } ?: return null
        byImdb[imdb] = id
        return id
    }

    /** Próximo episodio de una serie (por su ID de IMDb), con hora y canal/plataforma. */
    suspend fun next(imdb: String): MazeEpisode? {
        val id = showId(imdb) ?: return null
        val show = JSONObject(Net.get("$API/shows/$id?embed=nextepisode"))
        val ep = show.optJSONObject("_embedded")?.optJSONObject("nextepisode") ?: return null
        return toEpisode(ep, show)
    }

    /** Episodios de un día: streaming + TV de EE. UU. (incluye Puerto Rico). */
    suspend fun schedule(date: String): List<MazeEpisode> {
        val out = ArrayList<MazeEpisode>()
        runCatching {
            JSONArray(Net.get("$API/schedule/web?date=$date")).forEachObj { e ->
                e.optJSONObject("_embedded")?.optJSONObject("show")?.let { out += toEpisode(e, it) }
            }
        }
        runCatching {
            JSONArray(Net.get("$API/schedule?country=US&date=$date")).forEachObj { e ->
                e.optJSONObject("show")?.let { out += toEpisode(e, it) }
            }
        }
        return out
            .filter { (it.language == "English" && it.weight >= 70) || (it.language == "Spanish" && it.weight >= 25) }
            .distinctBy { it.showId }
            .sortedByDescending { it.weight }
            .take(30)
    }
}
