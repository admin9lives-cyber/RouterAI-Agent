package ru.example.hypercalendar
import android.content.Context
data class WidgetSettings(val alpha:Int=92,val size:Int=13,val weekend:Int=0xFFFF7777.toInt(),val today:Int=0xFF35C759.toInt(),val text:Int=0xFF202124.toInt(),val adjacent:Boolean=true,val dots:Boolean=true,val background:Int=0xFFFFFFFF.toInt(),val imageUri:String="",val imageAlpha:Int=35,val monthOffset:Int=0)
object WidgetPrefs {
 private fun p(c:Context)=c.getSharedPreferences("widget_settings",0)
 fun get(c:Context,id:Int)=WidgetSettings(p(c).getInt("${id}.alpha",92),p(c).getInt("${id}.size",13),p(c).getInt("${id}.weekend",0xFFFF7777.toInt()),p(c).getInt("${id}.today",0xFF35C759.toInt()),p(c).getInt("${id}.text",0xFF202124.toInt()),p(c).getBoolean("${id}.adjacent",true),p(c).getBoolean("${id}.dots",true),p(c).getInt("${id}.background",0xFFFFFFFF.toInt()),p(c).getString("${id}.imageUri","")?:"",p(c).getInt("${id}.imageAlpha",35),p(c).getInt("${id}.monthOffset",0))
 fun put(c:Context,id:Int,s:WidgetSettings){p(c).edit().putInt("${id}.alpha",s.alpha).putInt("${id}.size",s.size).putInt("${id}.weekend",s.weekend).putInt("${id}.today",s.today).putInt("${id}.text",s.text).putBoolean("${id}.adjacent",s.adjacent).putBoolean("${id}.dots",s.dots).putInt("${id}.background",s.background).putString("${id}.imageUri",s.imageUri).putInt("${id}.imageAlpha",s.imageAlpha).putInt("${id}.monthOffset",s.monthOffset).apply()}
 fun setMonth(c:Context,id:Int,offset:Int){p(c).edit().putInt("${id}.monthOffset",offset.coerceIn(-1200,1200)).apply()}
 fun delete(c:Context,id:Int){p(c).edit().clear().apply()}
}
