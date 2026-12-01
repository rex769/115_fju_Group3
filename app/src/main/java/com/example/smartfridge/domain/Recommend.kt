package com.example.smartfridge.domain

import com.example.smartfridge.data.Food
import com.example.smartfridge.data.Ingredient
import com.example.smartfridge.data.Recipe
import java.time.LocalDate

data class Match(val ingredient: Ingredient, val food: Food)

data class Rec(
    val recipe: Recipe,
    val matched: List<Match>,
    val missing: List<Ingredient>,
    val expiring: List<Food>,   // 會用到的紅燈／黃燈食材
    val urgency: Int,           // 紅燈 3 分、黃燈 2 分；用 recommend 收到的 today 算，不要自己讀系統時間
)

private fun keywordsOf(i: Ingredient) = i.keywords.ifEmpty { listOf(i.name) }

fun ingredientMatches(i: Ingredient, foodName: String) = keywordsOf(i).any { kw ->
    foodName.contains(kw) || (foodName.length >= 2 && kw.contains(foodName))
}

/**
 * 先篩選、後排序：已過期食材不納入；有可用的即期食材越多、缺料越少越前面。
 * 透明規則，不是機器學習模型。安全提醒的降級排序由畫面依檢查結果再處理。
 */
fun recommend(recipes: List<Recipe>, foods: List<Food>, today: LocalDate = LocalDate.now()): List<Rec> {
    val usable = foods
        .filter { it.status == "IN_STOCK" && lightOf(it.expiryDate, today) != Light.EXPIRED }
        .sortedBy { daysLeft(it.expiryDate, today) ?: Long.MAX_VALUE } // 同名食材優先用快到期的那批
    return recipes.map { r ->
        val required = r.ingredients.filterNot { it.optional }
        val matched = r.ingredients.mapNotNull { ing -> usable.firstOrNull { ingredientMatches(ing, it.name) }?.let { Match(ing, it) } }
        val missing = required.filter { ing -> matched.none { it.ingredient == ing } }
        val expiring = matched.map { it.food }.distinctBy { it.id }
            .filter { lightOf(it.expiryDate, today).let { l -> l == Light.RED || l == Light.YELLOW } }
        Rec(r, matched, missing, expiring, expiring.sumOf { if (lightOf(it.expiryDate, today) == Light.RED) 3 else 2 })
    }.sortedWith(compareByDescending<Rec> { it.urgency }.thenBy { it.missing.size }.thenByDescending { it.matched.size })
}
