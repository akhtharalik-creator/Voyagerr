package com.cardrive

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BtReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val dev: BluetoothDevice? = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val saved = c.getSharedPreferences("p", 0).getString("dev", null) ?: return // no device chosen yet
        if (dev?.address != saved) return
        when (i.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                c.startForegroundService(Intent(c, TripService::class.java))
                // Bring the dashboard to the front
                c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> c.stopService(Intent(c, TripService::class.java))
        }
    }
}
