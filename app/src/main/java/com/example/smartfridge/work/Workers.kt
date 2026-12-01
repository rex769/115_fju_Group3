package com.example.smartfridge.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.smartfridge.App
import com.example.smartfridge.domain.Light
import com.example.smartfridge.domain.lightOf
import java.util.concurrent.TimeUnit

/**
 * 定期同步並檢查即期食材。沒網路也會用快取檢查；
 * 省電限制、通知權限關閉或強制停止 App 時，系統可能延後或不執行，所以不保證固定時刻送達。
 */
class ExpiryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as App
        if (!app.repo.prefs.now.notify) return Result.success()
        app.repo.sync() // 失敗就用快取
        val house = app.repo.currentHouse() ?: return Result.success()
        val due = house.foods.filter { lightOf(it.expiryDate).let { l -> l == Light.RED || l == Light.EXPIRED } }
        Notifier.notifyExpiring(applicationContext, house.household.id, due)
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<ExpiryWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("expiry_check", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** 登入、切換家庭或使用者按「立即檢查」時跑一次，不必等下一個 12 小時週期。 */
        fun runNow(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork("expiry_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ExpiryWorker>().build())
        }
    }
}

/** 網路恢復後重送離線時的修改（WorkManager 會等到有網路才執行）。 */
class OutboxWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        if ((applicationContext as App).repo.sync()) Result.success() else Result.retry()

    companion object {
        fun enqueue(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<OutboxWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("outbox_flush", ExistingWorkPolicy.KEEP, req)
        }
    }
}
