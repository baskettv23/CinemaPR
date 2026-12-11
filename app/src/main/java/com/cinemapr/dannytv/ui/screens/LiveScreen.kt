package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.NeonField
import com.cinemapr.dannytv.ui.components.PosterCard
import com.cinemapr.dannytv.ui.components.Tile
import com.cinemapr.dannytv.ui.components.WideCard
import com.cinemapr.dannytv.ui.open
import com.cinemapr.dannytv.ui.theme.TextDim

private const val ALL = "Todos"
private const val FAV = "★ Favoritos"

@Composable
fun LiveScreen(nav: Nav) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var group by rememberSaveable { mutableStateOf(ALL) }
    var filter by rememberSaveable { mutableStateOf("") }

    val all = remember(repo.version) { repo.visible(Kind.LIVE) }
    val groups = remember(all) { listOf(ALL, FAV) + all.map { it.group }.distinct() }
    val shown = remember(all, group, filter, repo.favorites) {
        val base = when (group) {
            ALL -> all
            FAV -> repo.favorites.filter { it.kind == Kind.LIVE }
            else -> all.filter { it.group == group }
        }
        if (filter.isBlank()) base else base.filter { it.title.contains(filter, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        MainHeader(nav)
        if (repo.loading) { Loading("Cargando canales…"); return@Column }
        if (all.isEmpty()) {
            EmptyState("No hay canales en vivo todavía.", "Agregar lista") { nav.go(Route.Settings("sources")) }
            return@Column
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(groups) { g -> Chip(g, g == group) { group = g } }
        }
        NeonField(filter, { filter = it }, "Filtrar canales", Modifier.padding(horizontal = 16.dp))
        androidx.compose.foundation.layout.Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text("${shown.size} canales", color = TextDim, modifier = Modifier.weight(1f))
            when {
                repo.epg != null -> NeonButton("📋 Guía de programación", secondary = true) { nav.go(Route.Guide(group, shown)) }
                repo.epgLoading -> Text("Cargando guía…", color = TextDim)
            }
        }
        val epg = repo.epg
        var tick by remember { mutableStateOf(0) }
        androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tick++ } }
        ItemGrid(
            shown, wide = true,
            subtitleOf = if (epg == null) null else { i -> tick.let { epg.nowNext(i).first?.let { p -> "▶ ${p.title}" } } }
        ) { open(ctx, scope, nav, it, shown) }
    }
}

@Composable
fun ItemGrid(items: List<Item>, wide: Boolean, subtitleOf: ((Item) -> String?)? = null, onClick: (Item) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (wide) 160.dp else 112.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(items) { i ->
            val sub = subtitleOf?.invoke(i) ?: if (wide) i.group else null
            val t = Tile(i.title, i.poster, wide = wide, subtitle = sub) { onClick(i) }
            if (wide) WideCard(t, width = 400) else PosterCard(t, width = 300)
        }
    }
}

@Composable
fun EmptyState(text: String, action: String, onAction: () -> Unit) {
    Column(Modifier.padding(24.dp)) {
        Text(text, color = TextDim)
        NeonButton(action, Modifier.padding(top = 12.dp), onClick = onAction)
    }
}
