---
name: gmail
description: Gmail でのメール作成、検索、閲覧。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.gm
  shortcuts: email
---

- 新規作成は launch_shortcut email（value: 宛先アドレス）で作成画面を直接開く。宛先が分からなければ open_app Gmail から「作成」。
- 作成画面: 「To」「件名」「メールを作成」欄。入力は type_text。送信は「送信」アイコン（確認が出る）。
- 検索: 上部の「メールを検索」をタップして type_text、press_enter。
- 一覧の各メールは送信者・件名・冒頭が1項目。タップで開く。未読は太字。
