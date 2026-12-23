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
const val RIVAL = 5

class Thing(val type: Int, var x: Float, var d: Float) {
    var lane = x
    var wait = 1.5f
    var passed = false
}
class Puff(val x: Float, var y: Float, var z: Float, var life: Float)

class RaceView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
    private val prefs = context.getSharedPreferences("yarys", Context.MODE_PRIVATE)
    private val things = mutableListOf<Thing>()
    private val puffs = mutableListOf<Puff>()
    private var tilt = 0f
    private var wheel = 0f
    private var wheelId = -1
    private var lastAngle = 0f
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
        things.clear(); puffs.clear(); tilt = 0f; wheel = 0f; wheelId = -1; dist = 0f; bonus = 0f; carX = 0f; carY = 0f; vy = 0f
        fuel = 100f; lives = 3; shake = 0f; nextRow = 30f; steer = 0f; nitro = false
    }
    private val score get() = (dist + bonus).toInt()

    private fun spawn() {
        while (nextRow < dist + 120) {
            val r = Random.nextInt(100)
            val type = when { r < 28 -> ROCK; r < 46 -> CACTUS; r < 66 -> FUEL; r < 76 -> RAMP; r < 84 -> TRUCK; else -> RIVAL }
            things.add(Thing(type, Random.nextInt(-1, 2) * 3.2f, nextRow))
            nextRow += max(9f, 18f - dist / 300) + Random.nextFloat() * 5
        }
    }

    private fun update(dt: Float) {
        val speed = min(48f, 22f + dist / 80) * (if (nitro) 1.4f else 1f)
        dist += speed * dt
        fuel -= (if (nitro) 10f else 3.5f) * dt
        if (wheelId < 0) wheel -= wheel * min(1f, dt * 7)
        steer = (wheel / 1.3f).coerceIn(-1f, 1f)
        carX = (carX + steer * 9 * dt).coerceIn(-4f, 4f)
        vy -= 22 * dt
        carY = max(0f, carY + vy * dt)
        if (carY == 0f) vy = 0f else bonus += 20 * dt
        shake = max(0f, shake - dt)
        spawn()
        tilt += (steer - tilt) * min(1f, dt * 6)
        for (t in things) if (t.type == RIVAL && t.d < dist + 70) {
            t.d += 14 * dt
            t.wait -= dt
            if (t.wait < 0) { t.wait = 1.5f + Random.nextFloat() * 2; t.lane = Random.nextInt(-1, 2) * 3.2f }
            t.x += (t.lane - t.x).coerceIn(-2.5f * dt, 2.5f * dt)
            if (!t.passed && t.d < dist - 2) { t.passed = true; bonus += 100 }
        }
        if (carY == 0f) for (side in listOf(-1f, 1f))
            puffs.add(Puff(carX + side + Random.nextFloat() * .4f - .2f, .2f, 7f, .5f))
        puffs.forEach { it.life -= dt; it.z -= 5 * dt; it.y += 1.5f * dt }
        puffs.removeAll { it.life <= 0 }
        things.removeAll { it.d < dist - 6 }
        for (t in things.toList()) {
            val width = if (t.type == TRUCK) 1.9f else 1.6f
            if (abs(t.d - dist) > 1.3f || abs(t.x - carX) > width) continue
            val high = if (t.type == TRUCK || t.type == RIVAL) 2.3f else 1.1f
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
    private fun far(z: Float) = max(0f, z - 8).pow(2)
    private fun curve(z: Float) = sin(dist / 140) * .0035f * far(z)
    private fun hill(z: Float) = sin(dist / 95) * .0012f * far(z)
    private fun sx(x: Float, z: Float) = width / 2f + (x + curve(z) - carX * .6f) * width * .75f / z
    private fun sy(y: Float, z: Float) = horizon + (7f - y - hill(z)) * width * .75f / z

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
        if (cam < a + curve(n)) quad(c, shade(color, .65f), sx(a, n), sy(y, n), sx(a, n), sy(top, n), sx(a, f), sy(top, f), sx(a, f), sy(y, f))
        if (cam > b + curve(n)) quad(c, shade(color, .65f), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(b, f), sy(top, f), sx(b, f), sy(y, f))
        quad(c, color, sx(a, n), sy(y, n), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(a, n), sy(top, n))
    }

    private fun thing(c: Canvas, t: Thing, z: Float) {
        when (t.type) {
            ROCK -> { box(c, t.x, 0f, z, 2f, .8f, 1.4f, 0xFF7A6252.toInt()); box(c, t.x - .2f, .8f, z + .3f, 1.1f, .5f, .8f, 0xFF8D7462.toInt()) }
            CACTUS -> { box(c, t.x, 0f, z, .6f, 2.6f, .6f, 0xFF2F8F4E.toInt()); box(c, t.x - .6f, 1.1f, z, .6f, .4f, .4f, 0xFF2F8F4E.toInt()); box(c, t.x + .6f, 1.5f, z, .6f, .4f, .4f, 0xFF2F8F4E.toInt()) }
            FUEL -> { box(c, t.x, .4f, z, 1f, 1.2f, .5f, 0xFFE03131.toInt()); box(c, t.x + .2f, 1.6f, z, .35f, .3f, .3f, 0xFFFFD43B.toInt()) }
            RAMP -> for (i in 0..4) box(c, t.x, 0f, z + i * .5f, 2.8f, .2f * (i + 1), .5f, 0xFFF08C00.toInt())
            RIVAL -> {
                for (side in listOf(-1f, 1f)) box(c, t.x + side, 0f, z, .5f, .8f, 2.4f, 0xFF212529.toInt())
                box(c, t.x, .4f, z, 2f, .8f, 2.8f, 0xFF7048E8.toInt())
                box(c, t.x, 1.2f, z + .8f, 1.5f, .7f, 1.2f, 0xFF343A40.toInt())
                for (side in listOf(-.6f, .6f)) box(c, t.x + side, .7f, z - .05f, .4f, .25f, .05f, 0xFFFF6B6B.toInt())
            }
            TRUCK -> { box(c, t.x, .4f, z, 2.4f, 2f, 2.6f, 0xFF3B5BDB.toInt()); box(c, t.x - .8f, 0f, z, .5f, .5f, .5f, 0xFF212529.toInt()); box(c, t.x + .8f, 0f, z, .5f, .5f, .5f, 0xFF212529.toInt()) }
        }
    }

    /* maşynyň nokady: gapdal dx, beýiklik y, uzaklyk z. Öwrümde öňi burulýar */
    private fun px(dx: Float, z: Float) = sx(carX + dx + tilt * .25f * (z - 7f), z)
    private fun py(y: Float, z: Float) = sy(carY + y, z)

    private fun panel(c: Canvas, color: Int, a: Float, ya: Float, za: Float, b: Float, yb: Float, zb: Float) =
        quad(c, color, px(-a, za), py(ya, za), px(a, za), py(ya, za), px(b, zb), py(yb, zb), px(-b, zb), py(yb, zb))

    private fun flank(c: Canvas, color: Int, side: Float, vararg p: Float) {
        val v = FloatArray(p.size / 3 * 2)
        for (i in 0 until p.size / 3) {
            v[i * 2] = px(p[i * 3] * side, p[i * 3 + 2])
            v[i * 2 + 1] = py(p[i * 3 + 1], p[i * 3 + 2])
        }
        quad(c, color, *v)
    }

    private fun car(c: Canvas) {
        val black = if (shake > 0 && (shake * 12).toInt() % 2 == 0) 0xFFADB5BD.toInt() else 0xFF17181B.toInt()
        val side = 0xFF0B0C0E.toInt()
        val chrome = 0xFFCED4DA.toInt()
        val glass = 0xFF5C7C99.toInt()
        quad(c, 0x66000000, sx(carX - 1.3f, 7f), sy(0f, 7f), sx(carX + 1.3f, 7f), sy(0f, 7f), sx(carX + 1.2f, 10.5f), sy(0f, 10.5f), sx(carX - 1.2f, 10.5f), sy(0f, 10.5f))
        for (k in listOf(-1f, 1f)) box(c, carX + k * .85f, carY, 7.3f, .45f, .7f, .7f, 0xFF050505.toInt())
        // aşaky göwre we gapdallary
        for (k in listOf(-1f, 1f)) flank(c, side, k, 1.1f, .4f, 7f, 1.1f, 1.25f, 7f, 1.05f, 1.2f, 10.4f, 1.05f, .4f, 10.4f)
        panel(c, 0xFF2B2E33.toInt(), 1.1f, 1.25f, 7f, 1.05f, 1.2f, 10.4f)
        // salon: aýnalar we üçek
        for (k in listOf(-1f, 1f)) {
            flank(c, side, k, 1.02f, 1.24f, 7.8f, .82f, 2.05f, 8.35f, .82f, 2.05f, 9.3f, 1.02f, 1.22f, 9.9f)
            flank(c, glass, k, .99f, 1.34f, 8.05f, .85f, 1.93f, 8.45f, .85f, 1.93f, 9.2f, .99f, 1.34f, 9.65f)
        }
        panel(c, 0xFF33373D.toInt(), .82f, 2.05f, 8.35f, .82f, 2.05f, 9.3f)
        panel(c, black, 1.02f, 1.24f, 7.8f, .82f, 2.05f, 8.35f)
        panel(c, glass, .88f, 1.38f, 7.89f, .74f, 1.93f, 8.27f)
        // yzky tarapy
        panel(c, black, 1.1f, .4f, 7f, 1.1f, 1.25f, 7f)
        panel(c, chrome, 1.15f, .38f, 6.95f, 1.15f, .55f, 6.95f)
        for (k in listOf(-.75f, .75f)) {
            paint.color = 0xFFE03131.toInt()
            c.drawCircle(px(k, 6.95f), py(.9f, 6.95f), width * .15f / 7f, paint)
        }
        box(c, carX, carY + .72f, 6.95f, .7f, .28f, .02f, Color.WHITE)
        if (nitro) for (k in listOf(-.5f, .5f)) box(c, carX + k, carY + .2f, 6.4f, .2f, .2f, .5f, 0xFF4DABF7.toInt())
    }

    private val unit get() = width / 390f
    private val wheelX get() = 100 * unit
    private val wheelY get() = height - 120 * unit

    private fun drawControls(c: Canvas) {
        val u = unit
        c.save()
        c.rotate(wheel * 57.3f, wheelX, wheelY)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 16 * u
        paint.color = 0xE6212529.toInt()
        c.drawCircle(wheelX, wheelY, 66 * u, paint)
        paint.strokeWidth = 10 * u
        c.drawLine(wheelX - 62 * u, wheelY, wheelX + 62 * u, wheelY, paint)
        c.drawLine(wheelX, wheelY, wheelX, wheelY + 62 * u, paint)
        paint.style = Paint.Style.FILL
        c.drawCircle(wheelX, wheelY, 20 * u, paint)
        paint.color = 0xFFFFD43B.toInt()
        c.drawCircle(wheelX, wheelY - 66 * u, 5 * u, paint)
        c.restore()
        paint.color = if (nitro) 0xFF4DABF7.toInt() else 0xCCE8590C.toInt()
        c.drawCircle(width - 70 * u, wheelY, 48 * u, paint)
        text(c, "NITRO", width - 70 * u, wheelY + 6 * u, 17 * u)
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
        c.rotate(-tilt * 2.5f, w / 2, horizon)
        c.drawColor(0xFF74B9E8.toInt())
        paint.color = 0xFFFFF3BF.toInt()
        c.drawCircle(w * .75f, horizon * .45f, 30 * u, paint)
        for (i in 0..4) {
            val m = i * w / 4 - carX * 8 * u
            quad(c, 0xFFB5835A.toInt(), m - w * .2f, horizon, m, horizon - (40 + i % 3 * 30) * u, m + w * .2f, horizon)
        }
        paint.color = 0xFFE9B872.toInt()
        c.drawRect(-60 * u, horizon, w + 60 * u, h + 60 * u, paint)
        val cuts = floatArrayOf(3f, 5f, 7f, 9f, 12f, 15f, 19f, 24f, 30f, 37f, 45f, 55f, 67f, 82f, 100f, 120f)
        for (i in cuts.size - 2 downTo 0) {
            val n = cuts[i]
            val f = cuts[i + 1]
            quad(c, 0xFFD9A65F.toInt(), sx(-30f, n), sy(0f, n), sx(30f, n), sy(0f, n), sx(30f, f), sy(0f, f), sx(-30f, f), sy(0f, f))
            quad(c, 0xFF5C5F66.toInt(), sx(-5.5f, n), sy(0f, n), sx(5.5f, n), sy(0f, n), sx(5.5f, f), sy(0f, f), sx(-5.5f, f), sy(0f, f))
        }
        var line = 6f - dist % 6
        line += 6 * 17
        while (line > 3) {
            val a = max(3f, line)
            val b = a + 2.5f
            for (x in listOf(-1.7f, 1.7f)) quad(c, Color.WHITE, sx(x - .1f, a), sy(0f, a), sx(x + .1f, a), sy(0f, a), sx(x + .1f, b), sy(0f, b), sx(x - .1f, b), sy(0f, b))
            for (x in listOf(-6f, 6f)) box(c, x, 0f, line, .4f, .7f, .4f, 0xFFF03E3E.toInt())
            line -= 6
        }
        val sorted = things.sortedByDescending { it.d }
        var drawn = false
        for (t in sorted) {
            val z = t.d - dist + 8
            if (!drawn && z < 8.5f) { car(c); drawn = true }
            if (z > 2.5f && z < 120) thing(c, t, z)
        }
        if (!drawn) car(c)
        for (q in puffs) {
            val z = max(3f, q.z)
            paint.color = Color.argb((q.life * 260).toInt().coerceIn(0, 255), 235, 200, 140)
            c.drawCircle(sx(q.x, z), sy(q.y, z), w * (.55f - q.life * .5f) / z, paint)
        }
        if (nitro && running) {
            paint.color = 0x99FFFFFF.toInt()
            paint.strokeWidth = 3 * u
            repeat(18) {
                val a = Random.nextFloat() * 6.283f
                val r = w * (.5f + Random.nextFloat() * .3f)
                c.drawLine(w / 2 + cos(a) * r, h / 2 + sin(a) * r * 1.6f, w / 2 + cos(a) * r * 1.3f, h / 2 + sin(a) * r * 2.1f, paint)
            }
        }
        c.restore()

        text(c, "Utuk: $score   Rekord: $best", w / 2, 60 * u, 18 * u)
        text(c, "Jan: " + "♥".repeat(max(0, lives)), w / 2, 86 * u, 18 * u)
        paint.color = 0x66000000
        c.drawRect(40 * u, 98 * u, w - 40 * u, 108 * u, paint)
        paint.color = 0xFFFFD43B.toInt()
        c.drawRect(40 * u, 98 * u, 40 * u + (w - 80 * u) * max(0f, fuel) / 100, 108 * u, paint)
        drawControls(c)

        if (!running) {
            c.drawColor(0xAA000000.toInt())
            text(c, "Çöl ýaryşy", w / 2, h * .34f, 40 * u)
            if (message.isNotEmpty()) text(c, message, w / 2, h * .43f, 18 * u)
            text(c, "Ruly aýlap maşyny sürüň", w / 2, h * .52f, 16 * u)
            text(c, "Sagdaky düwme: nitro", w / 2, h * .57f, 16 * u)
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
        val i = e.actionIndex
        fun angle(k: Int) = atan2(e.getY(k) - wheelY, e.getX(k) - wheelX)
        if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) &&
            e.getX(i) < width / 2 && e.getY(i) > height / 2) {
            wheelId = e.getPointerId(i)
            lastAngle = angle(i)
        }
        val lifted = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) i else -1
        var gas = false
        if (action != MotionEvent.ACTION_CANCEL) for (k in 0 until e.pointerCount)
            if (k != lifted && e.getX(k) > width / 2 && e.getY(k) > height / 2) gas = true
        nitro = gas
        val w = e.findPointerIndex(wheelId)
        if (wheelId >= 0 && w >= 0) {
            if (w == lifted || action == MotionEvent.ACTION_CANCEL) wheelId = -1
            else {
                var delta = angle(w) - lastAngle
                if (delta > PI) delta -= (2 * PI).toFloat()
                if (delta < -PI) delta += (2 * PI).toFloat()
                wheel = (wheel + delta).coerceIn(-1.8f, 1.8f)
                lastAngle = angle(w)
            }
        }
        return true
    }
}
