package com.perenoel.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Visage du Père Noël dessiné et animé, avec des expressions (joie, surprise, curiosité,
 * tendresse, rire, clin d'œil) et des visiteurs : le lutin Pistache et le renne Comète.
 */
class SantaView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mood { NEUTRAL, HAPPY, CURIOUS, SURPRISED, TENDER }
    enum class Visitor { ELF, REINDEER }

    var speaking = false
    var thinking = false
    var listening = false
    var mood = Mood.NEUTRAL
    var visitorsEnabled = true

    /** Appelé quand un visiteur vient d'arriver à l'écran. */
    var onVisitor: ((Visitor) -> Unit)? = null

    /** Appelé quand le traîneau passe dans le ciel. */
    var onSleigh: (() -> Unit)? = null

    var sleeping = false
        private set

    // --- Sommeil et bâillement ---
    private var sleepStart = 0L
    private var sleepAmount = 0f
    private var breath = 0f
    private var yawnStart = 0L
    private var yawnAmount = 0f

    // --- Traîneau ---
    private var sleighActive = false
    private var sleighStart = 0L
    private var sleighDir = 1
    private var sleighY = 0.08f
    private var sleighAnnounced = false
    private var nextSleigh = System.currentTimeMillis() + 40000 + Random.nextLong(30000)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    // --- État du visage ---
    private var mouth = 0f
    private var mouthTarget = 0f
    private var nextMouthChange = 0L
    private var level = 0f
    private var levelTime = 0L
    private var eyeOpen = 1f
    private var nextBlink = System.currentTimeMillis() + 2500
    private var blinkStart = 0L
    private var lookX = 0f
    private var lookY = 0f
    private var lookTargetX = 0f
    private var lookTargetY = 0f
    private var nextLook = 0L
    private var time = 0f
    private var lastFrame = 0L
    private var bounce = 0f
    private var laughUntil = 0L
    private var winkStart = 0L
    private var nextWink = System.currentTimeMillis() + 15000

    // Expressions (valeurs lissées)
    private var smile = 0.45f
    private var happyEyes = 0f
    private var eyeScale = 1f
    private var browRaise = 0f
    private var browWorry = 0f
    private var browCurious = 0f
    private var tilt = 0f
    private var blush = 0.5f
    private var surprise = 0f

    // --- Visiteurs ---
    private var visitor: Visitor? = null
    private var lastVisitor: Visitor? = null
    private var visitorStart = 0L
    private var visitorAnnounced = false
    private var nextVisit = System.currentTimeMillis() + 25000 + Random.nextLong(15000)
    private val visitorRect = RectF()
    private var lastTouchX = -1f
    private var lastTouchY = -1f

    // --- Dessin ---
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, val phase: Float)

    private val flakes = ArrayList<Flake>()
    private var bgShader: Shader? = null

    private val skin = Color.rgb(247, 206, 176)
    private val white = Color.rgb(250, 250, 252)
    private val shade = Color.rgb(218, 223, 234)
    private val red = Color.rgb(200, 30, 40)
    private val redDark = Color.rgb(150, 15, 25)
    private val dark = Color.rgb(70, 45, 35)
    private val gold = Color.rgb(240, 200, 60)

    // --- API publique ---

    /** Appelé à chaque mot prononcé (voix du téléphone). */
    fun pulse() {
        mouthTarget = 1f
        nextMouthChange = System.currentTimeMillis() + 90
    }

    /** Volume réel de la voix (0..1) pour synchroniser la bouche. */
    fun setLevel(l: Float) {
        level = l
        if (l > 0.03f) levelTime = System.currentTimeMillis()
    }

    /** Grand rire : yeux plissés, joues rouges, sautillement. */
    fun laugh() {
        bounce = 1f
        laughUntil = System.currentTimeMillis() + 1500
    }

    /** S'endort (le ronflement est joué par l'activité, au même rythme : cycle de 4 s). */
    fun sleep() {
        sleeping = true
        sleepStart = System.currentTimeMillis()
        mood = Mood.NEUTRAL
    }

    /** Se réveille en sursaut, joyeusement. */
    fun wake() {
        if (!sleeping) return
        sleeping = false
        bounce = 0.6f
        blinkStart = System.currentTimeMillis()
    }

    /** Grand bâillement. */
    fun yawn() {
        yawnStart = System.currentTimeMillis()
    }

    private fun breathAt(ms: Long): Float {
        val c = (ms % 4000L).toFloat()
        return when {
            c < 1550f -> easeInOut(c / 1550f)
            c < 1950f -> 1f
            c < 3150f -> 1f - easeInOut((c - 1950f) / 1200f)
            else -> 0f
        }
    }

    private fun isExhaling(): Boolean {
        val c = (System.currentTimeMillis() - sleepStart) % 4000L
        return c in 1950L..2500L
    }

    private fun easeInOut(x: Float): Float = 0.5f - 0.5f * cos(PI.toFloat() * x.coerceIn(0f, 1f))

    /** Le visiteur touché lors du dernier appui, s'il y en a un. */
    fun touchedVisitor(): Visitor? {
        val v = visitor ?: return null
        return if (visitorRect.contains(lastTouchX, lastTouchY)) v else null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lastTouchX = event.x
            lastTouchY = event.y
        }
        return super.onTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.rgb(8, 16, 52), Color.rgb(26, 44, 104), Color.rgb(58, 78, 140)),
            null, Shader.TileMode.CLAMP
        )
        flakes.clear()
        repeat(80) {
            flakes.add(
                Flake(
                    Random.nextFloat() * w, Random.nextFloat() * h,
                    2f + Random.nextFloat() * 5f, 30f + Random.nextFloat() * 70f,
                    Random.nextFloat() * 2f * PI.toFloat()
                )
            )
        }
    }

    // --- Animation ---

    private fun approach(current: Float, target: Float, rate: Float, dt: Float) =
        current + (target - current) * min(1f, dt * rate)

    private fun update(dt: Float) {
        val now = System.currentTimeMillis()
        time += dt
        val laughing = now < laughUntil
        sleepAmount = approach(sleepAmount, if (sleeping) 1f else 0f, 3f, dt)
        breath = if (sleeping) breathAt(now - sleepStart) else approach(breath, 0f, 3f, dt)
        val yp = (now - yawnStart).toFloat() / YAWN_MS
        yawnAmount = if (yp in 0f..1f) sin(PI.toFloat() * yp) else 0f

        // Bouche
        if (speaking && now - levelTime < 250) {
            mouthTarget = level
        } else if (speaking) {
            if (now > nextMouthChange) {
                mouthTarget = 0.15f + Random.nextFloat() * 0.85f
                nextMouthChange = now + 70 + Random.nextLong(110)
            }
        } else if (laughing) {
            mouthTarget = 0.35f // grand sourire, sans « faire semblant » de parler
        } else if (sleeping) {
            mouthTarget = 0.08f + 0.17f * breath
        } else {
            mouthTarget = 0f
        }
        mouth = approach(mouth, mouthTarget, 18f, dt)

        // Clignement et clin d'œil
        if (now > nextBlink) {
            blinkStart = now
            nextBlink = now + 2500 + Random.nextLong(3500)
        }
        val b = (now - blinkStart).toFloat()
        eyeOpen = max(0.08f, if (b < 160f) abs(b - 80f) / 80f else 1f)
        val idle = !speaking && !listening && !thinking && !sleeping && yawnAmount == 0f
        if (idle && now > nextWink) {
            winkStart = now
            nextWink = now + 15000 + Random.nextLong(20000)
        }

        // Regard
        if (thinking) {
            lookTargetX = 0.6f * sin(time * 1.5f)
            lookTargetY = -1f
        } else if (now > nextLook) {
            lookTargetX = if (Random.nextFloat() < 0.6f) 0f else Random.nextFloat() * 2f - 1f
            lookTargetY = if (Random.nextFloat() < 0.7f) 0f else Random.nextFloat() * 0.8f - 0.4f
            nextLook = now + 1500 + Random.nextLong(2500)
        }
        // Il regarde le visiteur
        when (visitor) {
            Visitor.ELF -> { lookTargetX = -1f; lookTargetY = 0.6f }
            Visitor.REINDEER -> { lookTargetX = 1f; lookTargetY = 0.3f }
            null -> Unit
        }
        lookX = approach(lookX, lookTargetX, 6f, dt)
        lookY = approach(lookY, lookTargetY, 6f, dt)

        // Expressions
        var smileT = 0.45f
        var happyT = 0f
        var scaleT = 1f
        var raiseT = 0f
        var worryT = 0f
        var curiousT = 0f
        var tiltT = sin(time * 0.7f) * 2f
        var blushT = 0.5f
        var surpriseT = 0f
        when (mood) {
            Mood.HAPPY -> { smileT = 1f; blushT = 0.9f }
            Mood.CURIOUS -> { smileT = 0.5f; curiousT = 1f; tiltT += 7f; raiseT = 0.3f }
            Mood.SURPRISED -> { smileT = 0.2f; surpriseT = 1f; scaleT = 1.3f; raiseT = 1f }
            Mood.TENDER -> { smileT = 0.6f; worryT = 1f; tiltT -= 5f; blushT = 0.7f }
            Mood.NEUTRAL -> Unit
        }
        if (visitor != null) { smileT = max(smileT, 0.9f); raiseT = max(raiseT, 0.5f) }
        if (listening) { tiltT += 6f; raiseT = max(raiseT, 0.8f); scaleT = max(scaleT, 1.1f); smileT = 0.6f }
        if (thinking) { curiousT = 1f; tiltT -= 4f; smileT = 0.3f }
        if (laughing) { happyT = 1f; smileT = 1f; blushT = 1f }
        if (speaking) raiseT += 0.3f * mouth
        if (sleeping) { smileT = 0.3f; tiltT = 9f + breath * 2f; raiseT = -0.3f; blushT = 0.7f; curiousT = 0f }
        if (yawnAmount > 0f) { raiseT = 1f; tiltT -= 6f * yawnAmount; smileT = 0f }

        smile = approach(smile, smileT, 6f, dt)
        happyEyes = approach(happyEyes, happyT, 10f, dt)
        eyeScale = approach(eyeScale, scaleT, 8f, dt)
        browRaise = approach(browRaise, raiseT, 8f, dt)
        browWorry = approach(browWorry, worryT, 6f, dt)
        browCurious = approach(browCurious, curiousT, 6f, dt)
        tilt = approach(tilt, tiltT, 4f, dt)
        blush = approach(blush, blushT, 4f, dt)
        surprise = approach(surprise, surpriseT, 8f, dt)

        bounce = max(0f, bounce - dt * 1.2f)

        // Visiteurs
        if (visitor == null && visitorsEnabled && idle && now > nextVisit) {
            val v = if (lastVisitor == null || Random.nextFloat() < 0.3f) {
                if (Random.nextBoolean()) Visitor.ELF else Visitor.REINDEER
            } else {
                if (lastVisitor == Visitor.ELF) Visitor.REINDEER else Visitor.ELF
            }
            visitor = v
            lastVisitor = v
            visitorStart = now
            visitorAnnounced = false
        }
        val v = visitor
        if (v != null) {
            val vt = now - visitorStart
            if (!visitorAnnounced && vt >= ENTER_MS) {
                visitorAnnounced = true
                post { onVisitor?.invoke(v) }
            }
            if (vt > ENTER_MS + STAY_MS + EXIT_MS) {
                visitor = null
                visitorRect.setEmpty()
                nextVisit = now + 45000 + Random.nextLong(45000)
            }
        }

        // Traîneau
        if (!sleighActive && now > nextSleigh) {
            sleighActive = true
            sleighStart = now
            sleighDir = if (Random.nextBoolean()) 1 else -1
            sleighY = 0.04f + Random.nextFloat() * 0.06f
            sleighAnnounced = false
        }
        if (sleighActive) {
            val st = now - sleighStart
            if (!sleighAnnounced && st > SLEIGH_MS * 0.3f) {
                sleighAnnounced = true
                if (!sleeping) post { onSleigh?.invoke() }
            }
            if (st > SLEIGH_MS) {
                sleighActive = false
                nextSleigh = now + 70000 + Random.nextLong(80000)
            }
        }

        // Neige
        for (f in flakes) {
            f.y += f.speed * dt
            f.x += sin(time + f.phase) * 12f * dt
            if (f.y > height + 10) {
                f.y = -10f
                f.x = Random.nextFloat() * width
            }
        }
    }

    private fun visitorPresence(): Float {
        val vt = (System.currentTimeMillis() - visitorStart).toFloat()
        return when {
            vt < ENTER_MS -> easeOut(vt / ENTER_MS)
            vt < ENTER_MS + STAY_MS -> 1f
            else -> 1f - easeOut(((vt - ENTER_MS - STAY_MS) / EXIT_MS).coerceIn(0f, 1f))
        }
    }

    private fun easeOut(x: Float): Float {
        val k = 1f - x.coerceIn(0f, 1f)
        return 1f - k * k * k
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val nowNs = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else min(0.05f, (nowNs - lastFrame) / 1_000_000_000f)
        lastFrame = nowNs
        update(dt)

        val w = width.toFloat()
        val h = height.toFloat()

        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        paint.color = Color.WHITE
        paint.alpha = 190
        for (f in flakes) canvas.drawCircle(f.x, f.y, f.r, paint)
        paint.alpha = 255

        val s = min(w / 440f, h / 720f)
        val cx = w / 2f
        val cy = h * 0.43f

        if (sleighActive) drawSleighScene(canvas, w, h, s)

        val bob = (if (sleeping) 0f else sin(time * 2f) * 3f) - sleepAmount * breath * 6f - yawnAmount * 10f +
            (if (speaking) sin(time * 9f) * 2.5f * mouth else 0f) -
            abs(sin(time * 14f)) * 14f * bounce

        canvas.save()
        canvas.translate(cx, cy + bob * s)
        canvas.scale(s, s)
        drawSanta(canvas)
        canvas.restore()

        if (listening) {
            strokePaint.color = Color.argb((120 + 80 * sin(time * 6f)).toInt(), 255, 215, 90)
            strokePaint.strokeWidth = 10f * s
            canvas.drawCircle(cx, cy, 290f * s, strokePaint)
        }

        val v = visitor
        if (v != null) {
            val p = visitorPresence()
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(s, s)
            if (v == Visitor.ELF) {
                val ox = -150f - (1f - p) * 300f
                val oy = 335f - abs(sin(time * 5f)) * 8f
                canvas.translate(ox, oy)
                drawElf(canvas)
                visitorRect.set(cx + (ox - 60f) * s, cy + (oy - 240f) * s, cx + (ox + 60f) * s, cy + oy * s)
            } else {
                val ox = 178f + (1f - p) * 300f
                val oy = 70f + sin(time * 2.2f) * 4f
                canvas.translate(ox, oy)
                canvas.rotate(sin(time * 1.8f) * 6f - 8f)
                drawReindeer(canvas)
                visitorRect.set(cx + (ox - 75f) * s, cy + (oy - 130f) * s, cx + (ox + 75f) * s, cy + (oy + 120f) * s)
            }
            canvas.restore()
        }

        postInvalidateOnAnimation()
    }

    // --- Le Père Noël ---

    private fun drawSanta(c: Canvas) {
        // Manteau (ne penche pas avec la tête)
        paint.color = red
        rect.set(-210f, 120f, 210f, 460f)
        c.drawRoundRect(rect, 160f, 160f, paint)
        paint.color = white
        c.drawRect(-30f, 150f, 30f, 460f, paint)

        c.save()
        c.rotate(tilt, 0f, 130f)

        // Cheveux
        paint.color = shade
        c.drawCircle(-98f, -45f, 42f, paint)
        c.drawCircle(98f, -45f, 42f, paint)

        // Barbe
        val beard = floatArrayOf(
            -115f, 10f, 55f, -128f, 70f, 55f, -102f, 130f, 56f, -56f, 176f, 56f,
            0f, 198f, 58f, 56f, 176f, 56f, 102f, 130f, 56f, 128f, 70f, 55f, 115f, 10f, 55f
        )
        paint.color = shade
        var i = 0
        while (i < beard.size) {
            c.drawCircle(beard[i], beard[i + 1] + 7f, beard[i + 2], paint); i += 3
        }
        paint.color = white
        i = 0
        while (i < beard.size) {
            c.drawCircle(beard[i], beard[i + 1], beard[i + 2], paint); i += 3
        }
        rect.set(-122f, -20f, 122f, 195f)
        c.drawOval(rect, paint)

        // Oreilles et visage
        paint.color = skin
        rect.set(-108f, -62f, -74f, -10f); c.drawOval(rect, paint)
        rect.set(74f, -62f, 108f, -10f); c.drawOval(rect, paint)
        rect.set(-88f, -122f, 88f, 62f); c.drawOval(rect, paint)

        // Joues (remontent quand il sourit)
        paint.color = Color.argb((70 + 100 * blush).toInt().coerceIn(0, 255), 240, 110, 110)
        val cheekY = 10f - 6f * smile
        val cheekR = 21f + 4f * smile
        c.drawCircle(-52f, cheekY, cheekR, paint)
        c.drawCircle(52f, cheekY, cheekR, paint)

        drawMouth(c)

        // Nez
        paint.color = Color.rgb(236, 150, 130)
        c.drawCircle(0f, 2f, 17f, paint)
        paint.color = Color.argb(150, 255, 255, 255)
        c.drawCircle(-5f, -4f, 5f, paint)

        // Moustache
        val lift = mouth * 7f + smile * 6f + yawnAmount * 10f +
            (if (sleeping && isExhaling()) sin(time * 45f) * 2.5f else 0f)
        paint.color = shade
        c.save(); c.rotate(-14f - lift, -8f, 42f); rect.set(-82f, 26f, -2f, 60f); c.drawOval(rect, paint); c.restore()
        c.save(); c.rotate(14f + lift, 8f, 42f); rect.set(2f, 26f, 82f, 60f); c.drawOval(rect, paint); c.restore()
        paint.color = white
        c.save(); c.rotate(-14f - lift, -8f, 40f); rect.set(-82f, 22f, -2f, 56f); c.drawOval(rect, paint); c.restore()
        c.save(); c.rotate(14f + lift, 8f, 40f); rect.set(2f, 22f, 82f, 56f); c.drawOval(rect, paint); c.restore()
        c.drawCircle(0f, 30f, 14f, paint)

        // Yeux et sourcils
        val winking = System.currentTimeMillis() - winkStart < 450
        for (side in intArrayOf(-1, 1)) {
            val ex = side * 34f
            val ey = -38f
            if (sleepAmount > 0.5f || yawnAmount > 0.35f) {
                // Yeux fermés (dodo ou bâillement)
                strokePaint.color = dark
                strokePaint.strokeWidth = 4.5f
                path.reset()
                path.moveTo(ex - 12f, ey - 2f)
                path.quadTo(ex, ey + 8f, ex + 12f, ey - 2f)
                c.drawPath(path, strokePaint)
            } else if (happyEyes > 0.5f || (winking && side == 1)) {
                // Yeux plissés de bonheur
                strokePaint.color = dark
                strokePaint.strokeWidth = 5f
                path.reset()
                path.moveTo(ex - 12f, ey + 4f)
                path.quadTo(ex, ey - 11f, ex + 12f, ey + 4f)
                c.drawPath(path, strokePaint)
            } else if (eyeOpen > 0.3f) {
                val ew = 13f * eyeScale
                val eh = 14f * eyeOpen * eyeScale * (1f - 0.25f * smile)
                paint.color = Color.WHITE
                rect.set(ex - ew, ey - eh, ex + ew, ey + eh)
                c.drawOval(rect, paint)
                val pr = 8f * (1f - 0.3f * surprise)
                val px = ex + lookX * 5f
                val py = ey + lookY * 5f * eyeOpen
                paint.color = Color.rgb(60, 40, 30)
                rect.set(px - pr, py - min(pr * 1.1f, eh), px + pr, py + min(pr * 1.1f, eh))
                c.drawOval(rect, paint)
                paint.color = Color.WHITE
                c.drawCircle(px + 3f, py - 3f * eyeOpen, 2.5f, paint)
            } else {
                strokePaint.color = Color.rgb(120, 70, 60)
                strokePaint.strokeWidth = 3f
                c.drawLine(ex - 12f, ey, ex + 12f, ey, strokePaint)
            }

            // Sourcils : levés (surprise, écoute), inquiets (tendresse), un seul levé (curiosité)
            val by = -64f - browRaise * 10f - surprise * 6f
            val innerX = ex - side * 19f
            val outerX = ex + side * 19f
            val curiousLift = if (side == 1) browCurious * 12f else -browCurious * 2f
            val innerY = by + 6f - browWorry * 8f - curiousLift
            val outerY = by + 6f + browWorry * 4f - curiousLift
            strokePaint.color = white
            strokePaint.strokeWidth = 12f
            path.reset()
            path.moveTo(outerX, outerY)
            path.quadTo(ex, by - 8f - curiousLift, innerX, innerY)
            c.drawPath(path, strokePaint)
        }

        // Bonnet
        val sway = sin(time * 1.6f) * 6f + bounce * sin(time * 20f) * 8f
        paint.color = red
        path.reset()
        path.moveTo(-98f, -100f)
        path.cubicTo(-100f, -190f, -30f, -255f, 60f, -245f)
        path.cubicTo(110f + sway, -238f, 150f + sway, -200f, 165f + sway, -140f)
        path.lineTo(140f + sway, -132f)
        path.cubicTo(128f + sway, -175f, 105f, -195f, 80f, -192f)
        path.cubicTo(92f, -150f, 98f, -125f, 98f, -100f)
        path.close()
        c.drawPath(path, paint)
        paint.color = redDark
        path.reset()
        path.moveTo(80f, -192f)
        path.cubicTo(92f, -150f, 98f, -125f, 98f, -100f)
        path.lineTo(84f, -100f)
        path.cubicTo(84f, -130f, 80f, -160f, 70f, -190f)
        path.close()
        c.drawPath(path, paint)
        paint.color = white
        rect.set(-112f, -134f, 112f, -86f)
        c.drawRoundRect(rect, 24f, 24f, paint)
        c.drawCircle(155f + sway, -128f, 26f, paint)

        // Zzz qui s'envolent
        if (sleepAmount > 0.05f) {
            val now = System.currentTimeMillis()
            for (k in 0..2) {
                val q = (((now - sleepStart + k * 1000L) % 3000L).toFloat()) / 3000f
                val zx = 115f + q * 70f + sin(q * 6f) * 8f
                val zy = -150f - q * 130f
                textPaint.textSize = 26f + q * 30f
                textPaint.alpha = (sin(PI.toFloat() * q) * 230f * sleepAmount).toInt().coerceIn(0, 255)
                c.drawText("Z", zx, zy, textPaint)
            }
        }

        c.restore()
    }

    private fun drawMouth(c: Canvas) {
        val m = mouth
        val bottom: Float
        path.reset()
        if (yawnAmount > 0.08f) {
            val r = 12f + 20f * yawnAmount
            bottom = 60f + 62f * yawnAmount
            rect.set(-r, 48f, r, bottom)
            path.addOval(rect, Path.Direction.CW)
        } else if (surprise > 0.5f) {
            val r = 10f + 8f * m
            bottom = 68f + 30f * m
            rect.set(-r, 50f, r, bottom)
            path.addOval(rect, Path.Direction.CW)
        } else {
            val mw = 22f + 6f * m + 8f * smile
            val cornerY = 54f - 7f * smile
            val ctrl = cornerY + 16f + 46f * m + 10f * smile
            bottom = (cornerY + ctrl) / 2f
            path.moveTo(-mw, cornerY)
            path.quadTo(0f, 50f, mw, cornerY)
            path.quadTo(0f, ctrl, -mw, cornerY)
            path.close()
        }
        paint.color = Color.rgb(110, 20, 30)
        c.drawPath(path, paint)
        if (m > 0.25f || yawnAmount > 0.3f) {
            c.save()
            c.clipPath(path)
            paint.color = Color.WHITE
            c.drawRect(-40f, 46f, 40f, 57f, paint)
            paint.color = Color.rgb(230, 110, 120)
            rect.set(-16f, bottom - 14f, 16f, bottom + 8f)
            c.drawOval(rect, paint)
            c.restore()
        }
    }

    // --- Le lutin Pistache (origine : entre ses pieds) ---

    private fun drawElf(c: Canvas) {
        val green = Color.rgb(40, 150, 70)
        val greenDark = Color.rgb(25, 105, 50)
        val vt = (System.currentTimeMillis() - visitorStart).toFloat()
        val wave = if (vt > ENTER_MS && vt < ENTER_MS + STAY_MS) sin(time * 9f) * 22f else 0f

        // Jambes rayées
        paint.color = red
        c.drawRect(-22f, -52f, -8f, 0f, paint)
        c.drawRect(8f, -52f, 22f, 0f, paint)
        paint.color = white
        for (k in 0..2) {
            c.drawRect(-22f, -46f + k * 15f, -8f, -39f + k * 15f, paint)
            c.drawRect(8f, -46f + k * 15f, 22f, -39f + k * 15f, paint)
        }
        // Chaussures pointues
        paint.color = Color.rgb(110, 60, 30)
        rect.set(-38f, -10f, -4f, 5f); c.drawOval(rect, paint)
        rect.set(4f, -10f, 38f, 5f); c.drawOval(rect, paint)
        c.drawCircle(-37f, -7f, 5f, paint)
        c.drawCircle(37f, -7f, 5f, paint)

        // Bras gauche (le long du corps)
        paint.color = greenDark
        c.save(); c.rotate(18f, -28f, -112f)
        rect.set(-36f, -116f, -20f, -74f); c.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = skin; c.drawCircle(-28f, -71f, 8f, paint)
        c.restore()

        // Tunique
        paint.color = green
        path.reset()
        path.moveTo(-36f, -48f)
        path.lineTo(36f, -48f)
        path.lineTo(26f, -118f)
        path.lineTo(-26f, -118f)
        path.close()
        c.drawPath(path, paint)
        rect.set(-30f, -126f, 30f, -98f); c.drawRoundRect(rect, 16f, 16f, paint)
        // Ourlet en dents de scie
        paint.color = gold
        path.reset()
        path.moveTo(-36f, -48f)
        var x = -36f
        while (x < 36f) {
            path.lineTo(x + 6f, -40f); path.lineTo(x + 12f, -48f); x += 12f
        }
        path.close()
        c.drawPath(path, paint)
        // Ceinture
        paint.color = Color.rgb(40, 30, 30)
        c.drawRect(-32f, -74f, 32f, -63f, paint)
        paint.color = gold
        c.drawRect(-8f, -76f, 8f, -61f, paint)
        paint.color = Color.rgb(40, 30, 30)
        c.drawRect(-4f, -72f, 4f, -65f, paint)

        // Bras droit qui fait coucou
        paint.color = greenDark
        c.save(); c.rotate(-150f + wave, 28f, -112f)
        rect.set(20f, -116f, 36f, -74f); c.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = skin; c.drawCircle(28f, -71f, 9f, paint)
        c.restore()

        // Tête
        paint.color = skin
        path.reset()
        path.moveTo(-25f, -160f); path.lineTo(-50f, -176f); path.lineTo(-27f, -142f); path.close()
        path.moveTo(25f, -160f); path.lineTo(50f, -176f); path.lineTo(27f, -142f); path.close()
        c.drawPath(path, paint)
        c.drawCircle(0f, -150f, 30f, paint)
        paint.color = Color.argb(120, 240, 110, 110)
        c.drawCircle(-16f, -140f, 7f, paint)
        c.drawCircle(16f, -140f, 7f, paint)
        paint.color = dark
        rect.set(-14f, -158f - 5f * eyeOpen, -6f, -158f + 5f * eyeOpen); c.drawOval(rect, paint)
        rect.set(6f, -158f - 5f * eyeOpen, 14f, -158f + 5f * eyeOpen); c.drawOval(rect, paint)
        paint.color = Color.rgb(230, 140, 120)
        c.drawCircle(0f, -148f, 4f, paint)
        strokePaint.color = dark
        strokePaint.strokeWidth = 3f
        path.reset()
        path.moveTo(-11f, -138f)
        path.quadTo(0f, -127f, 11f, -138f)
        c.drawPath(path, strokePaint)

        // Bonnet de lutin
        val hatSway = sin(time * 3f) * 5f
        paint.color = green
        path.reset()
        path.moveTo(-32f, -166f)
        path.quadTo(-18f, -222f, 28f + hatSway, -236f)
        path.quadTo(8f, -205f, 32f, -166f)
        path.close()
        c.drawPath(path, paint)
        paint.color = red
        rect.set(-34f, -178f, 34f, -162f); c.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = gold
        c.drawCircle(30f + hatSway, -236f, 8f, paint)
    }

    // --- Le renne Comète (origine : centre de la tête) ---

    private fun drawReindeer(c: Canvas) {
        val brown = Color.rgb(150, 95, 55)
        val brownDark = Color.rgb(115, 70, 38)
        val light = Color.rgb(230, 200, 160)

        // Cou et écharpe
        paint.color = brown
        rect.set(-30f, 20f, 30f, 220f); c.drawRoundRect(rect, 26f, 26f, paint)
        paint.color = red
        rect.set(-38f, 48f, 38f, 72f); c.drawRoundRect(rect, 12f, 12f, paint)
        rect.set(8f, 58f, 30f, 120f); c.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = white
        c.drawRect(8f, 85f, 30f, 92f, paint)
        c.drawRect(8f, 102f, 30f, 109f, paint)

        // Bois
        strokePaint.color = Color.rgb(125, 85, 50)
        strokePaint.strokeWidth = 9f
        for (side in intArrayOf(-1, 1)) {
            path.reset()
            path.moveTo(side * 16f, -40f)
            path.quadTo(side * 30f, -80f, side * 56f, -106f)
            path.moveTo(side * 29f, -72f)
            path.quadTo(side * 50f, -76f, side * 64f, -66f)
            path.moveTo(side * 43f, -92f)
            path.quadTo(side * 40f, -116f, side * 30f, -128f)
            c.drawPath(path, strokePaint)
        }

        // Oreilles qui bougent
        val twitch = sin(time * 7f) * if (sin(time * 0.9f) > 0.6f) 10f else 1f
        for (side in intArrayOf(-1, 1)) {
            c.save()
            c.rotate(side * (28f + twitch), side * 36f, -24f)
            paint.color = brown
            rect.set(side * 36f - 22f, -34f, side * 36f + 22f, -14f)
            rect.sort()
            c.drawOval(rect, paint)
            paint.color = light
            rect.set(side * 36f - 12f, -29f, side * 36f + 12f, -19f)
            rect.sort()
            c.drawOval(rect, paint)
            c.restore()
        }

        // Tête et museau
        paint.color = brown
        rect.set(-40f, -50f, 40f, 46f); c.drawOval(rect, paint)
        paint.color = brownDark
        rect.set(-14f, -50f, 14f, -30f); c.drawOval(rect, paint)
        paint.color = light
        rect.set(-30f, 4f, 30f, 50f); c.drawOval(rect, paint)
        paint.color = Color.rgb(50, 30, 25)
        rect.set(-13f, 8f, 13f, 24f); c.drawOval(rect, paint)
        paint.color = Color.argb(160, 255, 255, 255)
        c.drawCircle(-4f, 12f, 3f, paint)
        strokePaint.color = dark
        strokePaint.strokeWidth = 3f
        path.reset()
        path.moveTo(-10f, 35f)
        path.quadTo(0f, 44f, 10f, 35f)
        c.drawPath(path, strokePaint)

        // Yeux
        for (side in intArrayOf(-1, 1)) {
            val ex = side * 17f
            val ey = -14f
            paint.color = Color.WHITE
            rect.set(ex - 9f, ey - 11f * eyeOpen, ex + 9f, ey + 11f * eyeOpen); c.drawOval(rect, paint)
            if (eyeOpen > 0.3f) {
                paint.color = Color.rgb(40, 25, 20)
                c.drawCircle(ex - 3f, ey + 1f, 5.5f, paint)
                paint.color = Color.WHITE
                c.drawCircle(ex - 1f, ey - 2f, 2f, paint)
            }
            strokePaint.color = dark
            strokePaint.strokeWidth = 2.5f
            c.drawLine(ex + side * 7f, ey - 9f, ex + side * 12f, ey - 14f, strokePaint)
        }
        paint.color = Color.argb(110, 240, 110, 110)
        c.drawCircle(-25f, 6f, 7f, paint)
        c.drawCircle(25f, 6f, 7f, paint)
    }

    // --- Le traîneau dans le ciel ---

    private fun sleighPos(stMs: Float, w: Float, h: Float, ss: Float, out: FloatArray) {
        val p = stMs / SLEIGH_MS
        val start = -300f * ss
        val end = w + 300f * ss
        out[0] = if (sleighDir == 1) start + (end - start) * p else end - (end - start) * p
        out[1] = sleighY * h + 30f * ss + sin(stMs / 650f) * 14f * ss
    }

    private fun drawSleighScene(c: Canvas, w: Float, h: Float, s: Float) {
        val ss = s * 0.5f
        val st = (System.currentTimeMillis() - sleighStart).toFloat()
        val pos = FloatArray(2)
        // Traînée d'étoiles
        for (k in 1..16) {
            val past = st - k * 70f
            if (past < 0f) break
            sleighPos(past, w, h, ss, pos)
            paint.color = gold
            paint.alpha = (220 - k * 13).coerceIn(0, 255)
            val back = -sleighDir * 60f * ss
            c.drawCircle(pos[0] + back, pos[1] + 18f * ss + sin(k * 1.7f) * 6f * ss, (5f - k * 0.25f) * ss * 1.6f, paint)
        }
        paint.alpha = 255
        sleighPos(st, w, h, ss, pos)
        c.save()
        c.translate(pos[0], pos[1])
        c.scale(ss * sleighDir, ss)
        drawSleigh(c)
        c.restore()
    }

    /** Traîneau tourné vers la droite, origine au centre du traîneau. */
    private fun drawSleigh(c: Canvas) {
        // Harnais
        strokePaint.color = Color.rgb(90, 50, 30)
        strokePaint.strokeWidth = 3f
        c.drawLine(48f, -18f, 112f, -22f, strokePaint)
        c.drawLine(140f, -26f, 192f, -32f, strokePaint)
        drawFlyingReindeer(c, 125f, -20f, 0f)
        drawFlyingReindeer(c, 205f, -30f, 1.3f)

        // Patins dorés
        strokePaint.color = gold
        strokePaint.strokeWidth = 5f
        path.reset()
        path.moveTo(-64f, 26f)
        path.lineTo(44f, 26f)
        path.quadTo(66f, 26f, 62f, 6f)
        c.drawPath(path, strokePaint)
        c.drawLine(-38f, 10f, -38f, 26f, strokePaint)
        c.drawLine(24f, 10f, 24f, 26f, strokePaint)

        // Sac de cadeaux et paquets
        paint.color = Color.rgb(150, 95, 55)
        c.drawCircle(-18f, -36f, 20f, paint)
        paint.color = Color.rgb(40, 150, 70)
        c.drawRect(2f, -50f, 20f, -32f, paint)
        paint.color = Color.rgb(60, 110, 200)
        c.drawRect(14f, -44f, 30f, -28f, paint)
        paint.color = gold
        c.drawRect(9f, -50f, 13f, -32f, paint)

        // Lutin conducteur
        paint.color = skin
        c.drawCircle(-50f, -76f, 11f, paint)
        paint.color = Color.rgb(40, 150, 70)
        path.reset()
        path.moveTo(-62f, -80f)
        path.quadTo(-56f, -106f, -36f, -108f)
        path.quadTo(-44f, -96f, -38f, -80f)
        path.close()
        c.drawPath(path, paint)

        // Caisse du traîneau
        paint.color = red
        rect.set(-62f, -62f, -36f, 8f); c.drawRoundRect(rect, 12f, 12f, paint)
        rect.set(-60f, -30f, 50f, 10f); c.drawRoundRect(rect, 14f, 14f, paint)
        path.reset()
        path.moveTo(40f, -30f)
        path.quadTo(60f, -34f, 58f, -50f)
        path.lineTo(50f, -6f)
        path.close()
        c.drawPath(path, paint)
        paint.color = gold
        c.drawRect(-60f, -14f, 48f, -9f, paint)
    }

    private fun drawFlyingReindeer(c: Canvas, x: Float, y: Float, phase: Float) {
        val brown = Color.rgb(150, 95, 55)
        val brownDark = Color.rgb(110, 65, 35)
        c.save()
        c.translate(x, y)
        // Pattes au galop
        strokePaint.color = brownDark
        strokePaint.strokeWidth = 5f
        for ((i, bx) in floatArrayOf(-18f, -10f, 14f, 22f).withIndex()) {
            val a = sin(time * 12f + phase + i * 1.6f) * 0.7f
            c.drawLine(bx, 6f, bx + sin(a) * 20f, 6f + cos(a) * 20f, strokePaint)
        }
        // Corps, queue, tête
        paint.color = brown
        rect.set(-28f, -12f, 28f, 12f); c.drawOval(rect, paint)
        paint.color = Color.rgb(230, 200, 160)
        c.drawCircle(-29f, -6f, 5f, paint)
        paint.color = brown
        c.save(); c.rotate(-30f, 22f, -6f)
        rect.set(18f, -14f, 34f, 2f); c.drawRect(rect, paint)
        c.restore()
        c.drawCircle(36f, -22f, 10f, paint)
        rect.set(38f, -24f, 52f, -14f); c.drawOval(rect, paint)
        paint.color = Color.rgb(50, 30, 25)
        c.drawCircle(52f, -19f, 3f, paint)
        paint.color = Color.WHITE
        c.drawCircle(39f, -25f, 2.5f, paint)
        // Bois
        strokePaint.color = Color.rgb(125, 85, 50)
        strokePaint.strokeWidth = 3f
        path.reset()
        path.moveTo(32f, -30f); path.lineTo(26f, -46f)
        path.moveTo(29f, -38f); path.lineTo(20f, -42f)
        path.moveTo(38f, -31f); path.lineTo(40f, -47f)
        path.moveTo(39f, -40f); path.lineTo(47f, -44f)
        c.drawPath(path, strokePaint)
        c.restore()
    }

    companion object {
        private const val SLEIGH_MS = 9000f
        private const val YAWN_MS = 2600f
        private const val ENTER_MS = 900f
        private const val STAY_MS = 6000f
        private const val EXIT_MS = 900f
    }
}
