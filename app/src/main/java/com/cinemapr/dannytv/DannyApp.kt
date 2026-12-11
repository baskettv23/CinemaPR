package com.cinemapr.dannytv

import android.app.Application
import android.os.Build
import android.util.Log
import com.cinemapr.dannytv.core.Prefs
import com.cinemapr.dannytv.data.Repo
import java.io.File

class DannyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        isTv = isTelevision(this)
        prefs = Prefs(this)
        repo = Repo(prefs)
        Thread { com.cinemapr.dannytv.data.DeviceCaps.detect() }.start()
        runCatching { com.cinemapr.dannytv.core.ReleaseWorker.schedule(this) }
    }

    /** Si la app se cierra, guarda el error para mostrarlo la próxima vez. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val info = "CinemaPR ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "Hilo: ${t.name}\n\n" + Log.getStackTraceString(e)
                crashFile(this).writeText(info.take(6000))
            }
            previous?.uncaughtException(t, e)
        }
    }

    companion object {
        lateinit var prefs: Prefs
        lateinit var repo: Repo
        /** Google TV / Android TV: sin zoom al enfocar y desplazamiento fijo. */
        var isTv: Boolean = false
        fun crashFile(app: android.content.Context) = File(app.filesDir, "last_crash.txt")
    }
}
