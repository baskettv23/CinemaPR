package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.components.splitTitle
import com.cinemapr.dannytv.ui.components.tvFocus
import com.cinemapr.dannytv.ui.play
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.Surface2
import com.cinemapr.dannytv.ui.theme.TextDim
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Guía: qué dan ahora y qué viene después en cada canal. */
@Composable
fun GuideScreen(nav: Nav, title: String, items: List<Item>) {
    val repo = DannyApp.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val hm = remember { SimpleDateFormat("h:mm a", Locale.US) }
    val epg = repo.epg
    val withGuide = remember(items, epg) { if (epg == null) items else items.sortedBy { if (epg.programmes(it) == null) 1 else 0 } }

    Column(Modifier.fillMaxSize()) {
        BackHeader(nav, "Guía · $title")
        Text(
            "Ahora: ${hm.format(Date(now))}", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(withGuide) { ch ->
                val (cur, next) = epg?.nowNext(ch, now) ?: (null to null)
                val shape = RoundedCornerShape(12.dp)
                val (tag, name) = remember(ch.title) { splitTitle(ch.title) }
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxWidth()
                        .tvFocus(shape, 1.01f)
                        .clip(shape)
                        .background(Surface1)
                        .clickable { play(ctx, scope, ch, withGuide) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(Surface2),
                        contentAlignment = Alignment.Center
                    ) {
                        if (ch.poster != null) AsyncImage(ch.poster, name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                        else Text(name.take(10), color = TextDim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.width(170.dp)) {
                        Text(name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        tag?.let { Text(it, color = Orange, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        if (cur == null && next == null) {
                            Text("Sin guía para este canal", color = TextDim, fontSize = 13.sp)
                        }
                        cur?.let { p ->
                            Text(
                                "▶ ${p.title}", color = Color.White, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${hm.format(Date(p.start))} – ${hm.format(Date(p.end))}", color = TextDim, fontSize = 12.sp)
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.width(120.dp).height(4.dp).background(Surface2, RoundedCornerShape(2.dp))) {
                                    Box(Modifier.fillMaxWidth(p.progress(now)).height(4.dp).background(Orange, RoundedCornerShape(2.dp)))
                                }
                            }
                        }
                        next?.let { p ->
                            Text(
                                "Después · ${hm.format(Date(p.start))} · ${p.title}", color = Cyan, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}
