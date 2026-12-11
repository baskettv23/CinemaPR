package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.TileRow

@Composable
fun CatalogScreen(nav: Nav, kind: Kind) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isMovie = kind == Kind.MOVIE
    var mode by rememberSaveable(kind) { mutableStateOf(if (repo.visible(kind).isEmpty() && repo.tmdb.enabled) 1 else 0) }
    val rows = remember(kind) { mutableStateListOf<Triple<String, String, List<Meta>>>() }

    LaunchedEffect(kind, mode) {
        if (mode == 1 && rows.isEmpty() && repo.tmdb.enabled) {
            val paths = if (isMovie) listOf(
                "Populares" to "movie/popular", "En cines" to "movie/now_playing",
                "Tendencia hoy" to "trending/movie/day", "Mejor valoradas" to "movie/top_rated",
                "Próximamente" to "movie/upcoming"
            ) else listOf(
                "Populares" to "tv/popular", "Tendencia hoy" to "trending/tv/day",
                "En emisión" to "tv/on_the_air", "Mejor valoradas" to "tv/top_rated"
            )
            val type = if (isMovie) "movie" else "tv"
            val genres = (if (isMovie) com.cinemapr.dannytv.data.Tmdb.movie else com.cinemapr.dannytv.data.Tmdb.tv)
                .map { (id, n) -> n to "discover/$type?with_genres=$id&sort_by=popularity.desc&vote_count.gte=50" }
            for ((n, p) in paths + genres) {
                runCatching { repo.tmdb.list(p, pages = 2) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { rows += Triple(n, p, it) }
            }
        }
    }

    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
    MainHeader(nav)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Mis listas IPTV", mode == 0) { mode = 0 }
                Chip("Descubrir (TMDB)", mode == 1) { mode = 1 }
            }
        }
        if (mode == 0) {
            if (repo.loading) item { Loading() }
            val groups = repo.grouped(kind)
            if (groups.isEmpty() && !repo.loading) item {
                EmptyState(
                    if (isMovie) "No hay películas en tus listas." else "No hay series en tus listas.",
                    "Agregar lista"
                ) { nav.go(Route.Settings("sources")) }
            }
            groups.forEach { (g, list) ->
                item {
                    androidx.compose.foundation.layout.Column {
                        TileRow("$g (${list.size})", iptvTiles(list.take(40), ctx, scope, nav))
                        if (list.size > 40) {
                            NeonButton("Ver las ${list.size}", Modifier.padding(start = 16.dp, top = 6.dp), secondary = true) {
                                nav.go(Route.Group(g, list))
                            }
                        }
                    }
                }
            }
        } else {
            if (!repo.tmdb.enabled) item {
                EmptyState("Agrega tu clave de TMDB para descubrir contenido.", "Configurar TMDB") {
                    nav.go(Route.Settings("tmdb"))
                }
            } else if (rows.isEmpty()) item { Loading() }
            rows.forEach { (n, p, list) -> item { TileRow(n, list.map { it.tile(nav) }) { nav.go(Route.MetaGrid(n, p)) } } }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    }
}

@Composable
fun GroupScreen(nav: Nav, title: String, items: List<com.cinemapr.dannytv.data.Item>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        BackHeader(nav, title)
        ItemGrid(items, wide = items.firstOrNull()?.kind == Kind.LIVE) {
            com.cinemapr.dannytv.ui.open(ctx, scope, nav, it, items)
        }
    }
}
