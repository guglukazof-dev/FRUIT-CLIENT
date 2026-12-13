package com.fruitclient

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : Activity() {
    private var launchAfterPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderScreen()
        if (intent?.getBooleanExtra("show_xray_import", false) == true) showXrayImportHelp()
    }

    override fun onResume() {
        super.onResume()
        if (launchAfterPermission && Settings.canDrawOverlays(this)) {
            launchAfterPermission = false
            startOverlayAndMinecraft()
        }
    }

    private fun renderScreen() {
        window.statusBarColor = Color.rgb(12, 12, 12)
        window.navigationBarColor = Color.rgb(12, 12, 12)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            setBackgroundColor(Color.rgb(12, 12, 12))
        }

        val title = TextView(this).apply {
            text = "FRUIT CLIENT"
            textSize = 30f
            setTextColor(Color.rgb(220, 35, 48))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Версия 1.3.1"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        }

        val description = TextView(this).apply {
            text = "Панель FRUIT CLIENT поверх Minecraft.\nПеремещай кнопку FC и нажимай на неё, чтобы открыть меню."
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        val diagnosticsButton = makeButton("ПРОВЕРИТЬ СОВМЕСТИМОСТЬ")
        diagnosticsButton.setOnClickListener { showCompatibility() }

        val xrayButton = makeButton("ИМПОРТИРОВАТЬ X-RAY В MINECRAFT")
        xrayButton.setOnClickListener { showXrayImportHelp() }

        val launchButton = makeButton("ЗАПУСТИТЬ MINECRAFT + FC")
        launchButton.setOnClickListener { requestOverlayAndLaunch() }

        val usageButton = makeButton("РАЗРЕШИТЬ КОНТРОЛЬ MINECRAFT")
        usageButton.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                Toast.makeText(this, "Найди FRUIT CLIENT и разреши доступ к статистике использования", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Не удалось открыть настройки доступа", Toast.LENGTH_LONG).show()
            }
        }

        val stopButton = makeButton("ОСТАНОВИТЬ ПЛАВАЮЩУЮ КНОПКУ")
        stopButton.setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            Toast.makeText(this, "Плавающая кнопка остановлена", Toast.LENGTH_SHORT).show()
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(description)
        root.addView(diagnosticsButton)
        root.addView(xrayButton)
        root.addView(launchButton)
        root.addView(usageButton)
        root.addView(stopButton)
        setContentView(root)
    }

    private fun showXrayImportHelp() {
        AlertDialog.Builder(this)
            .setTitle("Импорт FRUIT CLIENT X-Ray")
            .setMessage("FRUIT CLIENT передаст файл .mcpack в Minecraft. После импорта открой настройки нужного мира → Наборы ресурсов → Мои наборы → FRUIT CLIENT X-Ray → Активировать. Изменения применяются к миру после его запуска/перезапуска. Чтобы выключить X-Ray, вернись в этот же раздел и деактивируй набор. Внешняя панель не может переключать ресурс-пак внутри уже запущенного мира.")
            .setNegativeButton("ПОЗЖЕ", null)
            .setPositiveButton("ПРОДОЛЖИТЬ") { _, _ -> openXrayPack() }
            .show()
    }

    private fun openXrayPack() {
        try {
            val exportDir = File(cacheDir, "exports").apply { mkdirs() }
            val packFile = File(exportDir, "FRUIT-CLIENT-XRAY-1.0.mcpack")
            assets.open("FRUIT-CLIENT-XRAY.mcpack").use { input ->
                packFile.outputStream().use { output -> input.copyTo(output) }
            }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", packFile)
            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(openIntent, "Выбери Minecraft для импорта X-Ray"))
        } catch (error: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Не удалось открыть импорт")
                .setMessage("Android не смог передать файл Minecraft. Проверь, что Minecraft установлен и открыт хотя бы один раз. Подробности: ${error.message ?: "неизвестная ошибка"}")
                .setPositiveButton("ОК", null)
                .show()
        }
    }

    private fun showCompatibility() {
        val minecraftInfo = try {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageInfo(
                    "com.mojang.minecraftpe",
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo("com.mojang.minecraftpe", 0)
            }
            "Установлен • версия ${info.versionName ?: "не определена"}"
        } catch (_: Exception) {
            "Не найден в системе"
        }

        val overlayStatus = if (Settings.canDrawOverlays(this)) "Разрешено" else "Не разрешено"
        val report = """
            Телефон: ${Build.MANUFACTURER} ${Build.MODEL}
            Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
            Minecraft PE: $minecraftInfo
            Отображение поверх приложений: $overlayStatus

            Проверка подтверждает совместимость запуска и экранной панели, но не проверяет игровые модификации.
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Диагностика FRUIT CLIENT")
            .setMessage(report)
            .setPositiveButton("ОК", null)
            .show()
    }

    private fun makeButton(label: String): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(18, 18, 18, 18)
            background = GradientDrawable().apply {
                setColor(Color.rgb(190, 28, 43))
                cornerRadius = 18f
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 14
            layoutParams = params
        }
    }

    private fun requestOverlayAndLaunch() {
        if (!Settings.canDrawOverlays(this)) {
            launchAfterPermission = true
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            Toast.makeText(this, "Разреши отображение поверх других приложений, затем вернись сюда", Toast.LENGTH_LONG).show()
            return
        }
        startOverlayAndMinecraft()
    }

    private fun findMinecraftLaunchIntent(): Intent? {
        packageManager.getLaunchIntentForPackage("com.mojang.minecraftpe")?.let { return it }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchers = packageManager.queryIntentActivities(launcherIntent, 0)
        for (resolveInfo in launchers) {
            val label = resolveInfo.loadLabel(packageManager).toString()
            if (label.contains("Minecraft", ignoreCase = true)) {
                packageManager.getLaunchIntentForPackage(resolveInfo.activityInfo.packageName)?.let { return it }
            }
        }
        return null
    }

    private fun startOverlayAndMinecraft() {
        val minecraftIntent = findMinecraftLaunchIntent()
        if (minecraftIntent == null) {
            Toast.makeText(this, "Не удалось найти Minecraft. Возможно, установлена другая версия игры.", Toast.LENGTH_LONG).show()
            return
        }

        val serviceIntent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        minecraftIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(minecraftIntent)
    }
}
