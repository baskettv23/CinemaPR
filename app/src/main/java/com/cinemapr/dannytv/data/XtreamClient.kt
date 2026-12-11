package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class XtreamClient(private val s: Source) {
    private val base = s.url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
    private val u = URLEncoder.encode(s.user, "UTF-8")
    private val p = URLEncoder.encode(s.pass, "UTF-8")

    private suspend fun api(action: String, extra: String = ""): String = Net.get(apiUrl(action) + extra)

    private suspend fun categories(action: String): Map<String, String> {
        val map = HashMap<String, String>()
        runCatching {
            Net.stream(apiUrl(action)) { r ->
                JsonStream.objects(r, setOf("category_id", "category_name")) { o ->
                    map[o["category_id"].orEmpty()] = o["category_name"].orEmpty()
                }
            }
        }
        return map
    }

    /** Guía XMLTV del servidor Xtream. */
    val epgUrl: String get() = "$base/xmltv.php?username=$u&password=$p"

    private fun apiUrl(action: String) = "$base/player_api.php?username=$u&password=$p&action=$action"

    private val keys = setOf(
        "stream_id", "series_id", "name", "stream_icon", "cover", "category_id", "container_extension", "epg_channel_id"
    )

    suspend fun loadAll(): List<Item> {
        val out = ArrayList<Item>()
        val liveCats = categories("get_live_categories")
        Net.stream(apiUrl("get_live_streams")) { r ->
            JsonStream.objects(r, keys) { o ->
                val id = o["stream_id"] ?: return@objects
                out += Item(
                    id = "${s.id}-l$id", title = o["name"].orEmpty(), poster = o["stream_icon"]?.ifBlank { null },
                    group = liveCats[o["category_id"]] ?: "En vivo",
                    url = "$base/live/${s.user}/${s.pass}/$id.ts", kind = Kind.LIVE, sourceId = s.id,
                    epgId = o["epg_channel_id"].orEmpty()
                )
            }
        }
        runCatching {
            val vodCats = categories("get_vod_categories")
            Net.stream(apiUrl("get_vod_streams")) { r ->
                JsonStream.objects(r, keys) { o ->
                    val id = o["stream_id"] ?: return@objects
                    val ext = o["container_extension"]?.ifBlank { null } ?: "mp4"
                    out += Item(
                        id = "${s.id}-m$id", title = o["name"].orEmpty(), poster = o["stream_icon"]?.ifBlank { null },
                        group = vodCats[o["category_id"]] ?: "Películas",
                        url = "$base/movie/${s.user}/${s.pass}/$id.$ext", kind = Kind.MOVIE, sourceId = s.id
                    )
                }
            }
        }.onFailure { if (it is OutOfMemoryError || it is kotlinx.coroutines.CancellationException) throw it }
        runCatching {
            val serCats = categories("get_series_categories")
            Net.stream(apiUrl("get_series")) { r ->
                JsonStream.objects(r, keys) { o ->
                    val id = o["series_id"] ?: return@objects
                    out += Item(
                        id = "${s.id}-s$id", title = o["name"].orEmpty(), poster = o["cover"]?.ifBlank { null },
                        group = serCats[o["category_id"]] ?: "Series",
                        url = "xseries:$id", kind = Kind.SERIES, sourceId = s.id
                    )
                }
            }
        }.onFailure { if (it is OutOfMemoryError || it is kotlinx.coroutines.CancellationException) throw it }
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
