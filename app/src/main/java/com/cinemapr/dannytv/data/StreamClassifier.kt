package com.cinemapr.dannytv.data

import android.media.MediaCodecList
import java.text.Normalizer

enum class Lang(val label: String, val flag: String) {
    LATINO("Latino", "🇲🇽"),
    CASTELLANO("Castellano", "🇪🇸"),
    ESPANOL("Español", "🗣"),
    INGLES("Inglés", "🇺🇸"),
    ORIGINAL("Original", "🎬")
}

data class StreamTags(
    val lang: Lang,
    val height: Int?,
    val hdr: Boolean,
    val dv: Boolean,
    val hevc: Boolean,
    val sizeGb: Double?,
    val audio: String?,
    val cached: Boolean,
    val compatible: Boolean
) {
    val quality: String?
        get() = when {
            height == null -> null
            height >= 2160 -> "4K"
            else -> "${height}p"
        }
}

/** Lo que el equipo puede decodificar (se mira una vez al abrir la app). */
object DeviceCaps {
    @Volatile var maxHeight: Int = 2160
    @Volatile var dolbyVision: Boolean = true
    @Volatile var hevc: Boolean = true
    @Volatile var detected = false

    fun detect() {
        runCatching {
            val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
            val video = setOf("video/hevc", "video/avc", "video/av01", "video/x-vnd.on2.vp9")
            val uhd = decoders.any { info ->
                info.supportedTypes.any { t ->
                    t.lowercase() in video && runCatching {
                        info.getCapabilitiesForType(t).videoCapabilities?.isSizeSupported(3840, 2160) == true
                    }.getOrDefault(false)
                }
            }
            maxHeight = if (uhd) 2160 else 1080
            dolbyVision = decoders.any { i -> i.supportedTypes.any { it.equals("video/dolby-vision", true) } }
            hevc = decoders.any { i -> i.supportedTypes.any { it.equals("video/hevc", true) } }
            detected = true
        }
    }
}

/** Lee el título del enlace: idioma, calidad, HDR/DV, códec, tamaño, audio y si está en caché del Debrid. */
object StreamClassifier {
    private val latino = Regex("""\b(lat|latino|latam|latinoamerica|latinoamericano|es-419|es-mx)\b""")
    private val castellano = Regex("""castellano|\bcast\b|\[esp]|\besp\b|\bes-es\b""")
    private val espanol = Regex("""\bspanish\b|\bespanol\b|\bspa\b|\bdual\b""")
    private val ingles = Regex("""\benglish\b|\beng\b""")
    private val subs = Regex("""\b(multi ?)?(subs?|subtitles|subtitulos|subtitulado)\b[)\]]?\s*[(\[][^)\]]*[)\]]|💬[^\n|]*""")
    private val size = Regex("""(\d+(?:[.,]\d+)?)\s*(gb|gib|mb|mib)\b""")
    private val r2160 = Regex("""\b(2160p|4k|uhd)\b""")
    private val r1440 = Regex("""\b1440p\b""")
    private val r1080 = Regex("""\b(1080p|1080i|fhd)\b""")
    private val r720 = Regex("""\b720p\b""")
    private val r480 = Regex("""\b(576p|480p|360p|sd|dvdrip)\b""")
    private val hdr = Regex("""\bhdr(10)?\+?\b|\bhlg\b""")
    private val dv = Regex("""\bdv\b|dolby ?vision|\bdovi\b""")
    private val hevc = Regex("""\bhevc\b|\bx265\b|\bh\.?265\b""")
    private val latinProviders = listOf("cinecalidad")
    private val spainProviders = listOf("mejortorrent", "wolfmax4k", "wolfmax")

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    fun classify(opt: StreamOption): StreamTags {
        val raw = opt.title
        val t = norm(raw)
        val audioPart = subs.replace(t, " ")
        val flagsAudio = subs.replace(raw, " ")

        val lang = when {
            latino.containsMatchIn(audioPart) || "🇲🇽" in flagsAudio || latinProviders.any { it in t } -> Lang.LATINO
            castellano.containsMatchIn(audioPart) || spainProviders.any { it in t } -> Lang.CASTELLANO
            "🇪🇸" in flagsAudio -> Lang.CASTELLANO
            espanol.containsMatchIn(audioPart) -> Lang.ESPANOL
            ingles.containsMatchIn(audioPart) || "🇬🇧" in flagsAudio || "🇺🇸" in flagsAudio -> Lang.INGLES
            else -> Lang.ORIGINAL
        }
        val height = when {
            r2160.containsMatchIn(t) -> 2160
            r1440.containsMatchIn(t) -> 1440
            r1080.containsMatchIn(t) -> 1080
            r720.containsMatchIn(t) -> 720
            r480.containsMatchIn(t) -> 480
            else -> null
        }
        val isHdr = hdr.containsMatchIn(t)
        val isDv = dv.containsMatchIn(t)
        val isHevc = hevc.containsMatchIn(t)
        val gb = size.findAll(t).lastOrNull()?.let { m ->
            val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let null
            if (m.groupValues[2].startsWith("m")) n / 1024.0 else n
        }
        val audio = when {
            "atmos" in t -> "Atmos"
            "truehd" in t -> "TrueHD"
            Regex("""dts-?hd|dts-?x""").containsMatchIn(t) -> "DTS-HD"
            Regex("""\bdts\b""").containsMatchIn(t) -> "DTS"
            Regex("""\bddp|eac3|e-ac-3|dd\+""").containsMatchIn(t) -> "DD+"
            Regex("""\bac3\b|\bdd5|\bdd 5|\bdd2""").containsMatchIn(t) -> "DD"
            Regex("""\baac\b""").containsMatchIn(t) -> "AAC"
            else -> null
        }
        val cached = "rd+" in t || "tb+" in t || "⚡" in raw || "[cached]" in t || "instant" in t
        val compatible = (height == null || height <= DeviceCaps.maxHeight) &&
            (!isDv || isHdr || DeviceCaps.dolbyVision) &&
            (!isHevc || DeviceCaps.hevc)
        return StreamTags(lang, height, isHdr, isDv, isHevc, gb, audio, cached, compatible)
    }

    private fun langScore(l: Lang, pref: String): Int = when (pref) {
        "castellano" -> when (l) { Lang.CASTELLANO -> 0; Lang.ESPANOL -> 1; Lang.LATINO -> 2; Lang.INGLES, Lang.ORIGINAL -> 3 }
        "ingles" -> when (l) { Lang.INGLES, Lang.ORIGINAL -> 0; Lang.ESPANOL -> 2; else -> 1 }
        else -> when (l) { Lang.LATINO -> 0; Lang.ESPANOL -> 1; Lang.CASTELLANO -> 2; Lang.INGLES, Lang.ORIGINAL -> 3 }
    }

    /** Ordena: compatibles primero, luego el idioma preferido, en caché, y mejor calidad. Mantiene el orden del addon en empates. */
    fun rank(opts: List<StreamOption>, pref: String): List<Pair<StreamOption, StreamTags>> =
        opts.map { it to classify(it) }.sortedWith(
            compareBy<Pair<StreamOption, StreamTags>>(
                { !it.second.compatible },
                { langScore(it.second.lang, pref) },
                { if (it.second.cached || it.first.url != null) 0 else 1 },
                { -(it.second.height ?: 0) }
            )
        )
}
