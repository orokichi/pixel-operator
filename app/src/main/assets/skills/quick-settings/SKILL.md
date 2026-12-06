---
name: quick-settings
description: クイック設定（Android 16/17 Pixel）のタイルでのオン / オフ切り替え。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.android.systemui
  shortcuts: quick_settings, flashlight, internet_panel, bluetooth, airplane, dark_mode, dnd, hotspot, battery_saver, location
---

- 懐中電灯（ライト）は launch_shortcut flashlight（value: on / off）で画面を開かずに切り替えられる。
- クイック設定は launch_shortcut quick_settings で一度に全開。タイルは Switch や Button で、ラベルは「インターネット」「Bluetooth」「ライト」「ダークモード」「機内モード」「自動回転」「おやすみ時間」「サイレント モード」（Android 15 以降は「モード」）「アクセス ポイント」「画面録画」「位置情報」「バッテリー セーバー」など。
- タイルが見つからなければ左右に scroll して次のページを見る。
- Wi-Fi はアプリから直接オン / オフできない。launch_shortcut internet_panel でパネルを開き、Wi-Fi のスイッチをタップする。
- タイルを長押しすると、その設定画面が開く。
