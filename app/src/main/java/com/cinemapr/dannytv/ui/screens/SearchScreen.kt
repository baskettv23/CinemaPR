package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.data.Meta
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.components.NeonField
import com.cinemapr.dannytv.ui.components.TileRow
import com.cinemapr.dannytv.ui.theme.TextDim
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(nav: Nav) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    var iptv by remember { mutableStateOf<List<Item>>(emptyList()) }
    var metas by remember { mutableStateOf<List<Meta>>(emptyList()) }

    LaunchedEffect(q) {
        delay(450)
        iptv = repo.search(q)
        metas = if (repo.tmdb.enabled && q.length >= 2) runCatching { repo.tmdb.search(q) }.getOrElse { emptyList() } else emptyList()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { BackHeader(nav, "Buscar") }
        item {
            NeonField(q, { q = it }, "Películas, series o canales…", Modifier.padding(horizontal = 16.dp), keyboard = KeyboardType.Text)
        }
        if (q.isNotBlank() && iptv.isEmpty() && metas.isEmpty()) item {
            Text("Sin resultados todavía…", color = TextDim, modifier = Modifier.padding(16.dp))
        }
        item { TileRow("Películas y series (TMDB)", metas.filter { it.type == "movie" || it.type == "tv" }.map { it.tile(nav) }) }
        item { TileRow("Canales en vivo", iptvTiles(iptv.filter { it.kind == Kind.LIVE }, ctx, scope, nav)) }
        item { TileRow("Películas en tus listas", iptvTiles(iptv.filter { it.kind == Kind.MOVIE }, ctx, scope, nav)) }
        item { TileRow("Series en tus listas", iptvTiles(iptv.filter { it.kind == Kind.SERIES }, ctx, scope, nav)) }
        item { Spacer(Modifier.height(40.dp)) }
    }
}
