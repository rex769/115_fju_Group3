package com.example.smartfridge.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.example.smartfridge.data.ApiException
import com.example.smartfridge.data.Catalog
import com.example.smartfridge.data.Grants
import com.example.smartfridge.data.HealthInput
import com.example.smartfridge.data.HealthProfile
import com.example.smartfridge.data.HistoryRecord
import com.example.smartfridge.data.HouseholdBrief
import com.example.smartfridge.data.HouseholdDetail
import com.example.smartfridge.data.Invite
import com.example.smartfridge.data.ShoppingInput
import com.example.smartfridge.data.WasteStats
import com.example.smartfridge.domain.fmtQty
import com.example.smartfridge.domain.wasteRate
import com.example.smartfridge.repo
import com.example.smartfridge.ui.ConfirmDialog
import com.example.smartfridge.ui.EmptyState
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.FreshField
import com.example.smartfridge.ui.FreshSwitch
import com.example.smartfridge.ui.Note
import com.example.smartfridge.ui.Pill
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.ProgressRing
import com.example.smartfridge.ui.RoundIcon
import com.example.smartfridge.ui.ScreenHeader
import com.example.smartfridge.ui.SectionTitle
import com.example.smartfridge.ui.SegmentedTabs
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.attempt
import com.example.smartfridge.ui.enter
import com.example.smartfridge.ui.errorText
import com.example.smartfridge.ui.fmtIso
import com.example.smartfridge.ui.fmtTime
import com.example.smartfridge.ui.safely
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import com.example.smartfridge.ui.bleed
import com.example.smartfridge.work.Notifier
import kotlinx.coroutines.launch

// ───────────────────────── 我的 ─────────────────────────

@Composable
fun MeScreen(nav: NavController) {
    val p by repo.prefs.state.collectAsState()
    val house by repo.house.collectAsState()
    val lastSync by repo.lastSync.collectAsState()
    val outbox by repo.outbox.collectAsState()
    val online by repo.online.collectAsState()
    val syncing by repo.syncing.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var canNotify by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    var confirmLogout by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canNotify = Notifier.canNotify(ctx) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        canNotify = ok
        if (!ok) openNotificationSettings(ctx)
    }
    val history = house?.history.orEmpty()
    val rate = wasteRate(history.count { it.action == "DISCARDED" }, history.size)
    val role = house?.members?.firstOrNull { it.userId == p.userId }?.role

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(bottom = 130.dp)) {
        com.example.smartfridge.ui.WaveHeader(Modifier.bleed(Dims.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp).clip(RoundedCornerShape(28.dp)).background(FC.Lime), contentAlignment = Alignment.Center) {
                    Text(p.displayName.take(1), style = MaterialTheme.typography.displayMedium, color = FC.Ink)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.displayName, style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text("@${p.username}・${p.householdName}${if (role == "owner") "・管理者" else ""}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
        VSpace(18.dp)

        // Bento 式的兩格
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlatCard(Modifier.weight(1f).enter(0), color = FC.Forest, border = false, onClick = { nav.navigate("history") }, onClickLabel = "查看處理紀錄") {
                ProgressRing((rate ?: 0.0).toFloat(), 72.dp, 9.dp, FC.Coral, Color.White.copy(alpha = 0.15f)) {
                    Text(rate?.let { "${(it * 100).toInt()}%" } ?: "—", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                VSpace(10.dp)
                Text("浪費率", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(if (rate == null) "尚無處理紀錄" else "依處理紀錄筆數", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
            }
            FlatCard(Modifier.weight(1f).enter(1), color = FC.Lavender, border = false, onClick = { nav.navigate("family") }, onClickLabel = "家庭成員與邀請") {
                Icon(Icons.Rounded.Group, null, tint = FC.LavenderInk, modifier = Modifier.size(40.dp))
                VSpace(10.dp)
                Text("${house?.members?.size ?: 0} 位成員", style = MaterialTheme.typography.headlineMedium, color = FC.Ink)
                Text("家庭成員與邀請碼", style = MaterialTheme.typography.bodySmall, color = FC.LavenderInk)
            }
        }
        VSpace(12.dp)
        LinkRow(Icons.Rounded.History, "處理紀錄與浪費統計", "已食用、已丟棄、復原與再次採買") { nav.navigate("history") }
        LinkRow(Icons.Rounded.MedicalServices, "個人健康設定", "用藥與疾病資料，預設只有自己看得到") { nav.navigate("health") }
        LinkRow(Icons.Rounded.Sync, "同步狀態", "最後同步 ${fmtTime(lastSync)}" + if (outbox.isNotEmpty()) "・${outbox.size} 筆待處理" else "") { nav.navigate("sync") }

        SectionTitle("顯示與輔助")
        FlatCard(Modifier.fillMaxWidth()) {
            FreshSwitch(p.senior, { v -> repo.prefs.edit { putBoolean("senior", v) } }, "高齡模式", "文字放大約 1.35 倍、按鈕加大，下次開啟仍維持")
            FreshSwitch(p.voice, { v -> repo.prefs.edit { putBoolean("voice", v) } }, "語音播報",
                if (com.example.smartfridge.speaker.engineReady) "朗讀即期清單、食譜步驟與保存提醒；關閉後仍保留文字"
                else "這台裝置沒有可用的中文語音引擎，可到 Play 商店安裝「Google 語音服務」；畫面仍保留文字版")
            FreshSwitch(
                p.notify && canNotify,
                { v ->
                    repo.prefs.edit { putBoolean("notify", v) }
                    if (v && !canNotify) {
                        if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(ctx)
                    }
                },
                "到期通知", "紅燈與已過期食材，點通知直接打開那筆食材",
            )
            if (p.notify && !canNotify) {
                Note("通知權限未開啟，到期提醒不會跳出。", color = FC.Butter, icon = Icons.Rounded.Warning)
                VSpace(6.dp)
                PillButton("開啟通知權限", { openNotificationSettings(ctx) }, kind = PillKind.Soft)
            }
            if (p.notify && canNotify) {
                PillButton("立即檢查一次到期食材", {
                    com.example.smartfridge.work.ExpiryWorker.runNow(ctx)
                    Toaster.info("已排入檢查；有紅燈或已過期的食材會跳出通知（同一批食材一天只提醒一次）")
                }, kind = PillKind.Soft)
            }
            VSpace(6.dp)
            Text("提醒由系統排程執行：省電模式、網路中斷、強制停止 App 都可能延後或阻止提醒，不保證固定時刻送達。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
        }

        SectionTitle("連線")
        FlatCard(Modifier.fillMaxWidth()) {
            Text("伺服器", style = MaterialTheme.typography.labelLarge, color = FC.Muted)
            Text(p.serverUrl, style = MaterialTheme.typography.bodyLarge)
            VSpace(6.dp)
            Text(if (online) "已連線" else "離線中", style = MaterialTheme.typography.labelLarge, color = if (online) FC.MintInk else FC.ButterInk)
            VSpace(10.dp)
            PillButton("立即同步", { scope.launch { if (repo.sync()) Toaster.ok("已同步") else Toaster.error("無法連線到伺服器") } }, icon = Icons.Rounded.Sync, loading = syncing)
        }
        VSpace(20.dp)
        PillButton("登出", { confirmLogout = true }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.Logout, kind = PillKind.Ghost)
    }
    if (confirmLogout) ConfirmDialog(
        "要登出嗎？", if (outbox.isNotEmpty()) "還有 ${outbox.size} 筆離線修改沒有送出，登出後會被捨棄。" else "登出後本機快取會清除，重新登入即可取回家庭資料。",
        "登出", onConfirm = { confirmLogout = false; scope.launch { repo.logout() } }, onDismiss = { confirmLogout = false }, danger = outbox.isNotEmpty(),
    )
}

private fun openNotificationSettings(ctx: Context) {
    ctx.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    FlatCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = onClick, onClickLabel = title, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(FC.SurfaceAlt), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = FC.Ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FC.Muted)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = FC.Muted)
        }
    }
}

// ───────────────────────── 家庭成員與邀請 ─────────────────────────

@Composable
fun FamilyScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = repo.prefs.now.userId
    var detail by remember { mutableStateOf<HouseholdDetail?>(null) }
    var invites by remember { mutableStateOf<List<Invite>>(emptyList()) }
    var myHouseholds by remember { mutableStateOf<List<HouseholdBrief>>(emptyList()) }
    var hours by remember { mutableIntStateOf(1) } // index：1天/3天/7天
    var uses by remember { mutableIntStateOf(1) }  // index：1/5/10
    var creating by remember { mutableStateOf(false) }
    var removeId by remember { mutableStateOf<Long?>(null) }
    var rename by remember { mutableStateOf<String?>(null) }
    var joinCode by remember { mutableStateOf("") }
    val isOwner = detail?.members?.any { it.userId == me && it.role == "owner" } == true

    suspend fun load() {
        detail = attempt { repo.householdDetail() } ?: detail
        if (detail?.members?.any { it.userId == me && it.role == "owner" } == true) invites = attempt { repo.invites() } ?: invites
        myHouseholds = runCatching { repo.me().households }.getOrDefault(myHouseholds)
    }
    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(detail?.name ?: repo.prefs.now.householdName, "家庭成員共用庫存、採買清單與處理紀錄。健康資料不共用。", onBack = { nav.popBackStack() }) {
            if (isOwner) PillButton("改名", { rename = detail?.name ?: "" }, kind = PillKind.Soft)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(bottom = 32.dp)) {
            SectionTitle("成員（${detail?.members?.size ?: 0}）")
            detail?.members?.forEachIndexed { i, m ->
                FlatCard(Modifier.fillMaxWidth().padding(vertical = 5.dp).enter(i), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(if (m.role == "owner") FC.Lime else FC.SurfaceAlt), contentAlignment = Alignment.Center) {
                            Text(m.displayName.take(1), style = MaterialTheme.typography.titleLarge)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.displayName + if (m.userId == me) "（我）" else "", style = MaterialTheme.typography.titleMedium)
                            Text(if (m.role == "owner") "管理者" else "成員", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                        }
                        if (isOwner && m.userId != me) RoundIcon(Icons.Rounded.Close, "移除 ${m.displayName}", { removeId = m.userId }, bg = FC.SurfaceAlt)
                    }
                }
            }

            if (isOwner) {
                SectionTitle("邀請家人")
                FlatCard(Modifier.fillMaxWidth(), color = FC.Lime, border = false) {
                    Text("有效期限", style = MaterialTheme.typography.labelLarge)
                    VSpace(6.dp)
                    SegmentedTabs(listOf("1 天", "3 天", "7 天"), hours, { hours = it })
                    VSpace(10.dp)
                    Text("可使用次數", style = MaterialTheme.typography.labelLarge)
                    VSpace(6.dp)
                    SegmentedTabs(listOf("1 次", "5 次", "10 次"), uses, { uses = it })
                    VSpace(12.dp)
                    PillButton("產生邀請碼", {
                        scope.launch {
                            creating = true
                            attempt { repo.createInvite(listOf(24, 72, 168)[hours], listOf(1, 5, 10)[uses]) }?.let { Toaster.ok("邀請碼 ${it.code} 已產生"); load() }
                            creating = false
                        }
                    }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add, loading = creating)
                }
                invites.filter { !it.revoked }.forEach { inv ->
                    val expired = runCatching { java.time.Instant.parse(inv.expiresAt).isBefore(java.time.Instant.now()) }.getOrDefault(false)
                    val usedUp = inv.uses >= inv.maxUses
                    FlatCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(inv.code, style = MaterialTheme.typography.displayMedium.copy(letterSpacing = MaterialTheme.typography.displayMedium.letterSpacing * -1))
                        Text(
                            when {
                                expired -> "已過期"
                                usedUp -> "次數已用完"
                                else -> "到 ${fmtIso(inv.expiresAt)}・已用 ${inv.uses}/${inv.maxUses} 次"
                            },
                            style = MaterialTheme.typography.bodyMedium, color = if (expired || usedUp) FC.CoralInk else FC.Muted,
                        )
                        VSpace(10.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("複製", {
                                ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("邀請碼", inv.code))
                                Toaster.ok("已複製")
                            }, icon = Icons.Rounded.ContentCopy, kind = PillKind.Soft)
                            PillButton("分享", {
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, "加入我們的「${detail?.name}」鮮管家冰箱，邀請碼：${inv.code}"), "分享邀請碼"))
                            }, icon = Icons.Rounded.Share, kind = PillKind.Soft)
                            PillButton("撤銷", { scope.launch { attempt { repo.revokeInvite(inv.id) }?.let { Toaster.ok("已撤銷"); load() } } }, kind = PillKind.Ghost)
                        }
                    }
                }
            } else {
                SectionTitle("離開家庭")
                Note("退出後就不能再讀寫這個家庭的資料，需要重新邀請才能加入。")
                VSpace(8.dp)
                PillButton("退出這個家庭", { removeId = me }, kind = PillKind.Danger)
            }

            SectionTitle("其他家庭")
            myHouseholds.filter { it.id != repo.prefs.now.householdId }.forEach { h ->
                LinkRow(Icons.Rounded.Group, h.name, "切換到這台冰箱") { repo.selectHousehold(h); nav.popBackStack() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FreshField(joinCode, { joinCode = it.uppercase().take(8) }, "用邀請碼加入其他家庭", Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                Spacer(Modifier.width(8.dp))
                PillButton("加入", { scope.launch { attempt { repo.joinHousehold(joinCode) }?.let { Toaster.ok("已加入"); nav.popBackStack() } } }, kind = PillKind.Lime)
            }
        }
    }

    removeId?.let { uid ->
        val self = uid == me
        val who = detail?.members?.firstOrNull { it.userId == uid }?.displayName ?: ""
        ConfirmDialog(
            if (self) "退出這個家庭？" else "移除 $who？",
            if (self) "退出後你將無法再查看或修改這個家庭的冰箱、採買清單與紀錄。" else "$who 將立即失去這個家庭的讀寫權限。",
            if (self) "退出" else "移除",
            onConfirm = {
                removeId = null
                scope.launch { attempt { repo.removeMember(uid) }?.let { if (self) Toaster.ok("已退出") else { Toaster.ok("已移除 $who"); load() } } }
            },
            onDismiss = { removeId = null }, danger = true,
        )
    }
    rename?.let { cur ->
        AlertDialog(
            onDismissRequest = { rename = null }, containerColor = FC.Surface, shape = RoundedCornerShape(30.dp),
            title = { Text("冰箱名稱", style = MaterialTheme.typography.headlineMedium) },
            text = { FreshField(cur, { rename = it.take(30) }, "名稱") },
            confirmButton = { PillButton("儲存", { scope.launch { attempt { repo.renameHousehold(cur) }?.let { rename = null; load() } } }) },
            dismissButton = { PillButton("取消", { rename = null }, kind = PillKind.Soft) },
        )
    }
}

// ───────────────────────── 個人健康設定 ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthScreen(nav: NavController, uid: Long) {
    val me = repo.prefs.now.userId
    val target = if (uid == 0L) me else uid
    val isMe = target == me
    val house by repo.house.collectAsState()
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<Catalog?>(null) }
    var profile by remember { mutableStateOf<HealthProfile?>(null) }
    var meds by remember { mutableStateOf<List<String>>(emptyList()) }
    var conds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var input by remember { mutableStateOf("") }
    var grants by remember { mutableStateOf<Grants?>(null) }
    var denied by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val targetName = house?.members?.firstOrNull { it.userId == target }?.displayName ?: ""

    LaunchedEffect(target) {
        catalog = runCatching { repo.catalog() }.getOrNull()
        try {
            val p = repo.health(target)
            profile = p; meds = p.medications.map { it.name }; conds = p.conditions.toSet()
        } catch (e: ApiException) {
            if (e.status == 403) denied = true else Toaster.error(errorText(e))
        } catch (e: Exception) { Toaster.error(errorText(e)) }
        if (isMe) grants = runCatching { repo.grants() }.getOrNull()
    }

    val suggestions = catalog?.drugs.orEmpty().filter { d ->
        input.isNotBlank() && (d.name.contains(input, true) || d.aliases.any { it.contains(input, true) })
    }.take(5)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (isMe) "個人健康設定" else "協助 $targetName 建檔", if (isMe) "用來提醒藥物與食物的交互作用、疾病飲食限制。" else "你已獲得 $targetName 授權。", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(bottom = 32.dp)) {
            if (denied) {
                EmptyState(Icons.Rounded.MedicalServices, "沒有權限", "健康資料預設只有本人看得到，需要 $targetName 在自己的設定中授權給你。")
                return@Column
            }
            Note("健康資料預設只有你自己看得到。加入家庭不會讓家人看到；照護者需要你另外授權。本功能不能取代醫師或藥師，也不會建議停藥或調整劑量。")

            SectionTitle("目前用藥")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                meds.forEach { m ->
                    val saved = profile?.medications?.firstOrNull { it.name == m }
                    val (bg, fg) = when {
                        saved == null -> FC.SurfaceAlt to FC.Ink
                        saved.recognized -> FC.Mint to FC.MintInk
                        else -> FC.Butter to FC.ButterInk
                    }
                    Row(
                        Modifier.heightIn(min = Dims.touch).clip(CircleShape).background(bg).clickable(onClickLabel = "移除 $m") { meds = meds - m }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(m, style = MaterialTheme.typography.labelLarge, color = fg)
                            Text(
                                when {
                                    saved == null -> "尚未儲存"
                                    saved.recognized -> "已辨識：${saved.ingredient}"
                                    else -> "無法辨識"
                                }, style = MaterialTheme.typography.labelSmall, color = fg,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Close, null, tint = fg, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (meds.isEmpty()) Text("尚未填寫", style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
            VSpace(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FreshField(input, { input = it.take(40) }, "輸入具體藥名，例如 Warfarin", Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                PillButton("加入", { if (input.isNotBlank() && input.trim() !in meds) meds = meds + input.trim(); input = "" }, kind = PillKind.Lime)
            }
            suggestions.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dims.touch).clip(RoundedCornerShape(14.dp)).clickable { if (d.name !in meds) meds = meds + d.name; input = "" }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(d.aliases.take(2).joinToString("、"), style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                }
            }
            VSpace(6.dp)
            Text("請填具體藥品名稱。只寫「降血壓藥」「降血脂藥」這類類別無法比對，會被標成無法辨識。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)

            SectionTitle("疾病狀況")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                catalog?.conditions.orEmpty().forEach { c ->
                    val on = c.code in conds
                    Box(
                        Modifier.heightIn(min = Dims.touch).clip(CircleShape).background(if (on) FC.Ink else FC.Surface)
                            .clickable { conds = if (on) conds - c.code else conds + c.code }.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(c.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else FC.Ink) }
                }
            }
            VSpace(16.dp)
            PillButton("儲存", {
                scope.launch {
                    saving = true
                    attempt { repo.saveHealth(target, HealthInput(meds, conds.toList())) }?.let { p ->
                        profile = p
                        val bad = p.medications.filterNot { it.recognized }
                        if (bad.isEmpty()) Toaster.ok("已儲存") else Toaster.info("已儲存，但「${bad.joinToString("、") { it.name }}」無法辨識，相關檢查會顯示資料不足")
                    }
                    saving = false
                }
            }, Modifier.fillMaxWidth(), loading = saving)
            profile?.updatedAt?.let { Text("上次更新 ${fmtIso(it)}", style = MaterialTheme.typography.bodySmall, color = FC.Muted, modifier = Modifier.padding(top = 6.dp)) }

            if (isMe) {
                SectionTitle("授權照護者")
                Text("被授權的家人可以查看並協助你建檔，你隨時可以撤銷。", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                VSpace(6.dp)
                house?.members.orEmpty().filter { it.userId != me }.forEach { m ->
                    val granted = grants?.granted?.any { it.userId == m.userId } == true
                    FreshSwitch(granted, { v ->
                        scope.launch {
                            attempt { if (v) repo.grant(m.userId) else repo.revokeGrant(m.userId) }?.let { grants = runCatching { repo.grants() }.getOrNull() }
                        }
                    }, m.displayName, if (granted) "可以查看與協助建檔" else "看不到你的健康資料")
                }
                if (!grants?.receivedFrom.isNullOrEmpty()) {
                    SectionTitle("我協助照護的人")
                    grants!!.receivedFrom.forEach { g ->
                        LinkRow(Icons.Rounded.MedicalServices, g.displayName, "查看與協助建檔") { nav.navigate("health?uid=${g.userId}") }
                    }
                }
            }
            VSpace(12.dp)
            catalog?.rulesVersion?.takeIf { it.isNotBlank() }?.let {
                Text("藥食規則版本 $it（示範資料，正式使用前須經專業人員審閱）", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
            }
        }
    }
}

// ───────────────────────── 同步狀態 ─────────────────────────

@Composable
fun SyncScreen(nav: NavController) {
    val outbox by repo.outbox.collectAsState()
    val online by repo.online.collectAsState()
    val syncing by repo.syncing.collectAsState()
    val lastSync by repo.lastSync.collectAsState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("同步狀態", if (online) "已連線・最後同步 ${fmtTime(lastSync)}" else "離線中・最後同步 ${fmtTime(lastSync)}", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter)) {
            PillButton("立即同步", { scope.launch { if (repo.sync()) Toaster.ok("已同步") else Toaster.error("無法連線到伺服器") } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Sync, loading = syncing)
            VSpace(12.dp)
            Note("離線時的修改會先標示「待同步」，連線後依序送出；伺服器用同一個操作識別碼去重，不會重複新增或扣除。如果期間有家人改了同一筆資料，會標示「需要重新確認」，不會悄悄覆蓋。")
            SectionTitle("待處理（${outbox.size}）")
            if (outbox.isEmpty()) Text("沒有待同步的修改", style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
            outbox.forEach { op ->
                val (bg, label) = when (op.state) {
                    "CONFLICT" -> FC.Coral to "與其他家人的修改衝突"
                    "FAILED" -> FC.Butter to "伺服器拒絕"
                    else -> FC.Sky to "待同步"
                }
                FlatCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), color = bg, border = false, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(op.label, style = MaterialTheme.typography.titleMedium)
                            Text("$label・${fmtTime(op.createdAt)}" + (op.error?.let { "\n$it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                        }
                        if (op.state != "PENDING") PillButton("知道了", { scope.launch { repo.dismissOp(op); repo.sync() } }, kind = PillKind.Primary)
                    }
                }
            }
        }
    }
}

// ───────────────────────── 處理紀錄 ─────────────────────────

@Composable
fun HistoryScreen(nav: NavController) {
    val house by repo.house.collectAsState()
    val online by repo.online.collectAsState()
    val scope = rememberCoroutineScope()
    var filter by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<WasteStats?>(null) }
    var deleting by remember { mutableStateOf<HistoryRecord?>(null) }
    var confirmRestore by remember { mutableStateOf<Pair<HistoryRecord, String>?>(null) }
    val history = house?.history.orEmpty()

    LaunchedEffect(history, online) { stats = if (online) runCatching { repo.waste() }.getOrNull() else null }
    val discarded = stats?.discarded ?: history.count { it.action == "DISCARDED" }
    val consumed = stats?.consumed ?: history.count { it.action == "CONSUMED" }
    val total = stats?.total ?: history.size
    val rate = wasteRate(discarded, total)
    val shown = history.filter { filter == 0 || (filter == 1 && it.action == "CONSUMED") || (filter == 2 && it.action == "DISCARDED") }

    fun restore(r: HistoryRecord, confirm: Boolean) = scope.launch {
        try {
            val f = repo.restore(r, confirm)
            Toaster.ok("已復原：${f.name} 現在有 ${fmtQty(f.quantity)} ${f.unit}")
        } catch (e: ApiException) {
            if (e.code == "restore_needs_confirm") confirmRestore = r to (e.message ?: "")
            else Toaster.error(errorText(e))
        } catch (e: Exception) { Toaster.error(errorText(e)) }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("處理紀錄", "已食用與已丟棄的食材。按錯可以復原。", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(bottom = 32.dp)) {
            FlatCard(Modifier.fillMaxWidth(), color = FC.Forest, border = false) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing((rate ?: 0.0).toFloat(), 120.dp, 14.dp, FC.Coral, Color.White.copy(alpha = 0.14f)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rate?.let { "${"%.0f".format(it * 100)}%" } ?: "—", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                            Text("浪費率", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        if (total == 0) Text("尚無處理紀錄", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        else {
                            Text("已食用 $consumed 筆", style = MaterialTheme.typography.titleLarge, color = FC.Lime)
                            Text("已丟棄 $discarded 筆", style = MaterialTheme.typography.titleLarge, color = FC.Coral)
                            Text("共 $total 筆", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        }
                    }
                }
                VSpace(10.dp)
                Text("浪費率＝已丟棄筆數 ÷ 全部處理筆數（筆數口徑），不把瓶、顆、公斤等不同單位相加。", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
            VSpace(14.dp)
            SegmentedTabs(listOf("全部", "已食用", "已丟棄"), filter, { filter = it })
            VSpace(6.dp)
            if (!online) Note("離線中：可以查看紀錄，但復原與永久刪除需要連線。", color = FC.Butter)
            shown.forEachIndexed { i, r ->
                val eaten = r.action == "CONSUMED"
                FlatCard(Modifier.fillMaxWidth().padding(vertical = 5.dp).enter(i), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(if (eaten) "已食用" else "已丟棄", if (eaten) FC.Mint else FC.Coral, if (eaten) FC.MintInk else FC.CoralInk)
                        Spacer(Modifier.width(8.dp))
                        Text("${r.foodName}  ${fmtQty(r.quantity)} ${r.unit}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    Text("${r.actor?.displayName ?: ""}・${fmtIso(r.createdAt)}", style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                    VSpace(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillButton("復原", { restore(r, false) }, icon = Icons.Rounded.Restore, kind = PillKind.Ghost, enabled = online)
                        PillButton("再買", {
                            scope.launch {
                                safely { repo.addShopping(ShoppingInput(r.foodName, 1.0, r.unit, source = "HISTORY")) }.onSuccess { res ->
                                    Toaster.ok(when { res == null -> "離線中，已標示待同步"; res.duplicate -> "採買清單已經有了"; else -> "已加入採買清單" })
                                }
                            }
                        }, icon = Icons.Rounded.ShoppingCart, kind = PillKind.Soft)
                        Spacer(Modifier.weight(1f))
                        RoundIcon(Icons.Rounded.Delete, "永久刪除這筆紀錄", { deleting = r }, bg = FC.SurfaceAlt, tint = FC.CoralInk)
                    }
                }
            }
            if (shown.isEmpty()) EmptyState(Icons.Rounded.History, "尚無處理紀錄", "在冰箱點一下食材，標記已食用或已丟棄，就會出現在這裡。")
        }
    }

    deleting?.let { r ->
        ConfirmDialog(
            "永久刪除這筆紀錄？", "「${r.foodName} ${fmtQty(r.quantity)} ${r.unit}」的${if (r.action == "CONSUMED") "食用" else "丟棄"}紀錄會永久刪除，無法復原，統計也會重新計算。食材本身不會被改回庫存。",
            "永久刪除",
            onConfirm = { deleting = null; scope.launch { attempt { repo.deleteHistory(r) }?.let { Toaster.ok("已永久刪除") } } },
            onDismiss = { deleting = null }, danger = true, requireAck = "我了解刪除後無法復原",
        )
    }
    confirmRestore?.let { (r, msg) ->
        ConfirmDialog(
            "這筆食材之後又被修改過", msg.ifBlank { "處理之後，這筆食材又被家人修改過。" } + "\n\n確定要把 ${fmtQty(r.quantity)} ${r.unit} 加回庫存嗎？",
            "仍要復原", onConfirm = { confirmRestore = null; restore(r, true) }, onDismiss = { confirmRestore = null },
        )
    }
}
