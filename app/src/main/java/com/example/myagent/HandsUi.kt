package com.example.myagent

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as WLP
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// ফোন চালানোর সময় অনুমতির পর্দা আর "থামুন" বাটন
object HandsUi {
    @Volatile
    var cancelled = false

    private val main = Handler(Looper.getMainLooper())
    private var confirmView: View? = null
    private var stopView: View? = null
    private val cyan = Color.parseColor("#22D3EE")

    private fun wm(ctx: Context) = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    // 0 = না, 1 = শুধু এইবার, 2 = এই কাজের সব ধাপ
    fun confirm(ctx: Context, text: String, canAll: Boolean): Int {
        val app = ctx.applicationContext
        val latch = CountDownLatch(1)
        val res = intArrayOf(0)
        main.post {
            try {
                showConfirm(app, text, canAll) { r ->
                    res[0] = r
                    latch.countDown()
                }
            } catch (_: Throwable) {
                latch.countDown()
            }
        }
        val answered = latch.await(90, TimeUnit.SECONDS)
        main.post { hideConfirm(app) }
        return if (answered) res[0] else 0
    }

    private fun showConfirm(app: Context, text: String, canAll: Boolean, onResult: (Int) -> Unit) {
        hideConfirm(app)
        val card = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2101826"))
                cornerRadius = dp(app, 20).toFloat()
                setStroke(dp(app, 1), Color.parseColor("#6622D3EE"))
            }
            setPadding(dp(app, 16), dp(app, 14), dp(app, 16), dp(app, 14))
        }
        card.addView(TextView(app).apply {
            this.text = "◉  AI ফোনে এটা করতে চায়"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(cyan)
        })
        card.addView(TextView(app).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(app, 8), 0, dp(app, 12))
        })

        val row = LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL }

        fun button(label: String, filled: Boolean, color: Int, code: Int, first: Boolean) {
            val b = TextView(app).apply {
                this.text = label
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (filled) Color.parseColor("#0B1220") else color)
                background = GradientDrawable().apply {
                    cornerRadius = dp(app, 14).toFloat()
                    if (filled) {
                        setColor(color)
                    } else {
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(app, 1), color)
                    }
                }
                setPadding(dp(app, 6), dp(app, 11), dp(app, 6), dp(app, 11))
                setOnClickListener { onResult(code) }
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (!first) lp.leftMargin = dp(app, 8)
            row.addView(b, lp)
        }

        button("না", false, Color.parseColor("#F87171"), 0, true)
        button("শুধু এইবার", false, cyan, 1, false)
        if (canAll) button("সব ধাপ", true, cyan, 2, false)
        card.addView(row)

        val lp = WLP(
            (app.resources.displayMetrics.widthPixels * 0.92f).toInt(),
            WLP.WRAP_CONTENT,
            WLP.TYPE_APPLICATION_OVERLAY,
            WLP.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(app, 96)
        wm(app).addView(card, lp)
        confirmView = card
    }

    private fun hideConfirm(app: Context) {
        val v = confirmView ?: return
        try { wm(app).removeView(v) } catch (_: Throwable) {}
        confirmView = null
    }

    fun showStop(ctx: Context) {
        val app = ctx.applicationContext
        main.post {
            try {
                if (stopView == null) {
                    val tv = TextView(app).apply {
                        text = "⏹  থামুন"
                        textSize = 14f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#DC2626"))
                            cornerRadius = dp(app, 22).toFloat()
                        }
                        setPadding(dp(app, 20), dp(app, 10), dp(app, 20), dp(app, 10))
                        setOnClickListener {
                            cancelled = true
                            text = "থামানো হচ্ছে…"
                        }
                    }
                    val lp = WLP(
                        WLP.WRAP_CONTENT, WLP.WRAP_CONTENT,
                        WLP.TYPE_APPLICATION_OVERLAY,
                        WLP.FLAG_NOT_FOCUSABLE,
                        PixelFormat.TRANSLUCENT
                    )
                    lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    lp.y = dp(app, 56)
                    wm(app).addView(tv, lp)
                    stopView = tv
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun hideStop(ctx: Context) {
        val app = ctx.applicationContext
        main.post {
            val v = stopView
            if (v != null) {
                try { wm(app).removeView(v) } catch (_: Throwable) {}
            }
            stopView = null
        }
    }
}
