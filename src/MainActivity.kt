package com.gije.oyun

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.*
import kotlin.random.Random

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(GameView(this))
    }
}

class V(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f)
typealias Geo = List<List<V>>

class Node(val geo: Geo? = null, var color: Int = 0, var glow: Boolean = false) {
    val pos = V()
    var rx = 0f
    var ry = 0f
    var up: Node? = null
    val kids = mutableListOf<Node>()
    fun add(geo: Geo, color: String, x: Float, y: Float, z: Float, glow: Boolean = false): Node {
        val n = Node(geo, Color.parseColor(color), glow)
        n.pos.x = x; n.pos.y = y; n.pos.z = z; n.up = this
        kids.add(n)
        return n
    }
    fun world(p: V): V {
        var x = p.x; var y = p.y; var z = p.z
        var n: Node? = this
        while (n != null) {
            val y1 = y * cos(n.rx) - z * sin(n.rx)
            val z1 = y * sin(n.rx) + z * cos(n.rx)
            val x1 = x * cos(n.ry) + z1 * sin(n.ry)
            z = z1 * cos(n.ry) - x * sin(n.ry) + n.pos.z
            x = x1 + n.pos.x
            y = y1 + n.pos.y
            n = n.up
        }
        return V(x, y, z)
    }
}

fun lathe(rings: List<Pair<Float, Float>>, n: Int): Geo {
    val p = rings.map { (r, y) ->
        List(n) { i -> val a = (i + .5f) / n * 6.2832f; V(cos(a) * r, y, sin(a) * r) }
    }
    val faces = mutableListOf(p.first(), p.last())
    for (j in 0 until p.size - 1) for (i in 0 until n) {
        val k = (i + 1) % n
        faces.add(listOf(p[j][i], p[j][k], p[j + 1][k], p[j + 1][i]))
    }
    return faces
}
fun ball(r: Float, n: Int = 8, m: Int = 4) =
    lathe(List(m + 1) { j -> val a = (j.toFloat() / m - .5f) * 3.1416f; cos(a) * r to sin(a) * r }, n)
fun cyl(top: Float, bottom: Float, h: Float) = lathe(listOf(bottom to -h / 2, top to h / 2), 8)
fun box(a: Float, b: Float, c: Float): Geo = lathe(listOf(1f to -b / 2, 1f to b / 2), 4)
    .map { f -> f.map { V(sign(it.x) * a / 2, it.y, sign(it.z) * c / 2) } }

fun mix(a: Int, b: Int, t: Float) = Color.rgb(
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

class Tower(val x: Float, val z: Float, val fire: Node, var n: Int = 0)

class GameView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
    private val world = Node()
    private val solids = mutableListOf<Triple<Float, Float, Float>>()
    private val towers = mutableListOf<Tower>()
    private val sparks = mutableListOf<Node>()
    private val foes = mutableListOf<Node>()
    private val hero: Node
    private val legs: List<Node>
    private val arms: List<Node>
    private var running = false
    private var message = "Uçgunlary ýygnap, 4 diňi ýakyň"
    private var bag = 0
    private var life = 100f
    private var vy = 0f
    private var wave = 0f
    private var spawn = 4f
    private var time = 0f
    private var sky = 0f
    private var jx = 0f
    private var jy = 0f
    private var joyId = -1
    private var last = System.nanoTime()
    private var camX = 0f
    private var camZ = 10f
    private var topInset = 0
    private var bottomInset = 0

    init {
        repeat(45) { i ->
            val (x, z) = randomPlace()
            if (i % 2 == 1) {
                world.add(ball(.9f, 6, 3), "#80664F", x, .5f, z); solids.add(Triple(x, z, 1f))
            } else {
                world.add(cyl(.3f, .35f, 2.4f), "#3F7D46", x, 1.2f, z)
                world.add(cyl(.18f, .18f, 1f), "#3F7D46", x + .5f, 1.7f, z)
                solids.add(Triple(x, z, .5f))
            }
        }
        for ((x, z) in listOf(20f to 0f, -20f to 0f, 0f to 20f, 0f to -20f)) {
            world.add(cyl(.8f, 1.3f, 4f), "#9C8B7A", x, 2f, z)
            towers.add(Tower(x, z, world.add(ball(.7f), "#333333", x, 4.6f, z)))
            solids.add(Triple(x, z, 1.4f))
        }
        hero = world.add(cyl(.01f, .01f, .01f), "#000000", 0f, 0f, 0f)
        hero.add(cyl(.32f, .42f, .8f), "#E0475B", 0f, 1f, 0f)
        hero.add(ball(.36f), "#F5C9A0", 0f, 1.72f, 0f)
        hero.add(cyl(.1f, .42f, .35f), "#2B2D42", 0f, 2.05f, 0f)
        for (x in listOf(-.13f, .13f)) hero.add(ball(.055f), "#111111", x, 1.75f, .33f)
        fun limb(x: Float, y: Float, len: Float, color: String): Node {
            val joint = hero.add(cyl(.01f, .01f, .01f), color, x, y, 0f)
            joint.add(box(.18f, len, .2f), color, 0f, -len / 2, 0f)
            return joint
        }
        legs = listOf(limb(-.18f, .65f, .65f, "#2B2D42"), limb(.18f, .65f, .65f, "#2B2D42"))
        arms = listOf(limb(-.46f, 1.32f, .6f, "#E0475B"), limb(.46f, 1.32f, .6f, "#E0475B"))
        arms[1].add(ball(.16f), "#FFE08A", 0f, -.7f, .1f, true)
        reset()
    }

    private fun randomPlace(): Pair<Float, Float> {
        val a = Random.nextFloat() * 6.28f
        val r = 6 + Random.nextFloat() * 25
        return cos(a) * r to sin(a) * r
    }
    private fun addSpark() {
        val (x, z) = randomPlace()
        sparks.add(world.add(ball(.35f, 4, 2), "#FFD43B", x, 1f, z, true))
    }
    private fun reset() {
        world.kids.removeAll(sparks); world.kids.removeAll(foes)
        sparks.clear(); foes.clear()
        bag = 0; life = 100f; time = 0f; spawn = 4f; wave = 0f; vy = 0f; sky = 0f
        towers.forEach { it.n = 0; it.fire.color = Color.parseColor("#333333"); it.fire.glow = false }
        hero.pos.x = 0f; hero.pos.y = 0f; hero.pos.z = 0f
        repeat(8) { addSpark() }
    }
    private fun beep() { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 80) }

    private fun update(dt: Float) {
        time += dt
        val p = hero.pos
        val m = min(1f, hypot(jx, jy))
        if (m > .15f) { p.x += jx * 7 * dt; p.z += jy * 7 * dt; hero.ry = atan2(jx, jy) }
        for ((sx, sz, r) in solids) {
            val d = hypot(p.x - sx, p.z - sz)
            if (d < r + .4f && d > 0 && p.y < 1.2f) {
                p.x = sx + (p.x - sx) / d * (r + .4f); p.z = sz + (p.z - sz) / d * (r + .4f)
            }
        }
        val edge = hypot(p.x, p.z)
        if (edge > 33) { p.x *= 33 / edge; p.z *= 33 / edge }
        vy -= 22 * dt; p.y = max(0f, p.y + vy * dt); if (p.y == 0f) vy = 0f
        val s = if (m > .15f) sin(time * 12) * .9f else 0f
        legs[0].rx = s; legs[1].rx = -s; arms[0].rx = -s; arms[1].rx = if (wave > 0) -2.2f else s * .6f
        wave -= dt

        val taken = sparks.filter { hypot(it.pos.x - p.x, it.pos.z - p.z) < 1 }
        if (taken.isNotEmpty()) { bag += taken.size; life = min(100f, life + 4); beep() }
        sparks.removeAll(taken); world.kids.removeAll(taken)
        sparks.forEach { it.ry += dt * 3 }
        while (sparks.size < 8) addSpark()

        for (t in towers) {
            val d = hypot(t.x - p.x, t.z - p.z)
            if (d < 3 && bag > 0 && t.n < 3) {
                val n = min(bag, 3 - t.n); bag -= n; t.n += n; beep()
                if (t.n == 3) { t.fire.color = Color.parseColor("#FFB020"); t.fire.glow = true }
            }
            if (t.n == 3 && d < 5) life = min(100f, life + 12 * dt)
        }
        val lit = towers.count { it.n == 3 }
        sky = lit / 4f
        spawn -= dt
        if (spawn < 0 && foes.size < 4 + lit * 2) {
            spawn = 3 - lit * .4f
            val a = Random.nextFloat() * 6.28f
            val f = world.add(ball(.55f), "#17071F", p.x + cos(a) * 16, .8f, p.z + sin(a) * 16)
            for (e in listOf(-.2f, .2f)) f.add(ball(.09f), "#FF3366", e, .1f, .5f, true)
            foes.add(f)
        }
        for (f in foes) {
            val dx = p.x - f.pos.x
            val dz = p.z - f.pos.z
            val d = max(.01f, hypot(dx, dz))
            val v = (2.6f + lit * .5f) * dt
            f.pos.x += dx / d * v; f.pos.z += dz / d * v; f.ry = atan2(dx, dz)
            if (d < .9f && p.y < 1) life -= 16 * dt
        }
        if (lit == 4) finish("Daň atdy! ${time.toInt()} sekuntda ýeňdiňiz")
        else if (life <= 0) finish("Çyra söndi. Diňler: $lit/4")
    }
    private fun finish(text: String) { running = false; message = text; jx = 0f; jy = 0f; joyId = -1 }

    // kamera: eňňit seredýär
    private fun view(p: V): V {
        val dy = p.y - 9
        val dz = p.z - camZ
        return V(p.x - camX, dy * .809f - dz * .588f, -dy * .588f - dz * .809f)
    }
    private fun project(a: V): PointF {
        val f = height * .866f
        return PointF(width / 2f + a.x * f / a.z, height / 2f - a.y * f / a.z)
    }
    private fun polygon(c: Canvas, points: List<V>, color: Int) {
        val v = points.map { view(it) }
        val q = mutableListOf<V>()
        for (i in v.indices) {
            val a = v[i]
            val b = v[(i + 1) % v.size]
            if (a.z > 1) q.add(a)
            if ((a.z > 1) != (b.z > 1)) {
                val t = (1 - a.z) / (b.z - a.z)
                q.add(V(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, 1f))
            }
        }
        if (q.size < 3) return
        path.reset()
        q.forEachIndexed { i, a -> val s = project(a); if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y) }
        path.close()
        paint.color = color; paint.style = Paint.Style.FILL
        c.drawPath(path, paint)
    }
    private fun circle(x: Float, z: Float, r: Float, y: Float = 0f) =
        List(32) { val a = it / 32f * 6.2832f; V(x + cos(a) * r, y, z + sin(a) * r) }

    private class Face(val depth: Float, val points: List<V>, val color: Int)
    private fun collect(n: Node, skyColor: Int, out: MutableList<Face>) {
        val geo = n.geo
        if (geo != null) {
            val mid = n.world(V())
            if (abs(mid.x - camX) < 30 && mid.z > camZ - 45 && mid.z < camZ + 3) for (face in geo) {
                val p = face.map { n.world(it) }
                var cx = 0f; var cy = 0f; var cz = 0f
                p.forEach { cx += it.x / p.size; cy += it.y / p.size; cz += it.z / p.size }
                val ux = p[1].x - p[0].x; val uy = p[1].y - p[0].y; val uz = p[1].z - p[0].z
                val wx = p[2].x - p[0].x; val wy = p[2].y - p[0].y; val wz = p[2].z - p[0].z
                var nx = uy * wz - uz * wy; var ny = uz * wx - ux * wz; var nz = ux * wy - uy * wx
                val len = max(.0001f, sqrt(nx * nx + ny * ny + nz * nz))
                val dir = if (nx * (cx - mid.x) + ny * (cy - mid.y) + nz * (cz - mid.z) < 0) -1f else 1f
                nx *= dir / len; ny *= dir / len; nz *= dir / len
                if (nx * (camX - cx) + ny * (9 - cy) + nz * (camZ - cz) <= 0) continue
                val depth = view(V(cx, cy, cz)).z
                var color = n.color
                if (!n.glow) {
                    val sun = max(0f, nx * .4f + ny * .8f + nz * .45f)
                    val lamp = max(0f, 1 - hypot(cx - hero.pos.x, cz - hero.pos.z) / 10) * (.3f + life / 200)
                    val base = .35f + .35f * sky + sun * .45f
                    color = Color.rgb(
                        min(255f, Color.red(color) * (base + lamp)).toInt(),
                        min(255f, Color.green(color) * (base + lamp * .8f)).toInt(),
                        min(255f, Color.blue(color) * (base + lamp * .5f)).toInt())
                }
                out.add(Face(depth, p, mix(color, skyColor, ((depth - 18) / 28).coerceIn(0f, 1f))))
            }
        }
        n.kids.forEach { collect(it, skyColor, out) }
    }

    private fun label(c: Canvas, text: String, x: Float, y: Float, size: Float) {
        paint.style = Paint.Style.FILL; paint.color = Color.WHITE
        paint.textSize = size; paint.textAlign = Paint.Align.CENTER
        c.drawText(text, x, y, paint)
    }
    private val unit get() = width / 390f
    private val joyCenter get() = PointF(80 * unit, height - bottomInset - 90 * unit)
    private val hitCenter get() = PointF(width - 60 * unit, height - bottomInset - 70 * unit)
    private val jumpCenter get() = PointF(width - 60 * unit, height - bottomInset - 165 * unit)

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        topInset = bars.top; bottomInset = bars.bottom
        return insets
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = min(.05f, (now - last) / 1e9f)
        last = now
        if (running) update(dt)
        camX = hero.pos.x; camZ = hero.pos.z + 10
        val skyColor = mix(Color.rgb(11, 16, 48), Color.rgb(244, 177, 131), sky)
        c.drawColor(skyColor)
        polygon(c, circle(0f, 0f, 34f), mix(Color.rgb(92, 70, 66), Color.rgb(196, 148, 96), sky))
        (foes + hero).forEach { polygon(c, circle(it.pos.x, it.pos.z, .55f), Color.argb(80, 0, 0, 0)) }
        if (wave > 0) polygon(c, circle(hero.pos.x, hero.pos.z, 4.5f * (1 - wave / .45f), .1f), Color.argb(120, 255, 224, 138))
        val faces = mutableListOf<Face>()
        collect(world, skyColor, faces)
        faces.sortByDescending { it.depth }
        faces.forEach { polygon(c, it.points, it.color) }

        label(c, "Diň: ${towers.count { it.n == 3 }}/4 (${towers.joinToString { "${it.n}/3" }})  torba: $bag",
            width / 2f, topInset + 30 * unit, 14 * unit)
        paint.color = Color.rgb(255, 201, 74)
        c.drawRect(20 * unit, topInset + 42 * unit, 20 * unit + (width - 40 * unit) * max(0f, life) / 100, topInset + 50 * unit, paint)
        paint.color = Color.argb(70, 255, 255, 255)
        c.drawCircle(joyCenter.x, joyCenter.y, 60 * unit, paint)
        paint.color = Color.argb(220, 255, 255, 255)
        c.drawCircle(joyCenter.x + jx * 36 * unit, joyCenter.y + jy * 36 * unit, 24 * unit, paint)
        for ((center, text) in listOf(hitCenter to "Şöhle", jumpCenter to "Bök")) {
            paint.style = Paint.Style.FILL; paint.color = Color.argb(200, 224, 71, 91)
            c.drawCircle(center.x, center.y, 40 * unit, paint)
            label(c, text, center.x, center.y + 5 * unit, 15 * unit)
        }
        if (!running) {
            c.drawColor(Color.argb(200, 11, 16, 48))
            label(c, "Gijäniň çyraçysy", width / 2f, height * .4f, 30 * unit)
            label(c, message, width / 2f, height * .48f, 16 * unit)
            label(c, "Oýnamak üçin ekrana basyň", width / 2f, height * .58f, 16 * unit)
        }
        postInvalidateOnAnimation()
    }

    private fun near(p: PointF, x: Float, y: Float, r: Float) = hypot(x - p.x, y - p.y) < r * unit

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        val x = e.getX(i)
        val y = e.getY(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (!running) { reset(); running = true }
                else if (near(jumpCenter, x, y, 46f)) { if (hero.pos.y <= 0) vy = 8f }
                else if (near(hitCenter, x, y, 46f)) {
                    if (wave <= 0 && life > 6) {
                        wave = .45f; life -= 5; beep()
                        val gone = foes.filter { hypot(it.pos.x - hero.pos.x, it.pos.z - hero.pos.z) < 4.5f }
                        foes.removeAll(gone); world.kids.removeAll(gone)
                    }
                } else if (near(joyCenter, x, y, 90f)) joyId = e.getPointerId(i)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL ->
                if (e.getPointerId(i) == joyId || e.actionMasked != MotionEvent.ACTION_POINTER_UP) {
                    joyId = -1; jx = 0f; jy = 0f
                }
        }
        val j = e.findPointerIndex(joyId)
        if (joyId >= 0 && j >= 0 && e.actionMasked != MotionEvent.ACTION_UP) {
            val dx = (e.getX(j) - joyCenter.x) / (42 * unit)
            val dy = (e.getY(j) - joyCenter.y) / (42 * unit)
            val m = max(1f, hypot(dx, dy))
            jx = dx / m; jy = dy / m
        }
        return true
    }
}
