package com.cinemapr.dannytv.core

import android.content.Context
import com.cinemapr.dannytv.data.Addon
import com.cinemapr.dannytv.data.HistoryEntry
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.PluginPack
import com.cinemapr.dannytv.data.Source
import org.json.JSONArray

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("dannytv", Context.MODE_PRIVATE)

    fun has(k: String): Boolean = sp.contains(k)
    fun str(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun putStr(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun bool(k: String, d: Boolean): Boolean = sp.getBoolean(k, d)
    fun putBool(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    fun long(k: String, d: Long = 0L): Long = sp.getLong(k, d)
    fun putLong(k: String, v: Long) = sp.edit().putLong(k, v).apply()

    private fun <T> list(k: String, parse: (org.json.JSONObject) -> T?): List<T> {
        val arr = runCatching { JSONArray(str(k, "[]")) }.getOrElse { JSONArray() }
        val out = ArrayList<T>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            runCatching { parse(o) }.getOrNull()?.let { out.add(it) }
        }
        return out
    }

    private fun <T> saveList(k: String, items: List<T>, enc: (T) -> org.json.JSONObject) {
        val arr = JSONArray()
        items.forEach { arr.put(enc(it)) }
        putStr(k, arr.toString())
    }

    var sources: List<Source>
        get() = list("sources") { Source.fromJson(it) }
        set(v) = saveList("sources", v) { it.toJson() }

    var addons: List<Addon>
        get() = list("addons") { Addon.fromJson(it) }
        set(v) = saveList("addons", v) { it.toJson() }

    var plugins: List<PluginPack>
        get() = list("plugins") { PluginPack.fromJson(it) }
        set(v) = saveList("plugins", v) { it.toJson() }

    var favorites: List<Item>
        get() = list("favorites") { Item.fromJson(it) }
        set(v) = saveList("favorites", v) { it.toJson() }

    var follows: List<Item>
        get() = list("follows") { Item.fromJson(it) }
        set(v) = saveList("follows", v) { it.toJson() }

    var history: List<HistoryEntry>
        get() = list("history") { HistoryEntry.fromJson(it) }
        set(v) = saveList("history", v.take(60)) { it.toJson() }

    // TMDB
    var tmdbKey: String
        get() = str("tmdb_key")
        set(v) = putStr("tmdb_key", v.trim())
    var omdbKey: String
        get() = str("omdb_key")
        set(v) = putStr("omdb_key", v.trim())
    var language: String
        get() = str("lang", "es-ES")
        set(v) = putStr("lang", v)

    // Debrid
    var rdToken: String
        get() = str("rd_token")
        set(v) = putStr("rd_token", v.trim())
    var rdRefresh: String
        get() = str("rd_refresh")
        set(v) = putStr("rd_refresh", v)
    var rdClientId: String
        get() = str("rd_cid")
        set(v) = putStr("rd_cid", v)
    var rdClientSecret: String
        get() = str("rd_secret")
        set(v) = putStr("rd_secret", v)
    var torboxKey: String
        get() = str("torbox_key")
        set(v) = putStr("torbox_key", v.trim())
    var debridPreferred: String
        get() = str("debrid_pref", "rd")
        set(v) = putStr("debrid_pref", v)

    // Reproductor
    var buffer: String
        get() = str("buffer", "normal")
        set(v) = putStr("buffer", v)
    var aspect: String
        get() = str("aspect", "fit")
        set(v) = putStr("aspect", v)
    var userAgent: String
        get() = str("ua", Const.UA)
        set(v) = putStr("ua", v.ifBlank { Const.UA })
    var externalPlayer: Boolean
        get() = bool("ext_player", false)
        set(v) = putBool("ext_player", v)
    var resume: Boolean
        get() = bool("resume", true)
        set(v) = putBool("resume", v)
    var linkLanguage: String
        get() = str("link_lang", "latino")
        set(v) = putStr("link_lang", v)
    var hideIncompatible: Boolean
        get() = bool("hide_incompat", true)
        set(v) = putBool("hide_incompat", v)
    var autoNext: Boolean
        get() = bool("auto_next", true)
        set(v) = putBool("auto_next", v)
    var autoSkip: Boolean
        get() = bool("auto_skip", true)
        set(v) = putBool("auto_skip", v)
    var autoUpdate: Boolean
        get() = bool("auto_update", true)
        set(v) = putBool("auto_update", v)

    // Plugins internos
    var pluginIptvMatch: Boolean
        get() = bool("pl_match", true)
        set(v) = putBool("pl_match", v)
    var pluginHideAdult: Boolean
        get() = bool("pl_adult", true)
        set(v) = putBool("pl_adult", v)
    var pluginZapping: Boolean
        get() = bool("pl_zap", true)
        set(v) = putBool("pl_zap", v)
    var pluginAddonCatalogs: Boolean
        get() = bool("pl_catalogs", true)
        set(v) = putBool("pl_catalogs", v)
}
