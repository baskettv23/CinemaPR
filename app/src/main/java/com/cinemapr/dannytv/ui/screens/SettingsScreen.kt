package com.cinemapr.dannytv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemapr.dannytv.BuildConfig
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.core.Const
import com.cinemapr.dannytv.core.Release
import com.cinemapr.dannytv.core.Updater
import com.cinemapr.dannytv.data.Plugins
import com.cinemapr.dannytv.data.Source
import com.cinemapr.dannytv.data.SourceType
import com.cinemapr.dannytv.data.Stremio
import com.cinemapr.dannytv.debrid.DeviceCode
import com.cinemapr.dannytv.ui.Nav
import com.cinemapr.dannytv.ui.Route
import com.cinemapr.dannytv.ui.UiBus
import com.cinemapr.dannytv.ui.components.Chip
import com.cinemapr.dannytv.ui.components.Loading
import com.cinemapr.dannytv.ui.components.Logo
import com.cinemapr.dannytv.ui.components.MenuRow
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.components.NeonField
import com.cinemapr.dannytv.ui.components.SectionTitle
import com.cinemapr.dannytv.ui.components.ToggleRow
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.Danger
import com.cinemapr.dannytv.ui.theme.Orange
import com.cinemapr.dannytv.ui.theme.Surface1
import com.cinemapr.dannytv.ui.theme.TextDim
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val titles = mapOf(
    "" to "Ajustes",
    "sources" to "Listas IPTV",
    "tmdb" to "TMDB y OMDb",
    "addons" to "Addons",
    "plugins" to "Plugins",
    "debrid" to "Real-Debrid y TorBox",
    "player" to "Reproductor",
    "update" to "Actualización",
    "about" to "Acerca de",
    "transfer" to "Pasar a Google TV"
)

@Composable
fun SettingsScreen(nav: Nav, section: String) {
    Column(Modifier.fillMaxSize()) {
        BackHeader(nav, titles[section] ?: "Ajustes")
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (section) {
                "sources" -> SourcesSection()
                "tmdb" -> TmdbSection()
                "addons" -> AddonsSection()
                "plugins" -> PluginsSection()
                "debrid" -> DebridSection()
                "player" -> PlayerSection()
                "update" -> UpdateSection()
                "about" -> AboutSection()
                "transfer" -> TransferSection()
                else -> SettingsMenu(nav)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SettingsMenu(nav: Nav) {
    val p = DannyApp.prefs
    val repo = DannyApp.repo
    MenuRow("Perfiles", "${p.profiles.size} perfiles · ahora: ${p.profile.avatar} ${p.profile.name}", Orange) { nav.go(Route.Profiles) }
    MenuRow("Pasar a Google TV", "Instala CinemaPR en tu TV y pásale tus listas y cuentas", Cyan) { nav.go(Route.Settings("transfer")) }
    MenuRow("Listas IPTV", "M3U, Xtream Codes y portales MAC · ${p.sources.size} agregadas") { nav.go(Route.Settings("sources")) }
    MenuRow(
        "TMDB, OMDb y TVmaze",
        listOf(
            if (repo.tmdb.enabled) "TMDB ✓" else "TMDB sin clave",
            if (repo.omdb.enabled) "OMDb ✓" else "OMDb sin clave",
            "TVmaze ✓"
        ).joinToString(" · "),
        Cyan
    ) { nav.go(Route.Settings("tmdb")) }
    MenuRow("Addons", "Addons estilo Stremio · ${p.addons.size} instalados") { nav.go(Route.Settings("addons")) }
    MenuRow("Plugins", "Funciones extra y paquetes de plugins", Cyan) { nav.go(Route.Settings("plugins")) }
    MenuRow(
        "Real-Debrid y TorBox",
        listOfNotNull(if (repo.rd.enabled) "Real-Debrid ✓" else null, if (repo.torbox.enabled) "TorBox ✓" else null)
            .joinToString(" · ").ifBlank { "Sin conectar" }
    ) { nav.go(Route.Settings("debrid")) }
    MenuRow("Reproductor", "Búfer, relación de aspecto, reproductor externo", Cyan) { nav.go(Route.Settings("player")) }
    MenuRow("Actualización", "Versión ${BuildConfig.VERSION_NAME}") { nav.go(Route.Settings("update")) }
    MenuRow("Acerca de", "CinemaPR · reproductor IPTV", Cyan) { nav.go(Route.Settings("about")) }
}

// ---------------- Listas ----------------
@Composable
private fun SourcesSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf(prefs.sources) }
    var type by remember { mutableStateOf(SourceType.M3U) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("00:1A:79:") }

    fun save(list: List<Source>) {
        prefs.sources = list
        sources = list
        repo.reloadAsync()
    }

    SectionTitle("Agregar lista", Modifier.padding(start = 0.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("M3U / M3U8", type == SourceType.M3U) { type = SourceType.M3U }
        Chip("Xtream Codes", type == SourceType.XTREAM) { type = SourceType.XTREAM }
        Chip("Portal MAC", type == SourceType.MAC) { type = SourceType.MAC }
    }
    NeonField(name, { name = it }, "Nombre", keyboard = KeyboardType.Text)
    NeonField(
        url, { url = it },
        when (type) {
            SourceType.M3U -> "URL de la lista (http://…/lista.m3u)"
            SourceType.XTREAM -> "Servidor (http://host:puerto)"
            SourceType.MAC -> "URL del portal (http://host:puerto/c/)"
        }
    )
    if (type == SourceType.XTREAM) {
        NeonField(user, { user = it }, "Usuario", keyboard = KeyboardType.Text)
        NeonField(pass, { pass = it }, "Contraseña", password = true, keyboard = KeyboardType.Password)
    }
    if (type == SourceType.MAC) {
        NeonField(mac, { mac = it }, "Dirección MAC", keyboard = KeyboardType.Text)
    }
    NeonButton("Guardar lista") {
        if (url.isBlank()) { UiBus.message = "Escribe la URL"; return@NeonButton }
        val s = Source(
            type = type, name = name.ifBlank { "Lista ${sources.size + 1}" }, url = url.trim(),
            user = user.trim(), pass = pass, mac = mac.trim()
        )
        save(sources + s)
        name = ""; url = ""; user = ""; pass = ""
        UiBus.message = "Lista guardada. Cargando…"
    }

    SectionTitle("Mis listas (${sources.size})", Modifier.padding(start = 0.dp))
    if (repo.loading) Loading("Cargando listas…")
    repo.error?.let { Text(it, color = Danger, fontSize = 12.sp) }
    if (sources.isEmpty()) Text("No tienes listas todavía.", color = TextDim)
    sources.forEach { s ->
        Row(
            Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(s.name, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    "${s.type.name} · ${s.url}" + if (s.pluginId.isNotBlank()) " · plugin" else "",
                    color = TextDim, fontSize = 12.sp, maxLines = 1
                )
            }
            NeonButton("Borrar", secondary = true) { save(sources.filterNot { it.id == s.id }) }
        }
    }
    if (sources.isNotEmpty()) NeonButton("Recargar todo") { repo.reloadAsync() }

    var epgOn by remember { mutableStateOf(prefs.epgEnabled) }
    var epgUrl by remember { mutableStateOf(prefs.epgUrl) }
    SectionTitle("Guía de programación (EPG)", Modifier.padding(start = 0.dp))
    ToggleRow("Cargar guía", "Qué dan ahora y después en cada canal. Se toma de tu lista (url-tvg o Xtream).", epgOn) {
        epgOn = it; prefs.epgEnabled = it
    }
    NeonField(epgUrl, { epgUrl = it }, "Guía extra (XMLTV .xml o .xml.gz, opcional)")
    Text(
        when {
            repo.epgLoading -> "Cargando guía…"
            repo.epg != null -> "✓ Guía cargada: ${repo.epg?.channels} canales"
            else -> "Sin guía todavía"
        },
        color = if (repo.epg != null) Cyan else TextDim, fontSize = 12.sp
    )
    NeonButton("Guardar y actualizar guía", secondary = true) {
        prefs.epgUrl = epgUrl
        repo.scope.launch { repo.loadEpg() }
    }
}

// ---------------- TMDB ----------------
@Composable
private fun TmdbSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(prefs.tmdbKey) }
    var lang by remember { mutableStateOf(prefs.language) }
    var status by remember { mutableStateOf<String?>(null) }

    Text(
        "TMDB da las portadas, sinopsis, temporadas y la página de inicio estilo Netflix. Crea una cuenta gratis en themoviedb.org › Ajustes › API y pega la clave (API Key v3 o token de lectura v4).",
        color = TextDim
    )
    NeonField(key, { key = it }, "Clave API de TMDB", keyboard = KeyboardType.Text)
    Text("Idioma", color = Color.White)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        listOf("es-ES" to "Español (ES)", "es-MX" to "Español (LatAm)", "en-US" to "English").forEach { (c, n) ->
            Chip(n, lang == c) { lang = c }
        }
    }
    NeonButton("Guardar y probar") {
        prefs.tmdbKey = key
        prefs.language = lang
        scope.launch {
            status = "Probando…"
            status = runCatching { repo.tmdb.list("trending/all/day") }
                .fold({ "✓ Funciona · ${it.size} títulos en tendencia" }, { "✗ Error: ${it.message}" })
            repo.touch()
        }
    }
    status?.let { Text(it, color = if (it.startsWith("✓")) Cyan else Orange) }

    var omdbKey by remember { mutableStateOf(prefs.omdbKey) }
    var omdbStatus by remember { mutableStateOf<String?>(null) }
    SectionTitle("OMDb · notas de IMDb y Rotten Tomatoes", Modifier.padding(start = 0.dp))
    Text(
        "Pon en cada ficha ⭐ IMDb, 🍅 Rotten Tomatoes y Metacritic. Pide tu clave gratis en omdbapi.com › API Key (te llega por correo; 1,000 consultas al día).",
        color = TextDim
    )
    NeonField(omdbKey, { omdbKey = it }, "Clave de OMDb", keyboard = KeyboardType.Text)
    NeonButton("Guardar y probar OMDb") {
        prefs.omdbKey = omdbKey
        scope.launch {
            omdbStatus = "Probando…"
            omdbStatus = runCatching { repo.omdb.test() }.fold({ "✓ Funciona · Matrix: $it" }, { "✗ Error: ${it.message}" })
        }
    }
    omdbStatus?.let { Text(it, color = if (it.startsWith("✓")) Cyan else Orange) }

    SectionTitle("TVmaze · horarios de series", Modifier.padding(start = 0.dp))
    Text(
        "Ya está activo y no necesita clave. Da la hora y el canal o plataforma de cada episodio en Estrenos (📅), y la programación de la semana.",
        color = TextDim
    )
}

// ---------------- Addons ----------------
@Composable
private fun AddonsSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    val scope = rememberCoroutineScope()
    var addons by remember { mutableStateOf(prefs.addons) }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun install(u: String) {
        scope.launch {
            busy = true
            try {
                val a = Stremio.install(u)
                val list = addons.filterNot { it.manifestUrl == a.manifestUrl } + a
                prefs.addons = list
                addons = list
                repo.touch()
                UiBus.message = "Addon \"${a.name}\" instalado"
                url = ""
            } catch (e: Exception) {
                UiBus.message = "No se pudo instalar: ${e.message}"
            }
            busy = false
        }
    }

    Text(
        "Compatibles con addons de Stremio. Los enlaces torrent se reproducen a través de Real-Debrid o TorBox.",
        color = TextDim
    )
    NeonField(url, { url = it }, "URL del manifest (…/manifest.json)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NeonButton("Instalar") { if (url.isNotBlank()) install(url) }
    }
    if (busy) Loading("Instalando…")
    SectionTitle("Populares", Modifier.padding(start = 0.dp))
    listOf(
        "Cinemeta (catálogos)" to "https://v3-cinemeta.strem.io/manifest.json",
        "Torrentio Latino (enlaces en latino primero)" to "https://torrentio.strem.fun/providers=cinecalidad,mejortorrent,wolfmax4k,yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl,knaben,uindex|language=latino,spanish|qualityfilter=scr,cam,unknown/manifest.json",
        "OpenSubtitles (subtítulos)" to "https://opensubtitles-v3.strem.io/manifest.json"
    ).forEach { (n, u) ->
        val installed = addons.any { it.manifestUrl == u }
        MenuRow(n, if (installed) "Instalado ✓" else u, if (installed) Cyan else Orange) { if (!installed) install(u) }
    }
    SectionTitle("Instalados (${addons.size})", Modifier.padding(start = 0.dp))
    addons.forEach { a ->
        Column(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text(a.name, color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                "Recursos: ${a.resources.joinToString()} · Tipos: ${a.types.joinToString()}",
                color = TextDim, fontSize = 12.sp
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton(if (a.enabled) "Desactivar" else "Activar", secondary = a.enabled) {
                    val list = addons.map { if (it.manifestUrl == a.manifestUrl) it.copy(enabled = !it.enabled) else it }
                    prefs.addons = list; addons = list; repo.touch()
                }
                NeonButton("Quitar", secondary = true) {
                    val list = addons.filterNot { it.manifestUrl == a.manifestUrl }
                    prefs.addons = list; addons = list; repo.touch()
                }
            }
        }
    }
}

// ---------------- Plugins ----------------
@Composable
private fun PluginsSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    val scope = rememberCoroutineScope()
    var match by remember { mutableStateOf(prefs.pluginIptvMatch) }
    var adult by remember { mutableStateOf(prefs.pluginHideAdult) }
    var zap by remember { mutableStateOf(prefs.pluginZapping) }
    var cats by remember { mutableStateOf(prefs.pluginAddonCatalogs) }
    var packs by remember { mutableStateOf(prefs.plugins) }
    var url by remember { mutableStateOf("") }

    SectionTitle("Plugins incluidos", Modifier.padding(start = 0.dp))
    ToggleRow("Coincidencias IPTV", "En cada ficha muestra si el título está en tus listas", match) {
        match = it; prefs.pluginIptvMatch = it
    }
    ToggleRow("Control parental", "Oculta grupos para adultos (XXX, +18)", adult) {
        adult = it; prefs.pluginHideAdult = it; repo.touch()
    }
    ToggleRow("Zapping de canales", "Cambia de canal con ↑ ↓ o CH+ CH− en el control", zap) {
        zap = it; prefs.pluginZapping = it
    }
    ToggleRow("Catálogos de addons", "Muestra los catálogos de tus addons en Inicio", cats) {
        cats = it; prefs.pluginAddonCatalogs = it; repo.touch()
    }

    SectionTitle("Paquetes de plugins", Modifier.padding(start = 0.dp))
    Text(
        "Un paquete es un archivo JSON con listas y addons que se instalan juntos. Pega su URL:",
        color = TextDim
    )
    NeonField(url, { url = it }, "URL del plugin (.json)")
    NeonButton("Instalar plugin") {
        if (url.isBlank()) return@NeonButton
        scope.launch {
            UiBus.busy = "Instalando plugin…"
            try {
                val r = Plugins.fetch(url)
                prefs.plugins = packs + r.pack
                prefs.sources = prefs.sources + r.sources
                prefs.addons = prefs.addons + r.addons
                packs = prefs.plugins
                url = ""
                UiBus.message = "Plugin \"${r.pack.name}\": ${r.sources.size} listas y ${r.addons.size} addons"
                repo.reloadAsync()
            } catch (e: Exception) {
                UiBus.message = "No se pudo instalar: ${e.message}"
            } finally {
                UiBus.busy = null
            }
        }
    }
    packs.forEach { p ->
        Row(
            Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("${p.name} v${p.version}", color = Color.White, fontWeight = FontWeight.Bold)
                Text(p.author.ifBlank { p.url }, color = TextDim, fontSize = 12.sp, maxLines = 1)
            }
            NeonButton("Quitar", secondary = true) {
                prefs.plugins = packs.filterNot { it.id == p.id }
                prefs.sources = prefs.sources.filterNot { it.pluginId == p.id }
                prefs.addons = prefs.addons.filterNot { it.pluginId == p.id }
                packs = prefs.plugins
                repo.reloadAsync()
            }
        }
    }
}

// ---------------- Debrid ----------------
@Composable
private fun DebridSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    val scope = rememberCoroutineScope()
    var rdStatus by remember { mutableStateOf<String?>(null) }
    var tbStatus by remember { mutableStateOf<String?>(null) }
    var rdToken by remember { mutableStateOf("") }
    var tbKey by remember { mutableStateOf(prefs.torboxKey) }
    var device by remember { mutableStateOf<DeviceCode?>(null) }
    var pref by remember { mutableStateOf(prefs.debridPreferred) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        rdStatus = if (repo.rd.enabled) runCatching { "✓ " + repo.rd.user() }.getOrElse { "✗ ${it.message}" } else null
        tbStatus = if (repo.torbox.enabled) runCatching { "✓ " + repo.torbox.user() }.getOrElse { "✗ ${it.message}" } else null
    }

    LaunchedEffect(device) {
        val dc = device ?: return@LaunchedEffect
        val until = System.currentTimeMillis() + dc.expiresIn * 1000L
        while (System.currentTimeMillis() < until) {
            delay(dc.interval * 1000L)
            if (runCatching { repo.rd.pollDevice(dc) }.getOrDefault(false)) {
                device = null
                tick++
                UiBus.message = "Real-Debrid conectado"
                return@LaunchedEffect
            }
        }
        device = null
    }

    SectionTitle("Real-Debrid", Modifier.padding(start = 0.dp))
    Text(rdStatus ?: "Sin conectar", color = if (rdStatus?.startsWith("✓") == true) Cyan else TextDim)
    val dc = device
    if (dc != null) {
        Column(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(16.dp)) {
            Text("Entra desde tu teléfono o PC a:", color = TextDim)
            Text(dc.url, color = Cyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("y escribe este código:", color = TextDim, modifier = Modifier.padding(top = 8.dp))
            Text(dc.userCode, color = Orange, fontWeight = FontWeight.Black, fontSize = 34.sp)
            Loading("Esperando autorización…")
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("Conectar con código") {
                scope.launch {
                    runCatching { repo.rd.deviceCode() }
                        .onSuccess { device = it }
                        .onFailure { UiBus.message = "Error: ${it.message}" }
                }
            }
            if (repo.rd.enabled) NeonButton("Desconectar", secondary = true) { repo.rd.logout(); tick++ }
        }
    }
    Text("…o pega tu token de real-debrid.com/apitoken", color = TextDim, fontSize = 12.sp)
    NeonField(rdToken, { rdToken = it }, "Token API de Real-Debrid", password = true, keyboard = KeyboardType.Password)
    NeonButton("Guardar token", secondary = true) {
        if (rdToken.isNotBlank()) {
            repo.rd.logout(); prefs.rdToken = rdToken; rdToken = ""; tick++
        }
    }

    SectionTitle("TorBox", Modifier.padding(start = 0.dp))
    Text(tbStatus ?: "Sin conectar", color = if (tbStatus?.startsWith("✓") == true) Cyan else TextDim)
    Text("Copia tu API key en torbox.app › Settings", color = TextDim, fontSize = 12.sp)
    NeonField(tbKey, { tbKey = it }, "API key de TorBox", password = true, keyboard = KeyboardType.Password)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NeonButton("Guardar y verificar") { prefs.torboxKey = tbKey; tick++ }
        if (repo.torbox.enabled) NeonButton("Quitar", secondary = true) { prefs.torboxKey = ""; tbKey = ""; tick++ }
    }

    SectionTitle("Servicio preferido", Modifier.padding(start = 0.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Real-Debrid", pref == "rd") { pref = "rd"; prefs.debridPreferred = "rd" }
        Chip("TorBox", pref == "torbox") { pref = "torbox"; prefs.debridPreferred = "torbox" }
    }
    Text(
        "Si el preferido no está conectado se usa el otro automáticamente.",
        color = TextDim, fontSize = 12.sp
    )
}

// ---------------- Reproductor ----------------
@Composable
private fun PlayerSection() {
    val prefs = DannyApp.prefs
    val repo = DannyApp.repo
    var buffer by remember { mutableStateOf(prefs.buffer) }
    var aspect by remember { mutableStateOf(prefs.aspect) }
    var ua by remember { mutableStateOf(prefs.userAgent) }
    var ext by remember { mutableStateOf(prefs.externalPlayer) }
    var resume by remember { mutableStateOf(prefs.resume) }
    var linkLang by remember { mutableStateOf(prefs.linkLanguage) }
    var hideInc by remember { mutableStateOf(prefs.hideIncompatible) }
    var autoNext by remember { mutableStateOf(prefs.autoNext) }
    var autoSkip by remember { mutableStateOf(prefs.autoSkip) }

    Text("Idioma preferido de los enlaces", color = Color.White)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("latino" to "🇲🇽 Latino", "castellano" to "🇪🇸 Castellano", "ingles" to "🇺🇸 Inglés").forEach { (k, n) ->
            Chip(n, linkLang == k) { linkLang = k; prefs.linkLanguage = k }
        }
    }
    ToggleRow("Siguiente episodio automático", "Cuenta 10 s y sigue; tras 3 seguidos (1 de madrugada) pregunta «¿Sigues viendo?»", autoNext) {
        autoNext = it; prefs.autoNext = it
    }
    ToggleRow("Cambiar de enlace si falla", "Si un enlace no arranca, prueba solo el siguiente (hasta 3)", autoSkip) {
        autoSkip = it; prefs.autoSkip = it
    }
    ToggleRow(
        "Ocultar enlaces incompatibles",
        "Este equipo: hasta ${com.cinemapr.dannytv.data.DeviceCaps.maxHeight}p" +
            (if (com.cinemapr.dannytv.data.DeviceCaps.dolbyVision) " · Dolby Vision" else " · sin Dolby Vision") +
            (if (com.cinemapr.dannytv.data.DeviceCaps.hevc) " · HEVC" else " · sin HEVC"),
        hideInc
    ) { hideInc = it; prefs.hideIncompatible = it }

    Text("Búfer", color = Color.White)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("low" to "Bajo", "normal" to "Normal", "high" to "Alto").forEach { (k, n) ->
            Chip(n, buffer == k) { buffer = k; prefs.buffer = k }
        }
    }
    Text("Relación de aspecto inicial", color = Color.White)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("fit" to "Ajustar", "fill" to "Estirar", "zoom" to "Zoom").forEach { (k, n) ->
            Chip(n, aspect == k) { aspect = k; prefs.aspect = k }
        }
    }
    ToggleRow("Reanudar donde lo dejaste", "Películas y episodios continúan en el mismo punto", resume) {
        resume = it; prefs.resume = it
    }
    ToggleRow("Reproductor externo", "Abre los videos en VLC, MX Player u otro", ext) {
        ext = it; prefs.externalPlayer = it
    }
    NeonField(ua, { ua = it }, "User-Agent", keyboard = KeyboardType.Text)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NeonButton("Guardar User-Agent") { prefs.userAgent = ua; UiBus.message = "Guardado" }
        NeonButton("Restablecer", secondary = true) { ua = Const.UA; prefs.userAgent = Const.UA }
    }
    NeonButton("Borrar historial", secondary = true) { repo.clearHistory(); UiBus.message = "Historial borrado" }
    Text(
        "El reproductor soporta HLS (m3u8), DASH, MPEG-TS, MP4 y MKV, con pistas de audio, subtítulos y velocidad desde el botón ⚙.",
        color = TextDim, fontSize = 12.sp
    )
}

// ---------------- Actualización ----------------
@Composable
private fun UpdateSection() {
    val prefs = DannyApp.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(prefs.autoUpdate) }
    var rel by remember { mutableStateOf<Release?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }

    Text("Versión instalada: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Color.White)
    ToggleRow("Buscar actualizaciones al abrir", "Te avisa cuando hay una versión nueva", auto) {
        auto = it; prefs.autoUpdate = it
    }
    NeonButton("Buscar ahora") {
        scope.launch {
            status = "Buscando…"
            runCatching { Updater.latest() }
                .onSuccess { r ->
                    rel = r
                    status = when {
                        r == null -> "No hay versiones publicadas todavía."
                        r.isNewer -> "Nueva versión disponible: ${r.tag}"
                        else -> "Ya tienes la última versión (${r.tag})."
                    }
                }
                .onFailure { status = "Error: ${it.message}" }
        }
    }
    status?.let { Text(it, color = Cyan) }
    val r = rel
    if (r != null && r.isNewer) {
        if (r.notes.isNotBlank()) Text(r.notes, color = TextDim)
        val pr = progress
        if (pr != null) Loading("Descargando… ${(pr * 100).toInt()}%", pr)
        else NeonButton("Descargar e instalar") {
            scope.launch {
                progress = 0f
                try {
                    val f = Updater.download(ctx, r) { progress = it }
                    Updater.install(ctx, f)
                } catch (e: Exception) {
                    UiBus.message = "Error: ${e.message}"
                }
                progress = null
            }
        }
    }
    Text("Las actualizaciones salen de github.com/${Const.GITHUB_REPO}/releases", color = TextDim, fontSize = 12.sp)
}

// ---------------- Acerca de ----------------
@Composable
private fun AboutSection() {
    Logo(36)
    Text("Versión ${BuildConfig.VERSION_NAME}", color = Cyan)
    Text(
        "CinemaPR es un reproductor IPTV para Android y Android TV: listas M3U, Xtream Codes, portales MAC, fichas de TMDB, addons estilo Stremio, plugins, Real-Debrid y TorBox.",
        color = Color.White
    )
    Text(
        "CinemaPR no incluye ningún contenido. Tú agregas tus propias listas y servicios.",
        color = TextDim
    )
    Text("Repo: github.com/${Const.GITHUB_REPO}", color = Orange)
}

// ---------------- Pasar a Google TV ----------------
@Composable
private fun TransferSection() {
    val ctx = LocalContext.current
    val isTv = remember { com.cinemapr.dannytv.isTelevision(ctx) }
    var tvMode by remember { mutableStateOf(isTv) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            com.cinemapr.dannytv.core.ShareServer.onReceived = null
            com.cinemapr.dannytv.core.ShareServer.stop()
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("📺 Estoy en el TV", tvMode) { tvMode = true }
        Chip("📱 Estoy en el teléfono", !tvMode) { tvMode = false }
    }
    if (tvMode) ReceiveOnTv() else SendFromPhone()
}

/** En el TV: muestra un QR. El teléfono lo escanea con la cámara y listo. */
@Composable
private fun ReceiveOnTv() {
    val ctx = LocalContext.current
    val repo = DannyApp.repo
    val server = com.cinemapr.dannytv.core.ShareServer
    var url by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var received by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            server.start(ctx, com.cinemapr.dannytv.core.ShareServer.Mode.RECEIVE)
            url = server.receiveUrl()
            if (url == null) err = "Este TV no está conectado al Wi-Fi o a la red."
        } catch (e: Exception) {
            err = "No se pudo preparar: ${e.message}"
        }
        server.onReceived = { summary ->
            repo.scope.launch {
                received = summary
                UiBus.message = "✓ Recibido del teléfono: $summary"
                repo.refreshLibrary()
                val pending = DannyApp.prefs.str("pending_addon")
                if (pending.isNotBlank()) {
                    DannyApp.prefs.putStr("pending_addon", "")
                    runCatching { Stremio.install(pending) }.onSuccess { a ->
                        DannyApp.prefs.addons = DannyApp.prefs.addons.filterNot { it.manifestUrl == a.manifestUrl } + a
                    }
                }
                repo.reloadAsync()
                repo.touch()
            }
        }
    }

    Text("Recibir listas y cuentas en este TV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    err?.let { Text(it, color = Danger) }
    url?.let { u ->
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            com.cinemapr.dannytv.ui.components.QrCode(u, 230.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("1. Conecta el teléfono al mismo Wi-Fi.", color = Color.White)
                Text("2. Abre la cámara y apunta a este código.", color = Color.White, modifier = Modifier.padding(top = 6.dp))
                Text("3. Toca «Enviar todo desde mi app CinemaPR», o escribe ahí tu lista y tus claves.", color = Color.White, modifier = Modifier.padding(top = 6.dp))
                Text("Sin cámara: abre en el teléfono", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                Text(u, color = Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
    received?.let {
        Column(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(16.dp)) {
            Text("✓ Recibido", color = Cyan, fontWeight = FontWeight.Black, fontSize = 22.sp)
            Text(it, color = Color.White)
        }
    }
}

/** En el teléfono: pasar la app al TV, y cómo pasar las listas. */
@Composable
private fun SendFromPhone() {
    val ctx = LocalContext.current
    val server = com.cinemapr.dannytv.core.ShareServer
    var sharing by remember { mutableStateOf(false) }
    var ip by remember { mutableStateOf<String?>(null) }

    SectionTitle("1 · Instalar CinemaPR en el TV", Modifier.padding(start = 0.dp))
    Text(
        "En el Google TV: instala «Downloader» de Google Play y dale permiso en Ajustes › Apps › Seguridad › Fuentes desconocidas.",
        color = TextDim
    )
    if (!sharing) {
        NeonButton("Pasar la app desde este teléfono") {
            try {
                server.start(ctx, com.cinemapr.dannytv.core.ShareServer.Mode.SEND)
                ip = server.localIp()
                sharing = true
            } catch (e: Exception) {
                UiBus.message = "No se pudo activar: ${e.message}"
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(16.dp)) {
            if (ip == null) Text("Conecta el teléfono al Wi-Fi.", color = Danger)
            else {
                Text("En Downloader escribe:", color = TextDim)
                Text("$ip:${com.cinemapr.dannytv.core.ShareServer.PORT}", color = Cyan, fontWeight = FontWeight.Black, fontSize = 30.sp)
                Text("Deja esta pantalla abierta hasta que termine de bajar.", color = TextDim, fontSize = 12.sp)
            }
        }
        NeonButton("Detener", secondary = true) { server.stop(); sharing = false }
    }
    Text("Sin el teléfono, en Downloader:", color = TextDim, modifier = Modifier.padding(top = 6.dp))
    Text("github.com/${Const.GITHUB_REPO}/releases/latest/download/CinemaPR.apk", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)

    SectionTitle("2 · Pasar tus listas y cuentas", Modifier.padding(start = 0.dp))
    Text(
        "En el TV abre CinemaPR › Ajustes › Pasar a Google TV. Sale un código QR. Toca el botón y apunta la cámara al TV:",
        color = Color.White
    )
    val scanner = androidx.activity.compose.rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { r ->
        val text = r.contents ?: return@rememberLauncherForActivityResult
        val uri = android.net.Uri.parse(text)
        val pin = uri.getQueryParameter("pin")
        val host = uri.host
        if (host.isNullOrBlank() || pin.isNullOrBlank()) {
            UiBus.message = "Ese QR no es el de CinemaPR en el TV"
        } else {
            val port = if (uri.port > 0) uri.port else com.cinemapr.dannytv.core.ShareServer.PORT
            com.cinemapr.dannytv.MainActivity.pendingSend = "$host:$port" to pin
        }
    }
    NeonButton("📷 Escanear el QR del TV") {
        scanner.launch(
            com.journeyapps.barcodescanner.ScanOptions()
                .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                .setPrompt("Apunta al código QR que sale en el TV")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        )
    }
}
