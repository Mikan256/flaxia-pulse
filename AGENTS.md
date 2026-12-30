# AGENTS.md — Flaxia Pulse

コーディングエージェント向けのリポジトリガイドです。作業前に必ず目を通してください。

## リポジトリの目的

Flaxia（<https://flaxia.app/>）の公開 REST API を利用する軽量 Android クライアントです。Kotlin + Jetpack Compose で実装し、単一モジュール `app` で構成します。MVP に加えて拡張フェーズまで実装済みです。対象は、タイムライン（Global / Following）、スレッドと返信、ログイン / ログアウト、テキスト投稿（200 文字以内）とテキスト返信、メディア添付（投稿最大 4 件 / 各 25MB、返信 1 件）、投稿の編集 / 削除、Fresh / Reload / Bookmark トグル、絵文字リアクション（プリセット 16 種）、アンケート投票（単一選択）、ユーザープロフィールとフォロー / フォロー解除、プロフィール編集（表示名 / 自己紹介）とアバター更新、検索（投稿 / ユーザー / タグ / ゲーム）、ブックマーク / Fresh 一覧、アーケード / ゲームプレイヤー（WebView）、通知一覧、バックグラウンドのローカル通知（WorkManager 15 分間隔）です。Flaxia Mail（E2EE Vault のパスワード由来 KEK が必要なためスキップ）、DM（上流で削除済み）、FCM による真のプッシュ通知は未実装です（プッシュは WorkManager ポーリングで代替）。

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
| WorkManager | 2.12.0（`work-runtime-ktx`。15 分間隔のローカル通知ポーリング。FCM なし） |
| UI アーキテクチャ | ViewModel + StateFlow（immutable な UiState） |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |

- 依存バージョンの正は `gradle/libs.versions.toml` です。新規依存は最小限にし、必ず `libs.versions.toml` に追加してください（編集は統合担当のみ）。
- Retrofit は使いません（OkHttp + kotlinx.serialization を直接利用）。
- DI フレームワーク（Hilt / Koin 等）は導入せず、`FlaxiaPulseApp` / 手動の `AppContainer` で組み立てます。
- `buildFeatures.buildConfig = true` で `BuildConfig.VERSION_NAME` を生成し、`User-Agent: FlaxiaPulse/<versionName>` に使用します。
- リリースビルドは R8 有効（`isMinifyEnabled = true`、`isShrinkResources = true`、`proguard-rules.pro`）。署名未設定のため unsigned APK が出力されます。
- WorkManager はバックグラウンド通知ポーリング専用に使用し、Firebase / FCM は導入しません。Retrofit / Hilt / Koin / Room も使いません。
- 権限は `INTERNET` と `POST_NOTIFICATIONS`（Android 13 以降で通知有効化時に実行時要求）のみです。ファイル選択はシステムピッカーを使い、ストレージ権限は要求しません。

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
  - `FlaxiaPulseApp.kt` / `MainActivity.kt` — `Application` + `AppContainer`、ディープリンク受信、通知タップ（`EXTRA_OPEN_NOTIFICATIONS`）処理（統合担当）。
  - `data/api` — `FlaxiaApi.kt`（HTTP エンジン）、`Json.kt`（`FlaxiaJson` 設定・共有シリアライザ `HashtagsSerializer`）、`ApiException.kt`、domain 別モデル（`PostModels.kt` / `UserModels.kt` / `NotificationModels.kt` / `AuthModels.kt` / `GameModels.kt` / `SearchModels.kt`）、domain 別 API 拡張（`PostApi.kt` / `UserApi.kt` / `NotificationApi.kt` / `AuthApi.kt` / `GameApi.kt` / `SearchApi.kt`）。エンドポイントは `FlaxiaApi.kt` 本体ではなく拡張ファイルに追加する。
  - `data/auth` — `Pkce.kt`、`AuthState.kt`、`CookieStore.kt`、`AuthManager.kt`。
  - `data/repository` — `AuthCall.kt`（`authedCall(authManager)`。`sessionVersion` と stale 401 ガードを集約）、`AuthRepository.kt`、`PostRepository.kt`、`UserRepository.kt`、`NotificationRepository.kt`、`GameRepository.kt`、`SearchRepository.kt`。
  - `ui/<feature>` — 機能スライスごとに画面・`XxxViewModel.kt`・`XxxRoutes.kt` を配置する（`timeline` / `thread` / `profile` / `notifications` / `account`（`ProfileEditScreen` / `ProfileEditViewModel` 含む）/ `arcade`（`GamePlayerScreen` 含む）/ `search` / `saved`）。
  - ルート定義 — `TimelineRoutes`（`timeline`）、`ThreadRoutes`（`thread/{postId}`）、`ProfileRoutes`（`profile/{username}`）、`NotificationsRoutes`（`notifications`）、`AccountRoutes`（`account` / `PROFILE_EDIT_ROUTE = "account/edit"`）、`ArcadeRoutes`（`arcade` / `game/{postId}`）、`SearchRoutes`（`search`）、`SavedRoutes`（`saved`）。
  - `ui/components` — 共通コンポーネント（`Common.kt`、`PostCard.kt` の編集 / 削除メニュー・リアクション・投票・ゲームサムネイル等）。
  - `ui/theme` — Material 3 テーマ（`Color.kt` / `Theme.kt` / `Type.kt`）。統合担当のみ編集。
  - `ui/navigation/FlaxiaNavHost.kt` — 統合担当が単独で編集する NavHost と 4 タブボトムバー（ホーム / アーケード / 通知 / アカウント）。各画面は feature-local な `*Routes.kt` のルート定義を利用する。
  - `work` — `NotificationPollScheduler.kt`（一意 work 名 `flaxia_notification_poll`、15 分間隔 CONNECTED、チャンネル `flaxia_notifications`、有効化・最終確認時刻の `SharedPreferences`）、`NotificationPollWorker.kt`（通知取得とローカル通知、ID 1001、小アイコン `ic_stat_notification`、extra `open_notifications=true`）。通知スライス所有。
  - `util` — `MediaUrls.kt`（メディア URL 生成: `attachmentUrl` / `avatarUrl` / `headerUrl` / `thumbnailUrl` / `imageUrl` / `legacyGifUrl`）、`TimeFormat.kt`（日時整形）、`PostText.kt`（テキスト検証などの純粋関数）、`BoundedRead.kt`（`InputStream.readBytesBounded(maxBytes)` による上限付き読み込み）。
  - `res/values` — 共通文字列は `strings.xml`（`nav_home` / `nav_arcade` / `nav_notifications` / `nav_account` 等）、共通コンポーネントは `strings_components.xml`、機能固有は `strings_timeline.xml` / `strings_thread.xml` / `strings_profile.xml` / `strings_notifications.xml` / `strings_account.xml` / `strings_arcade.xml` / `strings_search.xml` / `strings_saved.xml` に追加する。
  - `res/drawable` — `ic_arcade.xml` / `ic_attach.xml` / `ic_stat_notification.xml` などのベクターアイコン。
- 1 画面につき 1 ViewModel を基本とし、ViewModel はリポジトリ経由でのみ API を呼ぶ。
- 認証必須の API 呼び出しは `repository/AuthCall.kt` の `authedCall` を経由させ、401 時のセッション失効処理（`sessionVersion` ガード）を各リポジトリに重複実装しない。
- ルート定義は feature-local な `XxxRoutes.kt` に置き、新規ルートは機能側の `*Routes.kt` に追加してから統合担当が `FlaxiaNavHost.kt` に接続する。
- 機能固有の文字列は各 feature の `strings_<feature>.xml` に追加し、共有ファイル `res/values/strings.xml` は統合担当のみが編集する。
- 通知のバックグラウンド処理は `work` パッケージ（`NotificationPollScheduler` / `NotificationPollWorker`）に集約し、UI から直接 WorkManager を呼び出さない。通知タップの extra 名・チャンネル ID・work 名は `NotificationPollScheduler` の定数を使う。
- ゲームプレイヤーは `GamePlayerScreen` の WebView に限定し、`https://sandbox.flaxia.app/game-loader/player?post=<postId>` 以外の任意 URL を読み込まない（`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` 以外は外部ブラウザへ委譲、`allowFileAccess = false`、破棄時に `destroy()`）。
- 添付ファイルは Android のシステムピッカー（`ActivityResultContracts`）で選択し、MIME タイプと拡張子から種類を判定する。ファイル読み込みは `Dispatchers.IO` で行い、件数 / サイズ上限を ViewModel で検証する。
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
- 保存一覧（`GET /api/bookmarks` / `GET /api/freshs`）とタグ投稿（`GET /api/tags/:tag/posts`）は **camelCase** の `nextCursor` をそのまま `cursor` に渡す（null / 空で終端）。画面ごとにタブ切替時にリストとカーソルをリセットする。
- アーケード（`GET /api/games?shuffle=true&limit=20&offset=<offset>&token=<token>`）は `offset` と `token` を次回に渡し、`hasMore` が false なら終端。レスポンスは camelCase の `ArcadeGamePage(games, hasMore, token, offset)`。取得結果は `postId`（空なら `id`）で重複排除して連結する。

### 投稿・返信・トグル

- 投稿/返信のテキストは 1–200 文字。クライアント側でも検証し、文字数カウンターを表示する。ハッシュタグはサーバーが自動抽出する。
- 投稿作成: `POST /api/posts` `{text}` → `201 {id}`（添付なしのとき）。
- 返信: `POST /api/posts/:id/replies/commit` `{replyId (クライアント生成 UUID), text, hashtags: [], gifKey?}` → `{reply}`（添付なし / 添付あり共通。`gifKey` は添付時のみ）。
- Fresh / Reload / Bookmark は**トグル**エンドポイント:
  - `POST /api/posts/:id/fresh` → `{freshed, is_freshed, fresh_count}`
  - `POST /api/posts/:id/reload` → `{reloaded, is_reloaded, reload_count}`
  - `POST /api/posts/:id/bookmark` → `{bookmarked, is_bookmarked, bookmark_count}`
  - レスポンスの `is_*` と件数で UI 状態を更新する。
- スレッド: `GET /api/posts/:id/thread` → `{root, replies}`。投稿詳細: `GET /api/posts/:id`。

### メディアアップロード

- 投稿添付は **prepare → PUT → commit** の順で行う。
  - `POST /api/posts/prepare` `{files: [{filename, contentType?}]}` → `{postId, uploads: [{key, uploadUrl, kind}]}`
  - `PUT uploadUrl` に生バイナリ + `Content-Type` で送信。`uploadUrl` はレスポンスの値をそのまま使い、`https://flaxia.app` を基準に解決する（絶対 URL も可）。各リクエストに `User-Agent` を付与する。
  - `POST /api/posts/commit` `{postId, text, attachments: [{key, kind}]}` → `{post}`。**添付入力は `key` であり `r2_key` ではない。**
- 返信添付は `POST /api/posts/:id/replies/prepare {filename, contentType?}` → `{replyId, gifUploadUrl, gifKey}` → `PUT gifUploadUrl`（生バイナリ + `Content-Type`）→ `POST /api/posts/:id/replies/commit {replyId, text, hashtags: [], gifKey}` の順。返信の添付は 1 件。
- アバターは `POST /api/users/me/avatar` に生バイナリ + `Content-Type` で送信（≤5MB、`image/jpeg` / `image/png` / `image/gif` / `image/webp`）→ `{success, avatar_key?}`。
- クライアント上限は投稿 4 件 / 各 25MB、返信 1 件 / 25MB（Flaxia+ の 12 件 / 128MB 判定は行わない）。画像・音声・動画・PDF のみ添付可。上限超過・読み込み失敗・不正な種類は送信前にエラー表示する。
- 添付・アバターの読み込みは `util/BoundedRead.kt` の `InputStream.readBytesBounded(maxBytes)` で行い、上限（25MB / アバター 5MB）+ 1 バイトで打ち切って上限超過を検出する。
- 添付バイナリをログに出力しない。

### 編集 / 削除

- 投稿編集: `PUT /api/posts/:id {text}` → `{post}`（本文のみ。添付は保持される）。UI は PostCard のオーバーフローメニュー（編集 / 削除）から開く編集ダイアログで、Timeline / Thread / Profile / Search / Saved の各画面に実装する。
- 投稿削除: `DELETE /api/posts/:id`（自分の投稿のみ）。削除前に確認ダイアログを表示し、成功後は一覧から除去（スレッドでは前画面へ戻る）。
- 自分の投稿判定はログイン中ユーザーの `username` と投稿の `username` の一致で行う。未ログイン時はログインを促す。

### ブックマーク / Fresh 一覧

- 認証必須（`authedCall` 経由）。`GET /api/bookmarks?limit=20&cursor=...` と `GET /api/freshs?limit=20&cursor=...` → `{posts, nextCursor}`（**camelCase** の `nextCursor`）。
- レスポンスは `SavedPostsPage(posts, nextCursor)`。タブ切替（ブックマーク / Fresh）でリストとカーソルをリセットし、`limit` は最大 50、追加読み込み時は ID で重複排除する。

### 検索

- `GET /api/search/v2?q=<query>&tab=posts|users|games&limit=20` → `{query, tab, posts: Post[], users: User[], games: Post[], took_ms}`。`games` は `Post` 配列。画面は投稿 / ユーザー / タグ / ゲームの 4 タブで、投稿・ユーザー・ゲームはこのエンドポイントを使う。
- タグ: `GET /api/tags/:tag/posts?limit=20&cursor=...` → `{tag, posts, nextCursor}`（camelCase）。入力の先頭 `#` は除去して送信し、`nextCursor` でカーソルページネーションする。

### リアクション / アンケート

- リアクション: 投稿 DTO の `reactions: List<ReactionSummary(emoji, count, reacted, stamp_url)>`。`POST /api/posts/:id/reactions {emoji}` → `{emoji, reacted, reactions}`（**トグル**）。レスポンスの `emoji` / `reacted` / `reactions` で該当投稿の `reactions` を更新する。
- リアクションのプリセットは 16 種の絵文字（`PostCard` の `PresetReactions`）のみ送信可能。`stamp_url` はカスタムスタンプ画像の表示用で、送信はしない。
- アンケート: 投稿 DTO の `poll: Poll?`（`id`, `question`, `multipleChoice`, `endsAt`, `imageKey`, `options: [PollOption(id, poll_id, label, votes_count)]`, `userVote`, `expired`）。Poll / PollOption のフィールド名は **camelCase（`poll_id` / `votes_count` のみ snake_case）**。
- 投票: `POST /api/polls/:pollId/vote {optionId}` → `{options, userVote}`。**単一の `optionId`** を送信する単一選択（期限前は投票先を変更できる）。`expired == true` または未ログイン時は投票不可。レスポンスの `options` / `userVote` で表示を更新する。

### アーケード / ゲームプレイヤー

- 一覧: `GET /api/games?shuffle=true&limit=20&offset=<offset>&token=<token>`（`GameApi.kt` の `getGames`。必要に応じて `cursor` も渡せる）→ `ArcadeGamePage(games, hasMore, token, offset)`（camelCase）。`postId` で重複排除。
- ゲーム投稿判定は `Post.payloadKey` または `Post.swfKey` が存在する投稿。PostCard にサムネイル（`MediaUrls.thumbnailUrl(post.thumbnailKey)`）と「ゲームをプレイ」ボタンを表示し、`ArcadeRoutes.game(postId)` へ遷移する。
- ゲームプレイヤー URL: `https://sandbox.flaxia.app/game-loader/player?post=<postId>`。**公開ゲーム投稿の `postId` のみを渡し、非公開 / 未公開投稿を読み込まない。**
- WebView 設定: JavaScript / DOM Storage / database / wide viewport 有効、`allowFileAccess = false`、ズーム無効、`mixedContentMode = MIXED_CONTENT_COMPATIBILITY_MODE`、`WebChromeClient` でフルスクリーンカスタムビューを処理。`shouldOverrideUrlLoading` で `sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` 以外のホストは外部ブラウザ（`Intent.ACTION_VIEW`）へ委譲し、アプリ内で任意 URL を開かない。画面破棄時に `stopLoading` / `about:blank` / `destroy` する。
- ゲームプレイヤーはアプリのセッション Cookie を使用しない独立したサンドボックスオリジンのローダー。`Origin` 偽装やファイルアクセスを許可しない。

### バックグラウンド通知

- 実装は `work/NotificationPollScheduler.kt` と `work/NotificationPollWorker.kt`。WorkManager `PeriodicWorkRequestBuilder` で **15 分間隔**（`NetworkType.CONNECTED`）の一意な周期 work（`UNIQUE_WORK_NAME = "flaxia_notification_poll"`、`ExistingPeriodicWorkPolicy.UPDATE`）を登録する。FCM は使わない。R8 で Worker クラス名を保持するため、`app/proguard-rules.pro` に `NotificationPollWorker` の keep ルールを定義する。
- `GET /api/notifications` で通知を取得し、初回実行時は最新の `created_at`（なければ現在時刻）を最終確認時刻として保存して通知を出さない。以降は最終確認時刻より新しい未読通知があれば要約のローカル通知を投稿する（`NOTIFICATION_ID = 1001`、チャンネル `CHANNEL_ID = "flaxia_notifications"`、小アイコン `ic_stat_notification`）。`5xx` / `IOException` は `Result.retry()`。
- 通知タップ用 `PendingIntent` は `MainActivity` への Intent に `EXTRA_OPEN_NOTIFICATIONS = "open_notifications"`（true）を付与する。`MainActivity` の `onCreate` / `onNewIntent` で extra を検出・削除し、通知タブ（`notifications` ルート）へ遷移させる。extra 名は `NotificationPollScheduler` の定数を使う。
- 有効化状態と最終確認時刻は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_push_prefs`）に保存する。画面表示中の既存の 60 秒間隔ポーリング（`repeatOnLifecycle(STARTED)`）は併用する。
- `POST_NOTIFICATIONS` 権限（`AndroidManifest.xml`）を維持し、Android 13 以降は通知画面のトグル操作時に実行時許可を要求する。許可がない限り通知を投稿しない（`NotificationPollWorker.canPostNotifications` で確認）。

### メディア URL

- URL を手組みせず、必ず共通ヘルパー（`util/MediaUrls.kt`）を使う。
  - 画像: `https://flaxia.app/api/images/{r2_key}`（`attachments[].kind == "image"`）
  - アバター: `avatar_key` があれば `https://flaxia.app/api/images/{avatar_key}`、`null` なら `https://flaxia.app/api/images/default-avatar`
  - 音声: `/api/audio/...`、動画: `/api/video/...`、ドキュメント: `/api/documents/...`
  - サムネイル: `thumbnailUrl(thumbnailKey)`（`thumbnail_key`）、画像: `imageUrl(imageKey)`（アンケート画像 `poll.imageKey`）、レガシー GIF: `legacyGifUrl(gifKey)`、ヘッダー: `headerUrl(headerKey)`
  - 投稿 DTO の添付は `attachments[].r2_key` だが、アップロード API の入力は `{key, kind}` であり、`MediaUrls` の引数と混同しない。

### ユーザー / 通知 / エラー

- プロフィール: `GET /api/users/:username` → `{user: {...}}`。フォロー: `POST /api/users/:username/follow` → `{following: true, followers_count, following_count}`。解除: `DELETE /api/users/:username/follow` → `{following: false, ...}`。
- プロフィール編集: `PATCH /api/users/me` `{display_name (≤50 文字), bio (≤200 文字)}` → `{user}`。保存後は `GET /api/me` を `AuthRepository.refreshCurrentUser()` 経由で再取得し、`AuthState.LoggedIn` を更新する。表示名はトリム後に必須、自己紹介は空でも可。
- 通知: `GET /api/notifications` → `{notifications: [...], unread_count}` を画面表示中は **60 秒間隔**でポーリングする（通知に WebSocket はない）。一括既読: `POST /api/notifications/read-all`。バックグラウンドは上記 WorkManager の 15 分間隔。
- エラーは `{"error":"message"}` 形式。HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 を型付き例外へ変換する。
  - 401: 認証切れとして扱い、ログインを促す（Following タブなど）。
  - 429: 連打を抑え、待機を促すメッセージを表示する。
  - 410: `authentication_moved`。PKCE フローへ誘導する。
- オフライン用のミューテーションキューや楽観的永続化は持たない。失敗時はエラー表示とリトライで対応する（トグルの楽観的更新は失敗時にロールバックする）。
- 未実装 / 制約: Flaxia Mail（E2EE Vault のパスワード由来 KEK が必要なためスキップ）、DM（上流で削除済み）、FCM の真のプッシュ通知（WorkManager 15 分間隔で代替。上流の FCM 登録 API `{type:"fcm", endpoint:<token>}` は将来利用可能）。リンクプレビュー、通報 / バグ報告、カスタムスタンプ送信、称号 / 名前色 / ヘッダー編集、課金、Vault、マルチプレイも対象外。

## Android / Deep link

- `app/src/main/AndroidManifest.xml` の `MainActivity` に `flaxia://auth/callback` の intent-filter（`scheme=flaxia`、`host=auth`、`path=/callback`、`category.BROWSABLE`、`launchMode=singleTask`）を維持する。`onNewIntent` でもディープリンクを処理する。
- ディープリンク受信時は scheme / host / path と `code`・`state` の存在を検証する。
- `MainActivity` は `onCreate` / `onNewIntent` で `NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS`（`open_notifications`）extra を検出したら extra を削除し、通知タブへ遷移するシグナルを `FlaxiaPulseRoot`（`FlaxiaNavHost.kt`）へ渡す。通知タップ用 `PendingIntent` は `FLAG_IMMUTABLE` を付ける。
- 権限は `INTERNET` と `POST_NOTIFICATIONS` のみ。`POST_NOTIFICATIONS` は Android 13（TIRAMISU）以降、通知画面のバックグラウンド通知トグルで `ActivityResultContracts.RequestPermission` により実行時要求し、拒否時は有効化しない。
- `android:allowBackup="false"` を維持し、Cookie や通知設定をバックアップ対象に含めない。
- ゲームプレイヤーは `GamePlayerScreen` の Android WebView を使い、ホスト許可リスト（`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app`）を外れた URL は外部ブラウザへ委譲する。フルスクリーン表示（`onShowCustomView`）と戻る操作（`BackHandler` / 履歴戻り）を維持し、画面破棄時に WebView を破棄する。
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
  - スクリーンショット: [`docs/screenshots/`](docs/screenshots/)（タイムラインのライト / ダーク、スレッド、プロフィール、通知、アカウント / ログイン、拡張画面のアーケード / ゲームプレイヤー / 検索を追加済み）
