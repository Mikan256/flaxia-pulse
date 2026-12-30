# Flaxia Pulse 実装計画書

- 対象リポジトリ: `Mikan256/flaxia-pulse`
- パッケージ名 / Application ID: `io.github.mikan256.flaxiapulse`
- アプリ名: Flaxia Pulse
- 文書ステータス: 更新（MVP M0–M3 実装済み、M4 進行中）

## 1. 概要・背景・目的

### 概要

Flaxia Pulse は、Flaxia（<https://flaxia.app/>）が公開している REST API を利用する軽量な Android クライアントである。Kotlin と Jetpack Compose（Material 3）で実装し、単一モジュール `app` の構成とする。

### 背景

- Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）であり、旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返す。
- ネイティブアプリ向けには、システムブラウザ + PKCE + ディープリンク `flaxia://auth/callback` + `POST /api/auth/flaxia/exchange` によるセッション Cookie 取得経路が用意されている（上流 `docs/auth-redirect.md`）。
- Web アプリの全機能（ゲーム / アーケード、メディア、Vault、メール等）を再実装するのではなく、閲覧とテキストコミュニケーションに絞った軽量なクライアントへの需要がある。

### 目的

1. Flaxia のタイムライン・スレッド・プロフィール・通知を Android ネイティブ UI で快適に閲覧できるようにする。
2. PKCE 認証とセッション Cookie 管理を安全かつ確実に実装し、本番 API に対して正しく動作させる。
3. テキスト投稿・返信・Fresh / Reload / Bookmark という基本操作を提供する。
4. 依存と APK サイズを抑え、保守しやすい単一モジュール構成を維持する。

## 2. スコープ

### 2.1 MVP スコープ

| カテゴリ | 内容 |
|---|---|
| タイムライン | Global / Following タブ。`GET /api/posts` のカーソルページネーション、引っ張って更新、追加読み込み |
| スレッド | 投稿詳細と返信一覧（`GET /api/posts/:id/thread`、必要に応じて `GET /api/posts/:id`） |
| 認証 | PKCE + システムブラウザ + ディープリンク `flaxia://auth/callback` + exchange。セッション Cookie 永続化。ログアウト。 |
| 投稿 | テキスト投稿（1–200 文字）。テキスト返信（`POST /api/posts/:id/replies/commit`）。 |
| リアクション | Fresh / Reload / Bookmark のトグル（それぞれ `POST /api/posts/:id/fresh`、`/reload`、`/bookmark`） |
| プロフィール | ユーザー情報・投稿一覧（`GET /api/users/:username`、`GET /api/posts?username=`）。フォロー / フォロー解除。 |
| 通知 | 通知一覧（`GET /api/notifications`）、60 秒ポーリング、一括既読（`POST /api/notifications/read-all`） |
| 設定 / Me | 現在のユーザー情報（`GET /api/me`）、ログイン / ログアウト、テーマ表示 |

### 2.2 非スコープ（MVP 対象外）

- ゲーム / アーケードプレイヤー（WebView を含む）
- 画像・音声・動画・ドキュメント等のメディアアップロード、添付追加
- E2EE Vault、メール、DM
- プッシュ通知
- 検索、トレンド / おすすめタイムライン
- ブックマーク / Fresh 一覧画面（API はあるが MVP ではトグル操作のみ）
- 投稿の編集・削除、引用投稿、リアクション、投票、マルチプレイ
- オフラインキャッシュ・ミューテーションキュー
- iOS / デスクトップ対応

## 3. 想定ユーザー体験と画面一覧

### 3.1 想定ユーザー体験

- **未ログイン時**: 起動すると Global タイムラインが表示される。Following タブや Fresh / Reload / Bookmark、通知、フォロー操作を選ぶとログイン画面へ誘導される。閲覧はそのまま可能。
- **ログイン時**: システムブラウザで認証を済ませてアプリに戻ると、タイムラインに復帰する。投稿・返信・各トグル・フォロー・通知確認が行える。
- **日常操作**: タイムラインから投稿をタップしてスレッドを開き、返信を読む / 書く。プロフィールからユーザーの投稿一覧を見てフォローする。通知は 60 秒間隔で更新される。

### 3.2 画面一覧

| 画面 | 目的 | 主な操作 | 主な API | 想定ファイル |
|---|---|---|---|---|
| タイムライン（Timeline） | Global / Following の閲覧 | タブ切替、更新、追加読み込み、各トグル、投稿タップ、FAB で新規投稿 | `GET /api/posts`、`GET /api/posts?following=true`、各トグル | `ui/timeline/TimelineScreen.kt`、`TimelineViewModel.kt`、`TimelineRoutes.kt` |
| スレッド（Thread） | 投稿詳細と返信一覧 | 返信一覧の閲覧、返信作成、各トグル、引用 / 返信先表示 | `GET /api/posts/:id/thread`、`GET /api/posts/:id`、返信作成 | `ui/thread/ThreadScreen.kt`、`ThreadViewModel.kt`、`ThreadRoutes.kt` |
| 投稿作成（Composer） | 新規テキスト投稿 | テキスト入力（≤200 文字、カウンター表示）、送信、結果通知 | `POST /api/posts` | `ui/timeline/TimelineScreen.kt`（ComposerSheet）、`TimelineViewModel.kt` |
| 返信作成（Reply） | スレッドへのテキスト返信 | テキスト入力（≤200 文字）、返信送信、結果通知 | `POST /api/posts/:id/replies/commit` | `ui/thread/ThreadScreen.kt`（返信入力）、`ThreadViewModel.kt` |
| プロフィール（Profile） | ユーザー情報と投稿一覧 | フォロー / フォロー解除、投稿一覧の閲覧と追加読み込み、スレッドへ遷移 | `GET /api/users/:username`、`GET /api/posts?username=`、follow / unfollow | `ui/profile/ProfileScreen.kt`、`ProfileViewModel.kt`、`ProfileRoutes.kt` |
| 通知（Notifications） | 通知一覧と未読数 | 一覧更新、通知タップで関連スレッドへ遷移、すべて既読 | `GET /api/notifications`、`POST /api/notifications/read-all` | `ui/notifications/NotificationsScreen.kt`、`NotificationsViewModel.kt`、`NotificationsRoutes.kt` |
| アカウント / ログイン（Account） | 認証の開始と結果表示、アカウント情報 | ログイン開始（システムブラウザ起動）、処理中 / 失敗表示、再試行、プロフィールへ遷移、ログアウト | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout` | `ui/account/AccountScreen.kt`、`AccountViewModel.kt`、`AccountRoutes.kt` |

## 4. システム構成

### 4.1 モジュール構成

単一モジュール `app` とし、過剰なレイヤー分割や DI フレームワークは導入しない。Application クラス（`FlaxiaPulseApp.kt`）の `AppContainer` で依存を組み立て、Activity / ViewModel から利用する。機能スライスごとにファイルを分離し、並列開発しやすい構成を維持する（[PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md)）。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
├── FlaxiaPulseApp.kt              # Application + AppContainer（統合担当）
├── MainActivity.kt                # 単一 Activity。Compose ルート、ディープリンク受信
├── data/
│   ├── api/
│   │   ├── FlaxiaApi.kt           # OkHttp ベースの HTTP エンジン（Call.await、execute/get/post）
│   │   ├── Json.kt                # FlaxiaJson 設定と共有シリアライザ
│   │   ├── ApiException.kt        # HTTP エラー・ネットワークエラーの型付き表現
│   │   ├── PostModels.kt          # Post / Attachment / PostPage / ThreadResponse / 作成・返信・トグル DTO
│   │   ├── UserModels.kt          # User / UserResponse / FollowResponse
│   │   ├── NotificationModels.kt  # NotificationItem / Actor / List
│   │   ├── AuthModels.kt          # ExchangeRequest / Response
│   │   ├── AuthApi.kt             # FlaxiaApi 拡張: exchange / me / logout
│   │   ├── PostApi.kt             # FlaxiaApi 拡張: getPosts / getPost / getThread / createPost / createReply / toggle*
│   │   ├── UserApi.kt             # FlaxiaApi 拡張: getUser / follow / unfollow
│   │   └── NotificationApi.kt     # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
│   ├── auth/
│   │   ├── Pkce.kt                # code_verifier / code_challenge (S256) / state 生成
│   │   ├── AuthState.kt           # 認証状態
│   │   ├── CookieStore.kt         # OkHttp CookieJar（アプリ専用領域へ永続化）
│   │   └── AuthManager.kt         # セッション管理・認証状態の保持・401 処理
│   └── repository/
│       ├── AuthCall.kt            # authedCall(authManager)（sessionVersion / stale-401 ガード）
│       ├── AuthRepository.kt      # 認証フロー、exchange、logout、me、状態管理
│       ├── PostRepository.kt      # タイムライン、スレッド、投稿、返信、トグル
│       ├── UserRepository.kt      # プロフィール、ユーザー投稿、フォロー
│       └── NotificationRepository.kt # 通知一覧、既読化
├── ui/
│   ├── theme/                     # Color.kt / Theme.kt / Type.kt
│   ├── navigation/FlaxiaNavHost.kt # NavHost + ボトムバー（統合担当）
│   ├── components/                # Common.kt、PostCard.kt など
│   ├── timeline/                  # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt
│   ├── thread/                    # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt
│   ├── profile/                   # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt
│   ├── notifications/             # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt
│   └── account/                   # AccountScreen.kt / AccountViewModel.kt / AccountRoutes.kt（ログイン / ログアウト）
└── util/
    ├── MediaUrls.kt               # 添付・アバターの URL 生成
    ├── PostText.kt                # 投稿 / 返信テキストの検証（1–200 文字）
    └── TimeFormat.kt              # ISO 8601 日時の表示整形

app/src/main/res/values/
├── strings.xml（共通）, strings_components.xml
└── strings_timeline.xml, strings_thread.xml, strings_profile.xml, strings_notifications.xml, strings_account.xml
```

### 4.2 レイヤーと責務

| レイヤー | 責務 | 使用技術 |
|---|---|---|
| `data/api` | HTTP 通信、JSON シリアライズ / デシリアライズ、エラー変換、`User-Agent` 付与、Cookie 自動付与。domain 別の DTO と `FlaxiaApi` 拡張 API を分離 | OkHttp 5.5.1、kotlinx.serialization 1.13.0 |
| `data/auth` | PKCE パラメータ生成、state 検証、Cookie の永続化、認証状態（StateFlow）、セッション管理（`AuthManager`） | OkHttp `CookieJar`、`SharedPreferences`（MODE_PRIVATE） |
| `data/repository` | 画面から使いやすい suspend 関数の提供、ドメインモデルへの変換、URL ヘルパーの適用。認証必須呼び出しは `AuthCall.kt` の `authedCall` に集約し、`sessionVersion` と stale 401 ガードで認証切れを扱う | Kotlin Coroutines |
| `ui`（ViewModel） | 画面状態（immutable な `XxxUiState`）の保持・更新、入力検証、リポジトリ呼び出し、エラーメッセージ化 | ViewModel + StateFlow |
| `ui`（Compose） | 宣言的 UI、イベントの ViewModel への委譲、ナビゲーション。各 feature は `*Routes.kt` にルート定義を持つ | Jetpack Compose + Material 3、Navigation Compose、Coil 3 |
| `res/values` | 共通文字列は `strings.xml` / `strings_components.xml`、機能固有は `strings_<feature>.xml` に分離 | Android 文字列リソース |

- API クライアントは OkHttp の `OkHttpClient` を 1 つ共有し、`CookieJar` として `CookieStore` を設定する。
- JSON は `Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }` を基本設定とし、API 側のフィールド追加・欠損でクラッシュしないようにする。
- 認証が必要なリクエストも特別なヘッダー操作は不要（CookieJar が `Cookie` を自動付与する）。`Origin` ヘッダは付与しない。

### 4.3 主要な依存

| 用途 | ライブラリ / バージョン |
|---|---|
| UI | Compose BOM 2026.12.00、Material 3、Material Icons Core |
| ライフサイクル / ViewModel | Lifecycle 2.11.1、Activity Compose 1.13.1 |
| ナビゲーション | Navigation Compose 2.10.2 |
| HTTP | OkHttp 5.5.1 |
| JSON | kotlinx.serialization 1.13.0 |
| 画像 | Coil 3.7.0（`coil-compose`、`coil-network-okhttp`） |
| コルーチン | kotlinx-coroutines-android 1.11.0 |
| テスト | JUnit 4.13.2、kotlinx-coroutines-test 1.11.0 |

## 5. 認証フロー詳細

### 5.1 方針

- 旧 SRP エンドポイント（`POST /api/auth/login/start` / `POST /api/auth/login/verify`）は本番で 410 `authentication_moved` を返すため使用しない。
- 認証画面は `https://auth.flaxia.app/login` を**システムブラウザ**（`Intent.ACTION_VIEW`）で開く。Custom Tabs は `flaxia://` スキームへの復帰が制限される場合があるため使わない。
- PKCE（RFC 7636）の `code_verifier`（ランダム 64 バイト程度の Base64URL）と `code_challenge = BASE64URL(SHA256(verifier))`、およびランダムな `state` をアプリ側で生成し、メモリ（必要なら `SavedStateHandle`）に保持する。
- 認可 URL:

```text
https://auth.flaxia.app/login?code_challenge=<S256>&state=<state>&return_uri=flaxia://auth/callback&lang=ja&theme=<light|dark>
```

`theme` はアプリの現在のダーク / ライト設定に合わせる。新規登録時は任意で `mode=register` を付与できるが、MVP では通常ログイン URL から画面内の登録導線に任せる。

- ディープリンク `flaxia://auth/callback?code=...&state=...` を受信したら、scheme / host / path と `code` の存在、および `state` の一致を検証する。不一致・欠損時は交換リクエストを送信せずエラーを表示する。
- 検証後、`POST /api/auth/flaxia/exchange` に `{code, verifier}` を送信する。成功時は `200 {"success":true}` と `Set-Cookie: session=...`（HttpOnly）が返り、OkHttp の `CookieJar` が保存する。
- セッション Cookie は `CookieStore`（OkHttp `CookieJar` 実装）がアプリ専用の `SharedPreferences`（`MODE_PRIVATE`、`allowBackup=false`）へ永続化する。以降の API 呼び出しでは OkHttp が自動で `Cookie` ヘッダを付与する。
- ログイン状態の確認は `GET /api/me` の成功（200）で行う。401 の場合は未ログインとして扱う。
- ログアウトは `POST /api/auth/logout` を呼び、成功（または 401）後に保持している Cookie を削除し、`AuthState` を `LoggedOut` に戻す。

### 5.2 シーケンス図

```mermaid
sequenceDiagram
    actor U as ユーザー
    participant A as Flaxia Pulse (MainActivity / AuthRepository)
    participant B as システムブラウザ
    participant AU as auth.flaxia.app
    participant API as flaxia.app API

    U->>A: 「ログイン」をタップ
    A->>A: verifier / code_challenge (S256) / state を生成して保持
    A->>B: ACTION_VIEW で認可 URL を開く
    B->>AU: GET /login?code_challenge=...&state=...&return_uri=flaxia://auth/callback&lang=ja&theme=...
    U->>AU: ログイン（または新規登録）
    AU-->>B: 302 Location: flaxia://auth/callback?code=...&state=...
    B-->>A: Android が Intent (VIEW, flaxia://auth/callback) を配信
    A->>A: scheme / host / path / code / state を検証
    alt state 不一致または欠損
        A-->>U: エラー表示（交換リクエストは送らない）
    else 検証成功
        A->>API: POST /api/auth/flaxia/exchange {code, verifier}
        API-->>A: 200 {"success":true} + Set-Cookie: session=...(HttpOnly)
        A->>A: CookieStore に永続化
        A->>API: GET /api/me (Cookie 自動付与)
        API-->>A: 200 {user: {...}}
        A-->>U: ログイン完了。元の画面 / タイムラインへ戻る
    end
```

### 5.3 ログアウト

1. アカウント画面などから `POST /api/auth/logout` を呼ぶ。
2. 成否にかかわらずローカルの Cookie をクリアし、`AuthState` を `LoggedOut` にする。
3. タイムラインは Global に戻り、Following タブはログイン導線を表示する。

### 5.4 CSRF と `Origin` ヘッダ

サーバーの CSRF ミドルウェアは、state-changing リクエストに対してのみ、`Origin` ヘッダが存在して許可リスト（`https://flaxia.app`、`capacitor://localhost`、`https://localhost`、`tauri://localhost`）に含まれない場合、または `Sec-Fetch-Site: cross-site` の場合に拒否する。OkHttp からの素のリクエストは `Origin` ヘッダを付与しないため通過する。**明示的に `Origin` を設定しないこと。**

## 6. API マッピング表

ベース URL: `https://flaxia.app`。認証列は「必須」「任意（ログイン時は Cookie 送信）」「不要」。全リクエストに `User-Agent: FlaxiaPulse/<versionName>`（`BuildConfig.VERSION_NAME`、`buildFeatures.buildConfig = true`）を付与する。

| # | 用途 | メソッド | パス | 認証 | リクエスト | 主なレスポンス | 使用画面 / リポジトリ |
|---|---|---|---|---|---|---|---|
| 1 | ログイン交換 | POST | `/api/auth/flaxia/exchange` | 不要 | `{code, verifier}` | `200 {"success":true}` + `Set-Cookie: session=...` | AuthRepository |
| 2 | ログアウト | POST | `/api/auth/logout` | 必須 | なし | 成功レスポンス | AuthRepository |
| 3 | 現在のユーザー | GET | `/api/me` | 必須 | なし | `{user: {id, username, display_name, avatar_key, badge_type, name_color, equipped_title_id, title_name, title_name_ja, title_icon, ...}}` | AuthRepository / Account |
| 4 | タイムライン（Global） | GET | `/api/posts?limit=20&cursor=...` | 任意 | クエリ `limit`, `cursor` | `{posts: [...], next_cursor}`（返信を除く） | Timeline / PostRepository |
| 5 | タイムライン（Following） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須（未ログインは 401） | クエリ `following=true`, `limit`, `cursor` | `{posts: [...], next_cursor}` | Timeline / PostRepository |
| 6 | ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | クエリ `username`, `limit`, `cursor` | `{posts: [...], next_cursor}` | Profile / PostRepository |
| 7 | 投稿詳細 | GET | `/api/posts/:id` | 任意 | パス `id` | 投稿 | Thread / PostRepository |
| 8 | スレッド | GET | `/api/posts/:id/thread` | 任意 | パス `id` | `{root, replies}` | Thread / PostRepository |
| 9 | 投稿作成 | POST | `/api/posts` | 必須 | JSON `{text}`（1–200 文字） | `201 {id}` | Timeline（ComposerSheet）/ PostRepository |
| 10 | 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | JSON `{replyId (UUID), text, hashtags: []}` | `{reply}` | Thread（返信入力）/ PostRepository |
| 11 | Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | なし | `{freshed, is_freshed, fresh_count}` | 各投稿カード / PostRepository |
| 12 | Reload トグル | POST | `/api/posts/:id/reload` | 必須 | なし | `{reloaded, is_reloaded, reload_count}` | 各投稿カード / PostRepository |
| 13 | Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | なし | `{bookmarked, is_bookmarked, bookmark_count}` | 各投稿カード / PostRepository |
| 14 | ユーザープロフィール | GET | `/api/users/:username` | 任意 | パス `username` | `{user: {id, username, display_name, bio, avatar_key, header_key, badge_type, name_color, title_*, followers_count, following_count, posts_count, is_following, is_blocked, ...}}` | Profile / UserRepository |
| 15 | フォロー | POST | `/api/users/:username/follow` | 必須 | なし | `{following: true, followers_count, following_count}` | Profile / UserRepository |
| 16 | フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | なし | `{following: false, followers_count, following_count}` | Profile / UserRepository |
| 17 | 通知一覧 | GET | `/api/notifications` | 必須 | なし | `{notifications: [...], unread_count}` | Notifications / NotificationRepository |
| 18 | 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | なし | 成功レスポンス | Notifications / NotificationRepository |

### 6.1 添付・画像 URL

| 種類 | 条件 | URL |
|---|---|---|
| 添付画像 | `attachments[].kind == "image"` | `https://flaxia.app/api/images/{r2_key}` |
| 音声 | `attachments[].kind == "audio"` | `https://flaxia.app/api/audio/{r2_key}` |
| 動画 | `attachments[].kind == "video"` | `https://flaxia.app/api/video/{r2_key}` |
| ドキュメント | `attachments[].kind == "document"` | `https://flaxia.app/api/documents/{r2_key}` |
| アバター | `avatar_key` が非 null | `https://flaxia.app/api/images/{avatar_key}` |
| アバター | `avatar_key` が null | `https://flaxia.app/api/images/default-avatar` |
| ヘッダー画像 | `header_key` が非 null | `https://flaxia.app/api/images/{header_key}` |

URL の組み立ては `util/MediaUrls.kt` に集約し、画面・ViewModel で文字列連結をしない。MVP では画像表示（Coil）のみを対象とし、音声・動画・ドキュメントは添付の存在表示またはリンク扱いに留める。

### 6.2 エラーレスポンス

エラー時は `{"error":"message"}` 形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返る。`data/api/ApiException.kt` で以下に変換する。

| 種類 | 例 | アプリでの扱い |
|---|---|---|
| `ApiException.Http(status, message)` | 400, 403, 404, 409, 429, 503 | メッセージ表示。400 は入力検証、429 は待機を促す |
| `ApiException.Unauthorized` | 401 | 認証切れ。未ログイン扱いにしてログイン導線を表示 |
| `ApiException.AuthMoved` | 410（`authentication_moved`） | PKCE フローへ誘導するエラー表示（通常は発生しない） |
| `ApiException.Network(cause)` | 接続不可、タイムアウト | 「ネットワークに接続できません」＋リトライ |

## 7. データモデル

DTO は kotlinx.serialization の `@Serializable` とし、API のフィールド名（snake_case）を `@SerialName` で対応付ける。省略可能・将来追加されうるフィールドにはデフォルト値を設定する。`Json { ignoreUnknownKeys = true }` により未知フィールドは無視する。

### 7.1 Post（`data/api/PostModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | 投稿 ID |
| `user_id` | `String` | 投稿者 ID |
| `username` | `String` | 投稿者ユーザー名 |
| `display_name` | `String` | 表示名 |
| `avatar_key` | `String?` | アバターキー。null はデフォルトアバター |
| `badge_type` | `String?` | バッジ（例: `flaxia_plus`） |
| `name_color` | `String?` | 表示名の色 |
| `title_name` / `title_name_ja` | `String?` | 装備称号名（英 / 日） |
| `title_icon` | `String?` | 称号アイコン URL |
| `author_language` | `String?` | 投稿者の言語 |
| `text` | `String` | 本文 |
| `hashtags` | `List<String>`（JSON では文字列配列） | ハッシュタグ |
| `mentions` | `List<String>`（または JSON 文字列） | メンション |
| `gif_key` / `payload_key` / `swf_key` / `thumbnail_key` | `String?` | レガシーメディアキー（MVP では未使用） |
| `fresh_count` / `reload_count` / `bookmark_count` / `reply_count` / `impressions` | `Int` | カウンタ |
| `parent_id` / `root_id` | `String?` | 返信階層 |
| `depth` | `Int` | スレッド深さ |
| `status` | `String?` | 投稿ステータス |
| `created_at` | `String` | ISO 8601 作成日時（カーソルに使用） |
| `quoted_post_id` / `quoted_post` | `String?` / `Post?` | 引用投稿（MVP では本文カード内で簡易表示または省略） |
| `attachments` | `List<Attachment>` | `{r2_key, kind, position}`、`kind` は `image` / `audio` / `video` / `document` |
| `reactions` | JSON 値（未使用） | リアクション情報（MVP では無視） |
| `ai_indexed` | `Boolean?` | AI インデックス済みか |
| `is_freshed` / `is_reloaded` / `is_bookmarked` | `Boolean` | ビューアのトグル状態 |

レスポンスラッパー:

- `PostPage(posts: List<Post>, nextCursor: String? = null)`（`@SerialName("next_cursor")`）
- `ThreadResponse(root: Post, replies: List<Post>)`

### 7.2 User（`data/api/UserModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | ユーザー ID |
| `username` | `String` | ユーザー名（一意） |
| `display_name` | `String` | 表示名 |
| `bio` | `String?` | プロフィール文 |
| `avatar_key` | `String?` | アバターキー |
| `header_key` | `String?` | ヘッダー画像キー |
| `badge_type` | `String?` | バッジ |
| `name_color` | `String?` | 表示名の色 |
| `title_name` / `title_name_ja` / `title_icon` | `String?` | 装備称号 |
| `followers_count` / `following_count` / `posts_count` | `Int` | 件数 |
| `is_following` | `Boolean?` | ビューアがフォロー中か |
| `is_blocked` | `Boolean?` | ブロック関係 |
| `equipped_title_id` | `String?` | 装備中の称号 ID（`/api/me` 等） |

レスポンスラッパー:

- `UserResponse(user: User)`（`GET /api/me`、`GET /api/users/:username`）
- `FollowResponse(following: Boolean, followersCount: Int?, followingCount: Int?)`

### 7.3 Notification（`data/api/NotificationModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | 通知 ID |
| `type` | `String` | 通知種別 |
| `post_id` | `String?` | 関連投稿 ID |
| `post_text_preview` | `String?` | 投稿のプレビュー |
| `read` | `Boolean` | 既読か |
| `created_at` | `String` | 作成日時 |
| `actor` | `User?` | 主要アクター（`username`, `display_name`, `avatar_key` 等） |
| `actors` | `List<User>?` | 複数アクター |
| `actor_id` | `String?` | アクター ID |
| `actor_data` | JSON 値 / `User?` | アクター情報（形式揺れに備える） |

レスポンスラッパー: `NotificationList(notifications: List<Notification>, unreadCount: Int)`（`@SerialName("unread_count")`）。

### 7.4 AuthState（`data/auth/AuthState.kt`）

```kotlin
sealed interface AuthState {
    data object Unknown : AuthState                 // 起動直後（GET /api/me 確認中）
    data object LoggedOut : AuthState
    data object Exchanging : AuthState              // ディープリンク受信〜exchange 中
    data class LoggedIn(val user: User) : AuthState
    data class Error(val message: String) : AuthState // 交換失敗など（再試行可能）
}
```

- `AuthRepository` が `StateFlow<AuthState>` を保持し、アプリ全体で共有する。
- 未ログイン（`LoggedOut`）でも Global タイムラインやプロフィール閲覧は可能。
- `Unknown` の間は起動時に保存済み Cookie で `GET /api/me` を試し、成功なら `LoggedIn`、401 なら `LoggedOut` へ遷移する。
- 認証が必要な操作を未ログインで行おうとした場合はログイン画面へ誘導する。

## 8. 画面遷移

### 8.1 ナビゲーション構成

Navigation Compose で単一 Activity 内にルートを定義する。ルート名・引数定義・遷移ヘルパーは各 feature の `*Routes.kt`（`TimelineRoutes.kt` / `ThreadRoutes.kt` / `ProfileRoutes.kt` / `NotificationsRoutes.kt` / `AccountRoutes.kt`）が所有し、`ui/navigation/FlaxiaNavHost.kt` は統合担当がそれらを接続する。

```text
Timeline (start)
 ├─ Bottom bar: Timeline / Notifications / Account
 ├─ Post タップ ──────────────▶ Thread(postId)
 │                               ├─ 返信入力 ─成功─▶ Thread へ戻る
 │                               └─ ユーザー名 / アバター ─▶ Profile(username)
 ├─ FAB（新規投稿）───────────▶ Timeline 内の ComposerSheet ─成功─▶ タイムライン更新
 ├─ 投稿者アバター / 名前 ─────▶ Profile(username)
 ├─ 通知タブ
 │    └─ 通知タップ ──────────▶ Thread(postId)（post_id がある場合）
 ├─ Account（アカウント）
 │    ├─ 未ログイン時 ─▶ ログイン / 新規登録（システムブラウザ）─▶ ディープリンクで復帰
 │    ├─ ログイン済み ─▶ 現在のユーザー表示、プロフィールへ遷移
 │    └─ ログアウト（確認ダイアログ）─▶ LoggedOut / 未ログイン状態へ
 └─ Following タブ / 各トグル / フォロー（未ログイン時）─▶ Account（ログイン導線）
```

ルート一覧（定義は各 feature の `*Routes.kt`、接続は `ui/navigation/FlaxiaNavHost.kt`）:

| ルート | 引数 | 画面 |
|---|---|---|
| `timeline` | なし | TimelineScreen（`TimelineRoutes.kt`） |
| `notifications` | なし | NotificationsScreen（`NotificationsRoutes.kt`） |
| `account` | なし | AccountScreen（`AccountRoutes.kt`、未ログイン時はログイン UI を表示） |
| `thread/{postId}` | `postId` | ThreadScreen（`ThreadRoutes.kt`） |
| `profile/{username}` | `username` | ProfileScreen（`ProfileRoutes.kt`） |

新規投稿（ComposerSheet）と返信入力は独立したルートを持たず、それぞれ Timeline 画面と Thread 画面の UI として実装する。

### 8.2 ディープリンク

`MainActivity`（`launchMode="singleTask"`）が `onCreate` と `onNewIntent` の両方で Intent を処理する。`flaxia://auth/callback` を受け取った場合:

1. `AccountViewModel` / `AuthRepository` にコールバックを渡す。
2. `state` を検証し、`Exchanging` → `exchange` → `GET /api/me` の順に処理する。
3. 成功時はログイン UI を閉じて元の画面（未指定ならタイムライン）へ戻る。失敗時はアカウント画面にエラーと再試行を表示する。

### 8.3 ログイン導線

- 未ログインで認証必須操作を行った場合、操作を中断して `account` ルートへ遷移する。ログイン完了後は元の画面へ戻す。
- Following タブは未ログイン時に「ログインして Following を見る」旨の空状態とログインボタンを表示する（401 を都度連打しない）。

## 9. ページネーションとカーソル

- タイムライン（Global / Following / ユーザー投稿）はすべてカーソル方式のページネーションを使う。
- 初回読み込み: `GET /api/posts?limit=20`（Following は `following=true`、ユーザー投稿は `username=<name>` を併用）。`cursor` は付けない。
- 追加読み込み: 直前のレスポンスの `next_cursor` を `cursor` クエリに設定して呼び出す。`next_cursor` が null または空文字なら終端とみなし、それ以上読み込まない。
- `cursor` はサーバーが返す不透明値（ISO 8601 の `created_at`）としてそのまま渡し、クライアントで解釈・再生成しない。`limit` は 20 を基本とし、最大 50 を超えない。
- リストの状態:

```kotlin
data class PagedState<T>(
    val items: List<T> = emptyList(),
    val nextCursor: String? = null,
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val endReached: Boolean = false,
)
```

- 更新（引っ張って更新 / 明示更新）時はカーソルとリストをリセットして先頭から取得する。
- 追加読み込み時は `id` で重複排除してから連結する。
- 二重読み込み防止のため、`isLoadingMore` 中や `endReached` / `nextCursor == null` の場合は追加取得しない。
- 通知一覧は `GET /api/notifications` を 60 秒間隔でポーリングする（画面表示中のみ。アプリがバックグラウンドの間は停止し、復帰時に即時更新する）。WebSocket は存在しない。

## 10. エラー処理・オフライン挙動

### 10.1 方針

- **オフラインキャッシュやミューテーションキューは持たない。** ネットワーク操作はオンライン前提とし、失敗時はエラー表示とリトライで対応する。書き込み（投稿・返信・トグル・フォロー）はキューに積まず、その場で失敗をユーザーに伝える。
- すべての HTTP 呼び出しを `ApiException` に正規化し、ViewModel がユーザー向けメッセージへ変換する。
- 画面ごとに `error` と `isLoading` を UI 状態に持ち、初回読み込み失敗は画面中央のエラー + 再試行、追加読み込み失敗はリスト下部のエラー + 再試行、操作失敗は `Snackbar` で通知する。
- 401 を受けた場合は `AuthState` を `LoggedOut` に遷移させ、ログイン導線を表示する（Following タブは未ログイン表示に切り替える）。
- 429 を受けた場合はメッセージを表示し、同一操作の連打を抑える（可能なら `Retry-After` を尊重）。通知ポーリングはエラー時に間隔を延ばす（例: 60 秒 → 120 秒 → 最大 300 秒、成功で 60 秒に戻す）。
- 410 `authentication_moved` は PKCE フローを使っていれば発生しないが、受信時は「ログイン方式が変更されました。再度ログインしてください」と表示してログイン画面へ誘導する。
- トグル操作（Fresh / Reload / Bookmark）は楽観的に UI を更新し、失敗時に元の状態へロールバックしてエラーを表示する。連打時は進行中のリクエストを無視するか順次処理する。
- 投稿・返信は送信中にボタンを無効化し、二重送信を防ぐ。失敗時は入力内容を保持したままエラーを表示する。

### 10.2 入力検証

- 投稿・返信テキストは 1–200 文字（`util/PostText.kt`）。空白のみの入力は送信不可。文字数は Kotlin の `String.length`（UTF-16 コード単位、JavaScript の `.length` と同等）で数え、サーバー側の制限と一致させる。改行を含む場合はカウンターに反映する。
- 200 文字を超える入力は送信ボタンを無効化し、残り文字数（超過時は超過分）を表示する。
- ユーザー名等のパス引数は `URLEncoder` / `HttpUrl.Builder.addPathSegment` で安全にエンコードする。

## 11. パフォーマンス・軽量性方針

- **依存最小化**: 必須ライブラリのみ（Compose、Lifecycle / Navigation、OkHttp、kotlinx.serialization、Coroutines、Coil）。Retrofit、Hilt / Koin、Room、WorkManager 等は導入しない。Material Icons は `material-icons-core` のみを使う。
- **単一モジュール**: `app` のみ。ビルド設定と依存管理を `gradle/libs.versions.toml` に集約する。
- **APK サイズ**: リリースビルドで R8（`isMinifyEnabled = true`、`isShrinkResources = true`）を有効化し、不要リソースを削減する。Coil は必要なコンポーネントのみを使い、アニメーション画像等の不要な拡張は追加しない。現在の署名なしリリース APK（`app-release-unsigned.apk`）は約 1.9 MB で、軽量性を維持している。
- **画像**: Coil 3 + OkHttp ネットワーク層を利用し、メモリ / ディスクキャッシュを活用する。一覧では `AsyncImage` に表示サイズを指定してデコード負荷を抑え、アバターは円形クロップの共通コンポーネントにする。プレースホルダー / エラー画像を設定する。
- **リスト**: `LazyColumn` に安定した `key`（投稿 ID 等）を指定し、ページサイズは 20 件。スクロール末尾から一定件数手前で追加読み込みを開始する。
- **通信**: OkHttp のコネクションプールと HTTP/2 を共有する。ページネーションは 1 ページ 20 件に抑え、不要な再取得を避ける。通知ポーリングは 60 秒間隔で、画面表示中のみ実行する。
- **UI**: 状態は ViewModel の `StateFlow` に集約し、Composable の再コンポーズ範囲を最小化する。画像以外の重い処理をメインスレッドで行わない。
- **起動**: 起動時に `GET /api/me` の結果を待たずに Global タイムラインの取得を並行して開始できるようにする（未ログインでも閲覧可能なため）。

## 12. セキュリティ

- **認証情報の扱い**: セッション Cookie は HttpOnly で、OkHttp の `CookieJar` によりアプリ専用領域（`SharedPreferences` `MODE_PRIVATE`、`android:allowBackup="false"`）へ保存する。Cookie、PKCE verifier、state、パスワード等をログ・クラッシュレポート・UI・URL に出力しない。リリースビルドでは HTTP ロギングインターセプタを無効化し、デバッグ時もヘッダー（`Cookie`、`Set-Cookie`）は出力しない。
- **ディープリンク検証**: `flaxia://auth/callback` の受信時に scheme / host / path を検証し、`state` が保存値と一致しない限り `code` を交換しない。state は十分なエントロピー（例: 32 バイトの Base64URL）で生成し、使用後は破棄する。PKCE は S256 のみを使用する。
- **接続先の制限**: API は `https://flaxia.app`、認可画面は `https://auth.flaxia.app` のみを開く。ユーザー入力や API レスポンス由来の URL をそのまま外部ブラウザで開かない（添付 URL は `util/MediaUrls.kt` の固定ベース URL + キーで生成する）。平文 HTTP は使用しない（`usesCleartextTraffic="false"`）。
- **CSRF**: `Origin` ヘッダを付与しない（OkHttp の通常リクエストで通過する）。WebView や独自の `Origin` 偽装は行わない。
- **ログアウト**: `POST /api/auth/logout` 後にローカル Cookie を確実に削除する。
- **依存とリソース**: 署名鍵・keystore・`local.properties`・`.env` 等をリポジトリに含めない（`.gitignore` 済み）。依存は公式ライブラリに限定し、バージョンは `libs.versions.toml` で固定する。
- **権限**: `INTERNET` のみを使用し、不要な権限（ストレージ、位置情報、カメラ等）を追加しない。
- **ライセンス**: 本プロジェクトは AGPL-3.0。派生配布時はソースの公開義務と著作権表示の維持に留意する。

## 13. テスト方針

### 13.1 JVM 単体テスト（`app/src/test/java/io/github/mikan256/flaxiapulse/...`）

純粋ロジックと API パースを中心にテストする。実行コマンドは `./gradlew testDebugUnitTest`。現状 6 ファイル・26 テストが通過している。

- **認証まわり**（`data/auth/PkceTest.kt`、`data/auth/AuthCallbackTest.kt`）: RFC 7636 のテストベクタに一致する `code_challenge`（S256）の生成、verifier / state の長さ・文字種、state 不一致時の拒否、コールバック URL のパース（欠損・不正スキーム・host 違い）。
- **テキスト検証**（`util/PostTextTest.kt`）: 0 文字・空白のみ・1 文字・200 文字・201 文字、絵文字 / サロゲートペアを含む文字数、改行の扱い。
- **メディア URL**（`util/MediaUrlsTest.kt`）: `avatar_key == null` で `/api/images/default-avatar`、非 null で `/api/images/{key}`、attachment の `kind` ごとのパス。
- **JSON パース**（`data/api/ApiModelsTest.kt`）: 固定 JSON フィクスチャから `Post`、`PostPage`（`next_cursor` あり / なし）、`ThreadResponse`、`User`、`NotificationList`、`FollowResponse` をパースできること。未知フィールドの無視、null / 欠損のデフォルト値、`attachments` や `hashtags` の扱い。
- **日時整形**（`util/TimeFormatTest.kt`）: ISO 8601 日時の表示整形。
- 今後の拡充候補: エラー変換（`ApiException`）、ページネーション、ViewModel / リポジトリの状態遷移（`kotlinx-coroutines-test`、必要なら OkHttp `Interceptor` によるフェイク応答）。

### 13.2 ビルド / 静的チェック

- `./gradlew assembleDebug` が成功すること。
- `./gradlew lintDebug` で重大な警告がないこと（致命的なものは解消する）。
- リリースビルド（`./gradlew assembleRelease`）で R8 が通り、リフレクション（kotlinx.serialization）関連のルールで必要なクラスが保持されること。

### 13.3 任意のエミュレータ / 実機スモークテスト

1. 未ログインで起動 → Global タイムラインが表示され、追加読み込みできる。
2. Following タブ → ログイン導線が表示される。
3. ログイン → システムブラウザで `auth.flaxia.app` が開き、認証後にアプリへ戻り、exchange 成功でユーザー名が表示される。
4. テキスト投稿（200 文字境界を含む）→ タイムラインに反映される。
5. スレッドを開いて返信 → 返信が表示される。
6. Fresh / Reload / Bookmark をそれぞれトグルし、件数と状態が更新される。
7. プロフィールでフォロー / フォロー解除が反映される。
8. 通知一覧が表示され、既読化で未読数が 0 になる。
9. ログアウト → Cookie がクリアされ未ログイン状態に戻る。
10. 機内モードで各操作を失敗させ、エラー表示とリトライが機能することを確認する。

## 14. マイルストーン

### M0: リポジトリ / スキャフォールド（完了）

- `.gitignore`、`LICENSE`（AGPL-3.0）、`README.md`、`docs/PLAN.md`、`AGENTS.md`、`.opencode/opencode.jsonc`、`.opencode/tui.json` の整備。
- Gradle / Android プロジェクトの初期構成（`settings.gradle.kts`、`build.gradle.kts`、`gradle/libs.versions.toml`、`app/build.gradle.kts`、Manifest、テーマ、文字列リソース）。
- Git 初期化、GitHub リポジトリ作成、初回コミット。
- 並列開発ガイド（`docs/PARALLEL_DEVELOPMENT.md`）と `.opencode/opencode.jsonc` の instructions 更新。

### M1: データ層 + 認証（完了）

- `data/api/PostModels.kt` / `UserModels.kt` / `NotificationModels.kt` / `AuthModels.kt`（DTO とレスポンスラッパー）、`Json.kt`、`ApiException.kt`。
- `data/api/FlaxiaApi.kt`（OkHttp エンジン、`User-Agent`、JSON 設定、`ApiException` 変換）と domain 別拡張（`AuthApi.kt` / `PostApi.kt` / `UserApi.kt` / `NotificationApi.kt`）。
- `data/auth/Pkce.kt`、`CookieStore.kt`、`AuthState.kt`、`AuthManager.kt`、`data/repository/AuthRepository.kt`、`AuthCall.kt`。
- `ui/account/AccountScreen.kt` / `AccountViewModel.kt` / `AccountRoutes.kt`、`AndroidManifest.xml` のディープリンク処理、`MainActivity.kt` の `onNewIntent`。
- 単体テスト: PKCE、コールバック検証、モデルパース。

### M2: タイムライン + スレッド + 投稿 / 返信（完了）

- `data/repository/PostRepository.kt`（タイムライン、スレッド、投稿作成、返信、各トグル）。
- `ui/timeline/TimelineScreen.kt` / `TimelineViewModel.kt` / `TimelineRoutes.kt`（Global / Following タブ、ページネーション、更新、ComposerSheet）。
- `ui/thread/ThreadScreen.kt` / `ThreadViewModel.kt` / `ThreadRoutes.kt`（返信入力）。
- `ui/components/` の投稿カード、アバター、ローディング / エラー表示。
- 単体テスト: テキスト検証、日時整形、メディア URL、モデルパース。

### M3: プロフィール + 通知 + 仕上げ（完了）

- `data/repository/UserRepository.kt`（プロフィール、ユーザー投稿、フォロー / フォロー解除）と `ui/profile/ProfileScreen.kt` / `ProfileViewModel.kt` / `ProfileRoutes.kt`。
- `data/repository/NotificationRepository.kt`、`ui/notifications/NotificationsScreen.kt` / `NotificationsViewModel.kt` / `NotificationsRoutes.kt`（60 秒ポーリング、既読化）。
- `ui/account/` に統合したアカウント / ログイン / ログアウト UI。
- UI 状態の整理、空状態・エラー状態・アクセシビリティ・ダークテーマ対応、ナビゲーションの仕上げ、feature 別 `strings_*.xml` への分離。

### M4: ビルド / テスト / リリース準備（進行中）

- 完了: `./gradlew testDebugUnitTest`（26 テスト）、`./gradlew assembleDebug`、`./gradlew assembleRelease`（R8 / リソース縮小有効、unsigned APK 約 1.9 MB）、`./gradlew lintDebug` の確認。
- 完了: README / ドキュメント整備、スクリーンショットの `docs/screenshots/` 追加（タイムラインのライト / ダーク、スレッド、プロフィール、通知、アカウント / ログイン）。
- 残り: 実機 / エミュレータでの本番アカウントによるログインスモークテスト、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成、AGPL-3.0 表示の最終確認。

## 15. リスクと対応

| リスク | 影響 | 対応 |
|---|---|---|
| 上流の認証 API 変更（`auth.flaxia.app` の URL / パラメータ変更、410 `authentication_moved` の再発） | ログイン不能 | 旧 SRP へフォールバックせず、PKCE フローを単一経路として維持する。410 は専用エラーで表示し、上流 `docs/auth-redirect.md` / `docs/auth-authority-transition.md` の変更を追う。認可 URL の組み立てを 1 箇所（`data/repository/AuthRepository.kt`）に集約する。 |
| レート制限（429）・一時的な 503 | 操作失敗、ポーリング過多 | ページサイズ 20、通知は 60 秒間隔、トグル連打を抑止する。429 時は待機メッセージを表示し、通知ポーリングの間隔を指数的に延ばす。書き込みキューは持たず、ユーザーによる再試行に委ねる。 |
| 投稿 / 返信の文字数制限（200 文字）の解釈違い | 400 エラー、入力不能 | `util/PostText.kt` でサーバーと同じ UTF-16 コード単位（`String.length`）で 1–200 文字を検証し、カウンターを表示する。境界値の単体テストを用意する。 |
| メディア URL の誤生成・壊れた画像 | 画像が表示されない | `util/MediaUrls.kt` に URL 生成を集約し、単体テストで `avatar_key == null` や添付 kind ごとのパスを検証する。Coil のエラープレースホルダーを表示する。 |
| API 仕様のドリフト（フィールド追加・欠損・型変更） | クラッシュ | `ignoreUnknownKeys = true`、`explicitNulls = false`、デフォルト値、`coerceInputValues` を利用し、パースのフィクスチャテストを CI / ローカルで回す。 |
| AGPL-3.0 ライセンス | 配布・公開時の義務違反 | リポジトリを公開し、`LICENSE` と著作権表示を維持する。派生配布時は対応するソースを提供する。依存ライブラリのライセンス（Apache-2.0 等）との互換性を確認する。 |
| セッション Cookie の漏えい・ディープリンクの悪用 | アカウント乗っ取り | Cookie はアプリ専用領域に保存しログ出力しない。`allowBackup=false`。ディープリンクは `flaxia://auth/callback` に限定し、state 不一致時は交換しない。接続先を `https://flaxia.app` / `https://auth.flaxia.app` に固定する。 |
| 同時開発によるファイル競合 | ビルド破損、コミット混入 | 機能スライスごとの所有権マップと共有ファイルの統合担当制限を [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) で運用する。サブエージェントは担当パス外を編集せず、`git add -A` を避けてパスを明示して統合担当がコミットする。 |
| 上流の公開停止・利用規約変更 | アプリ利用不可 | 非公式クライアントである旨と利用者責任を README に明記する。API 変更時は速やかに追従または開発停止を判断する。 |

## 16. 将来拡張

MVP 完成後に検討する機能（今回の実装範囲外）:

- **メディアアップロード**: 画像・音声・動画・ドキュメントの添付（`POST /api/posts/prepare` / `commit`、`POST /api/posts/:id/replies/prepare` 等を利用）。
- **アーケード / ゲームプレイヤー**: WebView ベースのゲーム起動（上流のゲーム API / サンドボックス仕様に追従）。
- **プッシュ通知**: 通知のリアルタイム化（上流の push 登録 API / FCM 等）。MVP では 60 秒ポーリング。
- **ブックマーク / Fresh 一覧**: `GET /api/bookmarks`、`GET /api/freshs` による保存済み投稿の一覧画面。
- **検索**: 投稿・ユーザー検索（上流 API の対応状況を確認）。
- **その他**: 引用投稿・リアクション・編集 / 削除・投票・トレンド / おすすめタイムライン・テーマ設定の永続化・複数アカウント・ウィジェット・共有シート対応。

## 並列開発戦略

開発速度を上げるため、本プロジェクトはサブエージェントを並列に動かすことを前提に、衝突を構造で防ぐ。詳細な所有権マップ・依頼テンプレート・タスクグラフ例は [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) を参照。

- **ワークストリーム分解**: Core 基盤（`FlaxiaApi.kt` エンジン部 / `Json.kt` / `ApiException.kt` / `data/auth/**` / `AuthCall.kt` / ビルド設定）、Post data、User data、Notification、Auth / Account UI、Timeline UI、Thread UI、Profile UI、Shared UI、Integration、QA / Release に分ける。
- **インターフェース先行**: DTO（`*Models.kt`）、`FlaxiaApi` 拡張関数（`*Api.kt`）、Repository の suspend 関数、feature-local な `*Routes.kt` のルート名・引数、`strings_<feature>.xml` の文字列名を先に確定してから、各スライスを互いに素なパスで並列実装する。
- **共有ファイルは統合担当のみ**: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`AGENTS.md`、`docs/**`、`.opencode/**`。機能スライスはこれらを編集せず、変更が必要なら統合タスクへ依頼する。
- **タスクグラフによる依存管理**: `taskwrite` で「契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings）→ 検証・レビュー・QA」の依存関係を定義し、並列実行可能なタスクを同時に走らせる。ブロック時は理由を記録して統合担当へエスカレーションする。
- **検証とリリース**: スライス単位はコンパイル / テスト、統合後は `./gradlew testDebugUnitTest assembleDebug assembleRelease`（必要に応じて `lintDebug`）とエミュレータスモークで確認する。

### 現在の実装状況

- MVP M0–M3 は実装済み。JVM 単体テスト（26 テスト）とデバッグ / リリースビルド（R8 有効の unsigned APK、約 1.9 MB）を確認済み。
- ドキュメント（`README.md`、`docs/PLAN.md`、`AGENTS.md`、`docs/PARALLEL_DEVELOPMENT.md`）と `.opencode/opencode.jsonc` の instructions を更新済み。
- スクリーンショットは `docs/screenshots/` に追加済み（タイムラインのライト / ダーク、スレッド、プロフィール、通知、アカウント / ログイン）。
- 残タスク: 実機 / エミュレータでの本番アカウントによるログインスモークテスト、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成。
