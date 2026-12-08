package com.cardrive

import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder

class TripService : Service(), LocationListener {
    companion object {
        const val ACTION = "com.cardrive.UPDATE"
        @Volatile var running = false
        @Volatile var tripId = 0L
    }
    private lateinit var db: Db
    private var last: Location? = null
    private var dist = 0.0
    private var max = 0.0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (running) return START_STICKY
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("trip", "Trip recording", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "trip").setContentTitle("Recording trip")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation).setOngoing(true).build()
        startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        db = Db(this); tripId = db.newTrip(); running = true
        try {
            getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
        } catch (e: SecurityException) { stopSelf() }
        return START_STICKY
    }

    override fun onLocationChanged(l: Location) {
        val kmh = l.speed * 3.6
        last?.let { dist += it.distanceTo(l) }
        last = l
        if (kmh > max) max = kmh
        db.addPoint(tripId, l.time, l.latitude, l.longitude, kmh, l.altitude, l.bearing, l.accuracy)
        sendBroadcast(Intent(ACTION).setPackage(packageName)
            .putExtra("kmh", kmh).putExtra("lat", l.latitude).putExtra("lon", l.longitude)
            .putExtra("dist", dist).putExtra("max", max))
    }

    override fun onDestroy() {
        if (running) {
            getSystemService(LocationManager::class.java).removeUpdates(this)
            db.finish(tripId, dist, max)
            running = false
        }
        super.onDestroy()
    }
}
