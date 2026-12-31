package com.pixelisland.app

import android.app.Application
import com.pixelisland.app.data.IslandRepository

class PixelIslandApp : Application() {
    override fun onCreate() {
        super.onCreate()
        IslandRepository.initialize(this)
    }
}
