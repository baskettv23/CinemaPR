package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.MenuRow
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.play
import com.cinemapr.dannytv.ui.theme.Danger
import com.cinemapr.dannytv.ui.theme.TextDim

@Composable
fun IptvSeriesScreen(nav: Nav, item: Item) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var seasons by remember(item) { mutableStateOf<Map<String, List<Item>>?>(null) }
    var sel by remember(item) { mutableStateOf<String?>(null) }
    var err by remember(item) { mutableStateOf<String?>(null) }

    LaunchedEffect(item) {
        val r = runCatching { repo.episodes(item) }
        seasons = r.getOrElse { emptyMap() }
        err = r.exceptionOrNull()?.message
        sel = seasons?.keys?.firstOrNull()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { BackHeader(nav, item.title) }
        item {
            Row(Modifier.padding(16.dp)) {
                if (item.poster != null) {
                    AsyncImage(
                        item.poster, item.title, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(110.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(item.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
                    Text(item.group, color = TextDim, modifier = Modifier.padding(vertical = 6.dp))
                    NeonButton(if (repo.isFavorite(item)) "✓ En mi lista" else "+ Mi lista", secondary = true) {
                        repo.toggleFavorite(item)
                    }
                }
            }
        }
        if (item.overview.isNotBlank()) item { Text(item.overview, color = TextDim, modifier = Modifier.padding(horizontal = 16.dp)) }
        val map = seasons
        when {
            map == null -> item { Loading("Cargando episodios…") }
            map.isEmpty() -> item { Text(err ?: "Esta serie no tiene episodios.", color = Danger, modifier = Modifier.padding(16.dp)) }
            else -> {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) { items(map.keys.toList()) { k -> Chip(k, k == sel) { sel = k } } }
                }
                val eps = sel?.let { map[it] }.orEmpty()
                items(eps) { e ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        MenuRow(e.title, e.overview.ifBlank { null }) { play(ctx, scope, e, eps) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}
