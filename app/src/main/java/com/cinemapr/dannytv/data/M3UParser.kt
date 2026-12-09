package com.cinemapr.dannytv.data

object M3UParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")
    private val movieExt = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v", ".wmv")

    fun parse(text: String, sourceId: String): List<Item> = parse(java.io.StringReader(text), sourceId)

    fun parse(reader: java.io.Reader, sourceId: String): List<Item> {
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
                        sourceId = sourceId
                    )
                }
            }
        }
        return out
    }

    fun detectKind(url: String, group: String): Kind {
        val u = url.lowercase()
        val g = group.lowercase()
        return when {
            "/series/" in u -> Kind.SERIES
            "/movie/" in u -> Kind.MOVIE
            "serie" in g -> Kind.SERIES
            listOf("pelicul", "película", "movie", "vod", "film", "cine").any { it in g } -> Kind.MOVIE
            movieExt.any { u.substringBefore('?').endsWith(it) } -> Kind.MOVIE
            else -> Kind.LIVE
        }
    }
}
