package com.example.smartfridge.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.smartfridge.repo
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.FreshField
import com.example.smartfridge.ui.Note
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.SegmentedTabs
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.attempt
import com.example.smartfridge.ui.enter
import com.example.smartfridge.ui.theme.FC
import kotlinx.coroutines.launch

/** 開場的動態裝飾：三個燈號色塊上下浮動、方塊緩慢旋轉。 */
@Composable
private fun HeroMotion(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "hero")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "bob")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "spin")
    Box(modifier.height(150.dp).fillMaxWidth()) {
        Box(Modifier.offset(x = 210.dp, y = 6.dp).size(96.dp).rotate(spin).clip(RoundedCornerShape(30.dp)).background(FC.Lime))
        Box(Modifier.offset(x = 12.dp, y = (60 + bob * 14).dp).size(46.dp).clip(CircleShape).background(FC.Coral))
        Box(Modifier.offset(x = 70.dp, y = (24 + (1 - bob) * 18).dp).size(34.dp).clip(CircleShape).background(FC.Butter))
        Box(Modifier.offset(x = 120.dp, y = (78 + bob * 10).dp).size(56.dp).clip(CircleShape).background(FC.Mint))
    }
}

@Composable
fun LoginScreen() {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) } // 0 登入 1 註冊
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf(repo.prefs.now.serverUrl) }
    var showServer by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf(mapOf<String, String>()) }

    fun validate(): Boolean {
        val e = mutableMapOf<String, String>()
        if (!Regex("^[A-Za-z0-9_]{3,32}$").matches(username.trim())) e["username"] = "3–32 個英文字母、數字或底線"
        if (password.length < 6) e["password"] = "密碼至少 6 個字"
        if (tab == 1 && displayName.isBlank()) e["displayName"] = "請輸入家人怎麼稱呼你，例如「奶奶」"
        errors = e
        return e.isEmpty()
    }

    // 上半深綠、下半淺色，表單比畫面短時底部不會露出綠色
    Box(Modifier.fillMaxSize().background(FC.Bg)) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).background(FC.Forest))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding(),
    ) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            HeroMotion()
            Text("鮮管家", style = MaterialTheme.typography.displayLarge, color = Color.White)
            Text("智慧冰箱", style = MaterialTheme.typography.displayMedium, color = FC.Lime)
            VSpace(8.dp)
            Text("全家一起管冰箱：即期提醒、共用採買、食譜推薦與用藥飲食提醒。", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f))
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(FC.Bg)
                .padding(20.dp).navigationBarsPadding(),
        ) {
            SegmentedTabs(listOf("登入", "註冊新帳號"), tab, { tab = it; errors = emptyMap() })
            VSpace(16.dp)
            FreshField(
                username, { username = it }, "帳號", error = errors["username"],
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None),
            )
            VSpace(8.dp)
            FreshField(password, { password = it }, "密碼", error = errors["password"], visualPassword = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            AnimatedVisibility(tab == 1) {
                Column {
                    VSpace(8.dp)
                    FreshField(displayName, { displayName = it }, "顯示名稱（例如：奶奶、女兒）", error = errors["displayName"])
                }
            }
            VSpace(16.dp)
            PillButton(
                if (tab == 0) "登入" else "建立帳號", icon = Icons.AutoMirrored.Rounded.Login, loading = busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (!validate()) return@PillButton
                    scope.launch {
                        busy = true
                        attempt {
                            if (tab == 0) repo.login(server, username, password)
                            else repo.register(server, username, password, displayName)
                        }
                        busy = false
                    }
                },
            )
            VSpace(14.dp)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { showServer = !showServer }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Dns, null, tint = FC.Muted)
                Spacer(Modifier.size(8.dp))
                Text("伺服器設定", style = MaterialTheme.typography.labelLarge, color = FC.Muted, modifier = Modifier.weight(1f))
                Text(if (showServer) "收起" else "展開", style = MaterialTheme.typography.labelMedium, color = FC.Muted)
            }
            AnimatedVisibility(showServer) {
                Column {
                    FreshField(server, { server = it }, "伺服器位址", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    VSpace(6.dp)
                    Note("預設連正式後端 https://group-app-api.whl.tw/api。本機開發：模擬器用 http://10.0.2.2:3000/api，手機用電腦在區網的 IP，例如 http://192.168.1.20:3000/api。")
                    VSpace(8.dp)
                    PillButton("測試連線", kind = PillKind.Ghost, onClick = {
                        scope.launch { attempt { repo.testServer(server) }?.let { Toaster.ok("連線成功") } }
                    })
                }
            }
        }
    }
    com.example.smartfridge.ui.StatusBarStrip(FC.Forest)
    }
}

@Composable
fun HouseholdSetupScreen() {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("家用冰箱") }
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val p = repo.prefs.now

    com.example.smartfridge.ui.StatusBarStrip(FC.Bg)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp).imePadding()) {
        VSpace(12.dp)
        Text("嗨，${p.displayName}", style = MaterialTheme.typography.titleLarge, color = FC.Muted)
        Text("先建立或加入\n一台家庭冰箱", style = MaterialTheme.typography.displayMedium)
        VSpace(20.dp)
        FlatCard(Modifier.fillMaxWidth().enter(0), color = FC.Lime, border = false) {
            Icon(Icons.Rounded.Kitchen, null, tint = FC.Ink, modifier = Modifier.size(36.dp))
            VSpace(8.dp)
            Text("建立新的冰箱", style = MaterialTheme.typography.headlineMedium)
            Text("你會成為管理者，之後可以產生邀請碼給家人。", style = MaterialTheme.typography.bodyMedium)
            VSpace(12.dp)
            FreshField(name, { name = it }, "冰箱名稱")
            VSpace(10.dp)
            PillButton("建立", loading = busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (name.isBlank()) { Toaster.error("請輸入冰箱名稱"); return@PillButton }
                scope.launch { busy = true; attempt { repo.createHousehold(name) }; busy = false }
            })
        }
        VSpace(14.dp)
        FlatCard(Modifier.fillMaxWidth().enter(1)) {
            Icon(Icons.Rounded.GroupAdd, null, tint = FC.Ink, modifier = Modifier.size(36.dp))
            VSpace(8.dp)
            Text("用邀請碼加入", style = MaterialTheme.typography.headlineMedium)
            Text("向家中管理者索取 8 碼邀請碼。邀請碼有期限，也可能被撤銷。", style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
            VSpace(12.dp)
            FreshField(code, { code = it.uppercase().take(8) }, "邀請碼",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii))
            VSpace(10.dp)
            PillButton("加入", kind = PillKind.Lime, loading = busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (code.length != 8) { Toaster.error("邀請碼是 8 碼"); return@PillButton }
                scope.launch { busy = true; attempt { repo.joinHousehold(code) }; busy = false }
            })
        }
        VSpace(20.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PillButton("登出", kind = PillKind.Soft, onClick = { scope.launch { repo.logout() } })
        }
    }
}
