package com.example.smartfridge.domain

import java.time.LocalDate

/**
 * 解析語音口述，例如「牛奶十一月二十五日到期」「兩盒雞蛋 7 天」「2027年1月3號 優格」。
 * 結果只用來預填表單；年份不明時回傳候選年份讓使用者確認，不自己決定。
 */
data class VoiceResult(
    val name: String?,
    val quantity: Double? = null,
    val unit: String? = null,
    val month: Int? = null,
    val day: Int? = null,
    val year: Int? = null,          // 口述有講年份才會有
    val days: Int? = null,          // 「N 天」
    val yearCandidates: List<Int> = emptyList(), // 只講月日時，讓使用者選
) {
    val hasDate get() = (month != null && day != null) || days != null
    val needsYear get() = month != null && day != null && year == null
}

object VoiceParser {
    private val units = listOf("瓶", "盒", "顆", "個", "包", "罐", "條", "片", "把", "袋", "杯", "斤", "公斤", "克", "塊", "份", "盒裝")
    private const val NUM = "[0-9零〇一二兩三四五六七八九十百]+"

    fun cnToInt(s: String): Int? {
        s.toIntOrNull()?.let { return it }
        val d = mapOf('零' to 0, '〇' to 0, '一' to 1, '二' to 2, '兩' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        if (s.isEmpty()) return null
        var total = 0
        var cur = 0
        for (c in s) {
            when {
                c in d -> cur = d.getValue(c)
                c == '十' -> { total += (if (cur == 0) 1 else cur) * 10; cur = 0 }
                c == '百' -> { total += (if (cur == 0) 1 else cur) * 100; cur = 0 }
                else -> return null
            }
        }
        return total + cur
    }

    /** 「二〇二七」「2027」這種逐字年份 */
    private fun yearOf(s: String): Int? = s.toIntOrNull() ?: s.map {
        cnToInt(it.toString()) ?: return null
    }.joinToString("").toIntOrNull()

    fun parse(input: String, today: LocalDate = LocalDate.now()): VoiceResult? {
        var text = input.trim().replace(" ", "")
        if (text.isEmpty()) return null

        var year: Int? = null
        Regex("([0-9零〇一二三四五六七八九]{4})年").find(text)?.let {
            year = yearOf(it.groupValues[1]); text = text.removeRange(it.range)
        }
        if (year == null) {
            when {
                text.contains("明年") -> { year = today.year + 1; text = text.replace("明年", "") }
                text.contains("今年") -> { year = today.year; text = text.replace("今年", "") }
            }
        }

        var month: Int? = null
        var day: Int? = null
        Regex("($NUM)月($NUM)[日號号]?").find(text)?.let {
            month = cnToInt(it.groupValues[1]); day = cnToInt(it.groupValues[2])
            text = text.removeRange(it.range)
        } ?: Regex("(\\d{1,2})/(\\d{1,2})").find(text)?.let {
            month = it.groupValues[1].toInt(); day = it.groupValues[2].toInt()
            text = text.removeRange(it.range)
        }
        if (month != null && (month !in 1..12 || day == null || day !in 1..31)) { month = null; day = null }

        var days: Int? = null
        if (month == null) {
            Regex("($NUM)天").find(text)?.let { days = cnToInt(it.groupValues[1]); text = text.removeRange(it.range) }
        }

        var qty: Double? = null
        var unit: String? = null
        Regex("($NUM)(${units.sortedByDescending { it.length }.joinToString("|")})").find(text)?.let {
            qty = cnToInt(it.groupValues[1])?.toDouble(); unit = it.groupValues[2]
            text = text.removeRange(it.range)
        }

        val name = text.replace(Regex("(到期|過期|有效期限|保存期限|期限|放冷藏|放冷凍|冷藏|冷凍|常溫|的|在|是|，|。|,)"), "")
            .trim().ifEmpty { null }

        val candidates = if (month != null && day != null && year == null) {
            val thisYear = runCatching { LocalDate.of(today.year, month!!, day!!) }.getOrNull()
            // 已經過了的月日，比較可能是明年；但仍讓使用者選
            if (thisYear != null && thisYear.isBefore(today)) listOf(today.year + 1, today.year)
            else listOf(today.year, today.year + 1)
        } else emptyList()

        return VoiceResult(name, qty, unit, month, day, year, days, candidates)
    }
}
