package com.pixelisland.app.island.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelisland.app.R
import com.pixelisland.app.island.IslandContent

/**
 * Wbudowana treść wyspy: informuje, że wyspa działa. Jest pokazywana, dopóki żaden
 * inny moduł nie opublikuje treści o wyższym priorytecie.
 */
object StatusContent : IslandContent {

    override val id: String = "status"
    override val priority: Int = 0
    override val expandedContentHeight: Dp = 72.dp

    private val activeDotColor = Color(0xFF3DDC84)

    @Composable
    override fun Compact(modifier: Modifier) {
        // Zwinięta wyspa celowo nic nie rysuje: to sama czarna "tabletka" wokół aparatu.
    }

    @Composable
    override fun Expanded(modifier: Modifier) {
        Row(
            modifier = modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(activeDotColor),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.island_status_title),
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.island_status_hint),
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 13.sp,
                )
            }
        }
    }
}
