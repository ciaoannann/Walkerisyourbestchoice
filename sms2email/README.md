# 簡訊轉寄 Email (sms2email)

Android App：手機一收到 SMS，就把內容用 Email 寄到指定信箱。
適用 Android 7.0 以上（在 Android 10 / MIUI 12 的小米 9 上使用）。

## 安裝

把 `release/sms2email.apk` 傳到手機安裝（需允許「安裝未知來源應用程式」）。

## 設定

1. 開啟 App，允許「接收簡訊」權限。
2. 填入寄件帳號、密碼、收件信箱。Gmail 必須使用
   [應用程式密碼](https://myaccount.google.com/apppasswords)（需先開啟兩步驟驗證），不能用登入密碼。
3. 按「儲存並寄一封測試信」確認收得到。
4. 小米 / MIUI 另外要做三件事，App 內有按鈕可直接跳到設定頁：
   - 開啟「自動啟動」
   - 省電策略設為「無限制」
   - 權限中允許「通知類簡訊」（否則驗證碼簡訊不會交給第三方 App）

## 運作方式

- `SmsReceiver` 收到 `SMS_RECEIVED` 廣播後先把簡訊寫進佇列，再立刻嘗試寄出。
- 寄送失敗或沒有網路時，`SendJobService`（JobScheduler）會在網路恢復後自動重試。
- 寄信使用內建的精簡 SMTP 用戶端：465 埠走 SSL，其他埠走 STARTTLS，皆驗證伺服器憑證。
- 帳號密碼只存在 App 私有儲存空間，不會傳到 SMTP 伺服器以外的地方。

## 自行編譯

```bash
sudo apt install aapt dalvik-exchange zipalign apksigner
ANDROID_JAR=/path/to/android-29/android.jar ./build.sh
```

簽章金鑰預設放在 `~/.sms2email.keystore`（不在版本庫內）。換一把金鑰簽出來的 APK
無法直接覆蓋安裝，需要先移除舊版。
