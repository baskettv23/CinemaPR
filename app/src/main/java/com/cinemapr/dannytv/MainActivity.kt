package com.cinemapr.dannytv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import com.cinemapr.dannytv.core.Release
import com.cinemapr.dannytv.core.Updater
import com.cinemapr.dannytv.data.Kind
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.UiBus
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.screens.CatalogScreen
import com.cinemapr.dannytv.ui.screens.DetailsScreen
import com.cinemapr.dannytv.ui.screens.GroupScreen
import com.cinemapr.dannytv.ui.screens.HomeScreen
import com.cinemapr.dannytv.ui.screens.IptvSeriesScreen
import com.cinemapr.dannytv.ui.screens.LiveScreen
import com.cinemapr.dannytv.ui.screens.MetaGridScreen
import com.cinemapr.dannytv.ui.screens.MyListScreen
import com.cinemapr.dannytv.ui.screens.ReleasesScreen
import com.cinemapr.dannytv.ui.screens.SearchScreen
import com.cinemapr.dannytv.ui.screens.SettingsScreen
import com.cinemapr.dannytv.ui.theme.Bg
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.DannyTheme
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.Surface2
import com.cinemapr.dannytv.ui.theme.TextDim
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLink(intent)
        setContent { DannyTheme { App() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** cinemapr://send?host=IP:PUERTO&pin=1234 (viene del QR del TV). */
    private fun handleLink(i: android.content.Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "cinemapr" && d.host == "send") {
            val host = d.getQueryParameter("host")
            val pin = d.getQueryParameter("pin")
            if (!host.isNullOrBlank() && !pin.isNullOrBlank()) pendingSend = host to pin
        }
    }

    companion object {
        var pendingSend by mutableStateOf<Pair<String, String>?>(null)
    }
}

private data class TabDef(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    TabDef("Inicio", Icons.Rounded.Home),
    TabDef("En vivo", Icons.Rounded.LiveTv),
    TabDef("Películas", Icons.Rounded.Movie),
    TabDef("Series", Icons.Rounded.Tv),
    TabDef("Colecciones", Icons.Rounded.CollectionsBookmark),
    TabDef("Mi lista", Icons.Rounded.Bookmarks)
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun App() {
    val nav = remember { Nav() }
    val repo = DannyApp.repo
    val prefs = DannyApp.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<Release?>(null) }
    val isTv = remember { isTelevision(ctx) }

    LaunchedEffect(Unit) {
        if (prefs.sources.isNotEmpty() && repo.items.isEmpty() && !repo.loading) repo.reloadAsync()
    }
    LaunchedEffect(Unit) {
        if (prefs.autoUpdate) {
            runCatching { Updater.latest() }.getOrNull()?.takeIf { it.isNewer }?.let { update = it }
        }
    }

    var crash by remember { mutableStateOf(DannyApp.crashFile(ctx).takeIf { it.exists() }?.readText()) }
    val clipboard = LocalClipboardManager.current
    crash?.let { text ->
        AlertDialog(
            onDismissRequest = { DannyApp.crashFile(ctx).delete(); crash = null },
            containerColor = Surface1,
            title = { Text("La app se cerró la última vez", color = Orange) },
            text = {
                Text(
                    text.take(1500), color = TextDim, fontSize = 11.sp,
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { clipboard.setText(AnnotatedString(text)); UiBus.message = "Error copiado" }) {
                    Text("Copiar error", color = Cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { DannyApp.crashFile(ctx).delete(); crash = null }) { Text("Cerrar", color = TextDim) }
            }
        )
    }

    MainActivity.pendingSend?.let { (host, pin) ->
        AlertDialog(
            onDismissRequest = { MainActivity.pendingSend = null },
            containerColor = Surface1,
            title = { Text("¿Pasar todo a tu TV?", color = Orange) },
            text = {
                Text(
                    "Se envían tus listas, addons, favoritos, lo que sigues, TMDB, Real-Debrid, TorBox y los ajustes del reproductor al TV ($host).",
                    color = Color.White
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    MainActivity.pendingSend = null
                    scope.launch {
                        UiBus.busy = "Enviando al TV…"
                        try {
                            val json = com.cinemapr.dannytv.core.ConfigTransfer.export(prefs)
                            val r = com.cinemapr.dannytv.core.Net.postJson("http://$host/import?pin=$pin", json)
                            UiBus.message = "✓ Enviado al TV: $r"
                        } catch (e: Exception) {
                            UiBus.message = "No se pudo enviar: ${e.message}. ¿Están en el mismo Wi-Fi?"
                        } finally {
                            UiBus.busy = null
                        }
                    }
                }) { Text("Enviar", color = Cyan) }
            },
            dismissButton = { TextButton(onClick = { MainActivity.pendingSend = null }) { Text("Cancelar", color = TextDim) } }
        )
    }

    // Permiso de notificaciones (Android 13+) cuando sigues algo por primera vez
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(repo.follows.size) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && repo.follows.isNotEmpty() && prefs.notifyReleases &&
            !com.cinemapr.dannytv.core.ReleaseWorker.canNotify(ctx) && !prefs.bool("notif_asked", false)
        ) {
            prefs.putBool("notif_asked", true)
            notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var pickProfile by remember { mutableStateOf(prefs.askProfile && prefs.profiles.size > 1) }
    if (pickProfile) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            com.cinemapr.dannytv.ui.screens.ProfilesScreen(onDone = { pickProfile = false })
        }
        return
    }

    BackHandler(enabled = nav.stack.size > 1 || nav.tab != 0) { nav.back() }

    // En TV: el elemento con foco se queda en un punto fijo (30 %) y la lista se mueve suave, sin temblar
    val bringSpec = if (isTv) PivotSpec else androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides bringSpec) {
    Box(Modifier.fillMaxSize().background(Bg)) {
        when (val r = nav.current) {
            Route.Tabs -> {
                val content: @Composable () -> Unit = {
                    when (nav.tab) {
                        0 -> HomeScreen(nav)
                        1 -> LiveScreen(nav)
                        2 -> CatalogScreen(nav, Kind.MOVIE)
                        3 -> CatalogScreen(nav, Kind.SERIES)
                        4 -> com.cinemapr.dannytv.ui.screens.CollectionsScreen(nav)
                        else -> MyListScreen(nav)
                    }
                }
                if (isTv) {
                    // Google TV / Android TV: menú lateral, más cómodo con el control remoto
                    Row(Modifier.fillMaxSize()) {
                        NavigationRail(containerColor = Surface1) {
                            Spacer(Modifier.height(16.dp))
                            tabs.forEachIndexed { i, t ->
                                NavigationRailItem(
                                    selected = nav.tab == i,
                                    onClick = { nav.tab = i },
                                    icon = { Icon(t.icon, t.label) },
                                    label = { Text(t.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Orange,
                                        selectedTextColor = Orange,
                                        indicatorColor = Surface2,
                                        unselectedIconColor = TextDim,
                                        unselectedTextColor = TextDim
                                    )
                                )
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxSize()) { content() }
                    }
                } else Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                    NavigationBar(containerColor = Surface1, modifier = Modifier.navigationBarsPadding()) {
                        tabs.forEachIndexed { i, t ->
                            NavigationBarItem(
                                selected = nav.tab == i,
                                onClick = { nav.tab = i },
                                icon = { Icon(t.icon, t.label) },
                                label = { Text(t.label, maxLines = 1, softWrap = false, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Orange,
                                    selectedTextColor = Orange,
                                    indicatorColor = Surface2,
                                    unselectedIconColor = TextDim,
                                    unselectedTextColor = TextDim
                                )
                            )
                        }
                    }
                }
            }
            Route.Search -> SearchScreen(nav)
            Route.Releases -> ReleasesScreen(nav)
            is Route.Collection -> com.cinemapr.dannytv.ui.screens.CollectionScreen(nav, r.id, r.title)
            Route.Profiles -> com.cinemapr.dannytv.ui.screens.ProfilesScreen(onDone = { nav.back() })
            is Route.Guide -> com.cinemapr.dannytv.ui.screens.GuideScreen(nav, r.title, r.items)
            is Route.Details -> DetailsScreen(nav, r.meta)
            is Route.IptvSeries -> IptvSeriesScreen(nav, r.item)
            is Route.Group -> GroupScreen(nav, r.title, r.items)
            is Route.Settings -> SettingsScreen(nav, r.section)
            is Route.MetaGrid -> MetaGridScreen(nav, r.title, r.path)
        }

        UiBus.busy?.let { text ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 420.dp).background(Surface1, RoundedCornerShape(18.dp))) { Loading(text) }
            }
        }

        UiBus.message?.let { msg ->
            LaunchedEffect(msg) { delay(4000); UiBus.message = null }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 90.dp, start = 16.dp, end = 16.dp)
                    .background(Surface2, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) { Text(msg, color = Color.White) }
        }
    }
    }

    update?.let { rel ->
        var progress by remember { mutableStateOf<Float?>(null) }
        AlertDialog(
            onDismissRequest = { if (progress == null) update = null },
            containerColor = Surface1,
            title = { Text("Nueva versión ${rel.tag}", color = Orange) },
            text = {
                if (progress != null) Loading("Descargando… ${((progress ?: 0f) * 100).toInt()}%", progress)
                else Text(rel.notes.ifBlank { "Hay una actualización de CinemaPR disponible." }, color = Color.White)
            },
            confirmButton = {
                TextButton(enabled = progress == null, onClick = {
                    progress = 0f
                    scope.launch {
                        try {
                            val f = Updater.download(ctx, rel) { progress = it }
                            Updater.install(ctx, f)
                            update = null
                        } catch (e: Exception) {
                            UiBus.message = "Error al actualizar: ${e.message}"
                            progress = null
                        }
                    }
                }) { Text("Actualizar", color = Cyan) }
            },
            dismissButton = { TextButton(onClick = { update = null }) { Text("Luego", color = TextDim) } }
        )
    }
}


@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private val PivotSpec = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> =
        androidx.compose.animation.core.tween(durationMillis = 180, easing = androidx.compose.animation.core.LinearOutSlowInEasing)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val target = containerSize * 0.3f
        val leading = if (size <= containerSize && containerSize - target < size) containerSize - size else target
        return offset - leading
    }
}

fun isTelevision(ctx: android.content.Context): Boolean {
    val ui = ctx.getSystemService(android.content.Context.UI_MODE_SERVICE) as? android.app.UiModeManager
    return ui?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
        ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
}
