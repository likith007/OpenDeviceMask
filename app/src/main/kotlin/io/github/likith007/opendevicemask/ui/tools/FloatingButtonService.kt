package io.github.likith007.opendevicemask.ui.tools

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.ui.MainActivity
import kotlin.math.abs

class FloatingButtonService : Service() {

    private var windowManager: WindowManager? = null
    private var pillView: View? = null
    private var labelView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastTapAt = 0L
    private var pendingSingleTap: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WindowManager::class.java)
        showPill()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (pillView == null) {
            showPill()
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPill() {
        val wm = windowManager ?: return
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            elevation = dp(6).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#E612161D"))
                setStroke(dp(1), Color.parseColor("#2EE5B8"))
            }
        }

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2EE5B8"))
            }
        }
        container.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
            marginEnd = dp(6)
        })

        val label = TextView(this).apply {
            text = "DM"
            setTextColor(Color.parseColor("#EEF2F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        labelView = label
        container.addView(label)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(220)
        }
        params = lp

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragged = false
        var longPressed = false

        val longPressRunnable = Runnable {
            if (!dragged) {
                longPressed = true
                val cfg = ConfigStore.load(this)
                ConfigStore.save(this, cfg.copy(floatingEnabled = false))
                Toast.makeText(this, "Floating shortcut closed", Toast.LENGTH_SHORT).show()
                stopSelf()
            }
        }

        container.setOnTouchListener { v, event ->
            val currentParams = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = currentParams.x
                    startY = currentParams.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragged = false
                    longPressed = false
                    handler.postDelayed(longPressRunnable, 700L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragged = true
                        handler.removeCallbacks(longPressRunnable)
                        currentParams.x = (startX + dx).coerceAtLeast(0)
                        currentParams.y = (startY + dy).coerceAtLeast(dp(40))
                        try {
                            wm.updateViewLayout(v, currentParams)
                        } catch (_: Throwable) {
                            // View detached
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    if (dragged) {
                        snapToEdge(v, currentParams)
                    } else if (!longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        handleTap()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, lp)
            pillView = container
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    private fun handleTap() {
        val now = System.currentTimeMillis()
        if (now - lastTapAt < 300L) {
            pendingSingleTap?.let { handler.removeCallbacks(it) }
            pendingSingleTap = null
            lastTapAt = 0L
            quickRandomize()
        } else {
            lastTapAt = now
            val runnable = Runnable {
                pendingSingleTap = null
                openApp()
            }
            pendingSingleTap = runnable
            handler.postDelayed(runnable, 300L)
        }
    }

    private fun quickRandomize() {
        val cfg = ConfigStore.load(this)
        val randomized = Randomizer.randomizeAllUnpinned(cfg.globalProfile)
        val res = ConfigStore.save(this, cfg.copy(globalProfile = randomized))
        labelView?.text = "NEW"
        handler.postDelayed({ labelView?.text = "DM" }, 900L)
        Toast.makeText(
            this,
            if (res.localOk) "Randomized IDs (restart target app)" else res.message,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun snapToEdge(view: View, lp: WindowManager.LayoutParams) {
        val wm = windowManager ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        val margin = dp(8)
        val targetX = if (lp.x + view.width / 2 < screenWidth / 2) {
            margin
        } else {
            (screenWidth - view.width - margin).coerceAtLeast(margin)
        }
        ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 160L
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                try {
                    wm.updateViewLayout(view, lp)
                } catch (_: Throwable) {
                    // Ignore
                }
            }
            start()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pillView?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Throwable) {
                // Ignore
            }
        }
        pillView = null
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(Intent(context, FloatingButtonService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingButtonService::class.java))
        }
    }
}
