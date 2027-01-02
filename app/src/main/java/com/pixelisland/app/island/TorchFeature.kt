package com.pixelisland.app.island

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.TorchInfo
import com.pixelisland.app.system.fraction
import com.pixelisland.app.system.levelFor

/** Latarka. */
internal object TorchFeature : IslandFeature {
    override val title = R.string.torch
    override val icon = Icons.Rounded.FlashlightOn

    override fun extraWidth(state: IslandState) = 40

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { SmallIcon(icon, IslandColors.Text) },
            end = {
                if (state.torch.maxLevel > 1) {
                    LevelBar(state.torch.fraction, IslandColors.Text, 30.dp)
                } else {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(IslandColors.Text))
                }
            },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        SmallIcon(icon, IslandColors.Text)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        TorchIsland(state.torch, state, actions)
    }
}

@Composable
private fun TorchIsland(torch: TorchInfo, state: IslandState, actions: IslandActions) {
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        PanelTop(state, stringResource(R.string.torch), if (torch.isOn && torch.maxLevel > 1) "${(torch.fraction * 100).toInt()}%" else "")
        Row(
            Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                if (torch.isOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                stringResource(if (torch.isOn) R.string.torch_turn_off else R.string.torch_turn_on),
                { actions.setTorch(!torch.isOn) },
                size = 48.dp, iconSize = 26.dp,
                container = if (torch.isOn) Color.White else IslandColors.Raised,
                content = if (torch.isOn) Color.Black else Color.White,
            )
            Spacer(Modifier.width(12.dp))
            if (torch.maxLevel > 1) {
                CapsuleSlider(
                    value = if (torch.isOn) torch.fraction else 0f,
                    label = stringResource(R.string.torch_brightness),
                    onChange = { actions.setTorchLevel(torch.levelFor(it)) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                OneLine(stringResource(if (torch.isOn) R.string.torch_on else R.string.torch_off), Modifier.weight(1f))
            }
        }
    }
}
