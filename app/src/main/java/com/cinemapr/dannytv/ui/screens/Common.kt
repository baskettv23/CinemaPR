package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.components.Logo
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import kotlinx.coroutines.launch

/** Barra superior estilo Netflix: logo + buscar + recargar + ajustes. */
@Composable
fun MainHeader(nav: Nav, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { Logo(fontSize = if (narrow) 22 else 24, stacked = narrow) }
        IconButton(onClick = { nav.go(Route.Search) }, modifier = Modifier.tvFocus(CircleShape)) {
            Icon(Icons.Rounded.Search, "Buscar", tint = Color.White)
        }
        IconButton(onClick = { nav.go(Route.Releases) }, modifier = Modifier.tvFocus(CircleShape)) {
            Icon(Icons.Rounded.Event, "Estrenos y fechas", tint = Orange)
        }
        IconButton(
            onClick = { DannyApp.repo.reloadAsync() },
            modifier = Modifier.tvFocus(CircleShape)
        ) { Icon(Icons.Rounded.Refresh, "Recargar listas", tint = Cyan) }
        IconButton(onClick = { nav.go(Route.Settings()) }, modifier = Modifier.tvFocus(CircleShape)) {
            Icon(Icons.Rounded.Settings, "Ajustes", tint = Orange)
        }
        // Perfil actual (toca para cambiar)
        androidx.compose.foundation.layout.Box(
            Modifier
                .padding(start = 4.dp, end = 6.dp)
                .tvFocus(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .clickable { nav.go(Route.Profiles) }
        ) {
            val p = DannyApp.repo.profile
            Avatar(p, 36.dp)
        }
    }
}

@Composable
fun BackHeader(nav: Nav, title: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { nav.back() }, modifier = Modifier.tvFocus(CircleShape)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", tint = Color.White)
        }
        Spacer(Modifier.width(4.dp))
        Text(
            title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
