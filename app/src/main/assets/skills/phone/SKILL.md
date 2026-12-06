---
name: phone
description: 電話アプリ（Google 電話）と連絡帳。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.dialer, com.google.android.contacts
  shortcuts: dial, contacts
---

- 番号の入力は launch_shortcut dial（value: 電話番号）。ダイヤル画面に番号が入るだけで、発信はしない。
- 発信ボタン「発信」をタップする前に必ずユーザーの確認が出る。
- 電話アプリ下部タブ: 「ホーム」（お気に入りと履歴）「キーパッド」。連絡先は launch_shortcut contacts。
- 連絡先の検索: 上部の検索欄に名前を type_text。
