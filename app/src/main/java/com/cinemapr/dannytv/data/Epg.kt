package com.cinemapr.dannytv.data

import android.util.Xml
import com.cinemapr.dannytv.core.Net
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

data class Programme(val start: Long, val end: Long, val title: String, val desc: String) {
    fun progress(now: Long): Float = if (end > start) ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f
}

/** Guía de programación (XMLTV) ya filtrada a los canales de tus listas y a las próximas 24 horas. */
class EpgData(private val byId: Map<String, List<Programme>>, private val nameToId: Map<String, String>) {
    val channels: Int get() = byId.size

    fun programmes(i: Item): List<Programme>? =
        i.epgId.takeIf { it.isNotBlank() }?.let { byId[it.lowercase()] }
            ?: nameToId[EpgLoader.normName(i.title)]?.let { byId[it] }

    fun nowNext(i: Item, now: Long = System.currentTimeMillis()): Pair<Programme?, Programme?> {
        val list = programmes(i) ?: return null to null
        val idx = list.indexOfFirst { it.start <= now && it.end > now }
        if (idx < 0) return null to list.firstOrNull { it.start > now }
        return list[idx] to list.getOrNull(idx + 1)
    }
}

object EpgLoader {

    fun normName(s: String): String {
        var t = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        t = t.replace(Regex("""^\s*\[?[a-z]{2,4}]?\s*[|:]\s*"""), "") // "us | ", "mx: "
        t = t.replace(Regex("""\b(fhd|uhd|hd|sd|4k|hevc|h265|backup|\(.*?\)|\[.*?])\b"""), " ")
        return t.replace(Regex("[^a-z0-9]"), "")
    }


    private fun unzip(raw: InputStream): InputStream {
        val b = BufferedInputStream(raw, 64 * 1024)
        b.mark(4)
        val m1 = b.read()
        val m2 = b.read()
        b.reset()
        return if (m1 == 0x1f && m2 == 0x8b) GZIPInputStream(b, 64 * 1024) else b
    }

    /**
     * Lee varias guías y se queda solo con los canales que tienes (por tvg-id o por nombre)
     * y con lo que empieza en las próximas 24 h, para no gastar memoria.
     */
    suspend fun load(urls: List<String>, channels: List<Item>): EpgData {
        val wantedIds = channels.mapNotNull { it.epgId.takeIf { e -> e.isNotBlank() }?.lowercase() }.toHashSet()
        val wantedNames = channels.map { normName(it.title) }.filter { it.isNotBlank() }.toHashSet()
        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val fmtNoZone = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
        fun time(s: String): Long? {
            val v = s.trim()
            return runCatching { fmt.parse(v)?.time }.getOrNull()
                ?: runCatching { fmtNoZone.parse(v.take(14))?.time }.getOrNull()
        }
        val byId = HashMap<String, ArrayList<Programme>>()
        val nameToId = HashMap<String, String>()
        val now = System.currentTimeMillis()
        val from = now - 2 * 3600_000L
        val to = now + 24 * 3600_000L

        for (url in urls.distinct()) {
            runCatching {
                Net.streamBytes(url) { raw ->
                    val keep = HashSet<String>()
                    var sawChannels = false
                    val p = Xml.newPullParser()
                    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    p.setInput(unzip(raw), null)
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG) {
                            when (p.name) {
                                "channel" -> {
                                    sawChannels = true
                                    val id = p.getAttributeValue(null, "id").orEmpty().lowercase()
                                    var wanted = id in wantedIds
                                    // nombres del canal
                                    var depth = 1
                                    while (depth > 0) {
                                        ev = p.next()
                                        if (ev == XmlPullParser.START_TAG) {
                                            depth++
                                            if (p.name == "display-name") {
                                                val n = normName(p.nextText()); depth--
                                                if (n in wantedNames) { nameToId.putIfAbsent(n, id); wanted = true }
                                            }
                                        } else if (ev == XmlPullParser.END_TAG) depth--
                                        else if (ev == XmlPullParser.END_DOCUMENT) break
                                    }
                                    if (wanted) keep += id
                                }
                                "programme" -> {
                                    val ch = p.getAttributeValue(null, "channel").orEmpty().lowercase()
                                    val start = time(p.getAttributeValue(null, "start").orEmpty())
                                    val stop = time(p.getAttributeValue(null, "stop").orEmpty())
                                    val take = (!sawChannels || ch in keep || ch in wantedIds) &&
                                        start != null && stop != null && stop > from && start < to
                                    var title = ""
                                    var desc = ""
                                    var depth = 1
                                    while (depth > 0) {
                                        ev = p.next()
                                        if (ev == XmlPullParser.START_TAG) {
                                            depth++
                                            if (take && p.name == "title" && title.isEmpty()) { title = p.nextText().trim(); depth-- }
                                            else if (take && p.name == "desc" && desc.isEmpty()) { desc = p.nextText().trim().take(400); depth-- }
                                        } else if (ev == XmlPullParser.END_TAG) depth--
                                        else if (ev == XmlPullParser.END_DOCUMENT) break
                                    }
                                    if (take) byId.getOrPut(ch) { ArrayList() } += Programme(start!!, stop!!, title, desc)
                                }
                            }
                        }
                        ev = p.next()
                    }
                }
            }
        }
        byId.values.forEach { l -> l.sortBy { it.start } }
        return EpgData(byId, nameToId)
    }
}
