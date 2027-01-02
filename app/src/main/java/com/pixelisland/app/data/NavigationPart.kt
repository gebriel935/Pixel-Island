package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.NavigationInfo

/** Wskazówki z map. */
internal class NavigationPart(private val store: IslandStore) {

    fun set(info: NavigationInfo) {
        if (!store.current.options.navigation) return
        val isNewStep = store.current.navigation.instruction != info.instruction
        store.update { it.copy(navigation = info) }
        if (isNewStep && !store.current.expanded) store.showPopup(IslandPopup.NAVIGATION, 4_500L)
    }

    fun clear() = store.update { it.copy(navigation = NavigationInfo()) }
}
