package com.cardrive

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.*
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private lateinit var map: MapView
    private lateinit var speed: TextView
    private lateinit var info: TextView
    private lateinit var list: ListView
    private lateinit var db: Db
    private var trips = listOf<Trip>()
    private var selected = -1L
    private val live = Polyline().apply { outlinePaint.color = Color.CYAN; outlinePaint.strokeWidth = 10f }

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            speed.text = "%.0f".format(i.getDoubleExtra("kmh", 0.0))
            info.text = "%.2f km  |  max %.0f km/h".format(i.getDoubleExtra("dist", 0.0) / 1000, i.getDoubleExtra("max", 0.0))
            val p = GeoPoint(i.getDoubleExtra("lat", 0.0), i.getDoubleExtra("lon", 0.0))
            live.addPoint(p); map.controller.animateTo(p); map.invalidate()
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Configuration.getInstance().apply { userAgentValue = packageName; load(this@MainActivity, getSharedPreferences("osm", 0)) }
        db = Db(this)

        speed = TextView(this).apply { textSize = 96f; setTextColor(Color.WHITE); text = "0"; gravity = Gravity.CENTER }
        info = TextView(this).apply { textSize = 18f; setTextColor(Color.LTGRAY); text = "Idle"; gravity = Gravity.CENTER }
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() }; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val row = LinearLayout(this).apply {
            addView(btn("Start/Stop") { toggle() }); addView(btn("Car BT") { pickDevice() })
            addView(btn("Stats") { openStats() }); addView(btn("Apps") { showApps() }); addView(btn("Export") { export() })
        }
        list = ListView(this).apply { setOnItemClickListener { _, _, p, _ -> showTrip(trips[p]) } }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(speed); addView(info); addView(row); addView(list, -1, -1) }
        map = MapView(this).apply { setTileSource(TileSourceFactory.MAPNIK); setMultiTouchControls(true); controller.setZoom(17.0); overlays.add(live) }
        setContentView(LinearLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(left, LinearLayout.LayoutParams(0, -1, 1f)); addView(map, LinearLayout.LayoutParams(0, -1, 1.4f))
        })
        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(rx, IntentFilter(TripService.ACTION), RECEIVER_NOT_EXPORTED)
        refresh(); map.onResume()
    }
    override fun onPause() { unregisterReceiver(rx); map.onPause(); super.onPause() }

    private fun refresh() {
        trips = db.trips()
        val f = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
        list.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1,
            trips.map { "${f.format(Date(it.start))}  %.1f km  max %.0f".format(it.distM / 1000, it.maxKmh) }) {
            override fun getView(p: Int, v: View?, g: android.view.ViewGroup) = super.getView(p, v, g).also { (it as TextView).setTextColor(Color.WHITE) }
        }
    }

    private fun toggle() {
        val i = Intent(this, TripService::class.java)
        if (TripService.running) { stopService(i); refresh() } else { live.setPoints(emptyList()); startForegroundService(i) }
    }

    private fun showTrip(t: Trip) {
        selected = t.id
        live.setPoints(db.route(t.id).map { GeoPoint(it.lat, it.lon) })
        live.actualPoints.firstOrNull()?.let { map.controller.setCenter(it) }
        map.zoomToBoundingBox(live.bounds, true, 80); map.invalidate()
    }

    private fun openStats() {
        val id = if (TripService.running) TripService.tripId else if (selected > 0) selected else trips.firstOrNull()?.id ?: return
        startActivity(Intent(this, StatsActivity::class.java).putExtra("trip", id))
    }

    private fun export() {
        val t = trips.firstOrNull() ?: return
        val f = java.io.File(getExternalFilesDir(null), "trip_${t.id}.gpx").apply { writeText(db.gpx(t.id)) }
        Toast.makeText(this, "Saved ${f.absolutePath}", Toast.LENGTH_LONG).show()
    }

    private fun pickDevice() {
        val devs = getSystemService(BluetoothManager::class.java).adapter?.bondedDevices?.toList() ?: return
        AlertDialog.Builder(this).setTitle("Select car / BT device")
            .setItems(devs.map { it.name ?: it.address }.toTypedArray()) { _, i ->
                getSharedPreferences("p", 0).edit().putString("dev", devs[i].address).apply()
                Toast.makeText(this, "Auto-start on ${devs[i].name}", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showApps() {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }.sortedBy { it.loadLabel(pm).toString().lowercase() }
        AlertDialog.Builder(this).setTitle("Apps")
            .setItems(apps.map { it.loadLabel(pm).toString() }.toTypedArray()) { _, i ->
                startActivity(pm.getLaunchIntentForPackage(apps[i].activityInfo.packageName))
            }.show()
    }

    private fun askPermissions() {
        val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(p.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        // Background location must be requested separately after foreground location
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == 0 &&
            checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != 0)
            requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName))
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }
}
