package com.redmiwatch.navcopilot.hud.gnavi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.hud.cockpit.HudDoctorIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudMapIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudSearchIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudWatchIcon
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

/** Clean 4-tab G Navigation bottom dock (>=56dp touch height, blocked badge on Settings). */
@Composable
fun GnaviBottomNavBar(
    activeTab: GnaviBottomTab,
    doctorBlockedCount: Int,
    onSelectTab: (GnaviBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.overlayCardBg,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.divider)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                GnaviBottomTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val tint = if (selected) palette.chipSelectedFg else palette.textSecondary
                    val pillBg = if (selected) palette.chipSelectedBg else Color.Transparent

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .clickable { onSelectTab(tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box {
                                when (tab) {
                                    GnaviBottomTab.HOME -> HudSearchIcon(tint = tint, modifier = Modifier.size(20.dp))
                                    GnaviBottomTab.NAVIGATE -> HudMapIcon(tint = tint, modifier = Modifier.size(20.dp))
                                    GnaviBottomTab.WATCH -> HudWatchIcon(tint = tint, modifier = Modifier.size(20.dp))
                                    GnaviBottomTab.SETTINGS -> HudDoctorIcon(tint = tint, modifier = Modifier.size(20.dp))
                                }
                                if (tab == GnaviBottomTab.SETTINGS && doctorBlockedCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 8.dp, y = (-5).dp)
                                            .widthIn(min = 16.dp)
                                            .height(16.dp)
                                            .clip(CircleShape)
                                            .background(palette.wazeHazardBg)
                                            .border(1.dp, palette.overlayCardBg, CircleShape)
                                            .padding(horizontal = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = doctorBlockedCount.toString(),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = tab.labelVi,
                                color = tint,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
