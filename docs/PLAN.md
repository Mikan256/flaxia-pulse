# Flaxia Pulse 実装計画書

- 対象リポジトリ: `Mikan256/flaxia-pulse`
- パッケージ名 / Application ID: `io.github.mikan256.flaxiapulse`
- アプリ名: Flaxia Pulse
- 文書ステータス: 更新（MVP M0–M3 および拡張フェーズ実装済み、M4 進行中）

## 1. 概要・背景・目的

### 概要

Flaxia Pulse は、Flaxia（<https://flaxia.app/>）が公開している REST API を利用する軽量な Android クライアントである。Kotlin と Jetpack Compose（Material 3）で実装し、単一モジュール `app` の構成とする。

### 背景

- Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）であり、旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返す。
- ネイティブアプリ向けには、システムブラウザ + PKCE + ディープリンク `flaxia://auth/callback` + `POST /api/auth/flaxia/exchange` によるセッション Cookie 取得経路が用意されている（上流 `docs/auth-redirect.md`）。
- Web アプリの全機能を再実装するのではなく、軽量な Android クライアントとして、閲覧・投稿・メディア・検索・アーケード・通知など日常的に使う主要機能をネイティブ UI で提供する需要がある。なお Flaxia Mail（E2EE Vault の解除にパスワード由来の KEK が必要）はユーザー判断でスキップし、DM は上流で削除済み、FCM による真のプッシュ通知は採用せず WorkManager のローカル通知ポーリングで代替する。

### 目的

1. Flaxia のタイムライン・スレッド・プロフィール・通知を Android ネイティブ UI で快適に閲覧できるようにする。
2. PKCE 認証とセッション Cookie 管理を安全かつ確実に実装し、本番 API に対して正しく動作させる。
3. テキスト投稿・返信・メディア添付・編集 / 削除・Fresh / Reload / Bookmark・絵文字リアクション・アンケートという投稿操作を提供する。
4. アーケード / ゲームプレイヤー、検索、ブックマーク / Fresh 一覧、プロフィール編集 / アバター更新、バックグラウンドのローカル通知を提供する。
5. 依存と APK サイズを抑え、保守しやすい単一モジュール構成を維持する。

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

### 2.2 拡張フェーズで追加した機能

MVP 完成後に追加した機能と対応 API は以下の通り。

| カテゴリ | 内容 | 主な API |
|---|---|---|
| アーケード / ゲームプレイヤー | ボトムナビ 4 タブの「アーケード」。2 列グリッド、offset / token ページネーション、`postId` 重複排除。ゲーム投稿カードのサムネイル + 「ゲームをプレイ」から `GamePlayerScreen`（WebView）を開く | `GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`https://sandbox.flaxia.app/game-loader/player?post=<postId>` |
| メディアアップロード | 新規投稿に画像・音声・動画・ドキュメントを最大 4 件 / 各 25MB（クライアント上限）で添付。返信に 1 件添付（`gifKey`）。プロフィールでアバター更新（≤5MB、JPEG / PNG / GIF / WebP） | `POST /api/posts/prepare` → `PUT uploadUrl` → `POST /api/posts/commit`、`POST /api/posts/:id/replies/prepare` → PUT → `POST /api/posts/:id/replies/commit`、`POST /api/users/me/avatar` |
| 投稿の編集・削除 | 自分の投稿にオーバーフローメニュー（編集 / 削除）を表示。編集は本文のみ（添付は保持）、削除は確認ダイアログ付き | `PUT /api/posts/:id {text}`、`DELETE /api/posts/:id` |
| ブックマーク / Fresh 一覧 | アカウント画面から遷移する保存済み投稿画面。ブックマーク / Fresh の 2 タブ、カーソルページネーション | `GET /api/bookmarks`、`GET /api/freshs`（認証必須、`{posts, nextCursor}` camelCase） |
| 検索 | タイムライン右上の検索アイコンから遷移。投稿 / ユーザー / タグ / ゲームの 4 タブ。タグタブはカーソルページネーション | `GET /api/search/v2?q=&tab=posts\|users\|games&limit=20`、`GET /api/tags/:tag/posts?limit=&cursor=` |
| リアクション | 投稿 DTO の `reactions` を表示。PostCard にリアクションチップ + 16 種プリセット絵文字ピッカー。カスタムスタンプ画像は表示のみ | `POST /api/posts/:id/reactions {emoji}` → `{emoji, reacted, reactions}`（トグル） |
| アンケート | PostCard 内に投票カード、結果と進捗バー、期限 / 投票済み表示。単一選択で投票・期限前は変更可 | `POST /api/polls/:pollId/vote {optionId}` → `{options, userVote}` |
| プロフィール編集 | アカウント画面から遷移（`account/edit`）。表示名（≤50 文字）・自己紹介（≤200 文字）・アバター更新。保存後は `GET /api/me` で認証状態を更新 | `PATCH /api/users/me {display_name, bio}` → `{user}`、`GET /api/me` |
| バックグラウンド通知 | 通知画面のトグルで有効化。WorkManager が 15 分間隔（CONNECTED）で通知を取得し、初回は最終確認時刻を初期化。新着未読があれば要約のローカル通知（チャンネル `flaxia_notifications`、ID 1001）を表示し、タップで通知タブへ遷移。Android 13 以降は `POST_NOTIFICATIONS` を要求（FCM なし） | `GET /api/notifications`（WorkManager `NotificationPollWorker`） |

### 2.3 非スコープ / 制約（未実装）

- **Flaxia Mail**: E2EE Vault の解除にパスワード由来の KEK が必要なため、ユーザー判断でスキップ（未実装）。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager の 15 分間隔ポーリングで代替。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しており、将来追加する余地はある。
- リンクプレビュー、バグ報告 / 通報、カスタムスタンプ送信（受信したスタンプ画像の表示のみ）、称号 / 表示名色 / ヘッダー画像の編集、課金 / Flaxia+ 判定、Vault、管理画面、マルチプレイ。
- メディア投稿の上限は 4 件 / 25MB 固定（Flaxia+ の 12 件 / 128MB 判定なし）。投稿編集は本文のみで添付は変更不可。リアクションはプリセット絵文字、アンケートは単一選択投票のみ。
- ゲームプレイヤーは `sandbox.flaxia.app` のローダー（zip / HTML 形式）に依存し、レガシー SWF は動作しない場合がある。プロフィール編集は表示名・自己紹介・アバターのみ。
- オフラインキャッシュ・ミューテーションキュー、iOS / デスクトップ対応、テーマ設定の永続化。

## 3. 想定ユーザー体験と画面一覧

### 3.1 想定ユーザー体験

- **未ログイン時**: 起動すると Global タイムラインが表示される。ボトムナビはホーム / アーケード / 通知 / アカウントの 4 タブ。Following タブや Fresh / Reload / Bookmark、リアクション、投票、通知、フォロー操作、編集 / 削除を選ぶとログイン画面へ誘導される。閲覧・検索・アーケードはそのまま可能。
- **ログイン時**: システムブラウザで認証を済ませてアプリに戻ると、タイムラインに復帰する。投稿（添付含む）・返信（添付含む）・各トグル・絵文字リアクション・アンケート投票・フォロー・プロフィール編集 / アバター更新・ブックマーク / Fresh 一覧・通知確認が行える。
- **日常操作**: タイムラインから投稿をタップしてスレッドを開き、返信を読む / 書く。検索アイコンから投稿 / ユーザー / タグ / ゲームを検索する。アーケードからゲームを選んで WebView でプレイする。通知は画面表示中は 60 秒間隔で更新され、バックグラウンド通知を有効にすると 15 分間隔のローカル通知で新着を知らせる。

### 3.2 画面一覧

| 画面 | 目的 | 主な操作 | 主な API | 想定ファイル |
|---|---|---|---|---|
| タイムライン（Timeline） | Global / Following の閲覧 | タブ切替、更新、追加読み込み、各トグル、リアクション、投票、編集 / 削除、投稿タップ、FAB で新規投稿、検索アイコンから検索 | `GET /api/posts`、`GET /api/posts?following=true`、各トグル、`reactions`、`vote`、`PUT/DELETE /api/posts/:id` | `ui/timeline/TimelineScreen.kt`、`TimelineViewModel.kt`、`TimelineRoutes.kt` |
| スレッド（Thread） | 投稿詳細と返信一覧 | 返信一覧の閲覧、テキスト + 添付 1 件の返信、各トグル、リアクション、投票、編集 / 削除、引用 / 返信先表示 | `GET /api/posts/:id/thread`、`GET /api/posts/:id`、返信 prepare / commit、各トグル | `ui/thread/ThreadScreen.kt`、`ThreadViewModel.kt`、`ThreadRoutes.kt` |
| 投稿作成（Composer） | 新規テキスト + 添付投稿 | テキスト入力（≤200 文字、カウンター表示）、ファイル添付（最大 4 件 / 各 25MB）、送信、結果通知 | `POST /api/posts`（添付なし）、`POST /api/posts/prepare` → `PUT uploadUrl` → `POST /api/posts/commit` | `ui/timeline/TimelineScreen.kt`（ComposerSheet）、`TimelineViewModel.kt` |
| 返信作成（Reply） | スレッドへのテキスト / 添付返信 | テキスト入力（≤200 文字）、添付 1 件（`gifKey`）、返信送信、結果通知 | `POST /api/posts/:id/replies/prepare` → PUT → `POST /api/posts/:id/replies/commit` | `ui/thread/ThreadScreen.kt`（返信入力）、`ThreadViewModel.kt` |
| プロフィール（Profile） | ユーザー情報と投稿一覧 | フォロー / フォロー解除、投稿一覧の閲覧と追加読み込み、スレッドへ遷移、リアクション / 投票 / 編集 / 削除 | `GET /api/users/:username`、`GET /api/posts?username=`、follow / unfollow | `ui/profile/ProfileScreen.kt`、`ProfileViewModel.kt`、`ProfileRoutes.kt` |
| プロフィール編集（ProfileEdit） | 自分のプロフィール編集 | 表示名（≤50）・自己紹介（≤200）の保存、アバター画像の選択 / アップロード | `PATCH /api/users/me`、`POST /api/users/me/avatar`、`GET /api/me` | `ui/account/ProfileEditScreen.kt`、`ProfileEditViewModel.kt` |
| 通知（Notifications） | 通知一覧と未読数 | 一覧更新、通知タップで関連スレッドへ遷移、すべて既読、バックグラウンド通知の有効化 / 無効化と権限要求 | `GET /api/notifications`、`POST /api/notifications/read-all`、WorkManager ポーリング | `ui/notifications/NotificationsScreen.kt`、`NotificationsViewModel.kt`、`NotificationsRoutes.kt`、`work/NotificationPoll*` |
| アカウント / ログイン（Account） | 認証の開始と結果表示、アカウント情報、各設定への導線 | ログイン開始（システムブラウザ起動）、処理中 / 失敗表示、再試行、プロフィールへ遷移、プロフィール編集・保存一覧へ遷移、ログアウト | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout` | `ui/account/AccountScreen.kt`、`AccountViewModel.kt`、`AccountRoutes.kt` |
| アーケード（Arcade） | ゲーム一覧 | 2 列グリッド、更新、追加読み込み、ゲームカードからプレイヤー / コメント（スレッド）/ プロフィールへ遷移 | `GET /api/games?shuffle=true&limit=20&offset=...&token=...` | `ui/arcade/ArcadeScreen.kt`、`ArcadeViewModel.kt`、`ArcadeRoutes.kt` |
| ゲームプレイヤー（GamePlayer） | WebView でゲームをプレイ | 読み込み / エラー / 再試行、戻る / 履歴戻る、コメント（スレッド）へ遷移、フルスクリーン表示 | `https://sandbox.flaxia.app/game-loader/player?post=<postId>` | `ui/arcade/GamePlayerScreen.kt` |
| 検索（Search） | 投稿 / ユーザー / タグ / ゲーム検索 | キーワード入力、4 タブ切替、結果からの遷移、タグ投稿の追加読み込み、リアクション / 投票 / 編集 / 削除 | `GET /api/search/v2`、`GET /api/tags/:tag/posts` | `ui/search/SearchScreen.kt`、`SearchViewModel.kt`、`SearchRoutes.kt` |
| 保存した投稿（Saved） | ブックマーク / Fresh の一覧 | タブ切替、更新、追加読み込み、各投稿操作（リアクション / 投票 / 編集 / 削除 / プレイ） | `GET /api/bookmarks`、`GET /api/freshs` | `ui/saved/SavedScreen.kt`、`SavedViewModel.kt`、`SavedRoutes.kt` |

## 4. システム構成

### 4.1 モジュール構成

単一モジュール `app` とし、過剰なレイヤー分割や DI フレームワークは導入しない。Application クラス（`FlaxiaPulseApp.kt`）の `AppContainer` で依存を組み立て、Activity / ViewModel から利用する。機能スライスごとにファイルを分離し、並列開発しやすい構成を維持する（[PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md)）。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
├── FlaxiaPulseApp.kt              # Application + AppContainer（統合担当）
├── MainActivity.kt                # 単一 Activity。Compose ルート、ディープリンク / 通知タップ受信
├── data/
│   ├── api/
│   │   ├── FlaxiaApi.kt           # OkHttp ベースの HTTP エンジン（Call.await、execute/get/post/put/patch/delete）
│   │   ├── Json.kt                # FlaxiaJson 設定と共有シリアライザ（HashtagsSerializer 含む）
│   │   ├── ApiException.kt        # HTTP エラー・ネットワークエラーの型付き表現
│   │   ├── PostModels.kt          # Post / Attachment / ReactionSummary / Poll / 作成・返信・トグル・アップロード・編集 DTO
│   │   ├── UserModels.kt          # User / UserResponse / FollowResponse / UpdateProfileRequest / AvatarUploadResponse
│   │   ├── NotificationModels.kt  # Notification / NotificationActor / NotificationList
│   │   ├── AuthModels.kt          # ExchangeRequest / Response
│   │   ├── GameModels.kt          # ArcadeGame / ArcadeGamePage（camelCase）
│   │   ├── SearchModels.kt        # SearchResponse / TagPostsPage
│   │   ├── AuthApi.kt             # FlaxiaApi 拡張: exchange / me / logout
│   │   ├── PostApi.kt             # FlaxiaApi 拡張: getPosts / getPost / getThread / createPost / createReply / toggle* / prepare・upload・commit / update / delete / bookmarks / freshs / reactions / vote
│   │   ├── UserApi.kt             # FlaxiaApi 拡張: getUser / follow / unfollow / updateProfile / uploadAvatar
│   │   ├── NotificationApi.kt     # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
│   │   ├── GameApi.kt             # FlaxiaApi 拡張: getGames
│   │   └── SearchApi.kt           # FlaxiaApi 拡張: searchV2 / getTagPosts
│   ├── auth/
│   │   ├── Pkce.kt                # code_verifier / code_challenge (S256) / state 生成
│   │   ├── AuthState.kt           # 認証状態
│   │   ├── CookieStore.kt         # OkHttp CookieJar（アプリ専用領域へ永続化）
│   │   └── AuthManager.kt         # セッション管理・認証状態の保持・401 処理・refreshCurrentUser
│   └── repository/
│       ├── AuthCall.kt            # authedCall(authManager)（sessionVersion / stale-401 ガード）
│       ├── AuthRepository.kt      # 認証フロー、exchange、logout、me、refreshCurrentUser、状態管理
│       ├── PostRepository.kt      # タイムライン、スレッド、投稿、返信、トグル、アップロード、編集 / 削除、保存一覧、リアクション、投票
│       ├── UserRepository.kt      # プロフィール、ユーザー投稿、フォロー、プロフィール更新、アバター
│       ├── NotificationRepository.kt # 通知一覧、既読化
│       ├── GameRepository.kt      # アーケードゲーム一覧
│       └── SearchRepository.kt    # 検索 v2、タグ投稿一覧
├── ui/
│   ├── theme/                     # Color.kt / Theme.kt / Type.kt
│   ├── navigation/FlaxiaNavHost.kt # NavHost + 4 タブボトムバー（統合担当）
│   ├── components/                # Common.kt、PostCard.kt（編集 / 削除メニュー、リアクション、投票、ゲームサムネイル）
│   ├── timeline/                  # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt
│   ├── thread/                    # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt
│   ├── profile/                   # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt
│   ├── notifications/             # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt
│   ├── account/                   # AccountScreen.kt / AccountViewModel.kt / AccountRoutes.kt / ProfileEditScreen.kt / ProfileEditViewModel.kt
│   ├── arcade/                    # ArcadeScreen.kt / ArcadeViewModel.kt / ArcadeRoutes.kt / GamePlayerScreen.kt
│   ├── search/                    # SearchScreen.kt / SearchViewModel.kt / SearchRoutes.kt
│   └── saved/                     # SavedScreen.kt / SavedViewModel.kt / SavedRoutes.kt
├── util/
│   ├── MediaUrls.kt               # 添付・アバター・サムネイル・画像 URL 生成
│   ├── PostText.kt                # 投稿 / 返信テキストの検証（1–200 文字）
│   ├── BoundedRead.kt             # InputStream.readBytesBounded(maxBytes) による上限付き読み込み
│   └── TimeFormat.kt              # ISO 8601 日時の表示整形
└── work/
    ├── NotificationPollScheduler.kt # WorkManager 周期実行の登録 / 解除、通知チャンネル、有効化・最終確認時刻の保存
    └── NotificationPollWorker.kt   # 15 分間隔で通知を取得し、新着未読の要約ローカル通知を投稿

app/src/main/res/values/
├── strings.xml（共通）, strings_components.xml
└── strings_timeline.xml, strings_thread.xml, strings_profile.xml, strings_notifications.xml,
    strings_account.xml, strings_arcade.xml, strings_search.xml, strings_saved.xml

app/src/main/res/drawable/
└── ic_*.xml（ic_arcade / ic_attach / ic_stat_notification 等）
```

### 4.2 レイヤーと責務

| レイヤー | 責務 | 使用技術 |
|---|---|---|
| `data/api` | HTTP 通信、JSON シリアライズ / デシリアライズ、エラー変換、`User-Agent` 付与、Cookie 自動付与、生バイナリの PUT / POST。domain 別の DTO と `FlaxiaApi` 拡張 API を分離 | OkHttp 5.5.1、kotlinx.serialization 1.13.0 |
| `data/auth` | PKCE パラメータ生成、state 検証、Cookie の永続化、認証状態（StateFlow）、セッション管理（`AuthManager`） | OkHttp `CookieJar`、`SharedPreferences`（MODE_PRIVATE） |
| `data/repository` | 画面から使いやすい suspend 関数の提供、ドメインモデルへの変換、URL ヘルパーの適用。認証必須呼び出しは `AuthCall.kt` の `authedCall` に集約し、`sessionVersion` と stale 401 ガードで認証切れを扱う | Kotlin Coroutines |
| `ui`（ViewModel） | 画面状態（immutable な `XxxUiState`）の保持・更新、入力検証、リポジトリ呼び出し、エラーメッセージ化、添付ファイルの読み込み / クライアント側制限チェック | ViewModel + StateFlow |
| `ui`（Compose） | 宣言的 UI、イベントの ViewModel への委譲、ナビゲーション。各 feature は `*Routes.kt` にルート定義を持つ。ゲームプレイヤーは `GamePlayerScreen` で WebView を利用 | Jetpack Compose + Material 3、Navigation Compose、Coil 3、Android WebView |
| `work` | WorkManager による 15 分間隔のバックグラウンド通知ポーリング（有効化状態 / 最終確認時刻の保存、通知チャンネル、ローカル通知の PendingIntent） | AndroidX WorkManager 2.12.0、NotificationCompat |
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
| バックグラウンド処理 | WorkManager 2.12.0（`work-runtime-ktx`、15 分間隔のローカル通知ポーリング） |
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
| 9 | 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | JSON `{text}`（1–200 文字） | `201 {id}` | Timeline（ComposerSheet、添付なし）/ PostRepository |
| 10 | 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | JSON `{replyId (UUID), text, hashtags: [], gifKey?}` | `{reply}` | Thread（返信入力）/ PostRepository |
| 11 | Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | なし | `{freshed, is_freshed, fresh_count}` | 各投稿カード / PostRepository |
| 12 | Reload トグル | POST | `/api/posts/:id/reload` | 必須 | なし | `{reloaded, is_reloaded, reload_count}` | 各投稿カード / PostRepository |
| 13 | Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | なし | `{bookmarked, is_bookmarked, bookmark_count}` | 各投稿カード / PostRepository |
| 14 | ユーザープロフィール | GET | `/api/users/:username` | 任意 | パス `username` | `{user: {id, username, display_name, bio, avatar_key, header_key, badge_type, name_color, title_*, followers_count, following_count, posts_count, is_following, is_blocked, ...}}` | Profile / UserRepository |
| 15 | フォロー | POST | `/api/users/:username/follow` | 必須 | なし | `{following: true, followers_count, following_count}` | Profile / UserRepository |
| 16 | フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | なし | `{following: false, followers_count, following_count}` | Profile / UserRepository |
| 17 | 通知一覧 | GET | `/api/notifications` | 必須 | なし | `{notifications: [...], unread_count}` | Notifications / NotificationRepository / NotificationPollWorker |
| 18 | 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | なし | 成功レスポンス | Notifications / NotificationRepository |
| 19 | プロフィール編集 | PATCH | `/api/users/me` | 必須 | JSON `{display_name (≤50), bio (≤200)}` | `{user}` | ProfileEdit / UserRepository |
| 20 | アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ + `Content-Type`（≤5MB、JPEG / PNG / GIF / WebP） | `{success, avatar_key?}` | ProfileEdit / UserRepository |
| 21 | 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | JSON `{files: [{filename, contentType?}]}` | `{postId, uploads: [{key, uploadUrl, kind}]}` | Timeline（ComposerSheet）/ PostRepository |
| 22 | 添付バイナリアップロード | PUT | `uploadUrl`（`prepare` が返す URL。`https://flaxia.app` を基準に解決） | 必須 | 生バイナリ + `Content-Type`（1 ファイル最大 25MB、最大 4 件） | 成功レスポンス | Timeline / PostRepository |
| 23 | 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | JSON `{postId, text, attachments: [{key, kind}]}` | `{post}` | Timeline / PostRepository |
| 24 | 返信添付 prepare | POST | `/api/posts/:id/replies/prepare` | 必須 | JSON `{filename, contentType?}` | `{replyId, gifUploadUrl, gifKey}` | Thread / PostRepository |
| 25 | 返信添付アップロード | PUT | `gifUploadUrl`（`prepare` が返す URL） | 必須 | 生バイナリ + `Content-Type`（最大 25MB） | 成功レスポンス | Thread / PostRepository |
| 26 | 投稿編集 | PUT | `/api/posts/:id` | 必須 | JSON `{text}`（本文のみ。添付は保持） | `{post}` | Timeline / Thread / Profile / Search / Saved / PostRepository |
| 27 | 投稿削除 | DELETE | `/api/posts/:id` | 必須 | なし（自分の投稿のみ） | 成功レスポンス | Timeline / Thread / Profile / Search / Saved / PostRepository |
| 28 | リアクショントグル | POST | `/api/posts/:id/reactions` | 必須 | JSON `{emoji}` | `{emoji, reacted, reactions}` | PostCard / 各画面 ViewModel / PostRepository |
| 29 | アンケート投票 | POST | `/api/polls/:pollId/vote` | 必須 | JSON `{optionId}`（単一選択） | `{options, userVote}` | PostCard / 各画面 ViewModel / PostRepository |
| 30 | ブックマーク一覧 | GET | `/api/bookmarks?limit=20&cursor=...` | 必須 | クエリ `limit`, `cursor` | `{posts, nextCursor}`（camelCase） | Saved / PostRepository |
| 31 | Fresh 一覧 | GET | `/api/freshs?limit=20&cursor=...` | 必須 | クエリ `limit`, `cursor` | `{posts, nextCursor}`（camelCase） | Saved / PostRepository |
| 32 | 検索 v2 | GET | `/api/search/v2?q=<query>&tab=posts&limit=20` | 任意 | クエリ `q`, `tab`（`posts` / `users` / `games`）, `limit` | `{query, tab, posts, users, games, took_ms}` | Search / SearchRepository |
| 33 | タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | パス `tag`（`#` 除去）、クエリ `limit`, `cursor` | `{tag, posts, nextCursor}`（camelCase） | Search（タグタブ）/ SearchRepository |
| 34 | アーケードゲーム一覧 | GET | `/api/games?shuffle=true&limit=20&offset=<offset>&token=<token>` | 任意 | クエリ `shuffle`, `limit`, `offset`, `token`（任意で `cursor`） | `{games, hasMore, token, offset}`（camelCase） | Arcade / GameRepository |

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
| ゲームサムネイル / `thumbnail_key` | 非 null | `https://flaxia.app/api/images/{thumbnail_key}`（`MediaUrls.thumbnailUrl`） |
| アンケート画像 | `poll.imageKey` が非 null | `https://flaxia.app/api/images/{imageKey}`（`MediaUrls.imageUrl`） |
| レガシー GIF | `gif_key` が非 null | `https://flaxia.app/api/images/{gif_key}`（`MediaUrls.legacyGifUrl`） |

URL の組み立ては `util/MediaUrls.kt` に集約し、画面・ViewModel で文字列連結をしない。画像・サムネイル・アンケート画像は Coil で表示し、音声・動画・ドキュメントは PostCard で種類ラベルを表示したうえで、外部アプリ（`ACTION_VIEW`）で開く導線を提供する。アップロード系 API の `attachments` 入力は `{key, kind}` であり、投稿 DTO の `attachments[].r2_key` とは異なることに注意する。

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
| `gif_key` / `thumbnail_key` / `payload_key` / `swf_key` | `String?` | レガシー / ゲーム用メディアキー。`payload_key` / `swf_key` はゲーム投稿判定、`thumbnail_key` はサムネイル表示、`gif_key` は引用等のレガシー GIF に使用 |
| `fresh_count` / `reload_count` / `bookmark_count` / `reply_count` / `impressions` | `Int` | カウンタ |
| `parent_id` / `root_id` | `String?` | 返信階層 |
| `depth` | `Int` | スレッド深さ |
| `status` | `String?` | 投稿ステータス |
| `created_at` | `String` | ISO 8601 作成日時（カーソルに使用） |
| `quoted_post_id` / `quoted_post` | `String?` / `Post?` | 引用投稿（カード内で簡易表示） |
| `attachments` | `List<Attachment>` | `{r2_key, kind, position}`、`kind` は `image` / `audio` / `video` / `document` |
| `reactions` | `List<ReactionSummary>` | `{emoji, count, reacted, stamp_url}`。`stamp_url` はカスタムスタンプ表示用 |
| `poll` | `Poll?` | アンケート（`id`, `question`, `multipleChoice`, `endsAt`, `imageKey`, `options`, `userVote`, `expired`） |
| `ai_indexed` | `Boolean?` | AI インデックス済みか |
| `is_freshed` / `is_reloaded` / `is_bookmarked` | `Boolean` | ビューアのトグル状態 |

レスポンスラッパー・補助 DTO:

- `PostPage(posts: List<Post>, nextCursor: String? = null)`（`@SerialName("next_cursor")`）
- `ThreadResponse(root: Post, replies: List<Post>)`
- `SavedPostsPage(posts: List<Post>, nextCursor: String? = null)`（**camelCase** `nextCursor`。`GET /api/bookmarks` / `GET /api/freshs`）
- `ReactionSummary(emoji: String, count: Int, reacted: Boolean, stamp_url: String?)`
- `ReactionToggleResponse(emoji: String, reacted: Boolean, reactions: List<ReactionSummary>)`
- `Poll(id, question, multipleChoice, endsAt, imageKey, options: List<PollOption>, userVote: String?, expired: Boolean)`。`PollOption(id, poll_id, label, votes_count)` は **snake_case** の `poll_id` / `votes_count` を `@SerialName` で対応付け、それ以外の Poll 側は camelCase
- `PollVoteResponse(options: List<PollOption>, userVote: String?)`（単一 `optionId` 投票。期限前は変更可）
- `PostResponse(post: Post)`（`commit` / `updatePost` のレスポンス）
- アップロード / 編集 DTO:
  - `UploadFileSpec(filename, contentType?)`、`PreparePostRequest(files)`、`PreparedUpload(key, uploadUrl, kind)`、`PreparePostResponse(postId, uploads)`
  - `AttachmentInput(key, kind?)`、`CommitPostRequest(postId, text, attachments)`（**添付入力は `key` であり `r2_key` ではない**）
  - `PrepareReplyRequest(filename, contentType?)`、`PrepareReplyResponse(replyId, gifUploadUrl, gifKey)`、`ReplyCommitRequest(replyId, text, hashtags, gifKey?)`、`ReplyCommitResponse(reply)`
- `CreatePostRequest(text)` / `CreatePostResponse(id)`、`FreshResponse` / `ReloadResponse` / `BookmarkResponse`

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

- `UserResponse(user: User)`（`GET /api/me`、`GET /api/users/:username`、`PATCH /api/users/me`）
- `FollowResponse(following: Boolean, followersCount: Int?, followingCount: Int?)`
- `UpdateProfileRequest(display_name, bio)`（`display_name` は `@SerialName`、`bio` は最大 200 文字。表示名は最大 50 文字）
- `AvatarUploadResponse(success: Boolean, avatar_key: String?)`（`avatar_key` は `@SerialName`）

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

### 7.5 アーケード（`data/api/GameModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `ArcadeGame` | `id`, `postId`, `title`, `username`, `displayName`, `avatarKey`, `badgeType`, `type`, `payloadKey`, `thumbnailKey`, `freshCount`, `replyCount`, `bookmarkCount`, `impressions`, `isFreshed`, `isBookmarked`, `createdAt` | `GET /api/games` の要素。レスポンスは **camelCase** |
| `ArcadeGamePage` | `games: List<ArcadeGame>`, `hasMore: Boolean`, `token: String?`, `offset: Int` | ページネーションは `offset` と `token` を次回リクエストへ渡す。一覧の重複排除キーは `postId`（空の場合は `id`） |

ゲームプレイヤーは `https://sandbox.flaxia.app/game-loader/player?post=<postId>` を Android WebView で表示する。JavaScript・DOM Storage・フルスクリーン（`onShowCustomView`）を有効にし、`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` 以外のホストへの遷移は外部ブラウザ（`Intent.ACTION_VIEW`）へ委譲する。`allowFileAccess = false`、ファイルアクセス無効。ゲーム投稿は `Post.payloadKey` または `Post.swfKey` が存在する投稿を対象とし、PostCard にサムネイルと「ゲームをプレイ」ボタンを表示する。

### 7.6 検索（`data/api/SearchModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `SearchResponse` | `query: String`, `tab: String`, `posts: List<Post>`, `users: List<User>`, `games: List<Post>`, `took_ms: Long?` | `GET /api/search/v2` のレスポンス。`games` は `Post` の配列。`took_ms` は `@SerialName("took_ms")` |
| `TagPostsPage` | `tag: String`, `posts: List<Post>`, `nextCursor: String?` | `GET /api/tags/:tag/posts` のレスポンス。**camelCase** の `nextCursor` をカーソルとしてそのまま渡す |

検索画面は投稿（`tab=posts`）/ ユーザー（`users`）/ タグ（`GET /api/tags/:tag/posts`）/ ゲーム（`games`）の 4 タブを持ち、タグは入力先頭の `#` を除去して送信する。

## 8. 画面遷移

### 8.1 ナビゲーション構成

Navigation Compose で単一 Activity 内にルートを定義する。ルート名・引数定義・遷移ヘルパーは各 feature の `*Routes.kt`（`TimelineRoutes.kt` / `ThreadRoutes.kt` / `ProfileRoutes.kt` / `NotificationsRoutes.kt` / `AccountRoutes.kt` / `ArcadeRoutes.kt` / `SearchRoutes.kt` / `SavedRoutes.kt`）が所有し、`ui/navigation/FlaxiaNavHost.kt` は統合担当がそれらを接続する。ボトムバーは ホーム（タイムライン）/ アーケード / 通知 / アカウント の 4 タブ。

```text
Timeline (start) ← ホーム
 ├─ Bottom bar: ホーム / アーケード / 通知 / アカウント
 ├─ 検索アイコン ──────────────▶ Search
 │                               ├─ 投稿 / ユーザー / タグ / ゲーム（4 タブ）
 │                               └─ Post タップ ─▶ Thread / Profile / GamePlayer
 ├─ Post タップ ──────────────▶ Thread(postId)
 │                               ├─ 返信入力 ─成功─▶ Thread へ戻る
 │                               ├─ 所有者のみ 編集 / 削除（確認ダイアログ）
 │                               └─ ユーザー名 / アバター ─▶ Profile(username)
 ├─ FAB（新規投稿）───────────▶ Timeline 内の ComposerSheet（添付可）─成功─▶ タイムライン更新
 ├─ 投稿者アバター / 名前 ─────▶ Profile(username)
 ├─ 投稿カードの「ゲームをプレイ」▶ GamePlayer(postId)
 ├─ アーケード
 │    └─ ゲームカード ─────────▶ GamePlayer(postId) / Thread(postId) / Profile(username)
 ├─ 通知タブ
 │    └─ 通知タップ ──────────▶ Thread(postId)（post_id がある場合）
 │    └─ バックグラウンド通知トグル ─▶ WorkManager（15 分間隔）
 ├─ Account（アカウント）
 │    ├─ 未ログイン時 ─▶ ログイン / 新規登録（システムブラウザ）─▶ ディープリンクで復帰
 │    ├─ ログイン済み ─▶ 現在のユーザー表示、プロフィールへ遷移
 │    ├─ プロフィール編集 ─▶ ProfileEdit（account/edit）─▶ PATCH / avatar
 │    ├─ ブックマーク / Fresh 一覧 ─▶ Saved
 │    └─ ログアウト（確認ダイアログ）─▶ LoggedOut / 未ログイン状態へ
 ├─ 通知タップ（EXTRA_OPEN_NOTIFICATIONS）─▶ Notifications
 └─ Following タブ / 各トグル / リアクション / 投票 / 編集 / 削除 / フォロー（未ログイン時）─▶ Account（ログイン導線）
```

ルート一覧（定義は各 feature の `*Routes.kt`、接続は `ui/navigation/FlaxiaNavHost.kt`）:

| ルート | 引数 | 画面 |
|---|---|---|
| `timeline` | なし | TimelineScreen（`TimelineRoutes.kt`、ホームタブ） |
| `arcade` | なし | ArcadeScreen（`ArcadeRoutes.kt`、アーケードタブ） |
| `game/{postId}` | `postId` | GamePlayerScreen（`ArcadeRoutes.kt`） |
| `notifications` | なし | NotificationsScreen（`NotificationsRoutes.kt`、通知タブ） |
| `account` | なし | AccountScreen（`AccountRoutes.kt`、アカウントタブ。未ログイン時はログイン UI を表示） |
| `account/edit` | なし | ProfileEditScreen（`AccountRoutes.PROFILE_EDIT_ROUTE`） |
| `thread/{postId}` | `postId` | ThreadScreen（`ThreadRoutes.kt`） |
| `profile/{username}` | `username` | ProfileScreen（`ProfileRoutes.kt`） |
| `search` | なし | SearchScreen（`SearchRoutes.kt`） |
| `saved` | なし | SavedScreen（`SavedRoutes.kt`） |

新規投稿（ComposerSheet）と返信入力は独立したルートを持たず、それぞれ Timeline 画面と Thread 画面の UI として実装する。プロフィール編集は `ui/account/` パッケージ内にあり、ルートは `account/edit`。

### 8.2 ディープリンク

`MainActivity`（`launchMode="singleTask"`）が `onCreate` と `onNewIntent` の両方で Intent を処理する。`flaxia://auth/callback` を受け取った場合:

1. `AccountViewModel` / `AuthRepository` にコールバックを渡す。
2. `state` を検証し、`Exchanging` → `exchange` → `GET /api/me` の順に処理する。
3. 成功時はログイン UI を閉じて元の画面（未指定ならタイムライン）へ戻る。失敗時はアカウント画面にエラーと再試行を表示する。

### 8.3 ログイン導線

- 未ログインで認証必須操作を行った場合、操作を中断して `account` ルートへ遷移する。ログイン完了後は元の画面へ戻す。
- Following タブは未ログイン時に「ログインして Following を見る」旨の空状態とログインボタンを表示する（401 を都度連打しない）。
- 保存一覧・プロフィール編集・リアクション / 投票 / 編集 / 削除なども未ログイン時はログイン導線またはログイン要求メッセージを表示する。

### 8.4 通知タップからの遷移

バックグラウンド通知の `PendingIntent` は `MainActivity` 向けの Intent に `NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS = "open_notifications"`（true）を付与する。`MainActivity` の `onCreate` / `onNewIntent` で extra を検出すると extra を削除し、`openNotificationsSignal` をインクリメントして `FlaxiaNavHost`（`FlaxiaPulseRoot`）の `LaunchedEffect` 経由で `notifications` ルートへ遷移する。

## 9. ページネーションとカーソル

- タイムライン（Global / Following / ユーザー投稿）はすべてカーソル方式のページネーションを使う。
- 初回読み込み: `GET /api/posts?limit=20`（Following は `following=true`、ユーザー投稿は `username=<name>` を併用）。`cursor` は付けない。
- 追加読み込み: 直前のレスポンスの `next_cursor` を `cursor` クエリに設定して呼び出す。`next_cursor` が null または空文字なら終端とみなし、それ以上読み込まない。
- 保存済み投稿（`GET /api/bookmarks` / `GET /api/freshs`）とタグ投稿（`GET /api/tags/:tag/posts`）は **camelCase** の `nextCursor` を `cursor` にそのまま渡し、null / 空で終端。画面ごとにタブ切り替え時にリストとカーソルをリセットする。
- アーケード（`GET /api/games?shuffle=true&limit=20`）は `offset` と `token` を使う。初回は `offset` / `token` なし、追加読み込みでは前回レスポンスの `offset` / `token` を渡し、`hasMore` が false なら終端。取得結果は `postId`（空なら `id`）で重複排除して連結する。
- `cursor` はサーバーが返す不透明値としてそのまま渡し、クライアントで解釈・再生成しない。`limit` は 20 を基本とし、最大 50 を超えない。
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
- 通知一覧は `GET /api/notifications` を画面表示中は 60 秒間隔でポーリングする（`repeatOnLifecycle(STARTED)`。画面外では停止し、復帰時に即時更新する）。WebSocket は存在しない。
- バックグラウンド通知は WorkManager の周期処理（15 分間隔、`NetworkType.CONNECTED`、一意名 `flaxia_notification_poll`、`ExistingPeriodicWorkPolicy.UPDATE`）で `GET /api/notifications` を取得する。初回実行時は最新通知の `created_at`（通知がなければ現在時刻）を最終確認時刻として保存し、通知は出さない。以降は最終確認時刻より新しい未読通知があれば要約のローカル通知（チャンネル `flaxia_notifications`、小アイコン `ic_stat_notification`、通知 ID 1001）を投稿し、最終確認時刻を更新する。5xx / `IOException` は `Result.retry()`、その他は成功扱い。FCM は使用しない。

## 10. エラー処理・オフライン挙動

### 10.1 方針

- **オフラインキャッシュやミューテーションキューは持たない。** ネットワーク操作はオンライン前提とし、失敗時はエラー表示とリトライで対応する。書き込み（投稿・返信・トグル・フォロー）はキューに積まず、その場で失敗をユーザーに伝える。
- すべての HTTP 呼び出しを `ApiException` に正規化し、ViewModel がユーザー向けメッセージへ変換する。
- 画面ごとに `error` と `isLoading` を UI 状態に持ち、初回読み込み失敗は画面中央のエラー + 再試行、追加読み込み失敗はリスト下部のエラー + 再試行、操作失敗は `Snackbar` で通知する。
- 401 を受けた場合は `AuthState` を `LoggedOut` に遷移させ、ログイン導線を表示する（Following タブは未ログイン表示に切り替える）。リアクション・アンケート投票・編集・削除・保存一覧・プロフィール編集でも未ログイン時はログインを促す。
- 429 を受けた場合はメッセージを表示し、同一操作の連打を抑える（可能なら `Retry-After` を尊重）。通知ポーリングはエラー時に間隔を延ばす（例: 60 秒 → 120 秒 → 最大 300 秒、成功で 60 秒に戻す）。
- 410 `authentication_moved` は PKCE フローを使っていれば発生しないが、受信時は「ログイン方式が変更されました。再度ログインしてください」と表示してログイン画面へ誘導する。
- トグル操作（Fresh / Reload / Bookmark）は楽観的に UI を更新し、失敗時に元の状態へロールバックしてエラーを表示する。連打時は進行中のリクエストを無視するか順次処理する。リアクション・アンケート投票はレスポンスの `reactions` / `options` / `userVote` で該当投稿を更新し、二重実行を抑止する。
- 投稿・返信は送信中にボタンを無効化し、二重送信を防ぐ。失敗時は入力内容を保持したままエラーを表示する。添付の読み込み失敗・25MB 超過・件数超過は送信前 / 送信中にエラー表示する（選択時にファイルサイズが取得できる場合は事前に弾く）。
- 編集・削除は自分の投稿のみメニューを表示し、削除前に確認ダイアログを出す。編集失敗時はダイアログを閉じずエラーを表示し、削除成功時は一覧から除去（スレッドでは前画面へ戻る）する。
- バックグラウンド通知の Worker は 5xx と `IOException` で `Result.retry()`、その他の失敗は成功扱い。通知権限が拒否された場合は通知を投稿せず、画面側で許可を促すメッセージを表示する。

### 10.2 入力検証

- 投稿・返信テキストは 1–200 文字（`util/PostText.kt`）。空白のみの入力は送信不可。文字数は Kotlin の `String.length`（UTF-16 コード単位、JavaScript の `.length` と同等）で数え、サーバー側の制限と一致させる。改行を含む場合はカウンターに反映する。
- 200 文字を超える入力は送信ボタンを無効化し、残り文字数（超過時は超過分）を表示する。
- 投稿添付は画像・音声・動画・PDF（ドキュメント）のみ、最大 4 件、各 25MB。返信添付は 1 件、最大 25MB。MIME タイプは ContentResolver と拡張子から判定し、種類を `image` / `audio` / `video` / `document` に対応付ける。
- プロフィール編集は表示名（トリム後）1–50 文字、自己紹介 0–200 文字。アバターは 5MB 以下かつ `image/jpeg` / `image/png` / `image/gif` / `image/webp`。
- アンケートは期限切れ（`expired`）または未ログイン時は投票不可。投票済みでも期限前は別の選択肢へ変更できる。
- ユーザー名等のパス引数は `URLEncoder` / `HttpUrl.Builder.addPathSegment` で安全にエンコードする。タグ検索の `#` は送信前に除去する。

## 11. パフォーマンス・軽量性方針

- **依存最小化**: 必須ライブラリのみ（Compose、Lifecycle / Navigation、OkHttp、kotlinx.serialization、Coroutines、Coil、WorkManager）。Retrofit、Hilt / Koin、Room、Firebase / FCM 等は導入しない。Material Icons は `material-icons-core` のみを使う。WorkManager はバックグラウンド通知ポーリング専用に限定する。
- **単一モジュール**: `app` のみ。ビルド設定と依存管理を `gradle/libs.versions.toml` に集約する。
- **APK サイズ**: リリースビルドで R8（`isMinifyEnabled = true`、`isShrinkResources = true`）を有効化し、不要リソースを削減する。Coil は必要なコンポーネントのみを使い、アニメーション画像等の不要な拡張は追加しない。署名なしリリース APK（`app-release-unsigned.apk`）を出力する（サイズは依存追加に伴い変動する）。
- **画像**: Coil 3 + OkHttp ネットワーク層を利用し、メモリ / ディスクキャッシュを活用する。一覧では `AsyncImage` に表示サイズを指定してデコード負荷を抑え、アバターは円形クロップの共通コンポーネントにする。プレースホルダー / エラー画像を設定する。ゲームサムネイル・アンケート画像も同じく Coil で表示する。
- **ゲームプレイヤー**: WebView はゲームプレイヤー画面でのみ使用し、`sandbox.flaxia.app` のローダーに限定する。画面破棄時に `stopLoading` / `about:blank` / `destroy` で解放し、ファイルアクセスを無効化する。
- **リスト**: `LazyColumn` / `LazyVerticalGrid` に安定した `key`（投稿 ID、`postId` + インデックス等）を指定し、ページサイズは 20 件。スクロール末尾から一定件数手前で追加読み込みを開始する。
- **通信**: OkHttp のコネクションプールと HTTP/2 を共有する。ページネーションは 1 ページ 20 件に抑え、不要な再取得を避ける。通知の前面ポーリングは画面表示中のみ 60 秒間隔、バックグラウンドは WorkManager の 15 分間隔（ネットワーク接続時）で、バッテリーと通信量を抑える。
- **アップロード**: 添付は選択済みファイルをメモリへ読み込んでから prepare → PUT → commit する（最大 4 件 / 各 25MB の上限内）。アップロード URL はレスポンスの値をそのまま使い、絶対 URL は `https://flaxia.app` を基準に解決する。
- **UI**: 状態は ViewModel の `StateFlow` に集約し、Composable の再コンポーズ範囲を最小化する。画像以外の重い処理をメインスレッドで行わない（ファイル読み込みは `Dispatchers.IO`）。
- **起動**: 起動時に `GET /api/me` の結果を待たずに Global タイムラインの取得を並行して開始できるようにする（未ログインでも閲覧可能なため）。

## 12. セキュリティ

- **認証情報の扱い**: セッション Cookie は HttpOnly で、OkHttp の `CookieJar` によりアプリ専用領域（`SharedPreferences` `MODE_PRIVATE`、`android:allowBackup="false"`）へ保存する。Cookie、PKCE verifier、state、パスワード等をログ・クラッシュレポート・UI・URL に出力しない。リリースビルドでは HTTP ロギングインターセプタを無効化し、デバッグ時もヘッダー（`Cookie`、`Set-Cookie`）は出力しない。
- **ディープリンク検証**: `flaxia://auth/callback` の受信時に scheme / host / path を検証し、`state` が保存値と一致しない限り `code` を交換しない。state は十分なエントロピー（例: 32 バイトの Base64URL）で生成し、使用後は破棄する。PKCE は S256 のみを使用する。
- **接続先の制限**: API は `https://flaxia.app`、認可画面は `https://auth.flaxia.app`、ゲームプレイヤーは `https://sandbox.flaxia.app/game-loader/player?post=<postId>` のみを基本とする。WebView は `sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` への遷移のみ内部で許可し、それ以外のホストは外部ブラウザへ委譲する。ゲームプレイヤーで非公開 / 未公開投稿を読み込まない（公開ゲーム投稿の `postId` のみを渡す）。ユーザー入力や API レスポンス由来の URL をそのまま外部ブラウザで開かない（添付 URL は `util/MediaUrls.kt` の固定ベース URL + キーで生成し、アップロード URL は `https://flaxia.app` を基準に解決する）。WebView は `allowFileAccess = false`、JavaScript / DOM Storage のみ有効化し、ファイルアクセスや任意の HTTP コンテンツ読み込みを許可しない。平文 HTTP は使用しない（`usesCleartextTraffic="false"`）。
- **CSRF**: `Origin` ヘッダを付与しない（OkHttp の通常リクエストで通過する）。WebView による `Origin` 偽装や、認証必須 API に対する独自ヘッダ偽装は行わない。ゲームプレイヤーは独立したサンドボックスオリジンのローダーであり、アプリのセッションは使用しない。
- **ログアウト**: `POST /api/auth/logout` 後にローカル Cookie を確実に削除する。
- **アップロード / ローカル通知**: 添付・アバターの生バイナリやパス、Cookie をログに出力しない。アップロードはユーザーが選択したファイルのみを送信し、クライアント側の件数 / サイズ / MIME 制限を適用する。通知の有効化状態と最終確認時刻は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_push_prefs`）に保存し、秘匿情報を含めない。
- **依存とリソース**: 署名鍵・keystore・`local.properties`・`.env` 等をリポジトリに含めない（`.gitignore` 済み）。依存は公式ライブラリに限定し、バージョンは `libs.versions.toml` で固定する。
- **権限**: `INTERNET` と `POST_NOTIFICATIONS` のみを使用する。`POST_NOTIFICATIONS` は Android 13 以降でバックグラウンド通知を有効にする際に実行時要求し、ユーザーが許可しない限り通知を投稿しない。ファイル選択はシステムのピッカー（Storage Access Framework / `ActivityResultContracts`）を使うため、ストレージ・カメラ・位置情報権限は追加しない。
- **ライセンス**: 本プロジェクトは AGPL-3.0。派生配布時はソースの公開義務と著作権表示の維持に留意する。

## 13. テスト方針

### 13.1 JVM 単体テスト（`app/src/test/java/io/github/mikan256/flaxiapulse/...`）

純粋ロジックと API パースを中心にテストする。実行コマンドは `./gradlew testDebugUnitTest`。モデル・認証・ユーティリティ・メディア URL の JVM 単体テスト群（`app/src/test`）が整備されている。

- **認証まわり**（`data/auth/PkceTest.kt`、`data/auth/AuthCallbackTest.kt`）: RFC 7636 のテストベクタに一致する `code_challenge`（S256）の生成、verifier / state の長さ・文字種、state 不一致時の拒否、コールバック URL のパース（欠損・不正スキーム・host 違い）。
- **テキスト検証**（`util/PostTextTest.kt`）: 0 文字・空白のみ・1 文字・200 文字・201 文字、絵文字 / サロゲートペアを含む文字数、改行の扱い。
- **メディア URL**（`util/MediaUrlsTest.kt`）: `avatar_key == null` で `/api/images/default-avatar`、非 null で `/api/images/{key}`、attachment の `kind` ごとのパス、レガシー GIF / ヘッダー URL。
- **基本 JSON パース**（`data/api/ApiModelsTest.kt`）: 固定 JSON フィクスチャから `Post`、`PostPage`（`next_cursor` あり / なし）、`ThreadResponse`、`User`、`NotificationList`、`FollowResponse`、各トグルレスポンスをパースできること。未知フィールドの無視、null / 欠損のデフォルト値、`attachments` や `hashtags`（文字列 / 配列両対応）の扱い、返信 commit リクエストのシリアライズ。
- **拡張モデル**（`data/api/PostExpansionModelsTest.kt`）: `reactions` / `poll` を含む `Post`、`SavedPostsPage` の camelCase `nextCursor`、`ReactionToggleResponse`、`PollVoteResponse`、投稿 / 返信の prepare レスポンス、`gifKey` 付き返信 commit リクエスト。
- **アーケード**（`data/api/GameModelsTest.kt`）: camelCase の `ArcadeGamePage`、欠損フィールドのデフォルト値、nullable なサムネイル。
- **検索**（`data/api/SearchModelsTest.kt`）: 投稿 / ユーザー / ゲーム各タブの `SearchResponse`、camelCase `nextCursor` の `TagPostsPage`、空結果。
- **プロフィール**（`data/api/UserProfileModelsTest.kt`）: プロフィール更新レスポンス、アバター更新レスポンス、`UpdateProfileRequest` のシリアライズ。
- **日時整形**（`util/TimeFormatTest.kt`）: ISO 8601 日時の表示整形。
- **上限付き読み込み**（`util/BoundedReadTest.kt`）: 上限内 / 上限超過時の `readBytesBounded` の挙動。
- 今後の拡充候補: エラー変換（`ApiException`）、ページネーション、ViewModel / リポジトリの状態遷移（`kotlinx-coroutines-test`、必要なら OkHttp `Interceptor` によるフェイク応答）、Worker の初回 / 新着判定。

### 13.2 ビルド / 静的チェック

- `./gradlew assembleDebug` が成功すること。
- `./gradlew lintDebug` で重大な警告がないこと（致命的なものは解消する）。
- リリースビルド（`./gradlew assembleRelease`）で R8 が通り、リフレクション（kotlinx.serialization）関連のルールで必要なクラスが保持されること。

### 13.3 任意のエミュレータ / 実機スモークテスト

1. 未ログインで起動 → Global タイムラインが表示され、追加読み込みできる。ボトムナビの 4 タブ（ホーム / アーケード / 通知 / アカウント）が表示される。
2. Following タブ → ログイン導線が表示される。アーケード一覧が表示され、ゲームを選んでプレイヤー（WebView）が開く。
3. ログイン → システムブラウザで `auth.flaxia.app` が開き、認証後にアプリへ戻り、exchange 成功でユーザー名が表示される。
4. テキスト投稿（200 文字境界を含む）→ タイムラインに反映される。添付付き投稿（画像 / 音声等）が prepare → PUT → commit で成功し、カードに表示される。
5. スレッドを開いて返信（添付なし / 添付ありの両方）→ 返信が表示される。
6. Fresh / Reload / Bookmark をそれぞれトグルし、件数と状態が更新される。絵文字リアクションがトグルされ、アンケートに投票・変更できる。
7. 自分の投稿を編集（本文のみ）・削除（確認あり）→ 一覧に反映され、スレッド削除時は前画面へ戻る。
8. 検索画面で投稿 / ユーザー / タグ / ゲームを検索でき、タグは追加読み込みできる。
9. アカウント → 保存一覧（ブックマーク / Fresh のタブ切替・追加読み込み）、プロフィール編集（表示名・自己紹介・アバター）が動作する。
10. プロフィールでフォロー / フォロー解除が反映される。
11. 通知一覧が表示され、既読化で未読数が 0 になる。バックグラウンド通知トグルで権限要求（Android 13+）・有効化・ローカル通知のタップで通知タブ遷移を確認する。
12. ログアウト → Cookie がクリアされ未ログイン状態に戻る。
13. 機内モードで各操作を失敗させ、エラー表示とリトライが機能することを確認する。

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

- 完了: `./gradlew testDebugUnitTest`（モデル / 認証 / ユーティリティ等の JVM 単体テスト群）、`./gradlew assembleDebug`、`./gradlew assembleRelease`（R8 / リソース縮小有効、unsigned APK）、`./gradlew lintDebug` の確認（拡張フェーズの追加後に再確認する）。
- 完了: README / ドキュメント整備、スクリーンショットの `docs/screenshots/` 追加（タイムラインのライト / ダーク、スレッド、プロフィール、通知、アカウント / ログイン、拡張画面のアーケード / ゲームプレイヤー / 検索）。
- 残り: 実機 / エミュレータでの本番アカウントによるログイン〜認証必須機能のスモークテスト、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成、AGPL-3.0 表示の最終確認。

### M5: 拡張フェーズ（実装完了）

- 完了: アーケード / ゲームプレイヤー（`GameModels.kt` / `GameApi.kt` / `GameRepository.kt` / `ui/arcade/**` / `strings_arcade.xml` / `ic_arcade.xml`）。
- 完了: メディアアップロード（投稿 prepare / PUT / commit、返信 prepare / PUT / commit `gifKey`、アバター raw アップロード、Composer / Reply UI、Android のファイルピッカー）。
- 完了: 投稿の編集 / 削除（`PUT` / `DELETE`、PostCard のオーバーフローメニュー、Timeline / Thread / Profile / Search / Saved のダイアログと ViewModel 処理）。
- 完了: ブックマーク / Fresh 一覧（`GET /api/bookmarks` / `/api/freshs`、`ui/saved/**`、`strings_saved.xml`、アカウント画面からの導線）。
- 完了: 検索（`/api/search/v2`、`/api/tags/:tag/posts`、`ui/search/**`、`strings_search.xml`、タイムライン検索アイコン）。
- 完了: 絵文字リアクション（プリセット 16 種）とアンケート（単一選択投票、期限・結果表示）。
- 完了: プロフィール編集 / アバター更新（`account/edit`、`ProfileEditScreen/ViewModel`、`PATCH /api/users/me`、`POST /api/users/me/avatar`、保存後の `GET /api/me` 再取得）。
- 完了: バックグラウンド通知（WorkManager 2.12.0、`work/NotificationPollScheduler.kt` / `NotificationPollWorker.kt`、15 分間隔 CONNECTED、通知チャンネル `flaxia_notifications`、`ic_stat_notification`、`POST_NOTIFICATIONS`、通知タップで通知タブへ遷移、R8 で Worker クラス名を保持する `app/proguard-rules.pro` の keep ルール）。
- 追加テスト: `GameModelsTest.kt`、`PostExpansionModelsTest.kt`、`SearchModelsTest.kt`、`UserProfileModelsTest.kt` などを追加。
- 既知の制限 / 未実装: Flaxia Mail（E2EE Vault のパスワード由来 KEK が必要なためスキップ）、DM（上流で削除済み）、FCM による真のプッシュ（15 分間隔のローカル通知ポーリングで代替）、レガシー SWF ゲーム（`sandbox.flaxia.app` のローダー依存で動作しない場合がある）、Flaxia+ のアップロード上限判定（4 件 / 25MB 固定）、添付の編集、複数選択アンケート、称号 / 表示名色 / ヘッダー編集。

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
| ゲームプレイヤー WebView の安全性 | 任意 URL の読み込み、プライベート投稿の露出、ファイルアクセス | ゲームプレイヤーは公開ゲーム投稿の `postId` のみを `https://sandbox.flaxia.app/game-loader/player?post=<postId>` に渡す。`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` 以外は外部ブラウザへ委譲し、`allowFileAccess = false`、破棄時に WebView を解放する。 |
| メディアアップロードの上限・形式の不一致 | アップロード失敗、Flaxia+ との差異 | クライアント側で 4 件 / 25MB / 対応 MIME を検証し、サーバーエラーは `ApiException` でメッセージ表示する。Flaxia+ の 12 件 / 128MB 判定は未実装であることを制約として明記する。 |
| バックグラウンド通知の遅延・権限 | 新着通知が最大 15 分遅延、権限拒否で通知されない | WorkManager の 15 分間隔（OS の Doze / スケジュールにより遅延しうる）を前提とし、プッシュ通知ではない旨を明記する。画面表示中は 60 秒ポーリングを併用する。Android 13 以降は `POST_NOTIFICATIONS` をトグル操作時に要求し、拒否時は案内を表示する。 |
| Flaxia Mail / DM / FCM の未実装 | ユーザー期待との齟齬 | Mail は E2EE Vault の KEK が必要なため対象外、DM は上流削除済み、FCM はサーバー登録 `{type:"fcm", endpoint:<token>}` があるため将来追加可能と README / 本書に明記する。 |
| 上流の公開停止・利用規約変更 | アプリ利用不可 | 非公式クライアントである旨と利用者責任を README に明記する。API 変更時は速やかに追従または開発停止を判断する。 |

## 16. 将来拡張

拡張フェーズで実装済みの機能（アーケード / ゲームプレイヤー、メディアアップロード、編集 / 削除、ブックマーク / Fresh 一覧、検索、リアクション、アンケート、プロフィール編集、バックグラウンド通知）の先に検討する機能:

- **FCM による真のプッシュ通知**: 上流の FCM 登録 API（`{type:"fcm", endpoint:<token>}`）と Firebase Messaging を利用したリアルタイム通知。現状は WorkManager の 15 分間隔ローカル通知ポーリング。
- **Flaxia Mail**: E2EE Vault の解除（パスワード由来の KEK 導出）を含むメール機能。現状はユーザー判断でスキップ。
- **Flaxia+ の上限判定**: アップロードの 12 件 / 128MB などプラン別上限への対応。
- **その他**: リンクプレビュー、バグ報告 / 通報、カスタムスタンプ送信、複数選択アンケート、引用投稿の作成、トレンド / おすすめタイムライン、称号 / 表示名色 / ヘッダー画像の編集、テーマ設定の永続化、複数アカウント、ウィジェット、共有シート対応、レガシー SWF ゲーム対応。

## 並列開発戦略

開発速度を上げるため、本プロジェクトはサブエージェントを並列に動かすことを前提に、衝突を構造で防ぐ。詳細な所有権マップ・依頼テンプレート・タスクグラフ例は [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) を参照。

- **ワークストリーム分解**: Core 基盤（`FlaxiaApi.kt` エンジン部 / `Json.kt` / `ApiException.kt` / `data/auth/**` / `AuthCall.kt` / ビルド設定）、Post data、User data、Notification / Push、Auth / Account UI（ProfileEdit 含む）、Timeline UI、Thread UI、Profile UI、Arcade、Search、Saved、Shared UI、Integration、QA / Release に分ける。
- **インターフェース先行**: DTO（`*Models.kt`）、`FlaxiaApi` 拡張関数（`*Api.kt`）、Repository の suspend 関数、feature-local な `*Routes.kt` のルート名・引数、`strings_<feature>.xml` の文字列名を先に確定してから、各スライスを互いに素なパスで並列実装する。
- **共有ファイルは統合担当のみ**: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`AGENTS.md`、`docs/**`、`.opencode/**`。機能スライスはこれらを編集せず、変更が必要なら統合タスクへ依頼する。
- **タスクグラフによる依存管理**: `taskwrite` で「契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings）→ 検証・レビュー・QA」の依存関係を定義し、並列実行可能なタスクを同時に走らせる。ブロック時は理由を記録して統合担当へエスカレーションする。
- **検証とリリース**: スライス単位はコンパイル / テスト、統合後は `./gradlew testDebugUnitTest assembleDebug assembleRelease`（必要に応じて `lintDebug`）とエミュレータスモークで確認する。

### 現在の実装状況

- MVP M0–M3 および拡張フェーズ（M5）は実装済み。JVM 単体テスト群（モデル / 認証 / ユーティリティ / メディア URL）とデバッグ / リリースビルド（R8 有効の unsigned APK）を確認済み（拡張フェーズ後の最終確認は QA が実施）。
- ドキュメント（`README.md`、`docs/PLAN.md`、`AGENTS.md`、`docs/PARALLEL_DEVELOPMENT.md`）と `.opencode/opencode.jsonc` の instructions を更新済み。
- スクリーンショットは `docs/screenshots/` に追加済み（タイムラインのライト / ダーク、スレッド、プロフィール、通知、アカウント / ログイン、拡張画面のアーケード / ゲームプレイヤー / 検索）。
- 残タスク: 実機 / エミュレータでの本番アカウントによる認証必須機能のエンドツーエンド確認（ログイン、添付投稿、編集 / 削除、リアクション、アンケート、保存一覧、プロフィール編集、バックグラウンド通知、ゲームプレイ）、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成。
- 既知の制限: Flaxia Mail / DM / FCM は未実装（理由は 2.3 参照）、レガシー SWF ゲームは動作しない場合がある、アップロード上限は 4 件 / 25MB 固定、プロフィール編集は表示名 / 自己紹介 / アバターのみ。
