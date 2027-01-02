package com.vickvam.lumitube

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Store.start(this)
        Downloads.start(this)
        Now.start(this)
        Store.followNetwork()
        com.vickvam.lumitube.yt.Solver.start(this)
        // the phone can make the PO Tokens YouTube asks for; the television's system has no WebView, and there it stays off
        val canToken = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_WEBVIEW)
        if (canToken) {
            com.vickvam.lumitube.yt.PoTokens.start(this)
            com.vickvam.lumitube.yt.YouTube.tokens = com.vickvam.lumitube.yt.PoTokens
        }
        Store.scope.launch(Dispatchers.IO) { com.vickvam.lumitube.yt.YouTube.warm(); if (canToken) com.vickvam.lumitube.yt.PoTokens.warm() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (Store.fast) 0.12 else 0.22).build() }
        .allowRgb565(Store.fast).crossfade(!Store.fast).build()
}

