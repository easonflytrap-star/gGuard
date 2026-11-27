# IG 通知守門員（IgGuard）

讓 Android 手機上的 Instagram 通知與 IG 語音／視訊來電「一定跳得出來」。

## 它做了什麼

1. **監聽 IG 通知**：用 Android 的「通知存取權」看到 IG 發出的每一則通知。
2. **強制跳出**：如果 IG 原本的通知不會彈出（被降成靜音、被系統壓掉、被勿擾擋住），就用本 App 的高優先頻道重新發一次。點下去一樣進 IG 對應的聊天室，「回覆」按鈕也保留。
3. **IG 來電強制響鈴**：偵測到 IG 來電時，用手機鈴聲**持續響**（最多 60 秒），鎖屏時也會亮起全螢幕來電畫面。對方掛斷或你在 IG 接起後，自動停止。
4. **設定檢查頁**：打開 App 就是一張檢查表，一鍵跳到每個要改的系統設定，並依手機品牌（三星、小米、OPPO、vivo、ASUS…）給提示。
5. **ADB 腳本**（`adb/` 資料夾）：從電腦直接把 IG 加入系統的省電白名單，這是「收不到」最有效的解法。

本 App **沒有網路權限**，通知內容不會離開你的手機。

## 先講清楚：程式能做到與做不到的

「IG 通知收不到」有兩種：

| 情況 | 原因 | 誰能解決 |
|---|---|---|
| IG 有收到，但沒跳出／沒聲音 | IG 通知類別被設成靜音、勿擾、手機降級 | ✅ 本 App 會強制補發 |
| IG 根本沒收到推播 | 系統省電把 IG 在背景殺掉了 | ⚠️ 任何 App 都無法替 IG 收推播，要靠第 ② 步設定或 ADB 腳本解除限制 |

App 的「④ 狀態」會顯示**上次收到 IG 通知的時間**。如果有人傳訊息給你但這個時間沒更新，就是第二種情況。

## 安裝步驟

### 1. 編譯 APK（需要電腦）

1. 安裝 [Android Studio](https://developer.android.com/studio)。
2. 打開 Android Studio → **Open** → 選這個 `IgGuard` 資料夾，等它同步完（第一次會下載一些東西）。
3. 手機用 USB 接上電腦（先開「開發人員選項 → USB 偵錯」），按上方綠色 ▶ **Run**，就會直接裝到手機上。

   或是用命令列：`./gradlew assembleDebug`（Windows 用 `gradlew.bat assembleDebug`），APK 會在 `app/build/outputs/apk/debug/app-debug.apk`，傳到手機安裝即可。

### 2. 第一次打開 App

照檢查表把 ❌ 全部變成 ✅：

- **通知存取權**：一定要開。
  Android 13 以上如果開關是灰色的、跳出「受限設定」：到「設定 → 應用程式 → IG 通知守門員 → 右上角 ⋮ → 允許受限設定」，再回來開。（或直接跑下面的 ADB 腳本，它會自動授予。）
- **允許本 App 發通知**、**來電可全螢幕顯示**、**本 App 不被省電關掉**：都按下去允許。
- 第 ② 區塊的每一項都點進去檢查一遍（尤其是 IG 電池設為「不受限制」）。
- 按「**測試訊息**」和「**測試來電**」確認會跳出、會響。

### 3. （強烈建議）執行 ADB 腳本

需要電腦裝 [Platform-Tools](https://developer.android.com/tools/releases/platform-tools)（裡面有 `adb`），手機開 USB 偵錯並接上電腦。

- Windows：雙擊 `adb/ig_unrestrict.bat`
- macOS／Linux：`chmod +x adb/ig_unrestrict.sh && ./adb/ig_unrestrict.sh`

腳本會：

- 把 IG 和本 App 加入 **Doze 省電白名單**（手機休眠時也能收推播）
- 允許它們在背景執行
- 把它們放進「常用」待命分組
- 直接授予本 App 通知存取權

想還原的話：

```
adb shell dumpsys deviceidle whitelist -com.instagram.android
adb shell dumpsys deviceidle whitelist -com.igguard.app
```

> 小米、OPPO、vivo 等品牌還有自家的「自動啟動」開關，ADB 改不到，請照 App 裡的品牌提示手動打開。

## 選項

- **每則 IG 通知都補發**：預設關閉，只有 IG 原通知不會跳出時才補發（避免一則訊息跳兩次）。如果你的手機狀況特殊、還是常漏，可以打開。
- **勿擾模式也要響**：到本 App 的「IG 來電」頻道打開「覆寫勿擾」，IG 來電在勿擾時也會響。

## 小提醒

- 不要用「清除全部」或清理 App 把 IG 從背景殺掉，被強制停止的 App 在你重新打開前都收不到推播。
- IG App 內也要檢查：個人檔案 → ☰ → 通知，確認沒有開「全部暫停」。
- 本專案需要 Android 9 以上。

## 檔案結構

```
app/src/main/java/com/igguard/app/
├── IgListenerService.java   核心：監聽 IG 通知、判斷要不要補發
├── Notifier.java            建立通知頻道、發出強制通知／來電響鈴
├── CallAlertActivity.java   全螢幕來電畫面
├── MainActivity.java        設定檢查頁
├── Ig.java                  解析 IG 通知內容、判斷是否為來電
├── Prefs.java               設定與統計
└── ActionReceiver.java      通知上的「靜音」按鈕
adb/
├── ig_unrestrict.bat        Windows 腳本
└── ig_unrestrict.sh         macOS / Linux 腳本
```
