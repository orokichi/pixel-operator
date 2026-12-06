---
name: calendar
description: Google カレンダーでの予定の確認と追加。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.calendar
  shortcuts: calendar, calendar_add
---

- 今日の予定は launch_shortcut calendar で今日の画面を直接開く。予定は Text として読める。
- 予定の追加は launch_shortcut calendar_add（value: 予定のタイトル）。編集画面で日時を確認し「保存」をタップ。
- 手動では右下の「作成」（+）>「予定」。表示切替は左上のメニュー >「スケジュール」「日」「週」「月」。
- 「今日」アイコンで今日に戻る。
