# AGENTS.md — Flaxia Pulse

コーディングエージェント向けのリポジトリガイドです。作業前に必ず目を通してください。

## リポジトリの目的

Flaxia（<https://flaxia.app/>）の公開 REST API を利用する軽量 Android クライアントです。Kotlin + Jetpack Compose で実装し、単一モジュール `app` で構成します。MVP・拡張フェーズ、第 2 拡張フェーズ（M6）、第 3 拡張（M7）、最終拡張まで実装済みです。対象は、タイムライン（おすすめ / フォロー中 / 全体の 3 タブ。おすすめは Vault の推薦プロファイル + 端末内ランキング、未ログイン / ロック中はサーバー順）、Vault（ロック解除 / ロック、有効化（24 語 BIP-39 リカバリーフレーズ生成 + SRP-6a 再認証）、エンベロープローテーション（新フレーズ + 新 salt で再ラップ、Theia セッション鍵インベントリ更新、`vk_version` +1）、暗号化下書き（保存上限 20 件、visibility `public` 固定、非 public は読み込み不可））、予約投稿（作成・一覧・今すぐ公開・削除・編集（サーバー API がないため削除 + 再作成））、スレッドと返信、ログイン / ログアウト、テキスト投稿（200 文字以内）とテキスト返信、メディア添付（Flaxia+ 判定つき、Free 最大 4 件 / 各 25MB / 合計 50MB、Flaxia+ 最大 32 件 / 各 128MB / 合計 256MB、25MB 超は 16MB パートのチャンクアップロード、返信 1 件、アバター 5MB）、投稿の編集 / 削除、Fresh / Reload / Bookmark トグル、絵文字リアクション（プリセット 16 種）+ カスタムスタンプの送信・表示・管理、アンケート投票（単一選択）、リンクプレビュー、通報（DMCA 対応）、バグ報告、プロフィールとフォロー / フォロー解除、プロフィール編集（表示名 / 自己紹介 / アバター / ヘッダー画像 / Flaxia+ 限定表示名色 / 所有称号の装備）、検索（投稿 / ユーザー / タグ / ゲーム）、ブックマーク / Fresh 一覧、アーケード（本家風の全画面縦スワイプフィード + Fresh / コメント / Bookmark / 共有）/ ゲームプレイヤー（WebView。レガシー SWF とサンドボックス zip / HTML 等、`FlaxiaAndroidGame` JS ブリッジ + ネイティブ WebSocket マルチプレイ（リレー専用）、ゲーム称号作成 / 獲得、スコア送信、プレイヤー ID 応答、サンドボックスゲームローダー / SDK プロキシ（`GameLoaderProxy` + Service Worker キャッシュ））、設定タブ（アカウント / 予約投稿 / 表示テーマ永続化 / 通知 / Vault / カスタムスタンプ / Flaxia Crowd / サポート / アプリ情報）、通知一覧、バックグラウンドのローカル通知（WorkManager 15 分間隔）、Flaxia Crowd のオプトイン・バックグラウンド参加（フォアグラウンドサービス）です。Flaxia Mail（E2EE Vault のパスワード由来 KEK が必要）とマップ / 翻訳は別アプリとして分離予定で Flaxia Pulse のスコープ外、DM（上流で削除済み）、FCM による真のプッシュ通知、WebRTC P2P マルチプレイ（リレー専用）、Vault の VK ローテーション（デバイス失効経由）/ デバイス鍵 / QR ペアリング（Flaxia Web 版の設定で実施）、プラットフォーム既存称号のクレーム / 管理者向け API、予約投稿のネイティブ編集 / 再スケジュール API（クライアント側の削除 + 再作成で代替）は未実装です（プッシュは WorkManager ポーリングで代替）。

> **別アプリ分離予定**: Flaxia Mail / マップ / 翻訳は Flaxia Pulse に追加せず、それぞれ別アプリとして分離予定です。

実装計画の詳細は [docs/PLAN.md](docs/PLAN.md) を参照してください。

## 並列開発の推進（サブエージェント活用）

独立した作業は積極的にサブエージェントへ並列委任し、調査（`explore` / `librarian`）も並列化します。衝突を構造で防ぐため、以下を必ず守ってください。

- **作業開始前に担当スライスと編集禁止パスを明記する。** 機能スライス外のファイルは編集しない。
- **共有ファイルは統合担当のみが編集する。** 対象: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`docs/**`、`AGENTS.md`、`.opencode/**`。
- **インターフェース（DTO・API 拡張シグネチャ・Repository・Route 名・文字列名）を先行して確定する。** 機能スライスはその契約に向けて互いに素なパスで並列実装する。
- **依存関係は `taskwrite` のタスクグラフで管理する。** 契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings / Manifest）→ 検証・レビュー・QA の順に依存を定義する。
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
| WebView | Android WebView（ゲームプレイヤー / Crowd 同意シート / Crowd バックグラウンドサービス） |
| バックグラウンド実行 | WorkManager（通知ポーリング）+ Foreground Service（Flaxia Crowd、`foregroundServiceType="specialUse"`） |
| UI アーキテクチャ | ViewModel + StateFlow（immutable な UiState） |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |

- 依存バージョンの正は `gradle/libs.versions.toml` です。新規依存は最小限にし、必ず `libs.versions.toml` に追加してください（編集は統合担当のみ）。
- Retrofit は使いません（OkHttp + kotlinx.serialization を直接利用）。
- DI フレームワーク（Hilt / Koin 等）は導入せず、`FlaxiaPulseApp` / 手動の `AppContainer` で組み立てます。
- `buildFeatures.buildConfig = true` で `BuildConfig.VERSION_NAME` を生成し、`User-Agent: FlaxiaPulse/<versionName>` に使用します。
- リリースビルドは R8 有効（`isMinifyEnabled = true`、`isShrinkResources = true`、`proguard-rules.pro`）。署名未設定のため unsigned APK が出力されます。
- WorkManager はバックグラウンド通知ポーリング専用に使用し、Firebase / FCM は導入しません。Flaxia Crowd のバックグラウンド参加はフォアグラウンドサービス（`CrowdBackgroundService`）で行います。Retrofit / Hilt / Koin / Room も使いません。
- 権限は `INTERNET`、`POST_NOTIFICATIONS`（Android 13 以降で通知有効化時に実行時要求）、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`WAKE_LOCK`（Flaxia Crowd のバックグラウンド実行）です。ファイル選択はシステムピッカーを使い、ストレージ権限は要求しません。
- 永続設定は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_app_prefs` テーマ、`flaxia_crowd_prefs` Crowd、`flaxia_push_prefs` 通知ポーリング、`flaxia_cookies` Cookie、`flaxia_auth` PKCE 一時値）で保持します。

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
  - `FlaxiaPulseApp.kt` / `MainActivity.kt` — `Application` + `AppContainer`、テーマ購読、ディープリンク受信、通知タップ（`EXTRA_OPEN_NOTIFICATIONS`）・Crowd 通知タップ（`EXTRA_OPEN_SETTINGS`）処理（統合担当）。
  - `data/api` — `FlaxiaApi.kt`（HTTP エンジン、`parseApiError` は JSON の `code` を `errorCode` に優先採用し `error` を `message` に採用、`downloadToFile` は Cookie 付きストリーミング + 上限 / キャンセル対応）、`Json.kt`（`FlaxiaJson` 設定・共有シリアライザ `HashtagsSerializer`）、`ApiException.kt`、domain 別モデル（`PostModels.kt`（`status` / `scheduled_at` / `ScheduledPostsResponse` 含む）/ `UserModels.kt`（`Title` / `MyTitlesResponse` / `GameTitleRequest` / `GameTitleCreateResponse` / `GameTitleAwardResponse` 含む）/ `NotificationModels.kt` / `AuthModels.kt`（`ReauthStartResponse` / `SrpProof` 含む）/ `GameModels.kt` / `SearchModels.kt` / `ExtrasModels.kt`（リンクプレビュー・通報・バグ報告・スタンプ）/ `RecommendationModels.kt`（`EncodedVector` / `VectorMeta` / `RecommendedPostsResponse` / `RecommendationProfile` / `ProfileSource` / `ProfileSourcesResponse`）/ `VaultModels.kt`（`VaultKdfParams` / `VaultDevice` / `VaultKeysResponse` / `VaultItem` / `VaultItemsResponse` / `SaveVaultItemRequest` / `VaultEnableRequest` / `VaultEnableResponse` / `TheiaSessionKey` / `TheiaSessionsResponse` / `TheiaSessionKeyInventoryEntry` / `VaultUpdateKeysRequest` / `VaultKeyUpdateResponse`）/ `MultiplayerModels.kt`（`CreateRoomRequest` / `RoomCreateResponse` / `RoomJoinResponse` / `LeaveRoomResponse` / `SocketTicketResponse` / `SubmitScoreRequest` / `SubmitScoreResponse` / `ScoreEntry` / `ScoresResponse`））、domain 別 API 拡張（`PostApi.kt` / `UserApi.kt` / `NotificationApi.kt` / `AuthApi.kt` / `GameApi.kt` / `SearchApi.kt` / `ExtrasApi.kt` / `RecommendationApi.kt` / `VaultApi.kt` / `MultiplayerApi.kt`）。エンドポイントは `FlaxiaApi.kt` 本体ではなく拡張ファイルに追加する。
  - `data/auth` — `Pkce.kt`、`AuthState.kt`、`CookieStore.kt`（`sessionCookieValue()` 含む）、`AuthManager.kt`。
  - `data/preferences` — `AppPreferences.kt`（`flaxia_app_prefs` の `ThemeMode` `SYSTEM` / `LIGHT` / `DARK` を StateFlow + SharedPreferences で保持）。
  - `data/multiplayer` — `MultiplayerProtocol.kt`（ゲームブリッジ JSON パース、`MULTIPLAYER_*` ↔ WS フレーム変換、`peer_data` の `{v:1,id,data}` エンベロープ / 重複排除、リレー専用 `MULTIPLAYER_P2P_STATE {state:"disconnected"}`、上限制限）、`MultiplayerSession.kt`（ルーム作成 / 参加 / 退室、socket-ticket、`wss://flaxia.app` + `wsUrl` + `?ticket=...` の OkHttp WebSocket 接続、世代ガード、120 秒ハートビート `request_state`、エラーコード / メッセージ変換、切断 / 破棄）。
  - `data/vault` — `VaultCrypto.kt`（純 JVM/JCA の PBKDF2-HMAC-SHA256 / AES-GCM プリミティブ、AAD コンテキスト、`newItemId()`、リカバリーフレーズ正規化 / 語数検証）、`VaultManager.kt`（`VaultState` StateFlow `Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`、VK をメモリのみに保持し `fill(0)` でゼロ化、下書き CRUD、推薦プロファイルの取得・再構築・暗号化保存、`enableVault(password, recoveryPhrase)` / `rotateVaultEnvelope(password, newRecoveryPhrase)` / `generateRecoveryPhrase()`）。コンストラクタは `AppContainer` で `VaultManager(vaultRepository, recommendationRepository, authRepository)`（3 引数）、テスト用ラムダコンストラクタも維持。
  - `data/repository` — `AuthCall.kt`（`authedCall(authManager)`。`sessionVersion` と stale 401 ガードを集約）、`AuthRepository.kt`（`AuthRepository(authManager, api)`。`createSrpProof(password)` は `POST /api/auth/reauth/start` → `Srp.srpProofFromChallenge` を `Dispatchers.Default` で実行）、`PostRepository.kt`（予約投稿 `createScheduledPost` / `getScheduledPosts` / `publishNow` / `commitPost(..., scheduledAt)`、`rescheduleScheduledPost(oldPost, newText, newScheduledAt, workDir, maxFileBytes)`（編集は新規予約投稿作成 + 旧投稿削除、添付ありは `preparePostUpload` → `downloadAttachment`（`FlaxiaApi.downloadToFile`、上限付きストリーミング、`too_large`）→ `MediaUploader` で順次 / チャンク再アップロード → `commitPost` → 旧削除、一時ファイル掃除）含む）、`UserRepository.kt`（`createGameTitle` / `awardGameTitle` を `authedCall` で追加）、`NotificationRepository.kt`、`GameRepository.kt`、`SearchRepository.kt`、`ExtrasRepository.kt`、`RecommendationRepository.kt`（おすすめ投稿・プロファイルソース）、`VaultRepository.kt`（`/api/vault/*`。`getKeys` / `getItems` / `putItem` / `deleteItem` / `deleteItemsByKind` / `getTheiaSessionKeys` は `authedCall`、`enableVault` / `updateVaultKeys` は誤パスワード 401 でアプリセッションを破棄しないためあえて `authedCall` を通さない（Cookie は送信）、削除 404 無視）、`MultiplayerRepository.kt`（`createRoom` / `joinRoom` / `leaveRoom` / `createSocketTicket` / `submitScore` は `authedCall`、`getScores` は公開、`openMultiplayerSocket(wsUrl, ticket, listener)` は Cookie なしの専用 OkHttp WebSocket クライアント（connect 15 秒 / read タイムアウトなし / ping 20 秒、`User-Agent` 付与、`?ticket=...` を設定し `token` クエリを除去、URL / チケットはログ出力しない））、`MediaUploader.kt`（`UploadTooLargeException` / `UploadReadException`、単一 PUT / チャンク PUT・finalize、リトライ）。
  - `ui/<feature>` — 機能スライスごとに画面・`XxxViewModel.kt`・`XxxRoutes.kt` を配置する（`timeline`（`TimelineScreen` / `TimelineViewModel` / `TimelineRoutes` / `TimelineDraftsPanel`。3 タブ・下書き・予約投稿コンポーザー）/ `scheduled`（`ScheduledScreen`（`EditScheduledDialog` 含む）/ `ScheduledViewModel` / `ScheduledRoutes`。`ScheduledViewModel(postRepository, authRepository, cacheDir: File? = null)`、`pendingEditIds` / `rescheduleError` / `rescheduledPostId`、`reschedulePost` / `clearRescheduleError` / `consumeRescheduledPostId`）/ `thread` / `profile` / `notifications` / `account`（`ProfileEditScreen` / `ProfileEditViewModel` のみ。旧アカウント UIのファイル群は削除済み）/ `arcade`（`ArcadeScreen` 縦スワイプフィード / `ArcadeViewModel` / `GamePlayerScreen`（4 引数: `postId`, `postRepository`, `onBack`, `onOpenThread`。`FlaxiaAndroidGame` JS ブリッジ + `GAME_BRIDGE_JS` + ネイティブ WS マルチプレイ / 称号 / スコア / ID / ゲームローダー・SDK プロキシ / Service Worker キャッシュ）/ `GamePlayerViewModel`）/ `search` / `saved` / `settings`（`SettingsScreen` / `SettingsViewModel` / `SettingsRoutes` / `BugReportDialog` / `StampSettingsSection` / `VaultSettingsSection`）/ `crowd`（`CrowdSettingsSection`））。`ui/multiplayer` は削除済み。
  - `ui/components` — 共通コンポーネント（`Common.kt`、`PostCard.kt` の編集 / 削除 / 通報メニュー・リアクション・投票・ゲームサムネイル等、`PostExtras.kt` のリンクプレビュー・通報ダイアログ・スタンプピッカー）。
  - `ui/theme` — Material 3 テーマ（`Color.kt` / `Theme.kt` / `Type.kt`）。`FlaxiaPulseTheme(darkTheme = ...)` で `AppPreferences` のテーマを反映。統合担当のみ編集。
  - `ui/navigation/FlaxiaNavHost.kt` — 統合担当が単独で編集する NavHost と 4 タブボトムバー（ホーム / アーケード / 通知 / 設定）。各画面は feature-local な `*Routes.kt` のルート定義を利用する。
  - `crowd` — `CrowdBackgroundController.kt`（`flaxia_crowd_prefs`、`EXTRA_OPEN_SETTINGS="open_settings"`、`CHANNEL_ID="flaxia_crowd"`、`NOTIFICATION_ID=2001`、`ACTION_START` / `ACTION_STOP`、`setEnabled`）、`CrowdBackgroundService.kt`（`foregroundServiceType="specialUse"`、`PARTIAL_WAKE_LOCK`、オフスクリーン WebView、`onRenderProcessGone` 対応）。
  - `work` — `NotificationPollScheduler.kt`（一意 work 名 `flaxia_notification_poll`、15 分間隔 CONNECTED、チャンネル `flaxia_notifications`、有効化・最終確認時刻の `SharedPreferences`）、`NotificationPollWorker.kt`（通知取得とローカル通知、ID 1001、小アイコン `ic_stat_notification`、extra `open_notifications=true`）。通知スライス所有。
  - `util` — `MediaUrls.kt`（メディア URL 生成と `resolveUrl`: `attachmentUrl` / `avatarUrl` / `headerUrl` / `thumbnailUrl` / `imageUrl` / `legacyGifUrl`）、`TimeFormat.kt`（日時整形）、`PostText.kt`（テキスト検証などの純粋関数）、`BoundedRead.kt`（`InputStream.readBytesBounded(maxBytes)` による上限付き読み込み）、`LinkText.kt`（`extractFirstUrl` / `hostLabel`）、`NameColors.kt`（`NAME_COLOR_PALETTE` 12 色 / `normalizeNameColor`）、`UploadLimits.kt`（`FREE` / `PLUS` / `forUser` / チャンク定数）、`RecommendationMath.kt`（`decodeEncodedVector` / 正規化コサイン / `rankCandidates` / 推薦プロファイル構築・検証・TTL 定数）、`ScheduledTime.kt`（`validateScheduledAt` / `formatLocalDateTimeForSchedule` / `formatScheduledDateTime`）、`Bip39.kt`（埋め込み 2048 語英語ワードリスト、`generateMnemonic(wordCount = 24, entropy = null)` は 12/15/18/21/24 語・既定 24 語 = 256-bit entropy（Web の `generateRecoveryPhrase` 相当）、`normalizeMnemonic` NFKD、`isValidMnemonic` 語彙 + チェックサム検証）、`Srp.kt`（上流 `shared/srp.ts` 互換の SRP-6a: 2048-bit 群、SHA-256、KDF `sha256-v1` / `pbkdf2-600k-v2`（`srp_kdf` 欠損時の既定、PBKDF2-HMAC-SHA256 600k）、`SrpProof {challenge_id, A, M1}` 標準 Base64）、`MediaTypes.kt`（`extensionOf` / `contentTypeForKey` / `filenameForKey`（URL デコード + パストラバーサルフォールバック））、`GameLoaderProxy.kt`（`isGameLoaderProxyRequest` / `isGameLoaderProxyTarget` / `isGameLoaderProxyPath` / `upstreamGameLoaderUrl` / `isGameLoaderHtml` / `isGameShellHtml` / `gameLoaderContentType` / `gameLoaderProxyResponseHeaders` / `gameLoaderCacheTtlMs` / `gameLoaderAllowsStaleFallback` / `isGameLoaderContentLengthAllowed` と定数 `GAME_LOADER_MAX_RESPONSE_BYTES = 16MB` / `GAME_LOADER_CACHE_MAX_ENTRIES = 64` / `GAME_LOADER_CACHE_MAX_TOTAL_BYTES = 64MB` / 厳格・緩和 CSP。`https://flaxia.app` 既定ポートへのリテラル GET のみ、`/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を最大 5 回のパーセントデコード検証で拒否判定しつつ `sandbox.flaxia.app` からプロキシする純粋ヘルパー。レスポンスヘッダは生成値のみで上流ヘッダはコピーせず、SDK は無改変で返す））。
  - `res/values` — 共通文字列は `strings.xml`（`nav_home` / `nav_arcade` / `nav_notifications` / `nav_settings` 等）、共通コンポーネントは `strings_components.xml`（編集 / 削除 / 通報 / リンクプレビュー / スタンプピッカー等）、機能固有は `strings_timeline.xml` / `strings_thread.xml` / `strings_profile.xml` / `strings_notifications.xml` / `strings_account.xml`（ProfileEdit と設定画面が使う共通アカウント文言）/ `strings_scheduled.xml` / `strings_arcade.xml` / `strings_search.xml` / `strings_saved.xml` / `strings_settings.xml` / `strings_vault.xml` / `strings_crowd.xml` / `strings_extras_settings.xml`（カスタムスタンプ管理・バグ報告）に追加する。`strings_multiplayer.xml` は削除済み。
  - `res/drawable` — `ic_arcade.xml` / `ic_attach.xml` / `ic_stat_notification.xml` / `ic_reply.xml` / `ic_bookmark.xml` / `ic_bookmark_filled.xml` / `ic_favorite.xml` / `ic_favorite_filled.xml` / `ic_repeat.xml` 等の共通ベクターアイコン。
- 1 画面につき 1 ViewModel を基本とし、ViewModel はリポジトリ経由でのみ API を呼ぶ。`TimelineViewModel` は `(postRepository, authRepository, vaultManager, contentResolver = null, recommendationRepository)` のコンストラクタと `factory` を持ち、`AppContainer` から依存を取得する。`ScheduledViewModel` は `(postRepository, authRepository, cacheDir: File? = null)`（factory は `Application.cacheDir` を渡す）、`ArcadeViewModel.factory(gameRepository, postRepository, authRepository)` の 3 リポジトリ構成。`AppContainer` は `recommendationRepository` / `vaultRepository` / `multiplayerRepository` / `vaultManager` を保持し、`AuthRepository(authManager, api)` と `VaultManager(vaultRepository, recommendationRepository, authRepository)` を組み立て、`authState` を購読して `LoggedOut` / ユーザー名変更時に `vaultManager.lock()` を呼ぶ。
- 認証必須の API 呼び出しは `repository/AuthCall.kt` の `authedCall` を経由させ、401 時のセッション失効処理（`sessionVersion` ガード）を各リポジトリに重複実装しない。ただし**プレサインドストレージへのアップロード（`uploadBinary` / `uploadPart` / `finalizeChunkedUpload`）と Vault の `POST/PUT /api/vault/keys`（`enableVault` / `updateVaultKeys`）は `authedCall` でラップしない**（ストレージの 401、または Vault の誤パスワード 401 でアプリのセッションをログアウトさせないため。Cookie は通常どおり送信される）。`getTheiaSessionKeys` は `authedCall` を使う。`MultiplayerRepository.getScores` は公開のため `authedCall` を通さない。
- ルート定義は feature-local な `XxxRoutes.kt` に置き、新規ルートは機能側の `*Routes.kt` に追加してから統合担当が `FlaxiaNavHost.kt` に接続する。
- 機能固有の文字列は各 feature の `strings_<feature>.xml` に追加し、共有ファイル `res/values/strings.xml` は統合担当のみが編集する。
- 通知のバックグラウンド処理は `work` パッケージ（`NotificationPollScheduler` / `NotificationPollWorker`）に集約し、UI から直接 WorkManager を呼び出さない。通知タップの extra 名・チャンネル ID・work 名は `NotificationPollScheduler` の定数を使う。Crowd のバックグラウンド処理は `crowd` パッケージ（`CrowdBackgroundController` / `CrowdBackgroundService`）に集約し、UI から直接 Service / Notification を操作しない。
- ゲームプレイヤーの WebView は `GamePlayerScreen` に限定し、SWF は `https://flaxia.app/api/ogp-player/<postId>`、それ以外は `https://flaxia.app/game-loader/player?post=<postId>` のみ読み込む（公式 Web への切り替えは行わない。`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` 以外は外部ブラウザへ委譲、`allowFileAccess = false`、`allowContentAccess = false`、破棄時に `destroy()`）。サンドボックスのトップレベルは公式 `https://flaxia.app` で、`/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` は `shouldInterceptRequest` / `ServiceWorkerClient` が `https://flaxia.app` 既定ポートへのリテラル GET のみを対象に `https://sandbox.flaxia.app` から Cookie なし（リダイレクト無効、16MB 上限、失敗は合成 502）でプロキシする。
- Vault の VK / KEK / パスワード / リカバリーフレーズ / 平文ペイロード / SRP 証明 / チケット / ソケット URL はログ・UI・テスト出力に出さない。VK はメモリのみに保持し、ロック・ログアウト・ユーザー名変更時に `fill(0)` でゼロ化する。鍵・下書き・推薦プロファイルを `SharedPreferences` 等へ永続化しない。パスワード / フレーズの入力は送信直後・ダイアログ破棄時にクリアする。
- 推薦プロファイル（768 次元、`reco-profile-v1`、TTL 15 分）は端末内のみで使用し、サーバーへ送らない。ソースベクトル / base score は端末内ランキングにのみ使い、ログへ出さない。
- 予約投稿の日時は `util/ScheduledTime.kt` で検証し、手組みの日時文字列連結をしない。厳格な ISO 8601（タイムゾーン必須）・妥当な暦日・未来・最大 365 日先を保証し、UTC `.SSSZ` に正規化する。編集 / 再スケジュールはサーバーに対応エンドポイントがない（`PUT /api/posts/:id` は 400）ため、`PostRepository.rescheduleScheduledPost` で「新しい予約投稿を作成して元の予約投稿を削除」する（添付は順序どおりダウンロードして `MediaUploader` で再アップロード、テキスト / 日時は再検証、一時ファイルは必ず削除、失敗時は一覧を再同期）。
- `GamePlayerScreen` のサンドボックス JS ブリッジは `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（`WebView.post` でメインスレッド、ページごとに `SecureRandom` で生成するトークンを定数時間比較し 256k 文字超の payload を拒否）と注入 `GAME_BRIDGE_JS` で構成する。`GAME_BRIDGE_JS` はトークンをクロージャに保持し、`window.message` のうち `event.origin === 'null'` かつ `event.source` がゲーム iframe の `contentWindow` に一致し、`type` が `MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` のものだけを JSON のまま転送する。ネイティブからの応答は `window.__flaxiaDispatchToGame(msg)` で iframe へ `postMessage(obj, '*')` する。破棄時に `removeJavascriptInterface`・HTTP 切断・WebView destroy を行う。読み込み前と破棄時に `clearWebViewCookieJarAndSession()` が `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` の双方で失効させ（`Max-Age=0`）、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する（マルチプレイはネイティブ WebSocket のチケット認証で、WebView にセッション Cookie を同期しない）。
- サンドボックスゲームローダー / SDK プロキシ: サンドボックスのトップレベルは公式 `https://flaxia.app/game-loader/player?post=<postId>` で、SDK 既定の `allowedOrigins` / `targetOrigin` と一致するため SDK は無改変で配信される（インライン埋め込み SDK・バンドル SDK・`flaxia.app` を含む明示的な `allowedOrigins` のゲームも公式 Web 同様に動作する。`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応で、公式 Web でも動作しない）。`WebViewClient.shouldInterceptRequest` と `ServiceWorkerClient`（サンドボックスモードのみ）は `isGameLoaderProxyRequest` で `https://flaxia.app` 既定ポート（-1 / 443）へのリテラル `GET` のみ（null / 空 / 小文字 `get` / HTTP / 非既定ポートは拒否）を受け付け、`uri.encodedPath` + `encodedQuery` を検証して `flaxia.app` の `/game-loader/*`（ローダー HTML / JS モジュール / CSS / SW / worker / 画像等。`..` / `%2e%2e` / `%2f` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 最大 5 回のデコード後に残る `%XX` は拒否）と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を `https://sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒タイムアウト、User-Agent、`followRedirects(false)` / `followSslRedirects(false)` で 3xx は失敗）で取得し、本文を改変せず返す。`/api/*` は `flaxia.app` へそのまま通信する（descriptor / archive は `flaxia.app` URL を返し、`/api/wvfs-zip/*` の 302 は CSP で許可される）。純粋ヘルパーは `util/GameLoaderProxy.kt`（前述の関数群）に集約し、レスポンスヘッダは `gameLoaderProxyResponseHeaders` が生成したもののみ（`Content-Type` / `Cache-Control: no-cache` / `X-Content-Type-Options: nosniff` / `Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin`（opaque sandboxed iframe のモジュール読み込み用）+ HTML 用 CSP）を返し、上流ヘッダ（CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie 等）は一切コピーしない。トップレベル HTML（`/game-loader/player`）には厳格 CSP `default-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; connect-src 'self'; frame-src 'self' https://sandbox.flaxia.app; base-uri 'none'; form-action 'none'`、`/game-loader/game-shell.html`（ローカルキャッシュ iframe 用）のみ上流同等の緩和 CSP（`sandbox allow-scripts allow-pointer-lock; ... blob: 'unsafe-inline' 'unsafe-eval' ... frame-src 'none'; frame-ancestors 'self' https://flaxia.app`）を付与する。本文は Content-Length 事前確認（`isGameLoaderContentLengthAllowed`）+ `readBytesBounded` で `GAME_LOADER_MAX_RESPONSE_BYTES`（16MB）上限、超過は失敗（合成 502）でキャッシュしない。キャッシュはパス + クエリをキーにしたイン・メモリ `ConcurrentHashMap`（最大 64 件 AND 合計 64MB = `GAME_LOADER_CACHE_MAX_ENTRIES` / `GAME_LOADER_CACHE_MAX_TOTAL_BYTES`、古い順に退避、TTL は HTML 5 分 / 静的アセット・SDK 30 分 = `gameLoaderCacheTtlMs`、stale フォールバックは `gameLoaderAllowsStaleFallback` が true の static/SDK のみ）。プロキシ対象の取得失敗は WebView の通常ネットワークへフォールバックさせず合成 502（`text/plain; charset=utf-8`、`Cache-Control: no-store`、`X-Content-Type-Options: nosniff`、空ボディ）を返す。Service Worker クライアントは `ServiceWorkerController.getInstance().setServiceWorkerClient` に最初のサンドボックス WebView で参照カウント付きで 1 回登録し最後の破棄で `setServiceWorkerClient(null)` により解除する（解除失敗時は無害なステートレス GET 専用プロキシが残る）。同じ許可リスト / Cookie なしプロキシで `/game-loader/sw.js` を `flaxia.app` で提供し、スコープ `https://flaxia.app/game-loader/` でローカルキャッシュ再生（`game-shell.html` iframe、`mode: cache`、"Playing from the local asset cache."）と WVFS フォールバック（`mode: wvfs`）を行う。上流制約として、未対応エントリ（`.md` / `.DS_Store` 等）を含む ZIP や `<script type="module">` のゲームは WVFS フォールバックになる（上流ランタイムの挙動）。
- 添付ファイルは Android のシステムピッカー（`ActivityResultContracts`）で選択し、MIME タイプと拡張子から種類を判定する。ファイル読み込みは `Dispatchers.IO` で行い、`UploadLimits.forUser(user)` に従って件数 / サイズ上限を ViewModel で検証する。
- 画像・スクリーンショット・スタンプ・ヘッダー・アバターの読み込みは `readBytesBounded(maxBytes)` で上限 + 1 バイトで打ち切る。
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
- ログイン / 新規登録の導線は設定タブの「アカウント」セクションから行う（`AuthRepository.createLoginUrl(register, darkTheme)` → システムブラウザを `Intent.ACTION_VIEW` で起動）。認証必須操作のログイン導線も設定タブ（`SettingsRoutes.ROUTE`）へ遷移させる。
- Cookie、パスワード、PKCE の verifier、セッション情報、SRP 証明、WebSocket チケットなどの秘匿情報をログ・クラッシュレポート・UI に出力しない。Vault の既存リカバリーフレーズによるロック解除はローカルで KEK 導出（PBKDF2-HMAC-SHA256）のみを行い（アプリのセッションや SRP とは無関係）、NFKD 正規化 + 12/15/18/21/24 語の語数チェック + AEAD 失敗（`WRONG_RECOVERY_PHRASE`）で判定する（BIP-39 ワードリスト / チェックサムは既存フレーズの解除では検証しない）。Vault の有効化 / ローテーションでは新規 24 語フレーズを `util/Bip39.kt` で生成・厳格検証し、`POST /api/auth/reauth/start` → `util/Srp.kt`（SRP-6a、2048-bit 群、SHA-256、KDF `sha256-v1` / `pbkdf2-600k-v2` 既定）で単回使用の再認証プルーフを生成して `POST/PUT /api/vault/keys` の `current_srp` に渡す。
- ディープリンクの `state` が欠損・不一致の場合、交換リクエストを送らない。
- ログインは Custom Tabs ではなく**システムブラウザ**（`Intent.ACTION_VIEW`）で開く（`flaxia://` への復帰互換性のため）。

### リクエスト / CSRF

- 全リクエストに `User-Agent: FlaxiaPulse/<versionName>` を付与する。
- `Origin` ヘッダは付与しない（OkHttp の素のリクエストで問題ない）。サーバーの CSRF ミドルウェアは `Origin` が許可リスト外の場合、または `Sec-Fetch-Site: cross-site` の場合に state-changing リクエストを拒否する。許可リストは `https://flaxia.app` とネイティブオリジン（`capacitor://localhost`、`https://localhost`、`tauri://localhost`）。
- 接続・読み取り・書き込みには妥当なタイムアウトを設定し、リクエストのキャンセル（コルーチンのキャンセル）を尊重する。
- レガシー SWF プレイヤーページの main-frame 取得だけは、Cookie を持たない専用の OkHttp クライアント（`swfPlayerClient`）を使い、CSP ヘッダを除去して Ruffle を動作させる。セッション Cookie を付与せず、`https://flaxia.app` 既定ポートの GET のみ対象とし取得失敗時は合成 502 を返す。

### ページネーション

- カーソル方式: `GET /api/posts?limit=20&cursor=<ISO8601 created_at>`。次ページはレスポンスの `next_cursor` をそのまま `cursor` に渡す（不透明値として扱う）。`next_cursor` が null / 空なら終端。`limit` の最大は 50。
- タイムラインは **おすすめ / フォロー中 / 全体** の 3 タブ（`TimelineTab.RECOMMENDED` / `FOLLOWING` / `GLOBAL`、既定はおすすめ）。
  - 全体: `GET /api/posts`（返信を除く）。
  - フォロー中: `GET /api/posts?following=true`（**ログイン必須**、未ログインは 401）。
  - おすすめ: `GET /api/posts/recommended`。ログイン済み + Vault ロック解除 + 推薦プロファイル（Vault アイテム `reco-profile-v1`、768 次元正規化ベクトル、JSON `{v:1,dim,vector,sourceCount,sourceVersion,builtAt,model:"weighted-mean-v1"}`、TTL 15 分）がある場合は `GET /api/posts/recommended?limit=40&client_rank=1&include_vectors=1&cursor=...` を呼び、`posts` / `next_cursor` / `vectors`（int8 量子化 `{scale, data}` 標準 base64 × scale、`vector_meta` の dim、768 次元）/ `base_scores` を使って `util/RecommendationMath.kt` で端末内ランキングする（正規化コサイン、base score を [0,1] にクランプ、`personalWeight=0.45`、MMR `lambda=0.75`、著者ごと最大 2 件、安定タイブレーク）。プロファイルベクトルはローカルのみ。プロファイル欠損 / 失効時は `GET /api/recommendations/profile-sources` から加重平均 → L2 正規化で再構築し Vault に暗号化保存する（Vault ロック解除中のみ）。未ログイン / Vault ロック中 / プロファイルなし / API エラー時はクライアントランキングを使わずサーバー順のおすすめフィード（`client_rank` / `include_vectors` なし）にフォールバックする。バッチキュー・ID 重複排除・世代ガードを使用し、認証 / Vault ロック解除の状態変化時におすすめタブがアクティブなら再取得する。
- ユーザー投稿: `GET /api/posts?username=<name>`。
- 追加読み込み時は ID で重複排除し、更新時はカーソルとリストをリセットする。
- 保存一覧（`GET /api/bookmarks` / `GET /api/freshs`）とタグ投稿（`GET /api/tags/:tag/posts`）は **camelCase** の `nextCursor` をそのまま `cursor` に渡す（null / 空で終端）。画面ごとにタブ切替時にリストとカーソルをリセットする。
- アーケードはログイン中 `recommended=true`、未ログイン時は `shuffle=true&token/offset` で `GET /api/games` を呼ぶ。`offset` と `token` を次回に渡し、`hasMore` が false なら終端。レスポンスは camelCase の `ArcadeGamePage(games, hasMore, token, offset)`。取得結果は実効 ID `postId.ifBlank{id}` が空のゲームを除外してから重複排除して連結する。SWF 投稿は上流の `/api/games` が返さない（アーケード一覧には出ない）。

### 投稿・返信・トグル

- 投稿/返信のテキストは 1–200 文字。クライアント側でも検証し、文字数カウンターを表示する。ハッシュタグはサーバーが自動抽出する（返信 commit の `hashtags` は `PostText.extractHashtags` の結果または空配列）。
- 投稿作成: `POST /api/posts` `{text}` → `201 {id}`（添付なし・予約なしのとき）。
- 予約投稿: テキストのみは `POST /api/posts/commit {text, scheduledAt}`（postId なし）→ `{post}`。添付付きは prepare → PUT（またはチャンク PUT + finalize）→ `POST /api/posts/commit {postId, text, attachments, scheduledAt}`（`PostRepository.createScheduledPost` / `commitPost(..., scheduledAt)`）。サーバーが `status=scheduled` を返す。一覧 `GET /api/posts/scheduled` → `{posts}`（`scheduled_at` 昇順）、今すぐ公開 `POST /api/posts/:id/publish-now` → `{post}`、削除 `DELETE /api/posts/:id`。予約投稿の編集 API はなくサーバーの `PUT` は 400、再スケジュール API もない。アプリの編集は `PostRepository.rescheduleScheduledPost` によるクライアント側の「新しい予約投稿を作成 → 元の予約投稿を削除」で実現する（添付なしは `createScheduledPost` → `deletePost`、添付ありは `preparePostUpload` → `downloadAttachment`（`FlaxiaApi.downloadToFile`、Cookie 認証、`Accept: */*`、Content-Length とストリーミング上限 → `ApiException(413, "too_large")`、64KB バッファ、キャンセル `ensureActive`、部分ファイル削除）→ `MediaUploader` で順次 / チャンク再アップロード → `commitPost` → 旧投稿削除、一時ディレクトリ削除。削除失敗時は新規作成済みの投稿が残るため UI が一覧を再同期する）。日時は `util/ScheduledTime.kt` で厳格な ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先を検証し、UTC `.SSSZ` に正規化して送信する。
- 返信: `POST /api/posts/:id/replies/commit` `{replyId (クライアント生成 UUID), text, hashtags: [], gifKey?}` → `{reply}`（添付なし / 添付あり共通。`gifKey` は添付時のみ）。
- Fresh / Reload / Bookmark は**トグル**エンドポイント:
  - `POST /api/posts/:id/fresh` → `{freshed, is_freshed, fresh_count}`
  - `POST /api/posts/:id/reload` → `{reloaded, is_reloaded, reload_count}`
  - `POST /api/posts/:id/bookmark` → `{bookmarked, is_bookmarked, bookmark_count}`
  - レスポンスの `is_*` と件数で UI 状態を更新する。
- スレッド: `GET /api/posts/:id/thread` → `{root, replies}`。投稿詳細: `GET /api/posts/:id`。

### メディアアップロード / Flaxia+ 上限

- **プラン判定**: `GET /api/me` の `user.badge_type == "flaxia_plus"` を `UploadLimits.forUser(user)` で判定する。
  - Free: 最大 **4** 添付 / 1 ファイル **25MB** / 合計 **50MB**
  - Flaxia+: 最大 **32** 添付 / 1 ファイル **128MB** / 合計 **256MB**
- 投稿添付は **prepare → PUT（またはチャンク PUT + finalize）→ commit** の順で行う。
  - `POST /api/posts/prepare` `{files: [{filename, contentType?}]}` → `{postId, uploads: [{key, uploadUrl, kind}]}`
  - **25MB 以下**は `PUT uploadUrl` に生バイナリ + `Content-Type` で単一送信。`uploadUrl` はレスポンスの値をそのまま使い、`https://flaxia.app` を基準に解決する（絶対 URL も可）。各リクエストに `User-Agent` を付与する。
  - **25MB 超**（Flaxia+ の最大 128MB まで）は自動でチャンクアップロードする。16MB パート、最大 8 パート。
    - `PUT uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>`（生チャンク + 元の `Content-Type`）
    - 最後に `PUT uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1`（空ボディ）
  - `POST /api/posts/commit` `{postId, text, attachments: [{key, kind}]}` → `{post}`。**添付入力は `key` であり `r2_key` ではない。**
- 返信添付は `POST /api/posts/:id/replies/prepare {filename, contentType?}` → `{replyId, gifUploadUrl, gifKey}` → PUT（25MB 超は同じくチャンク + finalize）→ `POST /api/posts/:id/replies/commit {replyId, text, hashtags: [], gifKey}` の順。返信の添付枠は 1 件で、ファイルサイズ上限はプランに従う（Free 25MB / Flaxia+ 128MB）。
- アバターは `POST /api/users/me/avatar` に生バイナリ + `Content-Type` で送信（全プラン固定 **5MB**、`image/jpeg` / `image/png` / `image/gif` / `image/webp`）→ `{success, avatar_key?}`。
- `MediaUploader` が読み込み・チャンク分割・送信を担当する。
  - 読み込みは `util/BoundedRead.kt` の `InputStream.readBytesBounded` で上限 + 1 バイトで打ち切る。上限超過は `UploadTooLargeException`、読み込み失敗 / 空 / 宣言サイズ超過は `UploadReadException`。
  - ファイルは**順次**アップロードする（並列アップロードしない）。
  - リトライは `IOException` / 5xx を最大 3 回（指数バックオフ）、4xx は即時失敗。
- `uploadBinary` / `uploadPart` / `finalizeChunkedUpload` は `PostRepository` 経由でも **`authedCall` でラップしない**（プレサインドストレージの 401 でアプリのセッションをログアウトさせない）。prepare / commit のみ `authedCall`。
- メディア添付は画像・音声・動画・PDF のみ。サイズ / 件数上限・読み込み失敗・不正な種類は送信前にエラー表示する。添付バイナリをログに出力しない。

### Vault / 下書き / おすすめ

- Vault エンベロープ: `GET /api/vault/keys` → `{enabled, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256",iterations}, wrapped_vk, recovery_blob, vk_version, devices}`。クライアント暗号は `data/vault/VaultCrypto.kt`（純 JVM/JCA）: PBKDF2-HMAC-SHA256 を UTF-8 パスワードバイトに対し手動実装、AES-GCM-128（16 バイトタグ）で AAD コンテキストは `flaxia.vault.vk.v1`（パスワード）、`flaxia.vault.vk.recovery.v1`（リカバリー）、`flaxia.vault.itemkey.v1:<itemId>`、`flaxia.vault.payload.v1:<itemId>`。ワイヤー形式は `base64(iv).base64(ciphertext)`（標準 base64）、salt 16 bytes、VK 32 bytes、IV 12 bytes。反復回数は導出 1..10,000,000（既定 600,000、エンベロープ検証 100,000..10,000,000）。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみ（BIP-39 ワードリスト / チェックサムなし、誤フレーズは AES-GCM 失敗で `WRONG_RECOVERY_PHRASE`）。
- Vault API: `GET /api/vault/keys`、`GET /api/vault/items?kind=...`、`PUT /api/vault/items/:id` `{item_key_wrapped, payload, kind, vk_version}`、`DELETE /api/vault/items/:id?vk_version=...`、`DELETE /api/vault/items?kind=...&vk_version=...`、`POST /api/vault/keys`（有効化 `{current_srp, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256", iterations:600000}, wrapped_vk, recovery_blob}` → `{enabled:true, vk_version:1, device_id:null}`）、`PUT /api/vault/keys`（ローテーション `{current_srp, vk_version, salt, recovery_salt, kdf_params, wrapped_vk, recovery_blob, theia_session_keys:[{id, item_key_wrapped, item_key_wrapped_before}]}` → `{enabled:true, vk_version: current+1}`）、`GET /api/theia/sessions?keys=1`（Theia セッション鍵インベントリ）。`getKeys` / items / `getTheiaSessionKeys` は `authedCall`、**`POST/PUT /api/vault/keys` は `authedCall` を通さない**（Cookie は送信するが、誤パスワード 401 は `WRONG_PASSWORD` として扱いアプリのセッションを破棄しない）。鍵バージョン不一致 409 は `KEY_CHANGED` として再ロック、削除の 404 は無視する。公式 `/api/vault/*` は auth authority へ sessionGrant でプロキシされるが、ロック解除にはセッション Cookie に加えてパスワード / リカバリーフレーズが必要（SRP 不要）。有効化 / ローテーションは SRP-6a 再認証（`POST /api/auth/reauth/start` → `{challenge_id, salt, B, srp_kdf?}`、KDF は `sha256-v1` / `pbkdf2-600k-v2`（`srp_kdf` 欠損時は既定 `pbkdf2-600k-v2`）、`{challenge_id, A, M1}` 標準 Base64、単回使用）を `current_srp` に含める。有効化は 24 語 BIP-39 リカバリーフレーズ（埋め込み 2048 語 `util/Bip39.kt`、12/15/18/21/24 語生成・NFKD 正規化・チェックサム検証）を生成し、VK を新規生成して現在パスワード由来 KEK で `wrapped_vk`、フレーズ由来 KEK で `recovery_blob` を AES-GCM でラップし、成功時に VK をメモリ保持して `Unlocked(1)` にする。ローテーションは `Unlocked(vkVersion)` で同じ VK を保持し、Theia セッションが全件現在の `vk_version` と一致することを確認（不一致は `KEY_CHANGED` で再ロック）したうえで、新しい 24 語フレーズ + 新 `salt` / `recovery_salt` で `wrapped_vk` / `recovery_blob` を既存 `kdf_params` で再ラップし、`theia_session_keys` を全件送信（`item_key_wrapped_before` は現在値と同一）、成功で `Unlocked(newVersion)` + プロファイルキャッシュクリア。サーバーは vault_keys / vault_items / Theia セッションのバージョンを進める。`device_id` は返るがデバイスペアリングは行わない。**VK 自体のローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリングは未実装（Web 設定のみ）**。パスワード / フレーズは即時クリアし、ログ・永続化しない。
- `VaultManager`: 状態は StateFlow `VaultState` `Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`。`AppContainer` で `VaultManager(vaultRepository, recommendationRepository, authRepository)`（3 引数、テスト用ラムダコンストラクタも維持）。VK はメモリのみに保持し、ロック時に `fill(0)` でゼロ化。鍵は永続化しない。鍵状態は鍵世代カウンタと同期して更新し、ロック / ログアウト後に遅れて完了した解除 / 有効化 / ローテーションは採用しない（stale unlock を破棄）。`enableVault(password, recoveryPhrase)` / `rotateVaultEnvelope(password, newRecoveryPhrase)` / `generateRecoveryPhrase()` を提供。`AppContainer` が `authState` を購読し、`LoggedOut` / ユーザー名変更時にロックする。設定タブの `ui/settings/VaultSettingsSection.kt` に未ログイン案内・状態表示・ロック解除（パスワード（マスク）/ リカバリーフレーズ（複数行）でのロック解除ダイアログ、送信直後に秘密入力をクリア）・ロック・`Disabled` 状態の「Vault を有効化」（24 語フレーズ番号付き表示 / 再生成 / コピー / 保存確認チェックボックス + 現在パスワード）・`Unlocked` 状態の「鍵をローテーション（リカバリーフレーズ再生成）」・日本語エラー（`VaultException`）を表示する。既存リカバリーフレーズによるロック解除は NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみで、誤フレーズは AES-GCM 失敗で `WRONG_RECOVERY_PHRASE`（BIP-39 チェックサムは新規有効化 / ローテーション時のみ厳格検証）。
- 下書き: Vault アイテム kind `post_draft`、ID は `VaultCrypto.newItemId()`（16 バイトの base64url、`^[A-Za-z0-9_-]{10,40}$`）、`reco-profile-v1` は別アイテム。暗号化ペイロードの平文 JSON は `{"format":1,"kind":"post_draft","value":{"id","text","savedAt" (epoch ms),"visibility"}}`（Web 互換）。visibility は `public` / `unlisted` / `private` / `direct`（既定 `public`、未知値は `private`、`normalizeDraftVisibility`）。保存上限 20 件。`listDrafts` は壊れた / 復号不能な項目を項目単位でスキップし（`KEY_CHANGED` / `Cancellation` は伝播）、復号できた全下書きを `savedAt` 降順で返す（UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`）。アプリからの保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは `loadDraft` がコンポーザーを開かず、日本語メッセージ（unlisted→限定公開、direct→ダイレクト、private / その他→非公開）で読み込みを拒否する（誤って public として投稿しないため。削除 / すべて削除は非 public でも可能）。コンポーザーに「下書きに保存」（テキストのみ、添付は保存されない注記、保存後シートを閉じる）と「下書き (N)」ボタンがあり、`TimelineDraftsPanel` を開く（ロック中は「設定で Vault をロック解除」案内 → Settings、解除済み一覧はスニペット / 時刻 / 読み込む / 削除 / すべて削除（確認）、件数 min(count, 20)（x/20）、空 / 読み込み / エラー表示）。読み込むとコンポーザー本文へ反映し添付・予約日時をクリアする。操作は `refreshDrafts` / `saveCurrentAsDraft` / `loadDraft` / `deleteDraft` / `deleteAllDrafts`。
- おすすめ: Vault 推薦プロファイル（Vault アイテム `reco-profile-v1`）は TTL 15 分でキャッシュし、欠損 / 失効時は `GET /api/recommendations/profile-sources`（認証必須、自分のインタラクションシグナル + Crowd 埋め込み基盤の公開投稿埋め込み）から加重平均 → L2 正規化で再構築して暗号化保存する。再構築プロファイルは 768 次元（`RECOMMENDATION_VECTOR_DIM`）を必須とし、不一致は破棄する。プロファイルソース取得失敗時は保存済み（失効含む）プロファイルへフォールバックし、保存もない場合は `null`（サーバー順フィード）。`util/RecommendationMath.kt` が `decodeEncodedVector` / 正規化コサイン / base score クランプ / `personalWeight=0.45` / MMR `lambda=0.75` / 著者上限 2 / 安定タイブレークを実装する。プロファイルベクトルは端末外へ出さない。

### 予約投稿 UI / ルート

- タイムラインのコンポーザーに「予約投稿」FilterChip と 2 段階の Material 3 `DatePickerDialog` / `TimePicker`。選択済みチップは整形された予約日時（`formatScheduledDateTime`）と解除ボタンを表示。送信は `createScheduledPost` / `commitPost(..., scheduledAt)` を呼び、メッセージ「予約投稿しました」、タイムラインは更新しない。
- タイムライン TopAppBar の DateRange アクション（ログイン中のみ）と設定のアカウント行「予約投稿」から `ScheduledRoutes.ROUTE = "scheduled"` へ遷移。`ScheduledScreen` / `ScheduledViewModel`（push 遷移、ログイン案内、読み込み / エラー / 空、予約中チップ + 予約日時 + 作者 + 本文 + 添付プレビューのカード、今すぐ公開、確認付き削除、投稿ごとの pending、メッセージ、編集「編集」→ `EditScheduledDialog`。取得と公開 / 削除 / 編集後の状態更新には世代 / ユーザーガードを適用し、古い応答を無視する）。
- 予約投稿の編集（`EditScheduledDialog`）: 注記「保存すると新しい予約投稿を作成し、元の予約投稿を削除します（添付メディアは再アップロードされます）」、本文欄（プリフィル、1–200 文字検証 + カウンター）、現在 / 変更後の予約日時表示と 2 段階の Material 3 `DatePickerDialog` / `TimePicker`、インライン `rescheduleError`、確認「更新」（保留中は「更新中…」+ spinner）、キャンセル。成功で `rescheduledPostId` によりダイアログを自動クローズし「予約投稿を更新しました」。`ScheduledViewModel` は `(postRepository, authRepository, cacheDir: File? = null)`（factory は `Application.cacheDir` を渡す）、UiState に `pendingEditIds`（`pendingIds` に含む）/ `rescheduleError` / `rescheduledPostId`、メソッド `reschedulePost(post, newText, newLocalDateTime)`（`PostText` で本文検証、`ScheduledTime` でローカル日時 → オフセット付き ISO → UTC 検証、ログイン / ステータス / cacheDir ガード、`UploadLimits.forUser(user).maxFileBytes`、投稿ごとの一意一時ディレクトリ、世代 / アカウントガード、成功時は元投稿 ID の位置を新投稿で置換・メッセージ・失敗時はエラー表示と一覧再同期）、`clearRescheduleError()`、`consumeRescheduledPostId()` を持つ。添付の再アップロードは `PostRepository.rescheduleScheduledPost` が担当し、成功後に旧投稿削除が失敗した場合も新規投稿が残るため UI が一覧を再同期する。

### 編集 / 削除

- 投稿編集: `PUT /api/posts/:id {text}` → `{post}`（本文のみ。添付は保持される）。UI は PostCard のオーバーフローメニュー（編集 / 削除 / 通報）から開く編集ダイアログで、Timeline / Thread / Profile / Search / Saved の各画面に実装する。
- 投稿削除: `DELETE /api/posts/:id`（自分の投稿のみ）。削除前に確認ダイアログを表示し、成功後は一覧から除去（スレッドでは前画面へ戻る）。
- 自分の投稿判定はログイン中ユーザーの `username` と投稿の `username` の一致で行う（大文字小文字を無視）。未ログイン時はログインを促す。

### ブックマーク / Fresh 一覧

- 認証必須（`authedCall` 経由）。`GET /api/bookmarks?limit=20&cursor=...` と `GET /api/freshs?limit=20&cursor=...` → `{posts, nextCursor}`（**camelCase** の `nextCursor`）。
- レスポンスは `SavedPostsPage(posts, nextCursor)`。タブ切替（ブックマーク / Fresh）でリストとカーソルをリセットし、`limit` は最大 50、追加読み込み時は ID で重複排除する。設定画面のログイン済みプロフィールカードから遷移する。

### 検索

- `GET /api/search/v2?q=<query>&tab=posts|users|games&limit=20` → `{query, tab, posts: Post[], users: User[], games: Post[], took_ms}`。`games` は `Post` 配列。画面は投稿 / ユーザー / タグ / ゲームの 4 タブで、投稿・ユーザー・ゲームはこのエンドポイントを使う。
- タグ: `GET /api/tags/:tag/posts?limit=20&cursor=...` → `{tag, posts, nextCursor}`（camelCase）。入力の先頭 `#` は除去して送信し、`nextCursor` でカーソルページネーションする。

### リアクション / アンケート / カスタムスタンプ

- リアクション: 投稿 DTO の `reactions: List<ReactionSummary(emoji, count, reacted, stamp_url)>`。`POST /api/posts/:id/reactions {emoji}` → `{emoji, reacted, reactions}`（**トグル**）。レスポンスの `emoji` / `reacted` / `reactions` で該当投稿の `reactions` を更新する。
- リアクションのプリセットは 16 種の絵文字（`PostCard` の `PresetReactions`）のみ。`stamp_url` はカスタムスタンプ画像の表示用で、受信時は `MediaUrls.resolveUrl(reaction.stampUrl)` を Coil で表示する。
- カスタムスタンプの送信: リアクションピッカーに 16 種プリセットに加えて `GET /api/stamps/all` で取得したカスタムスタンプを表示する（5 分キャッシュ `StampCache`）。選択すると既存のリアクショントグルに `POST /api/posts/:id/reactions {emoji: ":name:"}` を送る。
- カスタムスタンプ管理（設定画面 `StampSettingsSection`）:
  - `GET /api/stamps/all`（公開）→ `{stamps:[{id, name, url, user_id?, username?, created_at?}]}`（リアクションピッカー用）
  - `GET /api/stamps`（認証必須、自分のスタンプ）
  - `POST /api/stamps`（認証必須、multipart `file` + `name`）: `name` は `[A-Za-z0-9_]{1,30}`、保存時は `:name:`。画像は ≤5MB の JPEG / PNG / GIF / WebP。Free は最大 **5** 個、Flaxia+ は最大 **1000** 個。重複は HTTP 409。読み込みは `readBytesBounded(5MB)`。
  - `DELETE /api/stamps/:id`（認証必須）
- アンケート: 投稿 DTO の `poll: Poll?`（`id`, `question`, `multipleChoice`, `endsAt`, `imageKey`, `options: [PollOption(id, poll_id, label, votes_count)]`, `userVote`, `expired`）。Poll / PollOption のフィールド名は **camelCase（`poll_id` / `votes_count` のみ snake_case）**。
- 投票: `POST /api/polls/:pollId/vote {optionId}` → `{options, userVote}`。**単一の `optionId`** を送信する単一選択（期限前は投票先を変更できる）。`expired == true` または未ログイン時は投票不可。レスポンスの `options` / `userVote` で表示を更新する。

### リンクプレビュー / 通報 / バグ報告

- リンクプレビュー: `GET /api/link-preview?url=<url>`（認証必須、30 回/分）→ `{title, description, image, siteName, url}`。投稿には保存されない。クライアントは本文の最初の http(s) URL（`LinkText.extractFirstUrl`）について、ログイン中かつ非コンパクトな PostCard でプレビューカードを表示する（`LinkPreviewCache` インメモリ最大 100 件）。読み込み中・失敗・未ログイン・compact では非表示。画像 / リンク先は `http(s)` のみ外部ブラウザで開く。
- 通報: `POST /api/report`（認証必須）。JSON `{post_id, category, dmca?}` → `{success, report_id}`。
  - カテゴリは 11 種: `spam` / `harassment` / `inappropriate` / `misinformation` / `other` / `hate_speech` / `copyright` / `csam` / `malware` / `privacy` / `nsfw_untagged`（`ReportCategories`）。
  - `copyright` は `dmca: {work_description (≤2000), reporter_email, sworn: true}` が必須。
  - 自分の投稿は通報不可（PostCard のオーバーフローメニューに「通報」を表示するのはログイン中かつ自分の投稿でない場合のみ）。`ReportPostDialog` でカテゴリ radio・DMCA 入力・エラー / 成功表示。
- バグ報告: `POST /api/bug-reports`（認証必須、multipart）。フィールド:
  - `feature`: `""` / `timeline` / `arcade` / `chat` / `crowd` / `account` / `other`
  - `summary`（必須、≤100）、`details`（必須、≤5000）、`reproduction`（任意、≤2000）、`language`（`ja`）
  - `publicConfirmation`（`'true'` 必須）、`screenshotConsent`（`'true'` / `'false'`）、`diagnosticsConsent`
  - `diagnostics` JSON: `appVersion`, `commit`, `os`, `browser`, `occurredAt`（各 ≤120、合計 ≤4096）。`diagnosticsConsent == true` のときのみ送信
  - 任意の `screenshot` ファイル（≤5MB、PNG / JPEG / WebP / GIF、`screenshotConsent == true` が必要）。読み込みは `readBytesBounded(5MB)`。
  - レスポンス `{issueNumber, issueUrl, duplicate?}`。レート制限・各エラーコードの日本語マッピングあり。設定画面のサポート行から `BugReportDialog` を開く（ログイン中のみ）。Issue は公開される場合がある。
- リンクプレビュー・通報・バグ報告・スタンプの API は `ExtrasApi.kt` / `ExtrasRepository.kt` / `ExtrasModels.kt` にまとめ、認証必須呼び出しは `authedCall` を経由する（ただし `getAllStamps` は公開）。

### アーケード / ゲームプレイヤー

- 一覧: 本家風の全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。ログイン中は `recommended=true`（`GET /api/games?recommended=true&limit=20&offset=...`）、未ログインは `shuffle=true&limit=20&offset=<offset>&token=<token>`（`GameApi.kt` の `getGames`。必要に応じて `cursor` も渡せる）→ `ArcadeGamePage(games, hasMore, token, offset)`（camelCase）。実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。SWF 投稿は上流の一覧に出ない。`ArcadeViewModel(gameRepository, postRepository, authRepository)` が Fresh / Bookmark を `PostRepository` 経由でトグル（ログイン導線、pending ガード、世代レースガード、認証遷移時の世代更新）。UI は全画面サムネイル + スクリム、中央プレイボタン / ページタップ → GamePlayer、右側レール Fresh（rose アクティブ / 件数）/ コメント（reply アイコン + 件数 → スレッド）/ Bookmark（アクティブ / 件数）/ 共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザ）、左下タイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前の先読み、読み込み中 / 終端、更新、Snackbar、空 / エラー / 読み込み。文字列 `arcade_play` / `arcade_tap_to_play` / `arcade_swipe_hint` / `arcade_share` / `arcade_content_*` / `arcade_title_*` / `arcade_score_failed`。
- ゲーム投稿判定は `Post.payloadKey` または `Post.swfKey` が存在する投稿。PostCard にサムネイル（`MediaUrls.thumbnailUrl(post.thumbnailKey)`）と「ゲームをプレイ」ボタンを表示し、`ArcadeRoutes.game(postId)` へ遷移する。
- `GamePlayerViewModel` が `GET /api/posts/:id` で投稿メタデータを取得し、`Post.swfKey` が `swf/` で始まる場合はレガシー SWF モード、それ以外はサンドボックスモードを選択する。
  - **SWF モード**: `https://flaxia.app/api/ogp-player/<postId>` を WebView で表示。Ruffle を unpkg から読み込む。上流の CSP が WebView 内の Ruffle WASM をブロックするため、`shouldInterceptRequest` で SWF プレイヤーの main-frame レスポンスだけを**セッション Cookie なしの専用 OkHttp クライアント**で取得し、CSP ヘッダ（`content-security-policy` / `-report-only` 等）を除去して返す（対象は `https://flaxia.app` 既定ポート -1 / 443 の GET と player URL 先頭一致、取得失敗時は null ではなく合成 502 を返す）。Ruffle 設定は `preferredRenderer: 'webgl'` を注入する。レイアウトは `SWF_VIEWPORT_FIX_JS` で html / body / Ruffle 要素をビューポートに合わせる。
  - **サンドボックスモード（zip / HTML / wvfs）**: `https://flaxia.app/game-loader/player?post=<postId>` を WebView で表示し、`onPageFinished` で `SANDBOX_FOCUS_JS` と `GAME_BRIDGE_JS` を注入する。ローダーのヘッダ / metrics / output を隠し、`#game` と iframe を全画面化（`visualViewport` の px フォールバック + resize / mutation 追従）、`#status` は loading / error のときだけ画面下部の小さなピルで表示する。ゲームローダー / SDK プロキシ: `shouldInterceptRequest` / `ServiceWorkerClient`（サンドボックスモードのみ、`https://flaxia.app` 既定ポートへのリテラル GET のみ、パスは最大 5 回デコード検証）が `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` を `sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒タイムアウト、User-Agent、リダイレクト無効で 3xx は失敗）で取得し、本文を改変せず返す（SDK は無改変 / byte-identical、本文 16MB 上限、失敗時は合成 502、キャッシュ最大 64 件 AND 合計 64MB）。詳細は前述のプロキシ / キャッシュ / Service Worker の項を参照。
- WebView 設定（両モード共通）: JavaScript / DOM Storage / database / wide viewport 有効、ミックスドコンテンツ互換、ズーム無効、`allowFileAccess = false`、`allowContentAccess = false`、スクロールバー / オーバースクロール / 長押し無効、テーマ背景色、プログレスバー、初回ローディングオーバーレイ、main-frame の通信エラー / HTTP ≥400 でエラーオーバーレイ（再試行 + 外部ブラウザで開く）、ライフサイクルで `onPause` / `onResume`、`keepScreenOn`、`WebChromeClient` でフルスクリーンカスタムビュー、破棄時に `removeJavascriptInterface` / `stopLoading` / `about:blank` / `destroy`。戻る操作は `BackHandler` と履歴戻り。
- ホスト許可リストは `sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app`。それ以外の http(s) ホストは外部ブラウザ（`Intent.ACTION_VIEW`）へ委譲し、非 http(s) スキームはブロックする。非公開 / 未公開投稿をゲームプレイヤーに渡さず、公開ゲーム投稿の `postId` のみを使う。
- ゲームプレイヤーはアプリのセッション Cookie を使用しない（SWF の main-frame 取得も Cookie なし、サンドボックスのプロキシ取得も Cookie なし）。トップレベルが `https://flaxia.app` でも WebView にアプリのセッション Cookie は同期しない。読み込み前と破棄時に `clearWebViewCookieJarAndSession()` が `flaxia.app` と `sandbox.flaxia.app` 向け `session` Cookie を host-only（`session=; Max-Age=0; Path=/; Secure; HttpOnly`）と `Domain=flaxia.app` 付きの双方で失効させ、`CookieManager.removeAllCookies { flush() }` + `flush()` で全 Cookie を削除する（値はログに出さない）。プレイヤー WebView は `setAcceptThirdPartyCookies(this, false)`。Crowd バックグラウンド無効時はプレイヤー表示中 `setAcceptCookie(false)` とし破棄時に元の値へ復元するが、Crowd バックグラウンド有効時は共有 CookieManager の認証を壊さないためグローバルな `acceptCookie(false)` は行わない（プロキシ / SWF 取得の Cookie なしアクセス、読み込み前 / 破棄時の全 Cookie 削除 + flush、サードパーティ Cookie 拒否で緩和）。`Origin` 偽装やファイルアクセスを許可しない。公式 Web への切り替えは行わない。
- 上流の一部レガシー HTML 投稿は 404 を返す（サンドボックスのエラーピル表示。クライアント側では修正不能）。
- 専用のマルチプレイ画面 / ルート / TopAppBar アクションは持たない（旧 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` / `onOpenMultiplayer` は削除済み）。

### マルチプレイ（サンドボックスゲーム / ネイティブ WebSocket）

- 専用画面 / ルート / TopAppBar アクションは持たない。`GamePlayerScreen` のサンドボックスローダーに `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（`WebView.post` でメインスレッド、ページごとに `SecureRandom` で生成するトークンを定数時間比較し 256k 文字超の payload を拒否）と `GAME_BRIDGE_JS` を追加する。`GAME_BRIDGE_JS` はトークンをクロージャに保持し、`window.addEventListener('message')` で `event.origin === 'null'` かつ `event.source` がゲーム iframe（`#game iframe, main iframe`、なければ全 iframe）の `contentWindow` に一致するイベントのみ受理し、`type` が `MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` の JSON をトークン付きで `FlaxiaAndroidGame.send(token, JSON.stringify(d))` によりネイティブへ転送する（複数回注入防止フラグ付き）。ネイティブからは `window.__flaxiaDispatchToGame(msg)` が各ゲーム iframe の `contentWindow.postMessage(obj, '*')` で送る。破棄時は `removeJavascriptInterface("FlaxiaAndroidGame")`・`disposed` ガード・`session.dispose()`。
- データ層:
  - `data/api/MultiplayerModels.kt` / `MultiplayerApi.kt`: `createRoom`（`POST /api/multiplayer/rooms` `{gameId, maxPlayers:8, isPublic:true, metadata?}` → `{roomId, gameId, hostId, maxPlayers, isPublic, createdAt}`）、`joinRoom`（`POST /api/multiplayer/rooms/:id/join` → `{success, roomId, userId, wsUrl}`）、`leaveRoom`（`POST /api/multiplayer/rooms/:id/leave` → `{success}`）、`createMultiplayerSocketTicket`（`POST /api/multiplayer/rooms/:roomId/socket-ticket` → `{ticket}`、60 秒 TTL・30 回/分）、`submitMultiplayerScore`（`POST /api/multiplayer/scores` `{gameId, score, label?, metadata?}` → `{id, score, label?}`）、`getMultiplayerScores`（`GET /api/multiplayer/scores/:gameId?limit=50&userId=...`、公開）。
  - `data/repository/MultiplayerRepository.kt`: `createRoom` / `joinRoom` / `leaveRoom` / `createSocketTicket` / `submitScore` は `authedCall`、`getScores` は公開（`authedCall` を通さない）。`openMultiplayerSocket(wsUrl, ticket, listener)` は専用の standalone OkHttp WebSocket クライアント（connect 15 秒、read タイムアウトなし、ping 20 秒、CookieJar なし、`User-Agent: FlaxiaPulse/<version>`、`buildMultiplayerSocketUrl` が `ws://` / `wss://` を HTTP(S) に変換して `wsUrl` に `?ticket=...` を設定し `token` クエリを除去、URL / チケットはログに出さない）。`cancelSocket` を提供。
  - `data/multiplayer/MultiplayerProtocol.kt`: JSON パース（`parseGameBridgeMessage` / `extractType`）、`multiplayerErrorMessage`、`p2pRelayMessages()`（ソケット開始時に 1 回だけ `MULTIPLAYER_P2P_STATE {state:"disconnected"}`）、`serverMessageToParentMessages(serverJson, gameId, memberIds?, seenPeerEnvelopeIds?)`、`gameMessageToWsMessages(gameJson, nowMillis, peerEnvelopeId?)`、`mapPeerData`。上流 `MultiplayerManager` 互換の変換を実装する。
  - `data/multiplayer/MultiplayerSession.kt`: `MultiplayerConnectionState`（`Disconnected` / `Connecting` / `Connected(roomId, userId, isHost)`）、`connect(gameId, roomId?)` / `disconnect()` / `dispose()` / `handleGameMessage(json)`。世代カウンタ + `synchronized` 状態保護で古い接続・応答を破棄し、`disconnect` / `dispose` はソケットを閉じて best-effort で `leaveRoom` する。
- フロー: `MULTIPLAYER_CONNECT {gameId, roomId?}` を受けると、`roomId` があれば直接 `joinRoom`、なければ `createRoom` → `joinRoom`。`join.wsUrl` / `ticket` を取得して `wss://flaxia.app` ベース + `wsUrl` + `?ticket=...` へ接続する（`openSocket` は `MultiplayerRepository.openMultiplayerSocket`）。ソケット開始時に `MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回通知し、接続中は 120 秒ごとに `{"type":"request_state"}` を送信する（DO の 300 秒 inactivity 対策）。未ログイン / セッション切れは `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED" ...}`、その他は `FORBIDDEN` / `RATE_LIMITED` / `NETWORK` / `ROOM_JOIN_FAILED` / `CONNECTION_ERROR` / `DISCONNECTED` / `INVALID_CONFIG` などへマッピングして親へ通知する（`messages` は日本語）。チケット / URL はログ出力しない。WebView のセッション Cookie 同期は行わない（読み込み前 / 破棄時に `session` 失効 + `CookieManager.removeAllCookies` + flush で全 Cookie 削除、サードパーティ Cookie 拒否、Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)`）。
- プロトコル変換（リレー専用、WebRTC P2P なし。サーバーの `signal` は無視）:
  - サーバー → ゲーム: `room_state` → `MULTIPLAYER_ROOM_STATE {room, players}`、`player_joined` → `MULTIPLAYER_PLAYER_JOINED {player}`、`player_left` → `MULTIPLAYER_PLAYER_LEFT {userId?}`、`player_ready` → `MULTIPLAYER_PLAYER_READY {userId?, ready?}`、`game_start` → `MULTIPLAYER_GAME_START`、`game_state` → `MULTIPLAYER_STATE {gameId, state?, timestamp?}`（`gameId` を注入）、`player_input` → `MULTIPLAYER_PLAYER_INPUT {userId?, input?}`、`game_over` → `MULTIPLAYER_GAME_OVER {winner?, scores?}`、`host_changed` → `MULTIPLAYER_HOST_CHANGED {newHostId?}`、`chat` → `MULTIPLAYER_CHAT {userId?, username?, message?}`、`error` → `MULTIPLAYER_ERROR {code?, message?}`、`peer_data` → `MULTIPLAYER_PEER_DATA {data}`（`userId` がメンバー一覧にいれば受理、`{v:1,id,data}` エンベロープを展開し ID で重複排除、ペイロード上限超過は破棄）。
  - ゲーム → WS: `MULTIPLAYER_SET_READY {ready}` → `{type:"ready", ready}`、`MULTIPLAYER_START_GAME` → `{type:"start_game"}`、`MULTIPLAYER_INPUT {input}` → `{type:"input", input?, timestamp:<現在時刻>}`（ゲーム側 timestamp は無視）、`MULTIPLAYER_CHAT {message}` → `{type:"chat", message}`、`MULTIPLAYER_REQUEST_STATE` → `{type:"request_state"}`、`MULTIPLAYER_SEND_PEER_DATA {data}` → `{type:"peer_data", data:{v:1,id,data}}`（エンベロープ ID はセッション / 連番から生成）。サイズ上限: チャット 500 文字、peer data 64KB（`MAX_MULTIPLAYER_PEER_DATA_BYTES`）、WS フレーム 128KB（`MAX_MULTIPLAYER_WS_FRAME_BYTES`）、ID 128 文字。不明 / 不正フレームは無視。
- JS ブリッジの称号 / スコア / ID ハンドリング:
  - `REQUEST_IDENTITY` → 親へ `PLAYER_IDENTITY {identity:{userId, username, displayName, avatarKey, equippedTitle:{id, name, nameJa, description, descriptionJa, icon}|null}}`（`AuthState.LoggedIn` のユーザー + `equipped_title_id` がある場合の称号フィールド。未ログイン / `Loading` は null）。
  - `POST_SCORE {score, label}` → `score` は有限数値 0..1e9、`label` は文字列 ≤64 を検証し、`MultiplayerRepository.submitScore(SubmitScoreRequest(gameId = postId, score, label))` → 成功で親へ `SCORE_SUBMITTED {score, label}`（レスポンスの値、異常時は要求値を採用）、失敗時は Toast「スコアを送信できませんでした」。
  - `CREATE_TITLE` / `AWARD_TITLE` → `titleId`（`^[A-Za-z0-9._:-]+$`、≤128）・`name`（≤64）・任意の `nameJa`（≤64）/ `description` / `descriptionJa`（各 ≤200）/ `icon`（≤512）を検証し、`UserRepository.createGameTitle` / `awardGameTitle`（`authedCall`、`POST /api/titles/game` / `POST /api/titles/game/award`、`GameTitleRequest {postId, titleId, name, nameJa?, description?, descriptionJa?, icon?}`）を呼ぶ。成功で親へ `TITLE_CREATED` / `TITLE_AWARDED {titleId}` と Toast「称号を作成しました」/「称号を獲得しました」。失敗で `TITLE_ERROR {code, message≤500, titleId?}` を返す。`code` はサーバーの `ApiException.errorCode`（大文字 `SERVER_ERROR_CODE_REGEX` に一致する場合。例: `TITLE_NOT_FOUND` / `TITLE_LIMIT` / `TITLE_CONFLICT` / `INVALID_TITLE` / `RATE_LIMITED` / `FORBIDDEN`）を優先し、なければ HTTP ステータスから `400→INVALID_TITLE`, `401→UNAUTHENTICATED`, `403→FORBIDDEN`, `404→POST_NOT_FOUND`, `409→TITLE_CONFLICT`, `429→RATE_LIMITED`, その他→`INTERNAL`、`IOException→NETWORK`。ゲーム作者のみ作成可（`POST /api/titles/game`）、ログイン中プレイヤーは付与可（`POST /api/titles/game/award`、冪等、ゲームスコープのみ、プラットフォーム既存称号は対象外）。管理者 / クレーム / マイルストーン API はない。
- 制約 / 未検証: サンドボックスのトップレベルは公式 `https://flaxia.app` のため、インライン埋め込み SDK・バンドル SDK・`flaxia.app` を含む明示的な `allowedOrigins` のゲームも公式 Web 同様に動作する（`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応で、公式 Web でも動作しない）。未対応エントリ（`.md` / `.DS_Store` 等）を含む ZIP や `<script type="module">` のゲームは WVFS フォールバックになる（上流ランタイムの挙動）。リレー専用で WebRTC P2P の低遅延経路はない。ログイン済み実機でのライブ実行確認は未実施。

### 設定 / テーマ / プロフィール編集（称号・表示名色・ヘッダー）

- 設定タブ（`SettingsRoutes.ROUTE = "settings"`）はボトムバー 4 タブの「設定」（ホーム / アーケード / 通知 / 設定）に対応する。
- テーマ: `data/preferences/AppPreferences.kt` が `SharedPreferences` `flaxia_app_prefs` の `theme_mode`（`SYSTEM` / `LIGHT` / `DARK`）を `StateFlow` で保持し永続化する。`MainActivity` が `ThemeMode` を `collectAsStateWithLifecycle` し、`FlaxiaPulseTheme(darkTheme = ...)` へ渡す。設定画面の 3 択 segmented button で即時切替・永続化。
- 設定画面のセクション: アカウント（未ログイン: ログイン / 新規登録、ログイン済み: プロフィールカード + プロフィールを見る / プロフィールを編集 / 保存した投稿 / 予約投稿 / ログアウト確認）、表示（テーマ）、通知（バックグラウンド通知トグル。旧通知画面から移動。`POST_NOTIFICATIONS` 実行時許可フローとメッセージ）、Vault（`VaultSettingsSection`、状態・ロック解除・ロック・`Disabled` 時の「Vault を有効化」・`Unlocked` 時の「鍵をローテーション（リカバリーフレーズ再生成）」）、カスタムスタンプ管理、Flaxia Crowd、サポート（バグを報告）、アプリ情報（`BuildConfig.VERSION_NAME`、免責、AGPL-3.0、Flaxia / GitHub リンク）。
- プロフィール編集（`SettingsRoutes.PROFILE_EDIT_ROUTE = "account/edit"`、`ui/account/ProfileEditScreen.kt` / `ProfileEditViewModel.kt`）:
  - `PATCH /api/users/me`（multipart）: `display_name`（≤50 文字、トリム後必須）、`bio`（≤200 文字）、`name_color`（空で解除。Flaxia+ または admin が必要。非 Plus は 403 `plus_required`）、`equipped_title_id`（空で解除。所有称号のみ選択可）、`header` ファイル（≤5MB、JPEG / PNG / GIF / WebP。クライアントはサイズ / MIME を検証）、`remove_header`（`true` でヘッダー削除）。`bio` は空文字にすると multipart では「変更なし」扱いになるため、`UserRepository.updateProfile` が multipart 成功後に JSON `PATCH /api/users/me {"bio":""}` を追加送信して空 bio を永続化する。保存後は `AuthRepository.refreshCurrentUser()` で `GET /api/me` を再取得して `AuthState` を更新する。
  - `name_color` パレットは 12 色: `#ef4444`, `#f97316`, `#f59e0b`, `#84cc16`, `#22c55e`, `#10b981`, `#14b8a6`, `#06b6d4`, `#3b82f6`, `#6366f1`, `#8b5cf6`, `#ec4899`（`util/NameColors.kt` の `NAME_COLOR_PALETTE` / `normalizeNameColor`）。非 Plus にはロック表示 + 説明を出し、色は編集不可。
  - 称号一覧: `GET /api/titles/me` → `{titles: [{id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped}], equipped_title_id}`。個別装備 API は `PUT /api/titles/me/equipped {titleId: string|null}`（`buildEquipTitleJson` が明示的に `null` を送る）だが、ProfileEdit の保存は multipart の `equipped_title_id` に統合する。UI は所有称号の radio リスト（アイコン URL / テキストフォールバック、読み込み中 / エラー再試行 / 空表示）。
  - UI はヘッダープレビュー / 画像選択 / 削除（`readBytesBounded(5MB)`）、アバター / 表示名 / 自己紹介、表示名色のライブプレビュー、称号選択を備える。プロフィール編集は所有済み称号から選択する（プラットフォーム既存称号の獲得 / クレーム機能は持たない）。ゲーム投稿のゲーム SDK からは `CREATE_TITLE` / `AWARD_TITLE`（`POST /api/titles/game` / `POST /api/titles/game/award`）でゲーム作者による称号作成・ログイン中プレイヤーによる獲得ができ、`REQUEST_IDENTITY` は装備称号を返す（上記「マルチプレイ」参照）。`language` / `ng_words` は編集しない。ヘッダー画像は `MediaUrls.headerUrl` でプロフィール画面上部にカバー表示する。

### Flaxia Crowd バックグラウンド参加

- オプトイン機能で、設定タブ内の `ui/crowd/CrowdSettingsSection.kt` のトグルのみで制御する（専用の Crowd ルート / 画面は作らない）。未ログイン時はトグル無効 + ログイン案内。
- 同意確認: 同意未確認でトグル ON にすると全画面の同意シート（`CrowdConsentSheet`）を開き、公式の `https://flaxia.app/settings?category=crowd` を WebView で読み込む。アプリのセッション Cookie を `CookieStore.sessionCookieValue()` から `session=<value>; Path=/; Domain=flaxia.app; Secure; HttpOnly` で同期し（値はログに出さない、シート破棄時に期限切れ削除）、許可リスト（`flaxia.app` / `*.flaxia.app`）外は外部ブラウザへ委譲する。警告 / 開示文（モデルのダウンロードが数百MB〜1GB以上、通信・メモリ・バッテリー・発熱）を表示する。
- 同意状態の検出: 約 1 秒間隔で JS `document.querySelector('.settings-switch').checked` を評価し、`'granted'` / `'ready'` / `'none'` を得る。`granted` で `consent_confirmed=true` を保存し、トグル ON 操作中ならシートを閉じてバックグラウンドサービスを開始する。`ready` なら `consent_confirmed=false`（公式ページで同意取り消し）。
- バックグラウンド状態: `CrowdBackgroundController` が `SharedPreferences` `flaxia_crowd_prefs`（`background_enabled` / `consent_confirmed`）を管理。定数は `EXTRA_OPEN_SETTINGS = "open_settings"`、`CHANNEL_ID = "flaxia_crowd"`、`NOTIFICATION_ID = 2001`、`ACTION_START` / `ACTION_STOP`。`setEnabled(context, enabled): Boolean` は失敗時（FGS 開始不可など）に `background_enabled=false` へ戻す。コンテンツ / 停止の `PendingIntent` を提供。トグル OFF で停止。
- `CrowdBackgroundService`:
  - `AndroidManifest.xml`: `foregroundServiceType="specialUse"`、`android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` プロパティ、権限 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK` / `POST_NOTIFICATIONS`。
  - 低重要度の常駐通知「Flaxia Crowd を実行中」（`ic_stat_notification`）+ 「停止」アクション。通知タップは `MainActivity` を `open_settings` extra 付きで開き、`MainActivity` が extra を消費して設定タブへ遷移させる。
  - `PARTIAL_WAKE_LOCK`（`FlaxiaPulse:Crowd`）を取得。ライフサイクル終了 / 停止 / エラー時に解放。
  - オフスクリーン WebView で公開 `https://flaxia.app/` を共有アプリ WebView データディレクトリ / localStorage で読み込み、公式 SPA のブートストラップが保存済み同意を使って `@flaxia/node` を自動開始する。`WebView.setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)`、JavaScript / DOM Storage 有効、`allowFileAccess=false`、`allowContentAccess=false`、http(s) かつ `flaxia.app` / `*.flaxia.app` のみ許可。`onRenderProcessGone` ではクラッシュせず `background_enabled=false` を保存して WebView を破棄しサービスを停止する。`START_NOT_STICKY`。破棄時に WebView と WakeLock を解放。
  - 前面 / 背面の受け渡し: バックグラウンド開始時に同意シートの WebView は破棄され、バックグラウンド有効中は前景の同意 WebView を表示しない。
- 制約: 公式設定ページがログイン必須のため Flaxia ログインが必要。ログイン済み実機でのランタイム FGS / 本格的なノード実行は未検証。モデルダウンロードは数百MB〜1GB以上になり得る。FGS `specialUse` は OS / Play ポリシーの影響を受ける場合がある。同意・警告文を UI に表示する。

### バックグラウンド通知

- 実装は `work/NotificationPollScheduler.kt` と `work/NotificationPollWorker.kt`。WorkManager `PeriodicWorkRequestBuilder` で **15 分間隔**（`NetworkType.CONNECTED`）の一意な周期 work（`UNIQUE_WORK_NAME = "flaxia_notification_poll"`、`ExistingPeriodicWorkPolicy.UPDATE`）を登録する。FCM は使わない。R8 で Worker クラス名を保持するため、`app/proguard-rules.pro` に `NotificationPollWorker` の keep ルールを定義する。
- 有効化トグルは**設定タブの通知セクション**（`SettingsScreen`）に置く（旧通知画面から移動）。Android 13 以降は `POST_NOTIFICATIONS` をトグル操作時に `ActivityResultContracts.RequestPermission` で要求し、拒否時は有効化しない。許可がない限り通知を投稿しない（`NotificationPollWorker.canPostNotifications` で確認）。
- `GET /api/notifications` で通知を取得し、初回実行時は最新の `created_at`（なければ現在時刻）を最終確認時刻として保存して通知を出さない。以降は最終確認時刻より新しい未読通知があれば要約のローカル通知を投稿する（`NOTIFICATION_ID = 1001`、チャンネル `CHANNEL_ID = "flaxia_notifications"`、小アイコン `ic_stat_notification`）。`5xx` / `IOException` は `Result.retry()`。
- 通知タップ用 `PendingIntent` は `MainActivity` への Intent に `EXTRA_OPEN_NOTIFICATIONS = "open_notifications"`（true）を付与する。`MainActivity` の `onCreate` / `onNewIntent` で extra を検出・削除し、通知タブ（`notifications` ルート）へ遷移させる。extra 名は `NotificationPollScheduler` の定数を使う。
- 有効化状態と最終確認時刻は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_push_prefs`）に保存する。画面表示中の既存の 60 秒間隔ポーリング（`repeatOnLifecycle(STARTED)`）は併用する。

### メディア URL

- URL を手組みせず、必ず共通ヘルパー（`util/MediaUrls.kt`）を使う。
  - 画像: `https://flaxia.app/api/images/{r2_key}`（`attachments[].kind == "image"`）
  - アバター: `avatar_key` があれば `https://flaxia.app/api/images/{avatar_key}`、`null` なら `https://flaxia.app/api/images/default-avatar`
  - 音声: `/api/audio/...`、動画: `/api/video/...`、ドキュメント: `/api/documents/...`
  - サムネイル: `thumbnailUrl(thumbnailKey)`（`thumbnail_key`）、画像: `imageUrl(imageKey)`（アンケート画像 `poll.imageKey`）、レガシー GIF: `legacyGifUrl(gifKey)`、ヘッダー: `headerUrl(headerKey)`
  - カスタムスタンプ URL・称号アイコン等の API が返す相対 / 絶対 URL は `MediaUrls.resolveUrl` で解決する（`http(s)`、`//`、`/` 先頭、それ以外は `https://flaxia.app/` 基準）。`stamp_url` は `resolveUrl` 後に Coil で表示する。
  - 投稿 DTO の添付は `attachments[].r2_key` だが、アップロード API の入力は `{key, kind}` であり、`MediaUrls` の引数と混同しない。

### ユーザー / 通知 / エラー

- プロフィール: `GET /api/users/:username` → `{user: {...}}`。フォロー: `POST /api/users/:username/follow` → `{following: true, followers_count, following_count}`。解除: `DELETE /api/users/:username/follow` → `{following: false, ...}`。
- プロフィール編集: `PATCH /api/users/me`（multipart、上記「設定 / テーマ / プロフィール編集」参照）。旧 JSON `{display_name, bio}` 経路（`updateProfile(displayName, bio)`）は空 bio のクリア用フォールバックとしても使用する。保存後は `AuthRepository.refreshCurrentUser()` 経由で `GET /api/me` を再取得する。
- 通知: `GET /api/notifications` → `{notifications: [...], unread_count}` を画面表示中は **60 秒間隔**でポーリングする（通知に WebSocket はない）。一括既読: `POST /api/notifications/read-all`。バックグラウンドは上記 WorkManager の 15 分間隔。
- エラーは `{"error":"message", "code"?: "..."}` 形式。HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 を `ApiException(status, errorCode, message)` へ変換する。`FlaxiaApi.parseApiError` は `errorCode` に JSON の `code` を優先採用し（なければ `error`）、`message` には `error`（なければ `HTTP <status>`）を設定する（既存のメッセージ文字列チェックを壊さず、称号・バグ報告・スタンプ・プロフィール等のエラーコード判定を正確にするため）。
  - 401: 認証切れとして扱い、ログインを促す（フォロー中タブなど）。ただし**プレサインドストレージの 401・Vault の `POST/PUT /api/vault/keys` の 401（誤パスワード）・公開のマルチプレイスコア取得 401 はセッションを破棄しない**。Vault の正しいパスワード / フレーズはロック解除側で判定する（`POST/PUT /api/vault/keys` は `authedCall` を通さず Cookie は送信し、401 を `WRONG_PASSWORD` に変換）。
  - 409（Vault アイテム保存 / 鍵ローテーション）: 鍵バージョン不一致（`KEY_CHANGED`）として再ロックし日本語メッセージを表示。Vault アイテム削除の 404 は無視する。ローテーションの 409 は `KEY_CHANGED` + `lock()`、404 は `VAULT_DISABLED` + `lock()`。
  - 403 `plus_required` / `title_not_owned` / 409 スタンプ重複 / 429 レート制限 / バグ報告・称号の各エラーコードは画面ごとに日本語メッセージへ変換する。称号エラーはサーバーの `code` を優先し、なければ HTTP ステータス（400 `INVALID_TITLE` / 401 `UNAUTHENTICATED` / 403 `FORBIDDEN` / 404 `POST_NOT_FOUND` / 409 `TITLE_CONFLICT` / 429 `RATE_LIMITED` / その他 `INTERNAL`）と `IOException` の `NETWORK` にマッピングする。
  - 404: ゲーム投稿 / 通報対象 / 予約投稿の削除済みなどで表示を分ける。予約投稿の 409 はすでに公開済みとして日本語表示。
  - 400（サーバーの予約投稿編集）: 編集不可としてエラーを表示する（再スケジュール API はないが、アプリはクライアント側の削除 + 再作成で編集を提供する）。
  - 429: 連打を抑え、待機を促すメッセージを表示する。
  - 410: `authentication_moved`。PKCE フローへ誘導する。
- オフライン用のミューテーションキューや楽観的永続化は持たない。失敗時はエラー表示とリトライで対応する（トグルの楽観的更新は失敗時にロールバックする）。
- 未実装 / 制約: Flaxia Mail / マップ / 翻訳（別アプリ分離予定・スコープ外）、DM（上流で削除済み）、FCM の真のプッシュ通知（WorkManager 15 分間隔で代替。上流の FCM 登録 API `{type:"fcm", endpoint:<token>}` は将来利用可能）、WebRTC P2P マルチプレイ（ネイティブ WebSocket はリレー専用）、Vault の VK ローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリング（Flaxia Web 版の設定で実施。アプリはロック解除・有効化・エンベロープローテーション・下書き・推薦プロファイル。下書き保存は visibility `public` 固定、非 public の下書きは読み込み不可で削除のみ可）、予約投稿のネイティブ編集 / 再スケジュール API（クライアント側の削除 + 再作成で代替）、プラットフォーム既存称号のクレーム / 管理者向け API（ゲーム作者によるゲーム称号作成とプレイヤー獲得はゲーム SDK 経由で実装済み）、複数選択アンケート、引用投稿の作成、課金、管理画面、iOS / デスクトップ対応。ログイン済み実機での Vault 有効化 / ローテーション / ロック解除・予約投稿・おすすめクライアントランキング・ネイティブマルチプレイ・称号 / スコア送信の実行検証は未実施。

## Android / Deep link

- `app/src/main/AndroidManifest.xml` の `MainActivity` に `flaxia://auth/callback` の intent-filter（`scheme=flaxia`、`host=auth`、`path=/callback`、`category.BROWSABLE`、`launchMode=singleTask`）を維持する。`onNewIntent` でもディープリンクを処理する。
- ディープリンク受信時は scheme / host / path と `code`・`state` の存在を検証する。
- `MainActivity` は `onCreate` / `onNewIntent` で `NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS`（`open_notifications`）extra を検出したら extra を削除し、通知タブへ遷移するシグナルを `FlaxiaPulseRoot`（`FlaxiaNavHost.kt`）へ渡す。Crowd 通知タップ用の `CrowdBackgroundController.EXTRA_OPEN_SETTINGS`（`open_settings`）extra も同様に検出・削除し、設定タブ（`SettingsRoutes.ROUTE`）へ遷移させる。通知タップ用 `PendingIntent` は `FLAG_IMMUTABLE` を付ける。
- `MainActivity` は `AppContainer.appPreferences.themeMode` を購読し、`FlaxiaPulseTheme(darkTheme = ...)` とログイン URL のテーマ引数に反映する。
- 権限は `INTERNET`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`WAKE_LOCK`。`POST_NOTIFICATIONS` は Android 13（TIRAMISU）以降、設定画面のバックグラウンド通知トグルで `ActivityResultContracts.RequestPermission` により実行時要求し、拒否時は有効化しない。
- `CrowdBackgroundService` は `exported="false"`、`foregroundServiceType="specialUse"`、`stopWithTask="false"`、`PROPERTY_SPECIAL_USE_FGS_SUBTYPE` プロパティ付きで Manifest に宣言する。
- `android:allowBackup="false"` を維持し、Cookie・通知設定・Crowd 設定・テーマ設定をバックアップ対象に含めない。
- ゲームプレイヤーは `GamePlayerScreen` の Android WebView を使い、ホスト許可リスト（`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app`）を外れた URL は外部ブラウザへ委譲する。SWF の `shouldInterceptRequest` は main-frame の SWF プレイヤー URL のみ、Cookie なしクライアントで CSP を除去して返す。サンドボックスの `shouldInterceptRequest` / `ServiceWorkerClient`（サンドボックスモードのみ）は `https://flaxia.app` 既定ポートへのリテラル GET のみで `uri.encodedPath` + `encodedQuery` を検証し、`flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` のみを `https://sandbox.flaxia.app` から Cookie なしクライアント（リダイレクト無効、16MB 上限）で取得し、ヘッダは自前生成のみ、本文を改変せず返す（最大 5 回デコード後の `..` / `/` / `\` / `?` / `#` / `;` / 制御文字 / 残存 `%XX` 等は拒否、失敗は合成 502）。`ServiceWorkerController.getInstance().setServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付きで登録し最後の破棄で `setServiceWorkerClient(null)` により解除して（失敗時は無害な GET 専用プロキシが残る）`/game-loader/sw.js` を `flaxia.app` で提供する。SWF の main-frame は `https://flaxia.app` 既定ポート GET のみを Cookie なしクライアントで取得し失敗時は合成 502 を返す。フルスクリーン表示（`onShowCustomView`）と戻る操作（`BackHandler` / 履歴戻り）を維持し、画面破棄時に JS インターフェース削除・HTTP 切断・WebView 破棄を行う。
- サンドボックスゲームブリッジ（`GamePlayerScreen` の `FlaxiaAndroidGame.send` + `GAME_BRIDGE_JS`）は WebView にセッション Cookie を同期しない。マルチプレイは `MultiplayerRepository.openMultiplayerSocket` の Cookie なし OkHttp WebSocket + 短命チケット（`?ticket=...`、URL / チケットはログ出力しない）で行う。ゲームプレイヤー（サンドボックス / SWF）の読み込み前と破棄時に `clearWebViewCookieJarAndSession()` が `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` で失効させ、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除する（値はログに出さない）。プレイヤー WebView は `setAcceptThirdPartyCookies(this, false)`、Crowd バックグラウンド無効時のみ表示中 `setAcceptCookie(false)`（破棄時に元の値へ復元、有効時は Crowd 認証を壊さないためグローバル無効化しない）。WebView へのセッション Cookie 同期は Crowd 同意シートのみ（`CookieStore.sessionCookieValue()` を HttpOnly で同期し、破棄時に `session=; Max-Age=0; ...` で削除）。許可リスト外のホストは外部ブラウザへ委譲し、`allowFileAccess` / `allowContentAccess` を無効化する。`GAME_BRIDGE_JS` は opaque origin のゲーム iframe からの許可タイプのみを転送し、`window.__flaxiaDispatchToGame` で iframe へ返す。
- テーマは Material 3（`ui/theme`）に従い、ダーク / ライト両対応を維持する。設定画面のシステム / ライト / ダーク切替は即時反映・`flaxia_app_prefs` 永続化。
- 文字列リソース・コンテンツ説明（`contentDescription`）を適切に設定し、アクセシビリティに配慮する。

## テスト

- JVM 単体テストは `app/src/test/java/io/github/mikan256/flaxiapulse/` に配置する。
  - `data/api/`: `ApiModelsTest` / `PostExpansionModelsTest` / `ExtrasModelsTest` / `GameModelsTest` / `SearchModelsTest` / `UserProfileModelsTest` / `UserTitlesModelsTest` / `RecommendationModelsTest` / `ScheduledPostModelsTest` / `ScheduledRescheduleModelsTest` / `VaultProvisionModelsTest` / `GameTitleModelsTest` / `MultiplayerModelsTest`
  - `data/auth/`: `PkceTest` / `AuthCallbackTest`
  - `data/multiplayer/`: `MultiplayerProtocolTest` / `MultiplayerSessionTest`
  - `data/vault/`: `VaultCryptoTest` / `VaultManagerDraftTest` / `VaultManagerRecommendationTest` / `VaultManagerProvisionTest`
  - `data/repository/`: `MediaUploaderTest`
  - `util/`: `MediaUrlsTest` / `MediaUrlsResolveTest` / `PostTextTest` / `TimeFormatTest` / `BoundedReadTest` / `LinkTextTest` / `NameColorsTest` / `UploadLimitsTest` / `RecommendationMathTest` / `ScheduledTimeTest` / `Bip39Test` / `SrpTest` / `MediaTypesTest` / `GameLoaderProxyTest`
- テストは JVM 単体テスト群（`./gradlew testDebugUnitTest`）として整備済み。モデルパース、シリアライズ、PKCE / コールバック、URL 生成、テキスト検証、上限付き読み込み、リンク抽出、色パレット、アップロード上限、`MediaUploader` の単一 PUT / チャンク / リトライ / 例外、Vault 暗号（PBKDF2 既知ベクタ、AES-GCM コンテキスト束縛、ワイヤー形式、アイテム ID、リカバリーフレーズ正規化 / 語数、誤パスワード・誤フレーズ、エンベロープ検証）、Vault 下書き（Web 互換 JSON、visibility 正規化、ロック / 無効、保存・一覧・削除・鍵変更、壊れた項目のスキップ、解除中のロックアウト）、Vault 有効化 / ローテーション（`VaultProvisionModelsTest` / `VaultManagerProvisionTest`: 24 語フレーズ、SRP 証明 / 単回使用、`POST/PUT /api/vault/keys`、Theia セッションインベントリ、`vk_version` 更新、401→`WRONG_PASSWORD` / 409→`KEY_CHANGED` + lock、プロファイルキャッシュクリア）、BIP-39（`Bip39Test`: 2048 語、12/15/18/21/24 語生成、既定 24 語、NFKD、チェックサム / 不正語彙拒否）、SRP-6a（`SrpTest`: 既知ベクタ / KDF 選択 / 証明形状 / エラー）、メディア種類（`MediaTypesTest`: 拡張子 / MIME / URL デコード / パストラバーサル）、推薦プロファイル（TTL / 再構築 / フォールバック / 破損・次元不一致）、おすすめランキング（量子化デコード、正規化コサイン、加重平均、MMR、著者上限、安定タイブレーク）、予約投稿（ISO 8601 検証、UTC 正規化、365 日境界、モデル / シリアライズ）、予約投稿編集（`ScheduledRescheduleModelsTest`: 作成 + 旧削除、添付再アップ、失敗と再同期）、ゲーム称号 / スコア / エラーコード（`GameTitleModelsTest`: `GameTitleRequest` / レスポンス、`ApiException.errorCode` の `code` 優先）、マルチプレイ（`MultiplayerModelsTest` / `MultiplayerProtocolTest` / `MultiplayerSessionTest`: REST DTO、`MULTIPLAYER_*` 変換、`peer_data` エンベロープ / 重複排除、上限、`MULTIPLAYER_P2P_STATE`、`signal` 無視、接続 / チケット / 世代ガード / 切断 / 破棄、エラーコード）、ゲームローダー / SDK プロキシ（`GameLoaderProxyTest`: `isGameLoaderProxyRequest` のリテラル `GET` のみ（null / 空 / 小文字 `get` 拒否）/ `https` のみ / host `flaxia.app` / ポート -1・443 のみ、`isGameLoaderProxyTarget` / `isGameLoaderProxyPath` の `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` 判定、パス検証の最大 5 回デコードと `..` / `%2e%2e` / `%252e%252e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `#` / `?` / 空セグメント / 残存 `%XX` 拒否、上流 URL（`https://sandbox.flaxia.app`、クエリ保持）、`isGameLoaderHtml` / `isGameShellHtml`、Content-Type、生成レスポンスヘッダ（厳格 / 緩和 CSP、`Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin`、`Cache-Control: no-cache`、Set-Cookie を含まない）、`GAME_LOADER_MAX_RESPONSE_BYTES`（16MB）と `isGameLoaderContentLengthAllowed`、`GAME_LOADER_CACHE_MAX_ENTRIES` / `GAME_LOADER_CACHE_MAX_TOTAL_BYTES` の正値と合計 ≥ 単体上限、TTL（HTML 5 分 / 静的アセット・SDK 30 分）、static/SDK のみの stale フォールバック）を検証する。
- スライス完了時は `./gradlew testDebugUnitTest`、必要に応じて `compileDebugKotlin` / `assembleDebug`。統合後は `testDebugUnitTest assembleDebug assembleRelease` と `lintDebug` を実行する。機能スライスは他スライスのテストファイルを触らない。
- エミュレータ / 実機スモークでは、設定タブ、テーマ永続化、プロフィール編集（ヘッダー / 色 / 称号）、Flaxia+ 上限 / チャンクアップロード、リンクプレビュー、通報、バグ報告、カスタムスタンプ、タイムライン 3 タブ（おすすめはログイン中 / Vault ロック解除 / ロック中 / 未ログイン各状態）、Vault 有効化（24 語フレーズ + パスワード）/ ローテーション（新フレーズ生成）/ ロック解除（パスワード / リカバリーフレーズ）と下書き保存 / 読み込み / 削除、予約投稿の作成 / 一覧 / 今すぐ公開 / 削除 / 編集（削除 + 再作成・添付再アップロード）、アーケード縦スワイプフィード（Fresh / コメント / Bookmark / 共有）、SWF / サンドボックスゲーム、サンドボックスゲームブリッジ（未ログイン時の `MULTIPLAYER_ERROR UNAUTHENTICATED` / ログイン後のルーム作成・参加・チケット・ネイティブ WS / チャット / スコア / 称号 / ID / サンドボックスはトップレベル origin `flaxia.app`・プロキシ 200 と byte-identical SDK・Service Worker 登録 / アクティブ化・キャッシュ再生と WVFS フォールバックの両方でプレイ可能・`adb logcat -d -b crash` 空 / 画面破棄時切断・全 Cookie 削除 + flush / サードパーティ Cookie 拒否）、Crowd 同意シート / バックグラウンド通知、通知タップ遷移を確認する。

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
  - スクリーンショット: [`docs/screenshots/`](docs/screenshots/)（`timeline-light.png` / `timeline-dark.png`（3 タブ）、`thread-light.png`、`profile-light.png`、`notifications-light.png`、`search-light.png`、`arcade-light.png`（縦スワイプフィード）、`game-light.png`、`game-swf-light.png`、`settings-light.png`、`stamp-picker.png`）
