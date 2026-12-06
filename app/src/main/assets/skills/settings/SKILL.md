---
name: settings
description: 設定アプリの画面への近道と、Android 16/17 Pixel の主なメニューの場所。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.android.settings
  shortcuts: settings, wifi, bluetooth, display, dark_mode, night_light, sound, battery, location, apps, app_info, notifications_settings, storage, language, date_time, accessibility, security, privacy, about_phone, wallpaper, keyboard, data_usage, nfc, default_apps, developer
---

- 目的の画面は launch_shortcut で直接開く（例: wifi, bluetooth, display, dark_mode, battery, sound, apps, language）。
- 設定のトップ: 「ネットワークとインターネット」「接続済みのデバイス」「アプリ」「通知」「電池」「ストレージ」「着信音とバイブレーション」「ディスプレイとタップ」（旧「ディスプレイ」）「壁紙とスタイル」「ユーザー補助」「セキュリティとプライバシー」「位置情報」「システム」「デバイス情報」。
- 上部の「設定を検索」をタップし、キーワードを type_text して結果をタップすると速い。
- Wi-Fi: ネットワークとインターネット > インターネット。Bluetooth: 接続済みのデバイス > 接続の設定 > Bluetooth。
- ダークモード: ディスプレイとタップ > ダークモード（スイッチ）。画面消灯: ディスプレイとタップ > 画面消灯。
- 言語・日付と時刻・リセット: システム の中。
- 各アプリの情報（権限、通知、強制停止）: launch_shortcut app_info（value: アプリ名）。
