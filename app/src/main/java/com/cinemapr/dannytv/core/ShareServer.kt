package com.cinemapr.dannytv.core

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Mini servidor en el Wi-Fi de la casa.
 *  SEND (teléfono): "/" entrega el APK para instalarlo en el TV con Downloader.
 *  RECEIVE (TV):    "/?pin=…" página para el teléfono (se abre escaneando el QR),
 *                   "/import?pin=…" recibe todo desde la app del teléfono,
 *                   "/form?pin=…" recibe lo que se escriba en la página.
 */
object ShareServer {
    const val PORT = 8686
    enum class Mode { SEND, RECEIVE }

    private var server: ServerSocket? = null
    var mode: Mode = Mode.SEND
        private set
    var pin: String = ""
        private set
    /** Se llama (en otro hilo) cuando el TV recibe algo; recibe el resumen. */
    @Volatile var onReceived: ((String) -> Unit)? = null

    val running: Boolean get() = server?.isClosed == false

    fun start(ctx: Context, m: Mode) {
        if (running && mode == m) return
        stop()
        val app = ctx.applicationContext
        mode = m
        pin = (1000..9999).random().toString()
        val ss = ServerSocket(PORT)
        server = ss
        thread(isDaemon = true, name = "share-server") {
            while (!ss.isClosed) {
                val sock = try { ss.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { runCatching { handle(app, sock) } }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
    }

    /** Dirección para el QR del TV. */
    fun receiveUrl(): String? = localIp()?.let { "http://$it:$PORT/?pin=$pin" }

    // ---------------- HTTP mínimo ----------------
    private class Req(val method: String, val path: String, val query: Map<String, String>, val body: ByteArray)

    private fun readRequest(input: InputStream): Req? {
        val head = ByteArrayOutputStream()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
            if (head.size() > 32_000) return null
        }
        val lines = head.toString("UTF-8").split("\r\n")
        val first = lines.firstOrNull()?.split(" ") ?: return null
        val method = first.getOrNull(0) ?: return null
        val target = first.getOrNull(1) ?: "/"
        val len = lines.firstOrNull { it.startsWith("content-length:", true) }
            ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
        val body = ByteArray(len.coerceIn(0, 5_000_000))
        var read = 0
        while (read < body.size) {
            val n = input.read(body, read, body.size - read)
            if (n < 0) break
            read += n
        }
        val uri = Uri.parse("http://x$target")
        val q = uri.queryParameterNames.associateWith { uri.getQueryParameter(it).orEmpty() }
        return Req(method, uri.path ?: "/", q, body)
    }

    private fun respond(out: OutputStream, code: String, type: String, body: ByteArray) {
        out.write("HTTP/1.1 $code\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body)
        out.flush()
    }

    private fun html(out: OutputStream, body: String) =
        respond(out, "200 OK", "text/html; charset=utf-8", Page.wrap(body).toByteArray())

    private fun handle(ctx: Context, sock: Socket) {
        sock.use { s ->
            s.soTimeout = 20_000
            val req = readRequest(s.getInputStream()) ?: return
            val out = s.getOutputStream()
            if (mode == Mode.SEND) {
                if (req.path.startsWith("/config")) {
                    if (req.query["pin"] != pin) return respond(out, "403 Forbidden", "text/plain", "PIN".toByteArray())
                    return respond(out, "200 OK", "application/json; charset=utf-8", ConfigTransfer.export(Prefs(ctx)).toByteArray())
                }
                val apk = File(ctx.applicationInfo.sourceDir)
                out.write(
                    ("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\n" +
                        "Content-Length: ${apk.length()}\r\nContent-Disposition: attachment; filename=\"CinemaPR.apk\"\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                if (req.method != "HEAD") apk.inputStream().use { it.copyTo(out, 64 * 1024) }
                out.flush()
                return
            }
            // ---- RECEIVE (TV) ----
            if (req.query["pin"] != pin) {
                return html(out, "<h1>Código vencido</h1><p>Vuelve a escanear el QR que sale en el TV.</p>")
            }
            when (req.path) {
                "/import" -> {
                    val summary = runCatching { ConfigTransfer.import(Prefs(ctx), String(req.body, Charsets.UTF_8)) }
                    summary.onSuccess { onReceived?.invoke(it) }
                    respond(
                        out, if (summary.isSuccess) "200 OK" else "400 Bad Request", "text/plain; charset=utf-8",
                        (summary.getOrNull() ?: summary.exceptionOrNull()?.message ?: "Error").toByteArray()
                    )
                }
                "/form" -> {
                    val form = parseForm(String(req.body, Charsets.UTF_8))
                    val summary = applyForm(Prefs(ctx), form)
                    if (summary.isNotBlank()) onReceived?.invoke(summary)
                    html(out, Page.done(summary.ifBlank { "No escribiste nada." }))
                }
                else -> html(
                    out,
                    (if (req.query["noapp"] == "1") "<div class=\"card\" style=\"border:1px solid #FF6A00\"><b>No se pudo abrir CinemaPR en este teléfono.</b><p>Instálala o actualízala, o escribe tus datos abajo.</p></div>" else "") +
                        Page.form(pin)
                )
            }
        }
    }

    private fun parseForm(body: String): Map<String, String> =
        body.split('&').filter { '=' in it }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8").trim()
        }

    private fun applyForm(p: Prefs, f: Map<String, String>): String {
        val done = ArrayList<String>()
        val sources = p.sources.toMutableList()
        fun v(k: String) = f[k].orEmpty().trim()
        if (v("m3u").isNotBlank()) {
            sources += com.cinemapr.dannytv.data.Source(
                type = com.cinemapr.dannytv.data.SourceType.M3U,
                name = v("m3u_name").ifBlank { "Lista ${sources.size + 1}" }, url = v("m3u")
            ); done += "lista M3U"
        }
        if (v("xt_url").isNotBlank() && v("xt_user").isNotBlank()) {
            sources += com.cinemapr.dannytv.data.Source(
                type = com.cinemapr.dannytv.data.SourceType.XTREAM,
                name = v("xt_name").ifBlank { "Xtream ${sources.size + 1}" }, url = v("xt_url"),
                user = v("xt_user"), pass = f["xt_pass"].orEmpty()
            ); done += "Xtream"
        }
        if (v("mac_url").isNotBlank() && v("mac").isNotBlank()) {
            sources += com.cinemapr.dannytv.data.Source(
                type = com.cinemapr.dannytv.data.SourceType.MAC,
                name = v("mac_name").ifBlank { "Portal ${sources.size + 1}" }, url = v("mac_url"), mac = v("mac")
            ); done += "portal MAC"
        }
        p.sources = sources
        if (v("tmdb").isNotBlank()) { p.tmdbKey = v("tmdb"); done += "TMDB" }
        if (v("omdb").isNotBlank()) { p.omdbKey = v("omdb"); done += "OMDb" }
        if (v("rd").isNotBlank()) {
            p.rdRefresh = ""; p.rdClientId = ""; p.rdClientSecret = ""; p.rdToken = v("rd"); done += "Real-Debrid"
        }
        if (v("torbox").isNotBlank()) { p.torboxKey = v("torbox"); done += "TorBox" }
        if (v("addon").isNotBlank()) {
            p.putStr("pending_addon", v("addon")); done += "addon"
        }
        return done.joinToString(", ")
    }

    /** IP de este equipo en la red local (Wi-Fi o cable). */
    fun localIp(): String? {
        val candidates = ArrayList<Pair<String, String>>()
        runCatching {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates += ni.name to (addr.hostAddress ?: continue)
                    }
                }
            }
        }
        return (candidates.firstOrNull { it.first.startsWith("wlan") || it.first.startsWith("eth") } ?: candidates.firstOrNull())?.second
    }
}

/** Página que ve el teléfono al escanear el QR del TV. */
private object Page {
    fun wrap(body: String) = """<!DOCTYPE html><html lang="es"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>CinemaPR</title>
<style>
body{margin:0;background:#07070C;color:#fff;font-family:system-ui,sans-serif;padding:18px}
h1{margin:4px 0 6px;font-size:26px}h1 b{color:#FF6A00}h1 i{color:#00F0FF;font-style:normal}
h2{font-size:16px;color:#00F0FF;margin:22px 0 8px}p{color:#A3A3B5}
.big{display:block;text-align:center;background:linear-gradient(90deg,#FF6A00,#FF8A1F);color:#000;font-weight:800;
padding:16px;border-radius:30px;text-decoration:none;font-size:17px;margin:14px 0}
input{width:100%;box-sizing:border-box;background:#12121B;border:1px solid #1C1C29;color:#fff;border-radius:10px;padding:12px;margin:4px 0;font-size:15px}
input:focus{border-color:#00F0FF;outline:none}
button{width:100%;background:#00F0FF;color:#000;border:0;border-radius:30px;padding:15px;font-weight:800;font-size:16px;margin-top:18px}
.card{background:#12121B;border-radius:16px;padding:14px;margin-top:10px}
</style></head><body><h1><b>CINEMA</b><i>PR</i></h1>$body</body></html>"""

    fun form(pin: String) = """
<p>Estás conectado a CinemaPR en tu TV.</p>
<a class="big" id="app" href="#">📲 Enviar todo desde mi app CinemaPR</a>
<script>
var h=location.host, fb=encodeURIComponent('http://'+h+'/?pin=$pin&noapp=1');
document.getElementById('app').href='intent://send?host='+h+'&pin=$pin#Intent;scheme=cinemapr;package=com.cinemapr.dannytv;S.browser_fallback_url='+fb+';end';
</script>
<p>Pasa tus listas, addons, favoritos, TMDB, Real-Debrid y TorBox de una vez. Necesita CinemaPR <b>1.0.10 o más nueva</b> en este teléfono.</p>
<p>Más fácil: en el teléfono abre CinemaPR › Ajustes › Pasar a Google TV › <b>📷 Escanear el QR del TV</b>.</p>
<h2>…o escríbelo aquí y se pasa al TV</h2>
<form method="post" action="/form?pin=$pin">
<div class="card"><b>Lista M3U</b>
<input name="m3u_name" placeholder="Nombre (opcional)"><input name="m3u" placeholder="http://…/lista.m3u" inputmode="url"></div>
<div class="card"><b>Xtream Codes</b>
<input name="xt_url" placeholder="Servidor http://host:puerto" inputmode="url">
<input name="xt_user" placeholder="Usuario"><input name="xt_pass" placeholder="Contraseña" type="password"></div>
<div class="card"><b>Portal MAC</b>
<input name="mac_url" placeholder="http://host:puerto/c/" inputmode="url"><input name="mac" placeholder="00:1A:79:…"></div>
<div class="card"><b>Cuentas</b>
<input name="tmdb" placeholder="Clave de TMDB"><input name="omdb" placeholder="Clave de OMDb (notas IMDb y 🍅)"><input name="rd" placeholder="Token de Real-Debrid" type="password">
<input name="torbox" placeholder="API key de TorBox" type="password"></div>
<div class="card"><b>Addon</b><input name="addon" placeholder="https://…/manifest.json" inputmode="url"></div>
<button type="submit">Enviar al TV</button></form>"""

    fun done(summary: String) = """<h2>✓ Enviado al TV</h2><p>$summary</p><p>Ya puedes mirar tu TV.</p>
<a class="big" href="javascript:history.back()">Enviar algo más</a>"""
}
