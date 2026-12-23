package org.aykq.brief

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.TypedValue
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class BriefWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            Updater.refreshAsync(context, goAsync())
            return
        }
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_DELETED,
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
            AppWidgetManager.ACTION_APPWIDGET_DISABLED,
            AppWidgetManager.ACTION_APPWIDGET_RESTORED -> super.onReceive(context, intent)
            else -> Updater.refreshAsync(context, goAsync())
        }
    }
}

object Updater {

    const val ACTION_TICK = "org.aykq.brief.TICK"

    fun refreshAsync(context: Context, pending: BroadcastReceiver.PendingResult?) {
        val app = context.applicationContext
        Thread {
            try {
                refresh(app)
            } catch (t: Throwable) {
                Log.e(TAG, "refresh failed", t)
            } finally {
                pending?.finish()
            }
        }.start()
    }

    @Synchronized
    private fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, BriefWidget::class.java))
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()

        val weather = currentWeather(context, now)
        val event = CalendarSource.next(context, now)
        val alarm = AlarmSource.next(context)

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget)
            bindStatic(context, views, now)
            bindWeather(context, views, weather, now)
            bindEvent(context, views, event, now)
            bindAlarm(context, views, alarm, now)
            val options = manager.getAppWidgetOptions(id)
            val ratio = options.get(SAMSUNG_RESIZE_RATIO) as? Number
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val lines = (if (event != null) 1 else 0) + (if (alarm != null) 1 else 0)
            applyScale(views, Logic.fitScale(Logic.contentScale(ratio?.toFloat()), height, lines))
            manager.updateAppWidget(id, views)
        }

        scheduleNext(context, now, event, alarm?.triggerTime)
        Log.i(TAG, "refreshed")
    }

    private const val SAMSUNG_RESIZE_RATIO = "hsResizeRatio"

    private fun applyScale(views: RemoteViews, scale: Float) {
        if (scale == 1f) return
        val sp = TypedValue.COMPLEX_UNIT_SP
        views.setTextViewTextSize(R.id.clock, sp, 72f * scale)
        views.setTextViewTextSize(R.id.date, sp, 20f * scale)
        views.setTextViewTextSize(R.id.weather_temp, sp, 20f * scale)
        views.setTextViewTextSize(R.id.event, sp, 14f * scale)
        views.setTextViewTextSize(R.id.alarm, sp, 14f * scale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dp = TypedValue.COMPLEX_UNIT_DIP
            views.setViewLayoutWidth(R.id.weather_icon, 26f * scale, dp)
            views.setViewLayoutHeight(R.id.weather_icon, 26f * scale, dp)
            views.setViewLayoutMargin(R.id.date_row, RemoteViews.MARGIN_TOP, -8f * scale, dp)
            views.setViewLayoutMargin(R.id.event, RemoteViews.MARGIN_TOP, 6f * scale, dp)
            views.setViewLayoutMargin(R.id.alarm, RemoteViews.MARGIN_TOP, 6f * scale, dp)
        }
    }

    private fun currentWeather(context: Context, now: Long): Weather? {
        val cached = Prefs.cachedWeather(context)
        val source = Prefs.cachedSource(context)
        if (context.checkSelfPermission(BREEZY_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            try {
                WeatherSource.read(context, now)?.let {
                    Prefs.saveWeather(context, it, Prefs.SOURCE_BREEZY)
                    return it
                }
            } catch (e: Exception) {
                Log.w(TAG, "breezy read failed", e)
            }
            if (source == Prefs.SOURCE_BREEZY) return cached
        }
        val city = Prefs.city(context) ?: return null
        val ownCache = cached?.takeIf { source == Prefs.SOURCE_OPEN_METEO }
        if (ownCache != null && now - ownCache.refreshTime < OpenMeteo.MIN_INTERVAL) return ownCache
        return try {
            OpenMeteo.fetch(city, now)?.also { Prefs.saveWeather(context, it, Prefs.SOURCE_OPEN_METEO) } ?: ownCache
        } catch (e: Exception) {
            Log.w(TAG, "open-meteo fetch failed", e)
            ownCache
        }
    }

    private fun bindStatic(context: Context, views: RemoteViews, now: Long) {
        views.setOnClickPendingIntent(R.id.clock, activity(context, 1, Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        val calendarUri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").also {
            ContentUris.appendId(it, now)
        }.build()
        views.setOnClickPendingIntent(R.id.date, activity(context, 2, Intent(Intent.ACTION_VIEW, calendarUri)))
    }

    private fun bindWeather(context: Context, views: RemoteViews, weather: Weather?, now: Long) {
        if (weather == null) {
            views.setViewVisibility(R.id.weather, View.GONE)
            return
        }
        views.setViewVisibility(R.id.weather, View.VISIBLE)
        views.setImageViewResource(R.id.weather_icon, iconFor(weather.code, weather.daylight))
        views.setTextViewText(R.id.weather_temp, "${Logic.displayTemp(weather.tempC, Prefs.fahrenheit(context))}°" +
            if (Prefs.fahrenheit(context)) "F" else "C")
        val stale = weather.refreshTime > 0 && now - weather.refreshTime > 3 * 3_600_000L
        views.setInt(R.id.weather_icon, "setImageAlpha", if (stale) 128 else 255)
        views.setTextColor(R.id.weather_temp, if (stale) 0x80FFFFFF.toInt() else 0xFFFFFFFF.toInt())
        val launch = context.packageManager.getLaunchIntentForPackage(Prefs.weatherApp(context))
            ?: Intent(context, SettingsActivity::class.java)
        views.setOnClickPendingIntent(R.id.weather, activity(context, 3, launch))
    }

    private fun bindEvent(context: Context, views: RemoteViews, event: Event?, now: Long) {
        if (event == null) {
            views.setViewVisibility(R.id.event, View.GONE)
            return
        }
        val title = event.title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.no_title)
        views.setViewVisibility(R.id.event, View.VISIBLE)
        val extra = if (event.sameDayExtra > 0) " +${event.sameDayExtra}" else ""
        views.setTextViewText(R.id.event, "${eventLabel(context, event, now)} · $title$extra")
        val open = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.rawBegin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.rawEnd)
        views.setOnClickPendingIntent(R.id.event, activity(context, 4, open))
    }

    private fun bindAlarm(context: Context, views: RemoteViews, alarm: AlarmManager.AlarmClockInfo?, now: Long) {
        if (alarm == null) {
            views.setViewVisibility(R.id.alarm, View.GONE)
            return
        }
        views.setViewVisibility(R.id.alarm, View.VISIBLE)
        views.setTextViewText(R.id.alarm, alarmLabel(context, alarm.triggerTime, now))
        val click = alarm.showIntent ?: activity(context, 5, Intent(AlarmClock.ACTION_SHOW_ALARMS))
        views.setOnClickPendingIntent(R.id.alarm, click)
    }

    private fun activity(context: Context, code: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun timePattern(context: Context) = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"

    private fun format(pattern: String, time: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))

    private fun monthDay() = DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMM d")

    private fun eventLabel(context: Context, event: Event, now: Long): String =
        when (Logic.eventBucket(event.begin, event.allDay, now, TimeZone.getDefault())) {
            EventBucket.NOW -> context.getString(R.string.now)
            EventBucket.TODAY ->
                if (event.allDay) context.getString(R.string.today) else format(timePattern(context), event.begin)
            EventBucket.TOMORROW -> context.getString(R.string.tomorrow)
            EventBucket.LATER -> format(monthDay(), event.begin)
        }

    private fun alarmLabel(context: Context, trigger: Long, now: Long): String {
        val day = when (Logic.alarmDay(trigger, now, TimeZone.getDefault())) {
            AlarmDay.TODAY -> context.getString(R.string.today)
            AlarmDay.TOMORROW -> context.getString(R.string.tomorrow)
            AlarmDay.WEEKDAY -> format("EEE", trigger)
            AlarmDay.DATE -> format(monthDay(), trigger)
        }
        return "$day ${format(timePattern(context), trigger)}"
    }

    private fun iconFor(code: String, day: Boolean): Int = when (code) {
        "clear" -> if (day) R.drawable.weather_clear_day else R.drawable.weather_clear_night
        "partly_cloudy" -> if (day) R.drawable.weather_partly_cloudy_day else R.drawable.weather_partly_cloudy_night
        "rain" -> R.drawable.weather_rain
        "snow" -> R.drawable.weather_snow
        "sleet" -> R.drawable.weather_sleet
        "hail" -> R.drawable.weather_hail
        "thunder" -> R.drawable.weather_thunder
        "thunderstorm" -> R.drawable.weather_thunderstorm
        "fog" -> R.drawable.weather_fog
        "haze" -> R.drawable.weather_haze
        "wind" -> R.drawable.weather_wind
        else -> R.drawable.weather_cloudy
    }

    private fun scheduleNext(context: Context, now: Long, event: Event?, alarmTime: Long?) {
        val next = Logic.nextRefresh(
            now, TimeZone.getDefault(), event?.begin, event?.end, alarmTime, event?.switchAt,
        ) ?: return
        val tick = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, BriefWidget::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, next, tick)
    }
}
