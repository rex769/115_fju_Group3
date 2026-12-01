package com.example.smartfridge.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * 本機快取：伺服器同步結果整份存成一筆（ponytail: 後端才是共享資料的主要來源，快取只需要能離線顯示）。
 * key = "sync:<householdId>" / "recipes" / "catalog"
 */
@Entity(tableName = "snapshot")
data class Snapshot(@PrimaryKey val key: String, val json: String, val savedAt: Long)

/** 待同步的修改。id 同時是 Idempotency-Key，重送不會重複新增或扣除。 */
@Entity(tableName = "outbox")
data class PendingOp(
    @PrimaryKey val id: String,
    val householdId: Long,
    val method: String,
    val path: String,
    val body: String?,
    val label: String,       // 給人看的描述，例如「新增 牛奶」
    val kind: String,        // FOOD_CREATE / FOOD_EDIT / SHOP_CREATE ...
    val targetId: Long?,     // 修改哪一筆（新增時為 null）
    val createdAt: Long,
    val state: String = "PENDING", // PENDING | CONFLICT | FAILED
    val error: String? = null,
)

@Dao
interface CacheDao {
    @Query("SELECT * FROM snapshot WHERE `key` = :key")
    fun observe(key: String): Flow<Snapshot?>

    @Query("SELECT * FROM snapshot WHERE `key` = :key")
    suspend fun get(key: String): Snapshot?

    @Upsert
    suspend fun put(s: Snapshot)

    @Query("DELETE FROM snapshot")
    suspend fun clearSnapshots()

    @Query("SELECT * FROM outbox WHERE householdId = :hid ORDER BY createdAt")
    fun observeOutbox(hid: Long): Flow<List<PendingOp>>

    @Query("SELECT * FROM outbox WHERE state = 'PENDING' ORDER BY createdAt")
    suspend fun pending(): List<PendingOp>

    @Insert
    suspend fun enqueue(op: PendingOp)

    @Update
    suspend fun update(op: PendingOp)

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM outbox")
    suspend fun clearOutbox()
}

@Database(entities = [Snapshot::class, PendingOp::class], version = 2, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): CacheDao
}
