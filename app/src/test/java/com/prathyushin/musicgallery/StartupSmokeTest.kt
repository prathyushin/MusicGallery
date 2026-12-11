package com.prathyushin.musicgallery

import android.content.ComponentName
import android.os.Binder
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupSmokeTest {

    @Test
    fun mainActivity_launchesWithoutCrash() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val component = ComponentName(app, MusicPlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(component, Binder())

        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun musicPlaybackService_createsWithoutCrash() {
        val controller = Robolectric.buildService(MusicPlaybackService::class.java).create()
        val service = controller.get()
        assertNotNull(service)
        controller.destroy()
    }
}
