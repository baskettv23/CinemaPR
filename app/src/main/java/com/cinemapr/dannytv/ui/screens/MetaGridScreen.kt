package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.PosterCard

/** Cuadrícula de TMDB que carga más títulos al llegar al final (hasta 500 páginas). */
@Composable
fun MetaGridScreen(nav: Nav, title: String, path: String) {
    val repo = DannyApp.repo
    val items = remember(path) { mutableStateListOf<Meta>() }
    val seen = remember(path) { HashSet<String>() }
    var page by remember(path) { mutableStateOf(0) }
    var loading by remember(path) { mutableStateOf(false) }
    var end by remember(path) { mutableStateOf(false) }
    val state = rememberLazyGridState()

    val nearEnd by remember {
        derivedStateOf {
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= state.layoutInfo.totalItemsCount - 12
        }
    }

    LaunchedEffect(path, nearEnd, page, end) {
        if ((nearEnd || items.isEmpty()) && !loading && !end && page < 500) {
            loading = true
            val next = page + 1
            val r = runCatching { repo.tmdb.page(path, next) }.getOrElse { emptyList() }
            if (r.isEmpty()) end = true
            r.forEach { m -> if (seen.add("${m.type}${m.tmdbId}")) items += m }
            page = next
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackHeader(nav, "$title · ${items.size}")
        LazyVerticalGrid(
            state = state,
            columns = GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(items) { _, m -> PosterCard(m.tile(nav), width = 300) }
            if (loading) item(span = { GridItemSpan(maxLineSpan) }) { Loading("Cargando más…") }
        }
    }
}
