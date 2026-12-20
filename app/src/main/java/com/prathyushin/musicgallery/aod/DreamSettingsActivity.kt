package com.prathyushin.musicgallery.aod

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer

/**
 * Configuration activity linked from Android's Display -> Screen Saver picker
 * for MusicStandByDreamService.
 */
class DreamSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SessionStore(applicationContext)
        val customization = store.loadCustomization()

        setContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                var keepBright by remember { mutableStateOf(store.isStandByKeepBrightEnabled()) }
                var redNightstand by remember { mutableStateOf(store.isStandByRedNightstandEnabled()) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF070A10))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "StandBy OLED Console",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Customize how Music Gallery appears when your phone is charging or docked.",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 14.sp
                    )

                    LiquidGlassContainer(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Keep Bright While Charging",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Off by default for dim OLED bedside viewing.",
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 12.sp
                                    )
                                }
                                Switch(
                                    checked = keepBright,
                                    onCheckedChange = {
                                        keepBright = it
                                        store.setStandByKeepBrightEnabled(it)
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Low-Lux Red Nightstand Shift",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Shifts portrait nightstand text to deep red in dark rooms.",
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 12.sp
                                    )
                                }
                                Switch(
                                    checked = redNightstand,
                                    onCheckedChange = {
                                        redNightstand = it
                                        store.setStandByRedNightstandEnabled(it)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            runCatching { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Android Screen Saver Settings")
                    }
                    Button(
                        onClick = { finish() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}
