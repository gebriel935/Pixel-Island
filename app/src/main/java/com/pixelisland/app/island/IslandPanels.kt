package com.pixelisland.app.island

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.panels

/** Jedna rzecz naraz. Kropki na dole pokazują, że przesunięcie w bok prowadzi do kolejnych. */
@Composable
internal fun ExpandedIsland(panel: IslandPanel, state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
    Box(Modifier.fillMaxWidth()) {
        when (panel) {
            IslandPanel.CALL -> CallFeature.Panel(state, width, accent, actions)
            IslandPanel.NAVIGATION -> NavigationFeature.Panel(state, width, accent, actions)
            IslandPanel.LIVE -> LiveFeature.Panel(state, width, accent, actions)
            IslandPanel.MEDIA -> MediaFeature.Panel(state, width, accent, actions)
            IslandPanel.TIMER -> TimerFeature.Panel(state, width, accent, actions)
            IslandPanel.STOPWATCH -> StopwatchFeature.Panel(state, width, accent, actions)
            IslandPanel.TORCH -> TorchFeature.Panel(state, width, accent, actions)
            IslandPanel.NOTIFICATION -> NotificationPanel(state, width, actions)
            IslandPanel.QUICK -> QuickIsland(state, actions)
        }
        val available = state.panels()
        if (available.size > 1 && !state.replying) {
            PageDots(available.size, available.indexOf(panel), Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp))
        }
    }
}

@Composable
private fun PageDots(count: Int, selected: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { index ->
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (index == selected) 0.95f else 0.3f)),
            )
        }
    }
}
