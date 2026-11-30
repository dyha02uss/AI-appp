package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schedule_rules")
data class ScheduleRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val startDateEpochDay: Long,
  val patternShiftTypeIdsCsv: String,
  val createdAt: Long = System.currentTimeMillis(),
) {
  fun patternIds(): List<Long> =
    patternShiftTypeIdsCsv
      .split(",")
      .mapNotNull { it.trim().toLongOrNull() }
}
