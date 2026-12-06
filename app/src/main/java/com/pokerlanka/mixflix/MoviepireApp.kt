package com.pokerlanka.mixflix

import android.app.Application
import com.pokerlanka.mixflix.core.network.NetworkModule

class MoviepireApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.init(this)
    }
}
