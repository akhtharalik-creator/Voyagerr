package com.cardrive

data class TripStats(
    val durationMs: Long, val distM: Double, val maxKmh: Double, val avgKmh: Double,
    val avgMovingKmh: Double, val movingMs: Long, val stoppedMs: Long,
    val climbM: Double, val descentM: Double, val points: Int, val series: List<Pair<Long, Double>>
)

private fun Db.cursorPoints(id: Long) = readableDatabase.rawQuery(
    "SELECT t,lat,lon,kmh,alt FROM points WHERE trip=? ORDER BY t", arrayOf("$id"))

fun Db.stats(id: Long): TripStats {
    var dist = 0.0; var max = 0.0; var moving = 0L; var stopped = 0L; var up = 0.0; var down = 0.0
    var pt = 0L; var plat = 0.0; var plon = 0.0; var palt = 0.0; var first = 0L; var n = 0
    val series = ArrayList<Pair<Long, Double>>()
    cursorPoints(id).use { c ->
        while (c.moveToNext()) {
            val t = c.getLong(0); val lat = c.getDouble(1); val lon = c.getDouble(2)
            val kmh = c.getDouble(3); val alt = c.getDouble(4)
            if (n == 0) first = t
            else {
                val r = FloatArray(1); android.location.Location.distanceBetween(plat, plon, lat, lon, r)
                dist += r[0]
                val dt = minOf(t - pt, 10_000L)
                if (kmh > 3) moving += dt else stopped += dt
                val dz = alt - palt
                if (dz > 0.5) up += dz else if (dz < -0.5) down -= dz
            }
            if (kmh > max) max = kmh
            series.add((t - first) to kmh)
            pt = t; plat = lat; plon = lon; palt = alt; n++
        }
    }
    val dur = if (n > 1) pt - first else 0L
    val avg = if (dur > 0) dist / (dur / 1000.0) * 3.6 else 0.0
    val avgMov = if (moving > 0) dist / (moving / 1000.0) * 3.6 else 0.0
    return TripStats(dur, dist, max, avg, avgMov, moving, stopped, up, down, n, series)
}

/** All-time totals: trip count, distance (m), driving time (ms), top speed. */
fun Db.totals(): List<Double> {
    readableDatabase.rawQuery("SELECT COUNT(*),COALESCE(SUM(dist),0),COALESCE(SUM(CASE WHEN end>0 THEN end-start ELSE 0 END),0),COALESCE(MAX(maxKmh),0) FROM trips", null).use {
        it.moveToFirst(); return listOf(it.getDouble(0), it.getDouble(1), it.getDouble(2), it.getDouble(3))
    }
}
