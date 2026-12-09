package com.cinemapr.dannytv.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.core.Const
import com.cinemapr.dannytv.data.Item
import com.cinemapr.dannytv.data.Kind

object PlayerQueue {
    var items: List<Item> = emptyList()
    var index: Int = 0
    var current: Item? = null
}

object Launcher {
    fun play(ctx: Context, item: Item, url: String, queue: List<Item> = listOf(item)) {
        if (DannyApp.prefs.externalPlayer) {
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(url), "video/*")
                .putExtra("title", item.title)
            runCatching { ctx.startActivity(Intent.createChooser(i, "Abrir con")) }
            return
        }
        PlayerQueue.items = queue
        PlayerQueue.index = queue.indexOfFirst { it.key == item.key }.coerceAtLeast(0)
        PlayerQueue.current = item
        ctx.startActivity(
            Intent(ctx, PlayerActivity::class.java)
                .putExtra(Const.EXTRA_URL, url)
                .putExtra(Const.EXTRA_TITLE, item.title)
                .putExtra(Const.EXTRA_LIVE, item.kind == Kind.LIVE)
        )
    }
}
