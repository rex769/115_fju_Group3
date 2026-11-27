# 實作範圍與驗證紀錄

依計劃書第貳章「文件則記錄實際完成範圍、未完成項目與驗證結果，不預先填入測試通過率」整理。
以下結果均為 2026-11-27 實際執行所得。

- 實機：Samsung SM-G998B（Android 13，`adb connect 127.0.0.1:5555`，以 `adb reverse tcp:3000 tcp:3000` 連本機後端）
- 自動測試：後端 `cd server && npm test`（37 項全過）；App `./gradlew :app:testDebugUnitTest`（8 項全過）
- 狀態標記：**實機**＝在手機上操作確認；**測試**＝自動測試涵蓋；**部分**＝主要流程可用但有一段無法在現有環境驗證；**未完成**

## 一、九項功能

| 計劃書需求 | 實作位置 | 驗證 | 狀態 |
|---|---|---|---|
| （一）清單顯示名稱、數量、單位、位置、到期日；新增、修改、刪除 | `FridgeScreen.kt`、`FoodEditScreen.kt`、`server/src/routes/foods.js` | 手機新增牛奶後資料庫出現該筆；編輯、直接刪除 | 實機＋測試 |
| （一）冷藏／冷凍／常溫分類；依到期日或購買日排序、由近到遠／由遠到近 | `FridgeScreen.kt` | 手機切換分類與排序 | 實機 |
| （一）雙層標題列：冰箱名稱、模式切換／搜尋、新增、狀態統計 | `FridgeScreen.kt` `Hero` | 手機截圖 | 實機 |
| （一）燈號 0–2 紅、3–5 黃、>5 綠；已過期另標；未填為「期限待確認」；文字＋圖示 | `domain/Expiry.kt`、`StatusPill` | `DomainTest.expiryBoundaries`、跨月跨年日差測試 | 實機＋測試 |
| （二）欄位：名稱、數量、單位、購買日、位置、期限、備註；編輯帶入原值 | `FoodEditScreen.kt` | 點通知開啟編輯頁帶入豆花資料 | 實機 |
| （二）十種模板 | `domain/Catalog.kt` `TEMPLATES` | 手機套用「牛奶」模板 | 實機 |
| （二）期限可輸入日期或天數；7／30／90／180／365 快捷與滑桿；說明只是輸入工具 | `FoodEditScreen.kt` | 手機輸入 10 天 → 12/07 綠燈 | 實機 |
| （二）位置不適合時跳保存建議、可朗讀（使用者啟動） | `storageTipFor`、提醒視窗「朗讀」 | 牛奶改常溫跳出「建議放冷藏」 | 實機（朗讀見限制） |
| （二）語音口述先填表單；年份不明要求補充；確認後才儲存 | `domain/VoiceParser.kt` | 手機打字「milk 11/25」跳出「是哪一年？」；`DomainTest.voice*` | 實機＋測試（真語音見限制） |
| （三）條碼經後端查全聯小時達 API，帶入名稱規格；查無回手動；提醒確認包裝日期 | `server/src/routes/barcode.js`、`server/barcode/server.mjs`（組員原始碼） | 手機手動輸入 3017620422003 → 帶入 Nutella（Open Food Facts）；後端降級測試 | **部分**：全聯上游拒絕本機 Node 連線，見限制 |
| （三）拍照交給 AI，回傳候選，使用者確認；不確定不得自動入庫 | `server/src/routes/vision.js`、`FoodEditScreen.kt` | 手機從相簿選圖，實際經 gateway（gemini-3.8-flash-low）回傳候選並顯示「辨識不確定」；後端備援與解析測試 | 實機＋測試（gateway 不穩定見限制） |
| （四）手動新增；吃完詢問補貨；勾選已購買；移除；一鍵入庫預填表單 | `ShoppingScreen.kt`、`server/src/routes/shopping.js` | 手機吃完豆腐 → 詢問 → 加入採買 | 實機＋測試 |
| （四）重複品項提示；已購買與已入庫分開；重複送出不產生兩份庫存 | 同上、`idempotency.js` | `shopping.test.js` 去重、重複入庫只一份 | 測試 |
| （四）食譜缺料加入同一份採買清單 | `RecipeDetailScreen` | 手機「缺少的 1 樣加入採買」 | 實機 |
| （五）優先消耗紅／黃燈食材；顯示已備、缺少、步驟、即期食材；排除過期 | `domain/Recommend.kt`、`RecipeScreens.kt` | `DomainTest.recommendPrefersExpiringAndSkipsExpired`；手機食譜頁 | 實機＋測試 |
| （五）特性標籤須有依據；選擇用餐對象；限制衝突時顯示原因並改推 | `seed.sql` 標籤 basis、`DinerPicker`、安全檢查降級排序 | 奶奶（Warfarin）時菠菜料理排後並顯示大字卡 | 實機 |
| （五）朗讀步驟 | `RecipeDetailScreen` | 程式已實作；測試手機無語音引擎 | **部分**，見限制 |
| （六）已食用／已丟棄移入紀錄，含時間、數量、操作者；復原；再買；永久刪除二次確認；直接刪除不算處理 | `HistoryScreen`、`server/src/routes/history.js` | 手機復原豆腐（資料庫 IN_STOCK v3）；`foods.test.js` 部分處理與復原 | 實機＋測試 |
| （六）浪費率＝丟棄筆數÷處理筆數，分母為 0 顯示「尚無處理紀錄」 | `wasteRate`、`/stats/waste` | 手機 33% → 復原後 50%；`DomainTest.wasteRateByCount`、後端零筆測試 | 實機＋測試 |
| （七）一鍵切換高齡模式，字級約 1.35 倍、配合系統字級、按鈕 ≥48 dp、不裁切、設定存本機 | `ui/theme/Theme.kt`、`Prefs.kt` | 手機切換高齡模式，新版版面無裁切；重開 App 維持 | 實機 |
| （七）已食用、已丟棄、永久刪除採不同確認方式；拒絕麥克風仍可手動 | `FoodActionSheet`、`ConfirmDialog(requireAck)` | 手機操作三種確認；無語音辨識時提示改用文字框 | 實機 |
| （八）WorkManager 定期同步檢查；依家庭＋食材去重；點通知前往該食材 | `work/Workers.kt`、`work/Notifier.kt` | 手機收到「豆花：剩 1 天」，點擊開啟豆花編輯頁；同日不重複提醒 | 實機 |
| （八）鎖定畫面不揭露細節；說明不保證準時 | `Notifier`（VISIBILITY_PRIVATE＋publicVersion） | dumpsys 確認 public 版本只有「有食材需要優先處理」 | 實機 |
| （八）即期清單、食譜步驟、保存提醒朗讀，由使用者啟動，保留文字 | `Speaker.kt` | 測試手機無 TTS 引擎：按鈕隱藏並在「我的」說明原因 | **部分**，見限制 |
| （九）建立冰箱、有期限可撤銷的邀請碼、退出／移除後不得讀寫 | `FamilyScreen`、`households.js` | 手機產生邀請碼；`auth-households.test.js` 撤銷、過期、用完、移除後 403 | 實機＋測試 |
| （九）健康資料預設僅本人可見，照護者須授權 | `HealthScreen`、`health.js` | 手機授權女兒；`health-safety.test.js` 未授權 403 | 實機＋測試 |
| （九）以具體藥名／有效成分比對，類別名稱不比對；三種警示等級；大字卡含原因、適用對象、來源、更新日期、朗讀；未命中不代表無風險 | `safety.js`、`seed.sql`、`WarningCard` | Warfarin＋菠菜大字卡；成對測試：simvastatin＋葡萄柚有、pravastatin＋葡萄柚無、文旦無、CKD＋楊桃疾病限制、「降血壓藥」無法辨識 | 實機＋測試 |

## 二、系統操作與資料同步

| 計劃書需求 | 驗證 | 狀態 |
|---|---|---|
| 登入、邀請碼加入，後端每次檢查成員資格，不信任 household_id | `auth-households.test.js` 跨家庭越權 403 | 測試 |
| 表單檢查名稱、正數數量、單位、位置、日期；手動輸入永遠保留 | App 驗證訊息；`foods.test.js` validation_error | 實機＋測試 |
| 部分食用扣數量；復原檢查後續修改；再買不沿用舊到期日 | `foods.test.js` restore_needs_confirm | 測試 |
| Room 快取、SharedPreferences 偏好；version 樂觀鎖；操作識別碼去重 | 手機版本衝突跳出「資料已被更新」；`foods.test.js` 兩裝置衝突、冪等 | 實機＋測試 |
| 離線顯示快取與最後同步時間；修改標示待同步，恢復後由伺服器確認，不重複 | 手機停後端新增蘋果 → 待同步 → 恢復後資料庫只有 1 筆 | 實機 |
| 藥食規則版本可辨識；離線不得顯示為已完成安全檢查 | 食譜詳細頁顯示規則版本；離線顯示「無法完成安全檢查」 | 實機 |

## 三、情境腳本

| 情境 | 結果 |
|---|---|
| 一：建立家庭冰箱、邀請、條碼入庫、其他成員看到同一筆 | 建立家庭、邀請碼、女兒新增的豆花同步到奶奶手機：實機。條碼部分只驗證到 Open Food Facts 降級（全聯見限制） |
| 二：即期提醒、優先使用豆腐的食譜、缺料加入採買 | 實機 |
| 三：Warfarin 與深綠色蔬菜提醒（非禁食）；腎臟病＋楊桃為疾病風險 | 實機＋測試 |
| 四：標記已食用詢問補貨、誤丟棄復原、一鍵入庫、同時修改提示 | 實機＋測試 |

## 四、未完成與無法在現有環境驗證的項目

1. **全聯小時達條碼查詢**：組員的 `server/barcode/server.mjs` 已整合為內部服務，自我檢查 `node server.mjs test` 通過；但全聯上游對本機所有 Node 連線回 403（同一請求用 curl 可成功），因此本機無法取得全聯資料，只會落到 Open Food Facts 或手動輸入。本組不繞過其防護機制。需在組員可正常連線的機器部署，並將 `PXGO_BARCODE_URL` 指向該服務（例如生效後的 `https://pxmart-api.whl.tw/barcode/{code}`，目前 DNS 尚未解析）。
2. **相機掃碼**：Google 條碼掃描畫面可在手機開啟，但測試手機沒有相機，無法實際掃描。
3. **真正的語音辨識與文字轉語音**：測試手機沒有語音辨識服務與中文 TTS 引擎，只驗證了降級流程；需在安裝 Google 語音服務的手機上確認。
4. **AI 辨識穩定度**：組員的 AI gateway 部分上游帳號被 Google 以違反服務條款停權，實測約半數呼叫回 403；成功時約 4–11 秒。antigravity 端點無法關閉思考，使用最低的 `-low` 檔位。
5. **畫面技術**：計劃書寫 Activity／Fragment／XML，經組內決定維持 Jetpack Compose（單一 Activity）。
6. **藥食規則**為示範資料，正式使用前須經醫藥專業審閱；未建立重量浪費率（計劃書列為未來工作）。
