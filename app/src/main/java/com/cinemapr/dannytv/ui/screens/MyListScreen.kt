package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.open

@Composable
fun MyListScreen(nav: Nav) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        MainHeader(nav)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Mi lista (${repo.favorites.size})", tab == 0) { tab = 0 }
            Chip("Historial (${repo.history.size})", tab == 1) { tab = 1 }
        }
        val list = if (tab == 0) repo.favorites else repo.history.map { it.item }
        if (list.isEmpty()) {
            EmptyState(
                if (tab == 0) "Aún no tienes nada en tu lista. Toca \"+ Mi lista\" en cualquier título."
                else "Todavía no has visto nada.",
                "Explorar"
            ) { nav.tab = 0 }
        } else {
            val allLive = list.all { it.kind == Kind.LIVE }
            ItemGrid(list, wide = allLive) { open(ctx, scope, nav, it, list.filter { x -> x.kind == it.kind }) }
        }
    }
}
