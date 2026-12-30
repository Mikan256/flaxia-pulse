# AGENTS.md — Flaxia Pulse

コーディングエージェント向けのリポジトリガイドです。作業前に必ず目を通してください。

## リポジトリの目的

Flaxia（<https://flaxia.app/>）の公開 REST API を利用する軽量 Android クライアントです。Kotlin + Jetpack Compose で実装し、単一モジュール `app` で構成します。MVP の対象は、タイムライン（Global / Following）、スレッドと返信、ログイン / ログアウト、テキスト投稿（200 文字以内）とテキスト返信、Fresh / Reload / Bookmark トグル、ユーザープロフィールとフォロー / フォロー解除、通知一覧です。

実装計画の詳細は [docs/PLAN.md](docs/PLAN.md) を参照してください。

## 技術スタックとバージョン

| 項目 | バージョン / 内容 |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.5.0 |
| Gradle | 9.9.4（Gradle Wrapper） |
| Compose BOM | 2026.12.00（Material 3） |
| compileSdk / targetSdk | 37 / 37 |
| minSdk | 26 |
| OkHttp | 5.5.1 |
| kotlinx.serialization | 1.13.0 |
| Coil | 3.7.0 |
| UI アーキテクチャ | ViewModel + StateFlow（immutable な UiState） |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |

- 依存バージョンの正は `gradle/libs.versions.toml` です。新規依存は最小限にし、必ず `libs.versions.toml` に追加してください。
- Retrofit は使いません（OkHttp + kotlinx.serialization を直接利用）。
- DI フレームワーク（Hilt / Koin 等）は導入せず、`FlaxiaPulseApp` / 手動の container で組み立てます。

## ビルド環境

- JDK 21 で Gradle を実行します。
- Android SDK: `export ANDROID_HOME=/home/mikan/Android/Sdk`
- `local.properties` に `sdk.dir` が設定されています。コミット禁止です。
- Gradle は必ずリポジトリ同梱の Wrapper（`./gradlew`）を使用してください。
- Android SDK Platform 37 / Build-Tools 37.0.0 が必要です。

## コマンド

```bash
export ANDROID_HOME=/home/mikan/Android/Sdk

./gradlew assembleDebug       # デバッグ APK のビルド
./gradlew testDebugUnitTest   # JVM 単体テスト
./gradlew lintDebug           # Android Lint
./gradlew installDebug        # 接続端末へのインストール（任意）
```

## コード規約

- 言語は Kotlin、UI は Jetpack Compose + Material 3 で統一する。
- 画面は ViewModel + StateFlow で状態管理し、UI に公開する状態はイミュータブルな `data class`（`XxxUiState`）とする。Compose 側は `collectAsStateWithLifecycle()` で購読する。
- ネットワークは OkHttp + kotlinx.serialization（`Json { ignoreUnknownKeys = true; explicitNulls = false }` を基本）で行う。API レスポンス DTO と UI モデルは分離し、未知フィールドや欠損フィールドで落ちないようにデフォルト値を持たせる。
- 画像表示は Coil 3（`AsyncImage` / `SubcomposeAsyncImage`）を使う。
- パッケージ構成:
  - `data/api` — OkHttp クライアントラッパー、DTO、API 例外・エラー変換
  - `data/auth` — PKCE、CookieJar / クッキー永続化、認証状態
  - `data/repository` — 投稿・ユーザー・通知・認証のリポジトリ
  - `ui/<feature>` — 画面（`XxxScreen.kt`）と `XxxViewModel.kt`
  - `ui/components` — 共通コンポーネント（投稿カード、アバター等）
  - `ui/navigation` — NavHost とルート定義
  - `util` — メディア URL 生成、日時整形、テキスト検証などの純粋関数
- 1 画面につき 1 ViewModel を基本とし、ViewModel はリポジトリ経由でのみ API を呼ぶ。
- ユーザー向けのエラーメッセージ・ラベルは日本語を基本とする。
- 既存のスタイル（命名、インデント、末尾カンマ、Kotlin の慣用句）に合わせ、必要以上の抽象化や将来のためのレイヤーを追加しない。

## API 不変条件（必ず守る）

### 認証

- ベース URL は `https://flaxia.app`、認証画面は `https://auth.flaxia.app`。
- **必ず PKCE 認証（`auth.flaxia.app` + システムブラウザ + ディープリンク）を使う。**
  - 認可 URL: `https://auth.flaxia.app/login?code_challenge=<S256>&state=<...>&return_uri=flaxia://auth/callback&lang=ja&theme=light|dark`（新規登録は任意で `mode=register`）
  - コールバック: `flaxia://auth/callback?code=...&state=...`
  - `state` を検証してから `POST /api/auth/flaxia/exchange` に `{code, verifier}` を送信 → `200 {"success":true}` + `Set-Cookie: session=...`
- 旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返す。**実装・フォールバックに使用しない。** 410 を受け取った場合はエラーを表示して PKCE フローへ誘導する。
- セッションは HttpOnly Cookie。OkHttp の `CookieJar` でアプリ専用領域に永続化する。ログアウトは `POST /api/auth/logout`。現在のユーザーは `GET /api/me`。
- Cookie、パスワード、PKCE の verifier、セッション情報などの秘匿情報をログ・クラッシュレポート・UI に出力しない。
- ディープリンクの `state` が欠損・不一致の場合、交換リクエストを送らない。
- ログインは Custom Tabs ではなく**システムブラウザ**（`Intent.ACTION_VIEW`）で開く（`flaxia://` への復帰互換性のため）。

### リクエスト / CSRF

- 全リクエストに `User-Agent: FlaxiaPulse/<versionName>` を付与する。
- `Origin` ヘッダは付与しない（OkHttp の素のリクエストで問題ない）。サーバーの CSRF ミドルウェアは `Origin` が許可リスト外の場合、または `Sec-Fetch-Site: cross-site` の場合に state-changing リクエストを拒否する。許可リストは `https://flaxia.app` とネイティブオリジン（`capacitor://localhost`、`https://localhost`、`tauri://localhost`）。
- 接続・読み取り・書き込みには妥当なタイムアウトを設定し、リクエストのキャンセル（コルーチンのキャンセル）を尊重する。

### ページネーション

- カーソル方式: `GET /api/posts?limit=20&cursor=<ISO8601 created_at>`。次ページはレスポンスの `next_cursor` をそのまま `cursor` に渡す（不透明値として扱う）。`next_cursor` が null / 空なら終端。`limit` の最大は 50。
- Global: `GET /api/posts`（返信を除く）。Following: `GET /api/posts?following=true`（**ログイン必須**、未ログインは 401）。ユーザー投稿: `GET /api/posts?username=<name>`。
- 追加読み込み時は ID で重複排除し、更新時はカーソルとリストをリセットする。

### 投稿・返信・トグル

- 投稿/返信のテキストは 1–200 文字。クライアント側でも検証し、文字数カウンターを表示する。ハッシュタグはサーバーが自動抽出する。
- 投稿作成: `POST /api/posts` `{text}` → `201 {id}`。
- 返信: `POST /api/posts/:id/replies/commit` `{replyId (クライアント生成 UUID), text, hashtags: []}` → `{reply}`。
- Fresh / Reload / Bookmark は**トグル**エンドポイント:
  - `POST /api/posts/:id/fresh` → `{freshed, is_freshed, fresh_count}`
  - `POST /api/posts/:id/reload` → `{reloaded, is_reloaded, reload_count}`
  - `POST /api/posts/:id/bookmark` → `{bookmarked, is_bookmarked, bookmark_count}`
  - レスポンスの `is_*` と件数で UI 状態を更新する。
- スレッド: `GET /api/posts/:id/thread` → `{root, replies}`。投稿詳細: `GET /api/posts/:id`。

### メディア URL

- URL を手組みせず、必ず共通ヘルパー（`util` のメディア URL 生成関数）を使う。
  - 画像: `https://flaxia.app/api/images/{r2_key}`（`attachments[].kind == "image"`）
  - アバター: `avatar_key` があれば `https://flaxia.app/api/images/{avatar_key}`、`null` なら `https://flaxia.app/api/default-avatar.png`
  - 音声: `/api/audio/...`、動画: `/api/video/...`、ドキュメント: `/api/documents/...`

### ユーザー / 通知 / エラー

- プロフィール: `GET /api/users/:username` → `{user: {...}}`。フォロー: `POST /api/users/:username/follow` → `{following: true, followers_count, following_count}`。解除: `DELETE /api/users/:username/follow` → `{following: false, ...}`。
- 通知: `GET /api/notifications` → `{notifications: [...], unread_count}` を **60 秒間隔**でポーリングする（通知に WebSocket はない）。一括既読: `POST /api/notifications/read-all`。
- エラーは `{"error":"message"}` 形式。HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 を型付き例外へ変換する。
  - 401: 認証切れとして扱い、ログインを促す（Following タブなど）。
  - 429: 連打を抑え、待機を促すメッセージを表示する。
  - 410: `authentication_moved`。PKCE フローへ誘導する。
- オフライン用のミューテーションキューや楽観的永続化は持たない。失敗時はエラー表示とリトライで対応する（トグルの楽観的更新は失敗時にロールバックする）。

## Android / Deep link

- `app/src/main/AndroidManifest.xml` の `MainActivity` に `flaxia://auth/callback` の intent-filter（`scheme=flaxia`、`host=auth`、`path=/callback`、`category.BROWSABLE`、`launchMode=singleTask`）を維持する。`onNewIntent` でもディープリンクを処理する。
- ディープリンク受信時は scheme / host / path と `code`・`state` の存在を検証する。
- `android:allowBackup="false"` を維持し、Cookie をバックアップ対象に含めない。
- テーマは Material 3（`ui/theme`）に従い、ダーク / ライト両対応を維持する。
- 文字列リソース・コンテンツ説明（`contentDescription`）を適切に設定し、アクセシビリティに配慮する。

## セキュリティ / コミット

- `local.properties`、keystore（`keystore*`、`*.jks`、`*.keystore`）、署名秘密鍵、`.env`、`.opencode/plans/` をコミットしない。
- `.opencode/opencode.jsonc` と `.opencode/tui.json` はコミット対象に含める。
- コミットは Conventional Commits（`feat:`, `fix:`, `docs:`, `chore:`, `refactor:`, `test:` など）を使用する。
- `git push` や `gh` コマンドによる GitHub 操作は人間の確認を経る（`.opencode/opencode.jsonc` で `ask`）。
- 他エージェントや人間が作成した無関係なファイルを削除・上書きしない。ステージングはパスを明示して行う（`git add -A` は避ける）。
- Gradle / Android のビルドファイルを変更する場合は、他エージェントとの同時編集に注意し、必要な変更に限定する。

## 参考ドキュメント（上流リポジトリ）

- 上流: <https://github.com/TeamFlaxia/flaxia>
- REST API: <https://github.com/TeamFlaxia/flaxia/blob/main/docs/developer/rest-api.md>
- API 概要: <https://github.com/TeamFlaxia/flaxia/blob/main/docs/api.md>
- Auth リダイレクト（ネイティブアプリ向け PKCE フロー）: <https://github.com/TeamFlaxia/flaxia/blob/main/docs/auth-redirect.md>
- Auth 権威移行: <https://github.com/TeamFlaxia/flaxia/blob/main/docs/auth-authority-transition.md>
- 本リポジトリの実装計画: [docs/PLAN.md](docs/PLAN.md)
