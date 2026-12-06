---
name: maps
description: Google マップでの場所検索と経路案内。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.apps.maps
  shortcuts: maps_search, navigate
---

- 場所の検索は launch_shortcut maps_search（value: 場所や「近くのカフェ」）。
- 経路案内の開始は launch_shortcut navigate（value: 目的地）。ナビがすぐ始まる。
- 画面: 上部「ここで検索」、結果カードに「経路」「開始」「保存」「共有」。所要時間は経路画面に「〇分」と出る。
- 結果のリストは下から引き上げるシート。続きは scroll up / down。
