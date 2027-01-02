package com.vickvam.lumimusic

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.vickvam.lumimusic.yt.Solver
import com.vickvam.lumimusic.yt.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Store.start(this)
        Downloads.start(this)
        Sources.start(this)
        Now.start(this)
        Store.followNetwork()
        Solver.start(this)
        // the phone can make the PO Tokens YouTube asks for; a system without its own WebView keeps to the older ways
        val canToken = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_WEBVIEW)
        if (canToken) {
            com.vickvam.lumimusic.yt.PoTokens.start(this)
            YouTube.tokens = com.vickvam.lumimusic.yt.PoTokens
        }
        Store.scope.launch(Dispatchers.IO) { YouTube.warm(); if (canToken) com.vickvam.lumimusic.yt.PoTokens.warm() }
    }
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (Store.fast) 0.12 else 0.22).build() }.allowRgb565(Store.fast).crossfade(!Store.fast).build()
}
