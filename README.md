# Flaxia Pulse

Flaxia の公開 REST API を利用する軽量 Android クライアント（Kotlin + Jetpack Compose）。

**ステータス:** MVP 実装済み（実機での本番ログイン確認・リリース署名は準備中）

## 概要

Flaxia（<https://flaxia.app/>）の公開 REST API を利用し、タイムライン閲覧・投稿・返信・リアクション・プロフィール・通知といった基本機能を Android ネイティブ UI で提供する軽量クライアントです。Web アプリの全機能ではなく、日常的な閲覧とテキストでのやり取りに絞った MVP を目指します。

## 機能（MVP）

- **タイムライン**: Global / Following タブ切り替え、カーソルページネーションによる追加読み込み、引っ張って更新
- **スレッド**: 投稿詳細と返信一覧の表示
- **認証**: システムブラウザ + PKCE（`auth.flaxia.app`）+ ディープリンク（`flaxia://auth/callback`）+ セッション Cookie 交換、ログアウト
- **投稿**: テキスト投稿（1–200 文字）、テキスト返信
- **リアクション**: Fresh / Reload / Bookmark のトグル
- **プロフィール**: ユーザー情報・投稿一覧の表示、フォロー / フォロー解除
- **通知**: 通知一覧の表示、60 秒間隔のポーリング、一括既読

### 非ゴール

ゲーム / アーケードプレイヤー、メディアアップロード、E2EE Vault、メール、DM、プッシュ通知、検索、ブックマーク / Fresh 一覧、投稿編集・削除などは MVP の対象外です。

## 技術スタック

| 項目 | 採用技術 |
|---|---|
| 言語 | Kotlin 2.5.0 |
| UI | Jetpack Compose + Material 3（Compose BOM 2026.12.00） |
| HTTP | OkHttp 5.5.1（Retrofit 不使用） |
| JSON | kotlinx.serialization 1.13.0 |
| 画像 | Coil 3.7.0 |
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
- リリース APK の出力先: `app/build/outputs/apk/release/app-release-unsigned.apk`（R8 / リソース縮小有効、約 1.9 MB）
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
| 現在のユーザー | GET | `/api/me` | 必須 | `{user: {...}}` |
| タイムライン（Global） | GET | `/api/posts?limit=20&cursor=...` | 任意 | 返信を除く |
| タイムライン（Following） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須 | 未ログインは 401 |
| ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | プロフィール画面で使用 |
| 投稿詳細 | GET | `/api/posts/:id` | 任意 | 投稿単体 |
| スレッド | GET | `/api/posts/:id/thread` | 任意 | `{root, replies}` |
| 投稿作成 | POST | `/api/posts` | 必須 | `{text}`（1–200 文字）→ `201 {id}` |
| 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | `{replyId, text, hashtags: []}` → `{reply}` |
| Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | `{freshed, is_freshed, fresh_count}` |
| Reload トグル | POST | `/api/posts/:id/reload` | 必須 | `{reloaded, is_reloaded, reload_count}` |
| Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | `{bookmarked, is_bookmarked, bookmark_count}` |
| ユーザープロフィール | GET | `/api/users/:username` | 任意 | `{user: {...}}` |
| フォロー | POST | `/api/users/:username/follow` | 必須 | `{following: true, followers_count, following_count}` |
| フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | `{following: false, ...}` |
| 通知一覧 | GET | `/api/notifications` | 必須 | `{notifications: [...], unread_count}` |
| 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | 60 秒ポーリングが上流の推奨（WebSocket なし） |

補足:

- **ページネーション**: `cursor` に前回レスポンスの `next_cursor`（ISO 8601 の `created_at`）を指定します。`limit` の最大値は 50 です。
- **画像 URL**: 添付画像は `/api/images/{r2_key}`、アバターは `/api/images/{avatar_key}`（`avatar_key` が `null` の場合は `/api/images/default-avatar`）。その他の添付は `/api/audio/...`、`/api/video/...`、`/api/documents/...` です。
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
│       │   │   ├── MainActivity.kt          # 単一 Activity・ディープリンク受信
│       │   │   ├── data/
│       │   │   │   ├── api/
│       │   │   │   │   ├── FlaxiaApi.kt     # HTTP エンジン（OkHttp）
│       │   │   │   │   ├── Json.kt          # FlaxiaJson 設定・共有シリアライザ
│       │   │   │   │   ├── ApiException.kt  # エラー変換
│       │   │   │   │   ├── PostModels.kt / UserModels.kt / NotificationModels.kt / AuthModels.kt
│       │   │   │   │   └── PostApi.kt / UserApi.kt / NotificationApi.kt / AuthApi.kt  # API 拡張
│       │   │   │   ├── auth/                # PKCE・CookieJar・認証状態（AuthManager）
│       │   │   │   └── repository/          # AuthCall（authedCall）・機能別 Repository
│       │   │   ├── ui/
│       │   │   │   ├── theme/               # Material 3 テーマ
│       │   │   │   ├── navigation/          # FlaxiaNavHost（統合担当）
│       │   │   │   ├── components/          # 共通 UI（Common.kt / PostCard.kt）
│       │   │   │   ├── timeline/            # TimelineScreen / ViewModel / Routes
│       │   │   │   ├── thread/              # ThreadScreen / ViewModel / Routes
│       │   │   │   ├── profile/             # ProfileScreen / ViewModel / Routes
│       │   │   │   ├── notifications/       # NotificationsScreen / ViewModel / Routes
│       │   │   │   └── account/             # AccountScreen / ViewModel / Routes（ログイン / ログアウト）
│       │   │   └── util/                    # MediaUrls.kt / TimeFormat.kt / PostText.kt
│       │   └── res/
│       │       ├── drawable/                # ic_*.xml
│       │       └── values/
│       │           ├── strings.xml          # 共通文字列
│       │           ├── strings_components.xml
│       │           └── strings_*.xml        # feature 別（timeline / thread / profile / notifications / account）
│       └── test/java/io/github/mikan256/flaxiapulse/  # JVM 単体テスト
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

## 免責事項

本アプリは非公式のサードパーティ製クライアントであり、Flaxia および TeamFlaxia とは関係ありません。「Flaxia」の名称・コンテンツ・API はそれぞれの権利者に帰属します。API 仕様は予告なく変更される可能性があり、本アプリの利用は自己責任でお願いします。

## ライセンス

GNU Affero General Public License v3.0（AGPL-3.0）。詳細は [LICENSE](LICENSE) を参照してください。

Copyright (c) Flaxia Pulse contributors.
