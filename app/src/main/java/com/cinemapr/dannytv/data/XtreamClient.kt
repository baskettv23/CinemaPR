package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class XtreamClient(private val s: Source) {
    private val base = s.url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
    private val u = URLEncoder.encode(s.user, "UTF-8")
    private val p = URLEncoder.encode(s.pass, "UTF-8")

    private suspend fun api(action: String, extra: String = ""): String =
        Net.get("$base/player_api.php?username=$u&password=$p&action=$action$extra")

    private suspend fun categories(action: String): Map<String, String> {
        val arr = runCatching { JSONArray(api(action)) }.getOrElse { JSONArray() }
        val map = HashMap<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            map[o.optString("category_id")] = o.optString("category_name")
        }
        return map
    }

    suspend fun loadAll(): List<Item> {
        val out = ArrayList<Item>()
        val liveCats = categories("get_live_categories")
        JSONArray(api("get_live_streams")).forEachObj { o ->
            val id = o.optString("stream_id")
            out += Item(
                id = "${s.id}-l$id", title = o.optString("name"), poster = o.optString("stream_icon").ifBlank { null },
                group = liveCats[o.optString("category_id")] ?: "En vivo",
                url = "$base/live/${s.user}/${s.pass}/$id.ts", kind = Kind.LIVE, sourceId = s.id
            )
        }
        runCatching {
            val vodCats = categories("get_vod_categories")
            JSONArray(api("get_vod_streams")).forEachObj { o ->
                val id = o.optString("stream_id")
                val ext = o.optString("container_extension").ifBlank { "mp4" }
                out += Item(
                    id = "${s.id}-m$id", title = o.optString("name"), poster = o.optString("stream_icon").ifBlank { null },
                    group = vodCats[o.optString("category_id")] ?: "Películas",
                    url = "$base/movie/${s.user}/${s.pass}/$id.$ext", kind = Kind.MOVIE, sourceId = s.id
                )
            }
        }
        runCatching {
            val serCats = categories("get_series_categories")
            JSONArray(api("get_series")).forEachObj { o ->
                val id = o.optString("series_id")
                out += Item(
                    id = "${s.id}-s$id", title = o.optString("name"), poster = o.optString("cover").ifBlank { null },
                    group = serCats[o.optString("category_id")] ?: "Series",
                    url = "xseries:$id", kind = Kind.SERIES, sourceId = s.id,
                    overview = o.optString("plot")
                )
            }
        }
        return out
    }

    /** Episodios agrupados por temporada. */
    suspend fun episodes(seriesId: String): Map<String, List<Item>> {
        val o = JSONObject(api("get_series_info", "&series_id=$seriesId"))
        val eps = o.optJSONObject("episodes") ?: return emptyMap()
        val result = LinkedHashMap<String, List<Item>>()
        val keys = eps.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: 0 }
        for (season in keys) {
            val arr = eps.optJSONArray(season) ?: continue
            val list = ArrayList<Item>()
            arr.forEachObj { e ->
                val id = e.optString("id")
                val ext = e.optString("container_extension").ifBlank { "mp4" }
                val info = e.optJSONObject("info")
                list += Item(
                    id = "${s.id}-e$id",
                    title = "E${e.optString("episode_num")} · ${e.optString("title")}",
                    poster = info?.optString("movie_image")?.ifBlank { null },
                    group = "Temporada $season",
                    url = "$base/series/${s.user}/${s.pass}/$id.$ext",
                    kind = Kind.MOVIE, sourceId = s.id,
                    overview = info?.optString("plot").orEmpty()
                )
            }
            result["Temporada $season"] = list
        }
        return result
    }
}

inline fun JSONArray.forEachObj(block: (JSONObject) -> Unit) {
    for (i in 0 until length()) optJSONObject(i)?.let(block)
}
