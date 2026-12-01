package com.example.smartfridge.data

import android.content.Context
import com.example.smartfridge.work.OutboxWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.io.IOException
import java.util.UUID

/** 修改的結果：已送到伺服器，或離線時先標示待同步。 */
sealed interface Outcome {
    data class Done(val body: String) : Outcome
    data object Queued : Outcome
}

class NeedOnlineException : IOException("這個動作需要連線才能執行")

@OptIn(ExperimentalCoroutinesApi::class)
class Repo(private val context: Context, val prefs: Prefs, val api: Api, private val dao: CacheDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()
    private val json get() = api.json

    val online = MutableStateFlow(true)
    val syncing = MutableStateFlow(false)

    private val hid = prefs.state.map { it.householdId }.distinctUntilChanged()

    private val snapshot: StateFlow<Snapshot?> = hid.flatMapLatest { dao.observe("sync:$it") }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val house: StateFlow<SyncResp?> = snapshot.map { s -> s?.let { runCatching { json.decodeFromString<SyncResp>(it.json) }.getOrNull() } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val lastSync: StateFlow<Long?> = snapshot.map { it?.savedAt }.stateIn(scope, SharingStarted.Eagerly, null)

    val recipes: StateFlow<List<Recipe>> = dao.observe("recipes")
        .map { s -> s?.let { runCatching { json.decodeFromString<RecipesResp>(it.json).items }.getOrNull() }.orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val outbox: StateFlow<List<PendingOp>> = hid.flatMapLatest { dao.observeOutbox(it) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val h get() = prefs.now.householdId

    /** 直接讀 Room 裡最新的快取（背景工作用；StateFlow 是非同步更新，剛同步完可能還是舊值）。 */
    suspend fun currentHouse(): SyncResp? =
        dao.get("sync:$h")?.let { runCatching { json.decodeFromString<SyncResp>(it.json) }.getOrNull() }
    private fun hp(path: String) = "/households/$h$path"

    // ───────────── 帳號 ─────────────

    suspend fun testServer(url: String) = api.call("GET", "/health", baseUrl = url).contains("ok")

    suspend fun login(url: String, username: String, password: String) {
        val r: AuthResp = json.decodeFromString(api.call("POST", "/auth/login", json.encodeToString(LoginReq(username.trim(), password)), baseUrl = url))
        afterAuth(url, r)
    }

    suspend fun register(url: String, username: String, password: String, displayName: String) {
        val r: AuthResp = json.decodeFromString(
            api.call("POST", "/auth/register", json.encodeToString(RegisterReq(username.trim(), password, displayName.trim())), baseUrl = url)
        )
        afterAuth(url, r)
    }

    private suspend fun afterAuth(url: String, r: AuthResp) {
        // 先用新的 token 問有沒有家庭，再一次寫進設定：已有家庭的人登入後直接進冰箱，
        // 不會先閃過半空的「建立或加入家庭」頁。問不到（例如斷線）時和以前一樣：先存好登入狀態，再把錯誤丟回去顯示。
        val me = runCatching { json.decodeFromString<MeResp>(api.call("GET", "/me", baseUrl = url, token = r.token)) }
        val first = me.getOrNull()?.households?.firstOrNull()
        prefs.edit {
            putString("serverUrl", url.trim()); putString("token", r.token)
            putLong("userId", r.user.id); putString("username", r.user.username); putString("displayName", r.user.displayName)
            putLong("householdId", first?.id ?: 0); putString("householdName", first?.name ?: "")
        }
        me.getOrThrow()
        first?.let { selectHousehold(it) }
    }

    suspend fun me(): MeResp = api.get("/me")

    fun selectHousehold(hh: HouseholdBrief) {
        prefs.edit { putLong("householdId", hh.id); putString("householdName", hh.name) }
        scope.launch { sync(); refreshRecipes(); com.example.smartfridge.work.ExpiryWorker.runNow(context) }
    }

    suspend fun logout() {
        runCatching { api.call("POST", "/auth/logout") }
        clearLocal()
        prefs.edit { remove("token"); remove("userId"); remove("householdId"); remove("householdName") }
    }

    private suspend fun clearLocal() {
        dao.clearSnapshots(); dao.clearOutbox()
    }

    // ───────────── 同步 ─────────────

    /** 先送出待同步的修改，再拉整份家庭資料覆蓋快取。回傳是否成功連線。 */
    suspend fun sync(): Boolean = syncLock.withLock {
        if (prefs.now.token == null || h == 0L) return false
        syncing.value = true
        try {
            flushOutbox()
            val hidNow = h
            val text = api.call("GET", "/households/$hidNow/sync")
            val r = json.decodeFromString<SyncResp>(text)
            dao.put(Snapshot("sync:$hidNow", text, System.currentTimeMillis()))
            if (r.household.name != prefs.now.householdName) prefs.edit { putString("householdName", r.household.name) }
            online.value = true
            if (recipes.value.isEmpty()) refreshRecipes()
            true
        } catch (e: IOException) {
            online.value = false
            false
        } catch (e: ApiException) {
            handleAuthErrors(e)
            false
        } finally {
            syncing.value = false
        }
    }

    private suspend fun handleAuthErrors(e: ApiException) {
        when {
            e.status == 401 -> { clearLocal(); prefs.edit { remove("token"); remove("householdId") } }
            e.code == "not_member" -> { dao.clearOutbox(); prefs.edit { putLong("householdId", 0); putString("householdName", "") } }
        }
    }

    suspend fun refreshRecipes() {
        runCatching { dao.put(Snapshot("recipes", api.call("GET", "/recipes"), System.currentTimeMillis())) }
    }

    /** 依序重送待同步修改；衝突不會悄悄覆寫，而是標示出來讓使用者重新確認。 */
    private suspend fun flushOutbox() {
        for (op in dao.pending()) {
            try {
                api.call(op.method, op.path, op.body, op.id)
                dao.remove(op.id)
            } catch (e: ApiException) {
                if (e.status >= 500) return // 伺服器暫時有問題，下次再送
                dao.update(op.copy(state = if (e.status == 409) "CONFLICT" else "FAILED", error = e.message))
            }
            // IOException 直接往外丟，整批停下等下次連線
        }
    }

    suspend fun dismissOp(op: PendingOp) = dao.remove(op.id)

    private suspend fun mutate(
        method: String, path: String, body: String?, label: String, kind: String,
        targetId: Long? = null, queueable: Boolean = true,
    ): Outcome {
        val key = UUID.randomUUID().toString()
        return try {
            val r = api.call(method, path, body, key)
            online.value = true
            scope.launch { sync() }
            Outcome.Done(r)
        } catch (e: IOException) {
            online.value = false
            if (!queueable) throw NeedOnlineException()
            dao.enqueue(PendingOp(key, h, method, path, body, label, kind, targetId, System.currentTimeMillis()))
            OutboxWorker.enqueue(context)
            Outcome.Queued
        } catch (e: ApiException) {
            handleAuthErrors(e)
            throw e
        }
    }

    private inline fun <reified T> enc(v: T) = json.encodeToString(v)

    // ───────────── 食材 ─────────────

    suspend fun addFood(input: FoodInput) =
        mutate("POST", hp("/foods"), enc(input), "新增 ${input.name}", "FOOD_CREATE")

    suspend fun updateFood(food: Food, i: FoodInput) = mutate(
        "PATCH", hp("/foods/${food.id}"),
        enc(FoodPatch(food.version, i.name, i.quantity, i.unit, i.location, i.purchaseDate, i.expiryDate, i.note, i.barcode)),
        "修改 ${i.name}", "FOOD_EDIT", food.id,
    )

    suspend fun deleteFood(food: Food) =
        mutate("DELETE", hp("/foods/${food.id}?version=${food.version}"), null, "刪除 ${food.name}", "FOOD_DELETE", food.id)

    suspend fun dispose(food: Food, action: String, qty: Double) = mutate(
        "POST", hp("/foods/${food.id}/dispose"), enc(DisposeReq(action, qty, food.version)),
        "${if (action == "CONSUMED") "已食用" else "已丟棄"} ${food.name}", "FOOD_DISPOSE", food.id,
    )

    suspend fun restore(rec: HistoryRecord, confirm: Boolean): Food {
        val r = mutate("POST", hp("/history/${rec.id}/restore"), enc(RestoreReq(confirm)), "復原 ${rec.foodName}", "HISTORY", rec.id, queueable = false)
        return json.decodeFromString<FoodResp>((r as Outcome.Done).body).item
    }

    suspend fun deleteHistory(rec: HistoryRecord) {
        mutate("DELETE", hp("/history/${rec.id}"), null, "永久刪除紀錄", "HISTORY", rec.id, queueable = false)
    }

    suspend fun waste(): WasteStats = api.get(hp("/stats/waste"))

    // ───────────── 採買 ─────────────

    /** 回傳 null 代表離線排入待同步；否則回傳（項目, 是否重複） */
    suspend fun addShopping(input: ShoppingInput): ShoppingResp? =
        when (val r = mutate("POST", hp("/shopping"), enc(input), "採買 ${input.name}", "SHOP_CREATE")) {
            is Outcome.Done -> json.decodeFromString<ShoppingResp>(r.body)
            Outcome.Queued -> null
        }

    suspend fun setPurchased(item: ShoppingItem, purchased: Boolean) = mutate(
        "PATCH", hp("/shopping/${item.id}"), enc(ShoppingPatch(item.version, if (purchased) "PURCHASED" else "PENDING")),
        "${if (purchased) "已購買" else "取消已購買"} ${item.name}", "SHOP_EDIT", item.id,
    )

    suspend fun deleteShopping(item: ShoppingItem) =
        mutate("DELETE", hp("/shopping/${item.id}"), null, "移除採買 ${item.name}", "SHOP_DELETE", item.id)

    suspend fun stockIn(item: ShoppingItem, input: FoodInput) =
        mutate("POST", hp("/shopping/${item.id}/stock-in"), enc(input), "入庫 ${input.name}", "SHOP_STOCK", item.id)

    // ───────────── 家庭 ─────────────

    suspend fun createHousehold(name: String) {
        val r: CreateHouseholdResp = api.send("POST", "/households", NameReq(name.trim()))
        selectHousehold(r.household)
    }

    suspend fun joinHousehold(code: String) {
        val r: JoinResp = api.send("POST", "/households/join", CodeReq(code.trim().uppercase()))
        selectHousehold(r.household)
    }

    suspend fun householdDetail(): HouseholdDetail = api.get(hp(""))
    suspend fun renameHousehold(name: String) { api.call("PATCH", hp(""), enc(NameReq(name.trim()))); sync() }
    suspend fun invites(): List<Invite> = api.get<InvitesResp>(hp("/invites")).items
    suspend fun createInvite(hours: Int, uses: Int): Invite = api.send<InviteReq, InviteResp>("POST", hp("/invites"), InviteReq(hours, uses)).invite
    suspend fun revokeInvite(id: Long) { api.call("DELETE", hp("/invites/$id")) }
    suspend fun removeMember(userId: Long) {
        api.call("DELETE", hp("/members/$userId"))
        if (userId == prefs.now.userId) { // 自己退出
            dao.clearOutbox()
            prefs.edit { putLong("householdId", 0); putString("householdName", "") }
            me().households.firstOrNull()?.let { selectHousehold(it) }
        } else sync()
    }

    // ───────────── 健康與藥食安全 ─────────────

    suspend fun catalog(): Catalog = try {
        val text = api.call("GET", "/health/catalog")
        dao.put(Snapshot("catalog", text, System.currentTimeMillis()))
        json.decodeFromString(text)
    } catch (e: IOException) {
        dao.get("catalog")?.let { json.decodeFromString<Catalog>(it.json) } ?: throw e
    }

    suspend fun health(userId: Long): HealthProfile =
        api.get(if (userId == prefs.now.userId) "/me/health" else "/users/$userId/health")

    suspend fun saveHealth(userId: Long, input: HealthInput): HealthProfile =
        api.send("PUT", if (userId == prefs.now.userId) "/me/health" else "/users/$userId/health", input)

    suspend fun grants(): Grants = api.get("/me/health/grants")
    suspend fun grant(userId: Long) { api.call("POST", "/me/health/grants", enc(UserIdReq(userId))) }
    suspend fun revokeGrant(userId: Long) { api.call("DELETE", "/me/health/grants/$userId") }

    suspend fun safety(foods: List<String>, diners: List<Long>): SafetyResp =
        api.send("POST", hp("/safety/check"), SafetyReq(foods, diners))

    // ───────────── 條碼與拍照 ─────────────

    /** 查無資料回傳 null（呼叫端改用手動輸入） */
    suspend fun barcode(code: String): BarcodeResp? = try {
        api.get<BarcodeResp>("/barcode/$code")
    } catch (e: ApiException) {
        if (e.status == 404) null else throw e
    }

    suspend fun vision(jpegBase64: String): VisionResp =
        api.send("POST", "/vision/recognize", VisionReq(jpegBase64, "image/jpeg"))
}
