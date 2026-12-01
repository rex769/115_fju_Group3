package com.example.smartfridge.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Ease
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.smartfridge.data.ApiException
import com.example.smartfridge.data.NeedOnlineException
import com.example.smartfridge.data.SafetyWarning
import com.example.smartfridge.domain.Light
import com.example.smartfridge.domain.expiryText
import com.example.smartfridge.domain.lightLabel
import com.example.smartfridge.ui.theme.Dims
import com.example.smartfridge.ui.theme.FC
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.lifecycle.compose.dropUnlessResumed

/** 狀態列底色條：捲動內容不會壓到時間與電量；深色底時圖示自動改白色。 */
@Composable
fun StatusBarStrip(color: Color) {
    // 換頁時顏色漸變（只在繪製時讀，不會讓呼叫端每格重組）；圖示深淺跟著目前顏色的亮度切換，不會有深底深字的那一下
    val c = animateColorAsState(color, tween(Motion.PUSH), label = "strip")
    val lightIcons by remember { derivedStateOf { c.value.luminance() < 0.5f } }
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.DisposableEffect(lightIcons) {
            val window = (view.context as android.app.Activity).window
            val ctl = androidx.core.view.WindowCompat.getInsetsController(window, view)
            ctl.isAppearanceLightStatusBars = !lightIcons
            onDispose { }
        }
    }
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).drawBehind { drawRect(c.value) })
}

// ───────────── 通知橫幅（Jitter「Simple Notification」那種由上滑入） ─────────────

object Toaster {
    enum class Kind { OK, INFO, ERROR }
    data class Msg(val text: String, val kind: Kind, val id: Long = System.nanoTime())

    val current = MutableStateFlow<Msg?>(null)
    fun ok(t: String) { current.value = Msg(t, Kind.OK) }
    fun info(t: String) { current.value = Msg(t, Kind.INFO) }
    fun error(t: String) { current.value = Msg(t, Kind.ERROR) }
}

fun errorText(e: Throwable): String = when (e) {
    is ApiException -> e.message ?: "伺服器錯誤"
    is NeedOnlineException -> "目前離線，這個動作需要連線才能執行"
    is IOException -> "無法連線到伺服器，請檢查網路或伺服器位址"
    else -> e.message ?: "發生錯誤"
}

/** 執行並把錯誤顯示成橫幅；成功回傳結果，失敗回傳 null。 */
suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Toaster.error(errorText(e)); null
}

/** 同 attempt，但保留「成功但值為 null」與「失敗」的差別。 */
suspend fun <T> safely(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Toaster.error(errorText(e)); Result.failure(e)
}

@Composable
fun ToastHost() {
    val msg by Toaster.current.collectAsState()
    var last by remember { mutableStateOf<Toaster.Msg?>(null) }
    if (msg != null) last = msg
    LaunchedEffect(msg?.id) {
        val id = msg?.id ?: return@LaunchedEffect
        delay(3400)
        if (Toaster.current.value?.id == id) Toaster.current.value = null
    }
    // Jitter「Simple Notification [iOS]」：橫幅從上緣原地長出來（0.92→1，easeOutBack），圓點晚 80ms 彈出、文字晚 140ms 浮上；
    // 離開時往上緣縮小淡出。原本從兩倍高度外掉下來、還會彈過頭掃過狀態列。
    AnimatedVisibility(
        visible = msg != null,
        enter = scaleIn(tween(320, easing = EaseOutBack), 0.92f, TransformOrigin(0.5f, 0f)) +
            slideInVertically(tween(320, easing = EaseOutCubic)) { -it / 8 } + fadeIn(tween(120)),
        exit = scaleOut(tween(180, easing = EaseInCubic), 0.9f, TransformOrigin(0.5f, 0f)) + fadeOut(tween(180, easing = EaseInCubic)),
    ) {
        val m = last ?: return@AnimatedVisibility
        val (dot, icon) = when (m.kind) {
            Toaster.Kind.OK -> FC.Lime to Icons.Rounded.CheckCircle
            Toaster.Kind.INFO -> FC.Sky to Icons.Rounded.Info
            Toaster.Kind.ERROR -> FC.Coral to Icons.Rounded.ErrorOutline
        }
        val pop by transition.animateFloat({ if (targetState == EnterExitState.Visible) tween(240, 80, EaseOutBack) else snap() }, label = "dot") {
            if (it == EnterExitState.Visible) 1f else 0.5f
        }
        val rise by transition.animateFloat({ if (targetState == EnterExitState.Visible) tween(220, 140, Ease) else snap() }, label = "text") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(FC.Ink)
                .clickable { Toaster.current.value = null }
                // 讀屏：出現時主動唸一次訊息（原本完全不會唸）
                .clearAndSetSemantics {
                    contentDescription = m.text
                    liveRegion = LiveRegionMode.Polite
                    onClick("關閉通知") { Toaster.current.value = null; true }
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).graphicsLayer { scaleX = pop; scaleY = pop }.clip(CircleShape).background(dot),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = FC.Ink, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                m.text, color = Color.White, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = rise; translationY = (1f - rise) * 8.dp.toPx() },
            )
        }
    }
}

// ───────────── 按鈕與卡片 ─────────────

enum class PillKind { Primary, Lime, Ghost, Danger, Soft }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    kind: PillKind = PillKind.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    glow: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "press")
    val (bg, fg) = when (kind) {
        PillKind.Primary -> FC.Ink to Color.White
        PillKind.Lime -> FC.Lime to FC.Ink
        PillKind.Ghost -> Color.Transparent to FC.Ink
        PillKind.Danger -> FC.CoralInk to Color.White
        PillKind.Soft -> FC.SurfaceAlt to FC.Ink
    }
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.45f }
            .heightIn(min = Dims.buttonHeight)
            .then(if (glow) Modifier.drawBehind {
                (1..8).map { (it * 2).dp to 0.055f }.forEach { (d, a) ->
                    val px = d.toPx()
                    drawRoundRect(bg.copy(alpha = a), topLeft = Offset(-px, -px), size = Size(size.width + 2 * px, size.height + 2 * px),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2 + px))
                }
            } else Modifier)
            .clip(CircleShape)
            .background(bg)
            .then(if (kind == PillKind.Ghost) Modifier.border(1.5.dp, FC.Ink, CircleShape) else Modifier)
            .clickable(interaction, ripple(), enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), color = fg, strokeWidth = 2.5.dp)
        } else {
            if (icon != null) {
                Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun RoundIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color = FC.Surface,
    tint: Color = FC.Ink,
) {
    Box(
        modifier.size(Dims.touch).clip(CircleShape).background(bg)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(24.dp)) }
}

@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    color: Color = FC.Surface,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    border: Boolean = false,
    padding: Dp = 18.dp,
    elevation: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "card")
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(elevation, shape, ambientColor = FC.Ink.copy(alpha = 0.10f), spotColor = FC.Ink.copy(alpha = 0.14f))
            .clip(shape)
            .background(color)
            .then(if (border) Modifier.border(BorderStroke(1.dp, FC.Line), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(interaction, ripple(), onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** 這一頁的進場是否已經播過。NavHost 每頁各存一份在返回堆疊裡；不在 NavHost 裡的畫面每次都播。 */
val LocalCascadeDone = compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/**
 * 進場：依序淡入、上浮 20dp、從 96% 放大到 100%（Jitter 清單樣板：間隔 40ms、最多排 7 個）。
 * 只在這一頁第一次出現時播：之後才捲進來的項目、切回分頁或從下一層返回都直接顯示，不會整頁一直重播。
 * 延遲寫在 tween 裡而不是 delay()，系統「移除動畫」時會跟著歸零。
 */
@Composable
fun Modifier.enter(index: Int): Modifier {
    val done = LocalCascadeDone.current
    val a = remember { Animatable(if (done.value) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) a.animateTo(1f, tween(360, delayMillis = index.coerceAtMost(7) * 40, easing = LinearEasing))
    }
    return graphicsLayer {
        val p = a.value
        val e = Motion.Arrive.transform(p)
        alpha = (p / 0.6f).coerceAtMost(1f)
        translationY = (1f - e) * 20.dp.toPx()
        scaleX = 0.96f + 0.04f * e; scaleY = scaleX
        transformOrigin = TransformOrigin(0.5f, 0f)
    }
}

// ───────────── 波浪標題區與毛玻璃 ─────────────

/** 深綠漸層＋上方柔和波浪，底部大圓角。內容自行處理狀態列間距。 */
@Composable
fun WaveHeader(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(FC.HeaderTop, FC.HeaderBottom)))
                val w = size.width
                val h = size.height
                drawPath(Path().apply {
                    moveTo(0f, h * 0.20f)
                    cubicTo(w * 0.28f, h * 0.02f, w * 0.52f, h * 0.30f, w, h * 0.06f)
                    lineTo(w, 0f); lineTo(0f, 0f); close()
                }, Color.White.copy(alpha = 0.06f))
                drawPath(Path().apply {
                    moveTo(w * 0.30f, 0f)
                    cubicTo(w * 0.50f, h * 0.16f, w * 0.72f, h * 0.02f, w, h * 0.24f)
                    lineTo(w, 0f); close()
                }, Color.White.copy(alpha = 0.06f))
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), center = Offset(w * 0.15f, h * 0.9f), radius = w * 0.55f),
                    radius = w * 0.55f, center = Offset(w * 0.15f, h * 0.9f),
                )
            }
            .statusBarsPadding()
            .padding(horizontal = Dims.gutter)
            .padding(top = 14.dp, bottom = 22.dp),
        content = content,
    )
}

/** 在有左右內距的容器裡撐滿整個寬度（標題區用）。 */
fun Modifier.bleed(h: Dp) = layout { m, c ->
    val e = h.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * e, maxWidth = c.maxWidth + 2 * e))
    layout(c.maxWidth, p.height) { p.place(-e, 0) }
}

fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = CircleShape) =
    this.clip(shape).background(FC.Glass).border(1.dp, FC.GlassLine, shape)

private val Lead = spring<Dp>(dampingRatio = 0.85f, stiffness = 700f)
private val Trail = spring<Dp>(dampingRatio = 0.85f, stiffness = 300f)

/**
 * Jitter「Liquid Glass Toggle」的指示塊：朝目標那一側的邊先到、另一邊慢一點跟上，
 * 所以移動中會被拉長、到了再收回，不會彈過頭（原本的彈簧會衝出 5～8%）。
 */
@Composable
private fun Modifier.liquidIndicator(selected: Int, w: Dp): Modifier {
    val t = updateTransition(selected, label = "indicator")
    val l = t.animateDp({ if (targetState > initialState) Trail else Lead }, label = "l") { w * it }
    val r = t.animateDp({ if (targetState > initialState) Lead else Trail }, label = "r") { w * (it + 1) }
    // 只在排版階段讀動畫值：每格只重新排版指示塊，整排分頁不用重組
    return layout { m, c ->
        val width = (r.value - l.value).roundToPx().coerceIn(0, if (c.hasBoundedWidth) c.maxWidth else Int.MAX_VALUE)
        val p = m.measure(c.copy(minWidth = width, maxWidth = width))
        layout(p.width, p.height) { p.place(l.value.roundToPx(), 0) }
    }
}

/** 深色標題區上的毛玻璃分段切換（例如「篩選｜排序」） */
@Composable
fun GlassToggle(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.glass().padding(4.dp)) {
        val w = maxWidth / options.size
        Box(Modifier.liquidIndicator(selected, w).height(Dims.touch).clip(CircleShape).background(FC.Frost))
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val c by animateColorAsState(if (i == selected) FC.Ink else Color.White.copy(alpha = 0.8f), tween(160), label = "glassc")
                Box(
                    Modifier.weight(1f).height(Dims.touch).clip(CircleShape).selectable(i == selected, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            }
        }
    }
}

/** 插畫風購物袋按鈕：袋口冒出蔬菜，中間是加號（展開時轉成 ×）。 */
@Composable
fun BagFab(expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val senior = com.example.smartfridge.ui.theme.LocalSenior.current
    val box = if (senior) 96.dp else 84.dp
    // 加號轉 45° 就是 ×（原本轉 135° 還會彈到約 157°）
    val rot by animateFloatAsState(if (expanded) 45f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "bag")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.4f, stiffness = 600f), label = "bagp")
    val bagGreen = Color(0xFF6CC24A)
    Box(
        modifier.size(box).graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interaction, null, role = Role.Button, onClickLabel = if (expanded) "關閉新增選單" else "新增食材", onClick = onClick)
            .semantics { stateDescription = if (expanded) "已展開" else "已收合" },
    ) {
        Text("🥕", fontSize = (box.value * 0.34f).sp, modifier = Modifier.align(Alignment.TopStart).offset(x = box * 0.08f, y = box * 0.02f).rotate(-24f))
        Text("🥬", fontSize = (box.value * 0.36f).sp, modifier = Modifier.align(Alignment.TopEnd).offset(x = -box * 0.04f, y = -box * 0.02f).rotate(18f))
        Canvas(Modifier.matchParentSize()) {
            val sw = 5.dp.toPx()
            drawArc(Color(0xFF4E9E33), 180f, 180f, false, Offset(size.width * 0.30f, size.height * 0.20f), Size(size.width * 0.40f, size.height * 0.34f), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).width(box * 0.86f).height(box * 0.66f)
                .shadow(14.dp, RoundedCornerShape(20.dp), ambientColor = bagGreen, spotColor = bagGreen)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFA6E36B), bagGreen, Color(0xFFF2A65A)))),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(box * 0.40f).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, null, tint = Color(0xFF4E9E33), modifier = Modifier.size(box * 0.30f).rotate(rot))
            }
        }
    }
}

// ───────────── 燈號 ─────────────

fun lightColors(l: Light): Pair<Color, Color> = when (l) {
    Light.EXPIRED -> FC.PillExpired to Color.White
    Light.RED -> FC.PillRed to FC.InkRed
    Light.YELLOW -> FC.PillYellow to FC.InkYellow
    Light.GREEN -> FC.PillGreen to FC.InkGreen
    Light.UNKNOWN -> FC.Stone to FC.StoneInk
}

/** 食材卡片整張的底色 */
fun cardTint(l: Light): Color = when (l) {
    Light.EXPIRED -> FC.CardExpired
    Light.RED -> FC.CardRed
    Light.YELLOW -> FC.CardYellow
    Light.GREEN -> FC.CardGreen
    Light.UNKNOWN -> FC.CardUnknown
}

fun lightIcon(l: Light): ImageVector = when (l) {
    Light.EXPIRED -> Icons.Rounded.Block
    Light.RED -> Icons.Rounded.Warning
    Light.YELLOW -> Icons.Rounded.Schedule
    Light.GREEN -> Icons.Rounded.CheckCircle
    Light.UNKNOWN -> Icons.Rounded.HelpOutline
}

/** 文字＋圖示＋顏色同時呈現，不只靠顏色辨識。 */
@Composable
fun StatusPill(light: Light, days: Long?, modifier: Modifier = Modifier) {
    val (bg, fg) = lightColors(light)
    // 畫面只顯示「剩 N 天」；燈號由顏色＋圖示表達，讀屏仍會唸出燈號
    val text = expiryText(days)
    val spoken = when (light) {
        Light.EXPIRED, Light.UNKNOWN -> text
        else -> "${lightLabel(light)}，$text"
    }
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(lightIcon(light), null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

private val FOOD_EMOJI = listOf(
    listOf("鮮乳", "牛奶", "鮮奶", "奶") to "🥛", listOf("優格", "優酪") to "🥣", listOf("豆花") to "🍮",
    listOf("雞蛋", "蛋") to "🥚", listOf("吐司", "麵包") to "🍞", listOf("起司", "乳酪") to "🧀",
    listOf("雞") to "🍗", listOf("豬", "牛肉", "肉") to "🥩", listOf("魚") to "🐟", listOf("蝦") to "🦐",
    listOf("菠菜", "青菜", "高麗菜", "地瓜葉", "空心菜", "小白菜", "青江菜", "芥藍", "莧菜", "花椰", "青花") to "🥬",
    listOf("蘋果") to "🍎", listOf("香蕉") to "🍌", listOf("番茄") to "🍅", listOf("地瓜") to "🍠",
    listOf("南瓜") to "🎃", listOf("馬鈴薯") to "🥔", listOf("洋蔥") to "🧅", listOf("大蒜", "蒜") to "🧄",
    listOf("紅蘿蔔", "胡蘿蔔") to "🥕", listOf("葡萄柚", "柚", "橘", "柳丁") to "🍊", listOf("檸檬") to "🍋",
    listOf("葡萄") to "🍇", listOf("草莓") to "🍓", listOf("西瓜") to "🍉", listOf("楊桃") to "🌟",
    listOf("蜂蜜") to "🍯", listOf("冰淇淋") to "🍨", listOf("水餃", "餃") to "🥟", listOf("飯") to "🍚",
    listOf("麵") to "🍜", listOf("果汁") to "🧃", listOf("咖啡") to "☕", listOf("紅麴") to "🫙",
)

fun foodEmoji(name: String): String? = FOOD_EMOJI.firstOrNull { (keys, _) -> keys.any { name.contains(it) } }?.second

/** 豆腐沒有 emoji，畫一塊小豆腐（正面、頂面、側面三色）。 */
@Composable
private fun TofuIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val front = Path().apply { moveTo(w * 0.16f, h * 0.42f); lineTo(w * 0.66f, h * 0.42f); lineTo(w * 0.66f, h * 0.82f); lineTo(w * 0.16f, h * 0.82f); close() }
        val top = Path().apply { moveTo(w * 0.16f, h * 0.42f); lineTo(w * 0.34f, h * 0.24f); lineTo(w * 0.84f, h * 0.24f); lineTo(w * 0.66f, h * 0.42f); close() }
        val side = Path().apply { moveTo(w * 0.66f, h * 0.42f); lineTo(w * 0.84f, h * 0.24f); lineTo(w * 0.84f, h * 0.64f); lineTo(w * 0.66f, h * 0.82f); close() }
        drawPath(side, Color(0xFFE4DCC8)); drawPath(front, Color(0xFFF7F2E6)); drawPath(top, Color(0xFFFFFDF7))
        val line = Color(0xFFCFC5AE)
        listOf(front, top, side).forEach { drawPath(it, line, style = Stroke(1.2.dp.toPx())) }
        listOf(0.3f to 0.55f, 0.48f to 0.68f, 0.36f to 0.74f, 0.55f to 0.52f).forEach { (x, y) -> drawCircle(Color(0xFFE2D8BF), 1.6.dp.toPx(), Offset(w * x, h * y)) }
    }
}

/** 圓形食材插圖：有對應 emoji 就畫 emoji，否則用名稱第一個字。 */
@Composable
fun FoodAvatar(name: String, light: Light, size: Dp = 64.dp) {
    val emoji = foodEmoji(name)
    val (_, fg) = lightColors(light)
    Box(
        Modifier.size(size).shadow(6.dp, CircleShape, ambientColor = FC.Ink.copy(alpha = 0.12f), spotColor = FC.Ink.copy(alpha = 0.18f))
            .clip(CircleShape).background(Color.White.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        if (name.contains("豆腐")) TofuIcon(size * 0.8f)
        else if (emoji != null) Text(emoji, fontSize = (size.value * 0.52f).sp)
        else Text(name.take(1), color = if (light == Light.EXPIRED) FC.Ink else fg, style = MaterialTheme.typography.headlineMedium)
    }
}

// ───────────── 數字與進度環 ─────────────

@Composable
fun AnimatedCount(value: Int, style: TextStyle, color: Color = FC.Ink, modifier: Modifier = Modifier) =
    RollingNumber(value, style, modifier, color)

/**
 * Jitter「Counter」的遮罩翻牌：換值時新舊數字一起滑過一行高的窗口，變多從下面升上來、變少從上面掉下來，
 * 不用細看就知道是多了還是少了（原本的計數要 0.7 秒才跳到、而且只有增加會動）。讀屏只唸最後的值。
 */
@Composable
fun <T : Comparable<T>> RollingNumber(
    value: T,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = FC.Ink,
    live: Boolean = false,
    format: (T) -> String = { it.toString() },
) {
    // 畫面剛出現時的填值（例如編輯頁帶入原本的數量）直接顯示，不要從預設值翻上去
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos {}; withFrameNanos {}; ready = true }
    AnimatedContent(
        value,
        modifier.clearAndSetSemantics {
            text = AnnotatedString(format(value))
            if (live) liveRegion = LiveRegionMode.Polite
        },
        transitionSpec = {
            if (!ready) return@AnimatedContent EnterTransition.None togetherWith ExitTransition.None
            val d = if (targetState > initialState) 1 else -1
            (slideInVertically(tween(320, easing = Motion.Smooth)) { it * d } + fadeIn(tween(200, 60))) togetherWith
                (slideOutVertically(tween(320, easing = Motion.Smooth)) { -it * d } + fadeOut(tween(180))) using
                SizeTransform(clip = true) { _, _ -> tween(320, easing = Motion.Smooth) }
        },
        contentAlignment = Alignment.Center,
        label = "roll",
    ) { v -> Text(format(v), style = style, color = color, textAlign = TextAlign.Center) } // 位數太多時照舊換行，不裁掉最後一位
}

@Composable
fun ProgressRing(
    fraction: Float,
    size: Dp,
    stroke: Dp,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val anim = remember { Animatable(0f) }
    // Jitter「Counter: Progress Ring」：Smooth 曲線、距離越遠越久（整圈 0.9 秒，小變動約 0.46 秒）
    LaunchedEffect(fraction) {
        val to = fraction.coerceIn(0f, 1f)
        anim.animateTo(to, tween((450 + 450 * kotlin.math.abs(to - anim.value)).toInt(), easing = Motion.Smooth))
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset(sw / 2, sw / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(color, -90f, 360f * anim.value, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

// ───────────── 分段切換（指示塊會彈簧滑動） ─────────────

@Composable
fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, dark: Boolean = false) {
    val track = if (dark) Color.White.copy(alpha = 0.12f) else FC.SurfaceAlt
    BoxWithConstraints(modifier.fillMaxWidth().clip(CircleShape).background(track).padding(4.dp)) {
        val w = maxWidth / options.size
        Box(Modifier.liquidIndicator(selected, w).height(Dims.touch).clip(CircleShape).background(if (dark) FC.Lime else FC.Ink))
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val c by animateColorAsState(
                    when {
                        i == selected && dark -> FC.Ink
                        i == selected -> Color.White
                        dark -> Color.White
                        else -> FC.Ink
                    }, tween(160), label = "segc",
                )
                Box(
                    Modifier.weight(1f).height(Dims.touch).clip(CircleShape)
                        .selectable(i == selected, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            }
        }
    }
}

// ───────────── 標題、空狀態、說明 ─────────────

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Dims.gutter).padding(top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 頁面一開始退場（不再是 RESUMED）就不理會第二下，連按兩下「返回」只退一層
            if (onBack != null) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", dropUnlessResumed(block = onBack))
            Spacer(Modifier.weight(1f))
            actions()
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.headlineLarge, color = FC.Ink)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = FC.Muted)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = FC.Ink, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(30.dp)).background(FC.Lime), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = FC.Ink, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = FC.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = FC.SurfaceAlt, icon: ImageVector = Icons.Rounded.Info) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color).padding(14.dp)) {
        Icon(icon, null, tint = FC.Ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = FC.Ink)
    }
}

// ───────────── 表單元件 ─────────────

@Composable
fun FreshField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    error: String? = null,
    placeholder: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    visualPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        trailingIcon = trailing,
        textStyle = MaterialTheme.typography.bodyLarge,
        visualTransformation = if (visualPassword) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FC.Ink, unfocusedBorderColor = FC.Line,
            focusedContainerColor = FC.Surface, unfocusedContainerColor = FC.Surface,
            focusedLabelColor = FC.Ink, cursorColor = FC.Ink,
        ),
    )
}

@Composable
fun Stepper(value: Double, onChange: (Double) -> Unit, max: Double = 99999.0, modifier: Modifier = Modifier, unit: String = "") {
    // 只有按 + / − 造成的變化才請讀屏唸出（帶入原值、加入後歸零這種外部變化保持安靜）
    var pressed by remember { mutableStateOf<Double?>(null) }
    fun step(next: Double) { pressed = next; onChange(next) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Rounded.Remove, "減少", { if (value > 1) step(value - 1) else if (value > 0.5) step(0.5) }, bg = FC.SurfaceAlt)
        // 按 + / − 時數字往上或往下翻
        RollingNumber(
            value, MaterialTheme.typography.headlineMedium, Modifier.widthIn(min = 72.dp).padding(horizontal = 8.dp), live = value == pressed,
            format = { com.example.smartfridge.domain.fmtQty(it) + if (unit.isNotEmpty()) " $unit" else "" },
        )
        RoundIcon(Icons.Rounded.Add, "增加", { step(minOf(max, if (value < 1) 1.0 else value + 1)) }, bg = FC.SurfaceAlt)
    }
}

/** 自製開關：軌道變色、圓鈕彈簧滑動；整列可點，讀屏會讀成開關。 */
@Composable
fun FreshSwitch(checked: Boolean, onChange: (Boolean) -> Unit, title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (checked) 28.dp else 0.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "thumb")
    val track by animateColorAsState(if (checked) FC.Ink else FC.Line, label = "track")
    Row(
        modifier.fillMaxWidth().heightIn(min = Dims.touch)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FC.Muted)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(64.dp).height(36.dp).clip(CircleShape).background(track).padding(4.dp)) {
            Box(
                Modifier.offset(x = x).size(28.dp).clip(CircleShape).background(if (checked) FC.Lime else Color.White),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Icon(Icons.Rounded.CheckCircle, null, tint = FC.Ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ───────────── 對話框 ─────────────

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    requireAck: String? = null, // 例如「我了解刪除後無法復原」，勾選後才能按
) {
    var ack by remember { mutableStateOf(requireAck == null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FC.Surface,
        shape = RoundedCornerShape(30.dp),
        title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                if (requireAck != null) {
                    Row(
                        Modifier.padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(FC.Coral)
                            .toggleable(ack, role = Role.Checkbox) { ack = it }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = ack, onCheckedChange = null)
                        Text(requireAck, style = MaterialTheme.typography.labelLarge, color = FC.CoralInk)
                    }
                }
            }
        },
        confirmButton = {
            PillButton(confirmText, onConfirm, kind = if (danger) PillKind.Danger else PillKind.Primary, enabled = ack)
        },
        dismissButton = { PillButton("取消", onDismiss, kind = PillKind.Soft) },
    )
}

// ───────────── 藥食安全大字卡 ─────────────

fun levelInfo(level: String): Triple<String, Color, Color> = when (level) {
    "INTERACTION" -> Triple("經確認的交互作用", FC.Coral, FC.CoralInk)
    "CONSULT" -> Triple("潛在風險・請諮詢藥師", FC.Butter, FC.ButterInk)
    else -> Triple("疾病相關飲食限制", FC.Lavender, FC.LavenderInk)
}

@Composable
fun WarningCard(w: SafetyWarning, who: String?, onSpeak: (() -> Unit)?, modifier: Modifier = Modifier) {
    val (label, bg, ink) = levelInfo(w.level)
    var acked by remember(w.ruleId, who) { mutableStateOf(false) }
    FlatCard(modifier.fillMaxWidth(), color = bg, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).background(ink).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            if (who != null) {
                Spacer(Modifier.width(8.dp))
                Text("用餐者：$who", style = MaterialTheme.typography.labelMedium, color = ink)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(w.title, style = MaterialTheme.typography.headlineMedium, color = FC.Ink)
        Text("相關食材：${w.food}　觸發條件：${w.trigger}", style = MaterialTheme.typography.labelMedium, color = ink)
        Spacer(Modifier.height(8.dp))
        Text("可能影響", style = MaterialTheme.typography.labelLarge)
        Text(w.description, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        Text("建議處理", style = MaterialTheme.typography.labelLarge)
        Text(w.advice, style = MaterialTheme.typography.bodyLarge)
        if (w.appliesTo.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("適用對象", style = MaterialTheme.typography.labelLarge)
            Text(w.appliesTo, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "來源：${w.source}" + (if (w.sourceUrl.isNotBlank()) "\n${w.sourceUrl}" else "") +
                "\n更新日期 ${w.updatedAt}・規則版本 ${w.version}（示範規則，不能取代醫師或藥師判斷）",
            style = MaterialTheme.typography.bodySmall, color = FC.Ink,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onSpeak != null) PillButton("朗讀", onSpeak, icon = Icons.Rounded.VolumeUp, kind = PillKind.Primary)
            PillButton(if (acked) "已知道" else "知道了", { acked = true }, kind = if (acked) PillKind.Soft else PillKind.Ghost, icon = if (acked) Icons.Rounded.CheckCircle else null)
        }
    }
}

@Composable
fun InsufficientCard(text: String = "資料不足，請洽詢醫師或藥師", detail: String? = null) {
    FlatCard(Modifier.fillMaxWidth(), color = FC.Butter, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.HelpOutline, null, tint = FC.ButterInk, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.titleLarge, color = FC.Ink)
        }
        if (detail != null) {
            Spacer(Modifier.height(6.dp))
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = FC.Ink)
        }
    }
}

// ───────────── 同步狀態列 ─────────────

fun fmtTime(millis: Long?): String = millis?.let {
    DateTimeFormatter.ofPattern("M/d HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
} ?: "尚未同步"

fun fmtIso(iso: String?): String = iso?.let {
    runCatching { fmtTime(Instant.parse(it).toEpochMilli()) }.getOrDefault(it)
} ?: ""

@Composable
fun SyncBar(online: Boolean, syncing: Boolean, lastSync: Long?, pending: Int, problems: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val show = !online || pending > 0 || problems > 0 || syncing
    AnimatedVisibility(show, enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically(), modifier = modifier) {
        val bg = when {
            problems > 0 -> FC.Coral
            !online -> FC.Butter
            else -> FC.Sky
        }
        val text = buildString {
            when {
                syncing && online -> append("同步中…")
                !online -> append("離線中・顯示的是 ${fmtTime(lastSync)} 的快取，不是即時庫存")
                else -> append("最後同步 ${fmtTime(lastSync)}")
            }
            if (pending > 0) append("・$pending 筆待同步")
            if (problems > 0) append("・$problems 筆需要重新確認")
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (online) Icons.Rounded.Sync else Icons.Rounded.CloudOff, null, tint = FC.Ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = FC.Ink)
        }
    }
}

// ───────────── 底部導覽（浮動膠囊＋萊姆綠指示塊） ─────────────

data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
private fun barItemHeight() = if (com.example.smartfridge.ui.theme.LocalSenior.current) 72.dp else 60.dp

/** 浮動導覽列佔的高度（含系統導覽列）：分頁內容留出這段，導覽列滑走時頁面不會跟著跳。 */
@Composable
fun barSpace(): Dp = barItemHeight() + 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun BottomBar(tabs: List<Tab>, current: String?, onSelect: (Tab) -> Unit) {
    val idx = tabs.indexOfFirst { it.route == current }.coerceAtLeast(0)
    // 高度 = 外距 10×2 + 內距 6×2 + 項目高，要和 barSpace() 一致
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(FC.Ink).padding(6.dp)) {
            val w = maxWidth / tabs.size
            val h = barItemHeight()
            Box(Modifier.liquidIndicator(idx, w).height(h).clip(RoundedCornerShape(24.dp)).background(FC.Lime))
            Row(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { i, t ->
                    val sel = i == idx
                    val c by animateColorAsState(if (sel) FC.Ink else Color.White, tween(160), label = "tabc")
                    Column(
                        Modifier.weight(1f).height(h).clip(RoundedCornerShape(24.dp))
                            .selectable(sel, role = Role.Tab) { onSelect(t) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.icon, null, tint = c, modifier = Modifier.size(24.dp))
                        Text(t.label, color = c, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

// ───────────── 浮動操作選單（Jitter「Floating Action Menu」） ─────────────

data class FabItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * 依 Jitter「Floating Action Menu」的時間軸：最靠近購物袋的選項從袋子裡升出來，其餘依序晚 40ms、
 * 從下面那顆後面滑出（位移 SoftOvershoot、縮放 0.5→1 用 Smooth、80ms 內淡入），四顆在 360ms 同時到位；
 * 收合時一起在 200ms 內縮回袋子。
 */
@Composable
fun FabMenu(expanded: Boolean, onToggle: (Boolean) -> Unit, items: List<FabItem>, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val fab = if (com.example.smartfridge.ui.theme.LocalSenior.current) 96.dp else 84.dp
    val pitch = Dims.buttonHeight + 10.dp
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { i, item ->
            val k = items.lastIndex - i // 0 = 最靠近購物袋
            val slot = fab * 0.67f + 10.dp + Dims.buttonHeight / 2 + pitch * k // 到袋口白色圓盤的距離
            val travel = with(density) { minOf(slot, pitch * 2).roundToPx() }
            val home = with(density) { slot.roundToPx() }
            val d = 40 * k
            val origin = TransformOrigin(1f, 0.5f)
            AnimatedVisibility(
                visible = expanded,
                enter = slideInVertically(tween(360 - d, d, Motion.SoftOvershoot)) { travel } +
                    scaleIn(tween(360 - d, d, Motion.Smooth), 0.5f, origin) + fadeIn(tween(80, d)),
                exit = slideOutVertically(tween(200, easing = Motion.Slowdown)) { home } +
                    scaleOut(tween(200, easing = Motion.Slowdown), 0.5f, origin) + fadeOut(tween(70)),
            ) {
                PillButton(item.label, { onToggle(false); item.onClick() }, icon = item.icon, kind = PillKind.Primary)
            }
        }
        BagFab(expanded, { onToggle(!expanded) })
    }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Pill(text: String, bg: Color, fg: Color = FC.Ink, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun FillBox(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().fillMaxHeight()) { content() }
