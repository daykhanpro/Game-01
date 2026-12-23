package com.col.yarys

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(RaceView(this))
    }
}

const val ROCK = 0
const val CACTUS = 1
const val FUEL = 2
const val RAMP = 3
const val TRUCK = 4

class Thing(val type: Int, val x: Float, var d: Float)

class RaceView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
    private val prefs = context.getSharedPreferences("yarys", Context.MODE_PRIVATE)
    private val things = mutableListOf<Thing>()
    private var best = prefs.getInt("best", 0)
    private var running = false
    private var dist = 0f
    private var bonus = 0f
    private var carX = 0f
    private var carY = 0f
    private var vy = 0f
    private var fuel = 100f
    private var lives = 3
    private var shake = 0f
    private var nextRow = 30f
    private var steer = 0f
    private var nitro = false
    private var message = ""
    private var last = System.nanoTime()

    private fun reset() {
        things.clear(); dist = 0f; bonus = 0f; carX = 0f; carY = 0f; vy = 0f
        fuel = 100f; lives = 3; shake = 0f; nextRow = 30f; steer = 0f; nitro = false
    }
    private val score get() = (dist + bonus).toInt()

    private fun spawn() {
        while (nextRow < dist + 120) {
            val r = Random.nextInt(100)
            val type = when { r < 28 -> ROCK; r < 46 -> CACTUS; r < 66 -> FUEL; r < 78 -> RAMP; else -> TRUCK }
            things.add(Thing(type, Random.nextInt(-1, 2) * 3.2f, nextRow))
            nextRow += max(9f, 18f - dist / 300) + Random.nextFloat() * 5
        }
    }

    private fun update(dt: Float) {
        val speed = min(48f, 22f + dist / 80) * (if (nitro) 1.4f else 1f)
        dist += speed * dt
        fuel -= (if (nitro) 10f else 3.5f) * dt
        carX = (carX + steer * 9 * dt).coerceIn(-4f, 4f)
        vy -= 22 * dt
        carY = max(0f, carY + vy * dt)
        if (carY == 0f) vy = 0f else bonus += 20 * dt
        shake = max(0f, shake - dt)
        spawn()
        things.removeAll { it.d < dist - 6 }
        for (t in things.toList()) {
            val width = if (t.type == TRUCK) 1.9f else 1.6f
            if (abs(t.d - dist) > 1.3f || abs(t.x - carX) > width) continue
            val high = if (t.type == TRUCK) 2.3f else 1.1f
            if (t.type == FUEL) {
                if (carY < 2) { fuel = min(100f, fuel + 25); bonus += 50; things.remove(t); tone.startTone(ToneGenerator.TONE_PROP_BEEP, 70) }
            } else if (t.type == RAMP) {
                if (carY == 0f) { vy = 11f; tone.startTone(ToneGenerator.TONE_PROP_ACK, 100) }
            } else if (carY < high && shake == 0f) {
                lives--; shake = .8f; things.remove(t); tone.startTone(ToneGenerator.TONE_PROP_NACK, 200)
            }
        }
        if (lives <= 0 || fuel <= 0) {
            running = false
            message = (if (fuel <= 0) "Ýangyç gutardy" else "Maşyn döwüldi") + ". Utuk: $score"
            if (score > best) { best = score; prefs.edit().putInt("best", best).apply() }
        }
    }

    // ---------- 3D proýeksiýa ----------
    private val horizon get() = height * .34f
    private fun sx(x: Float, z: Float) = width / 2f + (x - carX * .6f) * width * .75f / z
    private fun sy(y: Float, z: Float) = horizon + (7f - y) * width * .75f / z

    private fun quad(c: Canvas, color: Int, vararg p: Float) {
        path.reset()
        path.moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) path.lineTo(p[i], p[i + 1])
        path.close()
        paint.color = color
        c.drawPath(path, paint)
    }
    private fun shade(color: Int, k: Float) = Color.rgb(
        min(255f, Color.red(color) * k).toInt(),
        min(255f, Color.green(color) * k).toInt(),
        min(255f, Color.blue(color) * k).toInt())

    /* Gapyrjak: merkezi x, aşagy y, ýakyn tarapy z; ini w, beýikligi h, uzynlygy l */
    private fun box(c: Canvas, x: Float, y: Float, z: Float, w: Float, h: Float, l: Float, color: Int) {
        val n = max(2f, z)
        val f = max(2f, z + l)
        val a = x - w / 2
        val b = x + w / 2
        val top = y + h
        quad(c, shade(color, 1.2f), sx(a, n), sy(top, n), sx(b, n), sy(top, n), sx(b, f), sy(top, f), sx(a, f), sy(top, f))
        val cam = carX * .6f
        if (cam < a) quad(c, shade(color, .65f), sx(a, n), sy(y, n), sx(a, n), sy(top, n), sx(a, f), sy(top, f), sx(a, f), sy(y, f))
        if (cam > b) quad(c, shade(color, .65f), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(b, f), sy(top, f), sx(b, f), sy(y, f))
        quad(c, color, sx(a, n), sy(y, n), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(a, n), sy(top, n))
    }

    private fun thing(c: Canvas, t: Thing, z: Float) {
        when (t.type) {
            ROCK -> { box(c, t.x, 0f, z, 2f, .8f, 1.4f, 0xFF7A6252.toInt()); box(c, t.x - .2f, .8f, z + .3f, 1.1f, .5f, .8f, 0xFF8D7462.toInt()) }
            CACTUS -> { box(c, t.x, 0f, z, .6f, 2.6f, .6f, 0xFF2F8F4E.toInt()); box(c, t.x - .6f, 1.1f, z, .6f, .4f, .4f, 0xFF2F8F4E.toInt()); box(c, t.x + .6f, 1.5f, z, .6f, .4f, .4f, 0xFF2F8F4E.toInt()) }
            FUEL -> { box(c, t.x, .4f, z, 1f, 1.2f, .5f, 0xFFE03131.toInt()); box(c, t.x + .2f, 1.6f, z, .35f, .3f, .3f, 0xFFFFD43B.toInt()) }
            RAMP -> for (i in 0..4) box(c, t.x, 0f, z + i * .5f, 2.8f, .2f * (i + 1), .5f, 0xFFF08C00.toInt())
            TRUCK -> { box(c, t.x, .4f, z, 2.4f, 2f, 2.6f, 0xFF3B5BDB.toInt()); box(c, t.x - .8f, 0f, z, .5f, .5f, .5f, 0xFF212529.toInt()); box(c, t.x + .8f, 0f, z, .5f, .5f, .5f, 0xFF212529.toInt()) }
        }
    }

    private fun car(c: Canvas) {
        val x = carX
        val y = carY
        val red = if (shake > 0 && (shake * 12).toInt() % 2 == 0) Color.WHITE else 0xFFE8590C.toInt()
        quad(c, 0x55000000, sx(x - 1.2f, 7f), sy(0f, 7f), sx(x + 1.2f, 7f), sy(0f, 7f), sx(x + 1.1f, 10f), sy(0f, 10f), sx(x - 1.1f, 10f), sy(0f, 10f))
        for (side in listOf(-1f, 1f)) box(c, x + side, y, 7.2f, .5f, .8f, 2.6f, 0xFF212529.toInt())
        box(c, x, y + .4f, 7f, 2f, .7f, 3f, red)
        box(c, x, y + 1.1f, 7.9f, 1.5f, .7f, 1.3f, 0xFF74C0FC.toInt())
        box(c, x, y + 1.8f, 7.9f, 1.6f, .15f, 1.3f, red)
        for (side in listOf(-.65f, .65f)) box(c, x + side, y + .65f, 6.95f, .4f, .25f, .05f, 0xFFFFE066.toInt())
        if (nitro) for (side in listOf(-.4f, .4f)) box(c, x + side, y + .45f, 6.4f, .25f, .25f, .5f, 0xFF4DABF7.toInt())
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE) {
        paint.color = color; paint.textSize = size; paint.textAlign = Paint.Align.CENTER
        paint.setShadowLayer(4f, 0f, 2f, Color.BLACK)
        c.drawText(s, x, y, paint)
        paint.clearShadowLayer()
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = min(.05f, (now - last) / 1e9f)
        last = now
        if (running) update(dt)
        val w = width.toFloat()
        val h = height.toFloat()
        val u = w / 390f

        c.save()
        if (shake > 0) c.translate(sin(shake * 90) * 10 * u, 0f)
        c.drawColor(0xFF74B9E8.toInt())
        paint.color = 0xFFFFF3BF.toInt()
        c.drawCircle(w * .75f, horizon * .45f, 30 * u, paint)
        for (i in 0..4) {
            val m = i * w / 4 - carX * 8 * u
            quad(c, 0xFFB5835A.toInt(), m - w * .2f, horizon, m, horizon - (40 + i % 3 * 30) * u, m + w * .2f, horizon)
        }
        paint.color = 0xFFE9B872.toInt()
        c.drawRect(-20 * u, horizon, w + 20 * u, h, paint)
        quad(c, 0xFF5C5F66.toInt(), sx(-5.5f, 3f), sy(0f, 3f), sx(5.5f, 3f), sy(0f, 3f), sx(5.5f, 120f), sy(0f, 120f), sx(-5.5f, 120f), sy(0f, 120f))
        var line = 6f - dist % 6
        while (line < 110) {
            val a = max(3f, line)
            val b = a + 2.5f
            for (x in listOf(-1.7f, 1.7f)) quad(c, Color.WHITE, sx(x - .1f, a), sy(0f, a), sx(x + .1f, a), sy(0f, a), sx(x + .1f, b), sy(0f, b), sx(x - .1f, b), sy(0f, b))
            for (x in listOf(-6f, 6f)) box(c, x, 0f, line, .4f, .7f, .4f, 0xFFF03E3E.toInt())
            line += 6
        }
        val sorted = things.sortedByDescending { it.d }
        var drawn = false
        for (t in sorted) {
            val z = t.d - dist + 8
            if (!drawn && z < 8.5f) { car(c); drawn = true }
            if (z > 2.5f && z < 120) thing(c, t, z)
        }
        if (!drawn) car(c)
        c.restore()

        text(c, "Utuk: $score   Rekord: $best", w / 2, 60 * u, 18 * u)
        text(c, "Jan: " + "♥".repeat(max(0, lives)), w / 2, 86 * u, 18 * u)
        paint.color = 0x66000000
        c.drawRect(40 * u, 98 * u, w - 40 * u, 108 * u, paint)
        paint.color = 0xFFFFD43B.toInt()
        c.drawRect(40 * u, 98 * u, 40 * u + (w - 80 * u) * max(0f, fuel) / 100, 108 * u, paint)
        text(c, "◀", 50 * u, h - 60 * u, 40 * u)
        text(c, "▶", w - 50 * u, h - 60 * u, 40 * u)

        if (!running) {
            c.drawColor(0xAA000000.toInt())
            text(c, "Çöl ýaryşy", w / 2, h * .34f, 40 * u)
            if (message.isNotEmpty()) text(c, message, w / 2, h * .43f, 18 * u)
            text(c, "Çep ýa-da sag tarapy basyp saklaň", w / 2, h * .52f, 16 * u)
            text(c, "Iki tarapy bile: nitro", w / 2, h * .57f, 16 * u)
            text(c, "Başlamak üçin basyň", w / 2, h * .66f, 20 * u, 0xFFFFD43B.toInt())
        }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val action = e.actionMasked
        if (!running) {
            if (action == MotionEvent.ACTION_DOWN) { reset(); running = true }
            return true
        }
        var left = false
        var right = false
        val lifted = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
        if (action != MotionEvent.ACTION_CANCEL) for (i in 0 until e.pointerCount) {
            if (i == lifted) continue
            if (e.getX(i) < width / 2) left = true else right = true
        }
        nitro = left && right
        steer = if (left == right) 0f else if (left) -1f else 1f
        return true
    }
}
