---
name: google-search
description: Google アプリでのウェブ検索と天気などの調べもの。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.google.android.googlequicksearchbox
  shortcuts: web_search, chrome_search
---

- 調べものは launch_shortcut web_search（value: 検索語）で Google の検索結果を直接開く。ブラウザの指定があれば chrome_search。
- 天気は「明日 天気 地名」のように検索語に日付と場所を入れる。
- 結果の答え（天気、時刻、為替、計算）は上部のカードに出る。読めたらすぐ finish(summary, answer)。
