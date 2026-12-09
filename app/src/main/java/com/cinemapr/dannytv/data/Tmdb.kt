package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import org.json.JSONObject
import java.net.URLEncoder

data class TmdbSeason(val number: Int, val name: String, val episodes: Int)
data class TmdbEpisode(val season: Int, val number: Int, val name: String, val overview: String, val still: String?)

class Tmdb(private val prefs: Prefs) {
    private val api = "https://api.themoviedb.org/3"
    val enabled: Boolean get() = prefs.tmdbKey.isNotBlank()

    private suspend fun call(path: String, query: String = ""): JSONObject {
        val key = prefs.tmdbKey
        val lang = prefs.language
        return if (key.length > 40) {
            JSONObject(Net.get("$api/$path?language=$lang$query", mapOf("Authorization" to "Bearer $key")))
        } else {
            JSONObject(Net.get("$api/$path?api_key=$key&language=$lang$query"))
        }
    }

    private fun parse(o: JSONObject, forcedType: String? = null): Meta? {
        val type = forcedType ?: o.optString("media_type").ifBlank { if (o.has("title")) "movie" else "tv" }
        if (type != "movie" && type != "tv") return null
        val title = o.optString(if (type == "movie") "title" else "name").ifBlank { return null }
        val date = o.optString(if (type == "movie") "release_date" else "first_air_date")
        return Meta(
            type = type, tmdbId = o.optInt("id"), imdbId = null, title = title,
            overview = o.optString("overview"),
            poster = img(o.optString("poster_path"), "w342"),
            backdrop = img(o.optString("backdrop_path"), "w1280"),
            year = date.take(4), rating = o.optDouble("vote_average", 0.0)
        )
    }

    suspend fun list(path: String): List<Meta> {
        val forced = when {
            path.startsWith("movie") -> "movie"
            path.startsWith("tv") -> "tv"
            else -> null
        }
        val arr = call(path).optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Meta>()
        arr.forEachObj { o -> parse(o, forced)?.let { out += it } }
        return out
    }

    suspend fun search(q: String): List<Meta> {
        val arr = call("search/multi", "&query=" + URLEncoder.encode(q, "UTF-8")).optJSONArray("results")
            ?: return emptyList()
        val out = ArrayList<Meta>()
        arr.forEachObj { o -> parse(o)?.let { out += it } }
        return out
    }

    suspend fun imdbId(meta: Meta): String? {
        val id = meta.tmdbId ?: return meta.imdbId
        return call("${meta.type}/$id/external_ids").optString("imdb_id").ifBlank { null }
    }

    suspend fun findByImdb(imdb: String, type: String): Meta? {
        val o = call("find/$imdb", "&external_source=imdb_id")
        val arr = o.optJSONArray(if (type == "movie") "movie_results" else "tv_results") ?: return null
        val first = arr.optJSONObject(0) ?: return null
        return parse(first, type)?.copy(imdbId = imdb)
    }

    suspend fun seasons(tvId: Int): List<TmdbSeason> {
        val arr = call("tv/$tvId").optJSONArray("seasons") ?: return emptyList()
        val out = ArrayList<TmdbSeason>()
        arr.forEachObj { s ->
            val n = s.optInt("season_number")
            if (n > 0) out += TmdbSeason(n, s.optString("name"), s.optInt("episode_count"))
        }
        return out
    }

    suspend fun episodes(tvId: Int, season: Int): List<TmdbEpisode> {
        val arr = call("tv/$tvId/season/$season").optJSONArray("episodes") ?: return emptyList()
        val out = ArrayList<TmdbEpisode>()
        arr.forEachObj { e ->
            out += TmdbEpisode(season, e.optInt("episode_number"), e.optString("name"),
                e.optString("overview"), img(e.optString("still_path"), "w300"))
        }
        return out
    }

    companion object {
        fun img(path: String?, size: String): String? =
            if (path.isNullOrBlank() || path == "null") null else "https://image.tmdb.org/t/p/$size$path"
    }
}
