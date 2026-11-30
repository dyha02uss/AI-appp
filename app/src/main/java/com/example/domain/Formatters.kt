package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToLong

object Formatters {
  private val ruLocale = Locale.forLanguageTag("ru-RU")

  private val integerFormat =
    DecimalFormat("#,##0", DecimalFormatSymbols(ruLocale).apply { groupingSeparator = ' ' })

  private val decimalFormat =
    DecimalFormat("#,##0.##", DecimalFormatSymbols(ruLocale).apply {
      groupingSeparator = ' '
      decimalSeparator = ','
    })

  private val monthsNominative =
    listOf(
      "Январь",
      "Февраль",
      "Март",
      "Апрель",
      "Май",
      "Июнь",
      "Июль",
      "Август",
      "Сентябрь",
      "Октябрь",
      "Ноябрь",
      "Декабрь",
    )

  private val monthsShort =
    listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")

  private val monthsGenitive =
    listOf(
      "января",
      "февраля",
      "марта",
      "апреля",
      "мая",
      "июня",
      "июля",
      "августа",
      "сентября",
      "октября",
      "ноября",
      "декабря",
    )

  private val weekDaysFull =
    mapOf(
      DayOfWeek.MONDAY to "Понедельник",
      DayOfWeek.TUESDAY to "Вторник",
      DayOfWeek.WEDNESDAY to "Среда",
      DayOfWeek.THURSDAY to "Четверг",
      DayOfWeek.FRIDAY to "Пятница",
      DayOfWeek.SATURDAY to "Суббота",
      DayOfWeek.SUNDAY to "Воскресенье",
    )

  val weekDaysShort = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

  fun monthName(month: Month): String = monthsNominative[month.value - 1]

  fun monthShortName(month: Month): String = monthsShort[month.value - 1]

  fun formatMonthYear(yearMonth: YearMonth): String =
    "${monthName(yearMonth.month)} ${yearMonth.year}"

  fun formatFullDateRu(date: LocalDate): String {
    val dow = weekDaysFull[date.dayOfWeek].orEmpty()
    val monthGen = monthsGenitive[date.monthValue - 1]
    return "$dow, ${date.dayOfMonth} $monthGen ${date.year}"
  }

  fun formatShortDate(date: LocalDate): String =
    "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)

  fun formatNumber(amount: Double): String {
    val rounded = amount.roundToLong()
    return if (kotlin.math.abs(amount - rounded) < 0.01) {
      integerFormat.format(rounded)
    } else {
      decimalFormat.format(amount)
    }
  }

  fun formatMoney(amount: Double, currencySymbol: String): String {
    return "${formatNumber(amount)} $currencySymbol"
  }

  fun formatFullCellMoney(amount: Double, currencySymbol: String): String {
    return "${formatNumber(amount)}$currencySymbol"
  }

  fun formatCompactCellMoney(amount: Double, currencySymbol: String): String {
    return when {
      amount >= 1_000_000.0 -> "%.1fМ".format(Locale.US, amount / 1_000_000.0).replace(".0", "")
      amount >= 10_000.0 -> "${(amount / 1_000.0).roundToLong()}к"
      amount >= 1_000.0 -> {
        val k = amount / 1_000.0
        val roundedOneDec = (k * 10.0).roundToLong() / 10.0
        if (roundedOneDec % 1.0 == 0.0) {
          "${roundedOneDec.toInt()}к"
        } else {
          "${roundedOneDec}к"
        }
      }
      else -> "${amount.roundToLong()}$currencySymbol"
    }
  }

  fun formatHours(hours: Double): String {
    val rounded = hours.roundToLong()
    val text =
      if (kotlin.math.abs(hours - rounded) < 0.01) {
        rounded.toString()
      } else {
        decimalFormat.format(hours)
      }
    return "$text ч"
  }

  fun formatTimeMinutes(minutes: Int): String {
    val normalized = ((minutes % 1440) + 1440) % 1440
    val h = normalized / 60
    val m = normalized % 60
    return "%02d:%02d".format(h, m)
  }

  fun formatShiftCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word =
      when {
        mod100 in 11..14 -> "смен"
        mod10 == 1 -> "смена"
        mod10 in 2..4 -> "смены"
        else -> "смен"
      }
    return "$count $word"
  }

  fun formatInputNumber(value: Double): String {
    val rounded = value.roundToLong()
    return if (kotlin.math.abs(value - rounded) < 0.001) {
      rounded.toString()
    } else {
      value.toString()
    }
  }
}
