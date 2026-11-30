package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "day_entries")
data class DayEntryEntity(
  @PrimaryKey val epochDay: Long,
  val overrideShiftTypeId: Long? = null,
  val isExplicitlyNoShift: Boolean = false,
  val basePay: Double? = null,
  val bonusPay: Double = 0.0,
  val actualHours: Double? = null,
  val note: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val additionalIncomesJson: String = "",
)
