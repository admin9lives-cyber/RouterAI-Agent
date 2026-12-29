package ru.example.hypercalendar
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*
class WidgetConfigActivity:Activity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setResult(RESULT_CANCELED);val id=intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)?:AppWidgetManager.INVALID_APPWIDGET_ID;if(id==AppWidgetManager.INVALID_APPWIDGET_ID){finish();return}
val old=WidgetPrefs.get(this,id);val root=LinearLayout(this).apply{orientation=1;setPadding(24,20,24,20)}
fun label(t:String){root.addView(TextView(this).apply{text=t;textSize=15f})}
label("Прозрачность фона");val alpha=SeekBar(this).apply{max=100;progress=old.alpha};root.addView(alpha)
label("Размер шрифта");val size=SeekBar(this).apply{max=16;progress=old.size-8};root.addView(size)
val colors=listOf(0xFFFF7777.toInt(),0xFFE53935.toInt(),0xFFFF9800.toInt(),0xFF9C27B0.toInt(),0xFF2196F3.toInt(),0xFF35C759.toInt());val names=listOf("Светло-красный","Красный","Оранжевый","Фиолетовый","Синий","Зелёный")
fun spinner(t:String,index:Int):Spinner{label(t);val x=Spinner(this);x.adapter=ArrayAdapter(this@WidgetConfigActivity,android.R.layout.simple_spinner_dropdown_item,names);x.setSelection(index.coerceAtLeast(0));root.addView(x);return x}
val weekend=spinner("Цвет выходных",colors.indexOf(old.weekend));val today=spinner("Цвет текущего дня",colors.indexOf(old.today))
val tc=listOf(0xFF202124.toInt(),0xFFFFFFFF.toInt(),0xFF777777.toInt(),0xFF1565C0.toInt());label("Цвет текста");val text=Spinner(this).apply{adapter=ArrayAdapter(this@WidgetConfigActivity,android.R.layout.simple_spinner_dropdown_item,listOf("Тёмный","Белый","Серый","Синий"));setSelection(tc.indexOf(old.text).coerceAtLeast(0));root.addView(this)}
val adjacent=CheckBox(this).apply{this.text="Показывать соседние месяцы";isChecked=old.adjacent};val dots=CheckBox(this).apply{this.text="Показывать точки событий";isChecked=old.dots};root.addView(adjacent);root.addView(dots)
root.addView(Button(this).apply{this.text="Разрешить точное обновление";setOnClickListener{try{startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))}catch(_:Exception){}}})
root.addView(Button(this).apply{this.text="Сохранить";setOnClickListener{WidgetPrefs.put(this@WidgetConfigActivity,id,WidgetSettings(alpha.progress,size.progress+8,colors[weekend.selectedItemPosition],colors[today.selectedItemPosition],tc[text.selectedItemPosition],adjacent.isChecked,dots.isChecked));CalendarWidgetProvider.render(this@WidgetConfigActivity,AppWidgetManager.getInstance(this@WidgetConfigActivity),id);MidnightScheduler.schedule(this@WidgetConfigActivity);setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish()}})
setContentView(ScrollView(this).apply{addView(root)})}}