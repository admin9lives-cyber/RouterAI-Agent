package ru.example.hypercalendar
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.os.Build
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import android.widget.*
class WidgetConfigActivity:Activity(){
 private var imageUri=""
 private var widgetId=AppWidgetManager.INVALID_APPWIDGET_ID
 private lateinit var imageStatus:TextView
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setResult(RESULT_CANCELED);widgetId=intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)?:AppWidgetManager.INVALID_APPWIDGET_ID;if(widgetId==AppWidgetManager.INVALID_APPWIDGET_ID){finish();return}
 val old=WidgetPrefs.get(this,widgetId);imageUri=old.imageUri
 val root=LinearLayout(this).apply{orientation=1;setPadding(24,20,24,20)}
 fun label(t:String){root.addView(TextView(this).apply{text=t;textSize=15f})}
 fun seek(title:String,value:Int,onValue:(Int)->Unit):SeekBar{label(title);val bar=SeekBar(this).apply{max=100;progress=value};bar.setOnSeekBarChangeListener(object:android.widget.SeekBar.OnSeekBarChangeListener{override fun onProgressChanged(b:SeekBar?,p:Int,u:Boolean){onValue(p)};override fun onStartTrackingTouch(b:SeekBar?){};override fun onStopTrackingTouch(b:SeekBar?){}});root.addView(bar);return bar}
 val alpha=seek("Прозрачность цветного фона",old.alpha){}
 val imageAlpha=seek("Прозрачность картинки",old.imageAlpha){}
 val size=SeekBar(this).apply{max=16;progress=old.size-8};label("Размер шрифта");root.addView(size)
 val colors=listOf(0xFFFFFFFF.toInt(),0xFFF2F2F2.toInt(),0xFF202124.toInt(),0xFF263238.toInt(),0xFFFFE0B2.toInt(),0xFFDCEBFF.toInt(),0xFFE1F5E8.toInt(),0xFFFFDDE5.toInt(),0xFFB3E5FC.toInt(),0xFFB39DDB.toInt())
 val names=listOf("Белый","Светло-серый","Тёмный","Графит","Персиковый","Голубой","Мятный","Розовый","Небесный","Лавандовый")
 fun spinner(t:String,options:List<String>,index:Int):Spinner{label(t);val x=Spinner(this);x.adapter=ArrayAdapter(this@WidgetConfigActivity,android.R.layout.simple_spinner_dropdown_item,options);x.setSelection(index.coerceAtLeast(0));root.addView(x);return x}
 val bg=spinner("Цвет фона",names,colors.indexOf(old.background))
 val colors2=listOf(0xFFFF7777.toInt(),0xFFE53935.toInt(),0xFFFF9800.toInt(),0xFF9C27B0.toInt(),0xFF2196F3.toInt(),0xFF35C759.toInt());val names2=listOf("Светло-красный","Красный","Оранжевый","Фиолетовый","Синий","Зелёный")
 val weekend=spinner("Цвет выходных",names2,colors2.indexOf(old.weekend));val today=spinner("Цвет текущего дня",names2,colors2.indexOf(old.today))
 val tc=listOf(0xFF202124.toInt(),0xFFFFFFFF.toInt(),0xFF777777.toInt(),0xFF1565C0.toInt(),0xFFE53935.toInt(),0xFFFF9800.toInt(),0xFF2E7D32.toInt(),0xFF7B1FA2.toInt(),0xFF00838F.toInt(),0xFFFFC107.toInt(),0xFF795548.toInt(),0xFF000000.toInt());val textNames=listOf("Тёмный","Белый","Серый","Синий","Красный","Оранжевый","Зелёный","Фиолетовый","Бирюзовый","Жёлтый","Коричневый","Чёрный");val textSpinner=spinner("Цвет текста",textNames,tc.indexOf(old.text))
 val adjacent=CheckBox(this).apply{this.text="Показывать соседние месяцы";isChecked=old.adjacent};val dots=CheckBox(this).apply{this.text="Показывать точки событий";isChecked=old.dots};root.addView(adjacent);root.addView(dots)
 imageStatus=TextView(this).apply{text=if(imageUri.isEmpty())"Фоновая картинка не выбрана" else "Фоновая картинка выбрана";textSize=14f};root.addView(imageStatus)
 root.addView(Button(this).apply{this.text="Выбрать картинку на фон";setOnClickListener{val pick=Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,1001)}})
 root.addView(Button(this).apply{this.text="Убрать картинку";setOnClickListener{imageUri="";imageStatus.text="Фоновая картинка не выбрана"}})
 root.addView(Button(this).apply{this.text="Сохранить";setOnClickListener{val settings=WidgetSettings(alpha.progress,size.progress+8,colors2[weekend.selectedItemPosition],colors2[today.selectedItemPosition],tc[textSpinner.selectedItemPosition],adjacent.isChecked,dots.isChecked,colors[bg.selectedItemPosition],imageUri,imageAlpha.progress,old.monthOffset);WidgetPrefs.put(this@WidgetConfigActivity,widgetId,settings);CalendarWidgetProvider.render(this@WidgetConfigActivity,AppWidgetManager.getInstance(this@WidgetConfigActivity),widgetId);MidnightScheduler.schedule(this@WidgetConfigActivity);setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId));finish()}})
 val scroll=ScrollView(this).apply{addView(root);setOnApplyWindowInsetsListener{v,insets->val top=if(Build.VERSION.SDK_INT>=30)insets.getInsets(WindowInsets.Type.statusBars()).top else insets.systemWindowInsetTop;val bottom=if(Build.VERSION.SDK_INT>=30)insets.getInsets(WindowInsets.Type.navigationBars()).bottom else insets.systemWindowInsetBottom;v.setPadding(v.paddingLeft,top,v.paddingRight,bottom);insets}};setContentView(scroll)
 }
 @Deprecated("Deprecated in Android API")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==1001&&resultCode==RESULT_OK){val uri=data?.data?:return;try{val file=File(filesDir,"widget_background_${widgetId}.jpg");contentResolver.openInputStream(uri)?.use{input->FileOutputStream(file).use{output->input.copyTo(output)}}?:throw java.io.IOException("Не удалось открыть изображение");imageUri=file.absolutePath;imageStatus.text="Фоновая картинка загружена"}catch(e:Exception){imageStatus.text="Ошибка загрузки картинки: ${e.message}"}}}
}