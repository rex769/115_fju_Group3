package com.example.smartfridge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.smartfridge.data.Member
import com.example.smartfridge.data.Recipe
import com.example.smartfridge.data.SafetyResp
import com.example.smartfridge.data.ShoppingInput
import com.example.smartfridge.domain.Light
import com.example.smartfridge.domain.daysLeft
import com.example.smartfridge.domain.expiryText
import com.example.smartfridge.domain.lightOf
import com.example.smartfridge.domain.recommend
import com.example.smartfridge.repo
import com.example.smartfridge.speaker
import com.example.smartfridge.ui.EmptyState
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.InsufficientCard
import com.example.smartfridge.ui.Note
import com.example.smartfridge.ui.Pill
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.ScreenHeader
import com.example.smartfridge.ui.SectionTitle
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.UiState
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.WarningCard
import com.example.smartfridge.ui.enter
import com.example.smartfridge.ui.afterCardMorph
import com.example.smartfridge.ui.sharedCard
import com.example.smartfridge.ui.errorText
import com.example.smartfridge.ui.lightColors
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import com.example.smartfridge.ui.WaveHeader
import com.example.smartfridge.ui.bleed
import com.example.smartfridge.ui.glass
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 用餐對象：預設自己；可多選家人一起吃。 */
@Composable
private fun currentDiners(members: List<Member>): List<Long> {
    val me = repo.prefs.now.userId
    val valid = UiState.diners.filter { id -> members.any { it.userId == id } }
    return valid.ifEmpty { listOf(me) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DinerPicker(members: List<Member>, diners: List<Long>, dark: Boolean = false) {
    val me = repo.prefs.now.userId
    Text("誰要吃？", style = MaterialTheme.typography.labelLarge, color = if (dark) Color.White.copy(alpha = 0.8f) else FC.Muted)
    VSpace(6.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        members.forEach { m ->
            val on = m.userId in diners
            Row(
                Modifier.then(
                    when {
                        dark && on -> Modifier.clip(CircleShape).background(FC.Lime)
                        dark -> Modifier.glass()
                        else -> Modifier.clip(CircleShape).background(if (on) FC.Ink else FC.Surface)
                    }
                )
                    .clickable(role = Role.Checkbox, onClickLabel = "${m.displayName} 一起吃") {
                        val cur = diners.toMutableSet()
                        if (on) cur.remove(m.userId) else cur.add(m.userId)
                        UiState.diners = cur.ifEmpty { setOf(me) }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = when { dark && on -> FC.Ink; dark -> Color.White; on -> Color.White; else -> FC.Ink }
                Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                    tint = when { dark && on -> FC.Ink; dark -> Color.White.copy(alpha = 0.7f); on -> FC.Lime; else -> FC.Muted }, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (m.userId == me) "${m.displayName}（我）" else m.displayName, style = MaterialTheme.typography.labelLarge, color = fg)
            }
        }
    }
}

/** 食譜清單的安全檢查結果（只在記憶體裡，跟著登入者與用餐對象走）。 */
private object SafetyCache {
    var key: Pair<Long, List<Long>>? = null
    val map = mutableStateMapOf<Long, SafetyResp>()
}

private fun flagged(s: SafetyResp?) = s?.diners?.any { it.warnings.isNotEmpty() || it.restrictedCount > 0 } == true

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipesScreen(nav: NavController) {
    val house by repo.house.collectAsState()
    val recipes by repo.recipes.collectAsState()
    val online by repo.online.collectAsState()
    val members = house?.members.orEmpty()
    val diners = currentDiners(members)
    val recs = remember(recipes, house?.foods) { recommend(recipes, house?.foods.orEmpty()) }
    val safety = SafetyCache.map

    LaunchedEffect(Unit) { if (recipes.isEmpty()) repo.refreshRecipes() }
    // 依用餐對象檢查每道食譜；有提醒的往後排、改推其他料理。
    // 用餐對象沒變就先沿用上次的結果再背景更新：切回分頁或從食譜頁返回時，清單不會先亂序再跳回來（卡片也縮得回原位）。
    LaunchedEffect(recipes, diners, online) {
        val key = repo.prefs.now.userId to diners // 換人登入或換用餐對象就不沿用（健康相關結果不給別人看到）
        if (SafetyCache.key != key || !online) { safety.clear(); SafetyCache.key = key }
        if (!online || recipes.isEmpty()) return@LaunchedEffect
        runCatching {
            coroutineScope {
                recipes.map { r -> async { r.id to repo.safety(r.ingredients.map { it.name }, diners) } }.awaitAll()
            }
        }.onSuccess { safety.putAll(it) }
    }
    val sorted = recs.sortedBy { flagged(safety[it.recipe.id]) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Dims.gutter, end = Dims.gutter, bottom = 130.dp)) {
        item {
            Column {
                WaveHeader(Modifier.bleed(Dims.gutter)) {
                    Text("先用快到期的", style = MaterialTheme.typography.labelLarge, color = FC.Lime)
                    Text("食譜推薦", style = MaterialTheme.typography.displayMedium, color = Color.White)
                    VSpace(12.dp)
                    if (members.isNotEmpty()) DinerPicker(members, diners, dark = true)
                }
                VSpace(14.dp)
                if (!online) Note("目前離線：推薦仍可使用，但無法完成用藥與飲食安全檢查。", color = FC.Butter, icon = Icons.Rounded.CloudOff)
                Text("已排除過期食材；有用藥或飲食提醒的料理會排到後面。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
            }
        }
        itemsIndexed(sorted, key = { _, r -> r.recipe.id }) { i, rec ->
            val s = safety[rec.recipe.id]
            FlatCard(
                Modifier.padding(top = 12.dp).enter(i).animateItem().sharedCard("recipe-${rec.recipe.id}").fillMaxWidth(),
                color = if (i == 0 && rec.expiring.isNotEmpty() && !flagged(s)) FC.Lime else FC.Surface,
                onClick = { nav.navigate("recipe/${rec.recipe.id}") }, onClickLabel = "查看 ${rec.recipe.title}",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(rec.recipe.category, style = MaterialTheme.typography.labelMedium, color = FC.Muted, modifier = Modifier.weight(1f))
                    rec.recipe.minutes?.let { Pill("$it 分鐘", FC.SurfaceAlt, icon = Icons.Rounded.Timer) }
                }
                Text(rec.recipe.title, style = MaterialTheme.typography.headlineMedium)
                if (rec.recipe.description.isNotBlank()) Text(rec.recipe.description, style = MaterialTheme.typography.bodyMedium, color = FC.Muted, maxLines = 2)
                VSpace(10.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rec.expiring.forEach { f ->
                        val (bg, fg) = lightColors(lightOf(f.expiryDate))
                        Pill("用掉 ${f.name}・${expiryText(daysLeft(f.expiryDate))}", bg, fg)
                    }
                    rec.recipe.tags.forEach { Pill(it.label, FC.Lavender, FC.LavenderInk) }
                }
                VSpace(8.dp)
                Text("已備 ${rec.matched.size} 樣・缺 ${rec.missing.size} 樣" + if (rec.missing.isNotEmpty()) "（${rec.missing.joinToString("、") { it.name }}）" else "",
                    style = MaterialTheme.typography.bodySmall, color = FC.Ink)
                if (flagged(s)) {
                    VSpace(8.dp)
                    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(FC.Coral).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = FC.CoralInk, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("有用藥或飲食提醒，點進去看原因", style = MaterialTheme.typography.labelMedium, color = FC.CoralInk)
                    }
                }
            }
        }
        if (recipes.isEmpty()) item {
            EmptyState(Icons.Rounded.RestaurantMenu, "還沒有食譜資料", "連上伺服器後會自動下載食譜。") {
                val scope = rememberCoroutineScope()
                PillButton("重新下載", { scope.launch { repo.refreshRecipes() } })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailScreen(nav: NavController, id: Long) {
    val house by repo.house.collectAsState()
    val recipes by repo.recipes.collectAsState()
    val online by repo.online.collectAsState()
    val scope = rememberCoroutineScope()
    val members = house?.members.orEmpty()
    val diners = currentDiners(members)
    val rec = remember(recipes, house?.foods, id) { recommend(recipes.filter { it.id == id }, house?.foods.orEmpty()).firstOrNull() }
    var safety by remember { mutableStateOf<SafetyResp?>(null) }
    var safetyFailed by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    if (rec == null) {
        // 這一頁沒有外層底色（由共享底板負責），找不到食譜時自己補上
        Column(Modifier.fillMaxSize().background(FC.Bg)) { ScreenHeader("找不到食譜", onBack = { nav.popBackStack() }) }
        return
    }
    val r: Recipe = rec.recipe

    LaunchedEffect(r.id, diners, online) {
        safety = null; safetyFailed = false
        if (!online) return@LaunchedEffect
        runCatching { repo.safety(r.ingredients.map { it.name }, diners) }
            .onSuccess { safety = it }.onFailure { safetyFailed = true }
    }

    fun addMissing() = scope.launch {
        adding = true
        var added = 0; var dup = 0; var queued = 0
        try {
            for (ing in rec.missing) {
                val res = repo.addShopping(ShoppingInput(ing.name, 1.0, "份", note = "食譜：${r.title}", source = "RECIPE"))
                when {
                    res == null -> queued++
                    res.duplicate -> dup++
                    else -> added++
                }
            }
            Toaster.ok(buildString {
                append("加入 $added 項")
                if (dup > 0) append("，$dup 項已在清單")
                if (queued > 0) append("，$queued 項待同步")
            })
        } catch (e: Exception) {
            Toaster.error(errorText(e))
        }
        adding = false
    }

    // 底板和清單上的食譜卡片同一個 key：點卡片時底板從卡片長成整頁、內容再淡入；返回時縮回卡片
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.sharedCard("recipe-${r.id}").fillMaxSize().background(FC.Bg))
    Column(Modifier.fillMaxSize().afterCardMorph()) {
        ScreenHeader(r.title, r.category + (r.minutes?.let { "・約 $it 分鐘" } ?: ""), onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter)) {
            if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodyLarge)
            VSpace(12.dp)
            if (members.size > 1) DinerPicker(members, diners)

            // 安全提醒放最前面，不藏在小字裡
            SectionTitle("用藥與飲食提醒")
            when {
                !online -> InsufficientCard("目前離線，無法完成安全檢查", "連線後會重新檢查。離線時請勿把這道料理視為已檢查。")
                safetyFailed -> InsufficientCard("安全檢查失敗", "資料不足，請洽詢醫師或藥師。")
                safety == null -> Text("檢查中…", style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
                else -> {
                    val s = safety!!
                    s.diners.forEach { d ->
                        d.warnings.forEach { w ->
                            WarningCard(w, d.displayName, if (speaker.available) ({ speaker.speak("${d.displayName}請注意，${w.title}。${w.description}。建議：${w.advice}") }) else null)
                            VSpace(10.dp)
                        }
                        if (!d.authorized && d.restrictedCount > 0) {
                            FlatCard(Modifier.fillMaxWidth(), color = FC.Coral, border = false) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lock, null, tint = FC.CoralInk)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${d.displayName} 的健康設定需留意", style = MaterialTheme.typography.titleLarge)
                                }
                                Text("細節僅本人與授權照護者可見。建議改選其他料理，或請本人確認。", style = MaterialTheme.typography.bodyMedium)
                            }
                            VSpace(10.dp)
                        }
                        if (d.authorized && d.profileStatus == "MISSING") { InsufficientCard(detail = "${d.displayName} 還沒有建立用藥與健康資料，無法檢查。"); VSpace(10.dp) }
                        if (d.authorized && d.profileStatus == "HAS_UNRECOGNIZED") { InsufficientCard(detail = "${d.displayName} 的用藥清單中有無法辨識的藥品，檢查可能不完整。"); VSpace(10.dp) }
                    }
                    Note(s.notice.ifBlank { "未命中規則僅代表本資料庫未發現，不代表完全沒有風險。" } + (if (s.rulesVersion.isNotBlank()) "（規則版本 ${s.rulesVersion}）" else ""))
                }
            }

            if (r.tags.isNotEmpty()) {
                SectionTitle("食譜特性")
                r.tags.forEach { t ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Pill(t.label, FC.Lavender, FC.LavenderInk)
                        Spacer(Modifier.width(8.dp))
                        Text(t.basis, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    }
                }
                Text("標籤只描述食譜特性，不表示適合每位慢性病患者。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
            }

            SectionTitle("材料")
            r.ingredients.forEach { ing ->
                val m = rec.matched.firstOrNull { it.ingredient == ing }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (m != null) FC.Mint else if (ing.optional) FC.SurfaceAlt else FC.Coral), contentAlignment = Alignment.Center) {
                        Icon(if (m != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                            tint = if (m != null) FC.MintInk else FC.CoralInk, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${ing.name}  ${ing.amount}" + if (ing.optional) "（可省略）" else "", style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                m != null -> "冰箱有：${m.food.name}・${expiryText(daysLeft(m.food.expiryDate))}"
                                ing.optional -> "可不加"
                                else -> "缺少"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (m != null && lightOf(m.food.expiryDate) in setOf(Light.RED, Light.YELLOW)) FC.CoralInk else FC.Muted,
                        )
                    }
                }
            }
            if (rec.missing.isNotEmpty()) {
                VSpace(8.dp)
                PillButton("缺少的 ${rec.missing.size} 樣加入採買", ::addMissing, Modifier.fillMaxWidth(), icon = Icons.Rounded.AddShoppingCart, kind = PillKind.Lime, loading = adding)
            }

            SectionTitle("步驟") {
                if (speaker.available) PillButton("朗讀步驟", {
                    speaker.speak(r.steps.mapIndexed { i, s -> "第${i + 1}步，$s" }.joinToString("。"))
                }, icon = Icons.Rounded.VolumeUp)
            }
            r.steps.forEachIndexed { i, s ->
                FlatCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = if (speaker.available) ({ speaker.speak("第${i + 1}步，$s") }) else null, onClickLabel = "朗讀這一步", padding = 14.dp) {
                    Row {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(FC.Ink), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = FC.Lime)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
            VSpace(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    }
}
