package com.example.smartfridge.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HelpOutline
import com.example.smartfridge.ui.WaveHeader
import com.example.smartfridge.ui.GlassToggle
import com.example.smartfridge.ui.glass
import com.example.smartfridge.ui.cardTint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Elderly
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.smartfridge.data.ApiException
import com.example.smartfridge.data.Food
import com.example.smartfridge.data.FoodInput
import com.example.smartfridge.data.Outcome
import com.example.smartfridge.data.ShoppingInput
import com.example.smartfridge.domain.Light
import com.example.smartfridge.domain.Loc
import com.example.smartfridge.domain.daysLeft
import com.example.smartfridge.domain.expiryText
import com.example.smartfridge.domain.fmtQty
import com.example.smartfridge.domain.lightOf
import com.example.smartfridge.repo
import com.example.smartfridge.speaker
import com.example.smartfridge.ui.AnimatedCount
import com.example.smartfridge.ui.ConfirmDialog
import com.example.smartfridge.ui.EmptyState
import com.example.smartfridge.ui.FabItem
import com.example.smartfridge.ui.FabMenu
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.FoodAvatar
import com.example.smartfridge.ui.Pill
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.RoundIcon
import com.example.smartfridge.ui.SegmentedTabs
import com.example.smartfridge.ui.StatusPill
import com.example.smartfridge.ui.Stepper
import com.example.smartfridge.ui.SyncBar
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.attempt
import com.example.smartfridge.ui.safely
import com.example.smartfridge.ui.enter
import com.example.smartfridge.ui.errorText
import com.example.smartfridge.ui.fmtIso
import com.example.smartfridge.ui.foodRoute
import com.example.smartfridge.ui.lightColors
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import kotlinx.coroutines.launch

private enum class SortField(val label: String) { EXPIRY("到期日"), PURCHASE("購買日") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FridgeScreen(nav: NavController) {
    val house by repo.house.collectAsState()
    val online by repo.online.collectAsState()
    val syncing by repo.syncing.collectAsState()
    val lastSync by repo.lastSync.collectAsState()
    val outbox by repo.outbox.collectAsState()
    val p by repo.prefs.state.collectAsState()
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf(0) } // 0 全部 1 冷藏 2 冷凍 3 常溫
    var panel by rememberSaveable { mutableStateOf(0) } // 0 篩選 1 排序
    var lightFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var sortField by rememberSaveable { mutableStateOf(SortField.EXPIRY) }
    var asc by rememberSaveable { mutableStateOf(true) }
    var fab by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Food?>(null) }

    val foods = house?.foods.orEmpty()
    val counts = foods.groupingBy { lightOf(it.expiryDate) }.eachCount()
    val pendingTargets = outbox.filter { it.state == "PENDING" }.mapNotNull { it.targetId }.toSet()
    val pendingCreates = outbox.filter { it.kind == "FOOD_CREATE" && it.state == "PENDING" }
        .mapNotNull { op -> op.body?.let { runCatching { repo.api.json.decodeFromString<FoodInput>(it) }.getOrNull() } }

    val shown = foods
        .filter { cat == 0 || it.location == Loc.entries[cat - 1].code }
        .filter { query.isBlank() || it.name.contains(query.trim()) || it.note.contains(query.trim()) }
        .filter { lightFilter == null || lightOf(it.expiryDate).name == lightFilter }
        .let { list ->
            // 沒日期的永遠排最後
            val key: (Food) -> String? = { if (sortField == SortField.EXPIRY) it.expiryDate else it.purchaseDate }
            val withDate = list.filter { key(it) != null }.sortedBy { key(it) }
            (if (asc) withDate else withDate.reversed()) + list.filter { key(it) == null }
        }

    fun readAloud() {
        val due = foods.filter { lightOf(it.expiryDate).let { l -> l == Light.RED || l == Light.EXPIRED } }
        speaker.speak(
            if (due.isEmpty()) "目前沒有紅燈或已過期的食材。"
            else "目前有 ${due.size} 項需要優先處理：" + due.joinToString("；") { "${it.name}，${expiryText(daysLeft(it.expiryDate))}" }
        )
    }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = syncing, onRefresh = { scope.launch { if (!repo.sync()) Toaster.info("無法連線，顯示的是快取資料") } }) {
            LazyColumn(contentPadding = PaddingValues(bottom = 150.dp), modifier = Modifier.fillMaxSize()) {
                item {
                    Hero(
                        name = house?.household?.name ?: p.householdName,
                        senior = p.senior,
                        counts = counts,
                        query = query,
                        onQuery = { query = it },
                        panel = panel,
                        onPanel = { panel = it },
                        lightFilter = lightFilter,
                        onLight = { lightFilter = if (lightFilter == it) null else it },
                        onSenior = { v -> repo.prefs.edit { putBoolean("senior", v) } },
                        onRead = if (speaker.available) ({ readAloud() }) else null,
                        onAdd = { nav.navigate(foodRoute()) },
                    )
                }
                item {
                    Column(Modifier.padding(horizontal = Dims.gutter)) {
                        SyncBar(online, syncing, lastSync, outbox.count { it.state == "PENDING" }, outbox.count { it.state != "PENDING" },
                            onClick = { nav.navigate("sync") }, modifier = Modifier.padding(top = 14.dp))
                        VSpace(16.dp)
                        AnimatedContent(panel, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "panel") { pnl ->
                            if (pnl == 0) SegmentedTabs(listOf("全部", "冷藏", "冷凍", "常溫"), cat, { cat = it })
                            else SegmentedTabs(SortField.entries.map { "依${it.label}" }, sortField.ordinal, { sortField = SortField.entries[it] })
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val unknown = counts[Light.UNKNOWN] ?: 0
                            if (unknown > 0) {
                                val on = lightFilter == Light.UNKNOWN.name
                                Pill("$unknown 項期限待確認", if (on) FC.Ink else FC.Stone, if (on) Color.White else FC.StoneInk,
                                    Modifier.clip(CircleShape).clickable(onClickLabel = "只看期限待確認") { lightFilter = if (on) null else Light.UNKNOWN.name },
                                    icon = Icons.Rounded.HelpOutline)
                            }
                            Spacer(Modifier.weight(1f))
                            Row(
                                Modifier.heightIn(min = Dims.touch).clip(CircleShape).clickable(onClickLabel = "切換排序欄位") { panel = 1 }.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = FC.Ink, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("排序：${sortField.label}", style = MaterialTheme.typography.labelLarge)
                            }
                            Row(
                                Modifier.heightIn(min = Dims.touch).clip(CircleShape).clickable(onClickLabel = "切換排序方向") { asc = !asc }.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.SwapVert, null, tint = FC.Ink, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (asc) "由近到遠" else "由遠到近", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (pendingCreates.isNotEmpty()) {
                    items(pendingCreates) { f -> GhostCard(f) }
                }
                itemsIndexed(shown, key = { _, f -> f.id }) { i, f ->
                    FoodCard(f, pending = f.id in pendingTargets, modifier = Modifier.padding(horizontal = Dims.gutter, vertical = 7.dp).enter(i).animateItem()) {
                        selected = f
                    }
                }
                if (shown.isEmpty() && pendingCreates.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.Rounded.Kitchen,
                            if (foods.isEmpty()) "冰箱還是空的" else "沒有符合條件的食材",
                            if (foods.isEmpty()) "按右下角的購物袋，用手動、掃條碼、拍照或語音新增第一筆食材。" else "換個分類或清除搜尋看看。",
                        )
                    }
                }
            }
        }
        FabMenu(
            fab, { fab = it },
            listOf(
                FabItem("語音輸入", Icons.Rounded.Mic) { nav.navigate(foodRoute(mode = "voice")) },
                FabItem("拍照辨識", Icons.Rounded.CameraAlt) { nav.navigate(foodRoute(mode = "photo")) },
                FabItem("掃條碼", Icons.Rounded.QrCodeScanner) { nav.navigate(foodRoute(mode = "barcode")) },
                FabItem("手動輸入", Icons.Rounded.Keyboard) { nav.navigate(foodRoute(mode = "manual")) },
            ),
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 12.dp),
        )
    }

    selected?.let { f ->
        FoodActionSheet(
            f, onDismiss = { selected = null },
            onEdit = { selected = null; nav.navigate(foodRoute(id = f.id)) },
        )
    }
}

@Composable
private fun Hero(
    name: String, senior: Boolean, counts: Map<Light, Int>,
    query: String, onQuery: (String) -> Unit, panel: Int, onPanel: (Int) -> Unit,
    lightFilter: String?, onLight: (String) -> Unit,
    onSenior: (Boolean) -> Unit, onRead: (() -> Unit)?, onAdd: () -> Unit,
) {
    WaveHeader {
        // 上層：冰箱名稱＋新增＋模式切換
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = if (senior) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            PillButton("新增", onAdd, icon = Icons.Rounded.Add, kind = PillKind.Lime, glow = true)
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.heightIn(min = Dims.touch)
                    .then(if (senior) Modifier.clip(CircleShape).background(FC.Lime) else Modifier.glass())
                    .clickable(onClickLabel = "切換高齡模式") { onSenior(!senior) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Elderly, null, tint = if (senior) FC.Ink else Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (senior) "高齡模式" else "一般模式", style = MaterialTheme.typography.labelMedium, color = if (senior) FC.Ink else Color.White)
            }
        }
        VSpace(16.dp)
        // 下層：毛玻璃搜尋＋篩選／排序
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = Dims.touch + 4.dp).glass().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("搜尋食材…", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.65f))
                    BasicTextField(
                        query, onQuery, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        cursorBrush = SolidColor(FC.Lime), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "清除搜尋", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable { onQuery("") })
                if (onRead != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.VolumeUp, "朗讀即期清單", tint = FC.Lime, modifier = Modifier.clip(CircleShape).clickable(onClick = onRead).padding(4.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            GlassToggle(listOf("篩選", "排序"), panel, onPanel, Modifier.width(if (senior) 190.dp else 150.dp))
        }
        VSpace(16.dp)
        StatsPanel(counts, lightFilter, onLight)
    }
}

private data class Stat(val light: Light, val label: String, val num: Color, val dot: Color)

private val STATS = listOf(
    Stat(Light.RED, "快到期", FC.InkRed, Color(0xFFEF7681)),
    Stat(Light.YELLOW, "需注意", Color(0xFFB0700F), Color(0xFFF4B54F)),
    Stat(Light.GREEN, "新鮮", Color(0xFF2B8A4C), Color(0xFF58BE77)),
    Stat(Light.EXPIRED, "已過期", FC.StatGray, Color(0xFF8C9096)),
)

/** 毛玻璃統計面板：大數字＋色點與文字（不只靠顏色），點一下篩選。 */
@Composable
private fun StatsPanel(counts: Map<Light, Int>, lightFilter: String?, onLight: (String) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(FC.Frost).border(1.dp, Color.White.copy(alpha = 0.6f), shape).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        STATS.forEachIndexed { i, st ->
            if (i > 0) Box(Modifier.width(1.dp).height(52.dp).background(Color(0xFFBFCBC4)))
            val on = lightFilter == st.light.name
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) Color.White.copy(alpha = 0.85f) else Color.Transparent)
                    .clickable(onClickLabel = "只看${st.label}") { onLight(st.light.name) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedCount(counts[st.light] ?: 0, MaterialTheme.typography.displayMedium, st.num)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.example.smartfridge.ui.Dot(st.dot, 9.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(st.label, style = MaterialTheme.typography.labelLarge, color = st.num, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun FoodCard(f: Food, pending: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val days = daysLeft(f.expiryDate)
    val light = lightOf(days)
    FlatCard(modifier.fillMaxWidth(), color = cardTint(light), onClick = onClick, onClickLabel = "編輯或標記 ${f.name}", padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoodAvatar(f.name, light)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.size(6.dp))
                StatusPill(light, days)
                Spacer(Modifier.size(6.dp))
                Text(
                    listOfNotNull(Loc.of(f.location).label, f.purchaseDate?.let { "購於 ${it.substring(5).replace('-', '/')}" }, f.updatedBy?.displayName ?: f.createdBy?.displayName).joinToString("・"),
                    style = MaterialTheme.typography.bodySmall, color = FC.Ink.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (pending) { Pill("待同步", FC.Sky, icon = Icons.Rounded.CloudUpload); Spacer(Modifier.size(4.dp)) }
                Text("${fmtQty(f.quantity)}${f.unit}", style = MaterialTheme.typography.headlineLarge, color = FC.Ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GhostCard(f: FoodInput) {
    FlatCard(Modifier.fillMaxWidth().padding(horizontal = Dims.gutter, vertical = 7.dp), color = FC.Sky, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudUpload, null, tint = FC.SkyInk)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${f.name}  ${fmtQty(f.quantity)} ${f.unit}", style = MaterialTheme.typography.titleMedium)
                Text("離線時新增，連線後由伺服器確認才會出現在家庭冰箱", style = MaterialTheme.typography.bodySmall, color = FC.SkyInk)
            }
        }
    }
}

/** 點食材後的操作：編輯、已食用（可部分）、已丟棄（再確認一次）、輸入錯誤直接刪除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoodActionSheet(f: Food, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var action by remember { mutableStateOf<String?>(null) } // CONSUMED / DISCARDED
    var qty by remember { mutableDoubleStateOf(f.quantity) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var askRestock by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val days = daysLeft(f.expiryDate)

    fun close() = scope.launch { sheet.hide(); onDismiss() }

    fun doDispose(a: String) = scope.launch {
        busy = true
        try {
            when (repo.dispose(f, a, qty)) {
                is Outcome.Done -> {
                    Toaster.ok("${f.name} 已標記為${if (a == "CONSUMED") "已食用" else "已丟棄"}，可在處理紀錄復原")
                    if (qty >= f.quantity) askRestock = true else close()
                }
                Outcome.Queued -> { Toaster.info("離線中，已標示待同步，連線後由伺服器確認"); close() }
            }
        } catch (e: ApiException) {
            Toaster.error(if (e.code == "version_conflict") "這筆資料剛被其他家人更新，已重新整理，請再確認一次" else errorText(e))
            repo.sync(); close()
        } catch (e: Exception) {
            Toaster.error(errorText(e))
        }
        busy = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = FC.Bg) {
        Column(Modifier.padding(horizontal = Dims.gutter).navigationBarsPadding().padding(bottom = 16.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FoodAvatar(f.name, lightOf(days), 60.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.headlineMedium)
                    Text("${fmtQty(f.quantity)} ${f.unit}・${Loc.of(f.location).label}", style = MaterialTheme.typography.bodyLarge, color = FC.Muted)
                }
            }
            VSpace(10.dp)
            StatusPill(lightOf(days), days)
            VSpace(8.dp)
            Text(
                buildString {
                    append("到期日：${f.expiryDate ?: "未填（期限待確認）"}")
                    f.purchaseDate?.let { append("\n購買日：$it") }
                    if (f.note.isNotBlank()) append("\n備註：${f.note}")
                    f.updatedBy?.let { append("\n最後由 ${it.displayName} 更新（${fmtIso(f.updatedAt)}）") }
                },
                style = MaterialTheme.typography.bodyMedium, color = FC.Ink,
            )
            if (lightOf(days) == Light.RED || lightOf(days) == Light.EXPIRED) {
                VSpace(8.dp)
                Text("燈號只是優先處理提醒，請再確認外觀與氣味。", style = MaterialTheme.typography.bodySmall, color = FC.CoralInk)
            }
            VSpace(16.dp)
            if (action == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("已食用", { action = "CONSUMED" }, Modifier.weight(1f), icon = Icons.Rounded.Restaurant, kind = PillKind.Lime)
                    PillButton("已丟棄", { action = "DISCARDED" }, Modifier.weight(1f), icon = Icons.Rounded.DeleteOutline, kind = PillKind.Primary)
                }
                VSpace(10.dp)
                PillButton("編輯資料", onEdit, Modifier.fillMaxWidth(), icon = Icons.Rounded.Edit, kind = PillKind.Ghost)
                VSpace(4.dp)
                PillButton("輸入錯誤，直接刪除", { confirmDelete = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Delete, kind = PillKind.Soft)
            } else {
                val consumed = action == "CONSUMED"
                Text(if (consumed) "吃了多少？" else "丟掉多少？", style = MaterialTheme.typography.titleLarge)
                Text("可以只處理一部分，剩下的會留在冰箱。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                VSpace(10.dp)
                Stepper(qty, { qty = it.coerceIn(0.5, f.quantity) }, max = f.quantity, unit = f.unit)
                VSpace(14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("返回", { action = null }, kind = PillKind.Soft)
                    PillButton(
                        if (consumed) "確認已食用 ${fmtQty(qty)} ${f.unit}" else "丟棄 ${fmtQty(qty)} ${f.unit}",
                        { if (consumed) doDispose("CONSUMED") else confirmDiscard = true },
                        Modifier.weight(1f), kind = if (consumed) PillKind.Lime else PillKind.Danger, loading = busy,
                    )
                }
            }
        }
    }

    if (confirmDiscard) ConfirmDialog(
        "確定要丟棄嗎？", "${f.name} ${fmtQty(qty)} ${f.unit} 會記為「已丟棄」並計入浪費率。按錯可以在處理紀錄復原。", "確定丟棄",
        onConfirm = { confirmDiscard = false; doDispose("DISCARDED") }, onDismiss = { confirmDiscard = false }, danger = true,
    )
    if (confirmDelete) ConfirmDialog(
        "刪除這筆資料？", "用於輸入錯誤的資料。直接刪除不會記為已食用或已丟棄，也不會出現在處理紀錄。", "刪除",
        onConfirm = {
            confirmDelete = false
            scope.launch {
                attempt { repo.deleteFood(f) }?.let { Toaster.ok(if (it is Outcome.Queued) "離線中，已標示待同步" else "已刪除 ${f.name}") }
                close()
            }
        },
        onDismiss = { confirmDelete = false }, danger = true,
    )
    if (askRestock) ConfirmDialog(
        "${f.name} 用完了", "要加入家庭採買清單嗎？其他家人採買前就能看到。", "加入採買",
        onConfirm = {
            askRestock = false
            scope.launch {
                safely { repo.addShopping(ShoppingInput(f.name, 1.0, f.unit, source = "RESTOCK")) }.onSuccess { r ->
                    when {
                        r == null -> Toaster.info("已記下，連線後加入採買清單")
                        r.duplicate -> Toaster.info("採買清單已經有 ${f.name}（${r.item.createdBy?.displayName ?: "家人"} 加入的）")
                        else -> Toaster.ok("已加入採買清單")
                    }
                }
                close()
            }
        },
        onDismiss = { askRestock = false; close() },
    )
}
