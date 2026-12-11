package com.cinemapr.dannytv.data

import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** OMDb: notas de IMDb, Rotten Tomatoes y Metacritic (clave gratis, 1,000 consultas al día). */
class Omdb(private val prefs: Prefs) {
    private val cache = ConcurrentHashMap<String, String>()
    val enabled: Boolean get() = prefs.omdbKey.isNotBlank()

    /** "⭐ IMDb 8.1 · 🍅 94% · Ⓜ 74 · PG-13"; null si no hay datos. */
    suspend fun ratings(imdb: String): String? {
        cache[imdb]?.let { return it.ifBlank { null } }
        val o = JSONObject(Net.get("https://www.omdbapi.com/?apikey=${prefs.omdbKey}&i=$imdb"))
        if (o.optString("Response") == "False") throw IllegalStateException(o.optString("Error", "Sin datos"))
        val parts = ArrayList<String>()
        o.optString("imdbRating").takeIf { it.isNotBlank() && it != "N/A" }?.let { parts += "⭐ IMDb $it" }
        val ratings = o.optJSONArray("Ratings")
        if (ratings != null) {
            for (i in 0 until ratings.length()) {
                val r = ratings.optJSONObject(i) ?: continue
                val v = r.optString("Value")
                when (r.optString("Source")) {
                    "Rotten Tomatoes" -> parts += "🍅 $v"
                    "Metacritic" -> parts += "Ⓜ ${v.substringBefore('/')}"
                }
            }
        }
        o.optString("Rated").takeIf { it.isNotBlank() && it != "N/A" && it != "Not Rated" }?.let { parts += it }
        val text = parts.joinToString(" · ")
        cache[imdb] = text
        return text.ifBlank { null }
    }

    /** Prueba la clave con una película conocida. */
    suspend fun test(): String = ratings("tt0133093") ?: "Sin datos"
}
