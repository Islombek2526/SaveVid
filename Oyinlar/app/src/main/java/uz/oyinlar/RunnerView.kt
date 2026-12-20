package uz.oyinlar

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Yugur!" — 3 yo'lakli cheksiz yugurish o'yini (o'ziga xos dizayn, Canvas bilan chiziladi).
 * Boshqaruv: chap/o'ng surish — yo'lak almashtirish, yuqoriga — sakrash, pastga — egilish.
 */
class RunnerView(c: Context) : View(c) {
    private enum class State { READY, RUN, PAUSE, OVER }

    private class Obj(val lane: Int, var z: Float, val type: Int, val len: Float, val color: Int = 0) {
        var taken = false
    }
    private class Side(var z: Float, val h: Float, val w: Float, val color: Int, val left: Boolean)

    // Turlar
    private val BARRIER = 0   // past to'siq — sakrash kerak
    private val BAR = 1       // yuqori to'siq — egilish kerak
    private val TRUCK = 2     // yuk mashinasi — boshqa yo'lakka o'tish kerak
    private val COIN = 3

    private val FAR = 70f
    private val D = 6f

    private var state = State.READY
    private var lane = 0
    private var px = 0f
    private var jumpY = 0f
    private var jumpV = 0f
    private var slide = 0f
    private var speed = 13f
    private var dist = 0f
    private var coins = 0
    private var nextSpawn = 20f
    private var time = 0f
    private var lastNs = 0L
    private var shake = 0f
    private var newRecord = false
    private val objs = ArrayList<Obj>()
    private val sides = ArrayList<Side>()
    private val rnd = Random(System.nanoTime())

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD }
    private val path = Path()
    private val rect = RectF()
    private var skyShader: LinearGradient? = null

    private var W = 1f; private var H = 1f; private var U = 1f
    private var horizon = 0f; private var base = 0f; private var cx = 0f

    private val prefs = Ui.prefs(c)
    private val score get() = dist.toInt() + coins * 5

    private fun reset() {
        lane = 0; px = 0f; jumpY = 0f; jumpV = 0f; slide = 0f
        speed = 13f; dist = 0f; coins = 0; nextSpawn = 25f; time = 0f; newRecord = false
        objs.clear(); sides.clear()
        var z = -2f
        while (z < FAR) { addSide(z, true); z += 3f + rnd.nextFloat() * 3f }
        z = -2f
        while (z < FAR) { addSide(z, false); z += 3f + rnd.nextFloat() * 3f }
    }

    private val buildingColors = intArrayOf(0xFFEF9A9A.toInt(), 0xFF90CAF9.toInt(), 0xFFFFCC80.toInt(), 0xFFA5D6A7.toInt(),
        0xFFCE93D8.toInt(), 0xFFFFF59D.toInt(), 0xFF80CBC4.toInt(), 0xFFBCAAA4.toInt())

    private fun addSide(z: Float, left: Boolean) {
        sides += Side(z, 1.5f + rnd.nextFloat() * 3.5f, 2.2f + rnd.nextFloat() * 2f,
            buildingColors[rnd.nextInt(buildingColors.size)], left)
    }

    fun pause() { if (state == State.RUN) { state = State.PAUSE; invalidate() } }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        W = w.toFloat(); H = h.toFloat(); U = W * 0.30f; cx = W / 2
        horizon = H * 0.30f; base = H * 0.86f
        if (sides.isEmpty()) reset()
        skyShader = LinearGradient(0f, 0f, 0f, horizon, 0xFF4FC3F7.toInt(), 0xFFE1F5FE.toInt(), Shader.TileMode.CLAMP)
    }

    // ---------------------------------------------------------------- proyeksiya
    private fun s(z: Float) = D / (D + max(z, -D * 0.7f) + 1.2f) * 1.2f
    private fun sy(z: Float) = horizon + (base - horizon) * s(z)
    private fun sx(laneX: Float, z: Float) = cx + laneX * U * s(z)

    // ---------------------------------------------------------------- mantiq
    private fun update(dt: Float) {
        time += dt
        speed = min(34f, 13f + time * 0.22f)
        val dz = speed * dt
        dist += dz
        px += (lane - px) * min(1f, dt * 16f)

        if (jumpY > 0f || jumpV > 0f) {
            jumpY += jumpV * dt
            jumpV -= 24f * dt
            if (jumpY <= 0f) { jumpY = 0f; jumpV = 0f }
        }
        if (slide > 0f) slide -= dt

        for (o in objs) o.z -= dz
        objs.removeAll { it.z + it.len < -3f || it.taken }
        for (sd in sides) sd.z -= dz
        val l = sides.filter { it.left }.maxOfOrNull { it.z } ?: 0f
        val r = sides.filter { !it.left }.maxOfOrNull { it.z } ?: 0f
        sides.removeAll { it.z < -4f }
        if (l < FAR) addSide(l + 3f + rnd.nextFloat() * 3f, true)
        if (r < FAR) addSide(r + 3f + rnd.nextFloat() * 3f, false)

        nextSpawn -= dz
        if (nextSpawn <= 0f) { spawnRow(); nextSpawn = 9f + speed * (0.35f + rnd.nextFloat() * 0.35f) }

        // to'qnashuv
        val pl = Math.round(px)
        for (o in objs) {
            if (o.lane != pl) continue
            val hit = o.z < 0.45f && o.z + o.len > -0.45f
            if (!hit) continue
            when (o.type) {
                COIN -> if (jumpY < 1.3f) { o.taken = true; coins++ }
                BARRIER -> if (jumpY < 0.5f) crash()
                BAR -> if (slide <= 0f) crash()
                TRUCK -> crash()
            }
            if (state != State.RUN) return
        }
    }

    private fun spawnRow() {
        val z = FAR
        val lanes = mutableListOf(-1, 0, 1).shuffled(rnd)
        val k = if (rnd.nextFloat() < min(0.75f, 0.25f + time / 120f)) 2 else 1
        val used = lanes.take(k)
        for (l in used) {
            val t = when (rnd.nextInt(10)) { in 0..3 -> BARRIER; in 4..6 -> BAR; else -> TRUCK }
            if (t == TRUCK) {
                objs += Obj(l, z, TRUCK, 5f + rnd.nextFloat() * 3f, intArrayOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFF8E24AA.toInt(), 0xFFF4511E.toInt())[rnd.nextInt(4)])
            } else objs += Obj(l, z, t, 0.35f)
        }
        // tangalar bo'sh yo'lakda
        val free = lanes.drop(k)
        if (free.isNotEmpty() && rnd.nextFloat() < 0.8f) {
            val fl = free[rnd.nextInt(free.size)]
            val n = 4 + rnd.nextInt(4)
            for (i in 0 until n) objs += Obj(fl, z - 2f + i * 1.6f, COIN, 0.3f)
        }
    }

    private fun crash() {
        state = State.OVER
        shake = 0.35f
        (context as? Activity)?.let { Ui.vibrate(it, 200) }
        val best = prefs.getInt("run_best", 0)
        newRecord = score > best
        prefs.edit()
            .putInt("run_best", max(best, score))
            .putInt("run_coins", prefs.getInt("run_coins", 0) + coins)
            .apply()
    }

    // ---------------------------------------------------------------- boshqaruv
    private var downX = 0f; private var downY = 0f; private var swiped = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val th = Ui.dp(context, 30)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; swiped = false }
            MotionEvent.ACTION_MOVE -> if (!swiped && state == State.RUN) {
                val dx = e.x - downX; val dy = e.y - downY
                if (abs(dx) > th || abs(dy) > th) { swiped = true; swipe(dx, dy) }
            }
            MotionEvent.ACTION_UP -> if (!swiped) tap()
        }
        return true
    }

    private fun swipe(dx: Float, dy: Float) {
        if (abs(dx) > abs(dy)) {
            lane = (lane + if (dx > 0) 1 else -1).coerceIn(-1, 1)
        } else if (dy < 0) {
            if (jumpY <= 0.05f) { jumpV = 8.2f; jumpY = 0.01f; slide = 0f }
        } else {
            slide = 0.75f
            if (jumpY > 0f) jumpV = -16f
        }
    }

    private fun tap() {
        when (state) {
            State.READY, State.PAUSE -> { state = State.RUN; lastNs = 0L; invalidate() }
            State.OVER -> if (shake <= 0f) { reset(); state = State.RUN; lastNs = 0L; invalidate() }
            State.RUN -> {}
        }
    }

    // ---------------------------------------------------------------- chizish
    override fun onDraw(cv: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else min(0.033f, (now - lastNs) / 1e9f)
        lastNs = now
        if (state == State.RUN) update(dt)
        if (shake > 0f) shake -= dt

        cv.save()
        if (shake > 0f) cv.translate((rnd.nextFloat() - 0.5f) * 30f * shake, (rnd.nextFloat() - 0.5f) * 30f * shake)
        drawWorld(cv)
        cv.restore()
        drawHud(cv)

        if (state == State.RUN || shake > 0f) postInvalidateOnAnimation()
    }

    private fun drawWorld(cv: Canvas) {
        // osmon
        p.shader = skyShader; cv.drawRect(0f, 0f, W, horizon + 2, p); p.shader = null
        // quyosh va bulutlar
        p.color = 0xFFFFF176.toInt(); cv.drawCircle(W * 0.8f, horizon * 0.35f, U * 0.25f, p)
        p.color = Color.WHITE
        val cloudShift = (dist * 2f) % (W + 300f)
        for (i in 0..2) {
            val x = (W * (0.15f + i * 0.4f) - cloudShift * 0.2f + W * 2) % (W + 200f) - 100f
            val y = horizon * (0.3f + 0.15f * i)
            cv.drawOval(x, y, x + U * 0.6f, y + U * 0.18f, p)
            cv.drawOval(x + U * 0.15f, y - U * 0.1f, x + U * 0.45f, y + U * 0.12f, p)
        }
        // yer (o't)
        p.color = 0xFF7CB342.toInt(); cv.drawRect(0f, horizon, W, H, p)
        // yo'l
        val zn = -1.5f
        path.reset()
        path.moveTo(sx(-1.6f, FAR), sy(FAR)); path.lineTo(sx(1.6f, FAR), sy(FAR))
        path.lineTo(sx(1.6f, zn), sy(zn)); path.lineTo(sx(-1.6f, zn), sy(zn)); path.close()
        p.color = 0xFF5D5F6B.toInt(); cv.drawPath(path, p)
        // yo'l chetlari
        p.color = 0xFFECEFF1.toInt()
        for (side in floatArrayOf(-1.6f, 1.6f)) {
            path.reset()
            path.moveTo(sx(side, FAR), sy(FAR)); path.lineTo(sx(side + 0.06f * side, FAR), sy(FAR))
            path.lineTo(sx(side + 0.06f * side, zn), sy(zn)); path.lineTo(sx(side, zn), sy(zn)); path.close()
            cv.drawPath(path, p)
        }
        // yo'lak chiziqlari (harakatlanuvchi)
        p.color = 0xCCFFFFFF.toInt()
        val off = dist % 5f
        var z = -off - 1f
        while (z < FAR) {
            for (lx in floatArrayOf(-0.5f, 0.5f)) {
                val z2 = z + 2f
                path.reset()
                path.moveTo(sx(lx - 0.025f, z2), sy(z2)); path.lineTo(sx(lx + 0.025f, z2), sy(z2))
                path.lineTo(sx(lx + 0.025f, z), sy(z)); path.lineTo(sx(lx - 0.025f, z), sy(z)); path.close()
                cv.drawPath(path, p)
            }
            z += 5f
        }
        // binolar (uzoqdan yaqinga)
        for (sd in sides.sortedByDescending { it.z }) drawSide(cv, sd)

        // obyektlar: o'yinchidan uzoqdagilari, o'yinchi, keyin yaqinlari
        val sorted = objs.sortedByDescending { it.z }
        for (o in sorted) if (o.z > 0.3f) drawObj(cv, o)
        drawPlayer(cv)
        for (o in sorted) if (o.z <= 0.3f) drawObj(cv, o)
    }

    private fun drawSide(cv: Canvas, sd: Side) {
        val z1 = sd.z; val z2 = sd.z + sd.w
        if (z2 < -1.5f) return
        val zz1 = max(z1, -1.5f)
        val xIn = if (sd.left) -1.9f else 1.9f
        val xOut = if (sd.left) -1.9f - 1.6f else 1.9f + 1.6f
        // old yuz (yo'lga qaragan tomoni)
        path.reset()
        path.moveTo(sx(xIn, zz1), sy(zz1)); path.lineTo(sx(xIn, z2), sy(z2))
        path.lineTo(sx(xIn, z2), sy(z2) - sd.h * U * s(z2)); path.lineTo(sx(xIn, zz1), sy(zz1) - sd.h * U * s(zz1)); path.close()
        p.color = sd.color; cv.drawPath(path, p)
        // old tomoni
        rect.set(min(sx(xIn, zz1), sx(xOut, zz1)), sy(zz1) - sd.h * U * s(zz1), max(sx(xIn, zz1), sx(xOut, zz1)), sy(zz1))
        p.color = darker(sd.color, 0.85f); cv.drawRect(rect, p)
        // derazalar
        p.color = 0x99FFFFFF.toInt()
        val sc = s(zz1)
        val rows = (sd.h / 0.6f).toInt()
        for (r in 0 until rows) {
            val y = sy(zz1) - (r + 0.7f) * 0.6f * U * sc
            val w = abs(rect.width())
            for (k in 0..1) {
                val x = rect.left + w * (0.2f + k * 0.45f)
                cv.drawRect(x, y - 0.25f * U * sc, x + w * 0.2f, y, p)
            }
        }
    }

    private fun darker(c: Int, f: Float) = Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    private fun box(cv: Canvas, lx: Float, z: Float, len: Float, halfW: Float, y0: Float, y1: Float, color: Int) {
        // y0..y1 — yerdan balandlik (yo'lak birliklarida)
        val zA = max(z, -1.4f); val zB = z + len
        if (zB < -1.4f) return
        val sA = s(zA); val sB = s(zB)
        // ust tomoni
        path.reset()
        path.moveTo(sx(lx - halfW, zA), sy(zA) - y1 * U * sA); path.lineTo(sx(lx + halfW, zA), sy(zA) - y1 * U * sA)
        path.lineTo(sx(lx + halfW, zB), sy(zB) - y1 * U * sB); path.lineTo(sx(lx - halfW, zB), sy(zB) - y1 * U * sB); path.close()
        p.color = darker(color, 1.0f).let { Color.rgb(min(255, Color.red(it) + 40), min(255, Color.green(it) + 40), min(255, Color.blue(it) + 40)) }
        cv.drawPath(path, p)
        // yon tomoni (markazga qaragan)
        val sideX = if (lx < -0.1f) lx + halfW else if (lx > 0.1f) lx - halfW else Float.NaN
        if (!sideX.isNaN()) {
            path.reset()
            path.moveTo(sx(sideX, zA), sy(zA) - y0 * U * sA); path.lineTo(sx(sideX, zB), sy(zB) - y0 * U * sB)
            path.lineTo(sx(sideX, zB), sy(zB) - y1 * U * sB); path.lineTo(sx(sideX, zA), sy(zA) - y1 * U * sA); path.close()
            p.color = darker(color, 0.7f); cv.drawPath(path, p)
        }
        // old yuz
        rect.set(sx(lx - halfW, zA), sy(zA) - y1 * U * sA, sx(lx + halfW, zA), sy(zA) - y0 * U * sA)
        p.color = color; cv.drawRect(rect, p)
    }

    private fun drawObj(cv: Canvas, o: Obj) {
        val lx = o.lane.toFloat()
        val sc = s(o.z)
        when (o.type) {
            COIN -> {
                val x = sx(lx, o.z); val y = sy(o.z) - 0.45f * U * sc
                val r = 0.16f * U * sc
                val w = abs(cos(time * 5f + o.z)) * r
                p.color = 0xFFFFB300.toInt(); cv.drawOval(x - w - 2, y - r, x + w + 2, y + r, p)
                p.color = 0xFFFFE082.toInt(); cv.drawOval(x - w * 0.6f, y - r * 0.6f, x + w * 0.6f, y + r * 0.6f, p)
            }
            BARRIER -> {
                box(cv, lx, o.z, o.len, 0.42f, 0f, 0.42f, 0xFFE53935.toInt())
                // oq chiziqlar
                p.color = Color.WHITE
                val zA = max(o.z, -1.4f); val sA = s(zA)
                val left = sx(lx - 0.42f, zA); val wpx = 0.84f * U * sA
                val top = sy(zA) - 0.42f * U * sA; val hh = 0.42f * U * sA
                for (i in 0..2) cv.drawRect(left + wpx * (0.1f + i * 0.32f), top + hh * 0.3f, left + wpx * (0.24f + i * 0.32f), top + hh * 0.7f, p)
            }
            BAR -> {
                // ustunlar va yuqori to'siq
                box(cv, lx - 0.42f, o.z, o.len, 0.05f, 0f, 1.05f, 0xFF424242.toInt())
                box(cv, lx + 0.42f, o.z, o.len, 0.05f, 0f, 1.05f, 0xFF424242.toInt())
                box(cv, lx, o.z, o.len, 0.47f, 0.62f, 1.05f, 0xFFFFC107.toInt())
                val zA = max(o.z, -1.4f); val sA = s(zA)
                p.color = 0xFF212121.toInt()
                val left = sx(lx - 0.47f, zA); val wpx = 0.94f * U * sA
                val y0 = sy(zA) - 1.05f * U * sA; val hh = 0.43f * U * sA
                for (i in 0..3) {
                    path.reset()
                    val x = left + wpx * (0.05f + i * 0.25f)
                    path.moveTo(x, y0 + hh); path.lineTo(x + wpx * 0.1f, y0 + hh); path.lineTo(x + wpx * 0.2f, y0); path.lineTo(x + wpx * 0.1f, y0); path.close()
                    cv.drawPath(path, p)
                }
            }
            TRUCK -> {
                box(cv, lx, o.z, o.len, 0.44f, 0.12f, 1.35f, o.color)
                val zA = max(o.z, -1.4f); val sA = s(zA)
                val x = sx(lx, zA); val y = sy(zA)
                // old oyna va chiroqlar
                p.color = 0xFFB3E5FC.toInt()
                cv.drawRect(x - 0.32f * U * sA, y - 1.2f * U * sA, x + 0.32f * U * sA, y - 0.8f * U * sA, p)
                p.color = 0xFFFFF59D.toInt()
                cv.drawCircle(x - 0.3f * U * sA, y - 0.35f * U * sA, 0.07f * U * sA, p)
                cv.drawCircle(x + 0.3f * U * sA, y - 0.35f * U * sA, 0.07f * U * sA, p)
                p.color = 0xFF212121.toInt()
                cv.drawRect(x - 0.4f * U * sA, y - 0.15f * U * sA, x - 0.22f * U * sA, y, p)
                cv.drawRect(x + 0.22f * U * sA, y - 0.15f * U * sA, x + 0.4f * U * sA, y, p)
            }
        }
    }

    private fun drawPlayer(cv: Canvas) {
        val z = 0f
        val sc = s(z)
        val x = sx(px, z)
        val g = sy(z)
        val u = U * sc
        // soya
        p.color = 0x55000000
        val shw = 0.3f * u * (1f - min(0.5f, jumpY * 0.3f))
        cv.drawOval(x - shw, g - 0.06f * u, x + shw, g + 0.06f * u, p)

        val lift = jumpY * u
        val sliding = slide > 0f && jumpY <= 0.01f
        val phase = dist * 1.6f
        p.strokeCap = Paint.Cap.ROUND
        if (sliding) {
            // egilgan holat
            val y = g - 0.25f * u
            p.color = 0xFF283593.toInt(); p.strokeWidth = 0.13f * u; p.style = Paint.Style.STROKE
            cv.drawLine(x - 0.1f * u, y + 0.1f * u, x + 0.35f * u, g - 0.05f * u, p)
            p.style = Paint.Style.FILL
            p.color = 0xFF00897B.toInt()
            rect.set(x - 0.32f * u, y - 0.12f * u, x + 0.1f * u, y + 0.16f * u); cv.drawRoundRect(rect, 0.1f * u, 0.1f * u, p)
            p.color = 0xFFFFCC80.toInt(); cv.drawCircle(x - 0.36f * u, y - 0.08f * u, 0.12f * u, p)
            p.color = 0xFFFF7043.toInt(); cv.drawArc(x - 0.49f * u, y - 0.21f * u, x - 0.23f * u, y + 0.05f * u, 180f, 180f, true, p)
            return
        }
        val hip = g - lift - 0.38f * u
        val sw = if (jumpY > 0.01f) 0.5f else sin(phase)
        // oyoqlar
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.12f * u; p.color = 0xFF283593.toInt()
        cv.drawLine(x - 0.07f * u, hip, x - 0.07f * u + sw * 0.15f * u, g - lift - 0.02f * u, p)
        cv.drawLine(x + 0.07f * u, hip, x + 0.07f * u - sw * 0.15f * u, g - lift - 0.02f * u, p)
        // poyabzal
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        cv.drawCircle(x - 0.07f * u + sw * 0.15f * u, g - lift - 0.02f * u, 0.07f * u, p)
        cv.drawCircle(x + 0.07f * u - sw * 0.15f * u, g - lift - 0.02f * u, 0.07f * u, p)
        // tana (ko'ylak)
        p.color = 0xFF00897B.toInt()
        rect.set(x - 0.17f * u, hip - 0.36f * u, x + 0.17f * u, hip + 0.03f * u)
        cv.drawRoundRect(rect, 0.08f * u, 0.08f * u, p)
        // ryukzak
        p.color = 0xFFFFB300.toInt()
        rect.set(x - 0.13f * u, hip - 0.3f * u, x + 0.13f * u, hip - 0.06f * u)
        cv.drawRoundRect(rect, 0.05f * u, 0.05f * u, p)
        // qo'llar
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.09f * u; p.color = 0xFF00796B.toInt()
        val armY = hip - 0.3f * u
        cv.drawLine(x - 0.17f * u, armY, x - 0.27f * u, armY + 0.22f * u - sw * 0.1f * u, p)
        cv.drawLine(x + 0.17f * u, armY, x + 0.27f * u, armY + 0.22f * u + sw * 0.1f * u, p)
        p.style = Paint.Style.FILL
        // bosh (orqadan ko'rinish) va kepka
        p.color = 0xFF5D4037.toInt(); cv.drawCircle(x, hip - 0.5f * u, 0.15f * u, p)
        p.color = 0xFFFF7043.toInt()
        cv.drawArc(x - 0.16f * u, hip - 0.67f * u, x + 0.16f * u, hip - 0.37f * u, 180f, 180f, true, p)
        rect.set(x - 0.12f * u, hip - 0.55f * u, x + 0.12f * u, hip - 0.5f * u); cv.drawRect(rect, p)
    }

    private fun drawHud(cv: Canvas) {
        val pad = Ui.dp(context, 16).toFloat()
        val top = Ui.dp(context, 40).toFloat()
        txt.textSize = Ui.dp(context, 26).toFloat()
        txt.textAlign = Paint.Align.LEFT
        p.color = 0x66000000
        rect.set(pad - 10, top - txt.textSize, pad + txt.measureText("$score") + 10, top + 12); cv.drawRoundRect(rect, 16f, 16f, p)
        cv.drawText("$score", pad, top, txt)
        txt.textAlign = Paint.Align.RIGHT
        val ct = "🪙 $coins"
        rect.set(W - pad - txt.measureText(ct) - 10, top - txt.textSize, W - pad + 10, top + 12); cv.drawRoundRect(rect, 16f, 16f, p)
        cv.drawText(ct, W - pad, top, txt)

        if (state == State.RUN) return
        p.color = 0xAA000000.toInt(); cv.drawRect(0f, 0f, W, H, p)
        txt.textAlign = Paint.Align.CENTER
        val big = Ui.dp(context, 40).toFloat(); val small = Ui.dp(context, 18).toFloat()
        when (state) {
            State.READY, State.PAUSE -> {
                txt.textSize = big; cv.drawText(if (state == State.READY) "🏃 YUGUR!" else "⏸ Pauza", cx, H * 0.35f, txt)
                txt.textSize = small
                val lines = listOf("⬅️ ➡️  Surish — yo'lak almashtirish", "⬆️  Yuqoriga surish — sakrash",
                    "⬇️  Pastga surish — egilish", "", "🔴 Qizil to'siq — sakrang", "🟡 Sariq to'siq — egiling",
                    "🚚 Yuk mashinasi — aylanib o'ting", "", "🏆 Rekord: ${prefs.getInt("run_best", 0)}", "", "Boshlash uchun ekranga bosing")
                lines.forEachIndexed { i, s -> cv.drawText(s, cx, H * 0.43f + i * small * 1.6f, txt) }
            }
            State.OVER -> {
                txt.textSize = big; cv.drawText(if (newRecord) "🏆 YANGI REKORD!" else "💥 O'yin tugadi", cx, H * 0.38f, txt)
                txt.textSize = big * 1.4f; txt.color = 0xFFFFE082.toInt(); cv.drawText("$score", cx, H * 0.48f, txt); txt.color = Color.WHITE
                txt.textSize = small
                cv.drawText("Masofa: ${dist.toInt()} m  ·  Tangalar: $coins", cx, H * 0.54f, txt)
                cv.drawText("Rekord: ${prefs.getInt("run_best", 0)}  ·  Jami tangalar: ${prefs.getInt("run_coins", 0)}", cx, H * 0.58f, txt)
                cv.drawText("Qayta o'ynash uchun ekranga bosing", cx, H * 0.66f, txt)
            }
            else -> {}
        }
    }
}
