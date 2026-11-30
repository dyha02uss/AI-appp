package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shift_types")
data class ShiftTypeEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val shortCode: String,
  val colorHex: Long,
  val startTimeMinutes: Int,
  val endTimeMinutes: Int,
  val durationHours: Double,
  val defaultPayRate: Double,
  val isWorkingShift: Boolean = true,
  val sortOrder: Int = 0,
) {
  companion object {
    fun defaults(): List<ShiftTypeEntity> =
      listOf(
        ShiftTypeEntity(
          id = 1L,
          name = "День",
          shortCode = "Д",
          colorHex = 0xFF3B82F6,
          startTimeMinutes = 8 * 60,
          endTimeMinutes = 20 * 60,
          durationHours = 11.5,
          defaultPayRate = 4500.0,
          isWorkingShift = true,
          sortOrder = 0,
        ),
        ShiftTypeEntity(
          id = 2L,
          name = "Выходной",
          shortCode = "В",
          colorHex = 0xFF64748B,
          startTimeMinutes = 0,
          endTimeMinutes = 0,
          durationHours = 0.0,
          defaultPayRate = 0.0,
          isWorkingShift = false,
          sortOrder = 1,
        ),
        ShiftTypeEntity(
          id = 3L,
          name = "Отпуск",
          shortCode = "ОТ",
          colorHex = 0xFFF59E0B,
          startTimeMinutes = 0,
          endTimeMinutes = 0,
          durationHours = 0.0,
          defaultPayRate = 0.0,
          isWorkingShift = false,
          sortOrder = 2,
        ),
      )
  }
}
