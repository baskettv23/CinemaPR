package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.foundation.clickable
import com.cinemapr.dannytv.core.Dates
import com.cinemapr.dannytv.data.Lang
import com.cinemapr.dannytv.data.StreamClassifier
import com.cinemapr.dannytv.data.StreamTags
import com.cinemapr.dannytv.player.EpisodeCtx
import com.cinemapr.dannytv.ui.theme.Danger
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.data.StreamOption
import com.cinemapr.dannytv.data.Stremio
import com.cinemapr.dannytv.data.TmdbEpisode
import com.cinemapr.dannytv.data.TmdbSeason
import com.cinemapr.dannytv.player.Launcher
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.UiBus
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.MenuRow
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.SectionTitle
import com.cinemapr.dannytv.ui.components.TileRow
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.theme.Bg
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface2
import com.cinemapr.dannytv.ui.theme.TextDim
import com.cinemapr.dannytv.ui.toItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

@Composable
fun DetailsScreen(nav: Nav, start: Meta) {
    val repo = DannyApp.repo
    val prefs = DannyApp.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isMovie = start.type == "movie"

    var meta by remember(start) { mutableStateOf(start) }
    var imdb by remember(start) { mutableStateOf(start.imdbId) }
    var seasons by remember(start) { mutableStateOf<List<TmdbSeason>>(emptyList()) }
    var season by remember(start) { mutableStateOf(1) }
    var manualEp by remember(start) { mutableStateOf(1) }
    var episodes by remember(start) { mutableStateOf<List<TmdbEpisode>>(emptyList()) }
    var selectedEp by remember(start) { mutableStateOf<Int?>(null) }
    var streams by remember(start) { mutableStateOf<List<StreamOption>?>(null) }
    var loadingStreams by remember(start) { mutableStateOf(false) }
    var note by remember(start) { mutableStateOf<String?>(null) }
    var langFilter by remember(start) { mutableStateOf<Lang?>(null) }
    var showAll by remember(start) { mutableStateOf(false) }
    var runtime by remember(start) { mutableStateOf<Int?>(null) }
    var ratings by remember(start) { mutableStateOf<String?>(null) }
    var saga by remember(start) { mutableStateOf<com.cinemapr.dannytv.data.CollectionCard?>(null) }
    var nextInfo by remember(start) { mutableStateOf<com.cinemapr.dannytv.data.ReleaseInfo?>(null) }
    val ranked = remember(streams) { StreamClassifier.rank(streams.orEmpty(), prefs.linkLanguage) }

    fun fetchStreams(s: Int?, e: Int?) {
        scope.launch {
            loadingStreams = true
            streams = null
            note = null
            val id = imdb
            val type = if (isMovie) "movie" else "series"
            val addons = prefs.addons.filter { a ->
                a.enabled && a.hasStreams && (a.types.isEmpty() || a.types.contains(type))
            }
            when {
                id == null -> note = "No se encontró el ID de IMDb (agrega tu clave de TMDB en Ajustes)."
                addons.isEmpty() -> note = "Instala un addon de enlaces (por ejemplo Torrentio) en Ajustes › Addons."
                else -> {
                    val sid = if (s != null && e != null) "$id:$s:$e" else id
                    // Cada addon aparece en cuanto responde; uno lento no frena a los demás (máx. 20 s)
                    val found = ArrayList<StreamOption>()
                    kotlinx.coroutines.coroutineScope {
                        addons.forEach { a ->
                            launch {
                                val r = kotlinx.coroutines.withTimeoutOrNull(20_000) {
                                    runCatching { Stremio.streams(a, type, sid) }.getOrElse { emptyList() }
                                }.orEmpty()
                                if (r.isNotEmpty()) {
                                    found += r
                                    streams = found.toList()
                                }
                            }
                        }
                    }
                    if (found.isEmpty()) { streams = emptyList(); note = "Ningún addon devolvió enlaces para este título." }
                }
            }
            loadingStreams = false
        }
    }

    fun playStream(opt: StreamOption) {
        scope.launch {
            UiBus.busy = "Preparando enlace…"
            try {
                val url = repo.resolveStream(opt) { UiBus.busy = it }
                val ep = selectedEp
                val item = if (!isMovie && ep != null) meta.toItem(season, ep) else meta.toItem()
                // Reserva: los siguientes compatibles, primero los del mismo idioma
                val chosenLang = StreamClassifier.classify(opt).lang
                val backups = ranked.filter { it.first != opt && it.second.compatible }
                    .sortedBy { if (it.second.lang == chosenLang) 0 else 1 }
                    .map { it.first }.take(8)
                val im = imdb
                val epCtx = if (!isMovie && ep != null && im != null) EpisodeCtx(meta, im, season, ep) else null
                Launcher.play(ctx, item, url, fallbacks = backups, episode = epCtx)
            } catch (e: Exception) {
                UiBus.message = e.message ?: "Error"
            } finally {
                UiBus.busy = null
            }
        }
    }

    LaunchedEffect(start) {
        if (isMovie && imdb != null) fetchStreams(null, null)
        if (repo.tmdb.enabled) {
            val im = imdb
            if (meta.tmdbId == null && im != null) {
                runCatching { repo.tmdb.findByImdb(im, meta.type) }.getOrNull()?.let { f ->
                    meta = f.copy(poster = f.poster ?: meta.poster, backdrop = f.backdrop ?: meta.backdrop)
                }
            }
            if (imdb == null) imdb = runCatching { repo.tmdb.imdbId(meta) }.getOrNull()
            if (!isMovie) {
                meta.tmdbId?.let { tid ->
                    seasons = runCatching { repo.tmdb.seasons(tid) }.getOrElse { emptyList() }
                    season = seasons.firstOrNull()?.number ?: 1
                }
            }
        }
        if (isMovie) {
            if (streams == null && !loadingStreams) fetchStreams(null, null)
            meta.tmdbId?.let { id ->
                runCatching { repo.tmdb.movieExtras(id) }.getOrNull()?.let { (rt, col) -> runtime = rt; saga = col }
            }
        }
    }

    LaunchedEffect(start, season, meta.tmdbId) {
        val tid = meta.tmdbId
        if (!isMovie && tid != null && repo.tmdb.enabled) {
            episodes = runCatching { repo.tmdb.episodes(tid, season) }.getOrElse { emptyList() }
        }
    }

    LaunchedEffect(imdb) {
        val id = imdb
        if (id != null && repo.omdb.enabled) ratings = runCatching { repo.omdb.ratings(id) }.getOrNull()
    }

    LaunchedEffect(start, meta.tmdbId, imdb) {
        if (!isMovie && (meta.tmdbId != null || imdb != null)) {
            nextInfo = runCatching { repo.releaseFor(meta.copy(imdbId = meta.imdbId ?: imdb)) }.getOrNull()
        }
    }

    val asItem = meta.toItem()
    var matches by remember(start) { mutableStateOf<List<com.cinemapr.dannytv.data.Item>>(emptyList()) }
    LaunchedEffect(meta.title, repo.version) {
        matches = if (prefs.pluginIptvMatch) repo.matches(meta.title, if (isMovie) Kind.MOVIE else Kind.SERIES) else emptyList()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().height(300.dp)) {
                val img = meta.backdrop ?: meta.poster
                if (img != null) AsyncImage(img, meta.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.5f), Color.Transparent, Bg))))
                IconButton(
                    onClick = { nav.back() },
                    modifier = Modifier.statusBarsPadding().padding(6.dp).tvFocus(CircleShape)
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", tint = Color.White) }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp)) {
                if (meta.poster != null) {
                    AsyncImage(
                        meta.poster, meta.title, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(110.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(meta.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                    val info = listOfNotNull(
                        meta.year.ifBlank { null },
                        if (meta.rating > 0) "★ %.1f".format(meta.rating) else null,
                        if (isMovie) "Película" else "Serie"
                    ).joinToString("  ·  ")
                    Text(info, color = Cyan, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    ratings?.let { Text(it, color = Color(0xFFFFD23F), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (isMovie) {
                        val pos = repo.positionOf(asItem.key)
                        val rt = runtime
                        val ends = if (pos > 60_000 && rt != null) Dates.remaining(pos, rt * 60_000L) else Dates.endsAt(rt)
                        ends?.let { Text("⏱ $it", color = Orange, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonButton(if (repo.isFavorite(asItem)) "✓ En mi lista" else "+ Mi lista", secondary = true) {
                            repo.toggleFavorite(asItem)
                        }
                        NeonButton(if (repo.isFollowing(asItem)) "✓ Siguiendo" else "🔔 Seguir", secondary = repo.isFollowing(asItem)) {
                            repo.toggleFollow(asItem)
                            if (repo.isFollowing(asItem)) UiBus.message = "Verás sus fechas en Estrenos (icono 📅 arriba)"
                        }
                    }
                }
            }
        }
        if (!isMovie) nextInfo?.let { n ->
            item { NextEpisodeCard(n, asItem) { s -> if (seasons.any { it.number == s }) { season = s; selectedEp = null; streams = null } } }
        }
        saga?.let { sg ->
            item {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    MenuRow("🎞 Parte de: ${sg.name}", "Ver todas las películas de la saga en orden", Cyan) {
                        nav.go(Route.Collection(sg.id, sg.name))
                    }
                }
            }
        }
        if (meta.overview.isNotBlank()) item {
            Text(meta.overview, color = TextDim, modifier = Modifier.padding(16.dp))
        }

        if (!isMovie) {
            item { SectionTitle("Temporadas y episodios") }
            if (seasons.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(seasons) { s -> Chip(s.name.ifBlank { "Temporada ${s.number}" }, s.number == season) { season = s.number; selectedEp = null; streams = null } }
                    }
                }
                items(episodes) { e ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        MenuRow(
                            "E${e.number} · ${e.name}",
                            listOfNotNull(Dates.endsAt(e.runtime.takeIf { it > 0 })?.let { "⏱ $it" }, e.overview.ifBlank { null })
                                .joinToString("\n").ifBlank { null },
                            accent = if (selectedEp == e.number) Cyan else Orange
                        ) { selectedEp = e.number; fetchStreams(season, e.number) }
                    }
                }
            } else {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Stepper("Temporada", season, { season = it })
                        Stepper("Episodio", manualEp, { manualEp = it })
                        NeonButton("Buscar enlaces", Modifier.padding(top = 8.dp)) {
                            selectedEp = manualEp; fetchStreams(season, manualEp)
                        }
                    }
                }
            }
        }

        if (isMovie || selectedEp != null) {
            item {
                SectionTitle(
                    if (isMovie) "Enlaces" else "Enlaces · T$season E$selectedEp" +
                        (streams?.let { " (${it.size})" } ?: "")
                )
            }
            if (loadingStreams) item { Loading("Buscando enlaces en tus addons…") }
            note?.let { n ->
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(n, color = TextDim)
                        NeonButton("Ir a Addons", Modifier.padding(top = 8.dp), secondary = true) { nav.go(Route.Settings("addons")) }
                    }
                }
            }
            if (ranked.isNotEmpty()) {
                val counts = ranked.groupingBy { it.second.lang }.eachCount()
                item {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item { Chip("Todos (${ranked.size})", langFilter == null) { langFilter = null } }
                        items(Lang.entries.filter { (counts[it] ?: 0) > 0 }) { l ->
                            Chip("${l.flag} ${l.label} (${counts[l]})", langFilter == l) { langFilter = l }
                        }
                    }
                }
            }
            val filtered = ranked.filter { langFilter == null || it.second.lang == langFilter }
            val hidden = if (prefs.hideIncompatible && !showAll) filtered.count { !it.second.compatible } else 0
            val visibleStreams = if (hidden > 0) filtered.filter { it.second.compatible } else filtered
            items(visibleStreams) { (opt, tags) ->
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    StreamRow(opt, tags) { playStream(opt) }
                }
            }
            if (hidden > 0) item {
                NeonButton(
                    "Mostrar $hidden enlaces que este equipo quizá no reproduce",
                    Modifier.padding(16.dp), secondary = true
                ) { showAll = true }
            }
        }

        if (matches.isNotEmpty()) item {
            TileRow("En tus listas IPTV", iptvTiles(matches, ctx, scope, nav))
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, modifier = Modifier.width(110.dp))
        NeonButton("−", secondary = true) { if (value > 1) onChange(value - 1) }
        Text(
            "$value", color = Orange, fontWeight = FontWeight.Bold, fontSize = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp).background(Surface2, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
        NeonButton("+", secondary = true) { onChange(value + 1) }
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color = Color.Black) {
    Text(
        text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun StreamRow(opt: StreamOption, tags: StreamTags, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .tvFocus(shape, 1.02f)
            .clip(shape)
            .background(Surface1)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(
                "${tags.lang.flag} ${tags.lang.label}",
                when (tags.lang) {
                    Lang.LATINO -> Orange
                    Lang.CASTELLANO, Lang.ESPANOL -> Cyan
                    else -> Surface2
                },
                if (tags.lang == Lang.INGLES || tags.lang == Lang.ORIGINAL) Color.White else Color.Black
            )
            tags.quality?.let { Badge(it, if ((tags.height ?: 0) >= 2160) Color(0xFFFFD23F) else Color.White) }
            if (tags.dv) Badge("DV", Color(0xFFB388FF))
            if (tags.hdr) Badge("HDR", Color(0xFFFFB74D))
            if (tags.hevc) Badge("HEVC", Surface2, Color.White)
            tags.audio?.let { Badge(it, Surface2, Color.White) }
            tags.sizeGb?.let { Badge(if (it >= 1) "%.1f GB".format(it) else "${(it * 1024).toInt()} MB", Surface2, Color.White) }
            if (tags.cached || opt.url != null) Badge("⚡", Color(0xFF00E676))
            if (!tags.compatible) Badge("⚠", Danger, Color.White)
        }
        Text(
            opt.title.ifBlank { "Enlace" }, color = Color.White, fontSize = 12.sp,
            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            opt.addon + if (opt.url == null) " · torrent por Debrid" else " · directo",
            color = TextDim, fontSize = 11.sp
        )
    }
}

/** "📅 Próximo episodio" en la ficha de la serie, con calendario y seguir. */
@Composable
private fun NextEpisodeCard(n: com.cinemapr.dannytv.data.ReleaseInfo, item: com.cinemapr.dannytv.data.Item, onSeason: (Int) -> Unit) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val days = n.date?.let(Dates::daysUntil)
    val upcoming = days != null && days >= 0
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
            .background(Surface1, shape)
            .border(1.dp, if (upcoming) Orange else Surface2, shape)
            .padding(14.dp)
    ) {
        Text(
            if (upcoming) "📅 Próximo episodio" else "📅 Próximo episodio: sin fecha",
            color = Orange, fontWeight = FontWeight.Black, fontSize = 16.sp
        )
        Text(n.detail.removePrefix("Próximo: "), color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        if (n.date != null) Text(Dates.pretty(n.date), color = if (upcoming) Cyan else TextDim, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val following = repo.isFollowing(item)
            NeonButton(if (following) "✓ Siguiendo" else "🔔 Seguir", secondary = following) { repo.toggleFollow(item) }
            if (upcoming && n.date != null && !com.cinemapr.dannytv.DannyApp.isTv) {
                NeonButton("📅 Calendario", secondary = true) {
                    if (!Dates.addToCalendar(ctx, "${n.meta.title} · ${n.detail.removePrefix("Próximo: ")}", n.date, "Aviso de CinemaPR")) {
                        UiBus.message = "Este equipo no tiene app de calendario"
                    }
                }
            }
            n.season?.let { s -> NeonButton("Ver temporada $s", secondary = true) { onSeason(s) } }
        }
    }
}
