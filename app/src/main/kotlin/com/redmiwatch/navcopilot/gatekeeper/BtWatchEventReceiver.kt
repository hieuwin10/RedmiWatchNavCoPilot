package com.redmiwatch.navcopilot.gatekeeper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.redmiwatch.navcopilot.NavCoPilotApplication

class BtWatchEventReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? NavCoPilotApplication ?: return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

        val profileState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
            .takeIf { it != -1 }

        app.gatekeeper.onBluetoothEvent(
            action = action,
            deviceMac = device?.address,
            deviceName = runCatching { device?.name }.getOrNull(),
            profileState = profileState
        )
    }
}
