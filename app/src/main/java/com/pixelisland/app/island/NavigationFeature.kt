package com.pixelisland.app.island

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.NavigationInfo

/** Wskazówki z map. */
internal object NavigationFeature : IslandFeature {
    override val title = R.string.navigation
    override val icon = Icons.Rounded.Navigation

    override fun extraWidth(state: IslandState) = 62

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { Picture(state.navigation.maneuver, icon, 23.dp, RoundedCornerShape(6.dp), tint = IslandColors.Blue) },
            end = { Label(state.navigation.distance.ifBlank { stringResource(R.string.navigation_short) }) },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        Picture(state.navigation.maneuver, icon, size, CircleShape, tint = IslandColors.Blue)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        Box(Modifier.pressable { actions.openNavigation(state.navigation) }) {
            NavigationIsland(state.navigation, state, width)
        }
    }
}

@Composable
internal fun NavigationIsland(navigation: NavigationInfo, state: IslandState, width: Dp) {
    PicturePanel(
        state, width,
        topStart = navigation.distance,
        topEnd = navigation.summary,
        picture = {
            Picture(navigation.maneuver, Icons.Rounded.Navigation, PictureSize, RoundedCornerShape(14.dp), tint = IslandColors.Blue)
        },
        modifier = Modifier.padding(bottom = 20.dp),
        topColor = IslandColors.Green,
    ) {
        Text(
            navigation.instruction,
            style = IslandType.Title,
            color = IslandColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
