package com.pixelisland.app

import android.app.Application
import com.pixelisland.app.core.AppContainer

/**
 * Klasa aplikacji. Tworzy [AppContainer] – jedyne miejsce, w którym składamy współdzielone
 * obiekty (ustawienia, kontroler wyspy). Dzięki temu ekran ustawień i usługa dostępności
 * pracują na tym samym stanie.
 */
class PixelIslandApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
