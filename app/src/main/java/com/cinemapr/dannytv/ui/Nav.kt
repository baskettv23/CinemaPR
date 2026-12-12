package com.cinemapr.dannytv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.player.Launcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface Route {
    data object Tabs : Route
    data object Search : Route
    data object Releases : Route
    data object Profiles : Route
    data class Collection(val id: Int, val title: String) : Route
    data class Guide(val title: String, val items: List<Item>) : Route
    data class Details(val meta: Meta) : Route
    data class IptvSeries(val item: Item) : Route
    data class Group(val title: String, val items: List<Item>) : Route
    data class Settings(val section: String = "") : Route
    data class MetaGrid(val title: String, val path: String) : Route
}

class Nav {
    val stack = mutableStateListOf<Route>(Route.Tabs)
    var tab by mutableStateOf(0)
    val current: Route get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun back(): Boolean {
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        if (tab != 0) { tab = 0; return true }
        return false
    }
}

object UiBus {
    var busy by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
}

fun Meta.toItem(season: Int? = null, episode: Int? = null): Item {
    val ep = if (season != null && episode != null) ":$season:$episode" else ""
    val label = if (season != null && episode != null) "$title · T$season E$episode" else title
    return Item(
        id = "meta-$type-${tmdbId ?: imdbId}$ep",
        title = label,
        poster = poster,
        group = if (type == "movie") "Películas" else "Series",
        url = "tmdb:$type:${tmdbId ?: ""}:${imdbId ?: ""}$ep",
        kind = if (type == "movie") Kind.MOVIE else Kind.SERIES,
        sourceId = "meta",
        backdrop = backdrop,
        overview = overview
    )
}

fun Item.toMeta(): Meta {
    val parts = url.removePrefix("tmdb:").split(":")
    return Meta(
        type = parts.getOrNull(0) ?: "movie",
        tmdbId = parts.getOrNull(1)?.toIntOrNull(),
        imdbId = parts.getOrNull(2)?.ifBlank { null },
        title = title.substringBefore(" · T"),
        overview = overview,
        poster = poster,
        backdrop = backdrop,
        year = "",
        rating = 0.0
    )
}

fun play(ctx: Context, scope: CoroutineScope, item: Item, queue: List<Item> = listOf(item)) {
    scope.launch {
        UiBus.busy = "Abriendo ${item.title}…"
        try {
            val url = DannyApp.repo.resolve(item)
            Launcher.play(ctx, item, url, queue)
        } catch (e: Exception) {
            UiBus.message = "No se pudo abrir: ${e.message}"
        } finally {
            UiBus.busy = null
        }
    }
}

fun open(ctx: Context, scope: CoroutineScope, nav: Nav, item: Item, queue: List<Item> = listOf(item)) {
    when {
        item.url.startsWith("tmdb:") -> nav.go(Route.Details(item.toMeta()))
        item.url.startsWith("xseries:") -> nav.go(Route.IptvSeries(item))
        else -> play(ctx, scope, item, queue)
    }
}
