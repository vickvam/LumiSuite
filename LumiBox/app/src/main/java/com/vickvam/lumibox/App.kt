package com.vickvam.lumibox

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Store.start(this)
        Downloads.start()
        Now.start(this)
        Store.followNetwork()
    }
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (Store.fast) 0.12 else 0.22).build() }.allowRgb565(Store.fast).crossfade(!Store.fast).build()
}
