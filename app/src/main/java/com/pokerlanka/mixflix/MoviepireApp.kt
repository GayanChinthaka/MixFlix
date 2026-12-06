package com.pokerlanka.mixflix

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.pokerlanka.mixflix.core.network.NetworkModule

class MoviepireApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.init(this)
    }

    /** Images fade in instead of popping in once loaded. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(true)
            .build()
}
