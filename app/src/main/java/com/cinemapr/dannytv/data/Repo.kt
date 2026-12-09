package com.cinemapr.dannytv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import com.cinemapr.dannytv.debrid.RealDebrid
import com.cinemapr.dannytv.debrid.TorBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class Repo(val prefs: Prefs) {
    val tmdb = Tmdb(prefs)
    val rd = RealDebrid(prefs)
    val torbox = TorBox(prefs)

    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var favorites by mutableStateOf(prefs.favorites)
        private set
    var history by mutableStateOf(prefs.history)
        private set
    var version by mutableStateOf(0)
        private set

    private val stalkers = HashMap<String, StalkerClient>()
    private val adultWords = listOf("xxx", "adult", "+18", "18+", "porn")

    fun visible(kind: Kind): List<Item> {
        val list = items.filter { it.kind == kind }
        return if (prefs.pluginHideAdult) list.filter { i -> adultWords.none { i.group.lowercase().contains(it) } } else list
    }

    fun grouped(kind: Kind): List<Pair<String, List<Item>>> =
        visible(kind).groupBy { it.group }.toList()

    suspend fun reload() {
        loading = true
        error = null
        val all = ArrayList<Item>()
        val errs = ArrayList<String>()
        for (s in prefs.sources) {
            try {
                all += load(s)
            } catch (e: Exception) {
                errs += "${s.name}: ${e.message}"
            }
        }
        items = all
        error = errs.joinToString("\n").ifBlank { null }
        loading = false
        version++
    }

    private suspend fun load(s: Source): List<Item> = withContext(Dispatchers.Default) {
        when (s.type) {
            SourceType.M3U -> M3UParser.parse(Net.get(s.url.trim()), s.id)
            SourceType.XTREAM -> XtreamClient(s).loadAll()
            SourceType.MAC -> StalkerClient(s).also { stalkers[s.id] = it }.loadAll()
        }
    }

    fun source(id: String): Source? = prefs.sources.firstOrNull { it.id == id }

    /** Convierte el item en un enlace que ExoPlayer pueda reproducir. */
    suspend fun resolve(item: Item): String {
        if (!item.url.startsWith("mac:")) return item.url
        val s = source(item.sourceId) ?: throw IOException("Portal MAC no encontrado")
        val client = stalkers.getOrPut(s.id) { StalkerClient(s) }
        return client.createLink(item.url.removePrefix("mac:"))
    }

    suspend fun episodes(item: Item): Map<String, List<Item>> {
        val s = source(item.sourceId) ?: return emptyMap()
        return XtreamClient(s).episodes(item.url.removePrefix("xseries:"))
    }

    suspend fun resolveStream(opt: StreamOption, onStatus: (String) -> Unit): String {
        opt.url?.let { return it }
        val hash = opt.infoHash ?: throw IOException("Enlace sin datos")
        val useTb = (prefs.debridPreferred == "torbox" && torbox.enabled) || (!rd.enabled && torbox.enabled)
        return when {
            useTb -> torbox.resolve(hash, opt.fileIdx, onStatus)
            rd.enabled -> rd.resolve(hash, opt.fileIdx, onStatus)
            else -> throw IOException("Este enlace es torrent. Conecta Real-Debrid o TorBox en Ajustes.")
        }
    }

    /** Busca en las listas IPTV títulos que coincidan (plugin "Coincidencias IPTV"). */
    fun matches(title: String, kind: Kind): List<Item> {
        val t = norm(title)
        if (t.length < 3) return emptyList()
        return items.asSequence().filter { it.kind == kind && norm(it.title).contains(t) }.take(10).toList()
    }

    fun search(q: String): List<Item> {
        val t = norm(q)
        if (t.isBlank()) return emptyList()
        return items.asSequence().filter { norm(it.title).contains(t) }.take(120).toList()
    }

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    // ----- Mi lista e historial -----
    fun isFavorite(item: Item) = favorites.any { it.key == item.key }

    fun toggleFavorite(item: Item) {
        val list = if (isFavorite(item)) favorites.filterNot { it.key == item.key } else listOf(item) + favorites
        prefs.favorites = list
        favorites = list
    }

    fun savePosition(item: Item, pos: Long, dur: Long) {
        val rest = history.filterNot { it.item.key == item.key }
        val finished = dur > 0 && pos > dur * 0.95
        val list = if (finished) rest else listOf(HistoryEntry(item, pos, dur, System.currentTimeMillis())) + rest
        prefs.history = list
        history = list.take(60)
    }

    fun positionOf(key: String): Long = history.firstOrNull { it.item.key == key }?.position ?: 0L

    fun clearHistory() {
        prefs.history = emptyList()
        history = emptyList()
    }

    fun touch() { version++ }
}
