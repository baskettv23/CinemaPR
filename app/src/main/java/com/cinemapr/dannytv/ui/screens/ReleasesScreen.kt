package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.core.Dates
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.data.ReleaseInfo
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.UiBus
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.SectionTitle
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.Surface2
import com.cinemapr.dannytv.ui.theme.TextDim
import com.cinemapr.dannytv.ui.toItem
import com.cinemapr.dannytv.ui.toMeta
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Área de estrenos: cuándo sale el próximo capítulo de tus series y las películas nuevas. */
@Composable
fun ReleasesScreen(nav: Nav) {
    val repo = DannyApp.repo
    var tab by rememberSaveable { mutableStateOf(0) }
    var mine by remember { mutableStateOf<List<ReleaseInfo>?>(null) }
    var movies by remember { mutableStateOf<List<ReleaseInfo>?>(null) }
    var shows by remember { mutableStateOf<List<ReleaseInfo>?>(null) }

    var week by remember { mutableStateOf<List<com.cinemapr.dannytv.data.MazeEpisode>?>(null) }

    LaunchedEffect(repo.follows, repo.tmdb.enabled) {
        mine = null
        mine = coroutineScope {
            repo.follows.map { f ->
                async {
                    runCatching {
                        val base = f.toMeta()
                        var info = if (repo.tmdb.enabled) repo.tmdb.release(base) else ReleaseInfo(base, null, "Sin fecha anunciada")
                        if (info.meta.type == "tv") {
                            val imdb = info.meta.imdbId ?: base.imdbId
                                ?: if (repo.tmdb.enabled) runCatching { repo.tmdb.imdbId(info.meta) }.getOrNull() else null
                            val maze = imdb?.let { runCatching { com.cinemapr.dannytv.data.TvMaze.next(it) }.getOrNull() }
                            if (maze != null && (info.date == null || info.date == maze.airdate)) {
                                info = ReleaseInfo(
                                    info.meta.copy(poster = info.meta.poster ?: maze.image, imdbId = imdb),
                                    maze.airdate, "Próximo: " + maze.detail
                                )
                            }
                        }
                        info
                    }.getOrNull()
                }
            }.awaitAll()
        }.filterNotNull().sortedWith(compareBy({ it.date == null }, { Dates.daysUntil(it.date ?: "")?.let { d -> if (d < 0) 100_000 - d else d } ?: 0 }))
    }
    LaunchedEffect(tab) {
        if (tab == 3 && week == null) {
            val all = ArrayList<com.cinemapr.dannytv.data.MazeEpisode>()
            for (d in 0..6) all += runCatching { com.cinemapr.dannytv.data.TvMaze.schedule(Dates.plusDays(d)) }.getOrElse { emptyList() }
            week = all
        }
    }
    LaunchedEffect(tab, repo.tmdb.enabled) {
        if (!repo.tmdb.enabled) return@LaunchedEffect
        val today = Dates.today()
        val until = Dates.plusDays(120)
        if (tab == 1 && movies == null) {
            val a = runCatching { repo.tmdb.list("movie/upcoming?region=US", pages = 4) }.getOrElse { emptyList() }
            val b = runCatching {
                repo.tmdb.list("discover/movie?region=US&primary_release_date.gte=$today&primary_release_date.lte=$until&sort_by=popularity.desc", pages = 3)
            }.getOrElse { emptyList() }
            movies = (a + b).distinctBy { it.tmdbId }
                .filter { it.date >= today }
                .sortedBy { it.date }
                .map { ReleaseInfo(it, it.date, "Estreno de la película") }
        }
        if (tab == 2 && shows == null) {
            val a = runCatching {
                repo.tmdb.list("discover/tv?first_air_date.gte=$today&first_air_date.lte=$until&sort_by=popularity.desc", pages = 3)
            }.getOrElse { emptyList() }
            shows = a.filter { it.date >= today }.sortedBy { it.date }.map { ReleaseInfo(it, it.date, "Serie nueva") }
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { BackHeader(nav, "Estrenos y fechas") }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip("🔔 Lo que sigo (${repo.follows.size})", tab == 0) { tab = 0 }
                Chip("🎬 Películas", tab == 1) { tab = 1 }
                Chip("📺 Series nuevas", tab == 2) { tab = 2 }
                Chip("🗓 Esta semana", tab == 3) { tab = 3 }
            }
        }
        if (!repo.tmdb.enabled && (tab == 1 || tab == 2)) {
            item {
                EmptyState("Para ver estrenos de cine y series nuevas necesitas tu clave de TMDB.", "Configurar TMDB") { nav.go(Route.Settings("tmdb")) }
            }
            return@LazyColumn
        }
        when (tab) {
            0 -> {
                if (repo.follows.isEmpty()) item {
                    Text(
                        "Todavía no sigues nada. Abre una serie o película y toca \"🔔 Seguir\". Aquí verás cuándo sale el próximo capítulo o el estreno, y podrás añadirlo a tu calendario.",
                        color = TextDim, modifier = Modifier.padding(16.dp)
                    )
                }
                val list = mine
                if (list == null && repo.follows.isNotEmpty()) item { Loading("Buscando fechas…") }
                list?.let { l ->
                    val upcoming = l.filter { (it.date?.let(Dates::daysUntil) ?: -1) >= 0 }
                    val rest = l - upcoming.toSet()
                    if (upcoming.isNotEmpty()) item { SectionTitle("Próximamente") }
                    items(upcoming) { r -> ReleaseCard(nav, r) }
                    if (rest.isNotEmpty()) item { SectionTitle("Sin fecha nueva") }
                    items(rest) { r -> ReleaseCard(nav, r) }
                }
            }
            1 -> {
                val list = movies
                if (list == null) item { Loading("Buscando estrenos de cine…") }
                else items(list) { r -> ReleaseCard(nav, r) }
            }
            2 -> {
                val list = shows
                if (list == null) item { Loading("Buscando series nuevas…") }
                else items(list) { r -> ReleaseCard(nav, r) }
            }
            else -> {
                val list = week
                if (list == null) item { Loading("Buscando la programación en TVmaze…") }
                else {
                    list.groupBy { it.airdate }.toSortedMap().forEach { (day, eps) ->
                        item { SectionTitle(Dates.pretty(day).substringBefore(" · ").let { if (it == "¡Hoy!" || it == "Mañana") Dates.pretty(day) else it }) }
                        items(eps) { e ->
                            val meta = Meta(
                                type = "tv", tmdbId = null, imdbId = e.imdb, title = e.show, overview = e.summary,
                                poster = e.image, backdrop = null, year = "", rating = 0.0, date = e.airdate
                            )
                            ReleaseCard(nav, ReleaseInfo(meta, e.airdate, e.detail))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun ReleaseCard(nav: Nav, r: ReleaseInfo) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val m: Meta = r.meta
    val item = m.toItem()
    val following = repo.isFollowing(item)
    val days = r.date?.let(Dates::daysUntil)
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .tvFocus(shape, 1.02f)
            .clip(shape)
            .background(Surface1)
            .clickable { nav.go(Route.Details(m)) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(72.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(Surface2)) {
            if (m.poster != null) AsyncImage(m.poster, m.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(r.detail, color = TextDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                Dates.pretty(r.date),
                color = when {
                    days == null -> TextDim
                    days in 0..7 -> Orange
                    days >= 0 -> Cyan
                    else -> TextDim
                },
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(if (following) "✓ Siguiendo" else "🔔 Seguir", secondary = following) { repo.toggleFollow(item) }
                val d = r.date
                if (d != null && days != null && days >= 0) {
                    NeonButton("📅 Calendario", secondary = true) {
                        val ok = Dates.addToCalendar(ctx, "${m.title} · ${r.detail}", d, "Estreno avisado por CinemaPR")
                        if (!ok) UiBus.message = "Este equipo no tiene app de calendario"
                    }
                }
            }
        }
    }
}
