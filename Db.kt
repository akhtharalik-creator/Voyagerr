package com.cardrive

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Trip(val id: Long, val start: Long, val end: Long, val distM: Double, val maxKmh: Double)
data class Pt(val lat: Double, val lon: Double)

class Db(c: Context) : SQLiteOpenHelper(c, "trips.db", null, 1) {
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE trips(id INTEGER PRIMARY KEY AUTOINCREMENT,start INTEGER,end INTEGER,dist REAL,maxKmh REAL)")
        d.execSQL("CREATE TABLE points(trip INTEGER,t INTEGER,lat REAL,lon REAL,kmh REAL,alt REAL,bearing REAL,acc REAL)")
        d.execSQL("CREATE INDEX pi ON points(trip)")
    }
    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}

    fun newTrip(): Long = writableDatabase.insert("trips", null,
        ContentValues().apply { put("start", System.currentTimeMillis()); put("end", 0); put("dist", 0.0); put("maxKmh", 0.0) })

    fun addPoint(trip: Long, t: Long, lat: Double, lon: Double, kmh: Double, alt: Double, brg: Float, acc: Float) {
        writableDatabase.insert("points", null, ContentValues().apply {
            put("trip", trip); put("t", t); put("lat", lat); put("lon", lon)
            put("kmh", kmh); put("alt", alt); put("bearing", brg); put("acc", acc) })
    }

    fun finish(trip: Long, dist: Double, max: Double) {
        writableDatabase.update("trips", ContentValues().apply {
            put("end", System.currentTimeMillis()); put("dist", dist); put("maxKmh", max) }, "id=?", arrayOf("$trip"))
    }

    fun trips(): List<Trip> {
        val r = ArrayList<Trip>()
        readableDatabase.rawQuery("SELECT id,start,end,dist,maxKmh FROM trips ORDER BY id DESC", null).use {
            while (it.moveToNext()) r.add(Trip(it.getLong(0), it.getLong(1), it.getLong(2), it.getDouble(3), it.getDouble(4)))
        }
        return r
    }

    fun route(trip: Long): List<Pt> {
        val r = ArrayList<Pt>()
        readableDatabase.rawQuery("SELECT lat,lon FROM points WHERE trip=? ORDER BY t", arrayOf("$trip")).use {
            while (it.moveToNext()) r.add(Pt(it.getDouble(0), it.getDouble(1)))
        }
        return r
    }

    /** Exports a trip as GPX text. */
    fun gpx(trip: Long): String {
        val sb = StringBuilder("<?xml version=\"1.0\"?><gpx version=\"1.1\" creator=\"CarDrive\"><trk><trkseg>")
        readableDatabase.rawQuery("SELECT lat,lon,alt,t FROM points WHERE trip=? ORDER BY t", arrayOf("$trip")).use {
            while (it.moveToNext()) sb.append("<trkpt lat=\"${it.getDouble(0)}\" lon=\"${it.getDouble(1)}\"><ele>${it.getDouble(2)}</ele></trkpt>")
        }
        return sb.append("</trkseg></trk></gpx>").toString()
    }
}
