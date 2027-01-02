package ru.example.hypercalendar
import android.content.Context
data class WidgetSettings(val alpha:Int=92,val size:Int=13,val weekend:Int=0xFFFF7777.toInt(),val today:Int=0xFF35C759.toInt(),val text:Int=0xFF202124.toInt(),val adjacent:Boolean=true,val dots:Boolean=true)
object WidgetPrefs {
 private fun p(c:Context)=c.getSharedPreferences("widget_settings",0)
 fun get(c:Context,id:Int)=WidgetSettings(p(c).getInt("${id}.alpha",92),p(c).getInt("${id}.size",13),p(c).getInt("${id}.weekend",0xFFFF7777.toInt()),p(c).getInt("${id}.today",0xFF35C759.toInt()),p(c).getInt("${id}.text",0xFF202124.toInt()),p(c).getBoolean("${id}.adjacent",true),p(c).getBoolean("${id}.dots",true))
 fun put(c:Context,id:Int,s:WidgetSettings){p(c).edit().putInt("${id}.alpha",s.alpha).putInt("${id}.size",s.size).putInt("${id}.weekend",s.weekend).putInt("${id}.today",s.today).putInt("${id}.text",s.text).putBoolean("${id}.adjacent",s.adjacent).putBoolean("${id}.dots",s.dots).apply()}
 fun delete(c:Context,id:Int){p(c).edit().remove("${id}.alpha").remove("${id}.size").remove("${id}.weekend").remove("${id}.today").remove("${id}.text").remove("${id}.adjacent").remove("${id}.dots").apply()}
}