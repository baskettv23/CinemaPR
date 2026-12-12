package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.CollectionCard
import com.cinemapr.dannytv.data.CollectionInfo
import com.cinemapr.dannytv.data.CollectionsCatalog
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.NeonField
import com.cinemapr.dannytv.ui.components.PosterCard
import com.cinemapr.dannytv.ui.components.Tile
import com.cinemapr.dannytv.ui.components.TileRow
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.theme.Bg
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.TextDim
import kotlinx.coroutines.delay

fun CollectionCard.tile(nav: Nav) = Tile(name, poster) { nav.go(Route.Collection(id, name)) }

/** Área de Colecciones: más de 150 sagas por categoría + buscador. */
@Composable
fun CollectionsScreen(nav: Nav) {
    val repo = DannyApp.repo
    val resolved = remember { mutableStateMapOf<String, CollectionCard>() }
    var q by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CollectionCard>?>(null) }

    LaunchedEffect(repo.tmdb.enabled) {
        if (!repo.tmdb.enabled) return@LaunchedEffect
        val all = CollectionsCatalog.categories.flatMap { it.second }.distinct()
        all.forEach { k -> repo.collections.cached(k)?.let { resolved[k] = it } }
        repo.collections.resolveAll(all.filter { it !in resolved }) { k, c -> resolved[k] = c }
    }
    LaunchedEffect(q) {
        if (q.isBlank()) { results = null; return@LaunchedEffect }
        delay(450)
        results = runCatching { repo.tmdb.searchCollections(q) }.getOrElse { emptyList() }
    }

    Column(Modifier.fillMaxSize()) {
        MainHeader(nav)
        if (!repo.tmdb.enabled) {
            EmptyState("Las colecciones salen de TMDB. Agrega tu clave para verlas.", "Configurar TMDB") { nav.go(Route.Settings("tmdb")) }
            return@Column
        }
        NeonField(q, { q = it }, "Buscar colección o saga (ej. Rocky, Saw, Marvel…)", Modifier.padding(horizontal = 16.dp), keyboard = KeyboardType.Text)
        val r = results
        if (r != null) {
            if (r.isEmpty()) Text("No encontré colecciones con ese nombre.", color = TextDim, modifier = Modifier.padding(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) { items(r) { c -> PosterCard(c.tile(nav), width = 300) } }
        } else {
            val total = CollectionsCatalog.total
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Text(
                        "${resolved.size} de $total colecciones" + if (resolved.size < total) " · cargando…" else "",
                        color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                    )
                }
                CollectionsCatalog.categories.forEach { (cat, names) ->
                    item {
                        TileRow(cat, names.mapNotNull { resolved[it] }.distinctBy { it.id }.map { it.tile(nav) })
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
        }
    }
}

/** Una colección: todas sus películas en orden de estreno. */
@Composable
fun CollectionScreen(nav: Nav, id: Int, title: String) {
    val repo = DannyApp.repo
    var info by remember(id) { mutableStateOf<CollectionInfo?>(null) }
    var err by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        runCatching { repo.tmdb.collection(id) }.onSuccess { info = it }.onFailure { err = it.message }
    }
    val c = info
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().height(260.dp).padding(horizontal = 0.dp)) {
                val img = c?.backdrop ?: c?.poster
                if (img != null) AsyncImage(img, title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.55f), Color.Transparent, Bg))))
                IconButton(
                    onClick = { nav.back() },
                    modifier = Modifier.statusBarsPadding().padding(4.dp).tvFocus(CircleShape)
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", tint = Color.White) }
                Column(Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(4.dp)) {
                    Text(c?.name ?: title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
                    c?.let { Text("${it.parts.size} películas · en orden de estreno", color = Cyan, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        if (c == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (err != null) Text("No se pudo cargar: $err", color = Orange) else Loading("Cargando colección…")
            }
        } else {
            if (c.overview.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(c.overview, color = TextDim, modifier = Modifier.padding(vertical = 8.dp))
            }
            c.parts.firstOrNull()?.let { first ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        NeonButton("▶ Empezar por la primera") { nav.go(Route.Details(first)) }
                    }
                }
            }
            items(c.parts) { m ->
                PosterCard(Tile(m.title, m.poster, subtitle = m.year.ifBlank { "Próximamente" }) { nav.go(Route.Details(m)) }, width = 300)
            }
        }
    }
}
