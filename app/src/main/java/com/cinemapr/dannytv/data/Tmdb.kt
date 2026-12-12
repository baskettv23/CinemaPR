package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import org.json.JSONObject
import java.net.URLEncoder

data class TmdbSeason(val number: Int, val name: String, val episodes: Int)
data class ReleaseInfo(val meta: Meta, val date: String?, val detail: String, val season: Int? = null)
data class TmdbEpisode(val season: Int, val number: Int, val name: String, val overview: String, val still: String?, val runtime: Int = 0)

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
            year = date.take(4), rating = o.optDouble("vote_average", 0.0), date = date
        )
    }

    /** Próximo episodio de una serie, o la fecha de estreno de una película. */
    suspend fun release(meta: Meta): ReleaseInfo {
        var m = meta
        if (m.tmdbId == null && m.imdbId != null) findByImdb(m.imdbId!!, m.type)?.let { m = it }
        val id = m.tmdbId ?: return ReleaseInfo(m, null, "Sin datos en TMDB")
        return if (m.type == "tv") {
            val o = call("tv/$id")
            val full = parse(o, "tv")?.copy(imdbId = m.imdbId) ?: m
            val next = o.optJSONObject("next_episode_to_air")
            if (next != null) {
                val name = next.optString("name")
                ReleaseInfo(
                    full, next.optString("air_date").ifBlank { null },
                    "Próximo: T${next.optInt("season_number")} E${next.optInt("episode_number")}" +
                        if (name.isNotBlank() && !name.startsWith("Episod")) " · $name" else "",
                    next.optInt("season_number")
                )
            } else {
                val last = o.optJSONObject("last_episode_to_air")
                val st = when (o.optString("status")) {
                    "Ended" -> "Serie terminada"
                    "Canceled" -> "Serie cancelada"
                    else -> "Nueva temporada sin fecha anunciada"
                }
                ReleaseInfo(full, null, st + (last?.let { " · último: T${it.optInt("season_number")} E${it.optInt("episode_number")} (${it.optString("air_date")})" } ?: ""))
            }
        } else {
            val o = call("movie/$id")
            val full = parse(o, "movie")?.copy(imdbId = m.imdbId) ?: m
            val d = o.optString("release_date").ifBlank { null }
            ReleaseInfo(full, d, if (d == null) "Sin fecha anunciada" else "Estreno de la película")
        }
    }

    /** Una página de resultados. path puede llevar filtros: "discover/movie?with_genres=28". */
    suspend fun page(path: String, page: Int): List<Meta> {
        val base = path.substringBefore('?')
        val extra = path.substringAfter('?', "").let { if (it.isBlank()) "" else "&$it" }
        val forced = when {
            base.startsWith("movie") || base.contains("/movie") -> "movie"
            base.startsWith("tv") || base.contains("/tv") -> "tv"
            else -> null
        }
        val arr = call(base, "$extra&page=$page").optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Meta>()
        arr.forEachObj { o -> parse(o, forced)?.let { out += it } }
        return out
    }

    /** Varias páginas juntas (20 títulos por página). */
    suspend fun list(path: String, pages: Int = 3): List<Meta> {
        val out = ArrayList<Meta>()
        for (p in 1..pages) {
            val r = runCatching { page(path, p) }.getOrElse { if (p == 1) throw it else emptyList() }
            if (r.isEmpty()) break
            out += r
        }
        return out.distinctBy { "${it.type}${it.tmdbId}" }
    }

    companion object Genres {
        val movie = listOf(
            28 to "Acción", 12 to "Aventura", 35 to "Comedia", 27 to "Terror", 16 to "Animación",
            878 to "Ciencia ficción", 53 to "Suspenso", 80 to "Crimen", 18 to "Drama", 10749 to "Romance",
            10751 to "Familia", 14 to "Fantasía", 9648 to "Misterio", 10752 to "Bélicas", 99 to "Documentales"
        )
        val tv = listOf(
            10759 to "Acción y aventura", 35 to "Comedia", 80 to "Crimen", 18 to "Drama", 16 to "Animación",
            10765 to "Ciencia ficción y fantasía", 9648 to "Misterio", 10751 to "Familia", 10762 to "Infantiles",
            10764 to "Reality", 10766 to "Telenovelas", 99 to "Documentales"
        )

        fun img(path: String?, size: String): String? =
            if (path.isNullOrBlank() || path == "null") null else "https://image.tmdb.org/t/p/$size$path"
    }

    suspend fun search(q: String): List<Meta> {
        val arr = call("search/multi", "&query=" + URLEncoder.encode(q, "UTF-8")).optJSONArray("results")
            ?: return emptyList()
        val out = ArrayList<Meta>()
        arr.forEachObj { o -> parse(o)?.let { out += it } }
        return out
    }

    /** Duración de la película en minutos. */
    suspend fun movieRuntime(id: Int): Int? = call("movie/$id").optInt("runtime").takeIf { it > 0 }

    /** Duración y la saga a la que pertenece la película (si tiene). */
    suspend fun movieExtras(id: Int): Pair<Int?, CollectionCard?> {
        val o = call("movie/$id")
        val c = o.optJSONObject("belongs_to_collection")
        val card = c?.let {
            CollectionCard(it.optInt("id"), it.optString("name"), img(it.optString("poster_path"), "w342"), img(it.optString("backdrop_path"), "w1280"))
        }?.takeIf { it.id > 0 }
        return o.optInt("runtime").takeIf { it > 0 } to card
    }

    suspend fun searchCollections(q: String): List<CollectionCard> {
        val arr = call("search/collection", "&query=" + URLEncoder.encode(q, "UTF-8")).optJSONArray("results") ?: return emptyList()
        val out = ArrayList<CollectionCard>()
        arr.forEachObj { o ->
            out += CollectionCard(o.optInt("id"), o.optString("name"), img(o.optString("poster_path"), "w342"), img(o.optString("backdrop_path"), "w1280"))
        }
        return out.filter { it.id > 0 }
    }

    suspend fun collection(id: Int): CollectionInfo {
        val o = call("collection/$id")
        val parts = ArrayList<Meta>()
        o.optJSONArray("parts")?.forEachObj { p -> parse(p, "movie")?.let { parts += it } }
        return CollectionInfo(
            id, o.optString("name"), o.optString("overview"),
            img(o.optString("poster_path"), "w342"), img(o.optString("backdrop_path"), "w1280"),
            parts.sortedBy { it.date.ifBlank { "9999" } }
        )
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
                e.optString("overview"), img(e.optString("still_path"), "w300"), e.optInt("runtime"))
        }
        return out
    }

}
