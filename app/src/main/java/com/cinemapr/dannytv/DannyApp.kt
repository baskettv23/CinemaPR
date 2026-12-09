package com.cinemapr.dannytv

import android.app.Application
import com.cinemapr.dannytv.core.Prefs
import com.cinemapr.dannytv.data.Repo

class DannyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repo = Repo(prefs)
    }

    companion object {
        lateinit var prefs: Prefs
        lateinit var repo: Repo
    }
}
