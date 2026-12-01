package com.example.smartfridge.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.smartfridge.repo
import com.example.smartfridge.ui.screens.FamilyScreen
import com.example.smartfridge.ui.screens.FoodEditScreen
import com.example.smartfridge.ui.screens.FridgeScreen
import com.example.smartfridge.ui.screens.HealthScreen
import com.example.smartfridge.ui.screens.HistoryScreen
import com.example.smartfridge.ui.screens.HouseholdSetupScreen
import com.example.smartfridge.ui.screens.LoginScreen
import com.example.smartfridge.ui.screens.MeScreen
import com.example.smartfridge.ui.screens.RecipeDetailScreen
import com.example.smartfridge.ui.screens.RecipesScreen
import com.example.smartfridge.ui.screens.ShoppingScreen
import com.example.smartfridge.ui.screens.SyncScreen
import com.example.smartfridge.ui.theme.FC
import com.example.smartfridge.work.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sign

/** 跨畫面共用的小狀態（例如食譜的用餐對象）。 */
object UiState {
    var diners by mutableStateOf<Set<Long>>(emptySet())
}

private enum class Stage { Login, Household, Main }

/** 最後一次手指按下的位置：登入→冰箱這種大階段切換時，新畫面從這裡以圓形展開。 */
private var lastTap = Offset.Unspecified

@Composable
fun AppRoot(openFood: MutableStateFlow<Long?>) {
    val p by repo.prefs.state.collectAsState()
    val stage = when {
        p.token == null -> Stage.Login
        p.householdId == 0L -> Stage.Household
        else -> Stage.Main
    }
    Box(
        Modifier.fillMaxSize().background(FC.Bg).pointerInput(Unit) {
            // 只看不攔：記下按下位置，事件照常交給底下的按鈕
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDown() }?.let { lastTap = it.position }
            }
        },
    ) {
        // 舊階段留在底下約 1.4 秒（新階段的圓形從上面蓋過去），所以就算組合新畫面卡了一下，圓外也不會露出空白。
        // 換了家庭就當成新的階段（重新建一份導覽），不會在退出家庭又切回另一個家庭時，沿用還留在底下的舊畫面與舊資料。
        val key = stage to (if (stage == Stage.Main) p.householdId else 0L)
        AnimatedContent(key, transitionSpec = { EnterTransition.None togetherWith fadeOut(tween(1, delayMillis = 1400)) }, label = "stage") { (st, _) ->
            val entering = remember { transition.currentState == EnterExitState.PreEnter }
            // 留在底下的舊階段：不再接受點擊、讀屏也看不到（否則點到新畫面空白處會穿透到舊畫面的按鈕）
            val leaving = transition.targetState == EnterExitState.PostExit
            // 退場中的階段也不能再攔截系統返回鍵：把它的返回事件接到一個不會被觸發的 dispatcher
            val backOwner = LocalOnBackPressedDispatcherOwner.current
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val deadBack = remember {
                object : OnBackPressedDispatcherOwner {
                    override val onBackPressedDispatcher = OnBackPressedDispatcher()
                    override val lifecycle get() = lifecycle
                }
            }
            Box(
                // 底色畫在圓形裁切裡面：沒有自己底色的畫面（建立／加入家庭）也不會疊在舊畫面上
                Modifier.fillMaxSize().circularReveal(entering).background(FC.Bg).then(if (leaving) Modifier.inert() else Modifier),
            ) {
                CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides (if (leaving || backOwner == null) deadBack else backOwner)) {
                    when (st) {
                        Stage.Login -> LoginScreen()
                        Stage.Household -> HouseholdSetupScreen()
                        Stage.Main -> MainNav(openFood)
                    }
                }
            }
        }
        ToastHost()
    }
}

/**
 * Jitter「Ripple Effect」／遮罩由中心展開：新階段以圓形從按下的位置長大，蓋住底下的舊畫面。
 * 用新畫面自己的 Animatable、在第一格畫出來之後才開始，組合新畫面的卡頓不會把前半段吃掉；剛開 App 時不播。
 */
@Composable
private fun Modifier.circularReveal(entering: Boolean): Modifier {
    val r = remember { Animatable(if (entering) 0f else 1f) }
    val path = remember { Path() }
    LaunchedEffect(Unit) { if (r.value < 1f) r.animateTo(1f, tween(620, easing = Motion.Smooth)) }
    return drawWithContent {
        if (r.value >= 1f) return@drawWithContent drawContent()
        val c = if (lastTap.isSpecified) lastTap else center
        val dx = maxOf(c.x, size.width - c.x); val dy = maxOf(c.y, size.height - c.y)
        path.rewind(); path.addOval(Rect(c, kotlin.math.hypot(dx, dy) * r.value)) // 半徑到最遠的角
        clipPath(path) { this@drawWithContent.drawContent() }
    }
}

val TABS = listOf(
    Tab("fridge", "冰箱", Icons.Rounded.Kitchen),
    Tab("shopping", "採買", Icons.Rounded.ShoppingBasket),
    Tab("recipes", "食譜", Icons.Rounded.RestaurantMenu),
    Tab("me", "我的", Icons.Rounded.Person),
)

/** 頂端是深綠波浪標題區的頁面 */
val DARK_HEADER = setOf("fridge", "shopping", "recipes", "me")

fun NavController.goTab(route: String) = navigate(route) {
    popUpTo("fridge") { saveState = true }
    launchSingleTop = true
    restoreState = true
}

fun foodRoute(id: Long = 0, shop: Long = 0, mode: String = "manual") = "food?id=$id&shop=$shop&mode=$mode"

// ───────────── 過場 ─────────────

private val NavBackStackEntry.tab get() = TABS.indexOfFirst { it.route == destination.route }

/** 兩個分頁之間：往右邊的分頁時新頁從右邊進來（+1），往左則相反；不是分頁之間回傳 null。 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDir(): Int? =
    if (initialState.tab >= 0 && targetState.tab >= 0) (targetState.tab - initialState.tab).sign else null

/** 食譜卡片 ⇄ 食譜頁由共享底板放大縮小，NavHost 本身不做位移。 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.cardMorph() =
    setOf(initialState.destination.route, targetState.destination.route) == setOf("recipes", "recipe/{id}")

/*
 * 分頁之間只動「上面那一層」：NavHost 推入時新頁在上、返回時舊頁在上。
 * 下面那層保持不動也不透明，四個分頁頂端同樣是深綠標題區，所以切換時標題區不會閃白、也不會兩頁一起滑出縫。
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enterSpec(pop: Boolean): EnterTransition {
    // 卡片放大：新頁（或返回時底下的清單）直接出現，動的是共享底板與頁面內容
    if (cardMorph()) return EnterTransition.None
    val d = tabDir()
    return when {
        // 分頁（新頁在上）：從點的那一側滑進來一小段，同時淡入
        d != null && !pop -> slideInHorizontally(tween(Motion.TAB, easing = Motion.Smooth20)) { d * it / 5 } +
            fadeIn(tween(Motion.TAB * 2 / 5))
        // 分頁（回到冰箱，新頁在下）：直接在底下等舊頁滑走
        d != null -> EnterTransition.None
        // 返回：上一頁從左邊被拉回來（視差）
        pop -> slideInHorizontally(tween(Motion.PUSH, easing = Motion.Smooth)) { -it / 4 }
        // 進入下一層：新頁整頁從右邊滑入，蓋住舊頁
        else -> slideInHorizontally(tween(Motion.PUSH, easing = Motion.Smooth)) { it }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exitSpec(pop: Boolean): ExitTransition {
    // 卡片放大：舊頁留到底板長滿（或縮回卡片）才移除
    if (cardMorph()) return fadeOut(tween(1, delayMillis = Motion.PUSH))
    val d = tabDir()
    return when {
        // 分頁（舊頁在下）：等上面的新頁完全不透明後才收掉
        d != null && !pop -> fadeOut(tween(Motion.TAB / 4, delayMillis = Motion.TAB / 2))
        // 分頁（舊頁在上）：往反方向滑走並淡出，露出底下的冰箱
        d != null -> slideOutHorizontally(tween(Motion.TAB, easing = Motion.Smooth20)) { -d * it / 5 } + fadeOut(tween(Motion.TAB * 2 / 5))
        pop -> slideOutHorizontally(tween(Motion.PUSH, easing = Motion.Smooth)) { it }
        else -> slideOutHorizontally(tween(Motion.PUSH, easing = Motion.Smooth)) { -it / 4 }
    }
}

/**
 * 這一頁是不是剛從「另一個分頁」切過來（剛開 App、從下一層返回都不算）。
 * 在新頁第一次組合時，NavHost 的轉場還停在舊頁，所以讀它的 currentState 就知道從哪裡來。
 */
@Composable
private fun enteredFromOtherTab(): Boolean {
    val nav = LocalNavScope.current?.transition?.parentTransition ?: return false
    return remember {
        val from = (nav.currentState as? NavBackStackEntry)?.destination?.route
        val to = (nav.targetState as? NavBackStackEntry)?.destination?.route
        from != to && TABS.any { it.route == from }
    }
}

/**
 * 每頁自帶不透明底色（推入新頁時舊頁不會透出來）；分頁另外留出浮動導覽列的高度。
 * 用卡片放大進來的頁面（opaque = false）由自己的共享底板負責底色。
 */
private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    tab: Boolean = false,
    opaque: Boolean = true,
    content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments) { e ->
    // 清單進場只在這一頁第一次出現時播：前兩格畫面裡的項目會依序進場，之後（捲動、切回分頁、返回）都直接顯示
    val cascade = rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos {}; withFrameNanos {}; cascade.value = true }
    // 正在離開的頁面（例如返回時還留在上層淡出的那一頁）不再接受點擊、讀屏也看不到，
    // 免得連按兩下「返回」時第二下按到看不見的按鈕
    val leaving = transition.targetState == EnterExitState.PostExit
    CompositionLocalProvider(LocalNavScope provides this, LocalCascadeDone provides cascade) {
        Box(
            Modifier.fillMaxSize()
                .then(if (leaving) Modifier.inert() else Modifier)
                .then(if (opaque) Modifier.background(FC.Bg) else Modifier)
                .then(if (tab) Modifier.padding(bottom = barSpace()) else Modifier),
        ) { content(e) }
    }
}

/** 吃掉所有觸控、讀屏也看不到：給正在退場、但還畫在畫面上的頁面或階段用。 */
private fun Modifier.inert() = clearAndSetSemantics {}.pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** 整個 App 執行期間只問一次通知權限（換家庭會重建導覽，不要每次都再問）。 */
private var askedNotifyPermission = false

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainNav(openFood: MutableStateFlow<Long?>) {
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // 回到前景就同步
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { repo.sync() } }

    // Android 13+ 要在執行時詢問通知權限；拒絕也能正常使用，「我的」頁會顯示降級提示
    val notifPerm = rememberLauncherForActivityResult(remember { ActivityResultContracts.RequestPermission() }) { granted ->
        if (!granted) Toaster.info("沒有通知權限，到期提醒不會跳出；可在「我的」頁重新開啟")
    }
    LaunchedEffect(Unit) {
        if (!askedNotifyPermission && Build.VERSION.SDK_INT >= 33 && repo.prefs.now.notify && !Notifier.canNotify(ctx)) {
            askedNotifyPermission = true
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val pendingFood by openFood.collectAsState()
    LaunchedEffect(pendingFood) {
        pendingFood?.let { nav.navigate(foodRoute(id = it)); openFood.value = null }
    }

    val onTab = route == null || TABS.any { it.route == route }
    // 導覽列滑出時指示塊停在原本的分頁，不會跳回第一格
    var lastTab by remember { mutableStateOf("fridge") }
    if (onTab && route != null) lastTab = route

    Box(Modifier.fillMaxSize().background(FC.Bg)) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                NavHost(
                    nav, startDestination = "fridge", modifier = Modifier.fillMaxSize(),
                    enterTransition = { enterSpec(pop = false) },
                    exitTransition = { exitSpec(pop = false) },
                    popEnterTransition = { enterSpec(pop = true) },
                    popExitTransition = { exitSpec(pop = true) },
                ) {
                    screen("fridge", tab = true) { FridgeScreen(nav, openDoor = enteredFromOtherTab()) }
                    screen("shopping", tab = true) { ShoppingScreen(nav) }
                    screen("recipes", tab = true) { RecipesScreen(nav) }
                    screen("me", tab = true) { MeScreen(nav) }
                    screen(
                        "food?id={id}&shop={shop}&mode={mode}",
                        listOf(
                            navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                            navArgument("shop") { type = NavType.LongType; defaultValue = 0L },
                            navArgument("mode") { type = NavType.StringType; defaultValue = "manual" },
                        ),
                    ) { e ->
                        val a = e.arguments!!
                        FoodEditScreen(nav, a.getLong("id"), a.getLong("shop"), a.getString("mode") ?: "manual")
                    }
                    screen("recipe/{id}", listOf(navArgument("id") { type = NavType.LongType }), opaque = false) { e ->
                        RecipeDetailScreen(nav, e.arguments!!.getLong("id"))
                    }
                    screen("history") { HistoryScreen(nav) }
                    screen("family") { FamilyScreen(nav) }
                    screen("health?uid={uid}", listOf(navArgument("uid") { type = NavType.LongType; defaultValue = 0L })) { e ->
                        HealthScreen(nav, e.arguments!!.getLong("uid"))
                    }
                    screen("sync") { SyncScreen(nav) }
                }
            }
        }
        // 進入下一層時導覽列往下滑走，回到分頁再滑上來（不再瞬間消失、也不會讓頁面跟著跳）
        AnimatedVisibility(
            onTab, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(Motion.PUSH, easing = Motion.Smooth)) { it } + fadeIn(tween(Motion.PUSH / 2)),
            exit = slideOutVertically(tween(Motion.PUSH * 2 / 3, easing = Motion.Smooth)) { it } + fadeOut(tween(Motion.PUSH / 3)),
        ) {
            BottomBar(TABS, lastTab) { if (onTab) nav.goTab(it.route) } // 滑走途中的點擊不算
        }
        StatusBarStrip(if (route in DARK_HEADER) FC.HeaderTop else FC.Bg)
    }
}
