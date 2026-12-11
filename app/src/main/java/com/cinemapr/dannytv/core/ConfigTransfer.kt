package com.cinemapr.dannytv.core

import com.cinemapr.dannytv.data.Addon
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.PluginPack
import com.cinemapr.dannytv.data.Source
import org.json.JSONArray
import org.json.JSONObject

/** Exporta / importa listas, addons, cuentas y ajustes entre equipos. */
object ConfigTransfer {
    private val strings = listOf(
        "tmdb_key", "omdb_key", "lang", "rd_token", "rd_refresh", "rd_cid", "rd_secret", "torbox_key",
        "debrid_pref", "buffer", "aspect", "ua", "link_lang", "epg_url"
    )
    private val bools = listOf("resume", "ext_player", "auto_update", "pl_match", "pl_adult", "pl_zap", "pl_catalogs", "hide_incompat", "auto_next", "auto_skip", "epg_on", "notify_rel")

    fun export(p: Prefs): String {
        val o = JSONObject().put("app", "CinemaPR").put("v", 1)
        o.put("sources", JSONArray().also { a -> p.sources.forEach { a.put(it.toJson()) } })
        o.put("addons", JSONArray().also { a -> p.addons.forEach { a.put(it.toJson()) } })
        o.put("plugins", JSONArray().also { a -> p.plugins.forEach { a.put(it.toJson()) } })
        o.put("favorites", JSONArray().also { a -> p.favorites.forEach { a.put(it.toJson()) } })
        o.put("follows", JSONArray().also { a -> p.follows.forEach { a.put(it.toJson()) } })
        val s = JSONObject()
        strings.forEach { k -> s.put(k, p.str(k)) }
        val b = JSONObject()
        bools.forEach { k -> if (p.has(k)) b.put(k, p.bool(k, false)) }
        o.put("settings", s).put("flags", b)
        return o.toString()
    }

    /** Devuelve un resumen de lo importado. */
    fun import(p: Prefs, json: String): String {
        val o = JSONObject(json)
        if (o.optString("app") != "CinemaPR") throw IllegalArgumentException("No es una configuración de CinemaPR")
        fun <T> arr(name: String, f: (JSONObject) -> T): List<T> {
            val a = o.optJSONArray(name) ?: JSONArray()
            val out = ArrayList<T>()
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { runCatching { f(it) }.getOrNull()?.let(out::add) }
            return out
        }
        val sources = arr("sources") { Source.fromJson(it) }
        val addons = arr("addons") { Addon.fromJson(it) }
        val plugins = arr("plugins") { PluginPack.fromJson(it) }
        val favs = arr("favorites") { Item.fromJson(it) }
        val follows = arr("follows") { Item.fromJson(it) }
        p.follows = (follows + p.follows).distinctBy { it.key }

        p.sources = (p.sources + sources).distinctBy { listOf(it.type, it.url.trim(), it.user, it.mac) }
        p.addons = (p.addons + addons).distinctBy { it.manifestUrl }
        p.plugins = (p.plugins + plugins).distinctBy { it.url }
        p.favorites = (favs + p.favorites).distinctBy { it.key }

        val s = o.optJSONObject("settings") ?: JSONObject()
        strings.forEach { k -> s.optString(k).takeIf { it.isNotBlank() }?.let { p.putStr(k, it) } }
        val b = o.optJSONObject("flags") ?: JSONObject()
        bools.forEach { k -> if (b.has(k)) p.putBool(k, b.optBoolean(k)) }

        return "${sources.size} listas, ${addons.size} addons, ${favs.size} favoritos y tus cuentas"
    }
}
