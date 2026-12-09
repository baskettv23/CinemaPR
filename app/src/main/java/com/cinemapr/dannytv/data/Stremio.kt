package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject

/** Addons compatibles con el protocolo de Stremio (Torrentio, Comet, MediaFusion, etc.). */
object Stremio {
    fun normalize(url: String): String {
        var u = url.trim().replace("stremio://", "https://")
        if (!u.startsWith("http")) u = "https://$u"
        if (!u.endsWith("manifest.json")) u = u.trimEnd('/') + "/manifest.json"
        return u
    }

    suspend fun install(rawUrl: String, pluginId: String = ""): Addon {
        val url = normalize(rawUrl)
        val m = JSONObject(Net.get(url))
        val cats = ArrayList<AddonCatalog>()
        (m.optJSONArray("catalogs") ?: JSONArray()).forEachObj { c ->
            val extraRequired = c.optJSONArray("extraRequired")?.length() ?: 0
            val requiredSearch = run {
                var req = false
                c.optJSONArray("extra")?.forEachObj { e -> if (e.optBoolean("isRequired")) req = true }
                req
            }
            if (extraRequired == 0 && !requiredSearch) {
                cats += AddonCatalog(c.optString("type"), c.optString("id"), c.optString("name").ifBlank { c.optString("id") })
            }
        }
        return Addon(
            manifestUrl = url,
            id = m.optString("id"),
            name = m.optString("name", "Addon"),
            description = m.optString("description"),
            logo = m.optString("logo").ifBlank { null },
            types = m.optJSONArray("types").strings(),
            resources = m.optJSONArray("resources").strings(),
            catalogs = cats,
            pluginId = pluginId
        )
    }

    suspend fun catalog(a: Addon, c: AddonCatalog): List<Meta> {
        val o = JSONObject(Net.get("${a.baseUrl}/catalog/${c.type}/${c.id}.json"))
        val out = ArrayList<Meta>()
        (o.optJSONArray("metas") ?: JSONArray()).forEachObj { m ->
            val id = m.optString("id")
            out += Meta(
                type = if (m.optString("type") == "series") "tv" else "movie",
                tmdbId = null,
                imdbId = if (id.startsWith("tt")) id else null,
                title = m.optString("name"),
                overview = m.optString("description"),
                poster = m.optString("poster").ifBlank { null },
                backdrop = m.optString("background").ifBlank { null },
                year = m.optString("releaseInfo").take(4),
                rating = m.optString("imdbRating").toDoubleOrNull() ?: 0.0
            )
        }
        return out
    }

    /** type: "movie" o "series"; id: "tt123" o "tt123:1:2". */
    suspend fun streams(a: Addon, type: String, id: String): List<StreamOption> {
        val o = JSONObject(Net.get("${a.baseUrl}/stream/$type/$id.json"))
        val out = ArrayList<StreamOption>()
        (o.optJSONArray("streams") ?: JSONArray()).forEachObj { s ->
            val name = s.optString("name").replace("\n", " ")
            val title = s.optString("title").ifBlank { s.optString("description") }
            val url = s.optString("url").ifBlank { null }
            val hash = s.optString("infoHash").ifBlank { null }
            if (url != null || hash != null) {
                out += StreamOption(
                    addon = a.name,
                    title = listOf(name, title).filter { it.isNotBlank() }.joinToString(" · "),
                    url = url, infoHash = hash,
                    fileIdx = if (s.has("fileIdx")) s.optInt("fileIdx") else null
                )
            }
        }
        return out
    }
}
