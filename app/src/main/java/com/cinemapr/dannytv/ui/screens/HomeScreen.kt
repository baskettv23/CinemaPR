package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.data.Stremio
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.Tile
import com.cinemapr.dannytv.ui.components.TileRow
import com.cinemapr.dannytv.ui.open
import com.cinemapr.dannytv.ui.theme.Bg
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Danger
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.TextDim
import com.cinemapr.dannytv.ui.toItem

fun Meta.tile(nav: Nav) = Tile(title, poster) { nav.go(Route.Details(this)) }

@Composable
fun HomeScreen(nav: Nav) {
    val repo = DannyApp.repo
    val prefs = DannyApp.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val metaRows = remember { mutableStateListOf<Triple<String, String?, List<Meta>>>() }
    var hero by remember { mutableStateOf<Meta?>(null) }

    LaunchedEffect(repo.version, prefs.tmdbKey) {
        metaRows.clear()
        if (repo.tmdb.enabled) {
            (if (prefs.profile.kids) listOf(
                "Caricaturas" to "discover/movie?with_genres=16&sort_by=popularity.desc&certification_country=US&certification.lte=PG",
                "Para toda la familia" to "discover/movie?with_genres=10751&sort_by=popularity.desc&certification_country=US&certification.lte=PG",
                "Series infantiles" to "discover/tv?with_genres=10762&sort_by=popularity.desc",
                "Series animadas" to "discover/tv?with_genres=16&sort_by=popularity.desc"
            ) else listOf(
                "Tendencias de la semana" to "trending/all/week",
                "Películas populares" to "movie/popular",
                "Series populares" to "tv/popular",
                "Estrenos en cines" to "movie/now_playing",
                "Lo mejor valorado" to "movie/top_rated",
                "Series mejor valoradas" to "tv/top_rated"
            )).forEach { (name, path) ->
                runCatching { repo.tmdb.list(path, pages = 2) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    metaRows += Triple(name, path, it)
                    if (hero == null) hero = it.firstOrNull { m -> m.backdrop != null }
                }
            }
        }
        if (prefs.pluginAddonCatalogs && !prefs.profile.kids) {
            var count = 0
            for (a in prefs.addons.filter { it.enabled }) {
                for (c in a.catalogs) {
                    if (count >= 6) break
                    runCatching { Stremio.catalog(a, c) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                        metaRows += Triple("${c.name} · ${a.name}", null, it)
                        count++
                        if (hero == null) hero = it.firstOrNull { m -> m.backdrop != null }
                    }
                }
            }
        }
    }

    val iptvHero = remember(repo.version) { repo.visible(Kind.MOVIE).firstOrNull { it.poster != null } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box {
                val h = hero
                when {
                    h != null -> Hero(
                        title = h.title, image = h.backdrop ?: h.poster,
                        info = listOfNotNull(h.year.ifBlank { null }, if (h.rating > 0) "★ %.1f".format(h.rating) else null,
                            if (h.type == "movie") "Película" else "Serie").joinToString("  ·  "),
                        overview = h.overview,
                        onPlay = { nav.go(Route.Details(h)) },
                        onList = { repo.toggleFavorite(h.toItem()) },
                        inList = repo.isFavorite(h.toItem())
                    )
                    iptvHero != null -> Hero(
                        title = iptvHero.title, image = iptvHero.poster, info = iptvHero.group, overview = iptvHero.overview,
                        onPlay = { open(ctx, scope, nav, iptvHero) },
                        onList = { repo.toggleFavorite(iptvHero) },
                        inList = repo.isFavorite(iptvHero)
                    )
                    else -> Spacer(Modifier.height(90.dp))
                }
                MainHeader(nav)
            }
        }

        if (repo.loading) item { Loading("Cargando tus listas…") }
        repo.error?.let { err ->
            item { Text(err, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(16.dp)) }
        }

        if (prefs.sources.isEmpty() && !repo.tmdb.enabled && prefs.addons.isEmpty()) {
            item { Welcome(nav) }
        }

        item {
            TileRow("Continuar viendo", repo.history.map { h ->
                Tile(h.item.title, h.item.poster, wide = h.item.kind == Kind.LIVE, progress = h.progress) {
                    open(ctx, scope, nav, h.item)
                }
            })
        }
        item {
            TileRow("Mi lista", repo.favorites.map { f ->
                Tile(f.title, f.poster, wide = f.kind == Kind.LIVE) { open(ctx, scope, nav, f, repo.favorites.filter { it.kind == f.kind }) }
            })
        }

        val live = repo.visible(Kind.LIVE)
        if (live.isNotEmpty()) item {
            TileRow("TV en vivo", live.take(25).map { c -> Tile(c.title, c.poster, wide = true, subtitle = c.group) { open(ctx, scope, nav, c, live) } })
        }

        metaRows.forEach { (name, path, list) ->
            item {
                TileRow(name, list.map { it.tile(nav) }, onMore = path?.let { p -> { nav.go(Route.MetaGrid(name, p)) } })
            }
        }

        repo.grouped(Kind.MOVIE).take(4).forEach { (g, list) ->
            item { TileRow("Películas · $g", iptvTiles(list.take(30), ctx, scope, nav)) }
        }
        repo.grouped(Kind.SERIES).take(3).forEach { (g, list) ->
            item { TileRow("Series · $g", iptvTiles(list.take(30), ctx, scope, nav)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

fun iptvTiles(list: List<Item>, ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, nav: Nav) =
    list.map { i -> Tile(i.title, i.poster, wide = i.kind == Kind.LIVE) { open(ctx, scope, nav, i, list) } }

@Composable
fun Hero(
    title: String, image: String?, info: String, overview: String,
    onPlay: () -> Unit, onList: () -> Unit, inList: Boolean
) {
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    Box(Modifier.fillMaxWidth().height(minOf(470, (screenH * 0.72f).toInt()).dp)) {
        if (image != null) AsyncImage(image, title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Bg.copy(alpha = 0.75f), 0.25f to Color.Transparent,
                    0.55f to Bg.copy(alpha = 0.35f), 1f to Bg
                )
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text(
                title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 32.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (info.isNotBlank()) Text(info, color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp))
            if (overview.isNotBlank()) Text(
                overview, color = TextDim, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NeonButton("▶  Ver ahora", onClick = onPlay)
                NeonButton(if (inList) "✓ En mi lista" else "+ Mi lista", secondary = true, onClick = onList)
            }
        }
    }
}

@Composable
private fun Welcome(nav: Nav) {
    Column(
        Modifier.padding(16.dp).fillMaxWidth().background(Surface1, RoundedCornerShape(18.dp)).padding(20.dp)
    ) {
        Text("¡Bienvenido a CinemaPR!", color = Orange, fontWeight = FontWeight.Black, fontSize = 22.sp)
        Text(
            "Agrega tu lista M3U, Xtream o portal MAC, tu clave de TMDB y tus addons para empezar.",
            color = TextDim, modifier = Modifier.padding(vertical = 10.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton("Agregar lista") { nav.go(Route.Settings("sources")) }
            NeonButton("TMDB", secondary = true) { nav.go(Route.Settings("tmdb")) }
        }
    }
}
