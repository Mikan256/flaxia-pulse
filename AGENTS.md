# AGENTS.md — Flaxia Pulse

コーディングエージェント向けのリポジトリガイドです。作業前に必ず目を通してください。

## リポジトリの目的

Flaxia（<https://flaxia.app/>）の公開 REST API を利用する軽量 Android クライアントです。Kotlin + Jetpack Compose で実装し、単一モジュール `app` で構成します。MVP の対象は、タイムライン（Global / Following）、スレッドと返信、ログイン / ログアウト、テキスト投稿（200 文字以内）とテキスト返信、Fresh / Reload / Bookmark トグル、ユーザープロフィールとフォロー / フォロー解除、通知一覧です。

実装計画の詳細は [docs/PLAN.md](docs/PLAN.md) を参照してください。

## 並列開発の推進（サブエージェント活用）

独立した作業は積極的にサブエージェントへ並列委任し、調査（`explore` / `librarian`）も並列化します。衝突を構造で防ぐため、以下を必ず守ってください。

- **作業開始前に担当スライスと編集禁止パスを明記する。** 機能スライス外のファイルは編集しない。
- **共有ファイルは統合担当のみが編集する。** 対象: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`docs/**`、`AGENTS.md`、`.opencode/**`。
- **インターフェース（DTO・API 拡張シグネチャ・Repository・Route 名・文字列名）を先行して確定する。** 機能スライスはその契約に向けて互いに素なパスで並列実装する。
- **依存関係は `taskwrite` のタスクグラフで管理する。** 契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings）→ 検証・レビュー・QA の順に依存を定義する。
- **commit / push は統合担当のみ。** サブエージェントは commit / push せず、変更を作業ツリーに残して報告する。
- 詳細な所有権マップ、依頼テンプレート、タスクグラフ例は [docs/PARALLEL_DEVELOPMENT.md](docs/PARALLEL_DEVELOPMENT.md) を参照。

## 技術スタックとバージョン

| 項目 | バージョン / 内容 |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.5.0 |
| Gradle | 9.9.4（Gradle Wrapper） |
| Compose BOM | 2026.12.00（Material 3） |
| compileSdk / targetSdk | 37（compileSdkMinor 1）/ 37 |
| minSdk | 26 |
| OkHttp | 5.5.1 |
| kotlinx.serialization | 1.13.0 |
| Coil | 3.7.0 |
| UI アーキテクチャ | ViewModel + StateFlow（immutable な UiState） |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |

- 依存バージョンの正は `gradle/libs.versions.toml` です。新規依存は最小限にし、必ず `libs.versions.toml` に追加してください（編集は統合担当のみ）。
- Retrofit は使いません（OkHttp + kotlinx.serialization を直接利用）。
- DI フレームワーク（Hilt / Koin 等）は導入せず、`FlaxiaPulseApp` / 手動の `AppContainer` で組み立てます。
- `buildFeatures.buildConfig = true` で `BuildConfig.VERSION_NAME` を生成し、`User-Agent: FlaxiaPulse/<versionName>` に使用します。
- リリースビルドは R8 有効（`isMinifyEnabled = true`、`isShrinkResources = true`、`proguard-rules.pro`）。署名未設定のため unsigned APK が出力されます（約 1.9 MB）。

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
./gradlew assembleRelease     # リリース APK（R8 有効・署名なし）
./gradlew installDebug        # 接続端末へのインストール（任意）
```

## コード規約

- 言語は Kotlin、UI は Jetpack Compose + Material 3 で統一する。
- 画面は ViewModel + StateFlow で状態管理し、UI に公開する状態はイミュータブルな `data class`（`XxxUiState`）とする。Compose 側は `collectAsStateWithLifecycle()` で購読する。
- ネットワークは OkHttp + kotlinx.serialization（`Json { ignoreUnknownKeys = true; explicitNulls = false }` を基本）で行う。API レスポンス DTO と UI モデルは分離し、未知フィールドや欠損フィールドで落ちないようにデフォルト値を持たせる。
- 画像表示は Coil 3（`AsyncImage` / `SubcomposeAsyncImage`）を使う。
- パッケージ構成（機能スライス構成）:
  - `FlaxiaPulseApp.kt` / `MainActivity.kt` — `Application` + `AppContainer`、ディープリンク受信（統合担当）。
  - `data/api` — `FlaxiaApi.kt`（HTTP エンジン）、`Json.kt`（`FlaxiaJson` 設定・共有シリアライザ）、`ApiException.kt`、domain 別モデル（`PostModels.kt` / `UserModels.kt` / `NotificationModels.kt` / `AuthModels.kt`）、domain 別 API 拡張（`PostApi.kt` / `UserApi.kt` / `NotificationApi.kt` / `AuthApi.kt`）。エンドポイントは `FlaxiaApi.kt` 本体ではなく拡張ファイルに追加する。
  - `data/auth` — `Pkce.kt`、`AuthState.kt`、`CookieStore.kt`、`AuthManager.kt`。
  - `data/repository` — `AuthCall.kt`（`authedCall(authManager)`。`sessionVersion` と stale 401 ガードを集約）、`AuthRepository.kt`、`PostRepository.kt`、`UserRepository.kt`、`NotificationRepository.kt`。
  - `ui/<feature>` — 機能スライスごとに画面・`XxxViewModel.kt`・`XxxRoutes.kt`（`timeline` / `thread` / `profile` / `notifications` / `account`）を配置する。
  - `ui/components` — 共通コンポーネント（`Common.kt`、`PostCard.kt` 等）。
  - `ui/theme` — Material 3 テーマ（`Color.kt` / `Theme.kt` / `Type.kt`）。統合担当のみ編集。
  - `ui/navigation/FlaxiaNavHost.kt` — 統合担当が単独で編集する NavHost とボトムバー。各画面は feature-local な `*Routes.kt` のルート定義を利用する。
  - `util` — `MediaUrls.kt`（メディア URL 生成）、`TimeFormat.kt`（日時整形）、`PostText.kt`（テキスト検証などの純粋関数）。
  - `res/values` — 共通文字列は `strings.xml`、共通コンポーネントは `strings_components.xml`、機能固有は `strings_timeline.xml` / `strings_thread.xml` / `strings_profile.xml` / `strings_notifications.xml` / `strings_account.xml` に追加する。
- 1 画面につき 1 ViewModel を基本とし、ViewModel はリポジトリ経由でのみ API を呼ぶ。
- 認証必須の API 呼び出しは `repository/AuthCall.kt` の `authedCall` を経由させ、401 時のセッション失効処理（`sessionVersion` ガード）を各リポジトリに重複実装しない。
- ルート定義は feature-local な `XxxRoutes.kt` に置き、新規ルートは機能側の `*Routes.kt` に追加してから統合担当が `FlaxiaNavHost.kt` に接続する。
- 機能固有の文字列は各 feature の `strings_<feature>.xml` に追加し、共有ファイル `res/values/strings.xml` は統合担当のみが編集する。
- ユーザー向けのエラーメッセージ・ラベルは日本語を基本とする。
- 既存のスタイル（命名、インデント、末尾カンマ、Kotlin の慣用句）に合わせ、必要以上の抽象化や将来のためのレイヤーを追加しない。
- 機能追加・修正時は担当スライスと編集禁止パスを明記し、共有ファイル（上記の統合担当ファイル）を機能スライスから編集しない。詳細は [docs/PARALLEL_DEVELOPMENT.md](docs/PARALLEL_DEVELOPMENT.md) を参照。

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
  - アバター: `avatar_key` があれば `https://flaxia.app/api/images/{avatar_key}`、`null` なら `https://flaxia.app/api/images/default-avatar`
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
- 本リポジトリのドキュメント:
  - 実装計画: [docs/PLAN.md](docs/PLAN.md)
  - 並列開発ガイド: [docs/PARALLEL_DEVELOPMENT.md](docs/PARALLEL_DEVELOPMENT.md)
  - スクリーンショット: [`docs/screenshots/`](docs/screenshots/)
