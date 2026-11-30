package com.example.domain

import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.IncomeMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class ResolvedDay(
  val date: LocalDate,
  val scheduledShift: ShiftTypeEntity?,
  val effectiveShift: ShiftTypeEntity?,
  val isManualOverride: Boolean,
  val entry: DayEntryEntity?,
  val hoursWorked: Double,
  val basePay: Double,
  val bonusPay: Double,
  val totalEarnings: Double,
  val note: String,
  val mainEarnings: Double = (basePay + bonusPay).coerceAtLeast(0.0),
  val additionalIncomes: List<AdditionalIncomeItem> = emptyList(),
  val additionalIncomeTotal: Double = additionalIncomes.sumOf { it.amount }.coerceAtLeast(0.0),
) {
  val hasNote: Boolean
    get() = note.isNotBlank()
}

data class MonthSummary(
  val yearMonth: YearMonth,
  val shiftsWorked: Int,
  val totalHours: Double,
  val totalIncome: Double,
  val mainIncome: Double = totalIncome,
  val additionalIncome: Double = 0.0,
)

data class YearSummary(
  val year: Int,
  val totalIncome: Double,
  val totalShifts: Int,
  val totalHours: Double,
  val averageMonthlyIncome: Double,
  val monthlySummaries: List<MonthSummary>,
  val totalMainIncome: Double = totalIncome,
  val totalAdditionalIncome: Double = 0.0,
)

object ScheduleCalculator {

  /**
   * Resolves the calculated shift for [targetDate] using the latest [ScheduleRuleEntity]
   * whose startDate <= targetDate, computed mathematically via ChronoUnit.DAYS.between.
   */
  fun resolveScheduledShift(
    targetDate: LocalDate,
    rules: List<ScheduleRuleEntity>,
    shiftTypesById: Map<Long, ShiftTypeEntity>,
  ): ShiftTypeEntity? {
    val targetEpochDay = targetDate.toEpochDay()
    val activeRule =
      rules
        .asSequence()
        .filter { it.startDateEpochDay <= targetEpochDay }
        .maxWithOrNull(compareBy<ScheduleRuleEntity> { it.startDateEpochDay }.thenBy { it.id })
        ?: return null

    val pattern = activeRule.patternIds()
    if (pattern.isEmpty()) return null

    val startDate = LocalDate.ofEpochDay(activeRule.startDateEpochDay)
    val daysBetween = ChronoUnit.DAYS.between(startDate, targetDate)
    val cycleLength = pattern.size
    val index = ((daysBetween % cycleLength + cycleLength) % cycleLength).toInt()
    val shiftId = pattern[index]
    return shiftTypesById[shiftId]
  }

  fun resolveDay(
    targetDate: LocalDate,
    rules: List<ScheduleRuleEntity>,
    shiftTypesById: Map<Long, ShiftTypeEntity>,
    entriesByEpochDay: Map<Long, DayEntryEntity>,
    incomeMode: IncomeMode,
  ): ResolvedDay {
    val scheduled = resolveScheduledShift(targetDate, rules, shiftTypesById)
    val entry = entriesByEpochDay[targetDate.toEpochDay()]

    val isManualOverride =
      entry != null && (entry.isExplicitlyNoShift || entry.overrideShiftTypeId != null)

    val effective =
      when {
        entry?.isExplicitlyNoShift == true -> null
        entry?.overrideShiftTypeId != null -> shiftTypesById[entry.overrideShiftTypeId] ?: scheduled
        else -> scheduled
      }

    val hoursWorked =
      when {
        entry?.actualHours != null -> entry.actualHours
        effective != null -> effective.durationHours
        else -> 0.0
      }

    val basePay =
      when {
        entry?.basePay != null -> entry.basePay
        incomeMode == IncomeMode.AUTO_FROM_SHIFT -> effective?.defaultPayRate ?: 0.0
        else -> 0.0
      }

    val bonusPay = entry?.bonusPay ?: 0.0
    val mainEarnings = (basePay + bonusPay).coerceAtLeast(0.0)
    val additionalIncomes = AdditionalIncomeCodec.parse(entry?.additionalIncomesJson)
    val additionalIncomeTotal = additionalIncomes.sumOf { it.amount }.coerceAtLeast(0.0)
    val totalEarnings = (mainEarnings + additionalIncomeTotal).coerceAtLeast(0.0)

    return ResolvedDay(
      date = targetDate,
      scheduledShift = scheduled,
      effectiveShift = effective,
      isManualOverride = isManualOverride,
      entry = entry,
      hoursWorked = hoursWorked,
      basePay = basePay,
      bonusPay = bonusPay,
      totalEarnings = totalEarnings,
      note = entry?.note.orEmpty(),
      mainEarnings = mainEarnings,
      additionalIncomes = additionalIncomes,
      additionalIncomeTotal = additionalIncomeTotal,
    )
  }

  fun calculateMonthSummary(
    yearMonth: YearMonth,
    rules: List<ScheduleRuleEntity>,
    shiftTypesById: Map<Long, ShiftTypeEntity>,
    entriesByEpochDay: Map<Long, DayEntryEntity>,
    incomeMode: IncomeMode,
  ): MonthSummary {
    var shifts = 0
    var hours = 0.0
    var mainIncome = 0.0
    var additionalIncome = 0.0
    var income = 0.0

    val daysInMonth = yearMonth.lengthOfMonth()
    for (day in 1..daysInMonth) {
      val resolved =
        resolveDay(
          targetDate = yearMonth.atDay(day),
          rules = rules,
          shiftTypesById = shiftTypesById,
          entriesByEpochDay = entriesByEpochDay,
          incomeMode = incomeMode,
        )
      val shift = resolved.effectiveShift
      val countsAsWorkedShift =
        when {
          shift != null -> shift.isWorkingShift
          resolved.hoursWorked > 0.0 || resolved.mainEarnings > 0.0 -> true
          else -> false
        }
      if (countsAsWorkedShift) {
        shifts++
      }
      hours += resolved.hoursWorked
      mainIncome += resolved.mainEarnings
      additionalIncome += resolved.additionalIncomeTotal
      income += resolved.totalEarnings
    }

    return MonthSummary(
      yearMonth = yearMonth,
      shiftsWorked = shifts,
      totalHours = hours,
      totalIncome = income,
      mainIncome = mainIncome,
      additionalIncome = additionalIncome,
    )
  }

  fun calculateYearSummary(
    year: Int,
    rules: List<ScheduleRuleEntity>,
    shiftTypesById: Map<Long, ShiftTypeEntity>,
    entriesByEpochDay: Map<Long, DayEntryEntity>,
    incomeMode: IncomeMode,
  ): YearSummary {
    val months =
      (1..12).map { month ->
        calculateMonthSummary(
          yearMonth = YearMonth.of(year, month),
          rules = rules,
          shiftTypesById = shiftTypesById,
          entriesByEpochDay = entriesByEpochDay,
          incomeMode = incomeMode,
        )
      }
    val totalIncome = months.sumOf { it.totalIncome }
    val totalMainIncome = months.sumOf { it.mainIncome }
    val totalAdditionalIncome = months.sumOf { it.additionalIncome }
    val totalShifts = months.sumOf { it.shiftsWorked }
    val totalHours = months.sumOf { it.totalHours }
    val activeMonths = months.count { it.totalIncome > 0.0 || it.shiftsWorked > 0 }
    val avgMonthly = if (activeMonths > 0) totalIncome / activeMonths else 0.0

    return YearSummary(
      year = year,
      totalIncome = totalIncome,
      totalShifts = totalShifts,
      totalHours = totalHours,
      averageMonthlyIncome = avgMonthly,
      monthlySummaries = months,
      totalMainIncome = totalMainIncome,
      totalAdditionalIncome = totalAdditionalIncome,
    )
  }
}
