package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Cliente para portales MAC (Stalker / Ministra). */
class StalkerClient(private val s: Source) {
    private val portal = s.url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
    private val endpoint: String = when {
        portal.endsWith(".php") -> portal
        portal.contains("stalker_portal") -> portal.substringBefore("stalker_portal") + "stalker_portal/server/load.php"
        else -> portal.removeSuffix("/c") + "/portal.php"
    }
    private val mac = s.mac.trim().uppercase()
    private var token = ""

    private fun headers(): Map<String, String> {
        val h = mutableMapOf(
            "User-Agent" to "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3",
            "X-User-Agent" to "Model: MAG250; Link: WiFi",
            "Cookie" to "mac=$mac; stb_lang=es; timezone=America/Puerto_Rico",
            "Referer" to "${portal.removeSuffix("/c")}/c/"
        )
        if (token.isNotBlank()) h["Authorization"] = "Bearer $token"
        return h
    }

    private suspend fun call(params: String): JSONObject {
        if (token.isBlank() && !params.contains("handshake")) handshake()
        return JSONObject(Net.get("$endpoint?$params&JsHttpRequest=1-xml", headers()))
    }

    suspend fun handshake() {
        val r = JSONObject(Net.get("$endpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml", headers()))
        token = r.getJSONObject("js").getString("token")
        runCatching { call("type=stb&action=get_profile&hd=1&sn=&stb_type=MAG250&device_id=&device_id2=&signature=") }
    }

    private suspend fun genres(params: String): Map<String, String> {
        val js = call(params).opt("js")
        val map = HashMap<String, String>()
        if (js is JSONArray) js.forEachObj { map[it.optString("id")] = it.optString("title") }
        return map
    }

    suspend fun loadAll(): List<Item> {
        handshake()
        val out = ArrayList<Item>()
        val g = genres("type=itv&action=get_genres")
        val chans = call("type=itv&action=get_all_channels").optJSONObject("js")?.optJSONArray("data") ?: JSONArray()
        chans.forEachObj { o ->
            out += Item(
                id = "${s.id}-c${o.optString("id")}", title = o.optString("name"),
                poster = o.optString("logo").ifBlank { null },
                group = g[o.optString("tv_genre_id")] ?: "En vivo",
                url = "mac:itv:" + o.optString("cmd"), kind = Kind.LIVE, sourceId = s.id
            )
        }
        runCatching {
            val vc = genres("type=vod&action=get_categories")
            for ((catId, catName) in vc.entries.take(20)) {
                val data = call("type=vod&action=get_ordered_list&category=$catId&p=1&sortby=added")
                    .optJSONObject("js")?.optJSONArray("data") ?: continue
                data.forEachObj { o ->
                    val isSeries = o.optString("is_series") == "1"
                    out += Item(
                        id = "${s.id}-v${o.optString("id")}", title = o.optString("name"),
                        poster = o.optString("screenshot_uri").ifBlank { null },
                        group = catName, url = "mac:vod:" + o.optString("cmd"),
                        kind = if (isSeries) Kind.SERIES else Kind.MOVIE, sourceId = s.id,
                        overview = o.optString("description")
                    )
                }
            }
        }
        return out
    }

    /** cmd viene como "itv:<cmd>" o "vod:<cmd>". */
    suspend fun createLink(typedCmd: String): String {
        val type = typedCmd.substringBefore(':')
        val cmd = typedCmd.substringAfter(':')
        val enc = URLEncoder.encode(cmd, "UTF-8")
        val js = call("type=$type&action=create_link&cmd=$enc&series=&forced_storage=0&disable_ad=0&download=0")
            .getJSONObject("js")
        return js.optString("cmd").substringAfter(' ').trim().ifBlank { cmd.substringAfter(' ').trim() }
    }
}
