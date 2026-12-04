package com.example.smartfridge.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class PrefState(
    val serverUrl: String,
    val token: String?,
    val userId: Long,
    val username: String,
    val displayName: String,
    val householdId: Long,
    val householdName: String,
    val senior: Boolean,
    val voice: Boolean,
    val notify: Boolean,
)

/** ponytail: 偏好設定用 SharedPreferences（計劃書允許 DataStore 或 SharedPreferences），同步讀取最省事。 */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("fresh_butler", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<PrefState> = _state
    val now get() = _state.value

    private fun read() = PrefState(
        serverUrl = sp.getString("serverUrl", null) ?: DEFAULT_SERVER,
        token = sp.getString("token", null),
        userId = sp.getLong("userId", 0),
        username = sp.getString("username", "") ?: "",
        displayName = sp.getString("displayName", "") ?: "",
        householdId = sp.getLong("householdId", 0),
        householdName = sp.getString("householdName", "") ?: "",
        senior = sp.getBoolean("senior", false),
        voice = sp.getBoolean("voice", true),
        notify = sp.getBoolean("notify", true),
    )

    fun edit(block: SharedPreferences.Editor.() -> Unit) {
        sp.edit().apply(block).apply()
        _state.value = read()
    }

    companion object {
        const val DEFAULT_SERVER = "https://group-app-api.whl.tw/api" // 正式後端；本機開發改 http://10.0.2.2:3000/api
    }
}
