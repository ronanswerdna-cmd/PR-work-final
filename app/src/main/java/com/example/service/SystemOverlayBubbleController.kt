package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.domain.AppTab
import kotlin.math.abs
import kotlin.math.roundToInt

class SystemOverlayBubbleController(
    private val context: Context,
    private val onToggleRun: () -> Unit,
    private val onNavigateTab: (AppTab) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: FrameLayout? = null
    private var circleView: FrameLayout? = null
    private var cardView: LinearLayout? = null
    private var bubbleCounterText: TextView? = null
    private var statusBadgeText: TextView? = null
    private var tasksStatText: TextView? = null
    private var balanceStatText: TextView? = null
    private var detailMessageText: TextView? = null
    private var toggleButtonText: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false

    private fun dp(value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).roundToInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (!Settings.canDrawOverlays(context)) return
        if (rootView != null) return

        val root = FrameLayout(context)

        val circleSize = dp(48f)
        val circleContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(circleSize, circleSize)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0B0D12"))
                setStroke(dp(2f), Color.parseColor("#FF6B00"))
            }
            elevation = dp(6f).toFloat()
        }
        circleView = circleContainer

        val circleLogo = ImageView(context).apply {
            setImageResource(R.drawable.ic_pr_team_logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.28f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val counterText = TextView(context).apply {
            text = "PR"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FF6B00"))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        bubbleCounterText = counterText

        circleContainer.addView(circleLogo)
        circleContainer.addView(counterText)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                dp(260f),
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14f).toFloat()
                setColor(Color.parseColor("#13161F"))
                setStroke(dp(1.5f), Color.parseColor("#FF6B00"))
            }
            elevation = dp(8f).toFloat()
        }
        cardView = card

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8f))
        }

        val headerLogo = ImageView(context).apply {
            setImageResource(R.drawable.ic_pr_team_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(26f), dp(26f)).apply {
                marginEnd = dp(8f)
            }
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleText = TextView(context).apply {
            text = "PR Work"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F8FAFC"))
        }

        val signatureText = TextView(context).apply {
            text = "Créé par Crypto MG"
            textSize = 10f
            setTextColor(Color.parseColor("#FF8A00"))
        }

        titleCol.addView(titleText)
        titleCol.addView(signatureText)

        // Bouton Réduire (—)
        val minimizeBtn = TextView(context).apply {
            text = "—"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(7f).toFloat()
                setColor(Color.parseColor("#1A1F2C"))
                setStroke(dp(1f), Color.parseColor("#262D3D"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6f) }
            setOnClickListener { setExpanded(false) }
        }

        // Bouton Quitter / Fermer la bulle (✕)
        val closeBubbleBtn = TextView(context).apply {
            text = "✕"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#EF4444"))
            setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(7f).toFloat()
                setColor(Color.parseColor("#1A1F2C"))
                setStroke(dp(1f), Color.parseColor("#EF4444"))
            }
            setOnClickListener { hide() }
        }

        headerRow.addView(headerLogo)
        headerRow.addView(titleCol)
        headerRow.addView(minimizeBtn)
        headerRow.addView(closeBubbleBtn)

        val divider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)).apply {
                bottomMargin = dp(8f)
            }
            setBackgroundColor(Color.parseColor("#262D3D"))
        }

        val statusText = TextView(context).apply {
            text = "Statut : En veille"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FF6B00"))
            setPadding(0, 0, 0, dp(4f))
        }
        statusBadgeText = statusText

        val metricsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#0B0D12"))
                setStroke(dp(1f), Color.parseColor("#262D3D"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6f) }
        }

        val tasksText = TextView(context).apply {
            text = "Tâches : 0 / 40"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tasksStatText = tasksText

        val balanceText = TextView(context).apply {
            text = "Solde : --"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            setTextColor(Color.parseColor("#22C55E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        balanceStatText = balanceText

        metricsRow.addView(tasksText)
        metricsRow.addView(balanceText)

        val detailText = TextView(context).apply {
            text = "En attente de démarrage"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, dp(10f))
        }
        detailMessageText = detailText

        val buttonsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val toggleBtn = TextView(context).apply {
            text = "Démarrer"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#0B0D12"))
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#FF6B00"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6f)
            }
            setOnClickListener { onToggleRun() }
        }
        toggleButtonText = toggleBtn

        val openAppBtn = TextView(context).apply {
            text = "Ouvrir l'app"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#1A1F2C"))
                setStroke(dp(1f), Color.parseColor("#262D3D"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                setExpanded(false)
                onNavigateTab(AppTab.BROWSER)
            }
        }

        buttonsRow.addView(toggleBtn)
        buttonsRow.addView(openAppBtn)

        card.addView(headerRow)
        card.addView(divider)
        card.addView(statusText)
        card.addView(metricsRow)
        card.addView(detailText)
        card.addView(buttonsRow)

        root.addView(circleContainer)
        root.addView(card)
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12f)
            y = dp(140f)
        }
        params = layoutParams

        attachDragListener(circleContainer, root, layoutParams, clickOpensCard = true)
        attachDragListener(headerRow, root, layoutParams, clickOpensCard = false)

        rootView = root
        runCatching { windowManager.addView(root, layoutParams) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(
        targetView: View,
        root: View,
        layoutParams: WindowManager.LayoutParams,
        clickOpensCard: Boolean
    ) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        targetView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = layoutParams.x
                    startY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = startX + (event.rawX - touchX).toInt()
                    layoutParams.y = startY + (event.rawY - touchY).toInt()
                    runCatching { windowManager.updateViewLayout(root, layoutParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - touchX) + abs(event.rawY - touchY)
                    if (moved < 18f && clickOpensCard) setExpanded(true)
                    true
                }
                else -> false
            }
        }
    }

    private fun setExpanded(open: Boolean) {
        expanded = open
        circleView?.visibility = if (open) View.GONE else View.VISIBLE
        cardView?.visibility = if (open) View.VISIBLE else View.GONE
        val root = rootView
        val lp = params
        if (root != null && lp != null) {
            runCatching { windowManager.updateViewLayout(root, lp) }
        }
    }

    fun updateState(isRunning: Boolean, batchCount: Int) {
        updateSummary(
            isRunning = isRunning,
            phaseLabel = if (isRunning) "En cours" else "En veille",
            batchCompleted = batchCount,
            batchLimit = 40,
            balanceText = null,
            detailMessage = null
        )
    }

    fun updateSummary(
        isRunning: Boolean,
        phaseLabel: String,
        batchCompleted: Int,
        batchLimit: Int,
        balanceText: String?,
        detailMessage: String?
    ) {
        rootView?.post {
            bubbleCounterText?.text = if (isRunning) "$batchCompleted" else "PR"
            (circleView?.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (isRunning) "#FF6B00" else "#0B0D12")
            )
            bubbleCounterText?.setTextColor(
                Color.parseColor(if (isRunning) "#0B0D12" else "#FF6B00")
            )

            statusBadgeText?.text = "Statut : $phaseLabel"
            statusBadgeText?.setTextColor(
                Color.parseColor(if (isRunning) "#FF6B00" else "#94A3B8")
            )

            tasksStatText?.text = "Tâches : $batchCompleted / $batchLimit"
            balanceStatText?.text = "Solde : ${balanceText ?: "--"}"

            if (!detailMessage.isNullOrBlank()) {
                detailMessageText?.text = detailMessage
            }

            toggleButtonText?.text = if (isRunning) "Arrêter" else "Démarrer"
            (toggleButtonText?.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (isRunning) "#EF4444" else "#FF6B00")
            )
            toggleButtonText?.setTextColor(
                Color.parseColor(if (isRunning) "#F8FAFC" else "#0B0D12")
            )
        }
    }

    fun hide() {
        rootView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
        circleView = null
        cardView = null
        bubbleCounterText = null
        statusBadgeText = null
        tasksStatText = null
        balanceStatText = null
        detailMessageText = null
        toggleButtonText = null
    }
}
