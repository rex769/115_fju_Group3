package com.example.smartfridge.domain

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/** 到期燈號：已過期另外標示，不和紅燈混在一起；沒填期限是「待確認」，不算安全。 */
enum class Light { EXPIRED, RED, YELLOW, GREEN, UNKNOWN }

fun parseDate(s: String?): LocalDate? = try {
    s?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
} catch (_: DateTimeParseException) {
    null
}

/** 日曆日差（使用者所在地的今天 → 到期日），不是毫秒除以一天，避免跨日誤判。 */
fun daysLeft(expiry: String?, today: LocalDate = LocalDate.now()): Long? =
    parseDate(expiry)?.let { ChronoUnit.DAYS.between(today, it) }

fun lightOf(days: Long?): Light = when {
    days == null -> Light.UNKNOWN
    days < 0 -> Light.EXPIRED
    days <= 2 -> Light.RED
    days <= 5 -> Light.YELLOW
    else -> Light.GREEN
}

fun lightOf(expiry: String?, today: LocalDate = LocalDate.now()) = lightOf(daysLeft(expiry, today))

fun expiryText(days: Long?): String = when {
    days == null -> "期限待確認"
    days < 0 -> "已過期 ${-days} 天"
    days == 0L -> "今天到期"
    else -> "剩 $days 天"
}

fun lightLabel(l: Light) = when (l) {
    Light.EXPIRED -> "已過期"
    Light.RED -> "紅燈"
    Light.YELLOW -> "黃燈"
    Light.GREEN -> "綠燈"
    Light.UNKNOWN -> "待確認"
}

/** 浪費率＝已丟棄筆數÷全部處理筆數（筆數口徑）。沒有紀錄回傳 null。 */
fun wasteRate(discarded: Int, total: Int): Double? = if (total <= 0) null else discarded.toDouble() / total

/** 1.0 → "1"，1.5 → "1.5" */
fun fmtQty(q: Double): String = if (q % 1.0 == 0.0) q.toLong().toString() else q.toString()
