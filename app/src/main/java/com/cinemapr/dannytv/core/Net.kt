package com.cinemapr.dannytv.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, msg: String) : IOException(msg)

object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun exec(req: Request): String {
        client.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}: ${body.take(160)}")
            return body
        }
    }

    private fun builder(url: String, headers: Map<String, String>): Request.Builder {
        val b = Request.Builder().url(url)
        if (headers.keys.none { it.equals("User-Agent", true) }) b.header("User-Agent", Const.UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        return b
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) { exec(builder(url, headers).get().build()) }

    /** Lee la respuesta poco a poco (sin cargarla entera en memoria). */
    suspend fun <T> stream(url: String, headers: Map<String, String> = emptyMap(), block: (java.io.Reader) -> T): T =
        withContext(Dispatchers.IO) {
            client.newCall(builder(url, headers).get().build()).execute().use { r ->
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}")
                val body = r.body ?: throw IOException("Respuesta vacía")
                block(body.charStream())
            }
        }

    /** Igual que stream() pero en bytes (para guías .xml.gz). */
    suspend fun <T> streamBytes(url: String, block: (java.io.InputStream) -> T): T =
        withContext(Dispatchers.IO) {
            client.newCall(builder(url, emptyMap()).get().build()).execute().use { r ->
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}")
                val body = r.body ?: throw IOException("Respuesta vacía")
                block(body.byteStream())
            }
        }

    suspend fun postForm(url: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val fb = FormBody.Builder()
            form.forEach { (k, v) -> fb.add(k, v) }
            exec(builder(url, headers).post(fb.build()).build())
        }

    suspend fun postJson(url: String, json: String): String =
        withContext(Dispatchers.IO) {
            val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
            exec(builder(url, emptyMap()).post(body).build())
        }

    suspend fun postMultipart(url: String, parts: Map<String, String>, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            parts.forEach { (k, v) -> mb.addFormDataPart(k, v) }
            val body: RequestBody = mb.build()
            exec(builder(url, headers).post(body).build())
        }

    suspend fun download(url: String, dest: File, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            client.newCall(builder(url, emptyMap()).build()).execute().use { r ->
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}")
                val body = r.body ?: throw IOException("Respuesta vacía")
                val total = body.contentLength()
                dest.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        var done = 0L
                        while (input.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            done += read
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
            dest
        }
}
