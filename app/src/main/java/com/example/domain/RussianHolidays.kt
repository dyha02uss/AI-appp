package com.example.domain

import java.time.LocalDate
import java.time.Month

object RussianHolidays {
  /**
   * Returns the official Russian Federation public holiday name (ТК РФ ст. 112)
   * for [date], or null if [date] is not a public holiday.
   */
  fun getHolidayName(date: LocalDate): String? =
    when (date.month) {
      Month.JANUARY ->
        when (date.dayOfMonth) {
          in 1..6, 8 -> "Новогодние каникулы"
          7 -> "Рождество Христово"
          else -> null
        }
      Month.FEBRUARY ->
        if (date.dayOfMonth == 23) "День защитника Отечества" else null
      Month.MARCH ->
        if (date.dayOfMonth == 8) "Международный женский день" else null
      Month.MAY ->
        when (date.dayOfMonth) {
          1 -> "Праздник Весны и Труда"
          9 -> "День Победы"
          else -> null
        }
      Month.JUNE ->
        if (date.dayOfMonth == 12) "День России" else null
      Month.NOVEMBER ->
        if (date.dayOfMonth == 4) "День народного единства" else null
      else -> null
    }

  fun isHoliday(date: LocalDate): Boolean = getHolidayName(date) != null
}
