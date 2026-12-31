package com.pixelisland.app.system

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

/** Compose potrzebuje cyklu życia, który zwykle daje Activity. Okno wyspy ma własny. */
internal class OverlayLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    init {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    /** Przy zgaszonym ekranie Compose stoi: żadnych animacji ani odświeżania w tle. */
    fun setActive(active: Boolean) {
        registry.currentState = if (active) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
