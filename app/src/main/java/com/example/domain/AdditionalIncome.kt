package com.example.domain

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class AdditionalIncomeItem(
  val amount: Double,
  val label: String = "",
)

object AdditionalIncomeCodec {
  const val MIN_CALENDAR_ELEMENTS = 2
  const val MAX_CALENDAR_ELEMENTS = 5

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val listType = Types.newParameterizedType(List::class.java, AdditionalIncomeItem::class.java)
  private val adapter = moshi.adapter<List<AdditionalIncomeItem>>(listType)

  fun parse(json: String?): List<AdditionalIncomeItem> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
      adapter
        .fromJson(json)
        .orEmpty()
        .asSequence()
        .filter { it.amount.isFinite() && it.amount > 0.0 }
        .take(MAX_CALENDAR_ELEMENTS)
        .map { item ->
          AdditionalIncomeItem(
            amount = item.amount.coerceIn(0.0, 100_000_000.0),
            label = item.label.trim().take(40),
          )
        }
        .toList()
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun encode(items: List<AdditionalIncomeItem>): String {
    val clean =
      items
        .asSequence()
        .filter { it.amount.isFinite() && it.amount > 0.0 }
        .take(MAX_CALENDAR_ELEMENTS)
        .map { item ->
          AdditionalIncomeItem(
            amount = item.amount.coerceIn(0.0, 100_000_000.0),
            label = item.label.trim().take(40),
          )
        }
        .toList()
    if (clean.isEmpty()) return ""
    return adapter.toJson(clean)
  }
}

data class CalendarCellPill(
  val amount: Double,
  val isExtra: Boolean,
)

fun buildCalendarCellPills(
  mainEarnings: Double,
  additionalIncomes: List<AdditionalIncomeItem>,
  maxElements: Int,
): List<CalendarCellPill> {
  val limit =
    maxElements.coerceIn(
      AdditionalIncomeCodec.MIN_CALENDAR_ELEMENTS,
      AdditionalIncomeCodec.MAX_CALENDAR_ELEMENTS,
    )
  val result = mutableListOf<CalendarCellPill>()
  if (mainEarnings > 0.0) {
    result.add(CalendarCellPill(amount = mainEarnings, isExtra = false))
  }
  val extras = additionalIncomes.filter { it.amount > 0.0 }
  if (extras.isEmpty()) return result

  val remainingSlots = (limit - result.size).coerceAtLeast(0)
  if (remainingSlots <= 0) return result

  if (extras.size <= remainingSlots) {
    extras.forEach { result.add(CalendarCellPill(amount = it.amount, isExtra = true)) }
  } else {
    val headCount = (remainingSlots - 1).coerceAtLeast(0)
    for (i in 0 until headCount) {
      result.add(CalendarCellPill(amount = extras[i].amount, isExtra = true))
    }
    val tailSum = extras.drop(headCount).sumOf { it.amount }
    if (tailSum > 0.0) {
      result.add(CalendarCellPill(amount = tailSum, isExtra = true))
    }
  }
  return result
}
