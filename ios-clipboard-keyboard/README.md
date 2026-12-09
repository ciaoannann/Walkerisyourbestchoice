# 剪貼簿鍵盤（iOS）— 仿 Android Gboard 剪貼簿

## 一、Android Gboard 剪貼簿功能拆解（依截圖）

| 截圖位置 | 功能 | 說明 |
|---|---|---|
| 標題「← 剪貼簿」 | 返回 | 回到一般打字鍵盤 |
| 右上開關 | 啟用/停用剪貼簿 | 關閉後不再記錄新的複製內容 |
| 右上鉛筆 | 編輯模式 | 多選後可以刪除或置頂 |
| 「最近」區 | 自動記錄 | 每次複製的文字或圖片都會出現；**未置頂的項目約 1 小時後自動刪除** |
| 「已置頂」區 | 常用片段 | 長按卡片 → 置頂，永久保留。適合放客服常用回覆（例如「1. 定位服務關閉，2. 手機重開機…」） |
| 卡片 | 一鍵貼上 | 點一下就把整段文字插入輸入框 |
| 左側欄 | 鍵盤控制 | 全螢幕、單手模式、浮動鍵盤等，跟剪貼簿本身無關 |
| 上方建議列 | 剪貼簿建議 | 剛複製的內容會先出現在候選列，可以直接點選貼上 |

另外，從截圖看你很常在蝦皮賣家中心回覆買家，所以「已置頂」放常用回覆是最重要的功能。

## 二、iOS 的現況與限制

- **iOS 版 Gboard 沒有剪貼簿管理員**，Google 也沒有開放外掛，所以沒辦法替 iOS Gboard「加上」這個功能。
- iOS 本身只記得**最後一筆**複製的內容，沒有歷史紀錄。
- 自製鍵盤（Keyboard Extension）可以做到，但有幾個限制：
  1. 需要使用者開啟「**允許完整取用**」才能讀取剪貼簿。
  2. 鍵盤**不能在背景執行**，只有在鍵盤顯示的時候才能偵測新的複製內容。在其他 App 複製後，要等下次打開這個鍵盤才會記錄下來。如果在鍵盤沒顯示時連續複製好幾次，只會記到最後一次。
  3. 第三方鍵盤無法用在密碼欄位，也無法使用 iOS 內建的語音輸入。
  4. **自己重寫一套完整的注音／倉頡中文輸入法工程量很大**（要做字庫、選字、聯想）。

## 三、設計方案

**這個專案的做法：做一個「剪貼簿專用鍵盤」**，跟 Gboard 或內建注音並用。

```
打字（Gboard/注音） ──長按🌐──▶ 剪貼簿鍵盤 ──點卡片貼上──▶ 按🌐切回去
```

| Gboard 功能 | 本專案的做法 |
|---|---|
| 最近（1 小時過期） | 鍵盤顯示時每秒檢查 `UIPasteboard.changeCount`；保留時間可以選 1 小時、1 天、7 天或永久 |
| 已置頂 | 長按卡片切換置頂；也可以在主 App 直接輸入常用文字 |
| 開關 | 右上 Toggle，用來暫停記錄 |
| 鉛筆編輯 | 多選後置頂、取消置頂或刪除 |
| 點擊貼上 | `textDocumentProxy.insertText` |
| 編輯內容 | 在主 App 內，向右滑動 →「編輯」 |
| 底部列 | 🌐 切換鍵盤、空格、刪除、換行 |

資料存在 App Group 共用的 UserDefaults，主 App 和鍵盤會同步。

### 檔案結構

```
ios-clipboard-keyboard/
├── project.yml                       # XcodeGen 專案設定
├── Shared/ClipStore.swift            # 資料模型與儲存（App 與鍵盤共用）
├── Keyboard/
│   ├── KeyboardViewController.swift  # 鍵盤進入點、偵測剪貼簿
│   └── ClipboardKeyboardView.swift   # 仿 Gboard 的剪貼簿介面
└── App/
    ├── ClipKeyApp.swift
    └── ContentView.swift             # 安裝教學、管理置頂、設定
```

## 四、怎麼編譯安裝到 iPhone

需要一台 Mac 和 Xcode 15 以上。

1. `brew install xcodegen`
2. `cd ios-clipboard-keyboard && xcodegen generate`
3. 打開 `ClipKey.xcodeproj`
4. 兩個 target（ClipKey、ClipKeyboard）的 **Signing & Capabilities** 都選你的 Team。
5. 把 `com.example` 改成你自己的前綴，App Group `group.com.example.clipkey` 也要一起改。要改的地方有 `project.yml` 和 `ClipStore.swift` 裡的 `appGroup`。
6. 接上 iPhone，按下 Run。
7. 在 iPhone 上：設定 → 一般 → 鍵盤 → 鍵盤 → 新增鍵盤 → 剪貼簿鍵盤，然後點進去開啟「允許完整取用」。

> 用免費 Apple ID 簽署的 App 7 天後就要重新安裝；付費開發者帳號（每年 US$99）沒有這個限制，也能上架。

## 五、不寫程式的替代方案

- **iOS 內建「文字替代」**：在「設定 → 一般 → 鍵盤 → 文字替代」設定縮寫，例如輸入 `qq1` 就自動展開成整段常用回覆。這個方法在 Gboard 裡也能用，很適合固定的客服回覆。
- **App Store 上現成的剪貼簿鍵盤 App**：可以搜尋「clipboard keyboard」，有些 App 有類似的功能，但要留意它們的隱私政策，因為這類鍵盤能讀取你的剪貼簿內容。

## 六、之後可以加的功能

- 支援圖片（`UIPasteboard.image`），存到 App Group 的檔案夾
- 搜尋框，以及置頂分類（例如：出貨、退款、教學）
- 在剪貼簿面板上方加一排快速片段
- 長期目標：加上完整的注音鍵盤，變成一個獨立的輸入法
