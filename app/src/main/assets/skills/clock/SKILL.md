---
name: clock
description: 時計アプリのアラーム、タイマー、ストップウォッチ。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.deskclock
  shortcuts: alarm, timer, show_alarms, show_timers
---

- アラームは launch_shortcut alarm（value: 7:00 や 6時30分）で画面を開かずに設定できる。
- タイマーは launch_shortcut timer（value: 5分、90秒、1時間）ですぐ開始する。
- 設定できたら画面を探さずに finish する。
- 一覧の確認は show_alarms / show_timers。時計アプリ下部タブ: 「アラーム」「時計」「タイマー」「ストップウォッチ」「おやすみ時間」。
- アラームの追加は「+」（アラームを追加）、オン / オフは各行の Switch。
