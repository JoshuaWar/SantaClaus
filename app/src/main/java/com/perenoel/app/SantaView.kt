package com.perenoel.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Visage du Père Noël dessiné et animé : il cligne des yeux, regarde autour de lui,
 * bouge la bouche quand il parle, lève les sourcils quand il écoute, et la neige tombe.
 */
class SantaView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var speaking = false
    var thinking = false
    var listening = false

    private var mouth = 0f
    private var mouthTarget = 0f
    private var nextMouthChange = 0L
    private var eyeOpen = 1f
    private var nextBlink = System.currentTimeMillis() + 2500
    private var blinkStart = 0L
    private var brow = 0f
    private var lookX = 0f
    private var lookY = 0f
    private var lookTargetX = 0f
    private var lookTargetY = 0f
    private var nextLook = 0L
    private var time = 0f
    private var lastFrame = 0L
    private var bounce = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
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

    /** Appelé à chaque mot prononcé : la bouche s'ouvre franchement. */
    fun pulse() {
        mouthTarget = 1f
        nextMouthChange = System.currentTimeMillis() + 90
    }

    private var level = 0f
    private var levelTime = 0L

    /** Volume réel de la voix (0..1) pour synchroniser la bouche. */
    fun setLevel(l: Float) {
        level = l
        if (l > 0.03f) levelTime = System.currentTimeMillis()
    }

    /** Petit sautillement joyeux (« Ho ho ho ! »). */
    fun laugh() {
        bounce = 1f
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
                    Random.nextFloat() * w,
                    Random.nextFloat() * h,
                    2f + Random.nextFloat() * 5f,
                    30f + Random.nextFloat() * 70f,
                    Random.nextFloat() * 2f * PI.toFloat()
                )
            )
        }
    }

    private fun update(dt: Float) {
        val now = System.currentTimeMillis()
        time += dt

        // Bouche
        if (speaking && now - levelTime < 250) {
            mouthTarget = level
        } else if (speaking) {
            if (now > nextMouthChange) {
                mouthTarget = 0.15f + Random.nextFloat() * 0.85f
                nextMouthChange = now + 70 + Random.nextLong(110)
            }
        } else {
            mouthTarget = 0f
        }
        mouth += (mouthTarget - mouth) * min(1f, dt * 18f)

        // Clignement des yeux
        if (now > nextBlink) {
            blinkStart = now
            nextBlink = now + 2500 + Random.nextLong(3500)
        }
        val b = (now - blinkStart).toFloat()
        eyeOpen = max(0.08f, if (b < 160f) abs(b - 80f) / 80f else 1f)

        // Regard
        if (thinking) {
            lookTargetX = 0.6f * sin(time * 1.5f)
            lookTargetY = -1f
        } else if (now > nextLook) {
            lookTargetX = if (Random.nextFloat() < 0.6f) 0f else Random.nextFloat() * 2f - 1f
            lookTargetY = if (Random.nextFloat() < 0.7f) 0f else Random.nextFloat() * 0.8f - 0.4f
            nextLook = now + 1500 + Random.nextLong(2500)
        }
        lookX += (lookTargetX - lookX) * min(1f, dt * 6f)
        lookY += (lookTargetY - lookY) * min(1f, dt * 6f)

        // Sourcils
        val browTarget = when {
            listening -> 1f
            thinking -> 0.7f
            speaking -> 0.3f + 0.4f * mouth
            else -> 0f
        }
        brow += (browTarget - brow) * min(1f, dt * 8f)

        bounce = max(0f, bounce - dt * 1.2f)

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
        val bob = sin(time * 2f) * 3f +
            (if (speaking) sin(time * 9f) * 2.5f * mouth else 0f) -
            abs(sin(time * 14f)) * 14f * bounce

        canvas.save()
        canvas.translate(w / 2f, h * 0.43f + bob * s)
        canvas.scale(s, s)
        drawSanta(canvas)
        canvas.restore()

        if (listening) {
            // Halo doré pendant l'écoute
            strokePaint.color = Color.argb((120 + 80 * sin(time * 6f)).toInt(), 255, 215, 90)
            strokePaint.strokeWidth = 10f * s
            canvas.drawCircle(w / 2f, h * 0.43f, 290f * s, strokePaint)
        }

        postInvalidateOnAnimation()
    }

    private fun drawSanta(c: Canvas) {
        // Manteau / épaules
        paint.color = red
        rect.set(-210f, 120f, 210f, 460f)
        c.drawRoundRect(rect, 160f, 160f, paint)
        paint.color = white
        rect.set(-30f, 150f, 30f, 460f)
        c.drawRect(rect, paint)

        // Cheveux sur les côtés
        paint.color = shade
        c.drawCircle(-98f, -45f, 42f, paint)
        c.drawCircle(98f, -45f, 42f, paint)

        // Barbe (nuage de boucles)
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

        // Joues
        paint.color = Color.argb(110, 240, 110, 110)
        c.drawCircle(-52f, 10f, 22f, paint)
        c.drawCircle(52f, 10f, 22f, paint)

        // Bouche
        val mw = 24f + 6f * mouth
        paint.color = Color.rgb(110, 20, 30)
        rect.set(-mw, 48f, mw, 58f + 42f * mouth)
        c.drawOval(rect, paint)
        if (mouth > 0.35f) {
            paint.color = Color.rgb(230, 110, 120)
            rect.set(-14f, 50f + 28f * mouth, 14f, 56f + 42f * mouth)
            c.drawOval(rect, paint)
        }

        // Nez
        paint.color = Color.rgb(236, 150, 130)
        c.drawCircle(0f, 2f, 17f, paint)
        paint.color = Color.argb(150, 255, 255, 255)
        c.drawCircle(-5f, -4f, 5f, paint)

        // Moustache (elle se soulève quand il parle)
        val m = mouth * 7f
        paint.color = shade
        c.save(); c.rotate(-14f - m, -8f, 42f); rect.set(-82f, 26f, -2f, 60f); c.drawOval(rect, paint); c.restore()
        c.save(); c.rotate(14f + m, 8f, 42f); rect.set(2f, 26f, 82f, 60f); c.drawOval(rect, paint); c.restore()
        paint.color = white
        c.save(); c.rotate(-14f - m, -8f, 40f); rect.set(-82f, 22f, -2f, 56f); c.drawOval(rect, paint); c.restore()
        c.save(); c.rotate(14f + m, 8f, 40f); rect.set(2f, 22f, 82f, 56f); c.drawOval(rect, paint); c.restore()
        c.drawCircle(0f, 30f, 14f, paint)

        // Yeux
        for (side in intArrayOf(-1, 1)) {
            val ex = side * 34f
            val ey = -38f
            paint.color = Color.WHITE
            rect.set(ex - 13f, ey - 14f * eyeOpen, ex + 13f, ey + 14f * eyeOpen)
            c.drawOval(rect, paint)
            if (eyeOpen > 0.3f) {
                val px = ex + lookX * 5f
                val py = ey + lookY * 5f
                paint.color = Color.rgb(60, 40, 30)
                rect.set(px - 8f, py - 9f * eyeOpen, px + 8f, py + 9f * eyeOpen)
                c.drawOval(rect, paint)
                paint.color = Color.WHITE
                c.drawCircle(px + 3f, py - 3f * eyeOpen, 2.5f, paint)
            } else {
                strokePaint.color = Color.rgb(120, 70, 60)
                strokePaint.strokeWidth = 3f
                c.drawLine(ex - 12f, ey, ex + 12f, ey, strokePaint)
            }

            // Sourcils
            strokePaint.color = white
            strokePaint.strokeWidth = 12f
            val by = -64f - brow * 10f
            path.reset()
            path.moveTo(ex - 19f, by + 6f)
            path.quadTo(ex, by - 8f, ex + 19f, by + 6f)
            c.drawPath(path, strokePaint)
        }

        // Bonnet
        val sway = sin(time * 1.6f) * 6f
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

        // Fourrure et pompon
        paint.color = white
        rect.set(-112f, -134f, 112f, -86f)
        c.drawRoundRect(rect, 24f, 24f, paint)
        c.drawCircle(155f + sway, -128f, 26f, paint)
    }
}
