package com.example.data.prefs

enum class CurrencyOption(val code: String, val symbol: String, val titleRu: String) {
  RUB("RUB", "₽", "Российский рубль"),
  KZT("KZT", "₸", "Казахстанский тенге"),
  UAH("UAH", "₴", "Украинская гривна"),
  USD("USD", "$", "Доллар США"),
  EUR("EUR", "€", "Евро"),
  TRY("TRY", "₺", "Турецкая лира");

  companion object {
    fun fromCode(code: String?): CurrencyOption =
      entries.firstOrNull { it.code == code } ?: RUB
  }
}

enum class ThemeMode(val key: String, val titleRu: String, val subtitleRu: String) {
  SYSTEM("SYSTEM", "Системная", "Следует настройкам устройства"),
  LIGHT("LIGHT", "Светлая", "Светлый интерфейс One UI"),
  AMOLED_DARK("AMOLED_DARK", "AMOLED Тёмная", "Глубокий чёрный #000000 для экономии заряда");

  companion object {
    fun fromKey(key: String?): ThemeMode =
      entries.firstOrNull { it.key == key } ?: SYSTEM
  }
}

enum class IncomeMode(val key: String, val titleRu: String, val subtitleRu: String) {
  AUTO_FROM_SHIFT(
    "AUTO_FROM_SHIFT",
    "Ставка смены + бонусы",
    "Доход подставляется из ставки смены автоматически, можно дополнить премией или изменить вручную",
  ),
  MANUAL(
    "MANUAL",
    "Ручной ввод за день",
    "Учитываются только суммы, введённые вручную для конкретных дней",
  );

  companion object {
    fun fromKey(key: String?): IncomeMode =
      entries.firstOrNull { it.key == key } ?: AUTO_FROM_SHIFT
  }
}

enum class CalendarFontSize(val key: String, val titleRu: String) {
  SMALL("SMALL", "Малый"),
  MEDIUM("MEDIUM", "Средний"),
  LARGE("LARGE", "Большой");

  companion object {
    fun fromKey(key: String?): CalendarFontSize =
      entries.firstOrNull { it.key == key } ?: MEDIUM
  }
}

data class AppPreferences(
  val currency: CurrencyOption = CurrencyOption.RUB,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val incomeMode: IncomeMode = IncomeMode.AUTO_FROM_SHIFT,
  val widgetBackgroundAlpha: Int = 90,
  val showWeekNumbers: Boolean = false,
  val showHolidays: Boolean = true,
  val highlightSaturday: Boolean = true,
  val highlightSunday: Boolean = true,
  val calendarFontSize: CalendarFontSize = CalendarFontSize.MEDIUM,
  val cellFillPercent: Int = 25,
  val calendarElementCount: Int = 2,
)
