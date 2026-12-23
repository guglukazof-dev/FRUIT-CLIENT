package com.recordatorio

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class TaskItem(val id: Long, val title: String, val note: String, val due: Long, val done: Boolean, val priority: String = "Обычный")

class MainActivity : Activity() {
    private val bg = Color.rgb(7,8,14)
    private val panel = Color.rgb(19,20,34)
    private val purple = Color.rgb(155,91,255)
    private val blue = Color.rgb(58,145,255)
    private val white = Color.rgb(246,245,255)
    private val muted = Color.rgb(143,146,169)
    private var filter = "Все"
    private var tab = "Главная"
    private var month = Calendar.getInstance()
    private var selectedCalendarDate:Long? = null
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        val root = column().apply { setBackgroundColor(bg) }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = column().apply { setPadding(dp(20),dp(20),dp(20),dp(22)) }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        nav = row().apply {
            gravity = Gravity.CENTER
            setPadding(dp(8),dp(8),dp(8),dp(8))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(Color.rgb(20,21,35),Color.rgb(10,11,19))).apply {
                cornerRadii = floatArrayOf(dp(22).toFloat(),dp(22).toFloat(),dp(22).toFloat(),dp(22).toFloat(),0f,0f,0f,0f)
                setStroke(dp(1),Color.rgb(39,40,59))
            }
        }
        root.addView(nav,LinearLayout.LayoutParams(-1,dp(72)))
        setContentView(root)
        showTab("Главная")
    }

    private fun showTab(value:String) {
        tab=value
        content.removeAllViews()
        when(value) {
            "Главная" -> home()
            "Календарь" -> calendarScreen()
            "Статистика" -> stats()
            else -> settings()
        }
        drawNav()
    }

    private fun brand() {
        val r=row().apply { gravity=Gravity.CENTER_VERTICAL }
        r.addView(TextView(this).apply {
            text="R";textSize=23f;gravity=Gravity.CENTER;setTextColor(white)
            typeface=Typeface.DEFAULT_BOLD;background=gradient(16)
        },LinearLayout.LayoutParams(dp(48),dp(48)))
        val names=column().apply { setPadding(dp(12),0,0,0) }
        names.addView(label("RECORDATORIO",15f,white,true))
        names.addView(label("ТВОЁ ВРЕМЯ ПОД КОНТРОЛЕМ",9f,muted,false))
        r.addView(names,LinearLayout.LayoutParams(0,-2,1f))
        r.addView(label("●",12f,Color.rgb(61,220,166),true))
        content.addView(r)
    }

    private fun home() {
        brand()
        content.addView(label("Твой день.",31f,white,true).apply { setPadding(0,dp(29),0,dp(3)) })
        content.addView(label("Планируй спокойно. Успевай важное.",13f,muted,false))
        val tasks=load()
        val summary=column().apply { setPadding(dp(18),dp(17),dp(18),dp(18));background=gradient(22) }
        summary.addView(label(SimpleDateFormat("EEEE, d MMMM",Locale("ru")).format(Date()).replaceFirstChar{it.uppercase()},13f,Color.rgb(222,211,255),true))
        summary.addView(label(tasks.count{!it.done}.toString()+" активных задач",24f,white,true).apply{setPadding(0,dp(8),0,0)})
        summary.addView(label(tasks.count{it.done}.toString()+" выполнено",11f,Color.rgb(206,194,238),false).apply{setPadding(0,dp(5),0,0)})
        content.addView(summary,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(23)})
        val heading=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(25),0,dp(12))}
        heading.addView(label("Мои задачи",21f,white,true),LinearLayout.LayoutParams(0,-2,1f))
        heading.addView(action("+ Добавить"){taskDialog(null)})
        content.addView(heading)
        val filters=row()
        listOf("Все","Сегодня","Выполнено").forEach { value ->
            val chip=TextView(this).apply {
                text=value;textSize=12f;gravity=Gravity.CENTER
                setTextColor(if(filter==value)white else muted)
                background=if(filter==value)gradient(13) else rounded(panel,13)
                setOnClickListener{filter=value;showTab("Главная")}
            }
            filters.addView(chip,LinearLayout.LayoutParams(0,dp(42),1f).apply{rightMargin=dp(6)})
        }
        content.addView(filters)
        val search=edit("⌕  Поиск по задачам","")
        content.addView(search,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})
        list=column().apply{setPadding(0,dp(13),0,0)}
        content.addView(list)
        val start=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis
        val end=start+86400000L
        val shown=tasks.filter{
            when(filter){"Сегодня"->it.due in start until end && !it.done;"Выполнено"->it.done;else->!it.done}
        }.sortedBy{it.due}
        search.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){val q=s?.toString()?.trim()?.lowercase(Locale.getDefault())?:"";list.removeAllViews();val filtered=shown.filter{it.title.lowercase(Locale.getDefault()).contains(q)||it.note.lowercase(Locale.getDefault()).contains(q)};filtered.forEach{list.addView(taskCard(it))};if(filtered.isEmpty())list.addView(label("Ничего не найдено",13f,muted,false).apply{setPadding(dp(8),dp(15),0,dp(15))})}
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        if(shown.isEmpty()) {
            list.addView(column().apply{
                gravity=Gravity.CENTER;setPadding(dp(18),dp(28),dp(18),dp(28));background=rounded(panel,18)
                addView(label(if(filter=="Выполнено")"Пока нет выполненных задач" else "Здесь пока пусто",15f,white,true))
                addView(label("Нажми «Добавить», чтобы создать первую задачу.",11f,muted,false).apply{setPadding(0,dp(7),0,0)})
            })
        } else shown.forEach{list.addView(taskCard(it))}
        content.addView(column().apply{
            setPadding(dp(15),dp(14),dp(15),dp(14));background=rounded(Color.rgb(19,23,42),16)
            addView(label("✦  Маленький совет",13f,Color.rgb(191,160,255),true))
            addView(label("Разбей большую задачу на несколько небольших — так проще начать.",11f,muted,false).apply{setPadding(0,dp(5),0,0)})
        },LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(16)})
    }

    private fun taskCard(t:TaskItem):View {
        val card=column().apply{
            setPadding(dp(14),dp(14),dp(14),dp(13))
            background=GradientDrawable().apply{setColor(panel);cornerRadius=dp(18).toFloat();setStroke(dp(1),Color.rgb(47,43,69))}
            isClickable=true;isFocusable=true
        }
        val top=row().apply{gravity=Gravity.CENTER_VERTICAL}
        top.addView(TextView(this).apply{
            text=if(t.done)"✓" else "○";textSize=17f;gravity=Gravity.CENTER
            setTextColor(if(t.done)Color.rgb(73,220,166) else purple);background=rounded(Color.rgb(39,31,61),12)
        },LinearLayout.LayoutParams(dp(36),dp(36)))
        val title=label(t.title,14f,if(t.done)muted else white,true)
        if(t.done)title.paintFlags=title.paintFlags or 16
        top.addView(title,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(10)})
        top.addView(TextView(this).apply{
            text=if(t.done)"↶" else "✓";textSize=16f;gravity=Gravity.CENTER;setTextColor(white)
            background=rounded(if(t.done)Color.rgb(48,51,72) else Color.rgb(34,86,74),12)
            setOnClickListener{setDone(t,!t.done)}
        },LinearLayout.LayoutParams(dp(38),dp(36)))
        card.addView(top)
        if(t.note.isNotBlank())card.addView(label(t.note,11f,muted,false).apply{setPadding(dp(46),dp(7),0,0)})
        val meta=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(46),dp(9),0,0)}
        meta.addView(label("◷  "+SimpleDateFormat("d MMM · HH:mm",Locale("ru")).format(Date(t.due)),10f,Color.rgb(177,158,221),false),LinearLayout.LayoutParams(0,-2,1f))
        val pc=when(t.priority){"Высокий"->Color.rgb(255,116,139);"Низкий"->Color.rgb(91,190,173);else->Color.rgb(166,145,220)}
        meta.addView(label("● "+t.priority,10f,pc,true))
        meta.addView(TextView(this).apply{text="⧉";textSize=16f;gravity=Gravity.CENTER;setTextColor(Color.rgb(190,166,235));setPadding(dp(10),0,0,0);setOnClickListener{val copy=t.copy(id=System.currentTimeMillis(),title=t.title+" (копия)",done=false);val all=load();all.add(copy);store(all);ReminderScheduler.schedule(this@MainActivity,copy);showTab("Главная");Toast.makeText(this@MainActivity,"Задача скопирована",Toast.LENGTH_SHORT).show()}})
        card.addView(meta)
        card.setOnClickListener{pulse(card);taskDialog(t)}
        card.setOnLongClickListener{AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Удалить задачу?").setMessage(t.title).setNegativeButton("Отмена",null).setPositiveButton("Удалить"){_,_->store(load().filterNot{it.id==t.id});ReminderScheduler.cancel(this,t.id);showTab(tab)}.show();true}
        return card.also{it.layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)}}
    }

    private fun taskDialog(old:TaskItem?) {
        val selected=Calendar.getInstance().apply{timeInMillis=old?.due?:selectedCalendarDate?:System.currentTimeMillis();if(old==null&&selectedCalendarDate==null)add(Calendar.HOUR_OF_DAY,1);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.also{selectedCalendarDate=null}
        val wrap=column().apply{setPadding(dp(16),dp(6),dp(16),dp(4))}
        val title=edit("Название задачи",old?.title?:"")
        val note=edit("Заметка (необязательно)",old?.note?:"")
        wrap.addView(title);wrap.addView(note,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
        val dateCard=column().apply{setPadding(dp(14),dp(13),dp(14),dp(13));background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(38,25,62),Color.rgb(20,34,61))).apply{cornerRadius=dp(18).toFloat();setStroke(dp(1),Color.rgb(91,67,133))}}
        val date=label("",14f,white,true)
        val time=label("",12f,Color.rgb(195,174,238),false).apply{setPadding(0,dp(5),0,0)}
        fun updateDate(){date.text=SimpleDateFormat("EEEE, d MMMM yyyy",Locale("ru")).format(selected.time).replaceFirstChar{it.uppercase()};time.text="◷  "+SimpleDateFormat("HH:mm",Locale("ru")).format(selected.time)}
        updateDate();dateCard.addView(date);dateCard.addView(time)
        val pick=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(12),0,0)}
        pick.addView(action("▦  Дата"){showPrettyDatePicker(selected){updateDate() }},LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(6)})
        pick.addView(action("◷  Время"){showPrettyTimePicker(selected){updateDate()}},LinearLayout.LayoutParams(0,-2,1f))
        dateCard.addView(pick)
        val presets=row().apply{gravity=Gravity.CENTER;setPadding(0,dp(9),0,0)}
        listOf("Сегодня" to 0,"Завтра" to 1,"Через неделю" to 7).forEach{p->presets.addView(action(p.first){selected.add(Calendar.DAY_OF_YEAR,p.second);updateDate()},LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(4)})}
        dateCard.addView(presets);wrap.addView(dateCard,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(14)})
        var priority=old?.priority?:"Обычный"
        val options=arrayOf("Низкий","Обычный","Высокий")
        val row=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(12),0,0)}
        row.addView(label("Приоритет",12f,muted,true),LinearLayout.LayoutParams(0,-2,1f))
        val spinner=Spinner(this).apply{
            adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,options)
            setSelection(options.indexOf(priority).coerceAtLeast(0))
            onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
                override fun onNothingSelected(p:AdapterView<*>?){}
                override fun onItemSelected(p:AdapterView<*>?,v:View?,pos:Int,id:Long){priority=options[pos]}
            }
        }
        row.addView(spinner);wrap.addView(row)
        val dialog=AlertDialog.Builder(this,AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle(if(old==null)"Новая задача" else "Изменить задачу").setView(wrap)
            .setNegativeButton("Отмена",null).setPositiveButton(if(old==null)"Создать" else "Сохранить",null).create()
        dialog.setOnShowListener{
            dialog.getButton(-1).setTextColor(purple);dialog.getButton(-2).setTextColor(muted)
            dialog.getButton(-1).setOnClickListener{
                val name=title.text.toString().trim()
                if(name.isEmpty()){title.error="Введи название";return@setOnClickListener}
                val item=TaskItem(old?.id?:System.currentTimeMillis(),name,note.text.toString().trim(),selected.timeInMillis,old?.done?:false,priority)
                val all=load();val i=all.indexOfFirst{it.id==item.id}
                if(i<0)all.add(item) else all[i]=item
                store(all);ReminderScheduler.cancel(this,item.id);ReminderScheduler.schedule(this,item)
                dialog.dismiss();showTab(tab);Toast.makeText(this,"Задача сохранена",Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun calendarScreen() {
        brand();content.addView(label("Календарь",29f,white,true).apply{setPadding(0,dp(28),0,dp(16))})
        val head=row().apply{gravity=Gravity.CENTER_VERTICAL}
        head.addView(action("‹"){month.add(Calendar.MONTH,-1);showTab("Календарь")})
        head.addView(label(SimpleDateFormat("LLLL yyyy",Locale("ru")).format(month.time).replaceFirstChar{it.uppercase()},16f,white,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,-2,1f))
        head.addView(action("›"){month.add(Calendar.MONTH,1);showTab("Календарь")})
        content.addView(head)
        val grid=android.widget.GridLayout(this).apply{columnCount=7;setPadding(0,dp(14),0,0)}
        listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach{grid.addView(label(it,10f,muted,true).apply{gravity=Gravity.CENTER},cellParams(34))}
        val first=month.clone() as Calendar;first.set(Calendar.DAY_OF_MONTH,1)
        repeat((first.get(Calendar.DAY_OF_WEEK)+5)%7){grid.addView(View(this),cellParams(44))}
        val all=load()
        for(day in 1..first.getActualMaximum(Calendar.DAY_OF_MONTH)){
            val d=first.clone() as Calendar;d.set(Calendar.DAY_OF_MONTH,day)
            val has=all.any{val c=Calendar.getInstance().apply{timeInMillis=it.due};c.get(Calendar.YEAR)==d.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==d.get(Calendar.DAY_OF_YEAR)} || getDateNote(dayKey(d.timeInMillis)).isNotBlank()
            val today=Calendar.getInstance().let{it.get(Calendar.YEAR)==d.get(Calendar.YEAR)&&it.get(Calendar.DAY_OF_YEAR)==d.get(Calendar.DAY_OF_YEAR)}
            val v=TextView(this).apply{
                text=day.toString();gravity=Gravity.CENTER;textSize=13f;setTextColor(if(today)white else muted)
                background=when{today->gradient(12);has->rounded(Color.rgb(44,32,67),12);else->rounded(Color.TRANSPARENT,12)}
                setOnClickListener{
                    val matches=all.filter{val c=Calendar.getInstance().apply{timeInMillis=it.due};c.get(Calendar.YEAR)==d.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==d.get(Calendar.DAY_OF_YEAR)}
                    val key=dayKey(d.timeInMillis)
                    val noteInput=edit("Заметка или событие на эту дату",getDateNote(key))
                    val box=column().apply{setPadding(dp(16),dp(8),dp(16),dp(4));addView(label("Задач: ${matches.size}",12f,Color.rgb(190,166,235),true));addView(noteInput,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})}
                    AlertDialog.Builder(this@MainActivity,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle(day.toString()+" "+SimpleDateFormat("LLLL",Locale("ru")).format(d.time))
                        .setView(box).setNegativeButton("Закрыть",null)
                        .setNeutralButton("＋ Задача"){_,_->selectedCalendarDate=d.timeInMillis;taskDialog(null)}
                        .setPositiveButton("Сохранить заметку"){_,_->saveDateNote(key,noteInput.text.toString());showTab("Календарь");Toast.makeText(this@MainActivity,"Заметка сохранена",Toast.LENGTH_SHORT).show()}.show()
                }
            }
            grid.addView(v,cellParams(44))
        }
        content.addView(grid)
        content.addView(label("Фиолетовые отметки показывают дни с задачами.",11f,muted,false).apply{setPadding(0,dp(12),0,0)})
    }

    private fun stats() {
        brand();content.addView(label("Статистика",29f,white,true).apply{setPadding(0,dp(28),0,dp(17))})
        val all=load();val done=all.count{it.done};val active=all.size-done;val percent=if(all.isEmpty())0 else done*100/all.size
        listOf(Triple("Всего задач",all.size.toString(),purple),Triple("Выполнено",done.toString(),Color.rgb(64,207,159)),Triple("В процессе",active.toString(),blue),Triple("Эффективность",percent.toString()+"%",Color.rgb(224,172,92))).chunked(2).forEach{pair->
            val line=row()
            pair.forEach{item->
                val box=column().apply{setPadding(dp(15),dp(17),dp(15),dp(17));background=rounded(panel,18)
                    addView(label(item.first,11f,muted,true));addView(label(item.second,27f,item.third,true).apply{setPadding(0,dp(7),0,0)})}
                line.addView(box,LinearLayout.LayoutParams(0,dp(100),1f).apply{rightMargin=dp(8);bottomMargin=dp(8)})
            };content.addView(line)
        }
        content.addView(label("Прогресс выполнения",14f,white,true).apply{setPadding(0,dp(18),0,dp(12))})
        content.addView(ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progress=percent;progressTintList=android.content.res.ColorStateList.valueOf(purple)},LinearLayout.LayoutParams(-1,dp(9)))
        content.addView(label(done.toString()+" из "+all.size+" задач завершено",11f,muted,false).apply{setPadding(0,dp(9),0,0)})
    }

    private fun settings() {
        brand();content.addView(label("Настройки",29f,white,true).apply{setPadding(0,dp(28),0,dp(17))})
        listOf("Уведомления" to "Напоминания о задачах","Оформление" to "Тёмная тема · фиолетовый и синий","Хранение" to "Задачи хранятся на устройстве","О приложении" to "Recordatorio · версия 1.1").forEach{p->
            content.addView(column().apply{setPadding(dp(14),dp(14),dp(14),dp(14));background=rounded(panel,16)
                addView(label(p.first,13f,white,true));addView(label(p.second,10f,muted,false).apply{setPadding(0,dp(4),0,0)})},
                LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
        }
        content.addView(action("Экспортировать задачи"){
            val txt=load().joinToString("\n\n"){t->(if(t.done)"[x] " else "[ ] ")+t.title+"\n"+SimpleDateFormat("dd.MM.yyyy HH:mm",Locale("ru")).format(Date(t.due))+"\n"+t.note}
            val intent=Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_TEXT,if(txt.isBlank())"Список задач пуст." else txt)}
            startActivity(Intent.createChooser(intent,"Экспорт задач"))
        })
    }

    private fun drawNav() {
        nav.removeAllViews()
        listOf("Главная" to "⌂","Календарь" to "▦","Статистика" to "◷","Настройки" to "⚙").forEach{p->
            val active=tab==p.first
            val item=column().apply{
                gravity=Gravity.CENTER;setPadding(dp(4),dp(3),dp(4),dp(3))
                background=if(active)rounded(Color.rgb(38,27,65),14) else rounded(Color.TRANSPARENT,14)
                isClickable=true;isFocusable=true
                setOnClickListener{pulse(this);showTab(p.first)}
            }
            item.addView(label(p.second,20f,if(active)purple else muted,true).apply{gravity=Gravity.CENTER})
            item.addView(label(p.first,9f,if(active)white else muted,active).apply{gravity=Gravity.CENTER;setPadding(0,dp(2),0,0)})
            if(active)item.addView(View(this).apply{background=rounded(purple,3)},LinearLayout.LayoutParams(dp(18),dp(3)).apply{topMargin=dp(3)})
            nav.addView(item,LinearLayout.LayoutParams(0,dp(54),1f).apply{leftMargin=dp(3);rightMargin=dp(3)})
        }
    }

    private fun showPrettyDatePicker(target:Calendar,onDone:()->Unit){
        // Use the platform date dialog without touching its internal CalendarView.
        // Some Android 14 vendor builds crash when CalendarView is recolored directly.
        val picker = DatePickerDialog(
            this,
            { _, year, monthOfYear, dayOfMonth ->
                target.set(Calendar.YEAR, year)
                target.set(Calendar.MONTH, monthOfYear)
                target.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                onDone()
            },
            target.get(Calendar.YEAR),
            target.get(Calendar.MONTH),
            target.get(Calendar.DAY_OF_MONTH)
        )
        picker.setOnShowListener {
            picker.window?.setBackgroundDrawable(rounded(Color.rgb(19,20,34), 20))
            picker.getButton(DatePickerDialog.BUTTON_POSITIVE)?.setTextColor(purple)
            picker.getButton(DatePickerDialog.BUTTON_NEGATIVE)?.setTextColor(muted)
        }
        picker.show()
    }
    private fun showPrettyTimePicker(target:Calendar,onDone:()->Unit){
        val box=column().apply{setPadding(dp(18),dp(12),dp(18),dp(8));background=rounded(Color.rgb(19,20,34),20)}
        val hour=NumberPicker(this).apply{minValue=0;maxValue=23;value=target.get(Calendar.HOUR_OF_DAY);setFormatter{String.format("%02d",it)};wrapSelectorWheel=true}
        val minute=NumberPicker(this).apply{minValue=0;maxValue=59;value=target.get(Calendar.MINUTE);setFormatter{String.format("%02d",it)};wrapSelectorWheel=true}
        val pair=row().apply{gravity=Gravity.CENTER;addView(hour,LinearLayout.LayoutParams(dp(82),dp(130)));addView(label(":",28f,white,true).apply{gravity=Gravity.CENTER});addView(minute,LinearLayout.LayoutParams(dp(82),dp(130)))}
        box.addView(label("Выбери время",15f,white,true).apply{gravity=Gravity.CENTER});box.addView(pair)
        val dialog=AlertDialog.Builder(this).setView(box).setNegativeButton("Отмена",null).setPositiveButton("Готово",null).create()
        dialog.setOnShowListener{dialog.window?.setBackgroundDrawable(rounded(Color.rgb(19,20,34),22));dialog.getButton(-1).setTextColor(purple);dialog.getButton(-2).setTextColor(muted);dialog.getButton(-1).setOnClickListener{target.set(Calendar.HOUR_OF_DAY,hour.value);target.set(Calendar.MINUTE,minute.value);onDone();dialog.dismiss()}}
        dialog.show()
    }
    private fun dayKey(time:Long)=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(time))
    private fun getDateNote(key:String)=getSharedPreferences("calendar_notes",0).getString(key,"")?:""
    private fun saveDateNote(key:String,value:String){getSharedPreferences("calendar_notes",0).edit().putString(key,value.trim()).apply()}
    private fun setDone(t:TaskItem,done:Boolean){val all=load();val i=all.indexOfFirst{it.id==t.id};if(i>=0){all[i]=t.copy(done=done);store(all);if(done)ReminderScheduler.cancel(this,t.id)else ReminderScheduler.schedule(this,all[i]);showTab(tab)}}
    private fun load():MutableList<TaskItem>{
        val a=JSONArray(getSharedPreferences("recordatorio",Context.MODE_PRIVATE).getString("tasks","[]")?:"[]")
        val out=mutableListOf<TaskItem>();for(i in 0 until a.length()){val o=a.optJSONObject(i)?:continue;out.add(TaskItem(o.optLong("id"),o.optString("title"),o.optString("note"),o.optLong("due"),o.optBoolean("done"),o.optString("priority","Обычный")))};return out
    }
    private fun store(tasks:List<TaskItem>){val a=JSONArray();tasks.forEach{a.put(JSONObject().put("id",it.id).put("title",it.title).put("note",it.note).put("due",it.due).put("done",it.done).put("priority",it.priority))};getSharedPreferences("recordatorio",Context.MODE_PRIVATE).edit().putString("tasks",a.toString()).apply()}
    private fun edit(h:String,v:String)=EditText(this).apply{hint=h;setText(v);setTextColor(white);setHintTextColor(muted);textSize=14f;setSingleLine(h.startsWith("Название"));setPadding(dp(12),dp(11),dp(12),dp(11));background=GradientDrawable().apply{setColor(Color.rgb(29,30,47));cornerRadius=dp(12).toFloat();setStroke(dp(1),Color.rgb(65,54,91))}}
    private fun action(text:String,fn:()->Unit)=TextView(this).apply{text.let{this.text=it};textSize=12f;gravity=Gravity.CENTER;setTextColor(white);typeface=Typeface.DEFAULT_BOLD;setPadding(dp(13),dp(11),dp(13),dp(11));background=gradient(14);isClickable=true;setOnClickListener{pulse(this);fn()}}
    private fun pulse(v:View){v.animate().cancel();v.scaleX=.96f;v.scaleY=.96f;v.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(AccelerateDecelerateInterpolator()).start();val d=v.background;if(d is GradientDrawable){d.setStroke(dp(2),purple);v.postDelayed({d.setStroke(dp(1),Color.rgb(48,43,69))},350)}}
    private fun cellParams(h:Int)=android.widget.GridLayout.LayoutParams().apply{width=0;height=dp(h);columnSpec=android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED,1f);setMargins(dp(2),dp(2),dp(2),dp(2))}
    private fun row()=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    private fun label(s:String,size:Float,c:Int,b:Boolean)=TextView(this).apply{text=s;textSize=size;setTextColor(c);if(b)typeface=Typeface.create("sans-serif",Typeface.BOLD)}
    private fun rounded(c:Int,r:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
    private fun gradient(r:Int)=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(104,49,184),Color.rgb(38,65,143))).apply{cornerRadius=dp(r).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}

object ReminderScheduler {
    fun schedule(context:Context,task:TaskItem){if(task.done||task.due<=System.currentTimeMillis())return
        val i=Intent(context,ReminderReceiver::class.java).putExtra("id",task.id).putExtra("title",task.title).putExtra("note",task.note)
        val p=PendingIntent.getBroadcast(context,task.id.hashCode(),i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val a=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if(Build.VERSION.SDK_INT>=23)a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,task.due,p)else a.set(AlarmManager.RTC_WAKEUP,task.due,p)
    }
    fun cancel(context:Context,id:Long){val i=Intent(context,ReminderReceiver::class.java);val p=PendingIntent.getBroadcast(context,id.hashCode(),i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(p)}
}