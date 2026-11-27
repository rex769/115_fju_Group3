package com.example.smartfridge.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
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

/** 跨畫面共用的小狀態（例如食譜的用餐對象）。 */
object UiState {
    var diners by mutableStateOf<Set<Long>>(emptySet())
}

private enum class Stage { Login, Household, Main }

@Composable
fun AppRoot(openFood: MutableStateFlow<Long?>) {
    val p by repo.prefs.state.collectAsState()
    val stage = when {
        p.token == null -> Stage.Login
        p.householdId == 0L -> Stage.Household
        else -> Stage.Main
    }
    Box(Modifier.fillMaxSize().background(FC.Bg)) {
        AnimatedContent(stage, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "stage") {
            when (it) {
                Stage.Login -> LoginScreen()
                Stage.Household -> HouseholdSetupScreen()
                Stage.Main -> MainNav(openFood)
            }
        }
        ToastHost()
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
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toaster.info("沒有通知權限，到期提醒不會跳出；可在「我的」頁重新開啟")
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && repo.prefs.now.notify && !Notifier.canNotify(ctx)) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val pendingFood by openFood.collectAsState()
    LaunchedEffect(pendingFood) {
        pendingFood?.let { nav.navigate(foodRoute(id = it)); openFood.value = null }
    }

    Scaffold(
        containerColor = FC.Bg,
        contentWindowInsets = WindowInsets(0),
        bottomBar = { if (TABS.any { it.route == route }) BottomBar(TABS, route) { nav.goTab(it.route) } },
    ) { pad ->
        NavHost(
            nav, startDestination = "fridge", modifier = Modifier.padding(pad),
            enterTransition = { fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 12 } },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 12 } },
        ) {
            composable("fridge") { FridgeScreen(nav) }
            composable("shopping") { ShoppingScreen(nav) }
            composable("recipes") { RecipesScreen(nav) }
            composable("me") { MeScreen(nav) }
            composable(
                "food?id={id}&shop={shop}&mode={mode}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("shop") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("mode") { type = NavType.StringType; defaultValue = "manual" },
                ),
            ) { e ->
                val a = e.arguments!!
                FoodEditScreen(nav, a.getLong("id"), a.getLong("shop"), a.getString("mode") ?: "manual")
            }
            composable("recipe/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                RecipeDetailScreen(nav, e.arguments!!.getLong("id"))
            }
            composable("history") { HistoryScreen(nav) }
            composable("family") { FamilyScreen(nav) }
            composable("health?uid={uid}", arguments = listOf(navArgument("uid") { type = NavType.LongType; defaultValue = 0L })) { e ->
                HealthScreen(nav, e.arguments!!.getLong("uid"))
            }
            composable("sync") { SyncScreen(nav) }
        }
        StatusBarStrip(if (route in DARK_HEADER) FC.HeaderTop else FC.Bg, lightIcons = route in DARK_HEADER)
    }
}
