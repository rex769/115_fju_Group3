package com.example.smartfridge.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.smartfridge.MainActivity
import com.example.smartfridge.data.Food
import com.example.smartfridge.domain.daysLeft
import com.example.smartfridge.domain.expiryText
import java.time.LocalDate

object Notifier {
    private const val CHANNEL = "expiry"
    private const val GROUP = "expiry_group"
    const val EXTRA_FOOD_ID = "openFoodId"

    fun createChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, "食材到期提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "紅燈與已過期食材的提醒"
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun canNotify(ctx: Context) =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** 以「家庭＋食材」為識別去重：同一批食材一天只提醒一次；點開直接到那筆食材。 */
    fun notifyExpiring(ctx: Context, householdId: Long, foods: List<Food>) {
        if (!canNotify(ctx) || foods.isEmpty()) return
        val sp = ctx.getSharedPreferences("notified", Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val nm = NotificationManagerCompat.from(ctx)
        var posted = 0
        for (f in foods.take(8)) {
            val key = "$householdId:${f.id}"
            if (sp.getString(key, null) == today) continue
            val intent = Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_FOOD_ID, f.id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(ctx, f.id.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // 鎖定畫面只顯示通用文字，不揭露細節
            val public = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("鮮管家")
                .setContentText("有食材需要優先處理")
                .build()
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("${f.name}：${expiryText(daysLeft(f.expiryDate))}")
                .setContentText("點一下查看並標記食用、丟棄或修改。紅燈只是優先處理提醒，請再確認外觀與氣味。")
                .setStyle(NotificationCompat.BigTextStyle())
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setContentIntent(pi)
                .setGroup(GROUP)
                .setAutoCancel(true)
                .build()
            try {
                nm.notify(key, 1, n)
                sp.edit().putString(key, today).apply()
                posted++
            } catch (_: SecurityException) {
                return
            }
        }
        if (posted == 0) return
        // 自己的群組摘要：系統自動群組的摘要點了沒反應，這個點了會打開冰箱頁
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val summary = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("鮮管家")
            .setContentText("有食材需要優先處理")
            .setGroup(GROUP).setGroupSummary(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open).setAutoCancel(true)
            .build()
        try { nm.notify("summary:$householdId", 0, summary) } catch (_: SecurityException) { }
    }
}
