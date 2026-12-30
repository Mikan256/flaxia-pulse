# Flaxia Pulse 並列開発ガイド

このドキュメントは、サブエージェントを並列に動かして Flaxia Pulse の開発速度を上げるための実践ルールをまとめたものです。作業開始前に必ず [AGENTS.md](../AGENTS.md) とあわせて確認してください。

## 目的

- 複数のサブエージェントが同時に作業しても、ファイル競合やビルド破損を構造的に防ぐ。
- 機能追加・修正のたびに「誰がどのファイルを所有するか」を機械的に判断できるようにする。
- 調査・実装・レビュー・検証を並列化し、統合担当（親セッション）の待ち時間を最小化する。

## 設計の考え方

1. **機能スライス（feature slice）ごとにファイルを分離する**  
   画面・ViewModel・ルート定義・文字列・データモデル・API 拡張・リポジトリを機能単位でまとめ、別機能のファイルを触らずに変更を完結できるようにする。
2. **コア契約と機能実装を分離する**  
   HTTP エンジン（`FlaxiaApi.kt`）、JSON 設定（`Json.kt`）、エラー変換（`ApiException.kt`）、認証基盤（`data/auth/**`）、認証付き呼び出しヘルパー（`repository/AuthCall.kt`）は安定したコア契約として扱い、機能側はそれを利用するだけにする。
3. **API は domain 別の extension ファイルに分ける**  
   `FlaxiaApi` 本体は HTTP 実行だけを担当し、`PostApi.kt` / `UserApi.kt` / `NotificationApi.kt` / `AuthApi.kt` が `FlaxiaApi` の拡張関数としてエンドポイントを定義する。機能追加で `FlaxiaApi.kt` を編集しない。
4. **repository は機能別に分ける**  
   `AuthRepository.kt` / `PostRepository.kt` / `UserRepository.kt` / `NotificationRepository.kt` に分割し、認証必須呼び出しは `repository/AuthCall.kt` の `authedCall`（`sessionVersion` と stale 401 ガード付き）を通す。
5. **ルートは feature-local な `*Routes.kt` に置く**  
   各画面パッケージに `TimelineRoutes.kt`、`ThreadRoutes.kt`、`ProfileRoutes.kt`、`NotificationsRoutes.kt`、`AccountRoutes.kt` を置き、ルート名・引数定義・遷移ヘルパーを機能側で所有する。`ui/navigation/FlaxiaNavHost.kt` は統合担当が単独で編集する。
6. **文字列は feature-local な `strings_*.xml` に分ける**  
   共通文字列は `res/values/strings.xml`、共通コンポーネント用は `strings_components.xml`、機能固有は `strings_timeline.xml` / `strings_thread.xml` / `strings_profile.xml` / `strings_notifications.xml` / `strings_account.xml` に追加する。
7. **共有ファイルは統合担当が単独編集する**  
   `FlaxiaPulseApp.kt` / `AppContainer`、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、ビルド設定、テーマ、共通 strings などは機能スライスからは編集しない。

### 目標とするコード構成

以降、`app/src/main/java/io/github/mikan256/flaxiapulse/` を `.../` と略記します。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
  FlaxiaPulseApp.kt              # Application + AppContainer（統合担当）
  MainActivity.kt                # ディープリンク受信 + Compose ホスト（統合担当）
  data/
    api/
      ApiException.kt
      Json.kt                    # FlaxiaJson 設定 + 共有シリアライザ
      PostModels.kt              # Post / Attachment / PostPage / ThreadResponse / 作成・返信・トグル DTO
      UserModels.kt              # User / UserResponse / FollowResponse
      NotificationModels.kt      # NotificationItem / Actor / List
      AuthModels.kt              # ExchangeRequest / Response
      FlaxiaApi.kt               # HTTP エンジン（Call.await、execute/get/post ヘルパー）
      AuthApi.kt                 # FlaxiaApi 拡張: exchange / me / logout
      PostApi.kt                 # FlaxiaApi 拡張: getPosts / getPost / getThread / createPost / createReply / toggle*
      UserApi.kt                 # FlaxiaApi 拡張: getUser / follow / unfollow
      NotificationApi.kt         # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
    auth/
      Pkce.kt, AuthState.kt, CookieStore.kt, AuthManager.kt
    repository/
      AuthCall.kt                # authedCall(authManager)（sessionVersion / stale-401 ガード）
      AuthRepository.kt
      PostRepository.kt
      UserRepository.kt
      NotificationRepository.kt
  ui/
    theme/                       # Color.kt / Theme.kt / Type.kt
    navigation/FlaxiaNavHost.kt  # 統合担当: NavHost + ボトムバー
    components/                  # Common.kt / PostCard.kt
    timeline/                    # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt
    thread/                      # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt
    profile/                     # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt
    notifications/               # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt
    account/                     # AccountScreen.kt / AccountViewModel.kt / AccountRoutes.kt
  util/                          # MediaUrls.kt / TimeFormat.kt / PostText.kt
app/src/main/res/values/
  strings.xml（共通）, strings_components.xml, strings_timeline.xml, strings_thread.xml,
  strings_profile.xml, strings_notifications.xml, strings_account.xml
```

## ワークストリームと所有権マップ

| ワークストリーム | 主な所有パス（編集可） | 備考 / 重複 |
|---|---|---|
| Core 基盤 | `.../data/api/FlaxiaApi.kt`（エンジン部のみ）, `Json.kt`, `ApiException.kt`, `.../data/auth/**`, `.../repository/AuthCall.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `AndroidManifest.xml`, `app/proguard-rules.pro` | `FlaxiaPulseApp.kt` / `MainActivity.kt` / `FlaxiaNavHost.kt` は Integration と共有。初期構築は Core、以後の変更は Integration 担当のみ。`FlaxiaApi.kt` にエンドポイントを追記しない（拡張ファイル側へ）。 |
| Post data | `.../data/api/PostModels.kt`, `PostApi.kt`, `.../repository/PostRepository.kt` | `FlaxiaApi.kt` / `AuthCall.kt` の契約に依存。UI スライスからは直接編集されない。 |
| User data | `.../data/api/UserModels.kt`, `UserApi.kt`, `.../repository/UserRepository.kt` | Post data と独立。Profile UI が利用。 |
| Notification | `.../data/api/NotificationModels.kt`, `NotificationApi.kt`, `.../repository/NotificationRepository.kt`, `.../ui/notifications/**`, `res/values/strings_notifications.xml`, `NotificationsRoutes.kt` | 通知の data + UI を 1 スライスとして所有。 |
| Auth / Account UI | `.../data/api/AuthModels.kt`, `AuthApi.kt`, `.../repository/AuthRepository.kt`, `.../ui/account/**`, `res/values/strings_account.xml`, `AccountRoutes.kt` | `data/auth/**` と `AuthCall.kt` は Core 基盤所有。 |
| Timeline UI | `.../ui/timeline/**`（`TimelineScreen.kt`, `TimelineViewModel.kt`, `TimelineRoutes.kt`）, `res/values/strings_timeline.xml` | 新規投稿シートは Timeline 内に実装し、専用の投稿用パッケージは作らない。 |
| Thread UI | `.../ui/thread/**`（`ThreadScreen.kt`, `ThreadViewModel.kt`, `ThreadRoutes.kt`）, `res/values/strings_thread.xml` | 返信入力は Thread 内に実装。 |
| Profile UI | `.../ui/profile/**`（`ProfileScreen.kt`, `ProfileViewModel.kt`, `ProfileRoutes.kt`）, `res/values/strings_profile.xml` | Post data / User data / Shared UI に依存。 |
| Shared UI | `.../ui/components/**`, `.../ui/theme/**`, `.../util/**`, `res/drawable/ic_*.xml`, `res/values/strings_components.xml` | 機能固有の文字列は各 feature の `strings_*.xml` へ。テーマ変更は全画面に影響するため統合タスクで実施。 |
| Integration | `.../ui/navigation/FlaxiaNavHost.kt`, `.../FlaxiaPulseApp.kt`（`AppContainer`）, `.../MainActivity.kt`（ディープリンク配線）, `res/values/strings.xml`, `README.md`, `AGENTS.md`, `docs/**`, `.opencode/**` | 共有ファイルの唯一の編集担当。ルート・依存・文字列の統合を担当。 |
| QA / Release | `app/src/test/**` の追加・修正、ビルド設定レビュー、エミュレータ / 実機スモーク、リリースビルド確認 | ビルド設定の変更自体は Core / Integration 経由。テストコードは QA が所有し、機能スライスは自身のテストを追加してよいが、他スライスのテストファイルは触らない。 |

### 重複・境界の明示

- **1 ファイルにつき同時に 1 オーナー**。上表で共有と書かれたファイル（`FlaxiaPulseApp.kt`、`MainActivity.kt`、`FlaxiaNavHost.kt`、`FlaxiaApi.kt`、`libs.versions.toml`、`app/build.gradle.kts`、`strings.xml`）は、機能スライスのサブエージェントからは**読み取り専用**とする。
- `FlaxiaApi.kt` はコアの HTTP エンジン部（`Core 基盤`）だけが編集し、エンドポイントは各 `*Api.kt` 拡張ファイル（Post / User / Notification / Auth スライス）が所有する。
- `AuthRepository.kt` は Auth / Account UI スライス、`AuthCall.kt` と `AuthManager.kt` / `CookieStore.kt` / `Pkce.kt` は Core 基盤が所有する。
- 依存追加は `gradle/libs.versions.toml` と `app/build.gradle.kts` の両方を編集する必要があるため、**Core 基盤または Integration の統合タスクでのみ**行う。

## 共有ファイル / 統合ポイント一覧とルール

| 共有ファイル / ポイント | ルール |
|---|---|
| `FlaxiaPulseApp.kt` / `AppContainer` | リポジトリ・API・認証の組み立ては Integration タスクで行う。機能スライスは新しいリポジトリや依存を要求するに留め、ファイルを編集しない。 |
| `MainActivity.kt` | ディープリンク受信と Compose ホスト。Interface 先行で必要なコールバックを定義し、変更は Integration のみ。 |
| `ui/navigation/FlaxiaNavHost.kt` | `*Routes.kt` のルート定義を import して接続するだけにする。機能側は `XxxRoutes.kt` にルート名・引数・遷移ヘルパーを定義してから Integration に接続を依頼する。 |
| `data/api/FlaxiaApi.kt`（エンジン部） | 認証・JSON・エラー変換・User-Agent など共通挙動の変更は Core 基盤 / Integration のみ。機能エンドポイントは追加しない。 |
| `gradle/libs.versions.toml` / `app/build.gradle.kts` | 依存追加・バージョン更新は統合担当のみ。サブエージェントは「必要な依存と理由」を報告する。 |
| `AndroidManifest.xml` / `proguard-rules.pro` | 権限・intent-filter・R8 ルールの変更は Core 基盤 / Integration のみ。 |
| `ui/theme/**` | デザイン変更は Shared UI または統合タスクで実施し、機能スライスからは触らない。 |
| `res/values/strings.xml` | 共通文字列のみ Integration が編集。機能固有文字列は各 `strings_<feature>.xml` に追加する。 |
| `docs/**`, `README.md`, `AGENTS.md`, `.opencode/**` | ドキュメント・設定は Integration が単独編集する。 |

**インターフェース先行の原則:** 共有ファイルの変更が必要な場合は、先に DTO・API 拡張関数・Repository のシグネチャ・Route 名・文字列リソース名を確定し、機能スライスはその契約に向けて実装する。共有ファイル本体の変更は統合タスクに集約する。

## 並列化の進め方

1. **調査を並列化する**  
   `explore`（コードベース調査）や `librarian`（外部ドキュメント・上流 API 確認）を同時起動し、担当スライスに関係する既存コード・API 仕様を先に把握する。読み取り専用エージェントは編集担当と並行して走らせてよい。
2. **契約を先に確定する**  
   実装前に DTO フィールド、`*Api.kt` の拡張関数シグネチャ、Repository の suspend 関数、`*Routes.kt` のルート名・引数、文字列リソース名を決める。契約が決まれば各スライスは独立に実装できる。
3. **独立スライスを `general` サブエージェントで並列実装する**  
   各サブエージェントには「編集可パス」「編集禁止パス」「参照すべき契約・既存パターン」「検証コマンド」「報告形式」を明示し、互いに素なパスを割り当てる。
4. **統合タスクを実行する**  
   `AppContainer` / `FlaxiaNavHost.kt` / `strings.xml` の接続、依存関係の追加、ビルド確認を行う。依存関係は `taskwrite` のタスクグラフで管理する。
5. **レビュー・セキュリティ・デザイン・QA を並列実行する**  
   統合後、`reviewer`（差分レビュー）、`security`（秘密情報・権限・依存監査）、`designer`（UI 一貫性）、エミュレータ QA を必要に応じて同時に走らせる。
6. **commit / push は統合担当のみ**  
   サブエージェントは commit / push しない。統合担当が変更ファイルを確認し、パスを明示してコミットする（`git add -A` は避ける）。push / GitHub 操作は人間の確認を経る。

### タスクグラフのサンプル

`taskwrite` で以下のような依存関係を定義する（ID と依存関係の例）:

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T0 | 契約確定・既存調査 | — | 読み取り専用（`explore` / `librarian`） |
| T1 | Core 基盤整備 | T0 | `data/api/FlaxiaApi.kt` エンジン部, `Json.kt`, `ApiException.kt`, `data/auth/**`, `repository/AuthCall.kt` |
| T2 | Post data スライス | T1 | `PostModels.kt`, `PostApi.kt`, `PostRepository.kt` |
| T3 | User data スライス | T1 | `UserModels.kt`, `UserApi.kt`, `UserRepository.kt` |
| T4 | Auth / Account UI | T1 | `AuthModels.kt`, `AuthApi.kt`, `AuthRepository.kt`, `ui/account/**`, `AccountRoutes.kt`, `strings_account.xml` |
| T5 | Timeline UI | T2 | `ui/timeline/**`, `TimelineRoutes.kt`, `strings_timeline.xml` |
| T6 | Thread UI | T2 | `ui/thread/**`, `ThreadRoutes.kt`, `strings_thread.xml` |
| T7 | Profile UI | T2, T3 | `ui/profile/**`, `ProfileRoutes.kt`, `strings_profile.xml` |
| T8 | Notification スライス | T1 | `NotificationModels.kt`, `NotificationApi.kt`, `NotificationRepository.kt`, `ui/notifications/**`, `NotificationsRoutes.kt`, `strings_notifications.xml` |
| T9 | Shared UI 整備 | T0 | `ui/components/**`, `ui/theme/**`, `util/**`, `res/drawable/ic_*.xml`, `strings_components.xml` |
| T10 | 統合（AppContainer / NavHost / strings） | T2–T9 | `FlaxiaPulseApp.kt`, `ui/navigation/FlaxiaNavHost.kt`, `res/values/strings.xml`（必要なら `MainActivity.kt`, `libs.versions.toml`） |
| T11 | 検証・QA | T10 | テスト追加、`testDebugUnitTest` / `assembleDebug` / `assembleRelease`、エミュレータスモーク |
| T12 | レビュー / セキュリティ監査 | T10 | 読み取り専用（`reviewer` / `security`、T11 と並列可） |

```text
T0 ─┬─▶ T1 ─┬─▶ T2 ─┬─▶ T5
    │       │       ├─▶ T6
    │       │       └─▶ T7 ◀─ T3 ◀─ T1
    │       ├─▶ T3
    │       ├─▶ T4
    │       └─▶ T8
    └─▶ T9
T2,T3,T4,T5,T6,T7,T8,T9 ─▶ T10 ─┬─▶ T11
                                  └─▶ T12
```

## サブエージェント依頼テンプレート

以下をコピーして、担当タスクごとに埋めて依頼する。

```markdown
## タスク: <短いタスク名>

### コンテキスト
- リポジトリ: /home/mikan/Development/flaxia-pulse
- 目的: <何を達成するか>
- 参照すべき契約・既存パターン:
  - <例: data/api/PostModels.kt の DTO、ui/thread/ThreadViewModel.kt の StateFlow パターン>
  - <例: AGENTS.md の API 不変条件、docs/PARALLEL_DEVELOPMENT.md>

### 担当パス（編集可 — この範囲だけを編集すること）
- <path 1>
- <path 2>

### 編集禁止パス（読み取りのみ）
- 上記以外のすべてのファイル。特に:
  - FlaxiaPulseApp.kt / MainActivity.kt / ui/navigation/FlaxiaNavHost.kt
  - data/api/FlaxiaApi.kt（エンジン部）/ Json.kt / ApiException.kt / data/auth/**
  - gradle/libs.versions.toml / app/build.gradle.kts / AndroidManifest.xml / proguard-rules.pro
  - ui/theme/** / res/values/strings.xml / README.md / AGENTS.md / docs/** / .opencode/**
  - 他スライスのファイル（並列中の他エージェントが編集している可能性がある）

### 制約
- git commit / push は禁止（変更は作業ツリーに残し、統合担当が確認・コミットする）。
- 他の並列エージェントのファイルに触れない。共有ファイルに変更が必要なら、編集せず必要内容を報告する。
- 全面フォーマット変更や無関係なリファクタリングをしない。
- 新しい依存が必要なら追加せず、`libs.versions.toml` 追加案と理由を報告する。
- 秘密情報（Cookie、verifier、session 等）をログ・UI・テスト出力に含めない。

### 検証コマンド
export ANDROID_HOME=/home/mikan/Android/Sdk
./gradlew testDebugUnitTest
# 必要に応じて:
# ./gradlew compileDebugKotlin lintDebug assembleDebug assembleRelease
<スライス固有のテストや確認事項があれば追記>

### 報告形式（最終メッセージ）
- ステータス: DONE / NEED MORE / ESCALATE
- 変更ファイル: <パス一覧>
- 実装・変更内容の要約: <3–6 行>
- 検証結果: <実行したコマンドと結果。未実行は未実行と明記>
- 統合担当への依頼・ブロッカー: <共有ファイル変更依頼、依存追加、契約のずれなど。なければ「なし」>
```

### 報告ステータスの意味

- `DONE`: 担当パス内で実装と検証が完了し、統合に進められる。
- `NEED MORE`: 契約・情報・共有ファイル変更待ちで、追加の入力や統合タスクの完了が必要。
- `ESCALATE`: 契約の矛盾、他スライスとの競合、仕様上の判断が必要。統合担当へ即時エスカレーションする。

### 便利な応用

- **読み取り専用の並列調査**: 実装サブエージェントを待たずに `explore` で関連コードを、`librarian` で上流 API ドキュメントを同時に調べる。
- **実装とレビューの並列化**: T11（テスト・ビルド）と T12（`reviewer` / `security`）を同じ統合結果に対して同時実行する。
- **デザイン並列**: 画面変更時は `designer` に UI 一貫性・アクセシビリティ・ダークテーマを別軸で確認させる。
- 読み取り専用エージェントには編集禁止を明示し、出力は「結論・該当ファイル・行番号・リスク」に絞らせる。

## 検証戦略

1. **スライス単位**: 担当スライス完了時に `./gradlew testDebugUnitTest` と必要に応じて `./gradlew compileDebugKotlin`（または `assembleDebug`）でコンパイルとテストを確認する。他スライス未完了で全体がコンパイルできない場合は、その事実と依存先を報告する。
2. **統合後**: `./gradlew testDebugUnitTest assembleDebug assembleRelease` を実行し、必要なら `./gradlew lintDebug` も実行する。R8 有効のリリースビルドが通ることを確認する。
3. **エミュレータ / 実機スモーク**: タイムライン表示、タブ切替、スレッド、返信、トグル、プロフィール、通知、アカウント / ログイン導線、ダーク / ライトテーマを確認する。スクリーンショットは `docs/screenshots/` に配置する。
4. **競合・ブロック時の対応**:
   - 共有ファイルの変更が必要になったら、自分で編集せず `NEED MORE` / `ESCALATE` で統合担当に依頼する。
   - 他スライスとの契約不一致やビルド失敗が他スライス起因なら、`taskwrite` で該当タスクを `blocked` にし、`reason` に原因と依存先を記録する。
   - 統合担当はタスクグラフを更新し、依存関係を解消してから並列タスクを再開する。
   - 競合が起きたファイルは統合担当が一方の変更を取り込み、必要なら契約を見直してから再実行する。

## アンチパターン

- 巨大な god file への追記（`FlaxiaApi.kt` へのエンドポイント追加、全機能を抱える単一リポジトリの復活）。
- 他スライスのファイル編集、並列エージェントの作業中ファイルへの越境編集。
- 共有ファイル（`FlaxiaNavHost.kt`、`FlaxiaPulseApp.kt`、`strings.xml`、`libs.versions.toml` 等）の同時編集。
- 全面フォーマット変更や無関係なリファクタリングによる差分の肥大化。
- 依存の無断追加（`libs.versions.toml` / `build.gradle.kts` の独断変更）。
- テスト・ビルド未実行のまま「完了」報告。
- 秘密情報（Cookie、PKCE verifier、session、パスワード）のログ・UI・テスト出力への露出。
- サブエージェントによる commit / push、`git add -A` でのステージング。

## 将来の選択肢

現在は軽量性とビルド速度を優先し、単一モジュール `app` 内のファイル分離で並列開発を成立させている。機能数や担当者が増え、ファイル分離では衝突コストが大きくなった場合に限り、Gradle multi-module 構成（例: `core:network`、`core:auth`、`feature:timeline`、`feature:thread` など）へ段階的に移行する余地を残す。移行時も本ドキュメントの所有権マップと契約先行の考え方をそのままモジュール境界に対応させる。
