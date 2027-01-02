package ru.example.hypercalendar
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
class MidnightReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent?){CalendarWidgetProvider.refresh(context);MidnightScheduler.schedule(context)}}