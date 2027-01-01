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
        // the test build: YouTube refuses every address, and a script stands for its player; empty, it's YouTube's real one
        if (BuildConfig.BUILD_TYPE == "smoke") java.io.File(filesDir, "pemutar.js").takeIf { it.exists() }?.let { Official.instead = it.readText().ifBlank { null }; com.vickvam.lumitube.yt.YouTube.instead = { throw org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("uji") } }
        Store.followNetwork()
        com.vickvam.lumitube.yt.Solver.start(this)
        Store.scope.launch(Dispatchers.IO) { com.vickvam.lumitube.yt.YouTube.warm() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (Store.fast) 0.12 else 0.22).build() }
        .allowRgb565(Store.fast).crossfade(!Store.fast).build()
}

