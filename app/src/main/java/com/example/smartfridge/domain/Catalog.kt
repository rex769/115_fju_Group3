package com.example.smartfridge.domain

/** 存放位置 */
enum class Loc(val code: String, val label: String) {
    COLD("COLD", "冷藏"), FROZEN("FROZEN", "冷凍"), ROOM("ROOM", "常溫");

    companion object {
        fun of(code: String?) = entries.firstOrNull { it.code == code } ?: COLD
    }
}

/** 計劃書指定的十種常用模板。suggestDays 只是輸入輔助，不代表適合所有產品的安全保存天數。 */
data class Template(val name: String, val unit: String, val loc: Loc, val suggestDays: Int)

val TEMPLATES = listOf(
    Template("牛奶", "瓶", Loc.COLD, 7),
    Template("雞蛋", "盒", Loc.COLD, 14),
    Template("豆腐", "盒", Loc.COLD, 3),
    Template("吐司", "條", Loc.ROOM, 4),
    Template("優格", "杯", Loc.COLD, 10),
    Template("起司", "包", Loc.COLD, 30),
    Template("雞肉", "盒", Loc.COLD, 2),
    Template("豬肉", "盒", Loc.COLD, 2),
    Template("青菜", "把", Loc.COLD, 5),
    Template("蘋果", "顆", Loc.COLD, 14),
)

val QUICK_DAYS = listOf(7, 30, 90, 180, 365)

/** 保存建議：食材放在 bad 位置時提醒改放 good。須依產品標示與開封狀態確認。 */
data class StorageTip(val keywords: List<String>, val bad: Set<Loc>, val good: Loc, val reason: String)

val STORAGE_TIPS = listOf(
    StorageTip(listOf("香蕉"), setOf(Loc.COLD), Loc.ROOM, "香蕉冷藏容易發黑（寒害），建議放在室溫陰涼通風處。"),
    StorageTip(listOf("馬鈴薯"), setOf(Loc.COLD), Loc.ROOM, "馬鈴薯冷藏會讓澱粉轉成糖，影響口感，請放常溫陰暗處。"),
    StorageTip(listOf("番茄"), setOf(Loc.COLD), Loc.ROOM, "未熟的番茄冷藏會變得軟爛沒味道，熟透前請常溫保存。"),
    StorageTip(listOf("洋蔥"), setOf(Loc.COLD), Loc.ROOM, "洋蔥在濕冷環境容易發芽發霉，請放常溫通風處。"),
    StorageTip(listOf("大蒜"), setOf(Loc.COLD), Loc.ROOM, "大蒜冷藏容易發芽，建議放常溫乾燥通風處。"),
    StorageTip(listOf("蜂蜜"), setOf(Loc.COLD), Loc.ROOM, "蜂蜜冷藏會結晶變硬，常溫密封即可。"),
    StorageTip(listOf("吐司", "麵包"), setOf(Loc.COLD), Loc.FROZEN, "冷藏會讓麵包變乾變硬，短期放常溫，長期請密封冷凍。"),
    StorageTip(listOf("牛奶", "鮮乳", "鮮奶", "優格", "優酪", "起司", "乳酪"), setOf(Loc.ROOM), Loc.COLD, "鮮乳製品放常溫容易變質，請依包裝標示冷藏。"),
    StorageTip(listOf("豆腐", "豆花"), setOf(Loc.ROOM), Loc.COLD, "豆腐容易腐敗，請冷藏並盡快食用。"),
    StorageTip(listOf("雞蛋", "蛋"), setOf(Loc.ROOM), Loc.COLD, "洗選蛋失去表面保護膜，建議冷藏保存。"),
    StorageTip(listOf("雞肉", "豬肉", "牛肉", "魚", "蝦", "肉"), setOf(Loc.ROOM), Loc.COLD, "生鮮肉品與海鮮不可放常溫，2 天內要吃請冷藏，否則冷凍。"),
    StorageTip(listOf("青菜", "菠菜", "高麗菜", "地瓜葉", "空心菜", "小白菜", "青江菜"), setOf(Loc.ROOM), Loc.COLD, "葉菜放常溫很快會枯萎，請用紙巾包好冷藏。"),
    StorageTip(listOf("冰淇淋", "冷凍水餃", "冷凍"), setOf(Loc.ROOM, Loc.COLD), Loc.FROZEN, "冷凍食品退冰後不宜再冷凍，請保持冷凍。"),
)

const val STORAGE_DISCLAIMER = "保存建議須依產品標示與實際開封狀態確認，選了模板不代表一定安全。"

fun storageTipFor(name: String, loc: Loc): StorageTip? =
    STORAGE_TIPS.firstOrNull { tip -> loc in tip.bad && tip.keywords.any { name.contains(it) } }
