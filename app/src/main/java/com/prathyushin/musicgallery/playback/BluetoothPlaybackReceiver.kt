package com.prathyushin.musicgallery.playback

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prathyushin.musicgallery.data.SessionStore

/**
 * Listens for Bluetooth ACL connect/disconnect events and signals [MusicPlaybackService]
 * to resume playback when the user has enabled "Auto-resume on Bluetooth" and music was
 * actively playing before disconnect.
 */
class BluetoothPlaybackReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val sessionStore = SessionStore(context.applicationContext)

        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                if (sessionStore.isBluetoothAutoResumeEnabled() && sessionStore.wasPlayingBeforeBtDisconnect()) {
                    dispatchResume(context)
                }
            }

            BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, BluetoothAdapter.STATE_DISCONNECTED)
                if (state == BluetoothAdapter.STATE_CONNECTED &&
                    sessionStore.isBluetoothAutoResumeEnabled() &&
                    sessionStore.wasPlayingBeforeBtDisconnect()
                ) {
                    dispatchResume(context)
                }
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                // MusicPlaybackService also tracks disconnect via AudioDeviceCallback;
                // no foreground start needed on disconnect.
            }
        }
    }

    private fun dispatchResume(context: Context) {
        runCatching {
            val serviceIntent = Intent(context.applicationContext, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_RESUME_BLUETOOTH
            }
            context.applicationContext.startService(serviceIntent)
        }
    }
}
