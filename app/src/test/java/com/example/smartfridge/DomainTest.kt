package com.example.smartfridge

import com.example.smartfridge.data.Food
import com.example.smartfridge.data.Ingredient
import com.example.smartfridge.data.Recipe
import com.example.smartfridge.domain.Light
import com.example.smartfridge.domain.Loc
import com.example.smartfridge.domain.VoiceParser
import com.example.smartfridge.domain.daysLeft
import com.example.smartfridge.domain.expiryText
import com.example.smartfridge.domain.lightOf
import com.example.smartfridge.domain.recommend
import com.example.smartfridge.domain.storageTipFor
import com.example.smartfridge.domain.wasteRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DomainTest {
    private val today = LocalDate.of(2026, 11, 27)
    private fun d(n: Long) = today.plusDays(n).toString()

    @Test fun expiryBoundaries() {
        assertEquals(Light.EXPIRED, lightOf(d(-1), today))
        assertEquals(Light.RED, lightOf(d(0), today))
        assertEquals(Light.RED, lightOf(d(2), today))
        assertEquals(Light.YELLOW, lightOf(d(3), today))
        assertEquals(Light.YELLOW, lightOf(d(5), today))
        assertEquals(Light.GREEN, lightOf(d(6), today))
        assertEquals(Light.UNKNOWN, lightOf(null as String?, today)) // 未填期限不算安全
        assertEquals(Light.UNKNOWN, lightOf("壞掉的日期", today))
        assertEquals("已過期 3 天", expiryText(daysLeft(d(-3), today)))
        assertEquals("今天到期", expiryText(daysLeft(d(0), today)))
        assertEquals("期限待確認", expiryText(null))
    }

    @Test fun calendarDayDiffAcrossMonthAndYear() {
        assertEquals(5L, daysLeft("2027-01-01", LocalDate.of(2026, 12, 27)))
        assertEquals(1L, daysLeft("2026-12-01", LocalDate.of(2026, 11, 30)))
    }

    @Test fun wasteRateByCount() {
        assertNull(wasteRate(0, 0)) // 尚無處理紀錄
        assertEquals(0.25, wasteRate(1, 4)!!, 1e-9)
    }

    @Test fun voiceMonthDayAsksForYear() {
        val r = VoiceParser.parse("牛奶十一月二十五日到期", today)!!
        assertEquals("牛奶", r.name)
        assertEquals(11, r.month); assertEquals(25, r.day)
        assertTrue(r.needsYear)
        assertEquals(listOf(2027, 2026), r.yearCandidates) // 11/25 已過，明年排前面但仍讓人選
    }

    @Test fun voiceExplicitYearAndQuantity() {
        val r = VoiceParser.parse("兩盒雞蛋 2027年1月3號", today)!!
        assertEquals("雞蛋", r.name)
        assertEquals(2.0, r.quantity!!, 0.0)
        assertEquals("盒", r.unit)
        assertEquals(2027, r.year); assertEquals(1, r.month); assertEquals(3, r.day)
        assertFalse(r.needsYear)
    }

    @Test fun voiceDaysAndMissingDate() {
        val r = VoiceParser.parse("豆腐七天", today)!!
        assertEquals("豆腐", r.name); assertEquals(7, r.days)
        assertFalse(VoiceParser.parse("優格", today)!!.hasDate)
        assertEquals(12, VoiceParser.cnToInt("十二"))
        assertEquals(25, VoiceParser.cnToInt("二十五"))
    }

    @Test fun storageTips() {
        assertEquals(Loc.ROOM, storageTipFor("香蕉", Loc.COLD)!!.good)
        assertNull(storageTipFor("香蕉", Loc.ROOM))
        assertEquals(Loc.COLD, storageTipFor("鮮乳", Loc.ROOM)!!.good)
    }

    private fun food(id: Long, name: String, exp: String?) =
        Food(id = id, name = name, quantity = 1.0, unit = "個", location = "COLD", expiryDate = exp)

    @Test fun recommendPrefersExpiringAndSkipsExpired() {
        val recipes = listOf(
            Recipe(1, "蒸蛋", ingredients = listOf(Ingredient("雞蛋", keywords = listOf("雞蛋", "蛋")), Ingredient("牛奶", keywords = listOf("牛奶", "鮮乳")))),
            Recipe(2, "煎豆腐", ingredients = listOf(Ingredient("豆腐"), Ingredient("醬油"))),
            Recipe(3, "蘋果優格", ingredients = listOf(Ingredient("蘋果"), Ingredient("優格"))),
        )
        val foods = listOf(
            food(1, "嫩豆腐", d(2)),   // 紅燈
            food(2, "洗選雞蛋", d(10)),
            food(3, "鮮乳", d(4)),     // 黃燈
            food(4, "蘋果", d(-1)),    // 已過期，不能用
            food(5, "優格", d(20)),
        )
        val recs = recommend(recipes, foods, today)
        assertEquals(listOf(2L, 1L, 3L), recs.map { it.recipe.id })
        assertEquals(listOf("醬油"), recs[0].missing.map { it.name })
        assertEquals(listOf("蘋果"), recs[2].missing.map { it.name }) // 過期蘋果不算已備
    }
}
