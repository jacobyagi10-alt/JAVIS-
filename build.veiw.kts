package com.javis.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class JavisOrbSplashView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class OrbitDot(
        val orbitRadiusFactor: Float,
        val baseAngleRad: Float,
        val angularSpeed: Float,
        val dotRadiusDp: Float,
        val color: Int,
        val phase: Float
    )

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.28f
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A5B4FC")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        letterSpacing = 0.14f
    }

    private val ringRect = RectF()
    private val orbitDots = listOf(
        OrbitDot(1.34f, 0.2f, 1.35f, 4.2f, Color.parseColor("#7DD3FC"), 0.0f),
        OrbitDot(1.42f, 1.8f, -0.95f, 3.3f, Color.parseColor("#A855F7"), 1.2f),
        OrbitDot(1.28f, 3.4f, 1.65f, 2.8f, Color.parseColor("#EC4899"), 2.4f),
        OrbitDot(1.50f, 4.7f, -0.70f, 3.6f, Color.parseColor("#38BDF8"), 3.5f),
        OrbitDot(1.38f, 5.6f, 1.15f, 2.5f, Color.parseColor("#F472B6"), 4.8f)
    )

    private var elapsedSec = 0f
    private var animator: ValueAnimator? = null

    init {
        val density = resources.displayMetrics.density
        outerRingPaint.strokeWidth = 3.2f * density
        innerRingPaint.strokeWidth = 2.2f * density
        titlePaint.textSize = 34f * resources.displayMetrics.scaledDensity
        subtitlePaint.textSize = 13f * resources.displayMetrics.scaledDensity
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimationLoop()
    }

    override fun onDetachedFromWindow() {
        stopAnimationLoop()
        super.onDetachedFromWindow()
    }

    fun startAnimationLoop() {
        if (animator?.isRunning == true) return
        val startMs = System.nanoTime()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Long.MAX_VALUE
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                elapsedSec = (System.nanoTime() - startMs) / 1_000_000_000f
                invalidate()
            }
            start()
        }
    }

    fun stopAnimationLoop() {
        animator?.cancel()
        animator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w * 0.5f
        val cy = h * 0.44f
        val density = resources.displayMetrics.density

        // Matching JAVIS dark radial backdrop
        bgPaint.shader = RadialGradient(
            cx,
            cy - h * 0.14f,
            maxOf(w, h) * 0.72f,
            intArrayOf(
                Color.parseColor("#252263"),
                Color.parseColor("#0D0A24"),
                Color.parseColor("#05050D")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Pulsing glow scale in/out
        val pulse = 0.5f + 0.5f * sin(elapsedSec * 2.4f).toFloat()
        val orbScale = 0.95f + 0.085f * pulse
        val baseRadius = minOf(w, h) * 0.20f
        val orbRadius = baseRadius * orbScale

        // Ambient outer glow
        val glowRadius = orbRadius * (1.75f + 0.22f * pulse)
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            glowRadius,
            intArrayOf(
                Color.argb(125, 168, 85, 247),
                Color.argb(65, 56, 189, 248),
                Color.argb(0, 5, 5, 13)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, glowRadius, glowPaint)

        // Rotating violet-pink-cyan outer gradient ring
        val outerR = orbRadius * 1.24f
        ringRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        val outerSweep = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.parseColor("#7DD3FC"),
                Color.parseColor("#A855F7"),
                Color.parseColor("#EC4899"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#7DD3FC")
            ),
            null
        )
        canvas.save()
        canvas.rotate(elapsedSec * 52f, cx, cy)
        outerRingPaint.shader = outerSweep
        canvas.drawArc(ringRect, 12f, 315f, false, outerRingPaint)
        canvas.restore()

        // Counter-rotating inner accent arc
        val innerR = orbRadius * 1.11f
        ringRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        val innerSweep = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.parseColor("#EC4899"),
                Color.parseColor("#7DD3FC"),
                Color.parseColor("#A855F7"),
                Color.parseColor("#EC4899")
            ),
            null
        )
        canvas.save()
        canvas.rotate(-elapsedSec * 84f, cx, cy)
        innerRingPaint.shader = innerSweep
        canvas.drawArc(ringRect, 0f, 210f, false, innerRingPaint)
        canvas.restore()

        // Orbiting particles / dots
        for (dot in orbitDots) {
            val r = orbRadius * dot.orbitRadiusFactor
            val angle = dot.baseAngleRad + elapsedSec * dot.angularSpeed
            val dx = cx + cos(angle) * r
            val dy = cy + sin(angle) * r
            val dotPulse = 0.72f + 0.28f * sin(elapsedSec * 4.2f + dot.phase).toFloat()
            dotPaint.color = dot.color
            dotPaint.alpha = (255f * dotPulse).toInt().coerceIn(60, 255)
            canvas.drawCircle(dx, dy, dot.dotRadiusDp * density * dotPulse, dotPaint)
        }

        // Big center orb
        orbPaint.shader = RadialGradient(
            cx - orbRadius * 0.34f,
            cy - orbRadius * 0.34f,
            orbRadius * 1.35f,
            intArrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#BAE6FD"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#A855F7"),
                Color.parseColor("#EC4899"),
                Color.parseColor("#1E1B4B")
            ),
            floatArrayOf(0f, 0.16f, 0.34f, 0.62f, 0.84f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, orbRadius, orbPaint)

        // JAVIS text under orb fading in over first ~0.9s
        val textAlpha = ((elapsedSec / 0.9f).coerceIn(0f, 1f) * 255f).toInt()
        val textOffsetY = (1f - (elapsedSec / 0.9f).coerceIn(0f, 1f)) * 12f * density
        val labelY = cy + orbRadius * 1.56f + 44f * density + textOffsetY

        titlePaint.alpha = textAlpha
        canvas.drawText("JAVIS", cx, labelY, titlePaint)

        subtitlePaint.alpha = (textAlpha * 0.85f).toInt()
        canvas.drawText("ONLINE", cx, labelY + 26f * density, subtitlePaint)
    }
}
