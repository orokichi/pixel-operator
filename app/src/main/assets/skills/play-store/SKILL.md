---
name: play-store
description: Play ストアでのアプリ検索とインストール。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.android.vending
  shortcuts: play_search, play_app
---

- 検索は launch_shortcut play_search（value: アプリ名）で結果を直接開く。
- 結果のアプリをタップし「インストール」。有料アプリの購入は確認が出る。
- 手動の検索欄: 「アプリやゲームを検索」。更新は右上のアカウント アイコン >「アプリとデバイスの管理」。
