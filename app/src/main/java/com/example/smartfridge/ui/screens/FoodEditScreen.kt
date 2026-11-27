package com.example.smartfridge.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import com.example.smartfridge.data.ApiException
import com.example.smartfridge.data.BarcodeResp
import com.example.smartfridge.data.Food
import com.example.smartfridge.data.FoodInput
import com.example.smartfridge.data.Outcome
import com.example.smartfridge.data.SafetyResp
import com.example.smartfridge.data.VisionResp
import com.example.smartfridge.domain.Loc
import com.example.smartfridge.domain.QUICK_DAYS
import com.example.smartfridge.domain.STORAGE_DISCLAIMER
import com.example.smartfridge.domain.StorageTip
import com.example.smartfridge.domain.TEMPLATES
import com.example.smartfridge.domain.Template
import com.example.smartfridge.domain.VoiceParser
import com.example.smartfridge.domain.VoiceResult
import com.example.smartfridge.domain.daysLeft
import com.example.smartfridge.domain.expiryText
import com.example.smartfridge.domain.fmtQty
import com.example.smartfridge.domain.lightOf
import com.example.smartfridge.domain.parseDate
import com.example.smartfridge.domain.storageTipFor
import com.example.smartfridge.repo
import com.example.smartfridge.speaker
import com.example.smartfridge.ui.FlatCard
import com.example.smartfridge.ui.FreshField
import com.example.smartfridge.ui.InsufficientCard
import com.example.smartfridge.ui.Note
import com.example.smartfridge.ui.Pill
import com.example.smartfridge.ui.PillButton
import com.example.smartfridge.ui.PillKind
import com.example.smartfridge.ui.ScreenHeader
import com.example.smartfridge.ui.SectionTitle
import com.example.smartfridge.ui.SegmentedTabs
import com.example.smartfridge.ui.StatusPill
import com.example.smartfridge.ui.Stepper
import com.example.smartfridge.ui.Toaster
import com.example.smartfridge.ui.VSpace
import com.example.smartfridge.ui.WarningCard
import com.example.smartfridge.ui.errorText
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Serializable private data class ConflictBody(val current: Food? = null)

private val MODES = listOf("manual", "barcode", "photo", "voice")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FoodEditScreen(nav: NavController, id: Long, shopId: Long, mode: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val house by repo.house.collectAsState()
    val online by repo.online.collectAsState()
    val editing = house?.foods?.firstOrNull { it.id == id }
    val shopItem = house?.shopping?.firstOrNull { it.id == shopId }
    val today = LocalDate.now()

    var name by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableDoubleStateOf(1.0) }
    var unit by rememberSaveable { mutableStateOf("個") }
    var loc by rememberSaveable { mutableStateOf(Loc.COLD) }
    var purchase by rememberSaveable { mutableStateOf<String?>(today.toString()) }
    var expiry by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var barcode by rememberSaveable { mutableStateOf("") }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(MODES.indexOf(mode).coerceAtLeast(0)) }
    var errors by remember { mutableStateOf(mapOf<String, String>()) }
    var saving by remember { mutableStateOf(false) }

    var tip by remember { mutableStateOf<StorageTip?>(null) }
    var daysText by rememberSaveable { mutableStateOf("") }
    var tipAck by rememberSaveable { mutableStateOf("") }
    var datePickerFor by remember { mutableStateOf<String?>(null) } // "expiry" | "purchase"
    var yearAsk by remember { mutableStateOf<VoiceResult?>(null) }
    var conflict by remember { mutableStateOf<Food?>(null) }
    var photoIntro by remember { mutableStateOf(false) }
    var safety by remember { mutableStateOf<SafetyResp?>(null) }

    fun fill(f: Food) {
        name = f.name; qty = f.quantity; unit = f.unit; loc = Loc.of(f.location)
        purchase = f.purchaseDate; expiry = f.expiryDate; note = f.note; barcode = f.barcode.orEmpty()
    }

    LaunchedEffect(editing, shopItem) {
        if (loaded) return@LaunchedEffect
        when {
            id != 0L && editing != null -> { fill(editing); loaded = true }
            shopId != 0L && shopItem != null -> {
                name = shopItem.name; qty = shopItem.quantity; unit = shopItem.unit
                TEMPLATES.firstOrNull { shopItem.name.contains(it.name) }?.let { loc = it.loc }
                loaded = true
            }
            id == 0L && shopId == 0L -> loaded = true
        }
    }

    fun checkTip(n: String = name, l: Loc = loc) {
        val t = storageTipFor(n, l)
        if (t != null && tipAck != "$n|${l.code}") {
            tip = t // 不自動播報：由使用者按「朗讀」
        }
    }

    fun applyTemplate(t: Template) {
        name = t.name; unit = t.unit; loc = t.loc
        expiry = today.plusDays(t.suggestDays.toLong()).toString()
        Toaster.info("已帶入「${t.name}」模板，期限 ${t.suggestDays} 天只是預設，請對照包裝修改")
    }

    // ───── 語音 ─────
    fun applyVoice(r: VoiceResult) {
        r.name?.let { n ->
            name = n
            TEMPLATES.firstOrNull { n.contains(it.name) }?.let { t -> if (r.unit == null) unit = t.unit; loc = t.loc }
        }
        r.quantity?.let { qty = it }
        r.unit?.let { unit = it }
        when {
            r.days != null -> expiry = today.plusDays(r.days.toLong()).toString()
            r.month != null && r.day != null && r.year != null ->
                runCatching { LocalDate.of(r.year, r.month, r.day) }.onSuccess { expiry = it.toString() }
                    .onFailure { Toaster.error("日期不正確，請在下方重新選擇") }
            r.needsYear -> yearAsk = r
            else -> Toaster.info("沒有聽到日期，請在下方補上到期日")
        }
        if (r.name == null) Toaster.info("沒有聽到食材名稱，請在下方補上")
    }
    var heard by rememberSaveable { mutableStateOf("") }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (text != null) { heard = text; VoiceParser.parse(text)?.let(::applyVoice) }
    }
    fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-TW")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "請說：牛奶 十一月二十五日到期")
        try { speech.launch(i) } catch (_: ActivityNotFoundException) {
            Toaster.info("這台手機沒有語音辨識服務，請用下方文字框輸入")
        }
    }

    // ───── 條碼 ─────
    var barcodeBusy by remember { mutableStateOf(false) }
    var barcodeResult by remember { mutableStateOf<BarcodeResp?>(null) }
    var barcodeMiss by remember { mutableStateOf(false) }
    fun lookup(code: String) {
        val c = code.filter(Char::isDigit)
        if (c.length !in 8..14) { Toaster.error("條碼應為 8–14 位數字"); return }
        barcode = c
        scope.launch {
            barcodeBusy = true; barcodeMiss = false; barcodeResult = null
            try {
                val r = repo.barcode(c)
                if (r == null || !r.found) barcodeMiss = true
                else {
                    barcodeResult = r
                    name = r.name.orEmpty().take(50)
                    if (!r.spec.isNullOrBlank() && note.isBlank()) note = r.spec
                    TEMPLATES.firstOrNull { name.contains(it.name) }?.let { unit = it.unit; loc = it.loc }
                }
            } catch (e: Exception) {
                Toaster.error(errorText(e) + "，請改用手動輸入")
            }
            barcodeBusy = false
        }
    }
    fun startScan() {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128)
            .build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { b -> b.rawValue?.let(::lookup) }
            .addOnFailureListener { Toaster.info("無法開啟掃描（需要 Google Play 服務），請直接輸入條碼數字") }
    }

    // ───── 拍照 ─────
    var visionBusy by remember { mutableStateOf(false) }
    var vision by remember { mutableStateOf<VisionResp?>(null) }
    val captureFile = remember { File(ctx.cacheDir, "photos/capture.jpg").apply { parentFile?.mkdirs() } }
    val captureUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", captureFile) }
    fun recognize(uri: Uri) {
        scope.launch {
            visionBusy = true; vision = null
            try {
                val b64 = jpegBase64(ctx, uri)
                vision = repo.vision(b64)
            } catch (e: ApiException) {
                Toaster.error(if (e.code == "vision_unavailable") "伺服器尚未設定 AI 辨識服務，請改用手動輸入" else errorText(e))
            } catch (e: Exception) {
                Toaster.error(errorText(e))
            } finally {
                captureFile.delete() // 不保存原圖
                visionBusy = false
            }
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) recognize(captureUri) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::recognize) }

    // 第一次進來依模式自動開始
    LaunchedEffect(Unit) {
        if (id != 0L || shopId != 0L) return@LaunchedEffect
        when (mode) {
            "barcode" -> startScan()
            "photo" -> photoIntro = true
            "voice" -> startVoice()
        }
    }

    // 名稱停止輸入一下就做藥食檢查（本人）
    LaunchedEffect(name, online) {
        safety = null
        if (name.isBlank() || !online) return@LaunchedEffect
        delay(900)
        safety = runCatching { repo.safety(listOf(name.trim()), listOf(repo.prefs.now.userId)) }.getOrNull()
    }

    fun input() = FoodInput(name.trim(), qty, unit.trim(), loc.code, purchase, expiry, note.trim(), barcode.ifBlank { null })

    fun save() {
        val e = mutableMapOf<String, String>()
        if (name.isBlank()) e["name"] = "請輸入名稱"
        if (name.length > 50) e["name"] = "名稱最多 50 字"
        if (qty <= 0) e["qty"] = "數量要大於 0"
        if (unit.isBlank()) e["unit"] = "請輸入單位"
        errors = e
        if (e.isNotEmpty()) { Toaster.error(e.values.first()); return }
        scope.launch {
            saving = true
            try {
                val out = when {
                    editing != null -> repo.updateFood(editing, input())
                    shopItem != null -> repo.stockIn(shopItem, input())
                    else -> repo.addFood(input())
                }
                if (out is Outcome.Queued) Toaster.info("離線中，已標示待同步；連線後由伺服器確認")
                else Toaster.ok(if (shopItem != null) "已入庫 ${name.trim()}" else "已儲存 ${name.trim()}")
                nav.popBackStack()
            } catch (ex: ApiException) {
                if (ex.code == "version_conflict") {
                    conflict = runCatching { repo.api.json.decodeFromString<ConflictBody>(ex.body).current }.getOrNull()
                    if (conflict == null) Toaster.error(ex.message ?: "資料已被更新")
                } else Toaster.error(errorText(ex))
            } catch (ex: Exception) {
                Toaster.error(errorText(ex))
            }
            saving = false
        }
    }

    val title = when {
        editing != null -> "編輯食材"
        shopItem != null -> "確認入庫"
        else -> "新增食材"
    }

    if (id != 0L && house != null && editing == null && !loaded) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("找不到這筆食材", "可能已被家人處理或刪除。", onBack = { nav.popBackStack() })
        }
        return
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(title, if (shopItem != null) "請補上這次購買的到期日，不會沿用舊批次。" else "辨識結果只會先填入表單，確認後才儲存。", onBack = { nav.popBackStack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter)) {
            if (editing == null) {
                SegmentedTabs(listOf("手動", "條碼", "拍照", "語音"), tab, { tab = it })
                VSpace(12.dp)
                AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "mode") { t ->
                    when (t) {
                        0 -> Column {
                            Text("常用模板", style = MaterialTheme.typography.titleMedium)
                            VSpace(8.dp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TEMPLATES.forEach { tp ->
                                    Row(
                                        Modifier.clip(CircleShape).background(if (name == tp.name) FC.Ink else FC.Surface)
                                            .clickable(onClickLabel = "套用${tp.name}模板") { applyTemplate(tp) }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                    ) { Text(tp.name, style = MaterialTheme.typography.labelLarge, color = if (name == tp.name) Color.White else FC.Ink) }
                                }
                            }
                        }
                        1 -> FlatCard(Modifier.fillMaxWidth(), color = FC.Lavender, border = false) {
                            Text("掃描商品條碼", style = MaterialTheme.typography.titleLarge)
                            Text("經伺服器查詢全聯小時達商品資料，查不到時改用手動輸入。條碼不含這批商品的到期日，請對照包裝。", style = MaterialTheme.typography.bodySmall)
                            VSpace(10.dp)
                            PillButton("開始掃描", ::startScan, Modifier.fillMaxWidth(), icon = Icons.Rounded.QrCodeScanner)
                            VSpace(10.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FreshField(barcode, { barcode = it.filter(Char::isDigit).take(14) }, "或輸入條碼數字", Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                Spacer(Modifier.width(8.dp))
                                PillButton("查詢", { lookup(barcode) }, icon = Icons.Rounded.Search, loading = barcodeBusy, kind = PillKind.Lime)
                            }
                            barcodeResult?.let {
                                VSpace(8.dp)
                                Note("找到：${it.name}${it.spec?.let { s -> "（$s）" } ?: ""}　來源：${if (it.source == "pxgo") "全聯小時達" else it.source ?: ""}\n已帶入名稱，請確認數量、位置與包裝上的到期日。", color = FC.Mint, icon = Icons.Rounded.CheckCircle)
                            }
                            if (barcodeMiss) { VSpace(8.dp); Note("查無這個條碼的商品資料，請直接在下方手動輸入。", color = FC.Butter) }
                        }
                        2 -> FlatCard(Modifier.fillMaxWidth(), color = FC.Sky, border = false) {
                            Text("拍照辨識", style = MaterialTheme.typography.titleLarge)
                            Text("照片會送到伺服器交給 AI 辨識食材名稱與包裝文字，用完即丟，不長期保存。結果只是候選，請確認後再儲存。", style = MaterialTheme.typography.bodySmall)
                            VSpace(10.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PillButton("拍照", { takePicture.launch(captureUri) }, Modifier.weight(1f), icon = Icons.Rounded.CameraAlt, enabled = !visionBusy)
                                PillButton("從相簿選", { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), icon = Icons.Rounded.Image, kind = PillKind.Ghost, enabled = !visionBusy)
                            }
                            if (visionBusy) {
                                VSpace(12.dp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(22.dp), color = FC.Ink, strokeWidth = 2.5.dp)
                                    Spacer(Modifier.width(10.dp)); Text("辨識中…", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            vision?.let { v ->
                                VSpace(12.dp)
                                if (v.uncertain || v.candidates.isEmpty()) Note("辨識不確定，請自行確認名稱、數量與期限。" + (v.note?.let { "\n$it" } ?: ""), color = FC.Butter, icon = Icons.Rounded.Warning)
                                v.candidates.forEach { c ->
                                    VSpace(8.dp)
                                    FlatCard(Modifier.fillMaxWidth(), onClick = {
                                        name = c.name.take(50); c.quantity?.let { qty = it }; c.unit?.let { unit = it }
                                        TEMPLATES.firstOrNull { c.name.contains(it.name) }?.let { loc = it.loc }
                                        Toaster.info("已帶入「${c.name}」，請確認後儲存")
                                    }, padding = 12.dp) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                                c.expiryText?.let { Text("包裝日期文字：$it", style = MaterialTheme.typography.bodySmall, color = FC.Muted) }
                                            }
                                            Pill(when (c.confidence) { "high" -> "把握高"; "medium" -> "把握中"; else -> "不確定" },
                                                when (c.confidence) { "high" -> FC.Mint; "medium" -> FC.Butter; else -> FC.Coral })
                                        }
                                        packageDate(c.expiryText)?.let { d ->
                                            VSpace(6.dp)
                                            PillButton("套用 $d 為到期日", { expiry = d.toString() }, kind = PillKind.Soft)
                                        }
                                    }
                                }
                            }
                        }
                        else -> FlatCard(Modifier.fillMaxWidth(), color = FC.Lime, border = false) {
                            Text("語音輸入", style = MaterialTheme.typography.titleLarge)
                            Text("例如：「牛奶 十一月二十五日到期」、「兩盒雞蛋 七天」。年份聽不出來時會請你選。", style = MaterialTheme.typography.bodySmall)
                            VSpace(10.dp)
                            PillButton("按一下開始說話", ::startVoice, Modifier.fillMaxWidth(), icon = Icons.Rounded.Mic)
                            VSpace(10.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FreshField(heard, { heard = it }, "沒有麥克風也可以打字", Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                PillButton("解析", { VoiceParser.parse(heard)?.let(::applyVoice) }, kind = PillKind.Primary)
                            }
                        }
                    }
                }
                VSpace(8.dp)
            }

            SectionTitle("食材資料")
            FreshField(name, { name = it }, "名稱", error = errors["name"])
            VSpace(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("數量", style = MaterialTheme.typography.labelLarge, color = FC.Muted)
                    Stepper(qty, { qty = it })
                }
                FreshField(unit, { unit = it.take(10) }, "單位", Modifier.width(110.dp), error = errors["unit"])
            }
            VSpace(14.dp)
            Text("存放位置", style = MaterialTheme.typography.labelLarge, color = FC.Muted)
            VSpace(6.dp)
            SegmentedTabs(Loc.entries.map { it.label }, loc.ordinal, { loc = Loc.entries[it]; checkTip(l = Loc.entries[it]) })

            SectionTitle("保存期限")
            val days = daysLeft(expiry)
            FlatCard(Modifier.fillMaxWidth(), onClick = { datePickerFor = "expiry" }, onClickLabel = "選擇到期日") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = FC.Ink, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(expiry?.replace('-', '/') ?: "期限待確認", style = MaterialTheme.typography.headlineMedium)
                        Text(if (expiry == null) "點這裡選日期，或用下方天數" else expiryText(days), style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
                    }
                    if (expiry != null) StatusPill(lightOf(days), days)
                }
            }
            VSpace(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                QUICK_DAYS.forEach { d ->
                    val on = days == d.toLong()
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) FC.Ink else FC.Surface)
                            .clickable(onClickLabel = "$d 天後到期") { expiry = today.plusDays(d.toLong()).toString() }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("$d", style = MaterialTheme.typography.titleLarge, color = if (on) FC.Lime else FC.Ink)
                        Text("天", style = MaterialTheme.typography.labelSmall, color = if (on) Color.White else FC.Muted)
                    }
                }
            }
            VSpace(6.dp)
            val sliderDays = (days ?: 0L).coerceIn(0, 365).toFloat()
            Slider(
                value = sliderDays, onValueChange = { expiry = today.plusDays(it.toLong()).toString() }, valueRange = 0f..365f,
                colors = SliderDefaults.colors(thumbColor = FC.Ink, activeTrackColor = FC.Forest, inactiveTrackColor = FC.SurfaceAlt),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("拖曳設定天數：${days?.let { if (it >= 0) "$it 天" else "已過期" } ?: "未設定"}", style = MaterialTheme.typography.bodySmall, color = FC.Muted, modifier = Modifier.weight(1f))
                if (expiry != null) PillButton("清除", { expiry = null }, icon = Icons.Rounded.Clear, kind = PillKind.Soft)
            }
            VSpace(6.dp)
            // 計劃書：期限可直接輸入日期或天數
            FreshField(
                daysText, { v ->
                    daysText = v.filter(Char::isDigit).take(4)
                    daysText.toLongOrNull()?.let { expiry = today.plusDays(it).toString() }
                },
                "或直接輸入天數（幾天後到期）",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            VSpace(6.dp)
            Note("快捷天數只是輸入工具，不代表適合所有食材的安全保存天數，請以包裝標示為準。")

            SectionTitle("其他")
            FlatCard(Modifier.fillMaxWidth(), onClick = { datePickerFor = "purchase" }, onClickLabel = "選擇購買日期", padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("購買日期", style = MaterialTheme.typography.labelLarge, color = FC.Muted, modifier = Modifier.weight(1f))
                    Text(purchase?.replace('-', '/') ?: "未填", style = MaterialTheme.typography.titleMedium)
                }
            }
            VSpace(10.dp)
            FreshField(note, { note = it.take(200) }, "備註（例如：已開封）", singleLine = false)

            // 藥食提醒（新增食材時）
            safety?.diners?.firstOrNull()?.let { d ->
                SectionTitle("用藥與飲食提醒")
                when {
                    d.warnings.isNotEmpty() -> d.warnings.forEach { w ->
                        WarningCard(w, null, if (speaker.available) ({ speaker.speak("${w.title}。${w.description}。建議：${w.advice}") }) else null)
                        VSpace(10.dp)
                    }
                    d.profileStatus == "MISSING" -> Note("你還沒建立個人用藥資料，無法檢查這項食材的藥食風險（資料不足，請洽詢醫師或藥師）。可到「我的 → 個人健康設定」建立。")
                    d.profileStatus == "HAS_UNRECOGNIZED" -> InsufficientCard(detail = "你的用藥清單中有無法辨識的藥品，無法完整檢查。")
                    else -> Note(safety?.notice?.ifBlank { null } ?: "本資料庫未發現相關規則，不代表完全沒有風險。")
                }
            }
            VSpace(24.dp)
        }
        Row(Modifier.fillMaxWidth().background(FC.Bg).navigationBarsPadding().padding(horizontal = Dims.gutter, vertical = 12.dp).animateContentSize()) {
            PillButton(if (shopItem != null) "確認入庫" else "確認儲存", ::save, Modifier.fillMaxWidth(), icon = Icons.Rounded.CheckCircle, loading = saving)
        }
    }

    // ───── 對話框 ─────
    tip?.let { t ->
        AlertDialog(
            onDismissRequest = { tip = null },
            containerColor = FC.Surface, shape = RoundedCornerShape(30.dp),
            icon = { Icon(Icons.Rounded.Warning, null, tint = FC.ButterInk, modifier = Modifier.size(36.dp)) },
            title = { Text("建議放${t.good.label}", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Column {
                    Text(t.reason, style = MaterialTheme.typography.bodyLarge)
                    VSpace(8.dp)
                    Text(STORAGE_DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = FC.Muted)
                    if (speaker.available) {
                        VSpace(10.dp)
                        PillButton("朗讀", { speaker.speak("保存提醒：" + t.reason) }, icon = Icons.Rounded.VolumeUp, kind = PillKind.Soft)
                    }
                }
            },
            confirmButton = { PillButton("改放${t.good.label}", { loc = t.good; tip = null }) },
            dismissButton = { PillButton("仍放${loc.label}", { tipAck = "$name|${loc.code}"; tip = null }, kind = PillKind.Soft) },
        )
    }

    datePickerFor?.let { which ->
        val initial = parseDate(if (which == "expiry") expiry else purchase) ?: today
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { datePickerFor = null },
            confirmButton = {
                PillButton("確定", {
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        if (which == "expiry") expiry = d else purchase = d
                    }
                    datePickerFor = null
                })
            },
            dismissButton = { PillButton("取消", { datePickerFor = null }, kind = PillKind.Soft) },
        ) { DatePicker(state) }
    }

    yearAsk?.let { r ->
        AlertDialog(
            onDismissRequest = { yearAsk = null },
            containerColor = FC.Surface, shape = RoundedCornerShape(30.dp),
            title = { Text("是哪一年？", style = MaterialTheme.typography.headlineMedium) },
            text = { Text("聽到「${r.month} 月 ${r.day} 日」，但沒有聽到年份，請選擇：", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.yearCandidates.forEach { y ->
                        PillButton("$y 年 ${r.month} 月 ${r.day} 日", {
                            runCatching { LocalDate.of(y, r.month!!, r.day!!) }
                                .onSuccess { expiry = it.toString() }.onFailure { Toaster.error("這一年沒有這個日期") }
                            yearAsk = null
                        }, Modifier.fillMaxWidth())
                    }
                    PillButton("都不是，我自己選", { yearAsk = null; datePickerFor = "expiry" }, Modifier.fillMaxWidth(), kind = PillKind.Soft)
                }
            },
        )
    }

    conflict?.let { cur ->
        AlertDialog(
            onDismissRequest = { conflict = null },
            containerColor = FC.Surface, shape = RoundedCornerShape(30.dp),
            title = { Text("資料已被更新", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Text(
                    "${cur.updatedBy?.displayName ?: "其他家人"} 剛修改了這筆食材：\n${cur.name} ${fmtQty(cur.quantity)} ${cur.unit}・${Loc.of(cur.location).label}・到期 ${cur.expiryDate ?: "未填"}\n\n為了不覆蓋彼此的修改，請載入最新資料後重新確認。",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = { PillButton("載入最新資料", { fill(cur); conflict = null; scope.launch { repo.sync() } }) },
            dismissButton = { PillButton("取消", { conflict = null }, kind = PillKind.Soft) },
        )
    }

    if (photoIntro) {
        AlertDialog(
            onDismissRequest = { photoIntro = false },
            containerColor = FC.Surface, shape = RoundedCornerShape(30.dp),
            icon = { Icon(Icons.Rounded.CameraAlt, null, tint = FC.Ink, modifier = Modifier.size(36.dp)) },
            title = { Text("拍照前說明", style = MaterialTheme.typography.headlineMedium) },
            text = { Text("照片只用來辨識食材名稱與包裝上的文字，會傳到你們家的伺服器再交給 AI 服務，辨識完就刪除，不會長期保存。辨識結果仍需你確認。", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { PillButton("我知道了，開始拍照", { photoIntro = false; takePicture.launch(captureUri) }) },
            dismissButton = { PillButton("先不要", { photoIntro = false }, kind = PillKind.Soft) },
        )
    }
}

/** 從包裝日期文字抓出 yyyy.MM.dd / yyyy/MM/dd / yyyy-MM-dd */
private fun packageDate(text: String?): LocalDate? {
    val m = Regex("(20\\d{2})[./\\-年](\\d{1,2})[./\\-月](\\d{1,2})").find(text ?: return null) ?: return null
    return runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
}

/** 縮到長邊 1280px 的 JPEG，再轉 base64。 */
private suspend fun jpegBase64(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("無法讀取照片")
    val scale = 1280f / maxOf(bmp.width, bmp.height)
    val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    Base64.encodeToString(bytes, Base64.NO_WRAP)
}
