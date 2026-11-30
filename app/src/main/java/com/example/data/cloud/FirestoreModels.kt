package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.db.DayEntryEntity
import com.example.data.db.ScheduleRuleEntity
import com.example.data.db.ShiftTypeEntity
import com.example.data.prefs.AppPreferences
import com.example.data.prefs.CurrencyOption
import com.example.data.prefs.IncomeMode
import com.example.data.prefs.ThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreShiftType(
  @DocumentId val id: String = "",
  val userId: String = "",
  val localId: Long = 0L,
  val name: String = "",
  val shortCode: String = "",
  val colorHex: Long = 0xFF3B82F6,
  val startTimeMinutes: Int = 0,
  val endTimeMinutes: Int = 0,
  val durationHours: Double = 0.0,
  val defaultPayRate: Double = 0.0,
  val workingShift: Boolean = true,
  val sortOrder: Int = 0,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(): ShiftTypeEntity {
    val resolvedId = localId.takeIf { it > 0L } ?: id.toLongOrNull() ?: 0L
    return ShiftTypeEntity(
      id = resolvedId,
      name = name.ifBlank { "Смена" },
      shortCode = shortCode,
      colorHex = colorHex,
      startTimeMinutes = startTimeMinutes.coerceIn(0, 1440),
      endTimeMinutes = endTimeMinutes.coerceIn(0, 1440),
      durationHours = durationHours.coerceIn(0.0, 24.0),
      defaultPayRate = defaultPayRate.coerceAtLeast(0.0),
      isWorkingShift = workingShift,
      sortOrder = sortOrder.coerceAtLeast(0),
    )
  }
}

@Keep
@IgnoreExtraProperties
data class FirestoreScheduleRule(
  @DocumentId val id: String = "",
  val userId: String = "",
  val localId: Long = 0L,
  val name: String = "",
  val startDateEpochDay: Long = 0L,
  val patternShiftTypeIdsCsv: String = "",
  val localCreatedAt: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(): ScheduleRuleEntity {
    val resolvedId = localId.takeIf { it > 0L } ?: id.toLongOrNull() ?: 0L
    return ScheduleRuleEntity(
      id = resolvedId,
      name = name.ifBlank { "График" },
      startDateEpochDay = startDateEpochDay,
      patternShiftTypeIdsCsv = patternShiftTypeIdsCsv,
      createdAt = localCreatedAt,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class FirestoreDayEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val epochDay: Long = 0L,
  val overrideShiftTypeId: Long? = null,
  val explicitlyNoShift: Boolean = false,
  val basePay: Double? = null,
  val bonusPay: Double = 0.0,
  val actualHours: Double? = null,
  val note: String = "",
  val additionalIncomesJson: String = "",
  val localUpdatedAt: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(): DayEntryEntity {
    val resolvedEpochDay = if (epochDay != 0L) epochDay else (id.toLongOrNull() ?: 0L)
    return DayEntryEntity(
      epochDay = resolvedEpochDay,
      overrideShiftTypeId = overrideShiftTypeId,
      isExplicitlyNoShift = explicitlyNoShift,
      basePay = basePay,
      bonusPay = bonusPay.coerceAtLeast(0.0),
      actualHours = actualHours,
      note = note,
      updatedAt = localUpdatedAt,
      additionalIncomesJson = additionalIncomesJson,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class FirestorePreferences(
  @DocumentId val id: String = "",
  val userId: String = "",
  val currencyCode: String = CurrencyOption.RUB.code,
  val themeKey: String = ThemeMode.SYSTEM.key,
  val incomeModeKey: String = IncomeMode.AUTO_FROM_SHIFT.key,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toAppPreferences(): AppPreferences =
    AppPreferences(
      currency = CurrencyOption.fromCode(currencyCode),
      themeMode = ThemeMode.fromKey(themeKey),
      incomeMode = IncomeMode.fromKey(incomeModeKey),
    )
}
