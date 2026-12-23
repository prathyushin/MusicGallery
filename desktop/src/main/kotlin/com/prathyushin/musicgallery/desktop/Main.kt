package com.prathyushin.musicgallery.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import javax.imageio.ImageIO

fun main() = application {
    val engine = remember { DesktopAudioEngine() }
    val windowIcon = remember {
        runCatching {
            DesktopLibraryScanner::class.java.getResourceAsStream("/icon.png")?.use {
                BitmapPainter(ImageIO.read(it).toComposeImageBitmap())
            }
        }.getOrNull()
    }

    DisposableEffect(Unit) {
        onDispose { engine.close() }
    }

    Window(
        onCloseRequest = {
            engine.close()
            exitApplication()
        },
        title = "Music Gallery",
        icon = windowIcon,
        state = rememberWindowState(width = 1200.dp, height = 780.dp),
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            when {
                event.key == Key.Spacebar -> {
                    engine.togglePlayPause()
                    true
                }
                event.isCtrlPressed && event.key == Key.DirectionRight -> {
                    engine.next()
                    true
                }
                event.isCtrlPressed && event.key == Key.DirectionLeft -> {
                    engine.previous()
                    true
                }
                else -> false
            }
        }
    ) {
        DesktopMusicGalleryApp(engine)
    }
}
