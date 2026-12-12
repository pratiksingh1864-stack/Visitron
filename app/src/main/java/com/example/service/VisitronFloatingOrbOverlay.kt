package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import androidx.core.graphics.toColorInt
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.model.AssistantState
import com.example.model.UiSfxType
import com.example.voice.SoftGlassSoundEngine
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val ORB_TAG = "VisitronFloatingOrb"

/**
 * Native WindowManager overlay displaying a draggable glowing Visitron orb and frosted glass
 * caption pill directly over the Android Home screen and third-party apps (YouTube, Instagram, etc.).
 * Requires SYSTEM_ALERT_WINDOW permission.
 */
class VisitronFloatingOrbOverlay(
    private val context: Context,
    private val onToggleMic: () -> Unit,
    private val onCloseOrb: () -> Unit,
    private val onExpandApp: () -> Unit
) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootLayout: LinearLayout? = null
    private var orbView: GlowingOrbCanvasView? = null
    private var hudContainer: LinearLayout? = null
    private var stateBadgeView: TextView? = null
    private var captionView: TextView? = null
    private var micButton: ImageButton? = null
    private var closeButton: ImageButton? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var currentState: AssistantState = AssistantState.IDLE
    private var isLoopActive: Boolean = false
    private var lastTranscript: String = ""
    private var lastReply: String = ""

    fun isShowing(): Boolean = rootLayout != null

    fun show() {
        mainHandler.post {
            if (rootLayout != null) {
                updateHudInternal()
                return@post
            }
            if (!Settings.canDrawOverlays(appContext)) {
                Log.w(ORB_TAG, "Cannot draw overlay without SYSTEM_ALERT_WINDOW permission")
                return@post
            }
            try {
                buildAndAttachView()
                updateHudInternal()
            } catch (e: Exception) {
                Log.e(ORB_TAG, "Failed attaching floating Visitron orb", e)
                rootLayout = null
            }
        }
    }

    fun hide() {
        mainHandler.post {
            orbView?.stopAnimation()
            rootLayout?.let { view ->
                try {
                    windowManager.removeViewImmediate(view)
                } catch (_: Exception) {
                    try {
                        windowManager.removeView(view)
                    } catch (_: Exception) {
                    }
                }
            }
            rootLayout = null
            orbView = null
            hudContainer = null
            stateBadgeView = null
            captionView = null
            micButton = null
            closeButton = null
            layoutParams = null
        }
    }

    fun updateState(
        state: AssistantState,
        audioLevel: Float,
        transcript: String,
        reply: String,
        loopActive: Boolean
    ) {
        mainHandler.post {
            currentState = state
            isLoopActive = loopActive
            lastTranscript = transcript
            lastReply = reply
            orbView?.setVoiceState(state, audioLevel)
            if (rootLayout != null) {
                updateHudInternal()
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * appContext.resources.displayMetrics.density).toInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildAndAttachView() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(110)
        }
        layoutParams = params

        val container = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val orb = GlowingOrbCanvasView(appContext).apply {
            contentDescription = appContext.getString(R.string.floating_orb_content_description)
            val orbSize = dp(68)
            layoutParams = LinearLayout.LayoutParams(orbSize, orbSize)
        }

        val pill = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(6), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor("#DC091229".toColorInt())
                setStroke(dp(1), "#993CE8FF".toColorInt())
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
            layoutParams = lp
            elevation = dp(10).toFloat()
        }

        val textCol = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(178), LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                SoftGlassSoundEngine.play(appContext, UiSfxType.TAP)
                onExpandApp()
            }
        }

        val badge = TextView(appContext).apply {
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor("#3CE8FF".toColorInt())
            letterSpacing = 0.06f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val caption = TextView(appContext).apply {
            textSize = 12.5f
            setTextColor("#F7FAFF".toColorInt())
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }

        textCol.addView(badge)
        textCol.addView(caption)

        val btnSize = dp(48)
        val micBtn = ImageButton(appContext).apply {
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                marginStart = dp(4)
            }
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter("#34D399".toColorInt())
            contentDescription = "Toggle Visitron microphone"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor("#2A3CE8FF".toColorInt())
                setStroke(dp(1), "#663CE8FF".toColorInt())
            }
            setOnClickListener {
                SoftGlassSoundEngine.play(appContext, UiSfxType.TAP)
                onToggleMic()
            }
        }

        val closeBtn = ImageButton(appContext).apply {
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                marginStart = dp(2)
            }
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter("#C8D4F0".toColorInt())
            contentDescription = appContext.getString(R.string.floating_orb_close_description)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor("#22FFFFFF".toColorInt())
            }
            setOnClickListener {
                SoftGlassSoundEngine.play(appContext, UiSfxType.LISTEN_STOP)
                onCloseOrb()
            }
        }

        pill.addView(textCol)
        pill.addView(micBtn)
        pill.addView(closeBtn)

        container.addView(orb)
        container.addView(pill)

        // Smooth drag-to-reposition on the glowing orb, tap toggles mic cleanly
        var downRawX = 0f
        var downRawY = 0f
        var initialX = 0
        var initialY = 0
        var moved = false
        orb.setOnTouchListener { _, event ->
            val p = layoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    initialX = p.x
                    initialY = p.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                    }
                    if (moved) {
                        p.x = (initialX + dx).coerceAtLeast(0)
                        p.y = (initialY + dy).coerceAtLeast(dp(24))
                        try {
                            windowManager.updateViewLayout(container, p)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        SoftGlassSoundEngine.play(appContext, UiSfxType.TAP)
                        onToggleMic()
                    }
                    true
                }
                else -> false
            }
        }

        rootLayout = container
        orbView = orb
        hudContainer = pill
        stateBadgeView = badge
        captionView = caption
        micButton = micBtn
        closeButton = closeBtn

        windowManager.addView(container, params)
        orb.startAnimation()
    }

    private fun updateHudInternal() {
        val badge = stateBadgeView ?: return
        val caption = captionView ?: return
        val mic = micButton ?: return
        val pill = hudContainer ?: return

        val loopTag = if (isLoopActive) " • LOOP ON" else ""
        val (badgeText, accentHex) = when (currentState) {
            AssistantState.LISTENING -> "LISTENING$loopTag" to "#34D399"
            AssistantState.THINKING -> "THINKING$loopTag" to "#A855F7"
            AssistantState.SPEAKING -> "SPEAKING$loopTag" to "#FF6B9D"
            AssistantState.SLEEPING -> "RESTING" to "#F7C97E"
            AssistantState.IDLE -> "VISITRON READY" to "#3CE8FF"
        }
        val accentColor = accentHex.toColorInt()
        badge.text = badgeText
        badge.setTextColor(accentColor)

        val borderDrawable = pill.background as? GradientDrawable
        borderDrawable?.setStroke(dp(1), Color.argb(175, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))

        mic.setColorFilter(
            if (currentState == AssistantState.LISTENING) "#34D399".toColorInt()
            else "#F7FAFF".toColorInt()
        )

        caption.text = when {
            currentState == AssistantState.LISTENING && lastTranscript.isNotBlank() -> "\"$lastTranscript\""
            currentState == AssistantState.LISTENING -> "Boliye Boss... (say Stop to end)"
            currentState == AssistantState.THINKING -> lastTranscript.ifBlank { "Visitron soch rahi hai..." }
            lastReply.isNotBlank() -> lastReply
            else -> "Tap orb to speak or swipe screens"
        }
    }

    /**
     * Custom 60fps glowing futuristic Visitron orb Canvas responding smoothly to
     * voice state colors, audio RMS amplitude, and orbital light filaments.
     */
    private class GlowingOrbCanvasView(context: Context) : View(context) {
        private var state = AssistantState.IDLE
        private var audioLevel = 0.2f
        private var phase = 0f

        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = (phase + 0.085f) % (Math.PI * 2.0).toFloat()
                invalidate()
            }
        }

        private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
        }

        private var cachedWidth = -1
        private var cachedHeight = -1
        private var cachedState: AssistantState? = null

        fun setVoiceState(newState: AssistantState, level: Float) {
            state = newState
            audioLevel = level.coerceIn(0f, 1f)
            if (width > 0 && height > 0) {
                ensureShaders(width, height)
            }
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) {
                ensureShaders(w, h)
            }
        }

        private fun ensureShaders(w: Int, h: Int) {
            if (w == cachedWidth && h == cachedHeight && state == cachedState) return
            cachedWidth = w
            cachedHeight = h
            cachedState = state

            val cx = w / 2f
            val cy = h / 2f
            val maxR = min(cx, cy).coerceAtLeast(20f)
            val coreR = maxR * 0.48f

            val (primary, secondary) = when (state) {
                AssistantState.LISTENING -> "#34D399".toColorInt() to "#3CE8FF".toColorInt()
                AssistantState.THINKING -> "#A855F7".toColorInt() to "#4C8DF6".toColorInt()
                AssistantState.SPEAKING -> "#FF6B9D".toColorInt() to "#A855F7".toColorInt()
                AssistantState.SLEEPING -> "#F7C97E".toColorInt() to "#4C8DF6".toColorInt()
                AssistantState.IDLE -> "#3CE8FF".toColorInt() to "#A855F7".toColorInt()
            }

            auraPaint.shader = RadialGradient(
                cx,
                cy,
                maxR,
                intArrayOf(
                    Color.argb(165, Color.red(primary), Color.green(primary), Color.blue(primary)),
                    Color.argb(72, Color.red(secondary), Color.green(secondary), Color.blue(secondary)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.28f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )

            ringPaint.strokeWidth = (maxR * 0.10f).coerceAtLeast(3f)
            ringPaint.shader = SweepGradient(
                cx,
                cy,
                intArrayOf(primary, secondary, Color.WHITE, primary),
                null
            )

            corePaint.shader = RadialGradient(
                cx - coreR * 0.28f,
                cy - coreR * 0.28f,
                coreR * 1.25f,
                intArrayOf(
                    Color.WHITE,
                    primary,
                    "#0B1430".toColorInt()
                ),
                floatArrayOf(0.05f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        fun startAnimation() {
            if (!animator.isStarted) {
                animator.start()
            }
        }

        fun stopAnimation() {
            animator.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width
            val h = height
            if (w <= 0 || h <= 0) return
            ensureShaders(w, h)

            val cx = w / 2f
            val cy = h / 2f
            val maxR = min(cx, cy).coerceAtLeast(20f)
            val coreR = maxR * 0.48f

            val pulse = if (state == AssistantState.LISTENING || state == AssistantState.SPEAKING) {
                0.76f + 0.18f * audioLevel + 0.06f * sin(phase * 2f)
            } else {
                0.74f + 0.07f * sin(phase)
            }

            // Outer luminescent halo
            canvas.drawCircle(cx, cy, maxR * pulse.coerceAtMost(1f), auraPaint)

            // Rotating sweep ring
            canvas.save()
            canvas.rotate(Math.toDegrees(phase.toDouble()).toFloat(), cx, cy)
            canvas.drawCircle(cx, cy, maxR * 0.62f, ringPaint)
            canvas.restore()

            // Frosted cosmic inner core
            canvas.drawCircle(cx, cy, coreR, corePaint)

            // Orbiting starlight sparkle
            val orbitR = maxR * 0.68f
            val dotX = cx + orbitR * cos(phase * 1.5f)
            val dotY = cy + orbitR * sin(phase * 1.5f)
            canvas.drawCircle(dotX, dotY, (maxR * 0.07f).coerceAtLeast(2.5f), glintPaint)
        }
    }
}
