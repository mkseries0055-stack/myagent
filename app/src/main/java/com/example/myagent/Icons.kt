package com.example.myagent

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.PathParser

object Ic {
    const val MENU = "M4,9H20M4,15H14"
    const val FOLDER =
        "M3,7a2,2 0 0 1 2,-2h4l2,2h8a2,2 0 0 1 2,2v9a2,2 0 0 1 -2,2h-14a2,2 0 0 1 -2,-2z"
    const val FOLDER_PLUS =
        "M3,7a2,2 0 0 1 2,-2h4l2,2h8a2,2 0 0 1 2,2v9a2,2 0 0 1 -2,2h-14a2,2 0 0 1 -2,-2zM12,11v6M9,14h6"
    const val CHAT =
        "M5,5h14a2,2 0 0 1 2,2v8a2,2 0 0 1 -2,2h-8l-4,4v-4H5a2,2 0 0 1 -2,-2V7a2,2 0 0 1 2,-2z"
    const val SEND = "M12,19V6M6.5,11.5L12,6l5.5,5.5"
    const val DOWN = "M6,9l6,6l6,-6"
    const val PLUS = "M12,5v14M5,12h14"
}

class PathIcon(pathData: String, color: Int, private val strokeW: Float = 1.9f) : Drawable() {
    private val path: Path = try {
        PathParser.createPathFromPathData(pathData)
    } catch (_: Throwable) {
        Path()
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = strokeW
    }

    init {
        paint.color = color
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val sc = minOf(b.width(), b.height()) / 24f
        if (sc <= 0f) return
        canvas.save()
        canvas.translate(
            b.left + (b.width() - 24f * sc) / 2f,
            b.top + (b.height() - 24f * sc) / 2f
        )
        canvas.scale(sc, sc)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    fun setColor(c: Int) {
        paint.color = c
        invalidateSelf()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(cf: ColorFilter?) {
        paint.colorFilter = cf
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

fun lineIcon(ctx: Context, path: String, color: Int, sizeDp: Int): ImageView {
    val px = (sizeDp * ctx.resources.displayMetrics.density).toInt()
    return ImageView(ctx).apply {
        setImageDrawable(PathIcon(path, color))
        layoutParams = LinearLayout.LayoutParams(px, px)
    }
}
