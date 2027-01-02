package ru.example.hypercalendar
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.provider.CalendarContract
import java.time.*
import java.time.format.TextStyle
import java.util.Locale
class CalendarWidgetProvider:AppWidgetProvider(){
 override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){ids.forEach{render(c,m,it)};MidnightScheduler.schedule(c)}
 override fun onDeleted(c:Context,ids:IntArray){ids.forEach{WidgetPrefs.delete(c,it)}}
 override fun onReceive(c:Context,i:Intent){super.onReceive(c,i);if(i.action==ACTION_MONTH){val id=i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);if(id!=AppWidgetManager.INVALID_APPWIDGET_ID){val s=WidgetPrefs.get(c,id);WidgetPrefs.setMonth(c,id,s.monthOffset+i.getIntExtra(EXTRA_DELTA,0));render(c,AppWidgetManager.getInstance(c),id)}}}
 companion object{
  const val ACTION_MONTH="ru.example.hypercalendar.MONTH";const val EXTRA_DELTA="delta"
  fun render(c:Context,m:AppWidgetManager,id:Int){
   val s=WidgetPrefs.get(c,id);val now=LocalDate.now();val ym=YearMonth.from(now).plusMonths(s.monthOffset.toLong());val rv=RemoteViews(c.packageName,R.layout.widget_calendar)
   val month=ym.month.getDisplayName(TextStyle.FULL_STANDALONE,Locale("ru")).replaceFirstChar{it.titlecase(Locale("ru"))}
   rv.setTextViewText(R.id.monthTitle,"$month ${ym.year}")
   rv.setColorStateList(R.id.widgetRoot,"setBackgroundTintList",ColorStateList.valueOf(Color.argb(s.alpha.coerceIn(0,100)*255/100,Color.red(s.background),Color.green(s.background),Color.blue(s.background))))
   if(s.imageUri.isNotEmpty()){try{val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(s.imageUri,bounds);var sample=1;while(bounds.outWidth/sample>1200||bounds.outHeight/sample>1200)sample*=2;val opts=BitmapFactory.Options().apply{inSampleSize=sample};val bitmap=BitmapFactory.decodeFile(s.imageUri,opts)?:throw IllegalStateException("Не удалось декодировать изображение");rv.setImageViewBitmap(R.id.backgroundImage,bitmap);rv.setViewVisibility(R.id.backgroundImage,View.VISIBLE);rv.setInt(R.id.backgroundImage,"setImageAlpha",s.imageAlpha.coerceIn(0,100)*255/100)}catch(_:Exception){rv.setViewVisibility(R.id.backgroundImage,View.GONE)}}else rv.setViewVisibility(R.id.backgroundImage,View.GONE)
   fun monthIntent(delta:Int):PendingIntent{val x=Intent(c,CalendarWidgetProvider::class.java).setAction(ACTION_MONTH).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra(EXTRA_DELTA,delta);return PendingIntent.getBroadcast(c,id*10+delta+2,x,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)}
   rv.setOnClickPendingIntent(R.id.previousMonth,monthIntent(-1));rv.setOnClickPendingIntent(R.id.nextMonth,monthIntent(1))
   val settingsIntent=Intent(c,WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
   val settingsPending=PendingIntent.getActivity(c,id+50000,settingsIntent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
   rv.setOnClickPendingIntent(R.id.widgetSettings,settingsPending)
   rv.removeAllViews(R.id.weekHeader);rv.removeAllViews(R.id.daysContainer)
   listOf("ПН","ВТ","СР","ЧТ","ПТ","СБ","ВС").forEachIndexed{i,label->val v=RemoteViews(c.packageName,R.layout.day_cell);v.setTextViewText(R.id.dayText,label);v.setTextViewTextSize(R.id.dayText,2,(s.size-1).coerceAtLeast(9).toFloat());v.setTextColor(R.id.dayText,if(i>4)s.weekend else s.text);v.setViewVisibility(R.id.dayDot,View.GONE);rv.addView(R.id.weekHeader,v)}
   val start=ym.atDay(1).minusDays((ym.atDay(1).dayOfWeek.value-1).toLong())
   repeat(6){w->val row=RemoteViews(c.packageName,R.layout.week_row);repeat(7){d->
    val offset=w*7+d;val date=start.plusDays(offset.toLong());val inside=YearMonth.from(date)==ym;val isToday=date==now;val weekend=date.dayOfWeek.value>5
    v@ run { val v=RemoteViews(c.packageName,R.layout.day_cell);v.setTextViewText(R.id.dayText,if(!inside&&!s.adjacent)"" else date.dayOfMonth.toString());v.setTextViewTextSize(R.id.dayText,2,s.size.toFloat())
    v.setTextColor(R.id.dayText,when{isToday->Color.WHITE;!inside->0x66808080;weekend->s.weekend;else->s.text})
    if(isToday){v.setInt(R.id.dayText,"setBackgroundResource",R.drawable.today_bg);v.setColorStateList(R.id.dayText,"setBackgroundTintList",ColorStateList.valueOf(s.today))}else v.setInt(R.id.dayText,"setBackgroundColor",Color.TRANSPARENT)
    v.setViewVisibility(R.id.dayDot,View.INVISIBLE)
    val from=date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();val to=date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val intent=Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,from).putExtra(CalendarContract.EXTRA_EVENT_END_TIME,to)
    val pi=PendingIntent.getActivity(c,id*100+offset,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);v.setOnClickPendingIntent(R.id.dayText,pi);row.addView(R.id.weekRow,v)}
   };rv.addView(R.id.daysContainer,row)}
   m.updateAppWidget(id,rv)
  }
  fun refresh(c:Context){val m=AppWidgetManager.getInstance(c);m.getAppWidgetIds(ComponentName(c,CalendarWidgetProvider::class.java)).forEach{render(c,m,it)}}
 }
}
