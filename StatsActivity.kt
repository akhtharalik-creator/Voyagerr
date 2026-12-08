package com.cardrive

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.*

class SpeedChart(c: Context, private val s: List<Pair<Long, Double>>) : View(c) {
    private val line = Paint().apply { color = Color.CYAN; strokeWidth = 4f; style = Paint.Style.STROKE; isAntiAlias = true }
    private val txt = Paint().apply { color = Color.GRAY; textSize = 28f }
    override fun onDraw(cv: Canvas) {
        if (s.size < 2) { cv.drawText("Not enough data", 20f, height / 2f, txt); return }
        val maxT = s.last().first.toFloat().coerceAtLeast(1f)
        val maxV = (s.maxOf { it.second }.toFloat() * 1.1f).coerceAtLeast(10f)
        val step = maxOf(1, s.size / width.coerceAtLeast(1))
        val p = Path()
        s.filterIndexed { i, _ -> i % step == 0 }.forEachIndexed { i, (t, v) ->
            val x = t / maxT * width; val y = height - (v.toFloat() / maxV * height)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        cv.drawPath(p, line)
        cv.drawText("%.0f km/h".format(maxV), 8f, 30f, txt)
    }
}

class StatsActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val db = Db(this)
        val id = intent.getLongExtra("trip", -1)
        val st = db.stats(id)
        val tot = db.totals()
        fun dur(ms: Long) = "%d:%02d:%02d".format(ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60)
        val body = """
            TRIP #$id
            Duration        ${dur(st.durationMs)}
            Distance        %.2f km
            Max speed       %.0f km/h
            Avg speed       %.1f km/h
            Avg moving      %.1f km/h
            Moving time     ${dur(st.movingMs)}
            Stopped time    ${dur(st.stoppedMs)}
            Climb / descent %.0f m / %.0f m
            GPS points      ${st.points}

            ALL TIME
            Trips           %.0f
            Distance        %.1f km
            Driving time    ${dur(tot[2].toLong())}
            Top speed       %.0f km/h
        """.trimIndent().format(st.distM / 1000, st.maxKmh, st.avgKmh, st.avgMovingKmh,
            st.climbM, st.descentM, tot[0], tot[1] / 1000, tot[3])
        val tv = TextView(this).apply { text = body; textSize = 20f; typeface = Typeface.MONOSPACE; setTextColor(Color.WHITE); setPadding(32, 32, 32, 16) }
        val chart = SpeedChart(this, st.series).apply { layoutParams = LinearLayout.LayoutParams(-1, 360).apply { setMargins(32, 0, 32, 32) } }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(LinearLayout(this@StatsActivity).apply { orientation = LinearLayout.VERTICAL; addView(tv); addView(chart) })
        })
    }
}
