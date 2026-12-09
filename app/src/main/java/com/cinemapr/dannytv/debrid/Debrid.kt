package com.cinemapr.dannytv.debrid

import com.cinemapr.dannytv.core.HttpException
import com.cinemapr.dannytv.core.Net
import com.cinemapr.dannytv.core.Prefs
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val videoExt = listOf(".mkv", ".mp4", ".avi", ".m4v", ".mov", ".ts", ".webm", ".wmv")
private fun isVideo(name: String) = videoExt.any { name.lowercase().endsWith(it) }
private fun magnet(hash: String) = "magnet:?xt=urn:btih:$hash"

data class DeviceCode(val deviceCode: String, val userCode: String, val url: String, val interval: Int, val expiresIn: Int)

class RealDebrid(private val prefs: Prefs) {
    private val api = "https://api.real-debrid.com/rest/1.0"
    private val oauth = "https://api.real-debrid.com/oauth/v2"
    private val openClientId = "X245A4XAIBGVM"

    val enabled: Boolean get() = prefs.rdToken.isNotBlank()

    private fun auth() = mapOf("Authorization" to "Bearer ${prefs.rdToken}")

    private suspend fun <T> withRefresh(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        if (e.code == 401 && prefs.rdRefresh.isNotBlank()) {
            refresh()
            block()
        } else throw e
    }

    private suspend fun get(path: String) = withRefresh { Net.get("$api$path", auth()) }
    private suspend fun post(path: String, form: Map<String, String>) = withRefresh { Net.postForm("$api$path", form, auth()) }

    suspend fun user(): String {
        val o = JSONObject(get("/user"))
        val exp = o.optString("expiration").take(10)
        return "${o.optString("username")} · ${o.optString("type")}" + if (exp.isNotBlank()) " · vence $exp" else ""
    }

    // ----- Login por código (ideal para TV) -----
    suspend fun deviceCode(): DeviceCode {
        val o = JSONObject(Net.get("$oauth/device/code?client_id=$openClientId&new_credentials=yes"))
        return DeviceCode(o.getString("device_code"), o.getString("user_code"),
            o.optString("verification_url", "https://real-debrid.com/device"),
            o.optInt("interval", 5), o.optInt("expires_in", 600))
    }

    /** Devuelve true cuando el usuario ya autorizó y se guardó el token. */
    suspend fun pollDevice(dc: DeviceCode): Boolean {
        val creds = try {
            JSONObject(Net.get("$oauth/device/credentials?client_id=$openClientId&code=${dc.deviceCode}"))
        } catch (e: IOException) {
            return false
        }
        val cid = creds.optString("client_id")
        val secret = creds.optString("client_secret")
        if (cid.isBlank() || secret.isBlank()) return false
        val tok = JSONObject(Net.postForm("$oauth/token", mapOf(
            "client_id" to cid, "client_secret" to secret, "code" to dc.deviceCode,
            "grant_type" to "http://oauth.net/grant_type/device/1.0"
        )))
        prefs.rdClientId = cid
        prefs.rdClientSecret = secret
        prefs.rdToken = tok.getString("access_token")
        prefs.rdRefresh = tok.optString("refresh_token")
        return true
    }

    private suspend fun refresh() {
        val tok = JSONObject(Net.postForm("$oauth/token", mapOf(
            "client_id" to prefs.rdClientId, "client_secret" to prefs.rdClientSecret,
            "code" to prefs.rdRefresh, "grant_type" to "http://oauth.net/grant_type/device/1.0"
        )))
        prefs.rdToken = tok.getString("access_token")
        prefs.rdRefresh = tok.optString("refresh_token", prefs.rdRefresh)
    }

    fun logout() {
        prefs.rdToken = ""; prefs.rdRefresh = ""; prefs.rdClientId = ""; prefs.rdClientSecret = ""
    }

    // ----- Resolver -----
    suspend fun resolve(hash: String, fileIdx: Int?, onStatus: (String) -> Unit): String {
        onStatus("Enviando a Real-Debrid…")
        val id = JSONObject(post("/torrents/addMagnet", mapOf("magnet" to magnet(hash)))).getString("id")
        var info = JSONObject(get("/torrents/info/$id"))
        var tries = 0
        while (info.optString("status") == "magnet_conversion" && tries++ < 15) {
            delay(1500); info = JSONObject(get("/torrents/info/$id"))
        }
        val files = info.optJSONArray("files") ?: JSONArray()
        val fileId = pickFile(files, fileIdx, "path", "bytes", "id")
        if (info.optString("status") == "waiting_files_selection") {
            post("/torrents/selectFiles/$id", mapOf("files" to fileId))
        }
        tries = 0
        while (true) {
            info = JSONObject(get("/torrents/info/$id"))
            when (val st = info.optString("status")) {
                "downloaded" -> break
                "error", "magnet_error", "virus", "dead" -> throw IOException("Real-Debrid: $st")
                else -> {
                    if (tries++ > 8) throw IOException("No está en caché de Real-Debrid (${info.optInt("progress")}% descargado). Prueba otro enlace.")
                    onStatus("Real-Debrid: $st ${info.optInt("progress")}%")
                    delay(2000)
                }
            }
        }
        val link = info.getJSONArray("links").getString(0)
        onStatus("Desbloqueando enlace…")
        return JSONObject(post("/unrestrict/link", mapOf("link" to link))).getString("download")
    }
}

class TorBox(private val prefs: Prefs) {
    private val api = "https://api.torbox.app/v1/api"
    val enabled: Boolean get() = prefs.torboxKey.isNotBlank()
    private fun auth() = mapOf("Authorization" to "Bearer ${prefs.torboxKey}")

    suspend fun user(): String {
        val d = JSONObject(Net.get("$api/user/me", auth())).optJSONObject("data") ?: return "Conectado"
        val plan = when (d.optInt("plan")) { 1 -> "Essential"; 2 -> "Pro"; 3 -> "Standard"; else -> "Free" }
        return "${d.optString("email")} · $plan"
    }

    suspend fun resolve(hash: String, fileIdx: Int?, onStatus: (String) -> Unit): String {
        onStatus("Enviando a TorBox…")
        val created = JSONObject(Net.postMultipart("$api/torrents/createtorrent", mapOf("magnet" to magnet(hash)), auth()))
        val data = created.optJSONObject("data") ?: throw IOException(created.optString("detail", "TorBox no aceptó el torrent"))
        val tid = data.optString("torrent_id").ifBlank { data.optString("id") }
        var tries = 0
        while (true) {
            val r = JSONObject(Net.get("$api/torrents/mylist?id=$tid&bypass_cache=true", auth()))
            val t = r.optJSONObject("data") ?: r.optJSONArray("data")?.optJSONObject(0)
                ?: throw IOException("TorBox: torrent no encontrado")
            val ready = t.optBoolean("download_finished") || t.optBoolean("download_present")
            val files = t.optJSONArray("files") ?: JSONArray()
            if (ready && files.length() > 0) {
                val fid = pickFile(files, fileIdx, "name", "size", "id")
                onStatus("Generando enlace…")
                val dl = JSONObject(Net.get("$api/torrents/requestdl?token=${prefs.torboxKey}&torrent_id=$tid&file_id=$fid&zip_link=false"))
                return dl.optString("data").ifBlank { throw IOException("TorBox no devolvió enlace") }
            }
            if (tries++ > 8) throw IOException("No está en caché de TorBox (${(t.optDouble("progress", 0.0) * 100).toInt()}%). Prueba otro enlace.")
            onStatus("TorBox: ${t.optString("download_state", "preparando")}")
            delay(2000)
        }
        @Suppress("UNREACHABLE_CODE")
        throw IOException("TorBox: tiempo agotado")
    }
}

/** Elige el archivo: el índice que indica el addon o el video más grande. */
private fun pickFile(files: JSONArray, fileIdx: Int?, nameKey: String, sizeKey: String, idKey: String): String {
    if (files.length() == 0) return "all"
    if (fileIdx != null && fileIdx in 0 until files.length()) {
        val f = files.getJSONObject(fileIdx)
        if (isVideo(f.optString(nameKey))) return f.optString(idKey)
    }
    var best: JSONObject? = null
    for (i in 0 until files.length()) {
        val f = files.getJSONObject(i)
        if (!isVideo(f.optString(nameKey))) continue
        if (best == null || f.optLong(sizeKey) > best.optLong(sizeKey)) best = f
    }
    return (best ?: files.getJSONObject(0)).optString(idKey)
}
