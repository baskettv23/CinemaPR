package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Plugins: paquetes JSON que instalan listas y addons de una vez.
 * Formato:
 * {
 *   "name": "Mi pack", "version": "1.0", "author": "Danny",
 *   "sources": [ {"type":"m3u","name":"Lista","url":"http://..."},
 *                {"type":"xtream","name":"X","url":"http://host:port","user":"u","pass":"p"},
 *                {"type":"mac","name":"Portal","url":"http://host/c/","mac":"00:1A:79:..."} ],
 *   "addons": [ "https://addon.example/manifest.json" ]
 * }
 */
object Plugins {
    data class Installed(val pack: PluginPack, val sources: List<Source>, val addons: List<Addon>)

    suspend fun fetch(url: String): Installed {
        val o = JSONObject(Net.get(url.trim()))
        val id = UUID.randomUUID().toString()
        val pack = PluginPack(id, o.optString("name", "Plugin"), o.optString("version", "1.0"),
            o.optString("author"), url.trim())
        val sources = ArrayList<Source>()
        (o.optJSONArray("sources") ?: JSONArray()).forEachObj { s ->
            val type = when (s.optString("type").lowercase()) {
                "xtream" -> SourceType.XTREAM
                "mac", "stalker" -> SourceType.MAC
                else -> SourceType.M3U
            }
            sources += Source(type = type, name = s.optString("name", pack.name), url = s.optString("url"),
                user = s.optString("user"), pass = s.optString("pass"), mac = s.optString("mac"), pluginId = id)
        }
        val addons = ArrayList<Addon>()
        o.optJSONArray("addons").strings().forEach { u ->
            runCatching { Stremio.install(u, id) }.getOrNull()?.let { addons += it }
        }
        return Installed(pack, sources, addons)
    }
}
