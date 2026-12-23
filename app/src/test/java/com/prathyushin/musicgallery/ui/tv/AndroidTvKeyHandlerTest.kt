package com.prathyushin.musicgallery.ui.tv

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AndroidTvKeyHandlerTest {

    @Test
    fun mediaTransportKeysMapGlobally() {
        assertEquals(
            TvPlaybackKeyAction.TOGGLE_PLAY_PAUSE,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, onNowPlayingStage = false)
        )
        assertEquals(
            TvPlaybackKeyAction.PLAY,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_PLAY)
        )
        assertEquals(
            TvPlaybackKeyAction.PAUSE,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_PAUSE)
        )
        assertEquals(
            TvPlaybackKeyAction.NEXT,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_NEXT)
        )
        assertEquals(
            TvPlaybackKeyAction.PREVIOUS,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        )
        assertEquals(
            TvPlaybackKeyAction.SEEK_FORWARD,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
        )
        assertEquals(
            TvPlaybackKeyAction.SEEK_BACKWARD,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_MEDIA_REWIND)
        )
    }

    @Test
    fun dpadLeftRightSeeksOnlyOnNowPlayingStage() {
        assertNull(mapTvKeyCodeToAction(KeyEvent.KEYCODE_DPAD_RIGHT, onNowPlayingStage = false))
        assertNull(mapTvKeyCodeToAction(KeyEvent.KEYCODE_DPAD_LEFT, onNowPlayingStage = false))

        assertEquals(
            TvPlaybackKeyAction.SEEK_FORWARD,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_DPAD_RIGHT, onNowPlayingStage = true)
        )
        assertEquals(
            TvPlaybackKeyAction.SEEK_BACKWARD,
            mapTvKeyCodeToAction(KeyEvent.KEYCODE_DPAD_LEFT, onNowPlayingStage = true)
        )
    }
}
