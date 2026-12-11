package com.cinemapr.dannytv.player

import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.data.StreamClassifier
import com.cinemapr.dannytv.data.StreamOption
import com.cinemapr.dannytv.data.Stremio
import com.cinemapr.dannytv.ui.toItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Calendar

/** Episodio que se está viendo desde la ficha de TMDB (enlaces de addons). */
data class EpisodeCtx(val meta: Meta, val imdb: String, val season: Int, val episode: Int)

data class NextResult(val item: Item, val url: String, val ctx: EpisodeCtx, val fallbacks: List<StreamOption>)

object AutoNext {
    /** Cuántos episodios seguidos empiezan solos antes de preguntar «¿Sigues viendo?»: 3; de madrugada, 1. */
    fun threshold(): Int {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (h in 1..5) 1 else 3
    }

    private suspend fun nextNumbers(c: EpisodeCtx): Pair<Int, Int>? {
        val repo = DannyApp.repo
        val tid = c.meta.tmdbId ?: return c.season to c.episode + 1
        if (!repo.tmdb.enabled) return c.season to c.episode + 1
        val eps = runCatching { repo.tmdb.episodes(tid, c.season) }.getOrElse { emptyList() }
        if (eps.isEmpty() || eps.any { it.number == c.episode + 1 }) return c.season to c.episode + 1
        val seasons = runCatching { repo.tmdb.seasons(tid) }.getOrElse { emptyList() }
        return if (seasons.any { it.number == c.season + 1 }) (c.season + 1) to 1 else null
    }

    /** Busca y prepara el siguiente episodio; null si no hay o ningún enlace funcionó. */
    suspend fun find(c: EpisodeCtx, onStatus: (String) -> Unit): NextResult? {
        val prefs = DannyApp.prefs
        val repo = DannyApp.repo
        val (s, e) = nextNumbers(c) ?: return null
        onStatus("Buscando T$s E$e…")
        val sid = "${c.imdb}:$s:$e"
        val addons = prefs.addons.filter { it.enabled && it.hasStreams && (it.types.isEmpty() || it.types.contains("series")) }
        val all = coroutineScope {
            addons.map { a -> async { runCatching { Stremio.streams(a, "series", sid) }.getOrElse { emptyList() } } }.awaitAll()
        }.flatten()
        val ranked = StreamClassifier.rank(all, prefs.linkLanguage).filter { it.second.compatible }.map { it.first }
        for ((i, opt) in ranked.take(4).withIndex()) {
            try {
                val url = repo.resolveStream(opt, onStatus)
                val nc = c.copy(season = s, episode = e)
                return NextResult(c.meta.toItem(s, e), url, nc, ranked.drop(i + 1).take(8))
            } catch (ex: Exception) {
                onStatus("Ese enlace no sirvió, probando otro…")
            }
        }
        return null
    }
}
