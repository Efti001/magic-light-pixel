package com.magiclight.pixel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class ColorWheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val huePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val satPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(90, 255, 255, 255)
    }
    private val thumbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.WHITE
    }
    private val thumbOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(140, 0, 0, 0)
    }

    private var centerX = 0f
    private var centerY = 0f
    private var radius = 0f

    private var hue = 35f
    private var saturation = 0.53f
    private var selectedColor = Color.rgb(255, 196, 120)

    private var lastEmitMs = 0L

    var onColorChanged: ((color: Int, isFinal: Boolean) -> Unit)? = null

    fun setColor(color: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        selectedColor = Color.HSVToColor(floatArrayOf(hue, saturation, 1f))
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = min(
            MeasureSpec.getSize(widthMeasureSpec),
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                MeasureSpec.getSize(widthMeasureSpec)
            } else {
                MeasureSpec.getSize(heightMeasureSpec)
            }
        )
        setMeasuredDimension(size, size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        radius = (min(w, h) / 2f) - 24f
        if (radius <= 0f) return

        val hueColors = intArrayOf(
            Color.RED,
            Color.MAGENTA,
            Color.BLUE,
            Color.CYAN,
            Color.GREEN,
            Color.YELLOW,
            Color.RED
        )
        huePaint.shader = SweepGradient(centerX, centerY, hueColors, null)
        satPaint.shader = RadialGradient(
            centerX,
            centerY,
            radius,
            Color.WHITE,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (radius <= 0f) return

        canvas.drawCircle(centerX, centerY, radius, huePaint)
        canvas.drawCircle(centerX, centerY, radius, satPaint)
        canvas.drawCircle(centerX, centerY, radius, borderPaint)

        // Compute thumb coordinates from HSV (note SweepGradient goes clockwise with Red at 0° = +X, Magenta at 60°...)
        // In our hueColors array: 0°=Red(0), 60°=Magenta(300), 120°=Blue(240), 180°=Cyan(180), 240°=Green(120), 300°=Yellow(60)
        // So angleDeg = (360 - hue) % 360
        val angleRad = Math.toRadians(((360f - hue) % 360f).toDouble())
        val dist = saturation * radius
        val tx = centerX + (cos(angleRad) * dist).toFloat()
        val ty = centerY + (sin(angleRad) * dist).toFloat()

        thumbFillPaint.color = selectedColor
        canvas.drawCircle(tx, ty, 22f, thumbFillPaint)
        canvas.drawCircle(tx, ty, 22f, thumbStrokePaint)
        canvas.drawCircle(tx, ty, 25f, thumbOuterPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromTouch(event.x, event.y, isFinal = false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateFromTouch(event.x, event.y, isFinal = false)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                updateFromTouch(event.x, event.y, isFinal = true)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromTouch(x: Float, y: Float, isFinal: Boolean) {
        if (radius <= 0f) return
        val dx = x - centerX
        val dy = y - centerY
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        saturation = (dist / radius).coerceIn(0f, 1f)

        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (angleDeg < 0f) angleDeg += 360f
        hue = (360f - angleDeg) % 360f

        selectedColor = Color.HSVToColor(floatArrayOf(hue, saturation, 1f))
        invalidate()

        val now = System.currentTimeMillis()
        if (isFinal || now - lastEmitMs >= 160L) {
            lastEmitMs = now
            onColorChanged?.invoke(selectedColor, isFinal)
        }
    }
}
