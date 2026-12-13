package com.fruitclient

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var panelShown = false
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (bubble == null) createBubble()
        return START_STICKY
    }

    private fun createBubble() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val b = TextView(this).apply {
            text = "FC"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(130, 12, 20))
                setStroke(2, Color.rgb(235, 55, 55))
            }
            elevation = 12f
        }
        val p = WindowManager.LayoutParams(
            58, 58,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 180
        }
        params = p
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        b.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = p.x; startY = p.y; dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > 5 || kotlin.math.abs(dy) > 5) dragged = true
                    p.x = startX + dx; p.y = startY + dy
                    wm.updateViewLayout(b, p)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) togglePanel()
                    true
                }
                else -> true
            }
        }
        bubble = b
        wm.addView(b, p)
    }

    private fun togglePanel() {
        if (panelShown) {
            panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
            panel = null
            panelShown = false
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            setBackgroundColor(Color.rgb(20, 12, 12))
        }
        val heading = TextView(this).apply {
            text = "✓ FRUIT CLIENT 1.0"
            textSize = 16f
            setTextColor(Color.rgb(240, 65, 65))
            setPadding(4, 4, 4, 14)
        }
        box.addView(heading)
        box.addView(action("ОТКРЫТЬ MINECRAFT") {
            val i = packageManager.getLaunchIntentForPackage("com.mojang.minecraftpe")
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i) }
            else Toast.makeText(this, "Minecraft не найден", Toast.LENGTH_SHORT).show()
        })
        box.addView(action("ЗАКРЫТЬ МЕНЮ") { togglePanel() })
        box.addView(action("СКРЫТЬ FC") { stopSelf() })
        val pp = WindowManager.LayoutParams(
            230, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (params?.x ?: 24)
            y = (params?.y ?: 180) + 66
        }
        panel = box
        wm.addView(box, pp)
        panelShown = true
    }

    private fun action(label: String, click: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(10, 13, 10, 13)
            setOnClickListener { click() }
        }

    override fun onDestroy() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null; bubble = null
        super.onDestroy()
    }
}
