package com.harpia.noticias

import android.app.Application
import com.harpia.noticias.data.Store
import com.harpia.noticias.push.PushWorker

class NewsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        PushWorker.createChannel(this)
        if (!Store.backgroundPaused()) PushWorker.schedule(this)
    }
}
