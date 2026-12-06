---
name: chrome
description: Chrome でのウェブ検索と URL の表示。
metadata:
  version: 1.0.0
  platform: Android 16-17, Google Pixel
  locale: ja-JP
  packages: com.android.chrome
  shortcuts: chrome_search, open_url, web_search
---

- 検索は launch_shortcut chrome_search（value: 検索語）で結果ページを直接開く。URL は open_url。
- アドレスバー: 「検索するか URL を入力」（url_bar）。タップして type_text、press_enter で移動。
- 新しいタブ: 「タブを切り替える」の左の「+」または メニュー（その他のオプション、縦の3点）>「新しいタブ」。
- ページ内の文字は画面の Text として読める。長いページは scroll down で続きを読む。
- 検索結果の天気・時刻などは結果ページ上部のボックスにそのまま表示されることが多い。読めたら finish の answer に書く。
