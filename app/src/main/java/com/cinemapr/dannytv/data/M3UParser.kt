package com.cinemapr.dannytv.data

object M3UParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")
    private val movieExt = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v", ".wmv")

    fun parse(text: String, sourceId: String): List<Item> = parse(java.io.StringReader(text), sourceId)

    /** Dirección de la guía (url-tvg / x-tvg-url) que trae la cabecera #EXTM3U de la última lista leída. */
    @Volatile var lastEpgUrl: String? = null

    fun parse(reader: java.io.Reader, sourceId: String): List<Item> {
        lastEpgUrl = null
        val out = ArrayList<Item>()
        var info: String? = null
        var n = 0
        val groups = HashMap<String, String>()
        val br = if (reader is java.io.BufferedReader) reader else java.io.BufferedReader(reader, 64 * 1024)
        while (true) {
            val raw = br.readLine() ?: break
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    lastEpgUrl = attr.findAll(line).firstOrNull { it.groupValues[1].lowercase() in setOf("url-tvg", "x-tvg-url", "tvg-url") }
                        ?.groupValues?.get(2)?.split(',')?.firstOrNull()?.trim()?.ifBlank { null }
                }
                line.startsWith("#EXTINF", ignoreCase = true) -> info = line
                line.length > 4000 -> Unit
                line.startsWith("#") -> Unit
                else -> {
                    val meta = info ?: "#EXTINF:-1,${line.substringAfterLast('/')}"
                    info = null
                    val attrs = attr.findAll(meta).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val headerPart = meta.replace(attr, "")
                    val title = headerPart.substringAfter(",", "").trim()
                        .ifBlank { attrs["tvg-name"].orEmpty() }
                        .ifBlank { "Canal ${n + 1}" }
                    val g0 = attrs["group-title"].orEmpty().ifBlank { "General" }
                    val group = groups.getOrPut(g0) { g0 }
                    out += Item(
                        id = "$sourceId-${n++}",
                        title = title,
                        poster = attrs["tvg-logo"]?.ifBlank { null },
                        group = group,
                        url = line,
                        kind = detectKind(line, group),
                        sourceId = sourceId,
                        epgId = attrs["tvg-id"].orEmpty()
                    )
                }
            }
        }
        return out
    }

    fun detectKind(url: String, group: String): Kind {
        val u = url.lowercase().substringBefore('?')
        val g = group.lowercase()
        val isFile = movieExt.any { u.endsWith(it) }
        return when {
            "/series/" in u -> Kind.SERIES
            "/movie/" in u || "/movies/" in u -> Kind.MOVIE
            // Solo con un archivo de video (.mp4, .mkv…): los canales en vivo con grupo "Cine" siguen en En vivo
            isFile && ("serie" in g || Regex("""s\d{1,2}\s?e\d{1,3}""").containsMatchIn(u)) -> Kind.SERIES
            isFile -> Kind.MOVIE
            else -> Kind.LIVE
        }
    }
}
