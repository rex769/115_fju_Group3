package com.example.smartfridge.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.smartfridge.data.ApiException
import com.example.smartfridge.data.Outcome
import com.example.smartfridge.data.ShoppingInput
import com.example.smartfridge.data.ShoppingItem
import com.example.smartfridge.domain.fmtQty
import com.example.smartfridge.repo
import com.example.smartfridge.ui.EmptyState
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.FreshField
import com.example.smartfridge.ui.Note
import com.example.smartfridge.ui.Pill
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.RoundIcon
import com.example.smartfridge.ui.SectionTitle
import com.example.smartfridge.ui.Stepper
import com.example.smartfridge.ui.SyncBar
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.enter
import com.example.smartfridge.ui.errorText
import com.example.smartfridge.ui.fmtTime
import com.example.smartfridge.ui.foodRoute
import com.example.smartfridge.ui.safely
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import com.example.smartfridge.ui.WaveHeader
import com.example.smartfridge.ui.bleed
import com.example.smartfridge.ui.glass
import kotlinx.coroutines.launch

private fun sourceLabel(s: String) = when (s) {
    "RESTOCK" -> "吃完補貨"
    "RECIPE" -> "食譜缺料"
    "HISTORY" -> "紀錄再買"
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingScreen(nav: NavController) {
    val house by repo.house.collectAsState()
    val online by repo.online.collectAsState()
    val syncing by repo.syncing.collectAsState()
    val lastSync by repo.lastSync.collectAsState()
    val outbox by repo.outbox.collectAsState()
    val scope = rememberCoroutineScope()

    var newName by rememberSaveable { mutableStateOf("") }
    var newQty by rememberSaveable { mutableDoubleStateOf(1.0) }
    var adding by remember { mutableStateOf(false) }

    val items = house?.shopping.orEmpty()
    val pending = items.filter { it.status == "PENDING" }
    val bought = items.filter { it.status == "PURCHASED" }
    val stocked = items.filter { it.status == "STOCKED" }
    val ghost = outbox.filter { it.kind == "SHOP_CREATE" && it.state == "PENDING" }
        .mapNotNull { op -> op.body?.let { runCatching { repo.api.json.decodeFromString<ShoppingInput>(it) }.getOrNull() } }
    val pendingTargets = outbox.filter { it.state == "PENDING" }.mapNotNull { it.targetId }.toSet()

    fun add() {
        val n = newName.trim()
        if (n.isEmpty()) { Toaster.error("請輸入要買的東西"); return }
        scope.launch {
            adding = true
            safely { repo.addShopping(ShoppingInput(n, newQty)) }.onSuccess { r ->
                when {
                    r == null -> Toaster.info("離線中，已標示待同步")
                    r.duplicate -> Toaster.info("清單已經有「${r.item.name}」（${r.item.createdBy?.displayName ?: "家人"} 加入），不用重複買")
                    else -> Toaster.ok("已加入「$n」")
                }
                newName = ""; newQty = 1.0
            }
            adding = false
        }
    }

    fun toggle(item: ShoppingItem) = scope.launch {
        try {
            val r = repo.setPurchased(item, item.status == "PENDING")
            if (r is Outcome.Queued) Toaster.info("離線中，已標示待同步")
        } catch (e: ApiException) {
            Toaster.error(if (e.code == "version_conflict") "這項剛被其他家人更新，已重新整理" else errorText(e))
            repo.sync()
        } catch (e: Exception) { Toaster.error(errorText(e)) }
    }

    fun remove(item: ShoppingItem) = scope.launch {
        safely { repo.deleteShopping(item) }.onSuccess { Toaster.ok(if (it is Outcome.Queued) "離線中，已標示待同步" else "已移除「${item.name}」") }
    }

    PullToRefreshBox(isRefreshing = syncing, onRefresh = { scope.launch { if (!repo.sync()) Toaster.info("無法連線，顯示的是快取資料") } }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Dims.gutter, end = Dims.gutter, bottom = 130.dp)) {
            item {
                Column {
                    WaveHeader(Modifier.bleed(Dims.gutter)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("全家共用", style = MaterialTheme.typography.labelLarge, color = FC.Lime)
                                Text("採買清單", style = MaterialTheme.typography.displayMedium, color = Color.White)
                                Text("最後同步 ${fmtTime(lastSync)}・還沒買 ${pending.size} 項・待入庫 ${bought.size} 項", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                            }
                            RoundIcon(Icons.Rounded.Refresh, "重新整理", { scope.launch { repo.sync() } }, Modifier.glass(), bg = Color.Transparent, tint = Color.White)
                        }
                    }
                    SyncBar(online, syncing, lastSync, outbox.count { it.state == "PENDING" }, outbox.count { it.state != "PENDING" },
                        onClick = { nav.navigate("sync") }, modifier = Modifier.padding(top = 14.dp))
                    VSpace(16.dp)
                    // 新增
                    FlatCard(Modifier.fillMaxWidth(), color = FC.Lime, border = false) {
                        FreshField(newName, { newName = it.take(50) }, "要買什麼？")
                        VSpace(10.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Stepper(newQty, { newQty = it }, modifier = Modifier.weight(1f))
                            PillButton("加入", ::add, icon = Icons.Rounded.Add, loading = adding)
                        }
                    }
                }
            }
            if (ghost.isNotEmpty()) items(ghost) { g ->
                FlatCard(Modifier.fillMaxWidth().padding(top = 8.dp), color = FC.Sky, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudUpload, null, tint = FC.SkyInk)
                        Spacer(Modifier.width(10.dp))
                        Text("${g.name} ${fmtQty(g.quantity)} ${g.unit}・待同步", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item { SectionTitle("還沒買（${pending.size}）") }
            itemsIndexed(pending, key = { _, it -> it.id }) { i, it ->
                ShopRow(it, it.id in pendingTargets, Modifier.enter(i).animateItem(), onToggle = { toggle(it) }, onRemove = { remove(it) }, onStock = null)
            }
            if (pending.isEmpty()) item { Text("目前沒有待買項目", style = MaterialTheme.typography.bodyMedium, color = FC.Muted) }

            item { SectionTitle("已購買・待入庫（${bought.size}）") }
            itemsIndexed(bought, key = { _, it -> it.id }) { i, it ->
                ShopRow(it, it.id in pendingTargets, Modifier.enter(i).animateItem(), onToggle = { toggle(it) }, onRemove = { remove(it) },
                    onStock = { nav.navigate(foodRoute(shop = it.id)) })
            }
            item {
                VSpace(8.dp)
                Note("勾選「已購買」不等於已入庫。按「入庫」時請確認數量、位置，並填寫這次的到期日，才會加進冰箱。")
            }
            if (stocked.isNotEmpty()) {
                item { SectionTitle("最近已入庫") }
                items(stocked, key = { it.id }) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Inventory2, null, tint = FC.MintInk, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("${it.name} ${fmtQty(it.quantity)} ${it.unit}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(it.purchasedBy?.displayName ?: "", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                    }
                }
            }
            if (items.isEmpty() && ghost.isEmpty()) item {
                EmptyState(Icons.Rounded.ShoppingBasket, "清單是空的", "食材吃完時、食譜缺料時，或在上方直接加入。全家看到的是同一份清單。")
            }
        }
    }
}

@Composable
private fun ShopRow(
    item: ShoppingItem, pendingSync: Boolean, modifier: Modifier,
    onToggle: () -> Unit, onRemove: () -> Unit, onStock: (() -> Unit)?,
) {
    val done = item.status != "PENDING"
    val scale by animateFloatAsState(if (done) 1f else 0.6f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "chk")
    val box by animateColorAsState(if (done) FC.Ink else Color.Transparent, label = "box")
    FlatCard(modifier.fillMaxWidth().padding(vertical = 5.dp), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(Dims.touch).clip(CircleShape).clickable(role = Role.Checkbox, onClickLabel = if (done) "改回未購買" else "勾選已購買", onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(box)
                        .then(if (!done) Modifier.background(FC.SurfaceAlt) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(Icons.Rounded.Check, null, tint = FC.Lime, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                }
            }
            Spacer(Modifier.width(6.dp))
            com.example.smartfridge.ui.FoodAvatar(item.name, com.example.smartfridge.domain.Light.UNKNOWN, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${item.name}  ${fmtQty(item.quantity)} ${item.unit}",
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                Text(
                    listOfNotNull(
                        if (done) "已購買・尚未入庫" else "尚未購買",
                        item.createdBy?.displayName?.let { "$it 加入" },
                        sourceLabel(item.source),
                        item.note.ifBlank { null },
                    ).joinToString("・"),
                    style = MaterialTheme.typography.bodySmall, color = FC.Muted,
                )
            }
            if (pendingSync) Pill("待同步", FC.Sky)
            if (onStock != null) PillButton("入庫", onStock, kind = PillKind.Lime)
            RoundIcon(Icons.Rounded.Close, "移除「${item.name}」", onRemove, bg = Color.Transparent, tint = FC.Muted)
        }
    }
}
