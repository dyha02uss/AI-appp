package com.example.data.ai

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

private const val TAG = "ScreenshotAnalyzer"

data class ParsedScreenshotDay(
  val dayOfMonth: Int,
  val amount: Double,
  val hours: Double? = null,
  val shiftLabel: String = "",
)

data class NalabeScreenshotParseResult(
  val targetYearMonth: YearMonth,
  val detectedFromScreenshot: Boolean,
  val days: List<ParsedScreenshotDay>,
)

class NalabeScreenshotAnalyzer(
  private val localOcrParser: LocalCalendarOcrParser = LocalCalendarOcrParser(),
) {

  private val responseSchema =
    Schema.obj(
      properties =
        mapOf(
          "detectedYear" to
            Schema.integer(
              description = "4-digit year shown on the screenshot header or dates, or 0 if not visible"
            ),
          "detectedMonth" to
            Schema.integer(
              description = "Month number 1..12 shown on the screenshot header or dates, or 0 if not visible"
            ),
          "days" to
            Schema.array(
              Schema.obj(
                properties =
                  mapOf(
                    "year" to Schema.integer(description = "4-digit year for this day if visible, else 0"),
                    "month" to Schema.integer(description = "Month 1..12 for this day if visible, else 0"),
                    "day" to Schema.integer(description = "Day of month 1..31"),
                    "amount" to
                      Schema.double(
                        description =
                          "Earnings/salary amount in rubles for this day as a positive number"
                      ),
                    "hours" to
                      Schema.double(
                        description = "Hours worked on this day if explicitly shown, otherwise 0.0"
                      ),
                    "shiftLabel" to
                      Schema.string(
                        description =
                          "Short shift name or code if shown on this day, otherwise empty string"
                      ),
                  ),
                optionalProperties = listOf("year", "month", "hours", "shiftLabel"),
              ),
              description = "All days in the main month with earnings > 0",
            ),
        ),
      optionalProperties = listOf("detectedYear", "detectedMonth"),
    )

  private val generativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          temperature = 0.1f
          responseMimeType = "application/json"
          responseSchema = this@NalabeScreenshotAnalyzer.responseSchema
        },
    )
  }

  suspend fun analyzeScreenshot(
    contentResolver: ContentResolver,
    imageUri: Uri,
    fallbackYearMonth: YearMonth = YearMonth.now().minusMonths(1),
  ): NalabeScreenshotParseResult =
    withContext(Dispatchers.IO) {
      val bitmap = decodeScaledBitmap(contentResolver, imageUri, maxDimension = 2800)
      try {
        val today = LocalDate.now()
        val prompt =
          """
          Проанализируй скриншот рабочего календаря или списка смен с зарплатой по дням.
          Сегодняшняя дата для ориентира: $today.
          Извлеки год, месяц, число и сумму зарплаты (дохода) для каждого рабочего дня на скриншоте.
          Правила:
          1. Определи месяц (detectedMonth, от 1 до 12 — например «Ноябрь» = 11) и год (detectedYear, 4 цифры, например «2026», или 0 если год не виден).
          2. Для каждого дня с суммой > 0 добавь элемент в массив days:
             - year: 4-значный год этой даты, если указан (иначе 0)
             - month: номер месяца 1..12 этой даты, если указан (иначе 0)
             - day: число месяца (1..31)
             - amount: сумма заработка за этот день числом (убери знак +, пробелы между тысячами, ₽, р, руб — например «+27 000» -> 27000, «+6 500» -> 6500)
             - hours: количество часов, если явно написано рядом со сменой, иначе 0
             - shiftLabel: название или код смены (например: День, Ночь, Смена), если видно, иначе ""
          3. Игнорируй общие итоговые суммы («Итого», «Всего за месяц», баланс или сумму за неделю), номера версии или время в статус-баре.
          4. В календарной сетке игнорируй бледные/серые числа соседних месяцев по краям таблицы — бери только дни основного месяца.
          """
            .trimIndent()

        val cloudResult =
          try {
            val response =
              withTimeout(45_000L) {
                generativeModel.generateContent(
                  content {
                    image(bitmap)
                    text(prompt)
                  }
                )
              }

            val rawJson =
              response.text?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Модель вернула пустой ответ")

            Result.success(parseJsonResult(rawJson, today, fallbackYearMonth))
          } catch (tce: TimeoutCancellationException) {
            Log.w(TAG, "Cloud AI timed out, trying on-device OCR fallback", tce)
            Result.failure(tce)
          } catch (ce: CancellationException) {
            throw ce
          } catch (e: Exception) {
            Log.w(TAG, "Cloud AI failed, trying on-device OCR fallback", e)
            Result.failure(e)
          }

        cloudResult.getOrElse { cloudError ->
          try {
            localOcrParser.recognizeAndParse(
              bitmap = bitmap,
              today = today,
              fallbackYearMonth = fallbackYearMonth,
            )
          } catch (ce: CancellationException) {
            throw ce
          } catch (ocrError: Exception) {
            Log.e(TAG, "Both cloud AI and on-device OCR failed", ocrError)
            throw IllegalStateException(
              "Не удалось распознать скриншот: ${ocrError.localizedMessage ?: cloudError.localizedMessage ?: "ошибка чтения"}",
              ocrError,
            )
          }
        }
      } finally {
        if (!bitmap.isRecycled) {
          bitmap.recycle()
        }
      }
    }

  private val moshi by lazy {
    Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  }

  private fun Any?.asIntOrZero(): Int =
    when (this) {
      is Number -> this.toInt()
      is String -> this.trim().toIntOrNull() ?: this.trim().toDoubleOrNull()?.toInt() ?: 0
      else -> 0
    }

  private fun Any?.asDoubleOrZero(): Double =
    when (this) {
      is Number -> this.toDouble()
      is String -> {
        val cleaned =
          this.replace(Regex("[\\s\\u00A0₽рРрубRUB+]"), "")
            .replace(',', '.')
            .trim()
        cleaned.toDoubleOrNull() ?: 0.0
      }
      else -> 0.0
    }

  @Suppress("UNCHECKED_CAST")
  internal fun parseJsonResult(
    rawJson: String,
    today: LocalDate,
    fallbackYearMonth: YearMonth,
  ): NalabeScreenshotParseResult {
    val cleanJson =
      rawJson
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
        .let { trimmed ->
          val start = trimmed.indexOf('{')
          val end = trimmed.lastIndexOf('}')
          if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        }

    val obj =
      moshi.adapter(Any::class.java).fromJson(cleanJson) as? Map<String, Any?>
        ?: throw IllegalStateException("Некорректный формат ответа от модели")

    var detectedMonth = obj["detectedMonth"].asIntOrZero()
    var detectedYear = obj["detectedYear"].asIntOrZero()

    val daysList = obj["days"] as? List<*>
    val parsedByDay = linkedMapOf<Int, ParsedScreenshotDay>()
    daysList?.forEach { rawItem ->
      val item = rawItem as? Map<String, Any?> ?: return@forEach
      if (detectedYear !in 2015..2045) {
        val itemYear = item["year"].asIntOrZero()
        if (itemYear in 2015..2045) detectedYear = itemYear
      }
      if (detectedMonth !in 1..12) {
        val itemMonth = item["month"].asIntOrZero()
        if (itemMonth in 1..12) detectedMonth = itemMonth
      }

      val day = item["day"].asIntOrZero()
      val amount = item["amount"].asDoubleOrZero()
      if (day !in 1..31 || amount.isNaN() || amount <= 0.0) return@forEach
      val hoursRaw = item["hours"].asDoubleOrZero()
      val hours = if (!hoursRaw.isNaN() && hoursRaw > 0.0 && hoursRaw <= 24.0) hoursRaw else null
      val shiftLabel = (item["shiftLabel"] as? String)?.trim().orEmpty()
      parsedByDay[day] =
        ParsedScreenshotDay(
          dayOfMonth = day,
          amount = amount,
          hours = hours,
          shiftLabel = shiftLabel,
        )
    }

    val resolvedMonth =
      if (detectedMonth in 1..12) detectedMonth else fallbackYearMonth.monthValue
    val resolvedYear =
      when {
        detectedYear in 2015..2045 -> detectedYear
        detectedMonth in 1..12 -> {
          if (detectedMonth > today.monthValue) today.year - 1 else today.year
        }
        else -> fallbackYearMonth.year
      }

    val sortedDays = parsedByDay.values.sortedBy { it.dayOfMonth }
    if (sortedDays.isEmpty()) {
      throw IllegalStateException(
        "На скриншоте не найдено ни одного дня с суммой дохода. Проверьте, что цифры хорошо видны."
      )
    }

    return NalabeScreenshotParseResult(
      targetYearMonth = YearMonth.of(resolvedYear, resolvedMonth),
      detectedFromScreenshot = detectedMonth in 1..12,
      days = sortedDays,
    )
  }

  private fun readImageBytes(contentResolver: ContentResolver, uri: Uri): ByteArray {
    var lastError: Throwable? = null

    val fromStream =
      runCatching {
        contentResolver.openInputStream(uri)?.use { it.readBytes() }
      }.onFailure { lastError = it }.getOrNull()
    if (fromStream != null && fromStream.isNotEmpty()) {
      return fromStream
    }

    val fromPfd =
      runCatching {
        contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
          FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
      }.onFailure { lastError = it }.getOrNull()
    if (fromPfd != null && fromPfd.isNotEmpty()) {
      return fromPfd
    }

    val fromAsset =
      runCatching {
        contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
          afd.createInputStream()?.use { it.readBytes() }
        }
      }.onFailure { lastError = it }.getOrNull()
    if (fromAsset != null && fromAsset.isNotEmpty()) {
      return fromAsset
    }

    Log.e(TAG, "Unable to read URI bytes: $uri", lastError)
    val reason = lastError?.localizedMessage?.let { " ($it)" } ?: ""
    throw IllegalStateException("Не удалось прочитать выбранное изображение$reason", lastError)
  }

  private fun decodeScaledBitmap(
    contentResolver: ContentResolver,
    uri: Uri,
    maxDimension: Int,
  ): Bitmap {
    val bytes = readImageBytes(contentResolver, uri)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val decodedWithImageDecoder =
        runCatching {
          val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val largest = max(srcW, srcH)
            if (largest > maxDimension && largest > 0) {
              val scale = maxDimension.toFloat() / largest.toFloat()
              val targetW = (srcW * scale).toInt().coerceAtLeast(1)
              val targetH = (srcH * scale).toInt().coerceAtLeast(1)
              decoder.setTargetSize(targetW, targetH)
            }
          }
        }.onFailure {
          Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory", it)
        }.getOrNull()

      if (decodedWithImageDecoder != null) {
        return if (decodedWithImageDecoder.config == Bitmap.Config.ARGB_8888) {
          decodedWithImageDecoder
        } else {
          val converted = decodedWithImageDecoder.copy(Bitmap.Config.ARGB_8888, false)
          decodedWithImageDecoder.recycle()
          converted ?: throw IllegalStateException("Не удалось подготовить изображение")
        }
      }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw IllegalStateException("Выбранный файл не является корректным изображением")
    }

    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > maxDimension * 2 ||
        bounds.outHeight / sampleSize > maxDimension * 2
    ) {
      sampleSize *= 2
    }

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }

    val decoded =
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        ?: throw IllegalStateException("Не удалось декодировать изображение")

    val largest = max(decoded.width, decoded.height)
    if (largest <= maxDimension) {
      return decoded
    }

    val scale = maxDimension.toFloat() / largest.toFloat()
    val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
    val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
    if (scaled != decoded) {
      decoded.recycle()
    }
    return scaled
  }
}
