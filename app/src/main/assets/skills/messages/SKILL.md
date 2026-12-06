---
name: messages
description: Google メッセージでの SMS / RCS の作成と閲覧。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.apps.messaging
  shortcuts: sms
---

- 新規作成は launch_shortcut sms（value: 電話番号）で宛先入りの画面を直接開く。名前しか分からなければ open_app メッセージ >「チャットを開始」で名前を入力。
- 入力欄: 「テキスト メッセージ」または「RCS メッセージ」。type_text のあと、送信ボタン「SMS を送信」/「送信」（確認が出る）。
- 会話一覧の項目をタップで開く。最新は一番下。
