package com.cinemapr.dannytv.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cinemapr.dannytv.BuildConfig
import org.json.JSONObject
import java.io.File

data class Release(val tag: String, val code: Int, val apkUrl: String, val notes: String) {
    val isNewer: Boolean get() = code > BuildConfig.VERSION_CODE
}

object Updater {
    suspend fun latest(): Release? {
        val o = JSONObject(Net.get("https://api.github.com/repos/${Const.GITHUB_REPO}/releases/latest",
            mapOf("Accept" to "application/vnd.github+json")))
        val tag = o.optString("tag_name")
        val code = tag.substringAfterLast('.').toIntOrNull() ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        var apk: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk")) apk = a.optString("browser_download_url")
        }
        return Release(tag, code, apk ?: return null, o.optString("body"))
    }

    suspend fun download(ctx: Context, r: Release, onProgress: (Float) -> Unit): File {
        val f = File(ctx.cacheDir, "CinemaPR-update.apk")
        return Net.download(r.apkUrl, f, onProgress)
    }

    fun install(ctx: Context, file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
