package com.example.data.backup

import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.data.prefs.ThemeMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class BackupManager {
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val adapter = moshi.adapter(BackupPayload::class.java).indent("  ")

  fun serialize(
    preferences: AppPreferences,
    shiftTypes: List<ShiftTypeEntity>,
    scheduleRules: List<ScheduleRuleEntity>,
    dayEntries: List<DayEntryEntity>,
  ): String {
    val payload =
      BackupPayload(
        version = 1,
        exportedAtMillis = System.currentTimeMillis(),
        preferences =
          BackupPreferences(
            currencyCode = preferences.currency.code,
            themeModeKey = preferences.themeMode.key,
            incomeModeKey = preferences.incomeMode.key,
            calendarElementCount = preferences.calendarElementCount.coerceIn(2, 5),
          ),
        shiftTypes =
          shiftTypes.map {
            BackupShiftType(
              id = it.id,
              name = it.name,
              shortCode = it.shortCode,
              colorHex = it.colorHex,
              startTimeMinutes = it.startTimeMinutes,
              endTimeMinutes = it.endTimeMinutes,
              durationHours = it.durationHours,
              defaultPayRate = it.defaultPayRate,
              isWorkingShift = it.isWorkingShift,
              sortOrder = it.sortOrder,
            )
          },
        scheduleRules =
          scheduleRules.map {
            BackupScheduleRule(
              id = it.id,
              name = it.name,
              startDateEpochDay = it.startDateEpochDay,
              patternShiftTypeIdsCsv = it.patternShiftTypeIdsCsv,
              createdAt = it.createdAt,
            )
          },
        dayEntries =
          dayEntries.map {
            BackupDayEntry(
              epochDay = it.epochDay,
              overrideShiftTypeId = it.overrideShiftTypeId,
              isExplicitlyNoShift = it.isExplicitlyNoShift,
              basePay = it.basePay,
              bonusPay = it.bonusPay,
              actualHours = it.actualHours,
              note = it.note,
              updatedAt = it.updatedAt,
              additionalIncomesJson = it.additionalIncomesJson,
            )
          },
      )
    return adapter.toJson(payload)
  }

  fun deserialize(json: String): ParsedBackup {
    val payload =
      adapter.fromJson(json) ?: throw IllegalArgumentException("Пустой или некорректный файл JSON")
    require(payload.shiftTypes.isNotEmpty()) { "В резервной копии отсутствуют типы смен" }
    return ParsedBackup(
      preferences =
        AppPreferences(
          currency = CurrencyOption.fromCode(payload.preferences.currencyCode),
          themeMode = ThemeMode.fromKey(payload.preferences.themeModeKey),
          incomeMode = IncomeMode.fromKey(payload.preferences.incomeModeKey),
          calendarElementCount = payload.preferences.calendarElementCount.coerceIn(2, 5),
        ),
      shiftTypes =
        payload.shiftTypes.map {
          ShiftTypeEntity(
            id = it.id,
            name = it.name,
            shortCode = it.shortCode,
            colorHex = it.colorHex,
            startTimeMinutes = it.startTimeMinutes,
            endTimeMinutes = it.endTimeMinutes,
            durationHours = it.durationHours,
            defaultPayRate = it.defaultPayRate,
            isWorkingShift = it.isWorkingShift,
            sortOrder = it.sortOrder,
          )
        },
      scheduleRules =
        payload.scheduleRules.map {
          ScheduleRuleEntity(
            id = it.id,
            name = it.name,
            startDateEpochDay = it.startDateEpochDay,
            patternShiftTypeIdsCsv = it.patternShiftTypeIdsCsv,
            createdAt = it.createdAt,
          )
        },
      dayEntries =
        payload.dayEntries.map {
          DayEntryEntity(
            epochDay = it.epochDay,
            overrideShiftTypeId = it.overrideShiftTypeId,
            isExplicitlyNoShift = it.isExplicitlyNoShift,
            basePay = it.basePay,
            bonusPay = it.bonusPay,
            actualHours = it.actualHours,
            note = it.note,
            updatedAt = it.updatedAt,
            additionalIncomesJson = it.additionalIncomesJson,
          )
        },
    )
  }
}

data class ParsedBackup(
  val preferences: AppPreferences,
  val shiftTypes: List<ShiftTypeEntity>,
  val scheduleRules: List<ScheduleRuleEntity>,
  val dayEntries: List<DayEntryEntity>,
)
