package ru.example.hypercalendar

import com.networkai.assistant.R
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import android.provider.CalendarContract
import java.time.*
import java.time.format.TextStyle
import java.util.Locale
class CalendarWidgetProvider:AppWidgetProvider(){
 override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){ids.forEach{render(c,m,it)};MidnightScheduler.schedule(c)}
 override fun onDeleted(c:Context,ids:IntArray){ids.forEach{WidgetPrefs.delete(c,it)}}
 companion object{
  fun render(c:Context,m:AppWidgetManager,id:Int){
   val s=WidgetPrefs.get(c,id);val now=LocalDate.now();val ym=YearMonth.from(now);val rv=RemoteViews(c.packageName,R.layout.widget_calendar)
   val month=ym.month.getDisplayName(TextStyle.FULL_STANDALONE,Locale("ru")).replaceFirstChar{it.titlecase(Locale("ru"))}
   rv.setTextViewText(R.id.monthTitle,"$month ${ym.year}")
   rv.setColorStateList(R.id.widgetRoot,"setBackgroundTintList",ColorStateList.valueOf(Color.argb(s.alpha.coerceIn(0,100)*255/100,255,255,255)))
   rv.removeAllViews(R.id.weekHeader);rv.removeAllViews(R.id.daysContainer)
   listOf("ПН","ВТ","СР","ЧТ","ПТ","СБ","ВС").forEachIndexed{i,label->val v=RemoteViews(c.packageName,R.layout.day_cell);v.setTextViewText(R.id.dayText,label);v.setTextViewTextSize(R.id.dayText,2,(s.size-1).coerceAtLeast(9).toFloat());v.setTextColor(R.id.dayText,if(i>4)s.weekend else s.text);v.setViewVisibility(R.id.dayDot,View.GONE);rv.addView(R.id.weekHeader,v)}
   val start=ym.atDay(1).minusDays((ym.atDay(1).dayOfWeek.value-1).toLong())
   repeat(6){w->val row=RemoteViews(c.packageName,R.layout.week_row);repeat(7){d->
    val offset=w*7+d;val date=start.plusDays(offset.toLong());val v=RemoteViews(c.packageName,R.layout.day_cell);val inside=YearMonth.from(date)==ym;val isToday=date==now;val weekend=date.dayOfWeek.value>5
    v.setTextViewText(R.id.dayText,if(!inside&&!s.adjacent)"" else date.dayOfMonth.toString());v.setTextViewTextSize(R.id.dayText,2,s.size.toFloat())
    v.setTextColor(R.id.dayText,when{isToday->Color.WHITE;!inside->0x66808080;weekend->s.weekend;else->s.text})
    if(isToday){v.setInt(R.id.dayText,"setBackgroundResource",R.drawable.today_bg);v.setColorStateList(R.id.dayText,"setBackgroundTintList",ColorStateList.valueOf(s.today))}else v.setInt(R.id.dayText,"setBackgroundColor",Color.TRANSPARENT)
    v.setViewVisibility(R.id.dayDot,View.INVISIBLE)
    val from=date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();val to=date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val intent=Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,from).putExtra(CalendarContract.EXTRA_EVENT_END_TIME,to)
    val pi=PendingIntent.getActivity(c,id*100+offset,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);v.setOnClickPendingIntent(R.id.dayText,pi);row.addView(R.id.weekRow,v)
   };rv.addView(R.id.daysContainer,row)}
   m.updateAppWidget(id,rv)
  }
  fun refresh(c:Context){val m=AppWidgetManager.getInstance(c);m.getAppWidgetIds(ComponentName(c,CalendarWidgetProvider::class.java)).forEach{render(c,m,it)}}
 }
}