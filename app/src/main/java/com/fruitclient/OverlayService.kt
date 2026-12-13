package com.fruitclient

import android.app.Notification
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var menuView: View? = null
    private var crosshairView: View? = null
    private var hudView: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private val prefs by lazy { getSharedPreferences("fruit_modules", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val sessionStart = SystemClock.elapsedRealtime()
    private val serviceStartedAt = SystemClock.elapsedRealtime()
    private val minecraftPackage = "com.mojang.minecraftpe"
    private val appMonitor = object : Runnable {
        override fun run() {
            if (SystemClock.elapsedRealtime() - serviceStartedAt > 20000 && hasUsageAccess()) {
                val foreground = getLastForegroundPackage()
                if (foreground != null && foreground != minecraftPackage) {
                    stopSelf()
                    return
                }
            }
            handler.postDelayed(this, 2000)
        }
    }

    private val clockEnabled get() = prefs.getBoolean("clock", false)
    private val timerEnabled get() = prefs.getBoolean("timer", false)
    private val crosshairEnabled get() = prefs.getBoolean("crosshair", false)

    private val hudUpdater = object : Runnable {
        override fun run() {
            updateHudText()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        showOverlay()
        handler.post(hudUpdater)
        handler.postDelayed(appMonitor, 2000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (overlayView == null) showOverlay()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Remove floating windows when the launcher task is dismissed from Recents.
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun startAsForeground() {
        val channelId = "fruit_client_overlay"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "FRUIT CLIENT overlay", NotificationManager.IMPORTANCE_LOW))
        }
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, channelId)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        val stopIntent = PendingIntent.getService(
            this, 42, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        startForeground(41, builder.setContentTitle("FRUIT CLIENT работает")
            .setContentText("Панель доступна поверх Minecraft")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Закрыть панель", stopIntent)
            .setOngoing(true).build())
    }

    private fun overlayType() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun showOverlay() {
        if (overlayView != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val container = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val button = TextView(this).apply {
            text = "FC"; textSize = 17f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(Color.rgb(205,30,48)); setStroke(3, Color.WHITE); shape = GradientDrawable.OVAL }
            elevation = 8f
        }
        val size = (52 * resources.displayMetrics.density).toInt()
        container.addView(button, LinearLayout.LayoutParams(size, size))
        params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (18 * resources.displayMetrics.density).toInt()
            y = (180 * resources.displayMetrics.density).toInt()
        }
        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f; var moved = false
        button.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { startX=params.x; startY=params.y; touchX=event.rawX; touchY=event.rawY; moved=false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx=(event.rawX-touchX).toInt(); val dy=(event.rawY-touchY).toInt()
                    if (kotlin.math.abs(dx)>5 || kotlin.math.abs(dy)>5) moved=true
                    params.x=startX+dx; params.y=startY+dy
                    windowManager.updateViewLayout(container, params); true
                }
                MotionEvent.ACTION_UP -> { if (!moved) toggleMenu(); true }
                else -> true
            }
        }
        overlayView = container
        windowManager.addView(container, params)
        refreshModules()
    }

    private fun addSection(panel: LinearLayout, name: String) {
        panel.addView(TextView(this).apply {
            text=name; textSize=11f; typeface=Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(235,75,85)); setPadding(2,12,2,4)
        })
    }

    private fun addToggle(panel: LinearLayout, title: String, key: String, description: String) {
        val enabled = prefs.getBoolean(key, false)
        val row = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(10,8,10,8)
            background=GradientDrawable().apply { setColor(Color.rgb(38,38,38)); cornerRadius=10f }
        }
        val line = LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val name = TextView(this).apply { text=title; textSize=14f; setTextColor(Color.WHITE); layoutParams=LinearLayout.LayoutParams(0, -2, 1f) }
        val state = TextView(this).apply {
            text=if(enabled) "ВКЛ" else "ВЫКЛ"; textSize=12f; typeface=Typeface.DEFAULT_BOLD
            setTextColor(if(enabled) Color.rgb(80,220,130) else Color.LTGRAY)
        }
        line.addView(name); line.addView(state)
        row.addView(line)
        row.addView(TextView(this).apply { text=description; textSize=10f; setTextColor(Color.LTGRAY); setPadding(0,3,0,0) })
        row.setOnClickListener {
            val next=!prefs.getBoolean(key,false)
            prefs.edit().putBoolean(key,next).apply()
            state.text=if(next) "ВКЛ" else "ВЫКЛ"
            state.setTextColor(if(next) Color.rgb(80,220,130) else Color.LTGRAY)
            refreshModules()
        }
        val lp=LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=6
        panel.addView(row,lp)
    }

    private fun addXrayEntry(panel: LinearLayout) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 9, 10, 9)
            background = GradientDrawable().apply {
                setColor(Color.rgb(38, 38, 38))
                cornerRadius = 10f
                setStroke(1, Color.rgb(205, 30, 48))
            }
        }
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        line.addView(TextView(this).apply {
            text = "X-Ray"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        line.addView(TextView(this).apply {
            text = "ИМПОРТ"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(80, 220, 130))
        })
        row.addView(line)
        row.addView(TextView(this).apply {
            text = "Импортировать X-Ray. Для включения и выключения пока нужны настройки ресурсов Minecraft."
            textSize = 10f
            setTextColor(Color.LTGRAY)
            setPadding(0, 3, 0, 0)
        })
        row.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra("show_xray_import", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 6
        panel.addView(row, lp)
    }

    private fun addPlannedModule(panel: LinearLayout, title: String, description: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            background = GradientDrawable().apply {
                setColor(Color.rgb(38, 38, 38))
                cornerRadius = 10f
            }
        }
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val name = TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val state = TextView(this).apply {
            text = "НЕТ МОДУЛЯ"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 190, 80))
        }
        line.addView(name)
        line.addView(state)
        row.addView(line)
        row.addView(TextView(this).apply {
            text = description
            textSize = 10f
            setTextColor(Color.LTGRAY)
            setPadding(0, 3, 0, 0)
        })
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 6
        panel.addView(row, lp)
    }

    private fun toggleMenu() {
        if (menuView != null) { removeMenu(); return }
        val panel=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(14,12,14,12)
            background=GradientDrawable().apply { setColor(Color.rgb(22,22,22)); cornerRadius=18f; setStroke(2,Color.rgb(205,30,48)) }
        }
        panel.addView(TextView(this).apply {
            text="FRUIT CLIENT  •  1.4"; textSize=17f; typeface=Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(235,55,70)); gravity=Gravity.CENTER; setPadding(0,0,0,6)
        })
        addSection(panel,"ВИЗУАЛЬНЫЕ ФУНКЦИИ")
        addToggle(panel,"Crosshair","crosshair","Прицел по центру экрана")
        addToggle(panel,"Clock HUD","clock","Текущее время поверх игры")
        addToggle(panel,"Session Timer","timer","Время с момента запуска FC")
        addSection(panel,"РЕСУРС-ПАКИ")
        addXrayEntry(panel)
        addSection(panel,"ИГРОВЫЕ МОДУЛИ")
        addPlannedModule(panel,"KillAura","Автоатака ближайшей цели — требуется интеграция с Minecraft")
        addPlannedModule(panel,"Fly","Полёт — требуется интеграция с Minecraft")
        addPlannedModule(panel,"SpeedHack","Ускорение движения — требуется интеграция с Minecraft")
        addPlannedModule(panel,"AutoEat","Автоматическое употребление еды — требуется интеграция с Minecraft")
        panel.addView(TextView(this).apply {
            text="X-Ray импортируется через Minecraft, затем его нужно активировать в настройках ресурсов нужного мира. Чтобы выключить X-Ray, деактивируй пак там же. Внешняя панель не может менять активные ресурсы уже запущенного мира. Остальные экспериментальные модули пока не подключены."
            textSize=10f; setTextColor(Color.LTGRAY); setPadding(2,8,2,8)
        })
        val close=TextView(this).apply {
            text="ЗАКРЫТЬ"; textSize=12f; typeface=Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            gravity=Gravity.CENTER; setPadding(10,10,10,10)
            background=GradientDrawable().apply { setColor(Color.rgb(180,25,40)); cornerRadius=10f }
            setOnClickListener { removeMenu() }
        }
        panel.addView(close)
        val exit = TextView(this).apply {
            text = "ВЫЙТИ И ЗАКРЫТЬ FRUIT CLIENT"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(255, 170, 170))
            gravity = Gravity.CENTER
            setPadding(10, 10, 10, 10)
            setOnClickListener { stopSelf() }
        }
        panel.addView(exit)
        // Keep the menu usable on phones with small screens: the content scrolls
        // instead of extending beyond the display.
        val density = resources.displayMetrics.density
        val menuWidth = (245 * density).toInt()
        val menuHeight = (resources.displayMetrics.heightPixels * 0.72f).toInt()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(panel, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        val menuParams=WindowManager.LayoutParams(menuWidth,
            menuHeight,overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity=Gravity.TOP or Gravity.START
            x=params.x.coerceIn(0, (resources.displayMetrics.widthPixels-menuWidth).coerceAtLeast(0))
            y=(params.y+(58*density).toInt()).coerceIn(0,
                (resources.displayMetrics.heightPixels-menuHeight).coerceAtLeast(0))
        }
        menuView=scroll
        windowManager.addView(scroll,menuParams)
    }

    private fun removeMenu() {
        try { menuView?.let { windowManager.removeView(it) } } catch (_:Exception) {}
        menuView=null
    }

    private fun makePassiveParams(width: Int, height: Int, gravityValue: Int, xValue: Int, yValue: Int) =
        WindowManager.LayoutParams(width,height,overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply { gravity=gravityValue; x=xValue; y=yValue }

    private fun refreshModules() {
        if (!::windowManager.isInitialized) return
        if (crosshairEnabled && crosshairView==null) {
            val cross=TextView(this).apply {
                text="+"; textSize=30f; typeface=Typeface.DEFAULT_BOLD; gravity=Gravity.CENTER
                setTextColor(Color.WHITE); setShadowLayer(3f,1f,1f,Color.BLACK)
            }
            crosshairView=cross
            windowManager.addView(cross,makePassiveParams((42*resources.displayMetrics.density).toInt(),
                (42*resources.displayMetrics.density).toInt(),Gravity.CENTER,0,0))
        } else if (!crosshairEnabled && crosshairView!=null) {
            try { windowManager.removeView(crosshairView) } catch (_:Exception) {}
            crosshairView=null
        }
        if ((clockEnabled || timerEnabled) && hudView==null) {
            val hud=TextView(this).apply {
                textSize=12f; typeface=Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                setPadding(10,7,10,7)
                background=GradientDrawable().apply { setColor(0x99000000.toInt()); cornerRadius=9f }
            }
            hudView=hud
            windowManager.addView(hud,makePassiveParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,Gravity.TOP or Gravity.START,
                (8*resources.displayMetrics.density).toInt(),(45*resources.displayMetrics.density).toInt()))
        } else if (!clockEnabled && !timerEnabled && hudView!=null) {
            try { windowManager.removeView(hudView) } catch (_:Exception) {}
            hudView=null
        }
        updateHudText()
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(android.app.AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION") appOps.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), packageName)
        }
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun getLastForegroundPackage(): String? {
        val usage = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = usage.queryEvents(end - 15000, end) ?: return null
        val event = UsageEvents.Event()
        var latestTime = 0L
        var latestPackage: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val resumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION") event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (resumed && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPackage = event.packageName
            }
        }
        return latestPackage
    }

    private fun updateHudText() {
        val lines= mutableListOf<String>()
        if (clockEnabled) lines.add(SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(Date()))
        if (timerEnabled) {
            val seconds=((SystemClock.elapsedRealtime()-sessionStart)/1000).coerceAtLeast(0)
            lines.add("FC: %02d:%02d:%02d".format(seconds/3600,(seconds%3600)/60,seconds%60))
        }
        hudView?.let { (it as TextView).text=lines.joinToString("\n") }
    }

    override fun onDestroy() {
        handler.removeCallbacks(hudUpdater)
        handler.removeCallbacks(appMonitor)
        try { menuView?.let { windowManager.removeView(it) } } catch (_:Exception) {}
        try { crosshairView?.let { windowManager.removeView(it) } } catch (_:Exception) {}
        try { hudView?.let { windowManager.removeView(it) } } catch (_:Exception) {}
        try { overlayView?.let { windowManager.removeView(it) } } catch (_:Exception) {}
        menuView=null; crosshairView=null; hudView=null; overlayView=null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.fruitclient.action.STOP_OVERLAY"
    }
}
