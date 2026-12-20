package com.prathyushin.musicgallery.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer

/**
 * Shared Jetpack Compose per-widget configuration Activity (`reconfigurable|configuration_optional`).
 *
 * Strictly initializes RESULT_CANCELED before user confirmation and returns RESULT_OK + triggers
 * immediate widget refresh on save so both instant-placement launchers and Samsung One UI work cleanly.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val cancelResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(Activity.RESULT_CANCELED, cancelResult)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val store = SessionStore(applicationContext)
        val initial = store.loadWidgetConfig(appWidgetId)
        val customization = store.loadCustomization()

        setContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                var selectedTheme by remember { mutableStateOf(initial.theme) }
                var glassOpacity by remember { mutableFloatStateOf(initial.glassOpacity) }
                var cornerProfile by remember { mutableStateOf(initial.cornerProfile) }
                var showAudioBadge by remember { mutableStateOf(initial.showAudioBadge) }
                var showWaveform by remember { mutableStateOf(initial.showWaveform) }
                var showChronometer by remember { mutableStateOf(initial.showChronometer) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF070A10))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Customize Widget",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Live Preview Header
                    val previewBg = when (selectedTheme) {
                        WidgetSurfaceTheme.AMOLED_PURE_BLACK -> Brush.linearGradient(
                            listOf(Color.Black, Color.Black)
                        )
                        WidgetSurfaceTheme.LIQUID_CLEAR -> Brush.linearGradient(
                            listOf(
                                Color(0xFF102038).copy(alpha = glassOpacity),
                                Color(0xFF08101C).copy(alpha = glassOpacity)
                            )
                        )
                        WidgetSurfaceTheme.MATERIAL_YOU -> Brush.linearGradient(
                            listOf(
                                Color(0xFF1E324A).copy(alpha = glassOpacity),
                                Color(0xFF121A26).copy(alpha = glassOpacity)
                            )
                        )
                        WidgetSurfaceTheme.LIQUID_GLASS_DYNAMIC -> Brush.linearGradient(
                            listOf(
                                Color(0xFF1A4B5C).copy(alpha = glassOpacity),
                                Color(0xFF102458).copy(alpha = glassOpacity)
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .clip(RoundedCornerShape(cornerProfile.radiusDp.dp))
                            .background(previewBg)
                            .border(
                                1.dp,
                                Color.White.copy(alpha = 0.24f),
                                RoundedCornerShape(cornerProfile.radiusDp.dp)
                            )
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.CenterStart),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Now Playing Preview",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append(selectedTheme.label)
                                    if (showAudioBadge) append(" · FLAC")
                                    if (showChronometer) append(" · 01:24")
                                },
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Surface Theme Selector
                    LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Surface Theme",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            WidgetSurfaceTheme.entries.forEach { theme ->
                                val selected = theme == selectedTheme
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) Color.White.copy(alpha = 0.16f)
                                            else Color.White.copy(alpha = 0.04f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) Color(0xFF64DBE8) else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { selectedTheme = theme }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = theme.label,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (selected) {
                                        Text(
                                            text = "Active",
                                            color = Color(0xFF64DBE8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optical Opacity & Corner Profile
                    LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Glass Opacity · ${(glassOpacity * 100).toInt()}%",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = glassOpacity,
                                onValueChange = { glassOpacity = it },
                                valueRange = 0.45f..1.0f
                            )
                            Text(
                                text = "Corner Profile",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WidgetCornerProfile.entries.forEach { profile ->
                                    val selected = profile == cornerProfile
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) Color(0xFF3781FC).copy(alpha = 0.35f)
                                                else Color.White.copy(alpha = 0.06f)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) Color(0xFF64DBE8) else Color.White.copy(alpha = 0.12f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { cornerProfile = profile }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = profile.label.substringBefore(" "),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Information Density Toggles
                    LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Audio Quality Badge (FLAC / Bitrate)", color = Color.White, fontSize = 14.sp)
                                Switch(checked = showAudioBadge, onCheckedChange = { showAudioBadge = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Stepped Waveform Bar", color = Color.White, fontSize = 14.sp)
                                Switch(checked = showWaveform, onCheckedChange = { showWaveform = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Live Elapsed Chronometer", color = Color.White, fontSize = 14.sp)
                                Switch(checked = showChronometer, onCheckedChange = { showChronometer = it })
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val newConfig = WidgetVisualConfig(
                                theme = selectedTheme,
                                glassOpacity = glassOpacity,
                                cornerProfile = cornerProfile,
                                showAudioBadge = showAudioBadge,
                                showWaveform = showWaveform,
                                showChronometer = showChronometer
                            )
                            store.saveWidgetConfig(appWidgetId, newConfig)
                            WidgetUpdater.refreshAllInstalledWidgets(applicationContext)
                            val okResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            setResult(Activity.RESULT_OK, okResult)
                            finish()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply / Add Widget", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
