package com.example.smartfridge.data

import kotlinx.serialization.Serializable

// 欄位與 docs/API.md 一致

@Serializable data class UserRef(val id: Long, val displayName: String)
@Serializable data class User(val id: Long, val username: String, val displayName: String)
@Serializable data class AuthResp(val token: String, val user: User)
@Serializable data class HouseholdBrief(val id: Long, val name: String, val role: String? = null)
@Serializable data class MeResp(val user: User, val households: List<HouseholdBrief> = emptyList())
@Serializable data class CreateHouseholdResp(val household: HouseholdBrief, val role: String)
@Serializable data class Member(val userId: Long, val displayName: String, val role: String, val joinedAt: String? = null)
@Serializable data class HouseholdDetail(val id: Long, val name: String, val members: List<Member> = emptyList())

@Serializable
data class Food(
    val id: Long,
    val householdId: Long = 0,
    val name: String,
    val quantity: Double,
    val unit: String,
    val location: String,
    val purchaseDate: String? = null,
    val expiryDate: String? = null,
    val note: String = "",
    val barcode: String? = null,
    val status: String = "IN_STOCK",
    val version: Int = 1,
    val createdBy: UserRef? = null,
    val updatedBy: UserRef? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class FoodInput(
    val name: String,
    val quantity: Double,
    val unit: String,
    val location: String,
    val purchaseDate: String? = null,
    val expiryDate: String? = null,
    val note: String = "",
    val barcode: String? = null,
)

@Serializable
data class HistoryRecord(
    val id: Long,
    val householdId: Long = 0,
    val foodId: Long,
    val foodName: String,
    val unit: String,
    val location: String = "COLD",
    val action: String,
    val quantity: Double,
    val actor: UserRef? = null,
    val createdAt: String,
    val foodVersionAfter: Int = 0,
)

@Serializable
data class ShoppingItem(
    val id: Long,
    val householdId: Long = 0,
    val name: String,
    val quantity: Double = 1.0,
    val unit: String = "個",
    val note: String = "",
    val source: String = "MANUAL",
    val status: String = "PENDING",
    val purchasedBy: UserRef? = null,
    val purchasedAt: String? = null,
    val stockedFoodId: Long? = null,
    val version: Int = 1,
    val createdBy: UserRef? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class ShoppingInput(
    val name: String,
    val quantity: Double = 1.0,
    val unit: String = "個",
    val note: String = "",
    val source: String = "MANUAL",
)

@Serializable
data class SyncResp(
    val household: HouseholdBrief,
    val members: List<Member> = emptyList(),
    val foods: List<Food> = emptyList(),
    val shopping: List<ShoppingItem> = emptyList(),
    val history: List<HistoryRecord> = emptyList(),
    val serverTime: String? = null,
)

@Serializable data class FoodResp(val item: Food)
@Serializable data class DisposeResp(val item: Food, val record: HistoryRecord)
@Serializable data class ShoppingResp(val item: ShoppingItem, val duplicate: Boolean = false)
@Serializable data class StockInResp(val item: ShoppingItem, val food: Food)
@Serializable data class WasteStats(val consumed: Int, val discarded: Int, val total: Int, val wasteRate: Double? = null, val basis: String = "count")

@Serializable data class Ingredient(val name: String, val amount: String = "", val keywords: List<String> = emptyList(), val optional: Boolean = false)
@Serializable data class RecipeTag(val label: String, val basis: String)
@Serializable
data class Recipe(
    val id: Long,
    val title: String,
    val description: String = "",
    val category: String = "",
    val minutes: Int? = null,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val tags: List<RecipeTag> = emptyList(),
)
@Serializable data class RecipesResp(val items: List<Recipe>)

@Serializable data class Invite(val id: Long, val code: String, val expiresAt: String, val maxUses: Int, val uses: Int, val revoked: Boolean)
@Serializable data class InviteResp(val invite: Invite)
@Serializable data class InvitesResp(val items: List<Invite>)
@Serializable data class JoinResp(val household: HouseholdBrief, val role: String)

@Serializable data class Medication(val name: String, val ingredient: String? = null, val recognized: Boolean = false)
@Serializable data class HealthProfile(val userId: Long, val medications: List<Medication> = emptyList(), val conditions: List<String> = emptyList(), val updatedAt: String? = null)
@Serializable data class HealthInput(val medications: List<String>, val conditions: List<String>)
@Serializable data class Drug(val name: String, val ingredient: String, val aliases: List<String> = emptyList())
@Serializable data class Condition(val code: String, val label: String)
@Serializable data class Catalog(val drugs: List<Drug> = emptyList(), val conditions: List<Condition> = emptyList(), val rulesVersion: String = "")
@Serializable data class GrantUser(val userId: Long, val displayName: String)
@Serializable data class Grants(val granted: List<GrantUser> = emptyList(), val receivedFrom: List<GrantUser> = emptyList())

@Serializable data class SafetyReq(val foods: List<String>, val dinerIds: List<Long>)
@Serializable
data class SafetyWarning(
    val ruleId: String,
    val level: String,
    val title: String,
    val food: String,
    val trigger: String,
    val description: String,
    val advice: String,
    val appliesTo: String = "",
    val source: String,
    val sourceUrl: String = "",
    val version: String = "",
    val updatedAt: String = "",
)
@Serializable
data class DinerResult(
    val userId: Long,
    val displayName: String,
    val authorized: Boolean,
    val profileStatus: String,
    val restrictedCount: Int = 0,
    val warnings: List<SafetyWarning> = emptyList(),
)
@Serializable data class SafetyResp(val rulesVersion: String = "", val checkedAt: String = "", val notice: String = "", val diners: List<DinerResult> = emptyList())

@Serializable data class BarcodeResp(val found: Boolean, val name: String? = null, val spec: String? = null, val brand: String? = null, val source: String? = null)
@Serializable data class VisionReq(val imageBase64: String, val mediaType: String)
@Serializable data class VisionCandidate(val name: String, val quantity: Double? = null, val unit: String? = null, val expiryText: String? = null, val confidence: String = "low")
@Serializable data class VisionResp(val candidates: List<VisionCandidate> = emptyList(), val uncertain: Boolean = true, val note: String? = null)

@Serializable data class ErrorBody(val error: String = "", val message: String = "")

// 請求內容
@Serializable
data class FoodPatch(
    val version: Int,
    val name: String,
    val quantity: Double,
    val unit: String,
    val location: String,
    val purchaseDate: String?,
    val expiryDate: String?,
    val note: String,
    val barcode: String?,
)
@Serializable data class DisposeReq(val action: String, val quantity: Double, val version: Int)
@Serializable data class ShoppingPatch(val version: Int, val status: String)
@Serializable data class RestoreReq(val confirm: Boolean)
@Serializable data class NameReq(val name: String)
@Serializable data class CodeReq(val code: String)
@Serializable data class InviteReq(val expiresInHours: Int, val maxUses: Int)
@Serializable data class UserIdReq(val userId: Long)
@Serializable data class LoginReq(val username: String, val password: String)
@Serializable data class RegisterReq(val username: String, val password: String, val displayName: String)
