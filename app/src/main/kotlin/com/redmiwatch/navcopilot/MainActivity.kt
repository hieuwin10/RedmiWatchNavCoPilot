package com.redmiwatch.navcopilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bus = (application as NavCoPilotApplication).orchestrationBus
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF000000),
                    surface = Color(0xFF12161C),
                    primary = Color(0xFF1A73E8),
                    secondary = Color(0xFF00E676),
                    error = Color(0xFFFF1744)
                )
            ) {
                M0CockpitBootstrapScreen(bus = bus)
            }
        }
    }
}

@Composable
private fun M0CockpitBootstrapScreen(bus: CrossAppOrchestrationBus) {
    val watchMode by bus.watchMapColorMode.collectAsState()
    val watchRotation by bus.watchDisplayRotation.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "RedmiWatch Nav CoPilot",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "M0 Skeleton Ready • Android Auto Coolwalk × Gnavi × Waze Mod",
            color = Color(0xFF90CAF9),
            fontSize = 14.sp
        )

        Surface(
            color = Color(0xFF12161C),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Target Watch: Redmi Watch 5 Lite (410×502 AMOLED)",
                    color = Color(0xFF00E676),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Text(
                    text = "Watch Color Mode: ${watchMode.name}",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Text(
                    text = "Watch Display Rotation: ${watchRotation.degrees}°",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val modes = WatchMapColorMode.entries
                            val next = modes[(modes.indexOf(watchMode) + 1) % modes.size]
                            bus.setWatchMapColorMode(next)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A73E8))
                    ) {
                        Text("Switch Watch Mode")
                    }
                    Button(
                        onClick = {
                            val rots = WatchDisplayRotation.entries
                            val next = rots[(rots.indexOf(watchRotation) + 1) % rots.size]
                            bus.setWatchDisplayRotation(next)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238))
                    ) {
                        Text("Rotate Watch ${watchRotation.degrees}°")
                    }
                }
            }
        }
    }
}
