package com.example.agent

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class OverlayBubbleController(private val context: Context) {

    companion object {
        private const val TAG = "OverlayBubble"
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var statusView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show(initialStatus: String, onStopClick: () -> Unit) {
        if (rootView != null) {
            updateStatus(initialStatus)
            return
        }

        try {
            val dp = { value: Int ->
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    value.toFloat(),
                    context.resources.displayMetrics
                ).toInt()
            }

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#E60B1220"))
                    setStroke(dp(1), Color.parseColor("#38BDF8"))
                }
                elevation = dp(8).toFloat()
            }

            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#34D399"))
                }
            }
            container.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            })

            val status = TextView(context).apply {
                text = initialStatus.take(26)
                setTextColor(Color.parseColor("#F1F5F9"))
                textSize = 12f
                maxLines = 1
            }
            statusView = status
            container.addView(status, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(10)
            })

            val stopBtn = TextView(context).apply {
                text = "STOP"
                setTextColor(Color.parseColor("#4C0519"))
                textSize = 11f
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#FB7185"))
                }
                contentDescription = "Stop running automation"
                setOnClickListener { onStopClick() }
            }
            container.addView(stopBtn)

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
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }

            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f

            container.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        try {
                            windowManager.updateViewLayout(container, params)
                        } catch (_: Exception) {
                        }
                        true
                    }
                    else -> false
                }
            }

            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
        } catch (e: Exception) {
            Log.e(TAG, "Unable to show floating overlay bubble", e)
            rootView = null
            statusView = null
        }
    }

    fun updateStatus(text: String) {
        val view = statusView ?: return
        view.post {
            view.text = text.take(26)
        }
    }

    fun hide() {
        val view = rootView ?: return
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Overlay already removed", e)
        } finally {
            rootView = null
            statusView = null
            layoutParams = null
        }
    }
}
