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

class Zone(val name: String, val sky: Int, val ground: Int, val road: Int, val hills: Int, val bend: Float, val rise: Float)
/* style: 0 sedan, 1 sport, 2 jip, 3 furgon */
class Racer(val name: String, val color: Int, val style: Int, var x: Float, val base: Float) {
    var d = 0f
    var finish = 0f
}
val ZONES = listOf(
    Zone("Çöl", 0xFF74B9E8.toInt(), 0xFFD9A65F.toInt(), 0xFF5C5F66.toInt(), 0xFFB5835A.toInt(), .0035f, .0012f),
    Zone("Tokaý", 0xFFA5D8FF.toInt(), 0xFF4C9A52.toInt(), 0xFF495057.toInt(), 0xFF2B6E3F.toInt(), .005f, .0008f),
    Zone("Garly dag", 0xFFBAC8D6.toInt(), 0xFFEDF2F7.toInt(), 0xFF6C757D.toInt(), 0xFF8AA0B8.toInt(), .0045f, .0018f),
    Zone("Gije şäheri", 0xFF10163A.toInt(), 0xFF232845.toInt(), 0xFF343A40.toInt(), 0xFF2F3661.toInt(), .0025f, .0004f))
class Puff(val x: Float, var y: Float, var z: Float, var life: Float)

class RaceView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
    private val prefs = context.getSharedPreferences("yarys", Context.MODE_PRIVATE)
    private var rivals = listOf<Racer>()
    private var speed = 0f
    private var clock = 0f
    private var count = 3f
    private var boost = 100f
    private var boosting = false
    private var endAt = 0L
    private val length = 2000f
    private val puffs = mutableListOf<Puff>()
    private var tilt = 0f
    private var brake = false
    private var first = 0
    private var phase = 0f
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
    private var shake = 0f
    private var steer = 0f
    private var nitro = false
    private var message = ""
    private var last = System.nanoTime()

    private fun reset() {
        puffs.clear(); dist = 0f; carX = -1.6f; carY = 0f; shake = 0f; steer = 0f; nitro = false
        wheel = 0f; wheelId = -1; tilt = 0f; brake = false; speed = 0f; clock = 0f; count = 3f; boost = 100f
        first = Random.nextInt(ZONES.size); phase = Random.nextFloat() * 100
        rivals = listOf(
            Racer("Gyzyl sport", 0xFFE03131.toInt(), 1, -4.8f, 33.5f),
            Racer("Sary jip", 0xFFFAB005.toInt(), 2, 1.6f, 32.5f),
            Racer("Gök furgon", 0xFF1C7ED6.toInt(), 3, 4.8f, 31.5f))
    }
    private val place get() = 1 + rivals.count { it.d > dist }
    private val zoneIndex get() = (first + (dist / 700).toInt()) % ZONES.size
    private val zone get() = ZONES[zoneIndex]
    private val score get() = (dist + bonus).toInt()

    private fun update(dt: Float) {
        tilt += (steer - tilt) * min(1f, dt * 6)
        if (wheelId < 0) wheel -= wheel * min(1f, dt * 7)
        steer = (wheel / 1.3f).coerceIn(-1f, 1f)
        if (count > 0) { count -= dt; return }
        clock += dt
        boosting = nitro && boost > 1
        boost = (boost + (if (boosting) -28f else 7f) * dt).coerceIn(0f, 100f)
        val target = if (brake) 15f else if (boosting) 46f else 33f
        speed += (target - speed).coerceIn(-30f * dt, 16f * dt)
        dist += speed * dt
        carX = (carX + steer * 11 * dt).coerceIn(-7.8f, 7.8f)
        for ((i, r) in rivals.withIndex()) {
            // yza galan bäsdeş çaltlaşýar, öňe geçen haýallaýar
            val want = r.base + sin(clock * .6f + i * 2.1f) * 3 + ((dist - r.d) * .05f).coerceIn(-3f, 5f)
            r.d += min(want, clock * 16) * dt
            r.x = (r.x + sin(clock * .5f + i * 1.7f) * 1.2f * dt).coerceIn(-7.8f, 7.8f)
            if (abs(r.d - dist) < 3 && abs(r.x - carX) < 2.3f) {
                val push = if (carX < r.x) -1f else 1f
                carX = (carX + push * 6 * dt).coerceIn(-7.8f, 7.8f)
                r.x = (r.x - push * 6 * dt).coerceIn(-7.8f, 7.8f)
                if (r.d > dist) speed = min(speed, 28f)
            }
            if (r.finish == 0f && r.d >= length) r.finish = clock
        }
        for (side in listOf(-1f, 1f)) puffs.add(Puff(carX + side, .2f, 10f, .4f))
        puffs.forEach { it.life -= dt; it.z -= 5 * dt; it.y += 1.5f * dt }
        puffs.removeAll { it.life <= 0 }
        if (dist >= length) {
            running = false; endAt = System.currentTimeMillis()
            val rank = 1 + rivals.count { it.finish > 0 }
            val winner = rivals.filter { it.finish > 0 }.minByOrNull { it.finish }?.name
            message = if (rank == 1) "Siz ýeňdiňiz! ${clock.toInt()} sek" else "$rank-nji orun. Ýeňiji: $winner"
        }
    }

    // ---------- 3D proýeksiýa ----------
    private val horizon get() = height * .34f
    private fun far(z: Float) = max(0f, z - 8).pow(2)
    private fun curve(z: Float) = (sin((dist + phase * 9) / 140) + .5f * sin((dist + phase * 17) / 57)) * zone.bend * far(z)
    private fun hill(z: Float) = sin((dist + phase * 13) / 95) * zone.rise * far(z)
    private fun sx(x: Float, z: Float) = width / 2f + (x + curve(z) - carX * .75f) * width * .62f / z
    private fun sy(y: Float, z: Float) = horizon + (7f - y - hill(z)) * width * .62f / z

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
        val cam = carX * .75f
        if (cam < a + curve(n)) quad(c, shade(color, .65f), sx(a, n), sy(y, n), sx(a, n), sy(top, n), sx(a, f), sy(top, f), sx(a, f), sy(y, f))
        if (cam > b + curve(n)) quad(c, shade(color, .65f), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(b, f), sy(top, f), sx(b, f), sy(y, f))
        quad(c, color, sx(a, n), sy(y, n), sx(b, n), sy(y, n), sx(b, n), sy(top, n), sx(a, n), sy(top, n))
    }

    private fun wide(c: Canvas, color: Int, y: Float, x1: Float, x2: Float, z: Float, h: Float) =
        quad(c, color, sx(x1, z), sy(y, z), sx(x2, z), sy(y, z), sx(x2, z), sy(y + h, z), sx(x1, z), sy(y + h, z))

    /* x: gapdal orny, z: maşynyň yzky tarapy */
    private fun car(c: Canvas, x: Float, z: Float, color: Int, style: Int) {
        val dark = 0xFF101113.toInt()
        val glass = 0xFF6C8EAD.toInt()
        wide(c, 0x55000000, 0f, x - 1.4f, x + 1.4f, z, .15f)
        for (k in listOf(-1f, 1f)) box(c, x + k * .95f, 0f, z + .3f, .5f, if (style == 2) 1f else .75f, 2.4f, dark)
        val low = if (style == 2) .7f else .4f
        val body = if (style == 1) .65f else .85f
        box(c, x, low, z, 2.2f, body, 3.2f, color)
        val top = low + body
        when (style) {
            0 -> { box(c, x, top, z + .9f, 1.8f, .7f, 1.5f, glass); box(c, x, top + .7f, z + 1f, 1.8f, .15f, 1.3f, color) }
            1 -> {
                box(c, x, top, z + 1.3f, 1.6f, .5f, 1.2f, glass)
                for (k in listOf(-.8f, .8f)) box(c, x + k, top, z + .1f, .15f, .4f, .2f, dark)
                box(c, x, top + .4f, z, 2.4f, .12f, .5f, color)
            }
            2 -> {
                box(c, x, top, z + .2f, 2.1f, 1f, 2f, color)
                wide(c, glass, top + .35f, x - .8f, x + .8f, z + .18f, .5f)
                box(c, x, .9f, z - .25f, .9f, .9f, .25f, dark)
            }
            else -> {
                box(c, x, top, z, 2.2f, 1.5f, 2.6f, color)
                for (k in listOf(-.55f, .55f)) wide(c, glass, top + .7f, x + k - .42f, x + k + .42f, z - .02f, .55f)
            }
        }
        for (k in listOf(-.8f, .8f)) wide(c, 0xFFFF6B6B.toInt(), low + .2f, x + k - .2f, x + k + .2f, z - .04f, .3f)
        wide(c, 0xFFCED4DA.toInt(), low - .1f, x - 1.15f, x + 1.15f, z - .05f, .2f)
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
        paint.color = if (brake) 0xFFFF6B6B.toInt() else 0xCCC92A2A.toInt()
        c.drawCircle(width - 70 * u, wheelY - 112 * u, 48 * u, paint)
        text(c, "TORMOZ", width - 70 * u, wheelY - 106 * u, 16 * u)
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
        if (shake > 0) c.translate(sin(shake * 90) * max(0f, shake - 1.4f) * 25 * u, 0f)
        c.rotate(-tilt * 2.5f, w / 2, horizon)
        c.drawColor(zone.sky)
        paint.color = 0xFFFFF3BF.toInt()
        c.drawCircle(w * .75f, horizon * .45f, 30 * u, paint)
        for (i in 0..4) {
            val m = i * w / 4 - carX * 8 * u
            quad(c, zone.hills, m - w * .2f, horizon, m, horizon - (40 + i % 3 * 30) * u, m + w * .2f, horizon)
        }
        paint.color = zone.ground
        c.drawRect(-60 * u, horizon, w + 60 * u, h + 60 * u, paint)
        val cuts = floatArrayOf(3f, 5f, 7f, 9f, 12f, 15f, 19f, 24f, 30f, 37f, 45f, 55f, 67f, 82f, 100f, 120f)
        for (i in cuts.size - 2 downTo 0) {
            val n = cuts[i]
            val f = cuts[i + 1]
            quad(c, zone.ground, sx(-30f, n), sy(0f, n), sx(30f, n), sy(0f, n), sx(30f, f), sy(0f, f), sx(-30f, f), sy(0f, f))
            quad(c, zone.road, sx(-9f, n), sy(0f, n), sx(9f, n), sy(0f, n), sx(9f, f), sy(0f, f), sx(-9f, f), sy(0f, f))
        }
        var line = 6f - dist % 6
        line += 6 * 17
        while (line > 3) {
            val a = max(3f, line)
            val b = a + 2.5f
            for (x in listOf(-4.4f, 0f, 4.4f)) quad(c, Color.WHITE, sx(x - .1f, a), sy(0f, a), sx(x + .1f, a), sy(0f, a), sx(x + .1f, b), sy(0f, b), sx(x - .1f, b), sy(0f, b))
            for (x in listOf(-9.5f, 9.5f)) box(c, x, 0f, line, .4f, .7f, .4f, 0xFFF03E3E.toInt())
            line -= 6
        }
        // ýol gyrasy: her ýerde başga görnüş
        var k = ((dist + 100) / 14).toInt()
        while (k * 14 - dist > -3) {
            val z = k * 14 - dist + 8
            for (side in listOf(-1f, 1f)) {
                val x = side * (13f + (k * 7 % 5) * .6f)
                val tall = 2f + (k * 13 + side.toInt() + 20) % 5
                when (zoneIndex) {
                    0 -> box(c, x, 0f, z, .7f, tall * .7f, .7f, 0xFF2F8F4E.toInt())
                    1, 2 -> {
                        val leaf = if (zoneIndex == 1) 0xFF1F7A3A.toInt() else 0xFFCFE8F3.toInt()
                        box(c, x, 0f, z, .5f, 1.5f, .5f, 0xFF7A4A2B.toInt())
                        for (j in 0..2) box(c, x, 1.5f + j, z, 3f - j * .8f, 1f, 1f, leaf)
                    }
                    else -> {
                        box(c, x + side * 2, 0f, z, 4f, tall * 1.6f, 3f, 0xFF39406E.toInt())
                        for (j in 0 until tall.toInt()) box(c, x + side * 2, 1f + j * 1.5f, z - .05f, 2.4f, .5f, .02f, 0xFFFFE066.toInt())
                    }
                }
            }
            k--
        }
        for (line in listOf(0f, length)) {
            val z = line - dist + 14
            if (z > 3 && z < 118) for (i in 0 until 12) for (j in 0..1) {
                    val a = -9f + i * 1.5f
                    quad(c, if ((i + j) % 2 == 0) Color.WHITE else Color.BLACK, sx(a, z + j), sy(0f, z + j), sx(a + 1.5f, z + j), sy(0f, z + j),
                        sx(a + 1.5f, z + j + 1), sy(0f, z + j + 1), sx(a, z + j + 1), sy(0f, z + j + 1))
            }
        }
        var mine = false
        for (r in rivals.sortedByDescending { it.d }) {
            val z = r.d - dist + 10
            if (!mine && z < 10) { car(c, carX, 10f, 0xFF212226.toInt(), 0); mine = true }
            if (z > 3.5f && z < 118) car(c, r.x, z, r.color, r.style)
        }
        if (!mine) car(c, carX, 10f, 0xFF212226.toInt(), 0)
        for (q in puffs) {
            val z = max(3f, q.z)
            paint.color = Color.argb((q.life * 250).toInt().coerceIn(0, 255), 235, 215, 170)
            c.drawCircle(sx(q.x, z), sy(q.y, z), w * (.45f - q.life * .5f) / z, paint)
        }
        if (boosting && running) {
            paint.color = 0x99FFFFFF.toInt()
            paint.strokeWidth = 3 * u
            repeat(18) {
                val a = Random.nextFloat() * 6.283f
                val r = w * (.5f + Random.nextFloat() * .3f)
                c.drawLine(w / 2 + cos(a) * r, h / 2 + sin(a) * r * 1.6f, w / 2 + cos(a) * r * 1.3f, h / 2 + sin(a) * r * 2.1f, paint)
            }
        }
        c.restore()

        text(c, "Orun: $place/4   ${max(0f, length - dist).toInt()} m", w / 2, 60 * u, 20 * u)
        paint.color = 0x66000000
        c.drawRect(30 * u, 78 * u, w - 30 * u, 84 * u, paint)
        for ((d, color) in rivals.map { it.d to it.color } + (dist to Color.WHITE)) {
            paint.color = color
            c.drawCircle(30 * u + (w - 60 * u) * min(1f, d / length), 81 * u, 7 * u, paint)
        }
        paint.color = 0xFF4DABF7.toInt()
        c.drawRect(40 * u, 98 * u, 40 * u + (w - 80 * u) * boost / 100, 106 * u, paint)
        text(c, zone.name, w / 2, 130 * u, 16 * u)
        if (running && count > -1) text(c, if (count > 0) "${ceil(count).toInt()}" else "BAŞLA!", w / 2, h * .28f, 56 * u)
        if (running && count <= 0 && count > -1) count -= dt

        drawControls(c)

        if (!running) {
            c.drawColor(0xAA000000.toInt())
            text(c, "4 maşynyň ýaryşy", w / 2, h * .34f, 40 * u)
            if (message.isNotEmpty()) text(c, message, w / 2, h * .43f, 18 * u)
            text(c, "Marra ilki ýetiň: 2000 metr", w / 2, h * .52f, 16 * u)
            text(c, "Sagda: tormoz we nitro", w / 2, h * .57f, 16 * u)
            text(c, "Başlamak üçin basyň", w / 2, h * .66f, 20 * u, 0xFFFFD43B.toInt())
        }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val action = e.actionMasked
        if (!running) {
            if (action == MotionEvent.ACTION_DOWN && System.currentTimeMillis() - endAt > 1200) { reset(); running = true }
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
        var stop = false
        val border = wheelY - 56 * unit
        if (action != MotionEvent.ACTION_CANCEL) for (k in 0 until e.pointerCount)
            if (k != lifted && e.getX(k) > width / 2 && e.getY(k) > height / 2) {
                if (e.getY(k) < border) stop = true else gas = true
            }
        nitro = gas && !stop
        brake = stop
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
