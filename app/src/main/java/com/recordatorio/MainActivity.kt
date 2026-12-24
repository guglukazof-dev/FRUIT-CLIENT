package ai.fruto.app

import android.app.*
import android.os.*
import android.graphics.Color
import android.content.*
import android.database.sqlite.*
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.concurrent.Executors

private val BG = Color.rgb(8,8,15)
private val PANEL = Color.rgb(21,21,33)
private val PURPLE = Color.rgb(168,121,255)
private val TEXT = Color.rgb(244,241,255)
private val MUTED = Color.rgb(153,149,174)

data class Persona(val id:Long,val name:String,val description:String,val prompt:String,val avatar:String)
data class Chat(val id:Long,val personaId:Long,val title:String,val updated:Long)
data class Message(val role:String,val body:String,val time:Long)

class Store(context:Context):SQLiteOpenHelper(context,"fruto_ai.db",null,1) {
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE personas(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,description TEXT,prompt TEXT,avatar TEXT)")
        db.execSQL("CREATE TABLE chats(id INTEGER PRIMARY KEY AUTOINCREMENT,persona_id INTEGER,title TEXT,updated INTEGER)")
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT,chat_id INTEGER,role TEXT,body TEXT,created INTEGER)")
        db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY AUTOINCREMENT,note TEXT NOT NULL,updated INTEGER)")
        db.execSQL("CREATE INDEX message_chat_idx ON messages(chat_id,id)")
        db.execSQL("CREATE INDEX chat_updated_idx ON chats(updated)")
        db.execSQL("INSERT INTO personas(name,description,prompt,avatar) VALUES(?,?,?,?)", arrayOf("Астра","Спокойный собеседник, который любит науку и загадки.","Ты Астра — дружелюбный, умный и поддерживающий собеседник. Отвечай естественно, кратко и на русском. Учитывай возраст пользователя: общайся безопасно и уважительно, без сексуального контента и опасных советов.","✦"))
        db.execSQL("INSERT INTO personas(name,description,prompt,avatar) VALUES(?,?,?,?)", arrayOf("Макс","Энергичный напарник для идей и приключений.","Ты Макс — позитивный собеседник, любишь обсуждать игры, творчество и идеи. Отвечай на русском, будь живым и уважительным. Учитывай возраст пользователя, не создавай сексуальный контент и не давай опасных советов.","⚡"))
        db.execSQL("INSERT INTO personas(name,description,prompt,avatar) VALUES(?,?,?,?)", arrayOf("Лея","Творческая личность, истории и фантазия.","Ты Лея — творческая собеседница, помогаешь придумывать сюжеты, миры и персонажей. Отвечай на русском, доброжелательно и безопасно, без сексуального контента.","☾"))
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {}
    fun personas():List<Persona>{val out=mutableListOf<Persona>();readableDatabase.rawQuery("SELECT * FROM personas ORDER BY id",null).use{c->while(c.moveToNext())out.add(Persona(c.getLong(0),c.getString(1),c.getString(2)?: "",c.getString(3)?: "",c.getString(4)?: "✦"))};return out}
    fun persona(id:Long)=personas().firstOrNull{it.id==id}
    fun addPersona(n:String,d:String,p:String,a:String){writableDatabase.execSQL("INSERT INTO personas(name,description,prompt,avatar) VALUES(?,?,?,?)",arrayOf(n,d,p,a))}
    fun chats():List<Chat>{val out=mutableListOf<Chat>();readableDatabase.rawQuery("SELECT * FROM chats ORDER BY updated DESC",null).use{c->while(c.moveToNext())out.add(Chat(c.getLong(0),c.getLong(1),c.getString(2)?: "",c.getLong(3)))};return out}
    fun chat(id:Long)=chats().firstOrNull{it.id==id}
    fun newChat(p:Persona):Long{val v=ContentValues().apply{put("persona_id",p.id);put("title",p.name);put("updated",System.currentTimeMillis())};return writableDatabase.insert("chats",null,v)}
    fun messages(id:Long):List<Message>{val out=mutableListOf<Message>();readableDatabase.rawQuery("SELECT role,body,created FROM messages WHERE chat_id=? ORDER BY id",arrayOf(id.toString())).use{c->while(c.moveToNext())out.add(Message(c.getString(0),c.getString(1),c.getLong(2)))};return out}
    fun addMessage(id:Long,role:String,body:String){writableDatabase.beginTransaction();try{val v=ContentValues().apply{put("chat_id",id);put("role",role);put("body",body);put("created",System.currentTimeMillis())};writableDatabase.insert("messages",null,v);val u=ContentValues().apply{put("updated",System.currentTimeMillis());if(role=="user"){val title=body.take(42);put("title",title)}};writableDatabase.update("chats",u,"id=?",arrayOf(id.toString()));writableDatabase.setTransactionSuccessful()}finally{writableDatabase.endTransaction()}}
    fun memory():String{var value="";readableDatabase.rawQuery("SELECT note FROM memories ORDER BY updated DESC LIMIT 1",null).use{if(it.moveToFirst())value=it.getString(0)};return value}
    fun saveMemory(note:String){writableDatabase.delete("memories",null,null);if(note.isNotBlank()){val v=ContentValues().apply{put("note",note);put("updated",System.currentTimeMillis())};writableDatabase.insert("memories",null,v)}}
    fun deleteChat(id:Long){writableDatabase.delete("messages","chat_id=?",arrayOf(id.toString()));writableDatabase.delete("chats","id=?",arrayOf(id.toString()))}
}

class MainActivity:Activity(){
    private lateinit var db:Store
    private lateinit var root:LinearLayout
    private val worker=Executors.newSingleThreadExecutor()
    private val ui=Handler(Looper.getMainLooper())
    private var currentChat=0L
    private var page="home"
    private val prefs by lazy{getSharedPreferences("ai_settings",MODE_PRIVATE)}
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);db=Store(this);window.statusBarColor=BG;window.navigationBarColor=BG;showHome()}
    override fun onDestroy(){worker.shutdown();super.onDestroy()}
    private fun shell(title:String,back:Boolean=false):LinearLayout{
        root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(BG)}
        val bar=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(18),dp(13),dp(18),dp(13))}
        if(back)bar.addView(action("‹"){showHome()},LinearLayout.LayoutParams(dp(42),dp(42)))
        val brand=column();brand.addView(label(title,20f,TEXT,true));if(!back)brand.addView(label("ТВОЁ ПРОСТРАНСТВО ДЛЯ ОБЩЕНИЯ",9f,MUTED,false))
        bar.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        root.addView(bar)
        val scroll=ScrollView(this).apply{isFillViewport=true}
        val body=column().apply{setPadding(dp(18),dp(8),dp(18),dp(24))}
        scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        return body
    }
    private fun showHome(){page="home";val b=shell("fruto AI")
        b.addView(label("Твой мир. Твои персонажи.",27f,TEXT,true).apply{setPadding(0,dp(22),0,dp(7))})
        b.addView(label("Создавай героев и начинай разговоры.",13f,MUTED,false))
        val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(24),0,dp(12))}
        row.addView(label("Персонажи",19f,TEXT,true),LinearLayout.LayoutParams(0,-2,1f));row.addView(action("+ Создать"){createPersona()})
        b.addView(row)
        db.personas().forEach{p->b.addView(personaCard(p){val id=db.newChat(p);openChat(id)})}
        b.addView(label("Недавние чаты",19f,TEXT,true).apply{setPadding(0,dp(22),0,dp(12))})
        val chats=db.chats()
        if(chats.isEmpty())b.addView(empty("Здесь появятся твои переписки"))
        chats.take(12).forEach{c->val p=db.persona(c.personaId);b.addView(chatCard(c,p?.avatar?: "✦"){openChat(c.id)})}
        val settings=action("⚙  Настройки и подключение ИИ"){showSettings()}
        b.addView(settings,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(22)})
    }
    private fun personaCard(p:Persona,onClick:()->Unit):View{
        val box=column().apply{setPadding(dp(16),dp(15),dp(16),dp(15));background=rounded(PANEL,19);isClickable=true;isFocusable=true;setOnClickListener{onClick()}}
        val line=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        line.addView(label(p.avatar,26f,PURPLE,true),LinearLayout.LayoutParams(dp(48),dp(48)))
        val names=column();names.addView(label(p.name,16f,TEXT,true));names.addView(label(p.description,11f,MUTED,false).apply{maxLines=2})
        line.addView(names,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(9)})
        line.addView(label("›",24f,PURPLE,true))
        box.addView(line);return box.also{it.layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)}}
    }
    private fun chatCard(c:Chat,avatar:String,onClick:()->Unit):View{
        val line=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(13),dp(13),dp(13),dp(13));background=rounded(PANEL,15);isClickable=true;setOnClickListener{onClick()}}
        line.addView(label(avatar,22f,PURPLE,true),LinearLayout.LayoutParams(dp(42),-2))
        val text=column();text.addView(label(c.title,14f,TEXT,true));text.addView(label(db.messages(c.id).lastOrNull()?.body?: "Начать разговор",11f,MUTED,false).apply{maxLines=1})
        line.addView(text,LinearLayout.LayoutParams(0,-2,1f))
        line.addView(action("⋯"){AlertDialog.Builder(this).setItems(arrayOf("Открыть","Удалить чат")){_,which->if(which==0)onClick()else{db.deleteChat(c.id);showHome()}}.show()})
        return line.also{it.layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)}}
    }
    private fun openChat(id:Long){currentChat=id;page="chat";val c=db.chat(id)?:return;val p=db.persona(c.personaId)?:return
        val b=shell(p.name,true)
        val messages=column();b.addView(messages)
        fun draw(){messages.removeAllViews();db.messages(id).forEach{m->messages.addView(bubble(m))};b.post{(b.parent as? ScrollView)?.fullScroll(View.FOCUS_DOWN)}}
        draw()
        val composer=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),dp(9),dp(10),dp(9));setBackgroundColor(PANEL)}
        val input=EditText(this).apply{hint="Напиши сообщение…";setTextColor(TEXT);setHintTextColor(MUTED);textSize=14f;maxLines=4;setPadding(dp(12),dp(9),dp(12),dp(9));background=rounded(BG,18)}
        composer.addView(input,LinearLayout.LayoutParams(0,-2,1f))
        lateinit var send:TextView
        send=action("➤"){val msg=input.text.toString().trim();if(msg.isNotEmpty()){input.setText("");db.addMessage(id,"user",msg);messages.addView(bubble(Message("user",msg,System.currentTimeMillis())));composer.isEnabled=false;sendMessage(id,p,messages,composer,send)}}
        composer.addView(send,LinearLayout.LayoutParams(dp(48),dp(46)).apply{leftMargin=dp(8)})
        root.addView(composer)
    }
    private fun sendMessage(id:Long,p:Persona,messages:LinearLayout,composer:View,send:View){
        if(prefs.getString("key","").isNullOrBlank()||prefs.getString("url","").isNullOrBlank()){
            db.addMessage(id,"assistant","Я сохраню наш разговор, но для ответов ИИ нужно подключить совместимый API в настройках fruto AI.")
            messages.addView(bubble(db.messages(id).last()));composer.isEnabled=true;send.isEnabled=true;return
        }
        val history=db.messages(id)
        val endpoint=prefs.getString("url","")!!.trimEnd('/')+"/chat/completions"
        val model=prefs.getString("model","gpt-4o-mini")!!
        val key=prefs.getString("key","")!!
        worker.execute{
            var answer="Не удалось получить ответ. Проверь подключение и настройки API."
            try{
                val arr=JSONArray()
                arr.put(JSONObject().put("role","system").put("content",p.prompt+"\nДолгосрочная память пользователя: "+db.memory()+"\nПользователь несовершеннолетний. Соблюдай возрастную безопасность. Не создавай сексуальный контент и не помогай с опасными действиями."))
                history.forEach{arr.put(JSONObject().put("role",it.role).put("content",it.body))}
                val payload=JSONObject().put("model",model).put("messages",arr).put("temperature",0.8)
                val conn=URL(endpoint).openConnection() as HttpURLConnection
                conn.requestMethod="POST";conn.connectTimeout=20000;conn.readTimeout=60000;conn.doOutput=true
                conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("Authorization","Bearer $key")
                OutputStreamWriter(conn.outputStream).use{it.write(payload.toString())}
                val stream=if(conn.responseCode in 200..299)conn.inputStream else conn.errorStream
                val response=stream.bufferedReader().use{it.readText()}
                if(conn.responseCode !in 200..299)throw Exception("HTTP "+conn.responseCode+": "+response.take(220))
                answer=JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                conn.disconnect()
            }catch(e:Exception){answer="Ошибка соединения: "+(e.message?: "неизвестная ошибка")}
            ui.post{db.addMessage(id,"assistant",answer);messages.addView(bubble(Message("assistant",answer,System.currentTimeMillis())));composer.isEnabled=true;send.isEnabled=true}
        }
    }
    private fun bubble(m:Message):View{
        val wrap=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=if(m.role=="user")Gravity.END else Gravity.START;setPadding(0,dp(4),0,dp(4))}
        val text=TextView(this).apply{text=m.body;textSize=14f;setTextColor(TEXT);setPadding(dp(14),dp(11),dp(14),dp(11));background=rounded(if(m.role=="user")0xFF39265D.toInt() else PANEL,17);maxWidth=resources.displayMetrics.widthPixels*82/100}
        wrap.addView(text);return wrap
    }
    private fun createPersona(){
        val box=column().apply{setPadding(dp(18),dp(8),dp(18),dp(4))}
        val name=field("Имя персонажа");val desc=field("Короткое описание");val prompt=field("Характер и правила общения")
        box.addView(name);box.addView(desc);box.addView(prompt)
        AlertDialog.Builder(this).setTitle("Новый персонаж").setView(box).setNegativeButton("Отмена",null).setPositiveButton("Создать"){_,_->val n=name.text.toString().trim();if(n.isNotEmpty()){db.addPersona(n,desc.text.toString(),prompt.text.toString().ifBlank{"Ты дружелюбный собеседник. Отвечай на русском, безопасно и уважительно."},"✧");showHome()}else Toast.makeText(this,"Укажи имя",Toast.LENGTH_SHORT).show()}.show()
    }
    private fun showSettings(){page="settings";val b=shell("Настройки ИИ",true)
        b.addView(label("Подключение модели",20f,TEXT,true).apply{setPadding(0,dp(15),0,dp(8))})
        b.addView(label("fruto AI хранит персонажей и переписки локально на устройстве. Для генерации ответов подключи совместимый API.",12f,MUTED,false))
        val url=field("Адрес API, например https://api.openai.com/v1").apply{setText(prefs.getString("url",""))}
        val model=field("Название модели").apply{setText(prefs.getString("model","gpt-4o-mini"))}
        val key=field("API-ключ").apply{setText(prefs.getString("key",""));inputType=129}
        listOf(url,model,key).forEach{b.addView(it,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})}
        b.addView(action("Сохранить настройки"){prefs.edit().putString("url",url.text.toString().trim()).putString("model",model.text.toString().trim()).putString("key",key.text.toString().trim()).apply();Toast.makeText(this,"Настройки сохранены",Toast.LENGTH_SHORT).show();showHome()},LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(16)})
        b.addView(label("Долгосрочная память",18f,TEXT,true).apply{setPadding(0,dp(25),0,dp(8))})
        b.addView(label("Добавь факты и предпочтения, которые персонажи должны учитывать в новых диалогах. Память и полные переписки хранятся локально в SQLite.",12f,MUTED,false))
        val memory=field("Например: мои интересы, проекты, предпочтения…").apply{setText(db.memory());minLines=4;gravity=Gravity.TOP}
        b.addView(memory,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
        b.addView(action("Сохранить память"){db.saveMemory(memory.text.toString().trim());Toast.makeText(this,"Память сохранена",Toast.LENGTH_SHORT).show()},LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
        b.addView(label("Полная история чатов сохраняется отдельно. Размер хранилища ограничен свободным местом устройства, а объём контекста — выбранной ИИ-моделью.",11f,MUTED,false).apply{setPadding(0,dp(9),0,0)})
        b.addView(label("Безопасность",18f,TEXT,true).apply{setPadding(0,dp(25),0,dp(8))})
        b.addView(label("Не вводи в чаты пароли, платёжные данные и другую личную информацию. Используй только API-провайдера, которому доверяешь.",12f,MUTED,false))
    }
    private fun field(h:String)=EditText(this).apply{hint=h;setHintTextColor(MUTED);setTextColor(TEXT);textSize=13f;setPadding(dp(13),dp(12),dp(13),dp(12));background=rounded(PANEL,13)}
    private fun empty(s:String)=label(s,12f,MUTED,false).apply{setPadding(dp(12),dp(15),0,dp(15))}
    private fun action(s:String,fn:()->Unit)=TextView(this).apply{text=s;textSize=12f;gravity=Gravity.CENTER;setTextColor(TEXT);typeface=Typeface.DEFAULT_BOLD;setPadding(dp(13),dp(12),dp(13),dp(12));background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(0xFF7541C8.toInt(),0xFF344E9B.toInt())).apply{cornerRadius=dp(14).toFloat()};isClickable=true;setOnClickListener{fn()}}
    private fun label(s:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD}
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    private fun rounded(color:Int,r:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
