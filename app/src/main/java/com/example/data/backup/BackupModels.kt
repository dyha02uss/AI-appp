package com.example.data.backup

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BackupPayload(
  val version: Int = 1,
  val exportedAtMillis: Long,
  val preferences: BackupPreferences,
  val shiftTypes: List<BackupShiftType>,
  val scheduleRules: List<BackupScheduleRule>,
  val dayEntries: List<BackupDayEntry>,
)

@JsonClass(generateAdapter = true)
data class BackupPreferences(
  val currencyCode: String,
  val themeModeKey: String,
  val incomeModeKey: String,
  val calendarElementCount: Int = 2,
)

@JsonClass(generateAdapter = true)
data class BackupShiftType(
  val id: Long,
  val name: String,
  val shortCode: String,
  val colorHex: Long,
  val startTimeMinutes: Int,
  val endTimeMinutes: Int,
  val durationHours: Double,
  val defaultPayRate: Double,
  val isWorkingShift: Boolean,
  val sortOrder: Int,
)

@JsonClass(generateAdapter = true)
data class BackupScheduleRule(
  val id: Long,
  val name: String,
  val startDateEpochDay: Long,
  val patternShiftTypeIdsCsv: String,
  val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class BackupDayEntry(
  val epochDay: Long,
  val overrideShiftTypeId: Long?,
  val isExplicitlyNoShift: Boolean,
  val basePay: Double?,
  val bonusPay: Double,
  val actualHours: Double?,
  val note: String,
  val updatedAt: Long,
  val additionalIncomesJson: String = "",
)
