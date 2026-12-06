---
name: system-navigation
description: Android 16/17 の Pixel でのホーム、戻る、通知シェード、最近使ったアプリの操作。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.apps.nexuslauncher, com.android.systemui
  shortcuts: notifications, quick_settings, screenshot
---

- 操作はジェスチャーナビゲーションが前提。戻るは back、ホームは home、アプリ切り替えは recents を使う。
- アプリはホーム画面から探さず open_app か launch_shortcut で開く。
- 通知シェードは open_notifications。もう一度呼ぶか launch_shortcut quick_settings でクイック設定まで開く。
- スクリーンショットは launch_shortcut screenshot。
- 画面上部の時計・電池はステータスバー。下部の白い横線はナビゲーションハンドルで、タップしても何も起きない。
- ダイアログの「許可」「OK」「キャンセル」は画面下寄りに出る。
