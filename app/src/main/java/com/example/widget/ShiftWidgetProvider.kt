package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.prefs.CalendarFontSize
import com.example.data.prefs.UserPreferencesRepository
import com.example.domain.Formatters
import com.example.domain.RussianHolidays
import com.example.domain.ScheduleCalculator
import com.example.domain.buildCalendarCellPills
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

class ShiftWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        updateWidgetsInternal(context, appWidgetManager, appWidgetIds)
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        updateWidgetsInternal(context, appWidgetManager, intArrayOf(appWidgetId))
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == ACTION_MANUAL_REFRESH ||
      intent.action == Intent.ACTION_DATE_CHANGED ||
      intent.action == Intent.ACTION_TIMEZONE_CHANGED
    ) {
      val pendingResult = goAsync()
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          val manager = AppWidgetManager.getInstance(context)
          val ids = manager.getAppWidgetIds(ComponentName(context, ShiftWidgetProvider::class.java))
          if (ids.isNotEmpty()) {
            updateWidgetsInternal(context, manager, ids)
          }
        } finally {
          pendingResult.finish()
        }
      }
    }
  }

  companion object {
    private const val ACTION_MANUAL_REFRESH = "com.example.widget.ACTION_MANUAL_REFRESH"

    private val bgIds =
      intArrayOf(
        R.id.widget_cell_bg_0, R.id.widget_cell_bg_1, R.id.widget_cell_bg_2, R.id.widget_cell_bg_3,
        R.id.widget_cell_bg_4, R.id.widget_cell_bg_5, R.id.widget_cell_bg_6,
        R.id.widget_cell_bg_7, R.id.widget_cell_bg_8, R.id.widget_cell_bg_9, R.id.widget_cell_bg_10,
        R.id.widget_cell_bg_11, R.id.widget_cell_bg_12, R.id.widget_cell_bg_13,
        R.id.widget_cell_bg_14, R.id.widget_cell_bg_15, R.id.widget_cell_bg_16, R.id.widget_cell_bg_17,
        R.id.widget_cell_bg_18, R.id.widget_cell_bg_19, R.id.widget_cell_bg_20,
        R.id.widget_cell_bg_21, R.id.widget_cell_bg_22, R.id.widget_cell_bg_23, R.id.widget_cell_bg_24,
        R.id.widget_cell_bg_25, R.id.widget_cell_bg_26, R.id.widget_cell_bg_27,
      )

    private val todayRingIds =
      intArrayOf(
        R.id.widget_cell_today_0, R.id.widget_cell_today_1, R.id.widget_cell_today_2, R.id.widget_cell_today_3,
        R.id.widget_cell_today_4, R.id.widget_cell_today_5, R.id.widget_cell_today_6,
        R.id.widget_cell_today_7, R.id.widget_cell_today_8, R.id.widget_cell_today_9, R.id.widget_cell_today_10,
        R.id.widget_cell_today_11, R.id.widget_cell_today_12, R.id.widget_cell_today_13,
        R.id.widget_cell_today_14, R.id.widget_cell_today_15, R.id.widget_cell_today_16, R.id.widget_cell_today_17,
        R.id.widget_cell_today_18, R.id.widget_cell_today_19, R.id.widget_cell_today_20,
        R.id.widget_cell_today_21, R.id.widget_cell_today_22, R.id.widget_cell_today_23, R.id.widget_cell_today_24,
        R.id.widget_cell_today_25, R.id.widget_cell_today_26, R.id.widget_cell_today_27,
      )

    private val todayNumBgIds =
      intArrayOf(
        R.id.widget_cell_today_num_bg_0, R.id.widget_cell_today_num_bg_1, R.id.widget_cell_today_num_bg_2, R.id.widget_cell_today_num_bg_3,
        R.id.widget_cell_today_num_bg_4, R.id.widget_cell_today_num_bg_5, R.id.widget_cell_today_num_bg_6,
        R.id.widget_cell_today_num_bg_7, R.id.widget_cell_today_num_bg_8, R.id.widget_cell_today_num_bg_9, R.id.widget_cell_today_num_bg_10,
        R.id.widget_cell_today_num_bg_11, R.id.widget_cell_today_num_bg_12, R.id.widget_cell_today_num_bg_13,
        R.id.widget_cell_today_num_bg_14, R.id.widget_cell_today_num_bg_15, R.id.widget_cell_today_num_bg_16, R.id.widget_cell_today_num_bg_17,
        R.id.widget_cell_today_num_bg_18, R.id.widget_cell_today_num_bg_19, R.id.widget_cell_today_num_bg_20,
        R.id.widget_cell_today_num_bg_21, R.id.widget_cell_today_num_bg_22, R.id.widget_cell_today_num_bg_23, R.id.widget_cell_today_num_bg_24,
        R.id.widget_cell_today_num_bg_25, R.id.widget_cell_today_num_bg_26, R.id.widget_cell_today_num_bg_27,
      )

    private val numIds =
      intArrayOf(
        R.id.widget_cell_num_0, R.id.widget_cell_num_1, R.id.widget_cell_num_2, R.id.widget_cell_num_3,
        R.id.widget_cell_num_4, R.id.widget_cell_num_5, R.id.widget_cell_num_6,
        R.id.widget_cell_num_7, R.id.widget_cell_num_8, R.id.widget_cell_num_9, R.id.widget_cell_num_10,
        R.id.widget_cell_num_11, R.id.widget_cell_num_12, R.id.widget_cell_num_13,
        R.id.widget_cell_num_14, R.id.widget_cell_num_15, R.id.widget_cell_num_16, R.id.widget_cell_num_17,
        R.id.widget_cell_num_18, R.id.widget_cell_num_19, R.id.widget_cell_num_20,
        R.id.widget_cell_num_21, R.id.widget_cell_num_22, R.id.widget_cell_num_23, R.id.widget_cell_num_24,
        R.id.widget_cell_num_25, R.id.widget_cell_num_26, R.id.widget_cell_num_27,
      )

    private val payBoxIds =
      intArrayOf(
        R.id.widget_cell_pay_box_0, R.id.widget_cell_pay_box_1, R.id.widget_cell_pay_box_2, R.id.widget_cell_pay_box_3,
        R.id.widget_cell_pay_box_4, R.id.widget_cell_pay_box_5, R.id.widget_cell_pay_box_6,
        R.id.widget_cell_pay_box_7, R.id.widget_cell_pay_box_8, R.id.widget_cell_pay_box_9, R.id.widget_cell_pay_box_10,
        R.id.widget_cell_pay_box_11, R.id.widget_cell_pay_box_12, R.id.widget_cell_pay_box_13,
        R.id.widget_cell_pay_box_14, R.id.widget_cell_pay_box_15, R.id.widget_cell_pay_box_16, R.id.widget_cell_pay_box_17,
        R.id.widget_cell_pay_box_18, R.id.widget_cell_pay_box_19, R.id.widget_cell_pay_box_20,
        R.id.widget_cell_pay_box_21, R.id.widget_cell_pay_box_22, R.id.widget_cell_pay_box_23, R.id.widget_cell_pay_box_24,
        R.id.widget_cell_pay_box_25, R.id.widget_cell_pay_box_26, R.id.widget_cell_pay_box_27,
      )

    private val payBgIds =
      intArrayOf(
        R.id.widget_cell_pay_bg_0, R.id.widget_cell_pay_bg_1, R.id.widget_cell_pay_bg_2, R.id.widget_cell_pay_bg_3,
        R.id.widget_cell_pay_bg_4, R.id.widget_cell_pay_bg_5, R.id.widget_cell_pay_bg_6,
        R.id.widget_cell_pay_bg_7, R.id.widget_cell_pay_bg_8, R.id.widget_cell_pay_bg_9, R.id.widget_cell_pay_bg_10,
        R.id.widget_cell_pay_bg_11, R.id.widget_cell_pay_bg_12, R.id.widget_cell_pay_bg_13,
        R.id.widget_cell_pay_bg_14, R.id.widget_cell_pay_bg_15, R.id.widget_cell_pay_bg_16, R.id.widget_cell_pay_bg_17,
        R.id.widget_cell_pay_bg_18, R.id.widget_cell_pay_bg_19, R.id.widget_cell_pay_bg_20,
        R.id.widget_cell_pay_bg_21, R.id.widget_cell_pay_bg_22, R.id.widget_cell_pay_bg_23, R.id.widget_cell_pay_bg_24,
        R.id.widget_cell_pay_bg_25, R.id.widget_cell_pay_bg_26, R.id.widget_cell_pay_bg_27,
      )

    private val dowIds =
      intArrayOf(
        R.id.widget_dow_0, R.id.widget_dow_1, R.id.widget_dow_2, R.id.widget_dow_3,
        R.id.widget_dow_4, R.id.widget_dow_5, R.id.widget_dow_6,
      )

    private val holidayDotIds =
      intArrayOf(
        R.id.widget_cell_holiday_0, R.id.widget_cell_holiday_1, R.id.widget_cell_holiday_2, R.id.widget_cell_holiday_3,
        R.id.widget_cell_holiday_4, R.id.widget_cell_holiday_5, R.id.widget_cell_holiday_6,
        R.id.widget_cell_holiday_7, R.id.widget_cell_holiday_8, R.id.widget_cell_holiday_9, R.id.widget_cell_holiday_10,
        R.id.widget_cell_holiday_11, R.id.widget_cell_holiday_12, R.id.widget_cell_holiday_13,
        R.id.widget_cell_holiday_14, R.id.widget_cell_holiday_15, R.id.widget_cell_holiday_16, R.id.widget_cell_holiday_17,
        R.id.widget_cell_holiday_18, R.id.widget_cell_holiday_19, R.id.widget_cell_holiday_20,
        R.id.widget_cell_holiday_21, R.id.widget_cell_holiday_22, R.id.widget_cell_holiday_23, R.id.widget_cell_holiday_24,
        R.id.widget_cell_holiday_25, R.id.widget_cell_holiday_26, R.id.widget_cell_holiday_27,
      )

    private val payIds =
      intArrayOf(
        R.id.widget_cell_pay_0, R.id.widget_cell_pay_1, R.id.widget_cell_pay_2, R.id.widget_cell_pay_3,
        R.id.widget_cell_pay_4, R.id.widget_cell_pay_5, R.id.widget_cell_pay_6,
        R.id.widget_cell_pay_7, R.id.widget_cell_pay_8, R.id.widget_cell_pay_9, R.id.widget_cell_pay_10,
        R.id.widget_cell_pay_11, R.id.widget_cell_pay_12, R.id.widget_cell_pay_13,
        R.id.widget_cell_pay_14, R.id.widget_cell_pay_15, R.id.widget_cell_pay_16, R.id.widget_cell_pay_17,
        R.id.widget_cell_pay_18, R.id.widget_cell_pay_19, R.id.widget_cell_pay_20,
        R.id.widget_cell_pay_21, R.id.widget_cell_pay_22, R.id.widget_cell_pay_23, R.id.widget_cell_pay_24,
        R.id.widget_cell_pay_25, R.id.widget_cell_pay_26, R.id.widget_cell_pay_27,
      )

    private val extraPaySlotIds =
      arrayOf(
        intArrayOf(
          R.id.widget_cell_extra_pay_0_0, R.id.widget_cell_extra_pay_0_1, R.id.widget_cell_extra_pay_0_2, R.id.widget_cell_extra_pay_0_3,
          R.id.widget_cell_extra_pay_0_4, R.id.widget_cell_extra_pay_0_5, R.id.widget_cell_extra_pay_0_6,
          R.id.widget_cell_extra_pay_0_7, R.id.widget_cell_extra_pay_0_8, R.id.widget_cell_extra_pay_0_9, R.id.widget_cell_extra_pay_0_10,
          R.id.widget_cell_extra_pay_0_11, R.id.widget_cell_extra_pay_0_12, R.id.widget_cell_extra_pay_0_13,
          R.id.widget_cell_extra_pay_0_14, R.id.widget_cell_extra_pay_0_15, R.id.widget_cell_extra_pay_0_16, R.id.widget_cell_extra_pay_0_17,
          R.id.widget_cell_extra_pay_0_18, R.id.widget_cell_extra_pay_0_19, R.id.widget_cell_extra_pay_0_20,
          R.id.widget_cell_extra_pay_0_21, R.id.widget_cell_extra_pay_0_22, R.id.widget_cell_extra_pay_0_23, R.id.widget_cell_extra_pay_0_24,
          R.id.widget_cell_extra_pay_0_25, R.id.widget_cell_extra_pay_0_26, R.id.widget_cell_extra_pay_0_27,
        ),
        intArrayOf(
          R.id.widget_cell_extra_pay_1_0, R.id.widget_cell_extra_pay_1_1, R.id.widget_cell_extra_pay_1_2, R.id.widget_cell_extra_pay_1_3,
          R.id.widget_cell_extra_pay_1_4, R.id.widget_cell_extra_pay_1_5, R.id.widget_cell_extra_pay_1_6,
          R.id.widget_cell_extra_pay_1_7, R.id.widget_cell_extra_pay_1_8, R.id.widget_cell_extra_pay_1_9, R.id.widget_cell_extra_pay_1_10,
          R.id.widget_cell_extra_pay_1_11, R.id.widget_cell_extra_pay_1_12, R.id.widget_cell_extra_pay_1_13,
          R.id.widget_cell_extra_pay_1_14, R.id.widget_cell_extra_pay_1_15, R.id.widget_cell_extra_pay_1_16, R.id.widget_cell_extra_pay_1_17,
          R.id.widget_cell_extra_pay_1_18, R.id.widget_cell_extra_pay_1_19, R.id.widget_cell_extra_pay_1_20,
          R.id.widget_cell_extra_pay_1_21, R.id.widget_cell_extra_pay_1_22, R.id.widget_cell_extra_pay_1_23, R.id.widget_cell_extra_pay_1_24,
          R.id.widget_cell_extra_pay_1_25, R.id.widget_cell_extra_pay_1_26, R.id.widget_cell_extra_pay_1_27,
        ),
        intArrayOf(
          R.id.widget_cell_extra_pay_2_0, R.id.widget_cell_extra_pay_2_1, R.id.widget_cell_extra_pay_2_2, R.id.widget_cell_extra_pay_2_3,
          R.id.widget_cell_extra_pay_2_4, R.id.widget_cell_extra_pay_2_5, R.id.widget_cell_extra_pay_2_6,
          R.id.widget_cell_extra_pay_2_7, R.id.widget_cell_extra_pay_2_8, R.id.widget_cell_extra_pay_2_9, R.id.widget_cell_extra_pay_2_10,
          R.id.widget_cell_extra_pay_2_11, R.id.widget_cell_extra_pay_2_12, R.id.widget_cell_extra_pay_2_13,
          R.id.widget_cell_extra_pay_2_14, R.id.widget_cell_extra_pay_2_15, R.id.widget_cell_extra_pay_2_16, R.id.widget_cell_extra_pay_2_17,
          R.id.widget_cell_extra_pay_2_18, R.id.widget_cell_extra_pay_2_19, R.id.widget_cell_extra_pay_2_20,
          R.id.widget_cell_extra_pay_2_21, R.id.widget_cell_extra_pay_2_22, R.id.widget_cell_extra_pay_2_23, R.id.widget_cell_extra_pay_2_24,
          R.id.widget_cell_extra_pay_2_25, R.id.widget_cell_extra_pay_2_26, R.id.widget_cell_extra_pay_2_27,
        ),
        intArrayOf(
          R.id.widget_cell_extra_pay_3_0, R.id.widget_cell_extra_pay_3_1, R.id.widget_cell_extra_pay_3_2, R.id.widget_cell_extra_pay_3_3,
          R.id.widget_cell_extra_pay_3_4, R.id.widget_cell_extra_pay_3_5, R.id.widget_cell_extra_pay_3_6,
          R.id.widget_cell_extra_pay_3_7, R.id.widget_cell_extra_pay_3_8, R.id.widget_cell_extra_pay_3_9, R.id.widget_cell_extra_pay_3_10,
          R.id.widget_cell_extra_pay_3_11, R.id.widget_cell_extra_pay_3_12, R.id.widget_cell_extra_pay_3_13,
          R.id.widget_cell_extra_pay_3_14, R.id.widget_cell_extra_pay_3_15, R.id.widget_cell_extra_pay_3_16, R.id.widget_cell_extra_pay_3_17,
          R.id.widget_cell_extra_pay_3_18, R.id.widget_cell_extra_pay_3_19, R.id.widget_cell_extra_pay_3_20,
          R.id.widget_cell_extra_pay_3_21, R.id.widget_cell_extra_pay_3_22, R.id.widget_cell_extra_pay_3_23, R.id.widget_cell_extra_pay_3_24,
          R.id.widget_cell_extra_pay_3_25, R.id.widget_cell_extra_pay_3_26, R.id.widget_cell_extra_pay_3_27,
        ),
        intArrayOf(
          R.id.widget_cell_extra_pay_4_0, R.id.widget_cell_extra_pay_4_1, R.id.widget_cell_extra_pay_4_2, R.id.widget_cell_extra_pay_4_3,
          R.id.widget_cell_extra_pay_4_4, R.id.widget_cell_extra_pay_4_5, R.id.widget_cell_extra_pay_4_6,
          R.id.widget_cell_extra_pay_4_7, R.id.widget_cell_extra_pay_4_8, R.id.widget_cell_extra_pay_4_9, R.id.widget_cell_extra_pay_4_10,
          R.id.widget_cell_extra_pay_4_11, R.id.widget_cell_extra_pay_4_12, R.id.widget_cell_extra_pay_4_13,
          R.id.widget_cell_extra_pay_4_14, R.id.widget_cell_extra_pay_4_15, R.id.widget_cell_extra_pay_4_16, R.id.widget_cell_extra_pay_4_17,
          R.id.widget_cell_extra_pay_4_18, R.id.widget_cell_extra_pay_4_19, R.id.widget_cell_extra_pay_4_20,
          R.id.widget_cell_extra_pay_4_21, R.id.widget_cell_extra_pay_4_22, R.id.widget_cell_extra_pay_4_23, R.id.widget_cell_extra_pay_4_24,
          R.id.widget_cell_extra_pay_4_25, R.id.widget_cell_extra_pay_4_26, R.id.widget_cell_extra_pay_4_27,
        ),
      )

    fun requestUpdate(context: Context) {
      val appContext = context.applicationContext
      val manager = AppWidgetManager.getInstance(appContext)
      val ids = manager.getAppWidgetIds(ComponentName(appContext, ShiftWidgetProvider::class.java))
      if (ids.isEmpty()) return
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        updateWidgetsInternal(appContext, manager, ids)
      }
    }

    private suspend fun updateWidgetsInternal(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetIds: IntArray,
    ) {
      val db = AppDatabase.getInstance(context)
      val dao = db.shiftDao()
      val shiftTypes = dao.getShiftTypesOnce()
      val shiftTypesById = shiftTypes.associateBy { it.id }
      val rules = dao.getScheduleRulesOnce()
      val entriesByEpochDay = dao.getAllDayEntriesOnce().associateBy { it.epochDay }
      val prefs = UserPreferencesRepository(context).preferencesFlow.first()

      val today = LocalDate.now()
      val mondayOfCurrentWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
      val monthTitle = Formatters.formatMonthYear(YearMonth.from(today))

      val openAppIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      val openAppPendingIntent =
        PendingIntent.getActivity(
          context,
          0,
          openAppIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val refreshIntent =
        Intent(context, ShiftWidgetProvider::class.java).apply {
          action = ACTION_MANUAL_REFRESH
        }
      val refreshPendingIntent =
        PendingIntent.getBroadcast(
          context,
          1,
          refreshIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val emptyBadgeColor = ContextCompat.getColor(context, R.color.widget_empty_badge)
      val primaryTextColor = ContextCompat.getColor(context, R.color.widget_text_primary)
      val secondaryTextColor = ContextCompat.getColor(context, R.color.widget_text_secondary)
      val accentColor = ContextCompat.getColor(context, R.color.widget_accent)
      val weekendRedColor = ContextCompat.getColor(context, R.color.widget_weekend_red)

      val titleFontSp =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> 14.5f
          CalendarFontSize.MEDIUM -> 16.0f
          CalendarFontSize.LARGE -> 18.0f
        }
      val dowFontSp =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> 10.5f
          CalendarFontSize.MEDIUM -> 11.5f
          CalendarFontSize.LARGE -> 13.0f
        }
      val dayNumFontSp =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> 11.5f
          CalendarFontSize.MEDIUM -> 13.0f
          CalendarFontSize.LARGE -> 15.0f
        }
      val payFontOffset =
        when (prefs.calendarFontSize) {
          CalendarFontSize.SMALL -> -1.0f
          CalendarFontSize.MEDIUM -> 0.0f
          CalendarFontSize.LARGE -> 1.5f
        }

      val bgAlphaByte = ((prefs.widgetBackgroundAlpha.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
      val emptyCellAlphaByte = (bgAlphaByte * 0.55f).roundToInt().coerceIn(48, 190)

      val isPortrait =
        context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

      for (appWidgetId in appWidgetIds) {
        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
        val maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeightDp)
        val effectiveHeightDp = if (isPortrait && maxHeightDp > 0) maxHeightDp else minHeightDp
        // Dynamically display 2 to 4 weeks depending on widget height (minimum 2 weeks)
        val visibleWeeks =
          when {
            effectiveHeightDp >= 450 -> 4
            effectiveHeightDp >= 330 -> 3
            else -> 2
          }

        val views = RemoteViews(context.packageName, R.layout.widget_shift_schedule)
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPendingIntent)
        views.setInt(R.id.widget_bg_image, "setImageAlpha", bgAlphaByte)
        views.setTextViewText(R.id.widget_title, monthTitle)
        views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, titleFontSp)

        for (dowIdx in 0..6) {
          val isRedDow =
            (dowIdx == 5 && prefs.highlightSaturday) ||
              (dowIdx == 6 && prefs.highlightSunday)
          views.setTextViewTextSize(dowIds[dowIdx], TypedValue.COMPLEX_UNIT_SP, dowFontSp)
          views.setTextColor(dowIds[dowIdx], if (isRedDow) weekendRedColor else secondaryTextColor)
        }

        views.setViewVisibility(R.id.widget_week_row_1, View.VISIBLE)
        views.setViewVisibility(R.id.widget_week_row_2, if (visibleWeeks >= 3) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_week_row_3, if (visibleWeeks >= 4) View.VISIBLE else View.GONE)

        val totalVisibleDays = visibleWeeks * 7
        for (offset in 0 until totalVisibleDays) {
          val date = mondayOfCurrentWeek.plusDays(offset.toLong())
          val resolved =
            ScheduleCalculator.resolveDay(
              targetDate = date,
              rules = rules,
              shiftTypesById = shiftTypesById,
              entriesByEpochDay = entriesByEpochDay,
              incomeMode = prefs.incomeMode,
            )

          val isRedWeekend =
            (date.dayOfWeek == DayOfWeek.SATURDAY && prefs.highlightSaturday) ||
              (date.dayOfWeek == DayOfWeek.SUNDAY && prefs.highlightSunday)
          val isHoliday = prefs.showHolidays && RussianHolidays.isHoliday(date)

          val isToday = date == today
          views.setTextViewText(numIds[offset], date.dayOfMonth.toString())
          views.setTextViewTextSize(numIds[offset], TypedValue.COMPLEX_UNIT_SP, dayNumFontSp)
          views.setTextColor(
            numIds[offset],
            when {
              isToday -> Color.WHITE
              isHoliday || isRedWeekend -> weekendRedColor
              else -> primaryTextColor
            },
          )
          views.setViewVisibility(
            holidayDotIds[offset],
            if (isHoliday) View.VISIBLE else View.GONE,
          )
          views.setViewVisibility(
            todayRingIds[offset],
            if (isToday) View.VISIBLE else View.GONE,
          )
          views.setViewVisibility(
            todayNumBgIds[offset],
            if (isToday) View.VISIBLE else View.GONE,
          )

          val shift = resolved.effectiveShift
          if (shift != null) {
            val shiftColorInt = shift.colorHex.toInt()
            views.setInt(bgIds[offset], "setColorFilter", shiftColorInt)
            views.setInt(bgIds[offset], "setImageAlpha", 95)
          } else {
            views.setInt(bgIds[offset], "setColorFilter", emptyBadgeColor)
            views.setInt(bgIds[offset], "setImageAlpha", emptyCellAlphaByte)
          }

          val cellPills =
            buildCalendarCellPills(
              mainEarnings = resolved.mainEarnings,
              additionalIncomes = resolved.additionalIncomes,
              maxElements = prefs.calendarElementCount,
            )
          val mainPill = cellPills.firstOrNull { !it.isExtra }
          val extraPills = cellPills.filter { it.isExtra }
          val multiPenalty = if (cellPills.size >= 3) -1.0f else 0f

          if (mainPill != null) {
            val fullText = Formatters.formatFullCellMoney(mainPill.amount, prefs.currency.symbol)
            val basePillSizeSp =
              when {
                fullText.length >= 10 -> 7.0f
                fullText.length >= 8 -> 8.0f
                fullText.length >= 7 -> 9.0f
                else -> 10.0f
              }
            val pillSizeSp = (basePillSizeSp + payFontOffset + multiPenalty).coerceAtLeast(6.0f)
            val pillColor =
              if (shift != null) lightenColor(shift.colorHex.toInt(), 0.24f) else accentColor
            val pillTextColor =
              if (isLightColor(pillColor)) Color.parseColor("#0F172A") else Color.WHITE

            views.setViewVisibility(payBoxIds[offset], View.VISIBLE)
            views.setInt(payBgIds[offset], "setColorFilter", pillColor)
            views.setInt(payBgIds[offset], "setImageAlpha", 242)
            views.setTextViewText(payIds[offset], fullText)
            views.setTextViewTextSize(payIds[offset], TypedValue.COMPLEX_UNIT_SP, pillSizeSp)
            views.setTextColor(payIds[offset], pillTextColor)
          } else {
            views.setViewVisibility(payBoxIds[offset], View.GONE)
          }

          for (slotIdx in extraPaySlotIds.indices) {
            val viewId = extraPaySlotIds[slotIdx][offset]
            val extra = extraPills.getOrNull(slotIdx)
            if (extra != null) {
              val extraText = Formatters.formatFullCellMoney(extra.amount, prefs.currency.symbol)
              val baseExtraSp =
                when {
                  extraText.length >= 10 -> 6.5f
                  extraText.length >= 8 -> 7.5f
                  extraText.length >= 7 -> 8.0f
                  else -> 9.0f
                }
              val extraSizeSp = (baseExtraSp + payFontOffset + multiPenalty).coerceAtLeast(6.0f)
              views.setViewVisibility(viewId, View.VISIBLE)
              views.setTextViewText(viewId, extraText)
              views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, extraSizeSp)
            } else {
              views.setViewVisibility(viewId, View.GONE)
            }
          }
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
      }
    }

    private fun lightenColor(color: Int, fraction: Float): Int {
      val r = (Color.red(color) + (255 - Color.red(color)) * fraction).roundToInt().coerceIn(0, 255)
      val g = (Color.green(color) + (255 - Color.green(color)) * fraction).roundToInt().coerceIn(0, 255)
      val b = (Color.blue(color) + (255 - Color.blue(color)) * fraction).roundToInt().coerceIn(0, 255)
      return Color.rgb(r, g, b)
    }

    private fun isLightColor(color: Int): Boolean {
      val r = Color.red(color) / 255.0
      val g = Color.green(color) / 255.0
      val b = Color.blue(color) / 255.0
      val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
      return luminance > 0.58
    }
  }
}
