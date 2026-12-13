package com.fruitclient

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val red = Color.rgb(183, 28, 28)
    private val bg = Color.rgb(12, 12, 12)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(26, 38, 26, 26)
            setBackgroundColor(bg)
        }

        page.addView(TextView(this).apply {
            text = "✓  FRUIT CLIENT"
            textSize = 27f
            setTextColor(red)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, 68))

        page.addView(TextView(this).apply {
            text = "VERSION 1.0  •  ANDROID"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, 34))

        val info = TextView(this).apply {
            text = "BLACK / RED EDITION\n\n1. Нажми «ВКЛЮЧИТЬ КНОПКУ FC».\n2. Разреши показ поверх других приложений.\n3. Вернись сюда и нажми кнопку ещё раз.\n4. Перейди в Minecraft. Кнопку FC можно перетаскивать.\n\nЭто лаунчер-компаньон: он не меняет файлы Minecraft и не добавляет читы."
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(8, 24, 8, 24)
        }
        page.addView(info, LinearLayout.LayoutParams(-1, 0, 1f))

        val overlayButton = makeButton("ВКЛЮЧИТЬ КНОПКУ FC")
        overlayButton.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                startService(Intent(this, OverlayService::class.java))
                Toast.makeText(this, "Кнопка FC включена", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            }
        }
        page.addView(overlayButton, LinearLayout.LayoutParams(-1, 54))

        val launchButton = makeButton("ОТКРЫТЬ MINECRAFT")
        launchButton.setOnClickListener { launchMinecraft() }
        val lp = LinearLayout.LayoutParams(-1, 54)
        lp.topMargin = 12
        page.addView(launchButton, lp)

        val stopButton = makeButton("СКРЫТЬ КНОПКУ FC")
        stopButton.setOnClickListener { stopService(Intent(this, OverlayService::class.java)) }
        val lp2 = LinearLayout.LayoutParams(-1, 54)
        lp2.topMargin = 12
        page.addView(stopButton, lp2)

        setContentView(page)
    }

    private fun makeButton(label: String) = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(red)
        isAllCaps = false
    }

    private fun launchMinecraft() {
        val intent = packageManager.getLaunchIntentForPackage("com.mojang.minecraftpe")
        if (intent != null) startActivity(intent)
        else Toast.makeText(this, "Minecraft не найден на устройстве", Toast.LENGTH_LONG).show()
    }
}
