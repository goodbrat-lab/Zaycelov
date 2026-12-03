package ru.zaycelov.app

import android.app.Application
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class ZaycelovApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        container = AppContainer(this)
        // Share 150 MB disk-cached OkHttpClient & proper User-Agent with MapLibre native tile requests
        HttpRequestUtil.setOkHttpClient(container.okHttpClient)
    }
}
