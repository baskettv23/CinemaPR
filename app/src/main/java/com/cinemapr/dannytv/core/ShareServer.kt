package com.cinemapr.dannytv.core

import android.content.Context
import android.net.Uri
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Mini servidor en la red Wi-Fi de la casa:
 *  - "/"              entrega el APK instalado (para bajarlo en el TV con Downloader)
 *  - "/config?pin=…"  entrega listas y ajustes para importarlos en el TV
 */
object ShareServer {
    const val PORT = 8686
    private var server: ServerSocket? = null
    var pin: String = ""
        private set

    val running: Boolean get() = server?.isClosed == false

    fun start(ctx: Context) {
        if (running) return
        val app = ctx.applicationContext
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

    private fun handle(ctx: Context, sock: Socket) {
        sock.use { s ->
            s.soTimeout = 15_000
            val input = BufferedReader(InputStreamReader(s.getInputStream()))
            val request = input.readLine() ?: return
            while (true) {
                val h = input.readLine() ?: break
                if (h.isEmpty()) break
            }
            val path = request.split(" ").getOrNull(1) ?: "/"
            val out = s.getOutputStream()
            if (path.startsWith("/config")) {
                val given = Uri.parse("http://x$path").getQueryParameter("pin")
                if (given != pin) {
                    val body = "PIN incorrecto".toByteArray()
                    out.write("HTTP/1.1 403 Forbidden\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                } else {
                    val body = ConfigTransfer.export(Prefs(ctx)).toByteArray()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                }
            } else {
                val apk = File(ctx.applicationInfo.sourceDir)
                out.write(
                    ("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\n" +
                        "Content-Length: ${apk.length()}\r\nContent-Disposition: attachment; filename=\"CinemaPR.apk\"\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                if (!request.startsWith("HEAD")) apk.inputStream().use { it.copyTo(out, 64 * 1024) }
            }
            out.flush()
        }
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
