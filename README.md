# Pixel Operator

オンデバイスの **Gemma 4**（LiteRT-LM）が、自然言語の指示どおりに Google Pixel を操作するエージェントアプリです。
画面をユーザー補助サービスで読み取り、モデルがツールを 1 つずつ呼び出して、タップ・入力・スクロールなどを行います。推論はすべて端末内で完結します。

## ダウンロード

[最新リリース](https://github.com/orokichi/pixel-operator/releases/latest) の `pixel-operator.apk` をインストールしてください。
同じ署名鍵でビルドしているため、新しいバージョンは上書きインストールできます。

- 対応: Google Pixel（Android 12 / API 31 以降、arm64）
- モデル: Gemma 4 E2B（約 2.6GB、推奨）または E4B（約 3.7GB、RAM 12GB 以上推奨）。初回セットアップでアプリ内ダウンロード
- サイドロードした場合、ユーザー補助を有効にする前に「アプリ情報 → 右上メニュー → 制限付き設定を許可」が必要なことがあります

## しくみ

```
画面スナップショット（番号付き UI 要素）→ Gemma 4 → ツール呼び出し → 実行 → 新しい画面を観察 → …
```

- ツール（各 0〜2 引数）: `read_screen` `tap(id)` `long_press(id)` `type_text(id, text)` `press_enter(id)` `scroll(direction)` `back` `home` `recents` `open_notifications` `open_app(name)` `wait(seconds)` `finish(summary)` `revise_plan(steps, reason)`
- LiteRT-LM のネイティブツール呼び出し（`OpenApiTool`、手動実行モード）。テキストで出力された呼び出しもフォールバックで解析
- 実行中のタスクは Android 16 のライブアップデート（`ProgressStyle` のプロモート通知）に表示: タスク名・考え・現在の操作・進行バー・停止ボタン。Android 15 以前は通常の通知
- ユーザーに見せる表示はすべて自然な日本語（例: 「Wi-Fi」をタップ）。関数名や JSON は表示しない
- 目標を達成すると自動で終了（各操作後の達成チェック + finish）
- プランモード: 先に手順を提案し、承諾 / 修正 / キャンセル。実行中は画面に合わせてプランを自動調整
- 高速化モード: 内蔵の操作スキル（Android 16/17 と Google アプリ、assets/skills）と近道で、画面をたどらずに速く操作
- ステップ上限・停止ボタン・送信/購入/削除の前の確認（通知の許可/拒否ボタンまたはアプリ内ダイアログ）
- すべて端末内で処理するため、パスワードなどの機密情報も読み取り・入力可能
- GPU バックエンドを優先し、失敗時は CPU に自動フォールバック

## 技術スタック

Kotlin · Jetpack Compose · Material 3 Expressive（`MaterialExpressiveTheme`、`MotionScheme.expressive()`、`MaterialShapes` とシェイプモーフィング、`LoadingIndicator`、接続型ボタングループ、`HorizontalFloatingToolbar`、Wavy プログレス）· ダイナミックカラー · Google Fonts（Google Sans Flex / Noto Sans JP）· LiteRT-LM `litertlm-android`

## ビルド

GitHub Actions（`.github/workflows/build.yml`）でビルドします。`v*` タグを push すると署名済み APK を GitHub Release に公開します。
署名鍵はリポジトリシークレット `SIGNING_KEYSTORE_B64` / `SIGNING_STORE_PASSWORD` に保存されています。
