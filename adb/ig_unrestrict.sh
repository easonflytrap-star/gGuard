#!/usr/bin/env bash
# ============================================================
#  解除 Instagram（與 IG 通知守門員）的省電／背景限制
#  需求：電腦已安裝 adb（Android SDK Platform-Tools），
#        手機已開啟「開發人員選項 → USB 偵錯」並用 USB 連上電腦
#  用法：chmod +x ig_unrestrict.sh && ./ig_unrestrict.sh
# ============================================================

echo "檢查裝置連線..."
adb devices
echo

for P in com.instagram.android com.instagram.lite com.igguard.app; do
  echo "===== $P ====="
  adb shell dumpsys deviceidle whitelist +"$P"          # 不受 Doze 深度休眠影響
  adb shell cmd appops set "$P" RUN_IN_BACKGROUND allow
  adb shell cmd appops set "$P" RUN_ANY_IN_BACKGROUND allow
  adb shell am set-standby-bucket "$P" active           # 放進最常用的待命分組
  echo
done

echo "===== 允許本 App 的受限設定，並直接授予通知存取權 ====="
adb shell cmd appops set com.igguard.app ACCESS_RESTRICTED_SETTINGS allow
adb shell cmd notification allow_listener com.igguard.app/com.igguard.app.IgListenerService
echo
echo "完成！沒安裝的套件出現錯誤訊息是正常的，可以忽略。"
