# Flaxia Pulse

Flaxia の公開 REST API を利用する軽量 Android クライアント（Kotlin + Jetpack Compose）。

**ステータス:** MVP および拡張フェーズ実装済み（実機での本番ログイン確認・リリース署名は準備中。一部機能に制限あり）

## 概要

Flaxia（<https://flaxia.app/>）の公開 REST API を利用し、タイムライン閲覧・投稿・返信・リアクション・プロフィール・通知といった基本機能に加え、アーケード / ゲームプレイヤー、メディア添付、投稿の編集・削除、絵文字リアクション、アンケート、検索、ブックマーク / Fresh 一覧、プロフィール編集、バックグラウンドのローカル通知を Android ネイティブ UI で提供する軽量クライアントです。Web アプリの全機能を再実装するのではなく、Android らしい操作感と軽量性を優先します。

## 機能一覧

- **ナビゲーション**: ボトムナビ 4 タブ（ホーム / アーケード / 通知 / アカウント）
- **タイムライン**: Global / Following タブ切り替え、カーソルページネーションによる追加読み込み、引っ張って更新、トップバーからの検索遷移
- **スレッド**: 投稿詳細と返信一覧の表示、テキスト + 添付 1 件の返信
- **認証**: システムブラウザ + PKCE（`auth.flaxia.app`）+ ディープリンク（`flaxia://auth/callback`）+ セッション Cookie 交換、ログアウト
- **投稿**: テキスト投稿（1–200 文字）、画像・音声・動画・ドキュメントの添付（最大 4 件 / 各 25MB、クライアント側上限）、テキスト返信 + 画像等 1 件の添付
- **投稿の編集・削除**: 自分の投稿のオーバーフローメニューから本文編集（添付は保持）・削除（確認ダイアログあり）
- **リアクション**: Fresh / Reload / Bookmark のトグルに加え、16 種のプリセット絵文字リアクションチップ + スタンプ画像表示（既存リアクションの表示のみ）
- **アンケート**: 投稿内の投票カード、単一選択での投票・変更（期限前）、結果と進捗バー表示
- **検索**: 投稿 / ユーザー / タグ / ゲームの 4 タブ検索（`/api/search/v2` とタグ投稿一覧のカーソルページネーション）
- **ブックマーク / Fresh 一覧**: アカウント画面から遷移する保存済み投稿一覧（2 タブ、カーソルページネーション）
- **アーケード / ゲームプレイヤー**: 2 列グリッドのゲーム一覧（offset / token ページネーション、postId で重複排除）、`sandbox.flaxia.app` のゲームローダーを WebView で表示。ゲーム投稿カードからの「ゲームをプレイ」導線
- **プロフィール**: ユーザー情報・投稿一覧の表示、フォロー / フォロー解除、アカウント画面からのプロフィール編集（表示名 ≤50 文字・自己紹介 ≤200 文字）とアバター画像アップロード（≤5MB、JPEG / PNG / GIF / WebP）
- **通知**: 通知一覧の表示、画面表示中の 60 秒間隔ポーリング、一括既読。通知画面のトグルでバックグラウンド通知を有効化すると WorkManager が 15 分間隔（ネットワーク接続時）で新着を確認し、ローカル通知（チャンネル `flaxia_notifications`）を投稿。タップで通知タブを開く。Android 13 以降は `POST_NOTIFICATIONS` 権限を要求
- **アカウント**: ログイン / 新規登録 / ログアウト、プロフィール編集・保存一覧への導線

### 非ゴール・未実装機能と制約

- **Flaxia Mail**: E2EE Vault の解除にパスワード由来の KEK が必要なため、ユーザー判断でスキップ（未実装）。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager による 15 分間隔のローカル通知ポーリングで代替。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しているため、将来 FCM を追加する余地はある。
- **その他未実装**: リンクプレビュー、バグ報告 / 通報、カスタムスタンプ送信（受信したスタンプ画像の表示のみ）、称号 / 表示名色 / ヘッダー画像の編集、課金 / Flaxia+ 判定、Vault、管理画面、マルチプレイ。
- **メディアアップロードの制限**: 投稿は最大 4 件 / 各 25MB をクライアント側で固定。Flaxia+ の上限（12 件 / 128MB）判定は行わない。
- **投稿編集**: 本文テキストのみ変更可能。添付の追加・削除はできない（既存添付は保持される）。
- **リアクション / アンケート**: リアクションはプリセット絵文字 16 種のトグル。カスタムスタンプは表示のみ。アンケートは単一選択投票（`optionId` 1 件）で、期限前は投票先を変更できる。
- **ゲームプレイヤー**: `https://sandbox.flaxia.app/game-loader/player?post=<postId>` に依存。zip / HTML 形式が対象で、レガシー SWF は動作しない場合がある。
- **プロフィール編集**: 表示名・自己紹介・アバターのみ対応。

## 技術スタック

| 項目 | 採用技術 |
|---|---|
| 言語 | Kotlin 2.5.0 |
| UI | Jetpack Compose + Material 3（Compose BOM 2026.12.00） |
| HTTP | OkHttp 5.5.1（Retrofit 不使用） |
| JSON | kotlinx.serialization 1.13.0 |
| 画像 | Coil 3.7.0 |
| バックグラウンド処理 | WorkManager 2.12.0（15 分間隔のローカル通知ポーリング。FCM なし） |
| アーキテクチャ | ViewModel + StateFlow、単一モジュール `app` |
| ビルド | Android Gradle Plugin 9.5.3 / Gradle 9.9.4（Gradle Wrapper） |
| SDK | minSdk 26、compileSdk（minor 1）/ targetSdk 37 |
| リリース | R8 有効（`isMinifyEnabled` / `isShrinkResources`）、現状は署名なし |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |

## 必要環境

- JDK 21
- Android SDK Platform 37 / Build-Tools 37.0.0
- Gradle Wrapper（リポジトリ同梱の `./gradlew` を使用）
- `ANDROID_HOME` 環境変数、または `local.properties` の `sdk.dir`

## ビルドとインストール

```bash
# Android SDK の場所を指定（環境に合わせて変更してください）
export ANDROID_HOME="$HOME/Android/Sdk"

# デバッグ APK をビルド
./gradlew assembleDebug

# リリース APK をビルド（R8 有効、現状は署名なしの unsigned APK）
./gradlew assembleRelease

# 接続済みの実機 / エミュレータへインストール
./gradlew installDebug
```

- デバッグ APK の出力先: `app/build/outputs/apk/debug/app-debug.apk`
- リリース APK の出力先: `app/build/outputs/apk/release/app-release-unsigned.apk`（R8 / リソース縮小有効）
- `installDebug` には `adb devices` で認識される端末が必要です。
- `local.properties` はローカル環境専用のファイルであり、Git 管理外です。`ANDROID_HOME` を設定しない場合は `local.properties` に `sdk.dir=/path/to/Android/Sdk` を記述してください。

その他の確認コマンド:

```bash
./gradlew testDebugUnitTest   # JVM 単体テスト
./gradlew lintDebug           # Android Lint
```

## 認証フロー

Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）です。旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返すため、本アプリは **PKCE + ディープリンク方式のみ** を実装します。

1. アプリが PKCE の `code_verifier` と `code_challenge`（S256）、および `state` を生成して端末内に一時保存する
2. システムブラウザで認可画面 `https://auth.flaxia.app/login?code_challenge=<S256>&state=<...>&return_uri=flaxia://auth/callback&lang=ja&theme=light|dark` を開く（新規登録時は任意で `mode=register` を付与）
3. ログイン完了後、`flaxia://auth/callback?code=...&state=...` へリダイレクトされ、アプリが起動する
4. アプリが `state` を検証し、`POST /api/auth/flaxia/exchange` に `{code, verifier}` を送信する → `200 {"success":true}` と `Set-Cookie: session=...`
5. セッション Cookie（HttpOnly）を OkHttp の `CookieJar` でアプリ専用領域に永続化する
6. ログアウトは `POST /api/auth/logout`、ログイン中のユーザー情報は `GET /api/me` で取得する

補足:

- 認証は HttpOnly のセッション Cookie で行われ、アプリ側でトークンを保持・表示することはありません。
- 変更系リクエストに `Origin` ヘッダは不要です（付与しません）。サーバーの CSRF ミドルウェアは `Origin` が許可リスト外の場合、または `Sec-Fetch-Site: cross-site` の場合に拒否しますが、ネイティブの OkHttp リクエストは該当しません。
- ディープリンク `flaxia://auth/callback` の intent-filter は `app/src/main/AndroidManifest.xml` に定義されています。

## API 利用一覧

ベース URL: `https://flaxia.app`（認証画面のみ `https://auth.flaxia.app`）。認証列の「任意」は未ログインでも利用できるが、ログイン時はセッション Cookie が付与されることを示します。

| 用途 | メソッド | パス | 認証 | 備考 |
|---|---|---|---|---|
| ログイン交換 | POST | `/api/auth/flaxia/exchange` | 不要 | `{code, verifier}` → `200 {"success":true}` + セッション Cookie |
| ログアウト | POST | `/api/auth/logout` | 必須 | セッションを破棄 |
| 現在のユーザー | GET | `/api/me` | 必須 | `{user: {...}}`（プロフィール編集・アバター更新後の再取得にも使用） |
| タイムライン（Global） | GET | `/api/posts?limit=20&cursor=...` | 任意 | 返信を除く |
| タイムライン（Following） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須 | 未ログインは 401 |
| ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | プロフィール画面で使用 |
| 投稿詳細 | GET | `/api/posts/:id` | 任意 | 投稿単体 |
| スレッド | GET | `/api/posts/:id/thread` | 任意 | `{root, replies}` |
| 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | `{text}`（1–200 文字）→ `201 {id}` |
| 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | `{files:[{filename, contentType?}]}` → `{postId, uploads:[{key, uploadUrl, kind}]}` |
| 添付バイナリアップロード | PUT | `uploadUrl`（レスポンスの URL をそのまま解決） | 必須 | 生バイナリ + `Content-Type`。投稿は最大 4 件 / 各 25MB（クライアント上限） |
| 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | `{postId, text, attachments:[{key, kind}]}` → `{post}` |
| 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | `{replyId, text, hashtags: [], gifKey?}` → `{reply}` |
| 返信添付 prepare | POST | `/api/posts/:id/replies/prepare` | 必須 | `{filename, contentType?}` → `{replyId, gifUploadUrl, gifKey}` |
| 投稿編集 | PUT | `/api/posts/:id` | 必須 | `{text}` → `{post}`（本文のみ。添付は保持） |
| 投稿削除 | DELETE | `/api/posts/:id` | 必須 | 自分の投稿のみ |
| Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | `{freshed, is_freshed, fresh_count}` |
| Reload トグル | POST | `/api/posts/:id/reload` | 必須 | `{reloaded, is_reloaded, reload_count}` |
| Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | `{bookmarked, is_bookmarked, bookmark_count}` |
| リアクショントグル | POST | `/api/posts/:id/reactions` | 必須 | `{emoji}` → `{emoji, reacted, reactions}`（プリセット絵文字 16 種） |
| アンケート投票 | POST | `/api/polls/:pollId/vote` | 必須 | `{optionId}` → `{options, userVote}`（単一選択。期限前は変更可） |
| ブックマーク一覧 | GET | `/api/bookmarks?limit=20&cursor=...` | 必須 | `{posts, nextCursor}`（camelCase） |
| Fresh 一覧 | GET | `/api/freshs?limit=20&cursor=...` | 必須 | `{posts, nextCursor}`（camelCase） |
| 検索 | GET | `/api/search/v2?q=&tab=posts&limit=20` | 任意 | `{query, tab, posts, users, games, took_ms}`。`tab` は `posts` / `users` / `games` |
| タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | `{tag, posts, nextCursor}`（`#` は除去して送信） |
| アーケードゲーム一覧 | GET | `/api/games?shuffle=true&limit=20&offset=<offset>&token=<token>` | 任意 | `{games, hasMore, token, offset}`（camelCase。`postId` で重複排除） |
| ユーザープロフィール | GET | `/api/users/:username` | 任意 | `{user: {...}}` |
| プロフィール編集 | PATCH | `/api/users/me` | 必須 | `{display_name (≤50), bio (≤200)}` → `{user}` |
| アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ（≤5MB、JPEG / PNG / GIF / WebP）→ `{success, avatar_key?}` |
| フォロー | POST | `/api/users/:username/follow` | 必須 | `{following: true, followers_count, following_count}` |
| フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | `{following: false, ...}` |
| 通知一覧 | GET | `/api/notifications` | 必須 | `{notifications: [...], unread_count}`。画面表示中は 60 秒ポーリング、バックグラウンドは WorkManager が 15 分間隔で取得 |
| 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | 一括既読 |

補足:

- **ページネーション**: `cursor` に前回レスポンスのページネーション値を指定します。投稿一覧（`/api/posts`、`/api/tags/:tag/posts`、`/api/bookmarks`、`/api/freshs`）は `limit` 最大 50、`/api/posts` は `next_cursor`（snake_case）、保存一覧・タグ投稿は `nextCursor`（camelCase）をそのまま渡します。アーケードは `offset` / `token` を次ページに渡します。
- **画像 URL**: 添付画像は `/api/images/{r2_key}`、アバターは `/api/images/{avatar_key}`（`avatar_key` が `null` の場合は `/api/images/default-avatar`）。その他の添付は `/api/audio/...`、`/api/video/...`、`/api/documents/...` です。サムネイル（`thumbnail_key` / ゲーム）、アンケート画像（`imageKey`）、レガシー `gifKey` は共通ヘルパー（`util/MediaUrls.kt`）で生成します。
- **メディアアップロード**: 投稿は `POST /api/posts/prepare` → `PUT uploadUrl`（生バイナリ + `Content-Type`）→ `POST /api/posts/commit` の順。返信は `POST /api/posts/:id/replies/prepare` → PUT → `POST /api/posts/:id/replies/commit`（`gifKey` を指定、添付は 1 件）。アバターは `POST /api/users/me/avatar` に生バイナリを送信します。コミット時の添付要素は `{key, kind}` で、投稿 DTO の `attachments[].r2_key` とはフィールド名が異なります。クライアント上限は投稿 4 件 / 各 25MB、アバター 5MB です。編集は本文のみ（添付は保持）。
- **検索 / アーケード**: 検索は `/api/search/v2`（`tab=posts` / `users` / `games`）とタグ別 `/api/tags/:tag/posts` を使い、画面では投稿 / ユーザー / タグ / ゲームの 4 タブを提供します。アーケードは `GET /api/games?shuffle=true&limit=20&offset=...&token=...`（レスポンスは camelCase）で取得し、ゲームプレイヤーは `https://sandbox.flaxia.app/game-loader/player?post=<postId>` を WebView（JavaScript / DOM Storage / フルスクリーン対応、`*.flaxia.app` 以外のホストは外部ブラウザへ委譲）で読み込みます。
- **バックグラウンド通知**: 通知画面のトグルで有効化すると WorkManager の 15 分間隔（ネットワーク接続時）の周期処理が `GET /api/notifications` を取得し、新着の未読通知があればローカル通知（チャンネル `flaxia_notifications`、通知 ID 1001）を表示します。Android 13 以降は `POST_NOTIFICATIONS` の実行時許可が必要です。Firebase / FCM は使用しません。
- **エラー**: レスポンスは `{"error":"message"}` 形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返ります。
- **User-Agent**: 全リクエストに `User-Agent: FlaxiaPulse/<version>` を付与します。

## プロジェクト構成

```text
flaxia-pulse/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/io/github/mikan256/flaxiapulse/
│       │   │   ├── FlaxiaPulseApp.kt        # Application + AppContainer（統合担当）
│       │   │   ├── MainActivity.kt          # 単一 Activity・ディープリンク / 通知タップ受信
│       │   │   ├── data/
│       │   │   │   ├── api/
│       │   │   │   │   ├── FlaxiaApi.kt     # HTTP エンジン（OkHttp）
│       │   │   │   │   ├── Json.kt          # FlaxiaJson 設定・共有シリアライザ
│       │   │   │   │   ├── ApiException.kt  # エラー変換
│       │   │   │   │   ├── PostModels.kt / UserModels.kt / NotificationModels.kt / AuthModels.kt
│       │   │   │   │   ├── GameModels.kt    # ArcadeGame / ArcadeGamePage（camelCase）
│       │   │   │   │   ├── SearchModels.kt  # SearchResponse / TagPostsPage
│       │   │   │   │   └── PostApi.kt / UserApi.kt / NotificationApi.kt / AuthApi.kt / GameApi.kt / SearchApi.kt  # API 拡張
│       │   │   │   ├── auth/                # PKCE・CookieJar・認証状態（AuthManager）
│       │   │   │   └── repository/          # AuthCall / Auth / Post / User / Notification / Game / Search Repository
│       │   │   ├── ui/
│       │   │   │   ├── theme/               # Material 3 テーマ
│       │   │   │   ├── navigation/          # FlaxiaNavHost（統合担当、4 タブボトムバー）
│       │   │   │   ├── components/          # 共通 UI（Common.kt / PostCard.kt: 編集・削除・リアクション・投票・ゲーム）
│       │   │   │   ├── timeline/            # TimelineScreen / ViewModel / Routes（添付投稿・編集・削除）
│       │   │   │   ├── thread/              # ThreadScreen / ViewModel / Routes（添付返信・編集・削除）
│       │   │   │   ├── profile/             # ProfileScreen / ViewModel / Routes
│       │   │   │   ├── notifications/       # NotificationsScreen / ViewModel / Routes（バックグラウンド通知トグル）
│       │   │   │   ├── account/             # AccountScreen / ViewModel / Routes + ProfileEditScreen / ViewModel
│       │   │   │   ├── arcade/              # ArcadeScreen / ViewModel / Routes + GamePlayerScreen（WebView）
│       │   │   │   ├── search/              # SearchScreen / ViewModel / Routes
│       │   │   │   └── saved/               # SavedScreen / ViewModel / Routes（ブックマーク / Fresh）
│       │   │   ├── util/                    # MediaUrls.kt / TimeFormat.kt / PostText.kt / BoundedRead.kt
│       │   │   └── work/                    # NotificationPollScheduler.kt / NotificationPollWorker.kt
│       │   └── res/
│       │       ├── drawable/                # ic_*.xml（ic_arcade / ic_attach / ic_stat_notification 等）
│       │       └── values/
│       │           ├── strings.xml          # 共通文字列（ナビゲーションラベル等）
│       │           ├── strings_components.xml
│       │           └── strings_*.xml        # feature 別（timeline / thread / profile / notifications / account / arcade / search / saved）
│       └── test/java/io/github/mikan256/flaxiapulse/  # JVM 単体テスト（モデル・PKCE・ユーティリティ・メディア URL）
├── docs/
│   ├── PLAN.md
│   ├── PARALLEL_DEVELOPMENT.md              # 並列開発ガイド
│   └── screenshots/                         # スクリーンショット
├── gradle/
│   └── libs.versions.toml
├── .opencode/
│   ├── opencode.jsonc
│   └── tui.json
├── AGENTS.md
├── LICENSE
└── README.md
```

## ドキュメント

- [docs/PLAN.md](docs/PLAN.md) — 実装計画書（スコープ、認証フロー、API マッピング、データモデル、テスト方針、マイルストーンなど）
- [docs/PARALLEL_DEVELOPMENT.md](docs/PARALLEL_DEVELOPMENT.md) — 並列開発ガイド（機能スライス所有権マップ、共有ファイル規則、サブエージェント依頼テンプレート、タスクグラフ）
- [AGENTS.md](AGENTS.md) — コーディングエージェント向けのガイドライン
- 上流リポジトリ [TeamFlaxia/flaxia](https://github.com/TeamFlaxia/flaxia) の参考ドキュメント:
  - [docs/developer/rest-api.md](https://github.com/TeamFlaxia/flaxia/blob/main/docs/developer/rest-api.md)
  - [docs/api.md](https://github.com/TeamFlaxia/flaxia/blob/main/docs/api.md)
  - [docs/auth-redirect.md](https://github.com/TeamFlaxia/flaxia/blob/main/docs/auth-redirect.md)
  - [docs/auth-authority-transition.md](https://github.com/TeamFlaxia/flaxia/blob/main/docs/auth-authority-transition.md)

### 開発体制

本プロジェクトは機能スライス単位の並列サブエージェント開発を前提としています。担当スライスと編集禁止パスを明記し、共有ファイルは統合担当のみが編集します。詳細は [docs/PARALLEL_DEVELOPMENT.md](docs/PARALLEL_DEVELOPMENT.md) を参照してください。

## スクリーンショット

### タイムライン（ライト）

<img src="docs/screenshots/timeline-light.png" width="360" alt="タイムライン（ライト）">

### タイムライン（ダーク）

<img src="docs/screenshots/timeline-dark.png" width="360" alt="タイムライン（ダーク）">

### スレッド

<img src="docs/screenshots/thread-light.png" width="360" alt="スレッド">

### プロフィール

<img src="docs/screenshots/profile-light.png" width="360" alt="プロフィール">

### 通知（未ログイン）

<img src="docs/screenshots/notifications-light.png" width="360" alt="通知（未ログイン）">

### アカウント / ログイン（未ログイン）

<img src="docs/screenshots/account-light.png" width="360" alt="アカウント / ログイン（未ログイン）">

### アーケード

<img src="docs/screenshots/arcade-light.png" width="360" alt="アーケード">

### ゲームプレイヤー

<img src="docs/screenshots/game-light.png" width="360" alt="ゲームプレイヤー">

### 検索

<img src="docs/screenshots/search-light.png" width="360" alt="検索">

## 免責事項

本アプリは非公式のサードパーティ製クライアントであり、Flaxia および TeamFlaxia とは関係ありません。「Flaxia」の名称・コンテンツ・API はそれぞれの権利者に帰属します。API 仕様は予告なく変更される可能性があり、本アプリの利用は自己責任でお願いします。

## ライセンス

GNU Affero General Public License v3.0（AGPL-3.0）。詳細は [LICENSE](LICENSE) を参照してください。

Copyright (c) Flaxia Pulse contributors.
