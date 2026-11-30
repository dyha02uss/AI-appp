package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "smeny_prefs")

class UserPreferencesRepository(private val context: Context) {
  private object Keys {
    val CURRENCY = stringPreferencesKey("currency_code")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val INCOME_MODE = stringPreferencesKey("income_mode")
    val WIDGET_BG_ALPHA = intPreferencesKey("widget_bg_alpha")
    val SHOW_WEEK_NUMBERS = booleanPreferencesKey("show_week_numbers")
    val SHOW_HOLIDAYS = booleanPreferencesKey("show_holidays")
    val HIGHLIGHT_SATURDAY = booleanPreferencesKey("highlight_saturday")
    val HIGHLIGHT_SUNDAY = booleanPreferencesKey("highlight_sunday")
    val CALENDAR_FONT_SIZE = stringPreferencesKey("calendar_font_size")
    val CELL_FILL_PERCENT = intPreferencesKey("cell_fill_percent")
    val CALENDAR_ELEMENT_COUNT = intPreferencesKey("calendar_element_count")
  }

  val preferencesFlow: Flow<AppPreferences> =
    context.dataStore.data.map { prefs ->
      val storedFill = prefs[Keys.CELL_FILL_PERCENT] ?: 25
      val normalizedFill =
        when (storedFill) {
          0, 25, 50, 100 -> storedFill
          else -> 25
        }
      AppPreferences(
        currency = CurrencyOption.RUB,
        themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
        incomeMode = IncomeMode.fromKey(prefs[Keys.INCOME_MODE]),
        widgetBackgroundAlpha = (prefs[Keys.WIDGET_BG_ALPHA] ?: 90).coerceIn(0, 100),
        showWeekNumbers = prefs[Keys.SHOW_WEEK_NUMBERS] ?: false,
        showHolidays = prefs[Keys.SHOW_HOLIDAYS] ?: true,
        highlightSaturday = prefs[Keys.HIGHLIGHT_SATURDAY] ?: true,
        highlightSunday = prefs[Keys.HIGHLIGHT_SUNDAY] ?: true,
        calendarFontSize = CalendarFontSize.fromKey(prefs[Keys.CALENDAR_FONT_SIZE]),
        cellFillPercent = normalizedFill,
        calendarElementCount = (prefs[Keys.CALENDAR_ELEMENT_COUNT] ?: 2).coerceIn(2, 5),
      )
    }

  suspend fun setCurrency(currency: CurrencyOption) {
    context.dataStore.edit { it[Keys.CURRENCY] = CurrencyOption.RUB.code }
  }

  suspend fun setThemeMode(themeMode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = themeMode.key }
  }

  suspend fun setIncomeMode(incomeMode: IncomeMode) {
    context.dataStore.edit { it[Keys.INCOME_MODE] = incomeMode.key }
  }

  suspend fun setWidgetBackgroundAlpha(alphaPercent: Int) {
    context.dataStore.edit { it[Keys.WIDGET_BG_ALPHA] = alphaPercent.coerceIn(0, 100) }
  }

  suspend fun setShowWeekNumbers(enabled: Boolean) {
    context.dataStore.edit { it[Keys.SHOW_WEEK_NUMBERS] = enabled }
  }

  suspend fun setShowHolidays(enabled: Boolean) {
    context.dataStore.edit { it[Keys.SHOW_HOLIDAYS] = enabled }
  }

  suspend fun setHighlightSaturday(enabled: Boolean) {
    context.dataStore.edit { it[Keys.HIGHLIGHT_SATURDAY] = enabled }
  }

  suspend fun setHighlightSunday(enabled: Boolean) {
    context.dataStore.edit { it[Keys.HIGHLIGHT_SUNDAY] = enabled }
  }

  suspend fun setCalendarFontSize(fontSize: CalendarFontSize) {
    context.dataStore.edit { it[Keys.CALENDAR_FONT_SIZE] = fontSize.key }
  }

  suspend fun setCellFillPercent(percent: Int) {
    val valid = if (percent in listOf(0, 25, 50, 100)) percent else 25
    context.dataStore.edit { it[Keys.CELL_FILL_PERCENT] = valid }
  }

  suspend fun setCalendarElementCount(count: Int) {
    context.dataStore.edit { it[Keys.CALENDAR_ELEMENT_COUNT] = count.coerceIn(2, 5) }
  }

  suspend fun applyPreferences(preferences: AppPreferences) {
    context.dataStore.edit { prefs ->
      prefs[Keys.CURRENCY] = CurrencyOption.RUB.code
      prefs[Keys.THEME_MODE] = preferences.themeMode.key
      prefs[Keys.INCOME_MODE] = preferences.incomeMode.key
      prefs[Keys.WIDGET_BG_ALPHA] = preferences.widgetBackgroundAlpha.coerceIn(0, 100)
      prefs[Keys.SHOW_WEEK_NUMBERS] = preferences.showWeekNumbers
      prefs[Keys.SHOW_HOLIDAYS] = preferences.showHolidays
      prefs[Keys.HIGHLIGHT_SATURDAY] = preferences.highlightSaturday
      prefs[Keys.HIGHLIGHT_SUNDAY] = preferences.highlightSunday
      prefs[Keys.CALENDAR_FONT_SIZE] = preferences.calendarFontSize.key
      prefs[Keys.CELL_FILL_PERCENT] =
        if (preferences.cellFillPercent in listOf(0, 25, 50, 100)) preferences.cellFillPercent else 25
      prefs[Keys.CALENDAR_ELEMENT_COUNT] = preferences.calendarElementCount.coerceIn(2, 5)
    }
  }

  suspend fun applySyncedPreferences(preferences: AppPreferences) {
    context.dataStore.edit { prefs ->
      prefs[Keys.CURRENCY] = CurrencyOption.RUB.code
      prefs[Keys.THEME_MODE] = preferences.themeMode.key
      prefs[Keys.INCOME_MODE] = preferences.incomeMode.key
    }
  }
}
