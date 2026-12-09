package com.cinemapr.dannytv.data

object M3UParser {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")
    private val movieExt = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v", ".wmv")

    fun parse(text: String, sourceId: String): List<Item> {
        val out = ArrayList<Item>()
        var info: String? = null
        var n = 0
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> info = line
                line.startsWith("#") -> Unit
                else -> {
                    val meta = info ?: "#EXTINF:-1,${line.substringAfterLast('/')}"
                    info = null
                    val attrs = attr.findAll(meta).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val headerPart = meta.replace(attr, "")
                    val title = headerPart.substringAfter(",", "").trim()
                        .ifBlank { attrs["tvg-name"].orEmpty() }
                        .ifBlank { "Canal ${n + 1}" }
                    val group = attrs["group-title"].orEmpty().ifBlank { "General" }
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
