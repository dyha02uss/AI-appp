package com.example

import com.example.data.ai.LocalCalendarOcrParser
import com.example.data.ai.NalabeScreenshotAnalyzer
import com.example.data.ai.OcrToken
import com.example.data.backup.BackupManager
import com.example.data.backup.NalabeImporter
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.data.prefs.ThemeMode
import com.example.domain.AdditionalIncomeCodec
import com.example.domain.AdditionalIncomeItem
import com.example.domain.Formatters
import com.example.domain.RussianHolidays
import com.example.domain.ScheduleCalculator
import com.example.domain.buildCalendarCellPills
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class ScheduleCalculatorTest {

  private val defaults = ShiftTypeEntity.defaults().associateBy { it.id }

  @Test
  fun `default shift types exclude Отсыпной, Подработка, and Ночь`() {
    val names = ShiftTypeEntity.defaults().map { it.name }
    assertEquals(listOf("День", "Выходной", "Отпуск"), names)
  }

  @Test
  fun `cycle 2_1 and 4_2 resolve accurately 10 years ahead`() {
    val start = LocalDate.of(2026, 1, 1)
    // 2/1: Д(1), Д(1), В(2)
    val rule21 =
      ScheduleRuleEntity(
        id = 1L,
        name = "2/1",
        startDateEpochDay = start.toEpochDay(),
        patternShiftTypeIdsCsv = "1,1,2",
      )

    assertEquals("Д", ScheduleCalculator.resolveScheduledShift(start, listOf(rule21), defaults)?.shortCode)
    assertEquals("Д", ScheduleCalculator.resolveScheduledShift(start.plusDays(1), listOf(rule21), defaults)?.shortCode)
    assertEquals("В", ScheduleCalculator.resolveScheduledShift(start.plusDays(2), listOf(rule21), defaults)?.shortCode)
    assertEquals("Д", ScheduleCalculator.resolveScheduledShift(start.plusDays(3), listOf(rule21), defaults)?.shortCode)

    // 4/2: Д,Д,Д,Д,В,В
    val rule42 =
      ScheduleRuleEntity(
        id = 2L,
        name = "4/2",
        startDateEpochDay = start.toEpochDay(),
        patternShiftTypeIdsCsv = "1,1,1,1,2,2",
      )
    val tenYearsLater = start.plusYears(10)
    val idx = ((ChronoUnit.DAYS.between(start, tenYearsLater)) % 6).toInt()
    val expected = listOf("Д", "Д", "Д", "Д", "В", "В")[idx]
    assertEquals(
      expected,
      ScheduleCalculator.resolveScheduledShift(tenYearsLater, listOf(rule42), defaults)?.shortCode,
    )
  }

  @Test
  fun `future schedule rule does not overwrite past schedule history`() {
    val pastRule =
      ScheduleRuleEntity(
        id = 1L,
        name = "Старый",
        startDateEpochDay = LocalDate.of(2026, 1, 1).toEpochDay(),
        patternShiftTypeIdsCsv = "1,2", // Д, В
      )
    val futureRule =
      ScheduleRuleEntity(
        id = 2L,
        name = "Новый",
        startDateEpochDay = LocalDate.of(2027, 1, 1).toEpochDay(),
        patternShiftTypeIdsCsv = "3,2", // ОТ, В
      )
    val rules = listOf(pastRule, futureRule)

    assertEquals(
      "Д",
      ScheduleCalculator.resolveScheduledShift(LocalDate.of(2026, 12, 31), rules, defaults)?.shortCode,
    )
    assertEquals(
      "ОТ",
      ScheduleCalculator.resolveScheduledShift(LocalDate.of(2027, 1, 1), rules, defaults)?.shortCode,
    )
  }

  @Test
  fun `manual override and bonus apply on top of calculated cycle`() {
    val start = LocalDate.of(2026, 11, 1)
    val rule =
      ScheduleRuleEntity(
        id = 1L,
        name = "2/2",
        startDateEpochDay = start.toEpochDay(),
        patternShiftTypeIdsCsv = "1,1,2,2",
      )
    val overrideDay = LocalDate.of(2026, 11, 3) // scheduled В(2), overridden to Д(1)
    val entry =
      DayEntryEntity(
        epochDay = overrideDay.toEpochDay(),
        overrideShiftTypeId = 1L,
        bonusPay = 1500.0,
        actualHours = 10.0,
        note = "Вышел на замену",
      )

    val resolved =
      ScheduleCalculator.resolveDay(
        targetDate = overrideDay,
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = mapOf(entry.epochDay to entry),
        incomeMode = IncomeMode.AUTO_FROM_SHIFT,
      )

    assertTrue(resolved.isManualOverride)
    assertEquals("Д", resolved.effectiveShift?.shortCode)
    assertEquals(10.0, resolved.hoursWorked, 0.001)
    assertEquals(4500.0 + 1500.0, resolved.totalEarnings, 0.001)
    assertTrue(resolved.hasNote)

    val manualResolved =
      ScheduleCalculator.resolveDay(
        targetDate = overrideDay,
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = mapOf(entry.epochDay to entry),
        incomeMode = IncomeMode.MANUAL,
      )
    assertEquals(1500.0, manualResolved.totalEarnings, 0.001)
  }

  @Test
  fun `monthly analytics aggregate accurately`() {
    val start = LocalDate.of(2026, 11, 1)
    val rule =
      ScheduleRuleEntity(
        id = 1L,
        name = "Д-В",
        startDateEpochDay = start.toEpochDay(),
        patternShiftTypeIdsCsv = "1,2",
      )
    val summary =
      ScheduleCalculator.calculateMonthSummary(
        yearMonth = YearMonth.of(2026, 11),
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = emptyMap(),
        incomeMode = IncomeMode.AUTO_FROM_SHIFT,
      )
    assertEquals(15, summary.shiftsWorked)
    assertEquals(15 * 11.5, summary.totalHours, 0.001)
    assertEquals(15 * 4500.0, summary.totalIncome, 0.001)
  }

  @Test
  fun `backup json round trip preserves all data`() {
    val manager = BackupManager()
    val prefs =
      AppPreferences(
        CurrencyOption.KZT,
        ThemeMode.AMOLED_DARK,
        IncomeMode.MANUAL,
        calendarElementCount = 4,
      )
    val types = ShiftTypeEntity.defaults()
    val rules = listOf(ScheduleRuleEntity(1L, "2/2", 20000L, "1,1,2,2", 123456L))
    val extrasJson = AdditionalIncomeCodec.encode(listOf(AdditionalIncomeItem(1200.0, "Доплата")))
    val entries =
      listOf(
        DayEntryEntity(
          epochDay = 20005L,
          overrideShiftTypeId = 1L,
          isExplicitlyNoShift = false,
          basePay = 4000.0,
          bonusPay = 500.0,
          actualHours = 9.0,
          note = "Тест",
          updatedAt = 123456L,
          additionalIncomesJson = extrasJson,
        ),
      )

    val json = manager.serialize(prefs, types, rules, entries)
    val parsed = manager.deserialize(json)

    assertEquals(CurrencyOption.KZT, parsed.preferences.currency)
    assertEquals(ThemeMode.AMOLED_DARK, parsed.preferences.themeMode)
    assertEquals(IncomeMode.MANUAL, parsed.preferences.incomeMode)
    assertEquals(4, parsed.preferences.calendarElementCount)
    assertEquals(types.size, parsed.shiftTypes.size)
    assertEquals(rules.size, parsed.scheduleRules.size)
    assertEquals(entries.size, parsed.dayEntries.size)
    assertEquals("Тест", parsed.dayEntries.first().note)
    assertEquals(extrasJson, parsed.dayEntries.first().additionalIncomesJson)
  }

  @Test
  fun `nalabe importer parses json, csv, and ics formats`() {
    val importer = NalabeImporter()
    val existing = ShiftTypeEntity.defaults()

    // 1. Nalabe JSON
    val nalabeJson =
      """
      {
        "shiftTypes": [
          {"id": "s1", "name": "Смена 12ч", "code": "С1", "color": "#10B981", "hours": 12, "rate": 5000}
        ],
        "days": [
          {"date": "2026-11-27", "shiftTypeId": "s1", "pay": 5000, "bonus": 500, "note": "Из Nalabe"}
        ]
      }
      """.trimIndent()
    val jsonRes = importer.parse(nalabeJson, existing)
    assertEquals(1, jsonRes.dayEntries.size)
    assertEquals("Из Nalabe", jsonRes.dayEntries.first().note)
    assertEquals(5000.0, jsonRes.dayEntries.first().basePay!!, 0.001)

    // 2. Nalabe CSV
    val nalabeCsv =
      """
      Дата;Смена;Часы;Доход;Заметка
      28.11.2026;День;11,5;4500;Обычная смена
      29.11.2026;Выходной;0;0;Отдых
      """.trimIndent()
    val csvRes = importer.parse(nalabeCsv, existing)
    assertEquals(2, csvRes.dayEntries.size)
    assertEquals(1L, csvRes.dayEntries.first().overrideShiftTypeId)

    // 3. Nalabe ICS
    val nalabeIcs =
      """
      BEGIN:VCALENDAR
      VERSION:2.0
      BEGIN:VEVENT
      DTSTART:20261130T080000
      DTEND:20261130T200000
      SUMMARY:День
      DESCRIPTION:Утренняя смена
      END:VEVENT
      END:VCALENDAR
      """.trimIndent()
    val icsRes = importer.parse(nalabeIcs, existing)
    assertEquals(1, icsRes.dayEntries.size)
    assertEquals(12.0, icsRes.dayEntries.first().actualHours!!, 0.001)
    assertEquals("Утренняя смена", icsRes.dayEntries.first().note)
  }

  @Test
  fun `money formatters separate thousands with spaces`() {
    assertEquals("2 000₽", Formatters.formatFullCellMoney(2000.0, "₽"))
    assertEquals("10 000₽", Formatters.formatFullCellMoney(10000.0, "₽"))
    assertEquals("100 000₽", Formatters.formatFullCellMoney(100000.0, "₽"))
    assertEquals("2 000 ₽", Formatters.formatMoney(2000.0, "₽"))
    assertEquals("100 000 ₽", Formatters.formatMoney(100000.0, "₽"))
    assertEquals("10 000,5₽", Formatters.formatFullCellMoney(10000.5, "₽"))
  }

  @Test
  fun `russian holidays detect official state holidays`() {
    assertEquals("Новогодние каникулы", RussianHolidays.getHolidayName(LocalDate.of(2026, 1, 1)))
    assertEquals("Рождество Христово", RussianHolidays.getHolidayName(LocalDate.of(2026, 1, 7)))
    assertEquals("День защитника Отечества", RussianHolidays.getHolidayName(LocalDate.of(2026, 2, 23)))
    assertEquals("Международный женский день", RussianHolidays.getHolidayName(LocalDate.of(2026, 3, 8)))
    assertEquals("Праздник Весны и Труда", RussianHolidays.getHolidayName(LocalDate.of(2026, 5, 1)))
    assertEquals("День Победы", RussianHolidays.getHolidayName(LocalDate.of(2026, 5, 9)))
    assertEquals("День России", RussianHolidays.getHolidayName(LocalDate.of(2026, 6, 12)))
    assertEquals("День народного единства", RussianHolidays.getHolidayName(LocalDate.of(2026, 11, 4)))
    assertEquals(null, RussianHolidays.getHolidayName(LocalDate.of(2026, 5, 10)))
  }

  @Test
  fun `screenshot analyzer parses year, month, day, and amounts`() {
    val analyzer = NalabeScreenshotAnalyzer()
    val json =
      """
      {
        "detectedYear": 2026,
        "detectedMonth": 10,
        "days": [
          {"year": 2026, "month": 10, "day": 3, "amount": 4500.0, "hours": 11.5, "shiftLabel": "День"},
          {"day": 14, "amount": 10200.5}
        ]
      }
      """.trimIndent()

    val result =
      analyzer.parseJsonResult(
        rawJson = json,
        today = LocalDate.of(2026, 11, 29),
        fallbackYearMonth = java.time.YearMonth.of(2026, 10),
      )

    assertEquals(java.time.YearMonth.of(2026, 10), result.targetYearMonth)
    assertEquals(true, result.detectedFromScreenshot)
    assertEquals(2, result.days.size)
    assertEquals(3, result.days[0].dayOfMonth)
    assertEquals(4500.0, result.days[0].amount, 0.001)
    assertEquals(14, result.days[1].dayOfMonth)
    assertEquals(10200.5, result.days[1].amount, 0.001)
  }

  @Test
  fun `local ocr parser extracts november 2026 and all 20 daily salaries from calendar grid`() {
    val w = 1080
    val h = 2400
    fun colX(col: Int): Int = (w * (0.04f + col * 0.137f)).toInt() + 50
    fun tok(text: String, col: Int, yPct: Float): OcrToken {
      val cx = colX(col)
      val cy = (h * yPct).toInt()
      return OcrToken(text, cx - 35, cy - 18, cx + 35, cy + 18)
    }

    val tokens =
      mutableListOf(
        OcrToken("< 2026", 40, (h * 0.055f).toInt(), 210, (h * 0.075f).toInt()),
        OcrToken("Ноябрь", 840, (h * 0.125f).toInt(), 1040, (h * 0.15f).toInt()),
        tok("1", 6, 0.185f),
      )

    // Week rows (intentionally omit "3" and "29" as circles might obscure OCR)
    val rowYs = listOf(0.305f, 0.42f, 0.54f, 0.655f)
    for (r in rowYs.indices) {
      val startDay = 2 + r * 7
      for (c in 0..6) {
        val day = startDay + c
        if (day != 3 && day != 29) {
          tokens.add(tok(day.toString(), c, rowYs[r]))
        }
      }
    }
    tokens.add(tok("30", 0, 0.77f))

    // Green salary pills matching user screenshot
    val salaries =
      listOf(
        Triple(0, 0.348f, "+27 000"),
        Triple(1, 0.348f, "+28 000"),
        Triple(2, 0.348f, "+34 000"),
        Triple(3, 0.348f, "+29 000"),
        Triple(6, 0.348f, "+23 000"),
        Triple(0, 0.465f, "+20 000"),
        Triple(1, 0.465f, "+25 000"),
        Triple(2, 0.465f, "+23 000"),
        Triple(5, 0.465f, "+18 000"),
        Triple(6, 0.465f, "+20 000"),
        Triple(0, 0.582f, "+18 000"),
        Triple(1, 0.582f, "+22 000"),
        Triple(4, 0.582f, "+10 000"),
        Triple(5, 0.582f, "+13 500"),
        Triple(6, 0.582f, "+12 000"),
        Triple(0, 0.700f, "+7 000"),
        Triple(3, 0.700f, "+11 000"),
        Triple(4, 0.700f, "+10 000"),
        Triple(5, 0.700f, "+10 000"),
        Triple(6, 0.700f, "+6 500"),
      )
    for ((c, y, txt) in salaries) {
      tokens.add(tok(txt, c, y))
    }

    val parser = LocalCalendarOcrParser()
    val parsed =
      parser.parseTokens(
        tokens = tokens,
        imageWidth = w,
        imageHeight = h,
        today = LocalDate.of(2026, 11, 29),
        fallbackYearMonth = java.time.YearMonth.of(2026, 10),
      )

    assertEquals(java.time.YearMonth.of(2026, 11), parsed.targetYearMonth)
    assertEquals(20, parsed.days.size)
    assertEquals(2, parsed.days.first().dayOfMonth)
    assertEquals(27000.0, parsed.days.first().amount, 0.001)
    assertEquals(28000.0, parsed.days.first { it.dayOfMonth == 3 }.amount, 0.001)
    assertEquals(6500.0, parsed.days.first { it.dayOfMonth == 29 }.amount, 0.001)
  }

  @Test
  fun `additional income codec filters invalid items and preserves labels`() {
    val encoded =
      AdditionalIncomeCodec.encode(
        listOf(
          AdditionalIncomeItem(1500.0, "  Подработка  "),
          AdditionalIncomeItem(0.0, "Нулевой"),
          AdditionalIncomeItem(-200.0, "Минус"),
          AdditionalIncomeItem(800.0, "Чаевые"),
        ),
      )
    val decoded = AdditionalIncomeCodec.parse(encoded)
    assertEquals(2, decoded.size)
    assertEquals(1500.0, decoded[0].amount, 0.001)
    assertEquals("Подработка", decoded[0].label)
    assertEquals(800.0, decoded[1].amount, 0.001)
    assertEquals("Чаевые", decoded[1].label)
    assertEquals("", AdditionalIncomeCodec.encode(emptyList()))
    assertEquals(emptyList<AdditionalIncomeItem>(), AdditionalIncomeCodec.parse(""))
  }

  @Test
  fun `buildCalendarCellPills respects element limits 2 to 5 and sums overflow extras`() {
    val extras =
      listOf(
        AdditionalIncomeItem(500.0, "1"),
        AdditionalIncomeItem(700.0, "2"),
        AdditionalIncomeItem(900.0, "3"),
        AdditionalIncomeItem(1100.0, "4"),
      )

    // Limit = 2 -> 1 main + 1 merged extra (500+700+900+1100 = 3200)
    val pillsLimit2 = buildCalendarCellPills(4500.0, extras, maxElements = 2)
    assertEquals(2, pillsLimit2.size)
    assertFalse(pillsLimit2[0].isExtra)
    assertEquals(4500.0, pillsLimit2[0].amount, 0.001)
    assertTrue(pillsLimit2[1].isExtra)
    assertEquals(3200.0, pillsLimit2[1].amount, 0.001)

    // Limit = 3 -> 1 main + first extra (500) + tail sum (2700)
    val pillsLimit3 = buildCalendarCellPills(4500.0, extras, maxElements = 3)
    assertEquals(3, pillsLimit3.size)
    assertEquals(500.0, pillsLimit3[1].amount, 0.001)
    assertEquals(2700.0, pillsLimit3[2].amount, 0.001)

    // Limit = 5 -> 1 main + all 4 extras separately
    val pillsLimit5 = buildCalendarCellPills(4500.0, extras, maxElements = 5)
    assertEquals(5, pillsLimit5.size)
    assertEquals(listOf(4500.0, 500.0, 700.0, 900.0, 1100.0), pillsLimit5.map { it.amount })
    assertEquals(listOf(false, true, true, true, true), pillsLimit5.map { it.isExtra })
  }

  @Test
  fun `schedule calculator tracks main vs additional income separately without inflating shifts`() {
    val start = LocalDate.of(2026, 11, 1) // 11/1 = Д, 11/2 = В
    val rule =
      ScheduleRuleEntity(
        id = 1L,
        name = "Д-В",
        startDateEpochDay = start.toEpochDay(),
        patternShiftTypeIdsCsv = "1,2",
      )
    val workDayEntry =
      DayEntryEntity(
        epochDay = LocalDate.of(2026, 11, 1).toEpochDay(),
        additionalIncomesJson = AdditionalIncomeCodec.encode(listOf(AdditionalIncomeItem(1500.0, "Подработка"))),
      )
    val restDayEntry =
      DayEntryEntity(
        epochDay = LocalDate.of(2026, 11, 2).toEpochDay(),
        additionalIncomesJson = AdditionalIncomeCodec.encode(listOf(AdditionalIncomeItem(2000.0, "Кэшбэк"))),
      )
    val entries = mapOf(workDayEntry.epochDay to workDayEntry, restDayEntry.epochDay to restDayEntry)

    val resolvedRest =
      ScheduleCalculator.resolveDay(
        targetDate = LocalDate.of(2026, 11, 2),
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = entries,
        incomeMode = IncomeMode.AUTO_FROM_SHIFT,
      )
    assertEquals(0.0, resolvedRest.mainEarnings, 0.001)
    assertEquals(2000.0, resolvedRest.additionalIncomeTotal, 0.001)
    assertEquals(2000.0, resolvedRest.totalEarnings, 0.001)

    val monthSummary =
      ScheduleCalculator.calculateMonthSummary(
        yearMonth = YearMonth.of(2026, 11),
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = entries,
        incomeMode = IncomeMode.AUTO_FROM_SHIFT,
      )
    assertEquals(15, monthSummary.shiftsWorked) // rest day extra income does not inflate shiftsWorked
    assertEquals(15 * 4500.0, monthSummary.mainIncome, 0.001)
    assertEquals(3500.0, monthSummary.additionalIncome, 0.001)
    assertEquals(15 * 4500.0 + 3500.0, monthSummary.totalIncome, 0.001)

    val yearSummary =
      ScheduleCalculator.calculateYearSummary(
        year = 2026,
        rules = listOf(rule),
        shiftTypesById = defaults,
        entriesByEpochDay = entries,
        incomeMode = IncomeMode.AUTO_FROM_SHIFT,
      )
    val novSummary = yearSummary.monthlySummaries[10]
    val decSummary = yearSummary.monthlySummaries[11]
    assertEquals(monthSummary.mainIncome, novSummary.mainIncome, 0.001)
    assertEquals(16 * 4500.0, decSummary.mainIncome, 0.001)
    assertEquals((15 + 16) * 4500.0, yearSummary.totalMainIncome, 0.001)
    assertEquals(3500.0, yearSummary.totalAdditionalIncome, 0.001)
    assertEquals((15 + 16) * 4500.0 + 3500.0, yearSummary.totalIncome, 0.001)
  }
}
