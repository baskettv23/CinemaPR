package com.cinemapr.dannytv.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SourceType { M3U, XTREAM, MAC }

data class Source(
    val id: String = UUID.randomUUID().toString(),
    val type: SourceType,
    val name: String,
    val url: String,
    val user: String = "",
    val pass: String = "",
    val mac: String = "",
    val pluginId: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("type", type.name).put("name", name).put("url", url)
        .put("user", user).put("pass", pass).put("mac", mac).put("plugin", pluginId)

    companion object {
        fun fromJson(o: JSONObject) = Source(
            id = o.optString("id"),
            type = SourceType.valueOf(o.optString("type", "M3U")),
            name = o.optString("name"),
            url = o.optString("url"),
            user = o.optString("user"),
            pass = o.optString("pass"),
            mac = o.optString("mac"),
            pluginId = o.optString("plugin")
        )
    }
}

enum class Kind { LIVE, MOVIE, SERIES }

/**
 * Elemento reproducible o navegable.
 * url: enlace directo, "mac:<cmd>" (portal MAC), "xseries:<id>" (serie Xtream)
 * o "tmdb:<movie|tv>:<id>" (ficha TMDB).
 */
data class Item(
    val id: String,
    val title: String,
    val poster: String?,
    val group: String,
    val url: String,
    val kind: Kind,
    val sourceId: String = "",
    val backdrop: String? = null,
    val overview: String = "",
    val epgId: String = ""
) {
    val key: String get() = "$sourceId|$url"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("poster", poster ?: "").put("group", group)
        .put("url", url).put("kind", kind.name).put("source", sourceId)
        .put("backdrop", backdrop ?: "").put("overview", overview).put("epg", epgId)

    companion object {
        fun fromJson(o: JSONObject) = Item(
            id = o.optString("id"),
            title = o.optString("title"),
            poster = o.optString("poster").ifBlank { null },
            group = o.optString("group"),
            url = o.optString("url"),
            kind = Kind.valueOf(o.optString("kind", "LIVE")),
            sourceId = o.optString("source"),
            backdrop = o.optString("backdrop").ifBlank { null },
            overview = o.optString("overview"),
            epgId = o.optString("epg")
        )
    }
}

data class HistoryEntry(val item: Item, val position: Long, val duration: Long, val time: Long) {
    val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    fun toJson(): JSONObject = JSONObject()
        .put("item", item.toJson()).put("pos", position).put("dur", duration).put("time", time)

    companion object {
        fun fromJson(o: JSONObject) = HistoryEntry(
            Item.fromJson(o.getJSONObject("item")),
            o.optLong("pos"), o.optLong("dur"), o.optLong("time")
        )
    }
}

data class AddonCatalog(val type: String, val id: String, val name: String)

data class Addon(
    val manifestUrl: String,
    val id: String,
    val name: String,
    val description: String,
    val logo: String?,
    val types: List<String>,
    val resources: List<String>,
    val catalogs: List<AddonCatalog>,
    val enabled: Boolean = true,
    val pluginId: String = ""
) {
    val baseUrl: String get() = manifestUrl.substringBeforeLast("/manifest.json").trimEnd('/')
    val hasStreams: Boolean get() = resources.contains("stream")

    fun toJson(): JSONObject {
        val cats = JSONArray()
        catalogs.forEach { cats.put(JSONObject().put("type", it.type).put("id", it.id).put("name", it.name)) }
        return JSONObject()
            .put("url", manifestUrl).put("id", id).put("name", name).put("desc", description)
            .put("logo", logo ?: "").put("types", JSONArray(types)).put("res", JSONArray(resources))
            .put("cats", cats).put("enabled", enabled).put("plugin", pluginId)
    }

    companion object {
        fun fromJson(o: JSONObject): Addon {
            val cats = ArrayList<AddonCatalog>()
            val ca = o.optJSONArray("cats") ?: JSONArray()
            for (i in 0 until ca.length()) {
                val c = ca.getJSONObject(i)
                cats += AddonCatalog(c.optString("type"), c.optString("id"), c.optString("name"))
            }
            return Addon(
                manifestUrl = o.optString("url"),
                id = o.optString("id"),
                name = o.optString("name"),
                description = o.optString("desc"),
                logo = o.optString("logo").ifBlank { null },
                types = o.optJSONArray("types").strings(),
                resources = o.optJSONArray("res").strings(),
                catalogs = cats,
                enabled = o.optBoolean("enabled", true),
                pluginId = o.optString("plugin")
            )
        }
    }
}

data class PluginPack(val id: String, val name: String, val version: String, val author: String, val url: String) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("version", version).put("author", author).put("url", url)

    companion object {
        fun fromJson(o: JSONObject) = PluginPack(
            o.optString("id"), o.optString("name"), o.optString("version"),
            o.optString("author"), o.optString("url")
        )
    }
}

/** Ficha de película o serie (TMDB o addon). */
data class Meta(
    val type: String, // "movie" o "tv"
    val tmdbId: Int?,
    val imdbId: String?,
    val title: String,
    val overview: String,
    val poster: String?,
    val backdrop: String?,
    val year: String,
    val rating: Double,
    val date: String = "" // fecha de estreno (yyyy-MM-dd)
)

data class StreamOption(
    val addon: String,
    val title: String,
    val url: String?,
    val infoHash: String?,
    val fileIdx: Int?
)

fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>()
    for (i in 0 until length()) {
        val v = opt(i)
        when (v) {
            is String -> out += v
            is JSONObject -> v.optString("name").takeIf { it.isNotBlank() }?.let { out += it }
        }
    }
    return out
}

/** Perfil de la casa (estilo Netflix): avatar, color, infantil y PIN. */
data class Profile(
    val id: String,
    val name: String,
    val avatar: String,
    val color: Int,
    val kids: Boolean = false,
    val pin: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("avatar", avatar).put("color", color).put("kids", kids).put("pin", pin)

    companion object {
        fun main() = Profile("main", "Danny", "🐍", 0)
        fun fromJson(o: JSONObject) = Profile(
            o.optString("id"), o.optString("name"), o.optString("avatar", "🙂"),
            o.optInt("color"), o.optBoolean("kids"), o.optString("pin")
        )
    }
}
