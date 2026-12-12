package com.cinemapr.dannytv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import com.cinemapr.dannytv.debrid.RealDebrid
import com.cinemapr.dannytv.debrid.TorBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class Repo(val prefs: Prefs) {
    val tmdb = Tmdb(prefs)
    val omdb = Omdb(prefs)
    val collections = CollectionsRepo(prefs, tmdb)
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
    var follows by mutableStateOf(prefs.follows)
        private set
    /** Perfil actual (estado para que la cabecera cambie al momento). */
    var profile by mutableStateOf(prefs.profile)
        private set
    var version by mutableStateOf(0)
        private set

    private val stalkers = java.util.concurrent.ConcurrentHashMap<String, StalkerClient>()
    private val adultWords = listOf("xxx", "adult", "+18", "18+", "porn")

    /** Ámbito de toda la app: la carga sigue aunque cambies de pantalla. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reloadJob: Job? = null

    /** Guía de programación (null mientras no hay). */
    var epg by mutableStateOf<EpgData?>(null)
        private set
    var epgLoading by mutableStateOf(false)
        private set
    private val epgUrls = java.util.concurrent.ConcurrentHashMap<String, String>()

    // Listas ya separadas y agrupadas (se calculan una vez, no en cada pantalla)
    private var index by mutableStateOf(Index())

    private class Index(
        val live: List<Item> = emptyList(),
        val movies: List<Item> = emptyList(),
        val series: List<Item> = emptyList(),
        val liveGroups: List<Pair<String, List<Item>>> = emptyList(),
        val movieGroups: List<Pair<String, List<Item>>> = emptyList(),
        val seriesGroups: List<Pair<String, List<Item>>> = emptyList()
    )

    fun visible(kind: Kind): List<Item> = when (kind) {
        Kind.LIVE -> index.live
        Kind.MOVIE -> index.movies
        Kind.SERIES -> index.series
    }

    fun grouped(kind: Kind): List<Pair<String, List<Item>>> = when (kind) {
        Kind.LIVE -> index.liveGroups
        Kind.MOVIE -> index.movieGroups
        Kind.SERIES -> index.seriesGroups
    }

    private suspend fun buildIndex(all: List<Item>): Index = withContext(Dispatchers.Default) {
        val hide = prefs.pluginHideAdult || prefs.profile.kids
        val adultGroups = HashMap<String, Boolean>()
        fun ok(i: Item) = !hide || !adultGroups.getOrPut(i.group) { adultWords.any { w -> i.group.lowercase().contains(w) } }
        val live = ArrayList<Item>()
        val movies = ArrayList<Item>()
        val series = ArrayList<Item>()
        for (i in all) {
            if (!ok(i)) continue
            when (i.kind) {
                Kind.LIVE -> live += i
                Kind.MOVIE -> movies += i
                Kind.SERIES -> series += i
            }
        }
        Index(
            live, movies, series,
            live.groupBy { it.group }.toList(),
            movies.groupBy { it.group }.toList(),
            series.groupBy { it.group }.toList()
        )
    }

    /** Recarga todas las listas en segundo plano (cancela una carga anterior). */
    fun reloadAsync() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            reload()
            loadEpg()
        }
    }

    /** Descarga la guía de cada lista (url-tvg de la M3U, xmltv.php de Xtream) y la extra de Ajustes. */
    suspend fun loadEpg() {
        if (!prefs.epgEnabled) { epg = null; return }
        val urls = (epgUrls.values + prefs.epgUrl.split(',', ' ', '\n').map { it.trim() })
            .filter { it.startsWith("http") }.distinct()
        if (urls.isEmpty()) return
        epgLoading = true
        try {
            val live = index.live
            epg = withContext(Dispatchers.IO) { EpgLoader.load(urls, live) }.takeIf { it.channels > 0 } ?: epg
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // sin guía: no pasa nada
        } finally {
            epgLoading = false
        }
    }

    suspend fun reload() {
        loading = true
        error = null
        val all = ArrayList<Item>()
        val errs = ArrayList<String>()
        try {
            for (s in prefs.sources) {
                try {
                    all += load(s)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: OutOfMemoryError) {
                    errs += "${s.name}: la lista es demasiado grande para la memoria de este equipo"
                } catch (e: Throwable) {
                    errs += "${s.name}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            items = all
            index = try { buildIndex(all) } catch (e: OutOfMemoryError) { Index() }
            withContext(Dispatchers.Default) { runCatching { ensureTitleIndex() } }
            error = errs.joinToString("\n").ifBlank { null }
            version++
        } finally {
            loading = false
        }
    }

    private suspend fun load(s: Source): List<Item> = when (s.type) {
        SourceType.M3U -> Net.stream(s.url.trim()) { r ->
            M3UParser.parse(r, s.id).also { M3UParser.lastEpgUrl?.let { u -> epgUrls[s.id] = u } }
        }
        SourceType.XTREAM -> XtreamClient(s).also { epgUrls[s.id] = it.epgUrl }.loadAll()
        SourceType.MAC -> withContext(Dispatchers.Default) { StalkerClient(s).also { stalkers[s.id] = it }.loadAll() }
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

    /** Títulos ya normalizados (se calculan una vez al cargar, en segundo plano). */
    @Volatile private var titleIndex: List<Pair<String, Item>> = emptyList()
    private var titleIndexFor: List<Item>? = null

    @Synchronized
    private fun ensureTitleIndex(): List<Pair<String, Item>> {
        val src = items
        if (titleIndexFor !== src) {
            titleIndex = src.map { norm(it.title) to it }
            titleIndexFor = src
        }
        return titleIndex
    }

    /** Busca en las listas IPTV títulos que coincidan (plugin "Coincidencias IPTV"). Fuera del hilo principal. */
    suspend fun matches(title: String, kind: Kind): List<Item> = withContext(Dispatchers.Default) {
        val t = norm(title)
        if (t.length < 3) return@withContext emptyList()
        ensureTitleIndex().asSequence().filter { it.second.kind == kind && it.first.contains(t) }.map { it.second }.take(10).toList()
    }

    suspend fun search(q: String): List<Item> = withContext(Dispatchers.Default) {
        val t = norm(q)
        if (t.isBlank()) return@withContext emptyList()
        ensureTitleIndex().asSequence().filter { it.first.contains(t) }.map { it.second }.take(120).toList()
    }

    private val rMarks = Regex("\\p{Mn}+")
    private val rOther = Regex("[^a-z0-9 ]")
    private val rSpaces = Regex("\\s+")

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(rMarks, "").replace(rOther, " ").replace(rSpaces, " ").trim()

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

    /** Próximo episodio (TMDB + hora y canal de TVmaze) o fecha de estreno de una película. */
    suspend fun releaseFor(base: Meta): ReleaseInfo {
        var info = if (tmdb.enabled) tmdb.release(base) else ReleaseInfo(base, null, "Sin fecha anunciada")
        if (info.meta.type == "tv") {
            val imdb = info.meta.imdbId ?: base.imdbId
                ?: if (tmdb.enabled) runCatching { tmdb.imdbId(info.meta) }.getOrNull() else null
            val maze = imdb?.let { runCatching { TvMaze.next(it) }.getOrNull() }
            if (maze != null && (info.date == null || info.date == maze.airdate)) {
                info = ReleaseInfo(
                    info.meta.copy(poster = info.meta.poster ?: maze.image, imdbId = imdb),
                    maze.airdate, "Próximo: " + maze.detail, maze.season
                )
            }
        }
        return info
    }

    /** Misma película/serie aunque una tenga solo el ID de TMDB y la otra solo el de IMDb. */
    private fun sameTitle(a: Item, b: Item): Boolean {
        if (a.key == b.key) return true
        val pa = a.url.removePrefix("tmdb:").split(":")
        val pb = b.url.removePrefix("tmdb:").split(":")
        if (pa.getOrNull(0) != pb.getOrNull(0)) return false
        val tmdb = pa.getOrNull(1).orEmpty()
        val imdb = pa.getOrNull(2).orEmpty()
        return (tmdb.isNotBlank() && tmdb == pb.getOrNull(1)) || (imdb.isNotBlank() && imdb == pb.getOrNull(2))
    }

    fun isFollowing(item: Item) = follows.any { sameTitle(it, item) }

    fun toggleFollow(item: Item) {
        val list = if (isFollowing(item)) follows.filterNot { sameTitle(it, item) } else listOf(item) + follows
        prefs.follows = list
        follows = list
    }

    /** Relee favoritos e historial (después de importar ajustes). */
    fun refreshLibrary() {
        profile = prefs.profile
        follows = prefs.follows
        favorites = prefs.favorites
        history = prefs.history
    }

    fun clearHistory() {
        prefs.history = emptyList()
        history = emptyList()
    }

    /** Vuelve a aplicar filtros (control parental) y refresca pantallas. */
    fun touch() {
        scope.launch {
            index = buildIndex(items)
            version++
        }
    }
}
