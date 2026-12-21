package io.github.likith007.opendevicemask.ui.theme

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.google.android.material.R as MaterialR
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import io.github.likith007.opendevicemask.R
import io.github.likith007.opendevicemask.model.AppConfig
import io.github.likith007.opendevicemask.model.ThemeMode
import kotlin.random.Random

enum class StatusTone { OK, WARN, ERR, IDLE }

data class ThemePreview(
    val bg: Int,
    val surface: Int,
    val gradStart: Int,
    val gradEnd: Int,
    val text: Int
)

class ConsistencyGaugeView(context: Context) : View(context) {

    private var targetPercent: Int = 100
    private var animatedPercent: Float = 100f
    private var trackColor: Int = 0x33FFFFFF
    private var arcColor: Int = 0xFF16C47F.toInt()
    private var textColor: Int = 0xFFEEF2F6.toInt()
    private var subColor: Int = 0xFF8D97A8.toInt()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val arcRect = RectF()
    private var animator: ValueAnimator? = null

    fun setGauge(percent: Int, accentColor: Int, fgText: Int, mutedText: Int, track: Int, animate: Boolean = true) {
        val clamped = percent.coerceIn(0, 100)
        arcColor = accentColor
        textColor = fgText
        subColor = mutedText
        trackColor = track
        targetPercent = clamped
        animator?.cancel()
        if (animate) {
            animator = ValueAnimator.ofFloat(0f, clamped.toFloat()).apply {
                duration = 520L
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener {
                    animatedPercent = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animatedPercent = clamped.toFloat()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val stroke = size * 0.11f
        val pad = stroke / 2f + 2f
        arcRect.set(pad, pad, size - pad, size - pad)

        trackPaint.strokeWidth = stroke
        trackPaint.color = trackColor
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        arcPaint.strokeWidth = stroke
        arcPaint.color = arcColor
        val sweep = (animatedPercent / 100f) * 360f
        canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)

        textPaint.color = textColor
        textPaint.textSize = size * 0.27f
        val cx = size / 2f
        val cy = size / 2f
        canvas.drawText("${animatedPercent.toInt()}%", cx, cy + textPaint.textSize * 0.18f, textPaint)

        subPaint.color = subColor
        subPaint.textSize = size * 0.145f
        canvas.drawText("MATCH", cx, cy + textPaint.textSize * 0.18f + subPaint.textSize * 1.15f, subPaint)
    }
}

object ThemeHelper {

    fun applyTheme(activity: Activity, config: AppConfig) {
        val isLight = config.themeMode == ThemeMode.DAYLIGHT
        val targetNight = if (isLight) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        if (AppCompatDelegate.getDefaultNightMode() != targetNight) {
            AppCompatDelegate.setDefaultNightMode(targetNight)
        }

        val styleRes = when (config.themeMode) {
            ThemeMode.OBSIDIAN -> R.style.Theme_OpenDeviceMask_Obsidian
            ThemeMode.IMPERIAL_GOLD -> R.style.Theme_OpenDeviceMask_ImperialGold
            ThemeMode.SAPPHIRE -> R.style.Theme_OpenDeviceMask_Sapphire
            ThemeMode.EMERALD -> R.style.Theme_OpenDeviceMask_Emerald
            ThemeMode.AMETHYST -> R.style.Theme_OpenDeviceMask_Amethyst
            ThemeMode.AURORA -> R.style.Theme_OpenDeviceMask_Aurora
            ThemeMode.CRIMSON -> R.style.Theme_OpenDeviceMask_Crimson
            ThemeMode.ARCTIC -> R.style.Theme_OpenDeviceMask_Arctic
            ThemeMode.EMBER -> R.style.Theme_OpenDeviceMask_Ember
            ThemeMode.DAYLIGHT -> R.style.Theme_OpenDeviceMask_Daylight
        }
        activity.setTheme(styleRes)
        if (config.useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DynamicColors.applyToActivityIfAvailable(activity)
        }
        if (!isLight && config.pureOledBlack) {
            activity.window.decorView.setBackgroundColor(Color.BLACK)
        }
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = isLight
        controller.isAppearanceLightNavigationBars = isLight
    }

    fun isLight(config: AppConfig): Boolean = config.themeMode == ThemeMode.DAYLIGHT

    fun previewFor(mode: ThemeMode): ThemePreview = when (mode) {
        ThemeMode.OBSIDIAN -> ThemePreview(0xFF090B0F.toInt(), 0xFF12161D.toInt(), 0xFF10B981.toInt(), 0xFF2EE5B8.toInt(), 0xFFEEF2F6.toInt())
        ThemeMode.IMPERIAL_GOLD -> ThemePreview(0xFF0A0908.toInt(), 0xFF181510.toInt(), 0xFFF5D061.toInt(), 0xFFD97706.toInt(), 0xFFFEF3C7.toInt())
        ThemeMode.SAPPHIRE -> ThemePreview(0xFF060916.toInt(), 0xFF0F1733.toInt(), 0xFF2563EB.toInt(), 0xFF38BDF8.toInt(), 0xFFDBEAFE.toInt())
        ThemeMode.EMERALD -> ThemePreview(0xFF06110D.toInt(), 0xFF0E231B.toInt(), 0xFF10B981.toInt(), 0xFFFBBF24.toInt(), 0xFFD1FAE5.toInt())
        ThemeMode.AMETHYST -> ThemePreview(0xFF0B0712.toInt(), 0xFF181029.toInt(), 0xFFA855F7.toInt(), 0xFFF472B6.toInt(), 0xFFF3E8FF.toInt())
        ThemeMode.AURORA -> ThemePreview(0xFF070B14.toInt(), 0xFF10182B.toInt(), 0xFF1CE5C3.toInt(), 0xFF8B5CF6.toInt(), 0xFFEEF2F6.toInt())
        ThemeMode.CRIMSON -> ThemePreview(0xFF0C080B.toInt(), 0xFF1C1219.toInt(), 0xFFF43F5E.toInt(), 0xFFD946EF.toInt(), 0xFFFFE4E6.toInt())
        ThemeMode.ARCTIC -> ThemePreview(0xFF080E14.toInt(), 0xFF121E2A.toInt(), 0xFF22D3EE.toInt(), 0xFF3B82F6.toInt(), 0xFFCFFAFE.toInt())
        ThemeMode.EMBER -> ThemePreview(0xFF100C0A.toInt(), 0xFF1E1612.toInt(), 0xFFF59E0B.toInt(), 0xFFF43F5E.toInt(), 0xFFFFF7ED.toInt())
        ThemeMode.DAYLIGHT -> ThemePreview(0xFFF4F7FB.toInt(), 0xFFFFFFFF.toInt(), 0xFF059669.toInt(), 0xFF2563EB.toInt(), 0xFF0F172A.toInt())
    }

    fun gradientBg(
        colors: IntArray,
        radiusPx: Float,
        strokeColor: Int = Color.TRANSPARENT,
        strokePx: Int = 0,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR
    ): GradientDrawable = GradientDrawable(orientation, colors).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

    fun heroGradientBg(context: Context, config: AppConfig, tone: StatusTone): GradientDrawable {
        val light = isLight(config)
        val p = previewFor(config.themeMode)
        val (fg, statusBg) = statusColors(context, tone, light)
        val base = if (!light && config.pureOledBlack) 0xFF090A0D.toInt() else statusBg
        val tintStart = blendColor(base, p.gradStart, if (light) 0.16f else 0.24f)
        val tintEnd = blendColor(base, p.gradEnd, if (light) 0.12f else 0.18f)
        val stroke = Color.argb(155, Color.red(fg), Color.green(fg), Color.blue(fg))
        return gradientBg(
            colors = intArrayOf(tintStart, base, tintEnd),
            radiusPx = dp(context, 22).toFloat(),
            strokeColor = stroke,
            strokePx = dp(context, 1)
        )
    }

    fun royalCtaBg(context: Context, mode: ThemeMode): GradientDrawable {
        val p = previewFor(mode)
        return gradientBg(
            colors = intArrayOf(p.gradStart, p.gradEnd),
            radiusPx = dp(context, 999).toFloat()
        )
    }

    fun blendColor(base: Int, overlay: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(base) * inv + Color.red(overlay) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * inv + Color.green(overlay) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * inv + Color.blue(overlay) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringPress(view: View) {
        val springX = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
        }
        val springY = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    springX.animateToFinalPosition(0.975f)
                    springY.animateToFinalPosition(0.975f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    springX.animateToFinalPosition(1f)
                    springY.animateToFinalPosition(1f)
                }
            }
            false
        }
    }

    fun pulseDot(view: View) {
        val sx = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.88f, 1.22f, 0.88f)
        val sy = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.88f, 1.22f, 0.88f)
        val alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.65f, 1f, 0.65f)
        ObjectAnimator.ofPropertyValuesHolder(view, sx, sy, alpha).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    fun playSheenFlash(view: View) {
        view.animate().alpha(0.84f).setDuration(90L).withEndAction {
            view.animate().alpha(1f).setDuration(220L).start()
        }.start()
    }

    fun scrambleText(textView: TextView, finalText: String) {
        if (finalText.length < 4) {
            textView.text = finalText
            return
        }
        val pool = "0123456789ABCDEF"
        val frames = 6
        var step = 0
        val runnable = object : Runnable {
            override fun run() {
                if (step >= frames) {
                    textView.text = finalText
                    return
                }
                val revealCount = (finalText.length * step) / frames
                val sb = StringBuilder(finalText.length)
                for (i in finalText.indices) {
                    val c = finalText[i]
                    if (i < revealCount || !c.isLetterOrDigit()) {
                        sb.append(c)
                    } else {
                        sb.append(pool[Random.nextInt(pool.length)])
                    }
                }
                textView.text = sb.toString()
                step++
                textView.postDelayed(this, 36L)
            }
        }
        textView.post(runnable)
    }

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    /**
     * Shared screen title (23sp bold) used by every fragment header, so all
     * screens render titles with identical size, weight and color.
     */
    fun screenTitle(context: Context, text: String): TextView =
        TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTextColor(onSurface(context))
            setTypeface(typeface, Typeface.BOLD)
        }

    /** Shared screen subtitle (12sp muted) for fragment headers. */
    fun screenSubtitle(context: Context, text: String): TextView =
        TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(muted(context))
        }

    fun color(context: Context, @AttrRes attr: Int, fallback: Int = Color.GRAY): Int =
        MaterialColors.getColor(context, attr, fallback)

    fun primary(c: Context): Int = color(c, androidx.appcompat.R.attr.colorPrimary, 0xFF2EE5B8.toInt())
    fun onPrimary(c: Context): Int = color(c, MaterialR.attr.colorOnPrimary, Color.BLACK)
    fun primaryContainer(c: Context): Int = color(c, MaterialR.attr.colorPrimaryContainer, 0xFF0E3B31.toInt())
    fun onPrimaryContainer(c: Context): Int = color(c, MaterialR.attr.colorOnPrimaryContainer, Color.WHITE)
    fun secondary(c: Context): Int = color(c, MaterialR.attr.colorSecondary, 0xFF7C93FF.toInt())
    fun secondaryContainer(c: Context): Int = color(c, MaterialR.attr.colorSecondaryContainer, 0xFF1E2852.toInt())
    fun onSecondaryContainer(c: Context): Int = color(c, MaterialR.attr.colorOnSecondaryContainer, Color.WHITE)
    fun surface(c: Context): Int = color(c, MaterialR.attr.colorSurfaceContainer, 0xFF12161D.toInt())
    fun surfaceHigh(c: Context): Int = color(c, MaterialR.attr.colorSurfaceContainerHigh, 0xFF181D26.toInt())
    fun outline(c: Context): Int = color(c, MaterialR.attr.colorOutlineVariant, 0xFF262D3A.toInt())
    fun onSurface(c: Context): Int = color(c, MaterialR.attr.colorOnSurface, 0xFFEEF2F6.toInt())
    fun muted(c: Context): Int = color(c, MaterialR.attr.colorOnSurfaceVariant, 0xFF8D97A8.toInt())

    fun statusColors(context: Context, tone: StatusTone, light: Boolean): Pair<Int, Int> {
        val (fgRes, bgRes) = if (light) {
            when (tone) {
                StatusTone.OK -> R.color.status_ok_fg_light to R.color.status_ok_bg_light
                StatusTone.WARN -> R.color.status_warn_fg_light to R.color.status_warn_bg_light
                StatusTone.ERR -> R.color.status_err_fg_light to R.color.status_err_bg_light
                StatusTone.IDLE -> R.color.status_idle_fg_light to R.color.status_idle_bg_light
            }
        } else {
            when (tone) {
                StatusTone.OK -> R.color.status_ok_fg to R.color.status_ok_bg
                StatusTone.WARN -> R.color.status_warn_fg to R.color.status_warn_bg
                StatusTone.ERR -> R.color.status_err_fg to R.color.status_err_bg
                StatusTone.IDLE -> R.color.status_idle_fg to R.color.status_idle_bg
            }
        }
        return ContextCompat.getColor(context, fgRes) to ContextCompat.getColor(context, bgRes)
    }

    fun roundedBg(fillColor: Int, radiusPx: Float, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun card(
        context: Context,
        elevated: Boolean = false,
        cornerDp: Int = 22,
        strokeOverride: Int? = null,
        bgOverride: Int? = null
    ): MaterialCardView = MaterialCardView(context).apply {
        radius = dp(context, cornerDp).toFloat()
        cardElevation = 0f
        strokeWidth = dp(context, 1)
        strokeColor = strokeOverride ?: outline(context)
        setCardBackgroundColor(bgOverride ?: if (elevated) surfaceHigh(context) else surface(context))
    }

    fun cardParams(context: Context, bottomDp: Int = 12): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(context, bottomDp)
        }

    fun column(context: Context, paddingDp: Int = 16): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(context, paddingDp)
        setPadding(p, p, p, p)
    }

    fun row(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun sectionLabel(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text.uppercase()
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextColor(muted(context))
        letterSpacing = 0.08f
        setTypeface(typeface, Typeface.BOLD)
    }

    fun monoText(context: Context, text: String, sizeSp: Float = 13f, textColor: Int = onSurface(context)): TextView =
        TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(textColor)
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            letterSpacing = 0.02f
            ellipsize = TextUtils.TruncateAt.MIDDLE
        }

    fun pill(context: Context, text: String, tone: StatusTone, light: Boolean): TextView {
        val (fg, bg) = statusColors(context, tone, light)
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(fg)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.04f
            setPadding(dp(context, 9), dp(context, 3), dp(context, 9), dp(context, 3))
            background = roundedBg(
                bg,
                dp(context, 999).toFloat(),
                Color.argb(65, Color.red(fg), Color.green(fg), Color.blue(fg)),
                dp(context, 1)
            )
            maxLines = 1
        }
    }

    fun iconButton(
        context: Context,
        @DrawableRes iconRes: Int,
        contentDesc: String,
        tint: Int = onSurface(context),
        bgColor: Int = surfaceHigh(context),
        sizeDp: Int = 38,
        onClick: () -> Unit
    ): ImageView = ImageView(context).apply {
        val size = dp(context, sizeDp)
        layoutParams = LinearLayout.LayoutParams(size, size)
        val pad = dp(context, 9)
        setPadding(pad, pad, pad, pad)
        setImageResource(iconRes)
        imageTintList = ColorStateList.valueOf(tint)
        background = roundedBg(bgColor, dp(context, 999).toFloat(), outline(context), dp(context, 1))
        contentDescription = contentDesc
        isClickable = true
        isFocusable = true
        attachSpringPress(this)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }
    }

    fun primaryButton(context: Context, text: String, @DrawableRes iconRes: Int? = null, onClick: () -> Unit): MaterialButton =
        MaterialButton(context).apply {
            this.text = text
            isAllCaps = false
            cornerRadius = dp(context, 999)
            insetTop = 0
            insetBottom = 0
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(onPrimary(context))
            backgroundTintList = ColorStateList.valueOf(primary(context))
            strokeWidth = 0
            minHeight = dp(context, 44)
            if (iconRes != null) {
                setIconResource(iconRes)
                iconTint = ColorStateList.valueOf(onPrimary(context))
                iconSize = dp(context, 18)
                iconPadding = dp(context, 6)
            }
            attachSpringPress(this)
            setOnClickListener {
                it.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    fun tonalButton(context: Context, text: String, @DrawableRes iconRes: Int? = null, onClick: () -> Unit): MaterialButton =
        MaterialButton(context).apply {
            this.text = text
            isAllCaps = false
            cornerRadius = dp(context, 999)
            insetTop = 0
            insetBottom = 0
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(onSecondaryContainer(context))
            backgroundTintList = ColorStateList.valueOf(secondaryContainer(context))
            strokeWidth = dp(context, 1)
            strokeColor = ColorStateList.valueOf(outline(context))
            minHeight = dp(context, 44)
            if (iconRes != null) {
                setIconResource(iconRes)
                iconTint = ColorStateList.valueOf(onSecondaryContainer(context))
                iconSize = dp(context, 18)
                iconPadding = dp(context, 6)
            }
            attachSpringPress(this)
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    fun outlinedButton(context: Context, text: String, @DrawableRes iconRes: Int? = null, onClick: () -> Unit): MaterialButton =
        MaterialButton(context).apply {
            this.text = text
            isAllCaps = false
            cornerRadius = dp(context, 999)
            insetTop = 0
            insetBottom = 0
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(onSurface(context))
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            strokeWidth = dp(context, 1)
            strokeColor = ColorStateList.valueOf(outline(context))
            minHeight = dp(context, 44)
            if (iconRes != null) {
                setIconResource(iconRes)
                iconTint = ColorStateList.valueOf(onSurface(context))
                iconSize = dp(context, 18)
                iconPadding = dp(context, 6)
            }
            attachSpringPress(this)
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    fun copyToClipboard(context: Context, label: String, value: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    fun haptic(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
