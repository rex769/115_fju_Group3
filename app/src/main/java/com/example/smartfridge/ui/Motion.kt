package com.example.smartfridge.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Jitter 動態樣板的緩動曲線，數值取自 Jitter 編輯器本身的程式（不是目測）：
 * 預設強度 50 的 Smooth／Slowdown／Accelerate，以及三點貝茲的 Overshoot。
 * 樣板展示用的時長多半放慢到 1～2 秒，App 內改成 200～550 ms，只保留曲線形狀與先後順序。
 */
object Motion {
    /** Jitter「Smooth」：起步溫和、尾段拉長落地。樣板裡最常用的移動曲線。 */
    val Smooth = CubicBezierEasing(0.5f, 0f, 0f, 1f)
    /** Jitter「Slowdown」：一開始就全速，然後慢慢停下（進場）。 */
    val Slowdown = CubicBezierEasing(0f, 0f, 0f, 1f)
    /** Jitter「Accelerate」：慢慢起步後加速離開（退場）。 */
    val Accelerate = CubicBezierEasing(1f, 0f, 1f, 1f)
    /** Jitter「Smooth」強度 20（Mobile Screens Slider）：比 Smooth 早一點動起來，用在最常按的分頁切換。 */
    val Smooth20 = CubicBezierEasing(0.38f, 0f, 0f, 1f)
    /** The Track／The Edit 樣板裡清單項目「到位」的曲線：10% 時間就走完 57%，然後輕輕停下。 */
    val Arrive = CubicBezierEasing(0f, 0.6f, 0.2f, 1f)
    /** Jitter「Overshoot」：25% 時間衝到 1.2 再回到 1（彈出、落定）。 */
    val Overshoot = twoPart(0.25f, 1.2f, CubicBezierEasing(0f, 0f, 0.2f, 1f), CubicBezierEasing(0.2f, 0f, 0.25f, 1f))
    /** 強度 25 的 Overshoot：只衝到 1.125，用在位移，避免東西飛太遠。 */
    val SoftOvershoot = twoPart(0.355f, 1.125f, CubicBezierEasing(0f, 0f, 0.2f, 1f), CubicBezierEasing(0.2f, 0f, 0.275f, 1f))
    /** 強度 0 的 Jitter「Impulse」：17% 時間先往反方向退 5%（像拉冰箱門前先一壓）再一路到底。 */
    val Impulse = twoPart(0.17f, -0.05f, CubicBezierEasing(0.3f, 0f, 0.75f, 1f), CubicBezierEasing(0.25f, 0f, 0.3f, 1f))

    /** 分頁之間（和導覽列指示塊差不多同時到位） */
    const val TAB = 340
    /** 進入下一層／返回、卡片放大成整頁 */
    const val PUSH = 400

    /**
     * Jitter 的 overshoot／impulse 是三個控制點的路徑：(0,0)→(px,py)→(1,1)，每段各是一條 cubic-bezier
     * （由編輯器的把手長度換算）。把兩段接起來就和 Jitter 裡的曲線一樣。
     */
    private fun twoPart(px: Float, py: Float, first: Easing, second: Easing) = Easing { t ->
        if (t < px) py * first.transform(t / px)
        else py + (1f - py) * second.transform((t - px) / (1f - px))
    }
}

/**
 * Jitter 開關樣板（On/Off、Purple Toggle）：被切換的內容跟著指示塊的方向滑過去——往右選就從右邊進來，
 * 舊內容先往反方向收走，不會兩組字疊在一起。
 */
fun AnimatedContentTransitionScope<Int>.followKnob(): ContentTransform {
    val d = if (targetState > initialState) 1 else -1
    return (slideInHorizontally(tween(260, 40, Motion.Smooth)) { d * it / 8 } + fadeIn(tween(160, 40))) togetherWith
        (slideOutHorizontally(tween(160, easing = Motion.Slowdown)) { -d * it / 8 } + fadeOut(tween(100)))
}

// ───────────── 共享元素（卡片放大成整頁） ─────────────

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Jitter「Color Cards: Expand」那種卡片長成整頁（Material 的 container transform）：
 * 清單上的卡片與目標頁的「底板」用同一個 key，換頁時底板從卡片的位置與大小長成整頁，同時由卡片色淡成頁面底色；
 * 頁面內容（afterCardMorph）等底板長到一半才淡入，返回時先淡出、底板再縮回卡片。
 * 底板畫在各自頁面裡（不進最上層 overlay），所以上面的內容、導覽列與狀態列都不會被蓋住。
 * 注意：fillMaxSize／fillMaxWidth 要放在 sharedCard 之後，否則外框被固定成最終大小，只剩裁切在動。
 * 不在 NavHost 裡（例如預覽）就什麼都不做。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCard(key: Any): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalNavScope.current ?: return this
    return with(shared) {
        this@sharedCard.sharedBounds(
            rememberSharedContentState(key), anim,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(110)),
            boundsTransform = { _, _ -> tween(Motion.PUSH, easing = Motion.Smooth) },
            renderInOverlayDuringTransition = false,
        )
    }
}

/** 搭配 sharedCard 的頁面內容：底板長到約三分之一才淡入，返回時先淡出。 */
@Composable
fun Modifier.afterCardMorph(): Modifier {
    val anim = LocalNavScope.current ?: return this
    return with(anim) {
        this@afterCardMorph.animateEnterExit(
            enter = fadeIn(tween(Motion.PUSH / 2, delayMillis = Motion.PUSH / 3)),
            exit = fadeOut(tween(120)),
        )
    }
}
