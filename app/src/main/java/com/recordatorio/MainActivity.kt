package com.recordatorio

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class TaskItem(val id: Long, val title: String, val note: String, val due: Long, val done: Boolean)

class MainActivity : Activity() {
    private val bg = Color.rgb(8, 9, 16)
    private val panel = Color.rgb(19, 20, 33)
    private val purple = Color.rgb(151, 83, 255)
    private val blue = Color.rgb(42, 153, 255)
    private val white = Color.rgb(246, 245, 255)
    private val muted = Color.rgb(150, 151, 174)
    private var filter = "Все"
    private lateinit var list: LinearLayout
    private lateinit var countLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        render()
    }

    private fun render() {
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(28))
        }
        val brand = row()
        val mark = TextView(this).apply {
            text = "R"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(purple, 16)
        }
        brand.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brandText = column()
        brandText.addView(label("RECORDATORIO", 14f, white, true))
        brandText.addView(label("ТВОЁ ВРЕМЯ ПОД КОНТРОЛЕМ", 9f, muted, false))
        val bp = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(13) }
        brand.addView(brandText, bp)
        brand.addView(label("●", 13f, Color.rgb(60, 220, 160), true))
        content.addView(brand)

        val greeting = label("Твой день.", 32f, white, true)
        greeting.setPadding(0, dp(32), 0, dp(3))
        content.addView(greeting)
        content.addView(label("Планируй спокойно. Успевай важное.", 14f, muted, false))

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = roundedGradient()
        }
        val date = SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date()).replaceFirstChar { it.uppercase() }
        summary.addView(label(date, 13f, Color.rgb(221, 211, 255), true))
        countLabel = label("", 25f, white, true).apply { setPadding(0, dp(9), 0, 0) }
        summary.addView(countLabel)
        val sumParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) }
        content.addView(summary, sumParams)

        val heading = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(28), 0, dp(12))
        }
        heading.addView(label("Мои задачи", 21f, white, true), LinearLayout.LayoutParams(0, -2, 1f))
        val add = button("+ Добавить", purple)
        add.setOnClickListener { showAddDialog() }
        heading.addView(add)
        content.addView(heading)

        val filters = row()
        listOf("Все", "Сегодня", "Выполнено").forEach { value ->
            val chip = button(value, if (filter == value) purple else panel)
            chip.textSize = 12f
            chip.setOnClickListener { filter = value; refreshTasks() }
            val p = LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(6) }
            filters.addView(chip, p)
        }
        content.addView(filters)
        list = column().apply { setPadding(0, dp(12), 0, 0) }
        content.addView(list)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refreshTasks()
    }

    private fun refreshTasks() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val all = loadTasks()
        val todayStart = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val tomorrow = todayStart + 24L * 60L * 60L * 1000L
        val shown = all.filter {
            when (filter) {
                "Сегодня" -> it.due in todayStart until tomorrow && !it.done
                "Выполнено" -> it.done
                else -> !it.done
            }
        }.sortedBy { it.due }
        val active = all.count { !it.done }
        countLabel.text = "$active активных задач"
        if (shown.isEmpty()) {
            val empty = column().apply {
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(32), dp(18), dp(32))
                background = rounded(panel, 20)
            }
            empty.addView(label(if (filter == "Выполнено") "Пока нет выполненных задач" else "Здесь пока пусто", 15f, white, true))
            empty.addView(label("Нажми «Добавить», чтобы создать первую задачу.", 12f, muted, false).apply { setPadding(0, dp(8), 0, 0) })
            list.addView(empty)
        } else shown.forEach { task -> list.addView(taskCard(task)) }
    }

    private fun taskCard(task: TaskItem): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(14), dp(14))
            background = rounded(panel, 18)
        }
        val top = row().apply { gravity = Gravity.CENTER_VERTICAL }
        val dot = TextView(this).apply {
            text = if (task.done) "✓" else "•"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(if (task.done) Color.rgb(72, 220, 166) else purple)
            background = rounded(Color.rgb(37, 29, 59), 12)
        }
        top.addView(dot, LinearLayout.LayoutParams(dp(34), dp(34)))
        val title = label(task.title, 15f, if (task.done) muted else white, true)
        if (task.done) title.paintFlags = title.paintFlags or 16
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(11) })
        val done = button(if (task.done) "↶" else "✓", if (task.done) Color.rgb(49, 53, 73) else Color.rgb(39, 93, 79))
        done.textSize = 15f
        done.setOnClickListener { setDone(task, !task.done) }
        top.addView(done, LinearLayout.LayoutParams(dp(42), dp(38)))
        card.addView(top)
        if (task.note.isNotBlank()) card.addView(label(task.note, 12f, muted, false).apply { setPadding(dp(45), dp(8), 0, 0) })
        val time = SimpleDateFormat("d MMM · HH:mm", Locale("ru")).format(Date(task.due))
        card.addView(label("◷  $time", 11f, Color.rgb(173, 151, 220), false).apply { setPadding(dp(45), dp(10), 0, 0) })
        card.setOnLongClickListener {
            AlertDialog.Builder(this).setTitle("Удалить задачу?").setMessage(task.title)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить") { _, _ -> removeTask(task) }.show()
            true
        }
        return card.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
    }

    private fun showAddDialog() {
        val wrap = column().apply { setPadding(dp(4), dp(8), dp(4), 0) }
        val titleInput = EditText(this).apply {
            hint = "Например, сделать домашнее задание"
            setTextColor(white); setHintTextColor(muted); textSize = 15f
            setSingleLine(true)
        }
        val noteInput = EditText(this).apply {
            hint = "Заметка (необязательно)"
            setTextColor(white); setHintTextColor(muted); textSize = 14f
        }
        wrap.addView(titleInput)
        wrap.addView(noteInput)
        val whenLabel = label("", 13f, Color.rgb(196, 177, 255), true).apply { setPadding(0, dp(14), 0, 0) }
        val selected = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        fun updateWhen() { whenLabel.text = SimpleDateFormat("d MMMM, HH:mm", Locale("ru")).format(selected.time) }
        updateWhen()
        val choose = button("Изменить дату и время", Color.rgb(39, 34, 62))
        choose.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d ->
                selected.set(y, m, d)
                TimePickerDialog(this, { _, h, min ->
                    selected.set(Calendar.HOUR_OF_DAY, h); selected.set(Calendar.MINUTE, min); updateWhen()
                }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), true).show()
            }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show()
        }
        wrap.addView(whenLabel)
        wrap.addView(choose)
        AlertDialog.Builder(this).setTitle("Новая задача").setView(wrap)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val name = titleInput.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Введи название задачи", Toast.LENGTH_SHORT).show()
                } else {
                    val task = TaskItem(System.currentTimeMillis(), name, noteInput.text.toString().trim(), selected.timeInMillis, false)
                    saveTask(task)
                    ReminderScheduler.schedule(this, task)
                    refreshTasks()
                    Toast.makeText(this, "Задача сохранена", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun setDone(task: TaskItem, done: Boolean) {
        val all = loadTasks()
        val idx = all.indexOfFirst { it.id == task.id }
        if (idx >= 0) {
            val updated = task.copy(done = done)
            all[idx] = updated
            storeTasks(all)
            if (done) ReminderScheduler.cancel(this, task.id) else ReminderScheduler.schedule(this, updated)
            refreshTasks()
        }
    }

    private fun removeTask(task: TaskItem) {
        storeTasks(loadTasks().filterNot { it.id == task.id })
        ReminderScheduler.cancel(this, task.id)
        refreshTasks()
    }

    private fun loadTasks(): MutableList<TaskItem> {
        val json = getSharedPreferences("recordatorio", Context.MODE_PRIVATE).getString("tasks", "[]") ?: "[]"
        val array = JSONArray(json)
        val result = mutableListOf<TaskItem>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            result.add(TaskItem(o.optLong("id"), o.optString("title"), o.optString("note"), o.optLong("due"), o.optBoolean("done")))
        }
        return result
    }

    private fun saveTask(task: TaskItem) = storeTasks(loadTasks().apply { add(task) })

    private fun storeTasks(tasks: List<TaskItem>) {
        val array = JSONArray()
        tasks.forEach { t -> array.put(JSONObject().put("id", t.id).put("title", t.title).put("note", t.note).put("due", t.due).put("done", t.done)) }
        getSharedPreferences("recordatorio", Context.MODE_PRIVATE).edit().putString("tasks", array.toString()).apply()
    }

    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(textValue: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = textValue; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private fun button(textValue: String, color: Int) = TextView(this).apply {
        text = textValue; textSize = 13f; gravity = Gravity.CENTER
        setTextColor(white); typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = rounded(color, 14)
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun roundedGradient() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(57, 28, 102), Color.rgb(25, 38, 89))).apply { cornerRadius = dp(22).toFloat() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

object ReminderScheduler {
    fun schedule(context: Context, task: TaskItem) {
        if (task.done || task.due <= System.currentTimeMillis()) return
        val intent = Intent(context, ReminderReceiver::class.java).putExtra("id", task.id).putExtra("title", task.title).putExtra("note", task.note)
        val pending = android.app.PendingIntent.getBroadcast(context, task.id.hashCode(), intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        if (Build.VERSION.SDK_INT >= 23) alarm.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, task.due, pending)
        else alarm.set(android.app.AlarmManager.RTC_WAKEUP, task.due, pending)
    }
    fun cancel(context: Context, id: Long) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = android.app.PendingIntent.getBroadcast(context, id.hashCode(), intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).cancel(pending)
    }
}
