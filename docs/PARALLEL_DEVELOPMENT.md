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
   `FlaxiaApi` 本体は HTTP 実行だけを担当し、`PostApi.kt` / `UserApi.kt` / `NotificationApi.kt` / `AuthApi.kt` / `GameApi.kt` / `SearchApi.kt` / `ExtrasApi.kt` / `RecommendationApi.kt` / `VaultApi.kt` / `MultiplayerApi.kt` が `FlaxiaApi` の拡張関数としてエンドポイントを定義する。機能追加で `FlaxiaApi.kt` を編集しない（エンジン部の `parseApiError` は `code` 優先で `errorCode` を設定し `error` を `message` に残す、`downloadToFile` は Cookie 付きストリーミング + 上限 / キャンセル対応の契約を持つ）。
4. **repository は機能別に分ける**  
   `AuthRepository.kt`（`AuthRepository(authManager, api)`。SRP 再認証の `createSrpProof` を含む）/ `PostRepository.kt`（予約投稿編集 `rescheduleScheduledPost` と添付ダウンロードを含む）/ `UserRepository.kt`（ゲーム称号 `createGameTitle` / `awardGameTitle` を含む）/ `NotificationRepository.kt` / `GameRepository.kt` / `SearchRepository.kt` / `ExtrasRepository.kt` / `RecommendationRepository.kt` / `VaultRepository.kt`（`enableVault` / `updateVaultKeys` は `authedCall` を通さない）/ `MultiplayerRepository.kt`（REST は `authedCall`、`getScores` は公開、`openMultiplayerSocket` は Cookie なし OkHttp WebSocket）/ `MediaUploader.kt` に分割する。認証必須呼び出しは `repository/AuthCall.kt` の `authedCall`（`sessionVersion` と stale 401 ガード付き）を通す。ただしプレサインドストレージへのアップロード（`uploadBinary` / `uploadPart` / `finalizeChunkedUpload`）と Vault の `POST/PUT /api/vault/keys` は `authedCall` を通さない（401 でアプリセッションを破棄しないため。Cookie は送信する）。
5. **ルートは feature-local な `*Routes.kt` に置く**  
   各画面パッケージに `TimelineRoutes.kt`、`ThreadRoutes.kt`、`ProfileRoutes.kt`、`NotificationsRoutes.kt`、`SettingsRoutes.kt`（`ROUTE = "settings"` / `PROFILE_EDIT_ROUTE = "account/edit"`）、`ScheduledRoutes.kt`（`ROUTE = "scheduled"`）、`ArcadeRoutes.kt`、`SearchRoutes.kt`、`SavedRoutes.kt` を置き、ルート名・引数定義・遷移ヘルパーを機能側で所有する。`ui/navigation/FlaxiaNavHost.kt` は統合担当が単独で編集する。専用のマルチプレイルートは持たない（サンドボックスゲームの JS ブリッジから GamePlayer 内の `MultiplayerSession` がネイティブ WebSocket で接続する）。
6. **文字列は feature-local な `strings_*.xml` に分ける**  
   共通文字列は `res/values/strings.xml`、共通コンポーネント用は `strings_components.xml`、機能固有は `strings_timeline.xml` / `strings_thread.xml` / `strings_profile.xml` / `strings_notifications.xml` / `strings_account.xml` / `strings_scheduled.xml` / `strings_arcade.xml` / `strings_search.xml` / `strings_saved.xml` / `strings_settings.xml` / `strings_vault.xml` / `strings_crowd.xml` / `strings_extras_settings.xml` に追加する。`strings_multiplayer.xml` は削除済み。
7. **共有ファイルは統合担当が単独編集する**  
   `FlaxiaPulseApp.kt` / `AppContainer`、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、ビルド設定（WorkManager 依存等）、`AndroidManifest.xml`（FGS サービス / 権限 / intent-filter）、`proguard-rules.pro`、テーマ、共通 strings などは機能スライスからは編集しない。

### 目標とするコード構成

以降、`app/src/main/java/io/github/mikan256/flaxiapulse/` を `.../` と略記します。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
  FlaxiaPulseApp.kt              # Application + AppContainer + Coil 3 SingletonImageLoader.Factory（統合担当。httpClient（ConnectionPool 8 / 5 分）を公開、recommendationRepository / vaultRepository / multiplayerRepository / vaultManager を保持。AuthRepository(authManager, api) / VaultManager(vaultRepository, recommendationRepository, authRepository) / MultiplayerRepository(api, authManager) を組み立て、ログアウト / ユーザー名変更で clearAccountScopedState()（Vault ロック、CrowdBackgroundController.stopForAccountChange、clearWebViewStorage、Dispatchers.IO の clearImageCaches()。WebView HTTP キャッシュは明示的にクリアしない）。画像はメモリ 20% / ディスク cacheDir/image_cache 100MB / 共有 OkHttp、container 未初期化時のフォールバック OkHttpClient は connect 15 秒 / read 30 秒 / write 30 秒）
  MainActivity.kt                # ディープリンク / 通知タップ / Crowd open_settings 受信 + テーマ購読 + Compose ホスト（統合担当）
  crowd/
    CrowdBackgroundController.kt # flaxia_crowd_prefs / 通知チャンネル / PendingIntent / setEnabled / stopForAccountChange（ログアウト・アカウント切替時に background_enabled=false・consent_confirmed=false・サービス停止・通知 2001 キャンセル）
    CrowdMinimalBootstrap.kt     # 背景 WebView 用の最小ブートストラップ HTML / ヘッダ / CSP / crowd_bg=minimal fail-closed 判定 / エントリ・フォールバックリテラルの escapeJsonForInlineScript エスケープ / 静的安全メッセージのみの console.error / リソース遮断判定 / @flaxia/node 0.11.7 ピン留め定数 / フォールバック
    CrowdBackgroundService.kt    # specialUse FGS / WakeLock / オフスクリーン WebView（CROWD_MINIMAL_TARGET_URL、最小ブートストラップ応答・背景リソース 204 遮断）/ onRenderProcessGone
  data/
    api/
      ApiException.kt
      Json.kt                    # FlaxiaJson 設定 + HashtagsSerializer
      PostModels.kt              # Post（status / scheduled_at / media_anchor / quoted_post_id 含む）/ Attachment / MediaAnchor / MediaComment / MediaCommentsResponse / GameVersion / GameVersionsResponse / ReactionSummary / Poll / CreatePostRequest / CommitPostRequest（quotedPostId 任意）/ アップロード・編集・予約投稿 DTO / ScheduledPostsResponse
      UserModels.kt              # User / Title / MyTitlesResponse / ProfileUpdateRequest / UserListPage(users, nextCursor, hasMore)（snake_case next_cursor / has_more）/ UserSuggestionsResponse / 更新・アバター DTO
      NotificationModels.kt      # Notification / NotificationActor / NotificationList
      AuthModels.kt              # ExchangeRequest / Response
      GameModels.kt              # ArcadeGame / ArcadeGamePage（camelCase）
      SearchModels.kt            # SearchResponse / TagPostsPage / TrendingTag / SuggestedTag / TrendingTagsResponse / TagSuggestionsResponse
      ExtrasModels.kt            # LinkPreview / Report / BugReport / Stamp / ReportCategories
      RecommendationModels.kt    # EncodedVector / VectorMeta / RecommendedPostsResponse / RecommendationProfile / ProfileSource / ProfileSourcesResponse
      VaultModels.kt             # VaultKdfParams / VaultDevice / VaultKeysResponse / VaultItem / VaultItemsResponse / SaveVaultItemRequest / VaultItemCiphertext / VaultEnableRequest / VaultEnableResponse / TheiaSessionKey / TheiaSessionsResponse / TheiaSessionKeyInventoryEntry / VaultUpdateKeysRequest / VaultKeyUpdateResponse
      MultiplayerModels.kt       # CreateRoomRequest / RoomCreateResponse / RoomJoinResponse / LeaveRoomResponse / SocketTicketResponse / SubmitScoreRequest / SubmitScoreResponse / ScoreEntry / ScoresResponse
      FlaxiaApi.kt               # HTTP エンジン（parseApiError は code 優先、downloadToFile は上限付きストリーミング + キャンセル）
      AuthApi.kt                 # FlaxiaApi 拡張: exchange / me / logout / startReauth（/api/auth/reauth/start）
      PostApi.kt                 # FlaxiaApi 拡張: getPosts / getPost / getThread / getPostVersions / getMediaComments / createPost(..., quotedPostId?) / createReply(..., media) / toggle* / prepare / uploadBinary / uploadPart / finalizeChunkedUpload / commit(..., quotedPostId?) / update / delete / bookmarks / freshs / reactions / vote
      UserApi.kt                 # FlaxiaApi 拡張: getUser / getFollowers / getFollowing / getUserSuggestions / follow / unfollow / updateProfile / uploadAvatar / getMyTitles / buildEquipTitleJson / equipTitle / updateProfileMultipart / createGameTitle（/api/titles/game）/ awardGameTitle（/api/titles/game/award）
      NotificationApi.kt         # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
      GameApi.kt                 # FlaxiaApi 拡張: getGames
      SearchApi.kt               # FlaxiaApi 拡張: searchV2 / getTagPosts / getTrendingTags / getTagSuggestions
      ExtrasApi.kt               # FlaxiaApi 拡張: getLinkPreview / reportPost / submitBugReport / getAllStamps / getMyStamps / createStamp / deleteStamp
      RecommendationApi.kt       # FlaxiaApi 拡張: getRecommendedPosts（client_rank / include_vectors）/ getRecommendationProfileSources
      VaultApi.kt                # FlaxiaApi 拡張: getVaultKeys / getVaultItems / putVaultItem / deleteVaultItem / deleteVaultItemsByKind / getTheiaSessionKeys（/api/theia/sessions?keys=1）/ enableVault（POST /api/vault/keys）/ updateVaultKeys（PUT /api/vault/keys）
      MultiplayerApi.kt          # FlaxiaApi 拡張: createRoom / joinRoom / leaveRoom / createMultiplayerSocketTicket / submitMultiplayerScore / getMultiplayerScores
    auth/
      Pkce.kt, AuthState.kt, CookieStore.kt, AuthManager.kt   # CookieStore は sessionCookieValue() と saveFromResponse の書き込みホスト限定（flaxia.app / *.flaxia.app、isAllowedCookieHost）を含む
    preferences/
      AppPreferences.kt          # ThemeMode（SYSTEM/LIGHT/DARK）の StateFlow + flaxia_app_prefs
    multiplayer/
      MultiplayerProtocol.kt     # ゲームブリッジ JSON パース / MULTIPLAYER_* ↔ WS フレーム変換 / peer_data エンベロープ・重複排除 / P2P_STATE relay-only / 上限
      MultiplayerSession.kt      # ルーム作成・参加・退室 / socket-ticket / ネイティブ WS 接続 / 世代ガード / 120 秒 request_state / 切断・破棄
    vault/
      VaultCrypto.kt             # 純 JVM/JCA: PBKDF2-HMAC-SHA256 / AES-GCM / AAD コンテキスト / newItemId / リカバリーフレーズ正規化 / 語数検証
      VaultManager.kt            # VaultState StateFlow / VK メモリ保持・fill(0) ゼロ化 / 下書き CRUD / 推薦プロファイル TTL・再構築・暗号化保存 / enableVault（24 語 BIP-39 + SRP）/ rotateVaultEnvelope（Theia セッションインベントリ + vk_version +1）
    repository/
      AuthCall.kt                # authedCall(authManager)（sessionVersion / stale-401 ガード）
      AuthRepository.kt          # (authManager, api) / SRP 再認証 createSrpProof
      PostRepository.kt          # 予約投稿・rescheduleScheduledPost（quotedPostId 引き継ぎ、新規作成 + 旧削除、添付ダウンロード → 再アップロード）/ downloadAttachment / createPost(text, quotedPostId) / createScheduledPost / commitPost(..., scheduledAt, quotedPostId) / createReply(..., media)（authedCall 内）/ getMediaComments（公開、authedCall なし）
      UserRepository.kt          # プロフィール / 称号 / ゲーム称号作成・付与 / getFollowers / getFollowing / getUserSuggestions（公開の任意認証、authedCall なし）
      NotificationRepository.kt
      GameRepository.kt
      SearchRepository.kt        # 検索 v2 / タグ投稿一覧 / trendingTags(recent_count) / suggestTags(query, limit)（# 除去）/ suggestUsers(query, limit)（@ 除去、いずれも空は空、公開で authedCall なし）
      ExtrasRepository.kt
      RecommendationRepository.kt  # おすすめ投稿（任意認証）/ プロファイルソース（authedCall）
      VaultRepository.kt         # /api/vault/*（items/keys GET と Theia は authedCall、POST/PUT /api/vault/keys は直接呼び出し、削除 404 無視）
      MultiplayerRepository.kt   # rooms/join/leave/socket-ticket/scores（authedCall）/ getScores 公開 / openMultiplayerSocket（Cookie なし OkHttp WS、ping 20 秒、read 0）
      MediaUploader.kt           # 上限付き読み込み / 単一 PUT / チャンク PUT・finalize / リトライ / 例外
  ui/
    theme/                       # Color.kt / Theme.kt / Type.kt
    navigation/FlaxiaNavHost.kt  # 統合担当: NavHost + 4 タブボトムバー（ホーム / アーケード / 通知 / 設定）
    components/                  # Common.kt / PostCard.kt（編集・削除・通報メニュー、6 アクション行（返信 / Fresh / Reload / Bookmark / 共有 / 引用、区切り線なし）、共有 / 引用ダイアログ、リアクション、投票、複数画像カルーセル、ゲームサムネイル、VideoEmbed / AudioEmbed）/ PostExtras.kt（リンクプレビュー・通報・スタンプピッカー）/ MediaViewer.kt（全画面 pager / ピンチ・パン・ダブルタップズーム）/ VideoEmbed.kt（VideoEmbed + AudioEmbed）
    timeline/                    # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt / TimelineDraftsPanel.kt（3 タブ・PullToRefreshBox・フィード先頭コンポーザー導線バー + スクロール FAB・@ / # 候補 250ms デバウンス付きコンポーザーモーダル・Flaxia+ 上限・チャンク・Vault 下書き・予約投稿）
    scheduled/                   # ScheduledScreen.kt（EditScheduledDialog 含む）/ ScheduledViewModel.kt（postRepository, authRepository, cacheDir）/ ScheduledRoutes.kt（予約投稿一覧・今すぐ公開・削除・編集（削除 + 再作成）、PullToRefreshBox）
    thread/                      # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt（動画コメントパネル + アンカー付き返信コンポーザー、リポジトリ経由のみ・FlaxiaApi 直接呼び出し / 手動ログアウトなし、フィード / 動画コメント個別 PullToRefreshBox）
    profile/                     # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt / FollowListSheet.kt（ProfileFollowListSheet、176dp カバー + 統計カード + PullToRefreshBox + フォロー一覧シート、onOpenProfile 遷移）
    notifications/               # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt（PullToRefreshBox、formatCount、バックグラウンド通知トグルは設定へ移動）
    account/                     # ProfileEditScreen.kt / ProfileEditViewModel.kt（旧 Account 類は削除済み）
    settings/                    # SettingsScreen.kt / SettingsViewModel.kt / SettingsRoutes.kt / SettingsComponents.kt（グループ化刷新） / BugReportDialog.kt / StampSettingsSection.kt / VaultSettingsSection.kt
    crowd/                       # CrowdSettingsSection.kt（Crowd トグル + 同意シート）
    arcade/                      # ArcadeScreen.kt（VerticalPager 縦スワイプフィード、1 ページ目のみの PullToRefreshBox、formatCount）/ ArcadeViewModel.kt（recommended / shuffle、Fresh / Bookmark）/ ArcadeRoutes.kt / GamePlayerScreen.kt（4 引数、FlaxiaAndroidGame JS ブリッジ + GAME_BRIDGE_JS + ネイティブ WS マルチプレイ + 称号 / スコア / ID / フルスクリーン / Fresh / コンポーズ + ゲームバージョン選択（`?v=`）+ ゲームローダー・SDK プロキシ + Service Worker キャッシュ）/ GamePlayerViewModel.kt（SWF / フォーカス）
    search/                      # SearchScreen.kt / SearchViewModel.kt / SearchRoutes.kt（3 タブ、投稿タブのトレンド / 280ms デバウンスの @ / # サジェスト / #tag モード / @name ユーザータブ切替 / RecentSearchesStore 履歴 / PullToRefreshBox）
    saved/                       # SavedScreen.kt / SavedViewModel.kt / SavedRoutes.kt（PullToRefreshBox）
  util/                          # MediaUrls.kt / TimeFormat.kt / PostText.kt / BoundedRead.kt / LinkText.kt / NameColors.kt / UploadLimits.kt / RecommendationMath.kt / ScheduledTime.kt / Bip39.kt / Srp.kt / MediaTypes.kt / GameLoaderProxy.kt / MediaAnchorFormat.kt / WebViewStorageCleanup.kt / CountFormat.kt / ComposerText.kt / RecentSearches.kt / PostShare.kt
  work/                          # NotificationPollScheduler.kt / NotificationPollWorker.kt
app/src/main/res/values/
  strings.xml（共通）, strings_components.xml, strings_timeline.xml, strings_thread.xml,
  strings_profile.xml, strings_notifications.xml, strings_account.xml,
  strings_scheduled.xml, strings_arcade.xml, strings_search.xml, strings_saved.xml,
  strings_settings.xml, strings_vault.xml, strings_crowd.xml, strings_extras_settings.xml
app/src/main/res/drawable/
  ic_*.xml（ic_arcade.xml / ic_attach.xml / ic_stat_notification.xml / ic_reply.xml / ic_bookmark*.xml / ic_favorite*.xml / ic_repeat.xml / ic_share.xml / ic_quote.xml / ic_play.xml / ic_pause.xml / ic_document.xml 等）
app/src/test/java/io/github/mikan256/flaxiapulse/
  crowd/           # CrowdMinimalBootstrapTest
  data/api/        # ApiModelsTest / PostExpansionModelsTest / ExtrasModelsTest / GameModelsTest / SearchModelsTest / UserProfileModelsTest / UserTitlesModelsTest / UserSocialModelsTest / RecommendationModelsTest / ScheduledPostModelsTest / ScheduledRescheduleModelsTest / VaultProvisionModelsTest / GameTitleModelsTest / MultiplayerModelsTest / UpstreamAlignmentModelsTest
  data/auth/       # PkceTest / AuthCallbackTest / CookieStoreDomainTest
  data/multiplayer/ # MultiplayerProtocolTest / MultiplayerSessionTest
  data/vault/      # VaultCryptoTest / VaultManagerDraftTest / VaultManagerRecommendationTest / VaultManagerProvisionTest
  data/repository/ # MediaUploaderTest
  util/            # MediaUrlsTest / MediaUrlsResolveTest / PostTextTest / TimeFormatTest / BoundedReadTest / LinkTextTest / NameColorsTest / UploadLimitsTest / RecommendationMathTest / ScheduledTimeTest / Bip39Test / SrpTest / MediaTypesTest / GameLoaderProxyTest / MediaAnchorFormatTest / CountFormatTest / ComposerTextTest / RecentSearchesTest
```

リポジトリ直下には `.github/workflows/android.yml`（CI: `main` への push / pull_request / `workflow_dispatch`、JDK 21、Android SDK `platforms;android-37.1` / `build-tools;37.0.0`、`testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace`、テスト / Lint / APK 成果物アップロード）、`.github/workflows/release.yml`（Release: `v*` タグ push / `workflow_dispatch` 入力 `tag`、`permissions: contents: write`、同 SDK 構成で `testDebugUnitTest lintDebug assembleRelease -PappVersionName -PappVersionCode`、署名 Secrets は任意で未設定時 unsigned フォールバック、`FlaxiaPulse-<tag>.apk` を artifact アップロード + GitHub Release 作成 / 既存 Release へ `--clobber` 上書き、`concurrency: release-${{ github.ref }}`・cancel-in-progress false、キーストアは `$RUNNER_TEMP` に一時展開し `if: always()` で削除）と `.github/dependabot.yml`（週次 gradle / github-actions、最大 5 PR、グループ化、自動マージなし）を配置する。`app/build.gradle.kts` の任意リリース署名は `RELEASE_KEYSTORE_PATH`（絶対パスまたはプロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`（環境変数または Gradle プロジェクトプロパティ、キーストア存在必須、未設定時は unsigned フォールバック）、バージョンは Gradle プロパティ `appVersionName`（既定 `0.1.0`）/ `appVersionCode`（既定 `1`）で上書きでき、秘密情報はコミットしない。

## ワークストリームと所有権マップ

| ワークストリーム | 主な所有パス（編集可） | 備考 / 重複 |
|---|---|---|
| Core 基盤 | `.../data/api/FlaxiaApi.kt`（エンジン部のみ）, `Json.kt`, `ApiException.kt`, `.../data/auth/**`, `.../repository/AuthCall.kt`, `app/build.gradle.kts`（任意リリース署名・バージョン上書き含む）, `gradle/libs.versions.toml`, `AndroidManifest.xml`, `app/proguard-rules.pro` | `FlaxiaPulseApp.kt` / `MainActivity.kt` / `FlaxiaNavHost.kt` は Integration と共有。初期構築は Core、以後の変更は Integration 担当のみ。`FlaxiaApi.kt` にエンドポイントを追記しない（拡張ファイル側へ）。WorkManager 依存追加は Integration 経由。`app/build.gradle.kts` の `RELEASE_KEYSTORE_PATH`（絶対パス / プロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` 署名設定と `appVersionName` / `appVersionCode` 上書きは Core / Integration が管理し、秘密情報はコミットしない。 |
| Post data | `.../data/api/PostModels.kt`, `PostApi.kt`, `.../repository/PostRepository.kt`, `.../util/MediaTypes.kt`, `app/src/test/.../data/api/PostExpansionModelsTest.kt`, `UpstreamAlignmentModelsTest.kt`, `ScheduledPostModelsTest.kt`, `ScheduledRescheduleModelsTest.kt`, `util/MediaTypesTest.kt` | 添付アップロード（prepare / PUT / commit）、返信添付（`gifKey`）、編集 / 削除、リアクション、アンケート投票、ブックマーク / Fresh 一覧、予約投稿（`status` / `scheduled_at`、`ScheduledPostsResponse`、`createScheduledPost(..., quotedPostId?)` / `commitPost(..., scheduledAt, quotedPostId?)` / `getScheduledPosts` / `publishNow`、`rescheduleScheduledPost`（新規予約投稿作成 + 旧投稿削除、`quotedPostId` を引き継ぐ、添付ダウンロードは `FlaxiaApi.downloadToFile` → `MediaUploader` 再アップロード、一時ファイル掃除、`downloadAttachment`））、引用投稿（`CreatePostRequest` / `CommitPostRequest` の `quotedPostId?`（camelCase、null は省略）、`PostApi.createPost` / `commit`、`PostRepository.createPost(text, quotedPostId)`）、`Post.media_anchor` / `MediaAnchor` / `MediaComment` / `MediaCommentsResponse` / `GameVersion` / `GameVersionsResponse` モデル、`PostApi.getPostVersions` / `getMediaComments`、`PostRepository.createReply(..., media)`（`authedCall` 内）と `getMediaComments`（公開、`authedCall` なし）を含む。`MediaTypes.kt`（`extensionOf` / `contentTypeForKey` / `filenameForKey`）を所有。`FlaxiaApi.kt` / `AuthCall.kt` の契約に依存。UI スライスからは直接編集されない。 |
| Plus / メディアアップロード | `.../util/UploadLimits.kt`, `.../repository/MediaUploader.kt`, `app/src/test/.../util/UploadLimitsTest.kt`, `app/src/test/.../data/repository/MediaUploaderTest.kt` | Flaxia+ 判定（Free 4 / 25MB / 50MB、Plus 32 / 128MB / 256MB）、チャンク（16MB / 最大 8）、リトライ、`UploadTooLargeException` / `UploadReadException` を所有。Timeline / Thread の ViewModel は `UploadLimits.forUser` と `MediaUploader` を呼ぶ側として契約に依存（呼び出し変更は Timeline / Thread オーナーと調整）。プレサインド PUT を `authedCall` でラップしない。 |
| User data / 称号 | `.../data/api/UserModels.kt`, `UserApi.kt`, `.../repository/UserRepository.kt`, `app/src/test/.../data/api/UserProfileModelsTest.kt`, `UserTitlesModelsTest.kt`, `GameTitleModelsTest.kt`, `UserSocialModelsTest.kt` | プロフィール更新（multipart `PATCH /api/users/me`）、アバター（`POST /api/users/me/avatar`）、称号一覧（`GET /api/titles/me`）、称号装備（`PUT /api/titles/me/equipped`、`buildEquipTitleJson`）、ゲーム称号作成（`POST /api/titles/game`、`GameTitleRequest` / `createGameTitle`）、ゲーム称号付与（`POST /api/titles/game/award`、`awardGameTitle`、`authedCall`）、フォロワー / フォロー中一覧（`UserListPage(users, nextCursor, hasMore)`、snake_case `next_cursor` / `has_more`、`getFollowers` / `getFollowing`（`limit` 1..50、cursor））、ユーザーサジェスト（`UserSuggestionsResponse`、`getUserSuggestions`（`limit` 1..20、`@` 除去））を含む。`getFollowers` / `getFollowing` / `getUserSuggestions` は公開の任意認証のため `authedCall` を通さない（401 でセッションを破棄しない）。`CreatePostRequest` / `CommitPostRequest` の `quotedPostId` モデルと `UserSocialModelsTest` は Post data / User data の調整点（`UserSocialModelsTest` は User data 所有）。Post data / Profile UI / ProfileEdit UI / GamePlayer / Search / Timeline が利用。 |
| Notification / Push | `.../data/api/NotificationModels.kt`, `NotificationApi.kt`, `.../repository/NotificationRepository.kt`, `.../ui/notifications/**`, `res/values/strings_notifications.xml`, `.../work/**`（`NotificationPollScheduler.kt`, `NotificationPollWorker.kt`）, `res/drawable/ic_stat_notification.xml` | 通知の data + UI + WorkManager による 15 分間隔のローカル通知ポーリングを 1 スライスとして所有。通知一覧は `PullToRefreshBox`（読み込み / エラー / 一覧、エラーはスクロール可能）、トップバーの手動更新ボタンなし、未読タイトル / 追加アクター件数は `formatCount` 表記（Shared UI の `util/CountFormat.kt` を利用）。バックグラウンド通知トグルは `ui/settings/SettingsScreen.kt` 側へ移動済み（Settings スライス所有、通知の定数 / Scheduler はこのスライス所有）。WorkManager 依存の追加は Integration。 |
| Settings / Auth UI | `.../data/preferences/AppPreferences.kt`, `.../data/api/AuthModels.kt`, `AuthApi.kt`, `.../repository/AuthRepository.kt`, `.../ui/settings/**`（`SettingsScreen`, `SettingsViewModel`, `SettingsRoutes`, `SettingsComponents.kt`, `BugReportDialog`, `StampSettingsSection`, `VaultSettingsSection`）, `res/values/strings_settings.xml`, `res/values/strings_extras_settings.xml`, `res/values/strings_vault.xml` | 設定タブ（`SettingsComponents.kt` の統一 20dp カード / 枠線、アクセントバー付き見出し + 説明、`SettingsRow` / `ActionRow` / `ToggleRow`、アイコンバッジ、ステータスピル、ローディング / ヒント。セクション順: アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報。ログイン済みは緑グラデーションのプロフィールヘッダー、未ログインはログイン / 新規登録カード、表示はインライン 3 択テーマ、通知は権限状態 / フロー、Vault は状態ピル 未有効 / ロック中 / 解除済み + ロック中ヘッダー、スタンプは件数ヘッダー / `:name:` / 区切り線、Crowd は説明カード + 状態、アプリ情報はコンパクト表示。既存の機能 / ダイアログ / 外部リンクは維持）を所有。旧設定 UI のタブ内見出しや旧アカウント UI の説明は持たない。`AuthRepository(authManager, api)` と `createSrpProof`（`AuthApi.startReauth` + `util/Srp.kt`）も所有。`data/auth/**` と `AuthCall.kt` は Core 基盤所有。`VaultSettingsSection` は `VaultManager` の契約に依存（鍵導出 / 有効化 / ローテーションは Vault スライス所有、値はログ・永続化しない）。設定画面アカウントセクションの「Flaxia+ / 課金プラン」行は公式 Web `https://flaxia.app/settings?category=billing` への外部ブラウザリンクのみ（アプリ内課金・プラン API・WebView なし）。`ProfileEdit` は別スライス。`strings_account.xml` は ProfileEdit スライス所有だが設定画面も既存の共通アカウント文言を参照するため変更時は調整。`BugReportDialog` / `StampSettingsSection` は ExtrasRepository・`PostExtras` の契約に依存。 |
| ProfileEdit UI | `.../ui/account/**`（`ProfileEditScreen.kt`, `ProfileEditViewModel.kt` のみ。旧アカウント UIのファイル群は削除済み）, `res/values/strings_account.xml`, `.../util/NameColors.kt`, `app/src/test/.../util/NameColorsTest.kt` | プロフィール編集（ヘッダー / アバター / 表示名 / 自己紹介 / Flaxia+ 表示名色 12 色 / 所有称号）を所有。User data / UserRepository に依存。`SettingsRoutes.PROFILE_EDIT_ROUTE = "account/edit"` は Settings スライスが定義し、Integration が `ui/account` の `ProfileEditScreen` を接続する。 |
| Extras（リンクプレビュー / 通報 / バグ / スタンプ） | `.../data/api/ExtrasModels.kt`, `ExtrasApi.kt`, `.../repository/ExtrasRepository.kt`, `.../ui/components/PostExtras.kt`, `.../util/LinkText.kt`, `app/src/test/.../data/api/ExtrasModelsTest.kt`, `.../util/LinkTextTest.kt`, `.../util/MediaUrlsResolveTest.kt` | リンクプレビュー（`LinkPreviewCache` / `LinkText`）、通報（`ReportCategories` / `ReportPostDialog`）、スタンプピッカー（`StampCache` / `StampPickerContent`）、バグ報告の data 契約を所有。`PostCard.kt` への呼び出し追加と `strings_components.xml` の文言追加は Shared UI オーナーへ依頼。`StampSettingsSection` / `BugReportDialog` は Settings スライスが所有し ExtrasRepository を利用。 |
| Crowd | `.../crowd/**`（`CrowdBackgroundController.kt`, `CrowdMinimalBootstrap.kt`, `CrowdBackgroundService.kt`）, `.../ui/crowd/**`（`CrowdSettingsSection.kt`）, `res/values/strings_crowd.xml`, `app/src/test/.../crowd/CrowdMinimalBootstrapTest.kt` | Crowd のオプトイン設定、同意シート WebView（公式 `https://flaxia.app/settings?category=crowd`、同意プローブは非表示の事前マウントスイッチを避け `querySelectorAll('.settings-switch')` の checkbox から Crowd ラベル付き / 可視のものを選択）、`flaxia_crowd_prefs`、`open_settings` extra 定数、specialUse FGS、常駐通知、WakeLock、オフスクリーン WebView（`https://flaxia.app/?crowd_bg=minimal` を読み込み、`shouldInterceptRequest` が `request.isForMainFrame` かつ fail-closed 判定で最小ブートストラップ HTML を返す（非 main-frame には返さない）。ピン留めした `/crowd/v0.11.7-0/index.js` で `@flaxia/node` 0.11.7 を初期化し、エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープ、失敗時は静的安全メッセージのみの `console.error` で `https://flaxia.app/` へフォールバック。背景の画像 / フォント / メディアを 204 で遮断）を所有。`AndroidManifest.xml` のサービス / 権限 / プロパティと `MainActivity` の `open_settings` 処理、`SettingsScreen` へのセクション埋め込み、Settings スライスとの調整は Integration / Settings 経由。Cookie 同期は `CookieStore.sessionCookieValue()` を利用し値はログに出さない。ピン留めしたバージョン / 設定 / capabilities / Theia adapter pins は上流 Crowd 更新時に Crowd スライスで手動同期し、`CrowdMinimalBootstrapTest` で固定する。 |
| Vault | `.../data/api/VaultModels.kt`, `VaultApi.kt`, `.../data/vault/**`（`VaultCrypto.kt`, `VaultManager.kt`）, `.../repository/VaultRepository.kt`, `.../util/Bip39.kt`, `.../util/Srp.kt`, `app/src/test/.../data/vault/**`（`VaultCryptoTest`, `VaultManagerDraftTest`, `VaultManagerRecommendationTest`, `VaultManagerProvisionTest`）, `.../data/api/VaultProvisionModelsTest.kt`, `.../util/Bip39Test.kt`, `SrpTest.kt` | Web 互換 Vault 暗号（PBKDF2-HMAC-SHA256 UTF-8 パスワード、AES-GCM-128、AAD コンテキスト `flaxia.vault.vk.v1` / `flaxia.vault.vk.recovery.v1` / `flaxia.vault.itemkey.v1:<itemId>` / `flaxia.vault.payload.v1:<itemId>`、`base64(iv).base64(ciphertext)`）、Vault 状態 StateFlow、VK メモリ保持・`fill(0)` ゼロ化、下書き（`post_draft`、Web 互換 JSON、visibility 正規化、最大 20 件）、推薦プロファイル（`reco-profile-v1`、TTL 15 分）、Vault 有効化（24 語 BIP-39 フレーズ + SRP-6a 再認証 + `POST /api/vault/keys`、`Unlocked(1)`）、エンベロープローテーション（同じ VK を新フレーズ + 新 salt で再ラップ、`GET /api/theia/sessions?keys=1` のインベントリを `PUT /api/vault/keys` に送信、`vk_version` +1、`Unlocked(newVersion)`、キャッシュクリア）、BIP-39 ワードリスト（2048 語、12/15/18/21/24 語生成・NFKD・チェックサム検証）、SRP-6a（2048-bit 群 / SHA-256 / KDF `sha256-v1`・`pbkdf2-600k-v2` 既定）を所有。既存リカバリーフレーズのロック解除は語数チェック + AEAD 失敗判定を維持。鍵は永続化せずログにも出さない。`POST/PUT /api/vault/keys` は誤パスワード 401 でセッションを破棄しないため `authedCall` を通さない（`getTheiaSessionKeys` は `authedCall`）。`VaultSettingsSection` は Settings スライスが所有し `VaultManager` を利用。`AppContainer` の `VaultManager(vaultRepository, recommendationRepository, authRepository)` 組み立てと認証購読によるロックは Integration。VK ローテーション（デバイス失効経由）/ デバイス鍵 / QR ペアリングは対象外（公式 Web）。 |
| Recommendation | `.../data/api/RecommendationModels.kt`, `RecommendationApi.kt`, `.../repository/RecommendationRepository.kt`, `.../util/RecommendationMath.kt`, `app/src/test/.../data/api/RecommendationModelsTest.kt`, `.../util/RecommendationMathTest.kt` | おすすめ投稿（`GET /api/posts/recommended`、ログイン中 + Vault 解除 + プロファイルありで `limit=40&client_rank=1&include_vectors=1`）、プロファイルソース（`GET /api/recommendations/profile-sources`、`authedCall`）、int8 量子化ベクトルデコード、正規化コサイン、加重平均 → L2 正規化プロファイル、ランキング（base score クランプ [0,1]、personalWeight 0.45、MMR λ 0.75、著者上限 2、安定タイブレーク）を所有。プロファイルベクトルは端末外へ出さない。Timeline UI はこの契約を利用する。 |
| Scheduled Posts | `.../util/ScheduledTime.kt`, `PostModels.kt` / `PostApi.kt` / `PostRepository.kt` の予約投稿部分, `.../ui/scheduled/**`, `res/values/strings_scheduled.xml`, `app/src/test/.../util/ScheduledTimeTest.kt`, `.../data/api/ScheduledPostModelsTest.kt`, `ScheduledRescheduleModelsTest.kt` | 厳格 ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先の検証と UTC `.SSSZ` 正規化、テキストのみ `POST /api/posts/commit {text, scheduledAt}`、添付付き commit `scheduledAt`、`GET /api/posts/scheduled`、`POST /api/posts/:id/publish-now`、削除、`ScheduledScreen`（`EditScheduledDialog`）/ `ScheduledViewModel(postRepository, authRepository, cacheDir)` / `ScheduledRoutes`（`ROUTE = "scheduled"`）を所有。編集はサーバー API がないため `rescheduleScheduledPost` による削除 + 再作成で実現し、`reschedulePost` / `pendingEditIds` / `rescheduleError` / `rescheduledPostId` / `clearRescheduleError` / `consumeRescheduledPostId` を提供し、旧投稿の `quotedPostId` を引き継ぐ。`ScheduledScreen` は `PullToRefreshBox`（読み込み済みまたは投稿あり、空 / エラーはスクロール可能）に対応し、トップバーの更新アイコンを撤去。数値件数の表示は持たない。Timeline コンポーザーの予約投稿チップ / ピッカーは Timeline UI オーナーが UI を担い `ScheduledTime` 契約を利用。 |
| Arcade / Player | `.../data/api/GameModels.kt`, `GameApi.kt`, `.../repository/GameRepository.kt`, `.../ui/arcade/**`（`ArcadeScreen.kt`, `ArcadeViewModel.kt`, `ArcadeRoutes.kt`, `GamePlayerScreen.kt`, `GamePlayerViewModel.kt`）, `res/values/strings_arcade.xml`, `res/drawable/ic_arcade.xml`, `.../util/GameLoaderProxy.kt`, `app/src/test/.../data/api/GameModelsTest.kt`, `.../util/GameLoaderProxyTest.kt` | 本家風の全画面縦スワイプフィード（`VerticalPager` 1 ページ 1 ゲーム、全画面サムネイル + スクリム、中央プレイボタン / ページタップ、右側フローティングレール Fresh / コメント / Bookmark / 共有、左下タイトル / 作成者 / 相対時刻 / タイプチップ、スワイプヒント、末尾手前先読み、読み込み中 / 終端、Snackbar、空 / エラー / 読み込み。トップバーの更新アイコンと手動 `LinearProgressIndicator` は撤去し、1 ページ目のみの `PullToRefreshBox`（`VerticalPager` の 1 ページ目で best-effort、空 / エラーはスクロール可能）へ統一。件数 / 説明は Shared UI の `formatCount` 表記。`GamePlayerScreen` 独自の再読み込み UI は不変）を所有。`ArcadeViewModel(gameRepository, postRepository, authRepository)` はログイン中 `recommended=true` / 未ログイン `shuffle=true&token/offset`、Fresh / Bookmark トグル（ログイン導線、pending / 世代ガード）、`postId.ifBlank{id}` 重複排除。`GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` は SWF / サンドボックス判定、SWF 用 Cookie なしクライアント + CSP 除去 + Ruffle WebGL、サンドボックス フォーカス JS、`GAME_BRIDGE_JS` / `FlaxiaAndroidGame` JS ブリッジ（`event.origin === 'null'` + iframe source 一致、`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）、`window.__flaxiaDispatchToGame`、称号作成 / 獲得、スコア送信、`PLAYER_IDENTITY`、`FULLSCREEN_GRANTED` / `FULLSCREEN_DENIED`、`FRESH_GRANTED` / `FRESH_DENIED`（`PostRepository.toggleFresh`）、フルスクリーン / Fresh / コンポーズハンドラ（`REQUEST_COMPOSE` は 200 文字切り詰めプリフィルの投稿ダイアログ → `PostRepository.createPost`、失敗時維持、キャンセル非投稿、ゲームへ応答なし・GamePlayer 内に留まる、`arcade_compose_*` / `arcade_fresh_*`）、ネイティブ `MultiplayerSession` 接続、ゲームバージョン選択（`PostApi.getPostVersions` → ダイアログ → `?post=<id>` または `&v=<versionId>`、キー再作成 / 再読み込み、SWF 非表示、エラー無視）、ゲームローダー / SDK プロキシ（`shouldInterceptRequest` / `ServiceWorkerClient` の `https://flaxia.app` 既定ポートへのリテラル GET のみ・最大 5 回デコード検証で `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` を `sandbox.flaxia.app` から Cookie なし取得（リダイレクト無効、16MB 上限、失敗は合成 502、ヘッダは自前生成のみ）、本文無改変 / byte-identical SDK、`?v=` クエリ保持、`util/GameLoaderProxy.kt` の純粋ヘルパー、イン・メモリキャッシュ最大 64 件 AND 合計 64MB・HTML 5 分 / 静的・SDK 30 分 TTL・static/SDK のみ stale フォールバック、厳格 / 緩和 CSP、参照カウントによる `ServiceWorkerClient` 登録 / 解除 `/game-loader/sw.js` とローカルキャッシュ再生 / WVFS フォールバック、SWF main-frame 取得失敗時の合成 502）、WebView 最適化、フルスクリーン、エラーオーバーレイ、読み込み前 / 破棄時の `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否・Crowd バックグラウンド無効時のみ `acceptCookie(false)`、破棄、を所有。`ArcadeRoutes.GAME_ROUTE` / `game(postId)` を提供。PostCard のゲームボタン / サムネイルは Shared UI と調整。 |
| Native Multiplayer（サンドボックスゲーム / WS） | `.../data/api/MultiplayerModels.kt`, `MultiplayerApi.kt`, `.../data/multiplayer/**`（`MultiplayerProtocol.kt`, `MultiplayerSession.kt`）, `.../repository/MultiplayerRepository.kt`, `.../ui/arcade/GamePlayerScreen.kt` の `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` / 関連ハンドリング, `res/values/strings_arcade.xml` の関連文言, `app/src/test/.../data/api/MultiplayerModelsTest.kt`, `.../data/multiplayer/**`（`MultiplayerProtocolTest`, `MultiplayerSessionTest`） | 専用画面 / ルート / TopAppBar アクションは持たない（旧 `ui/multiplayer/**` と `strings_multiplayer.xml` は削除済み）。REST（rooms create/join/leave、socket-ticket、scores）とネイティブ WebSocket（`wss://flaxia.app` + wsUrl + `?ticket=...`、Cookie なし、ping 20 秒、read 0）を所有。リレー専用（`MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回、`signal` 無視、`peer_data` の `{v:1,id,data}` 重複排除エンベロープ、サイズ上限）、120 秒 `request_state` ハートビート、世代ガード、切断 / 破棄時のソケットクローズ + best-effort leave、エラーコード / 日本語メッセージを実装。WebView へのセッション Cookie 同期は行わない（読み込み前 / 破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` 失効 + `CookieManager.removeAllCookies` + flush で全 Cookie 削除、サードパーティ Cookie 拒否、Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)`）。`POST_SCORE` / `REQUEST_IDENTITY` / `CREATE_TITLE` / `AWARD_TITLE` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` のゲームブリッジ処理は GamePlayer と UserRepository / PostRepository / MultiplayerRepository の契約に依存（Fresh はログイン中のみ `toggleFresh`、コンポーズは 200 文字切り詰めプリフィルの投稿ダイアログで `createPost`、失敗時維持 / キャンセル非投稿 / ゲームへ応答なし、フルスクリーンは `FULLSCREEN_GRANTED`、`arcade_compose_*` / `arcade_fresh_*`）。 |
| Timeline UI | `.../ui/timeline/**`（`TimelineScreen.kt`, `TimelineViewModel.kt`, `TimelineRoutes.kt`, `TimelineDraftsPanel.kt`）, `res/values/strings_timeline.xml` | 3 タブ（おすすめ / フォロー中 / 全体、`TimelineTab` 3 値、既定おすすめ）、おすすめクライアントランキング（Vault 推薦プロファイル、サーバー順フォールバック、バッチキュー / 重複排除 / 世代ガード、認証 / Vault 状態変化時の再取得）、新規投稿シート（Flaxia+ 上限・添付・チャンク・予約投稿チップ / 2 段階 Date/Time ピッカー）、Vault 下書き保存 / 一覧パネル / 読み込み / 削除、TopAppBar の予約投稿導線（ログイン中）、編集 / 削除 / 通報 / リンクプレビューを所有。`TimelineViewModel(postRepository, authRepository, vaultManager, contentResolver = null, recommendationRepository)`。Plus / Vault / Recommendation / Scheduled / Shared UI（`CountFormat` / `PostShare` / `ComposerText`）契約に依存。全タブ + 空 / エラーで `PullToRefreshBox`（トップバー更新ボタン撤去）、フィード先頭のスクロールするコンポーザー導線バー + ヘッダー非表示時の + FAB（タブごとの `LazyListState`、未ログインはログイン導線）、`TextFieldValue` カーソル対応のコンポーザーモーダル（作者表示、`@` / `#` 候補 250ms デバウンス（`container.userRepository.getUserSuggestions` / `container.searchRepository.suggestTags`、上限 8、`ComposerText` の `activeCompletionToken` / `applyCompletion`）、整理された添付 / 下書き / 予約投稿セクション、フッター）、drafts 同期を追加。`util/ComposerText.kt` と `app/src/test/.../util/ComposerTextTest.kt` は Timeline UI スライス所有。 |
| Thread UI | `.../ui/thread/**`（`ThreadScreen.kt`, `ThreadViewModel.kt`, `ThreadRoutes.kt`）, `.../util/MediaAnchorFormat.kt`, `app/src/test/.../util/MediaAnchorFormatTest.kt`, `res/values/strings_thread.xml` | 返信入力（添付 1 件、`gifKey`、プラン上限・チャンクアップロード）と編集 / 削除 / 通報 / プレビューは Thread 内に実装。動画添付があるルートの「動画コメント」パネル（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 更新、読み込み / エラー / 空、時間 / 位置 / 色 / ユーザー名 / 相対時刻 / 自分）、アンカー付き返信コンポーザー（本文 1–100 文字 + 再生位置 `ss` / `m:ss` / `h:mm:ss`（0〜3 時間）+ 位置 3 種 + 色 9 色 + デフォルト、`PostRepository.createReply(..., media)`、ログイン / エラー処理）、`PostRepository.getMediaComments` のみを利用し `FlaxiaApi` 直接呼び出し / 手動ログアウトをしないこと、`MediaAnchorFormat`（`formatMediaTime` / `parseMediaTime` / `isVideoAttachmentKey` / 定数）を所有。PostCard の `media_anchor` バッジは Shared UI と調整。Plus / Extras / Post data 契約に依存。`PostCard` の `VideoEmbed` / `AudioEmbed` は Shared UI 所有（`ui/components/VideoEmbed.kt`）で、`VideoEmbed` の再生位置 ±2000ms コメントオーバーレイは `PostRepository.getMediaComments` をベストエフォートで利用する（再生中 250ms ポーリング、最新 500 件、ExoPlayer 不使用、初期再生なし、流れるダンマクではない）。フィードと動画コメントパネルは個別の `PullToRefreshBox`（`ThreadUiState.isRefreshing` / `VideoCommentsUiState.isRefreshing`、`refresh()` / `refreshVideoComments()`）に対応し、手動更新ボタン / 更新 TextButton は撤去、返信ヘッダー件数は `formatCount` 表記。|
| Profile UI | `.../ui/profile/**`（`ProfileScreen.kt`, `ProfileViewModel.kt`, `ProfileRoutes.kt`, `FollowListSheet.kt`）, `res/values/strings_profile.xml` | Post data / User data / Shared UI に依存。176dp カバー + 上半分に重なる 102dp リング内の 96dp アバター、表示名 / バッジ / 称号 / 表示名色、横 3 列の統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、タップでフォロー一覧シート、アクセシビリティ）、`PullToRefreshBox`（トップバーの更新ボタン撤去）、編集 / 削除・リアクション・投票・ゲーム遷移・通報・プレビューを扱う。`ProfileFollowListSheet`（`ModalBottomSheet`、フォロー中 / フォロワーのタブ、読み込み / エラー / 空、もっと見るページネーション、行ごとのフォロー / フォロー解除 + 保留スピナー + インラインエラー、自分自身はボタン非表示、未ログインはログイン案内、行 / アバタータップでシートを閉じて `onOpenProfile(username)` 遷移、再オープン時に再取得）。`ProfileViewModel` は `ProfileFollowListKind` / `isRefreshing` / `followListKind` / `followListUsers` / `followListLoading` / `followListError` / `followListLoadingMore` / `followListLoadMoreError` / `followListHasMore` / `followListCursor` / `followListPendingUsernames` / `followListActionError` と `refresh` / `openFollowList` / `refreshFollowList` / `closeFollowList` / `loadMoreFollowList` / `toggleFollowInList` を所有（コンストラクタ / factory 不変）。`ProfileScreen(onOpenProfile: (String) -> Unit = {})` は Integration が `FlaxiaNavHost.kt` で `ProfileRoutes` / `PostCard.onProfileClick` に接続する。フォロー一覧は公開の任意認証 GET（`authedCall` を通さない）。 |
| Search | `.../data/api/SearchModels.kt`, `SearchApi.kt`, `.../repository/SearchRepository.kt`, `.../util/RecentSearches.kt`, `.../ui/search/**`（`SearchScreen.kt`, `SearchViewModel.kt`, `SearchRoutes.kt`）, `res/values/strings_search.xml`, `app/src/test/.../data/api/SearchModelsTest.kt`, `app/src/test/.../util/RecentSearchesTest.kt` | 検索 v2（投稿 / ユーザー / ゲームの 3 タブ。タグ専用タブと `strings_search` の `search_tab_tags` は撤去済み）、タグ投稿一覧（cursor）、`TrendingTag` / `SuggestedTag` / `TrendingTagsResponse` / `TagSuggestionsResponse`、`SearchRepository.trendingTags(recent_count)` / `suggestTags(query, limit)` / `suggestUsers(query, limit)`（公開、`#` / `@` 除去、空クエリは空、`authedCall` を通さない）。投稿タブのクエリ空でトレンドパネル、`#tag` 単一トークンはタグ投稿モード（`#` のみは入力促し、空白を含む `#` は通常検索、`#tag` ヘッダー + cursor）、入力中 280ms デバウンス（`SearchViewModel.SUGGEST_DEBOUNCE_MS = 280`）の `@` / `#` 候補チップ（タップでユーザーはユーザータブ検索、タグは `#tag` 入力 + 投稿タグ検索）、検索実行時の `@name` はユーザータブ切替 + `@` 除去、`RecentSearchesStore(context)`（専用 `SharedPreferences` `flaxia_search_prefs` / キー `recent_searches`、`MAX_ENTRIES = 10`、新しい順、完全一致重複排除、`encode` / `decode` / `updateHistory`）を検索バー下に表示（個別削除 / 確認付き全削除 / タップ復元、`#` / `@` 尊重）、結果は `PullToRefreshBox`、エラー非ブロッキング表示。Post data / Shared UI のトグル・編集・削除・通報・プレビューを利用。`RecentSearchesStore` は他の prefs と共有せず専用の `flaxia_search_prefs` を使う。 |
| Saved | `.../ui/saved/**`（`SavedScreen.kt`, `SavedViewModel.kt`, `SavedRoutes.kt`）, `res/values/strings_saved.xml` | ブックマーク / Fresh の一覧 UI。データ取得は Post data の `getBookmarks` / `getFreshs` に依存。タブ切替、`PullToRefreshBox`（トップバーの更新アイコン撤去。読み込み / エラー / 一覧）、追加読み込み、各投稿操作。数値件数の表示は持たない。 |
| Shared UI | `.../ui/components/**` のうち `Common.kt`, `PostCard.kt`（編集 / 削除 / 通報メニュー、6 等分アクション行（返信 / Fresh / Reload / Bookmark / 共有 / 引用、本文との区切り線なし）、内部共有ダイアログ（リンクコピー / `Intent.ACTION_SEND` 共有シート / 引用案内）、内部 `QuotePostDialog`（1–200 検証、`PostRepository.createPost(text, quotedPostId = post.id)` / 成功 Toast / ログイン・エラー処理）、コンパクトなリアクション、投票、複数画像横 `LazyRow` カルーセル + `1/N`、画像タップで `MediaViewer`、ゲームサムネイル、`media_anchor` の `▶ m:ss` バッジ（位置 / 色 / contentDescription）、`PostLinkPreview` 全幅カード / `ReportPostDialog` 呼び出し、`VideoEmbed` / `AudioEmbed` / ドキュメントカード）, `MediaViewer.kt`（全画面 `HorizontalPager`、ピンチ / パン / ダブルタップズーム、閉じる / 戻る、ページ表示）, `VideoEmbed.kt`（`VideoEmbed` = プラットフォーム `VideoView` 16:9、初期再生なし、再生 / 一時停止、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI、`PostRepository.getMediaComments` の再生位置 ±2000ms 静的コメントオーバーレイ（再生中 250ms ポーリング、最新 500 件、位置・色は `MediaAnchorFormat` 準拠、流れるダンマクではない）。`AudioEmbed` = `MediaPlayer`、自動再生なし）, `.../ui/theme/**`, `.../util/**` のうち `MediaUrls.kt`（`resolveUrl` 含む）/ `TimeFormat.kt` / `PostText.kt` / `BoundedRead.kt` / `CountFormat.kt` / `PostShare.kt`, 共通 `res/drawable/ic_*.xml`（`ic_attach` / `ic_reply` / `ic_bookmark*` / `ic_favorite*` / `ic_repeat` / `ic_share` / `ic_quote` / `ic_play` / `ic_pause` / `ic_document` 等。機能固有アイコンは各スライス記載に従う）, `res/values/strings_components.xml` | 機能固有の文字列は各 feature の `strings_*.xml` へ。`PostExtras.kt` は Extras スライス所有。`Bip39.kt` / `Srp.kt` / `MediaTypes.kt` / `GameLoaderProxy.kt` / `MediaAnchorFormat.kt` はそれぞれ Vault / Post data / Arcade / Player / Thread スライス所有。`util/ComposerText.kt` は Timeline UI 所有、`util/RecentSearches.kt` は Search 所有、`util/CountFormat.kt` / `PostShare.kt` は Shared UI 所有。`MediaUrls.resolveUrl` の追加・`strings_components.xml` の Extras 文言追加は Shared UI オーナーが行う。アクセシビリティ整理（視認ラベル付きアイコンの重複 `contentDescription` を `null`、クリック可能な行 / カード / 通知 / ユーザー / ピッカー / 設定行に `Role.Button`、Crowd スイッチに `contentDescription`、通知文言の `strings_notifications.xml` 移動 / 凍結通知の `profile_frozen_notice` 移動、プロフィール統計カードのアクセシビリティ）は各所有スライスと Shared UI が個別に実装する。テーマ変更は全画面に影響するため統合タスクで実施。 |
| Integration | `.../ui/navigation/FlaxiaNavHost.kt`（`settings` / `account/edit` / `scheduled` / `game/{postId}` 接続、4 タブボトムバー ホーム / アーケード / 通知 / 設定、旧 `multiplayer/{postId}` は削除）, `.../FlaxiaPulseApp.kt`（`AppContainer` に `httpClient`（公開、`ConnectionPool(8, 5, TimeUnit.MINUTES)`、HTTP ディスクキャッシュなし） / `AppPreferences` / `ExtrasRepository` / `recommendationRepository` / `vaultRepository` / `multiplayerRepository` / `vaultManager` を保持。`AuthRepository(authManager, api)` / `VaultManager(vaultRepository, recommendationRepository, authRepository)` / `MultiplayerRepository(api, authManager)` を組み立て、`authState` 購読で `LoggedOut` / ユーザー名変更時に `clearAccountScopedState()`（Vault ロック、`CrowdBackgroundController.stopForAccountChange`、`clearWebViewStorage`、Dispatchers.IO の `clearImageCaches()`。WebView HTTP キャッシュは明示的に消さない）。`FlaxiaPulseApp` は Coil 3 `SingletonImageLoader.Factory` を実装し、メモリ 20% / ディスク `cacheDir/image_cache` 100MB / `OkHttpNetworkFetcherFactory(callFactory = { httpClient })` を設定（`container` 未初期化時のフォールバック `OkHttpClient` は connect 15 秒 / read 30 秒 / write 30 秒））, `.../util/WebViewStorageCleanup.kt`（`clearWebViewStorage(context)`、ログアウト / アカウント切替専用）, `.../MainActivity.kt`（ディープリンク + `open_notifications` / `open_settings` extra 配線 + テーマ購読 + `FlaxiaPulseTheme(darkTheme=...)`）, `AndroidManifest.xml`（`POST_NOTIFICATIONS` / `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK`、`CrowdBackgroundService` specialUse 宣言 + property）, `gradle/libs.versions.toml` / `app/build.gradle.kts`（任意リリース署名・バージョン上書き）, `res/values/strings.xml`（`nav_settings` 等）, `.github/**`（CI / リリース / Dependabot）, `README.md`, `AGENTS.md`, `docs/**`, `.opencode/**` | 共有ファイルの唯一の編集担当。ルート・依存・文字列・権限・サービス宣言・CI / リリース / 署名設定の統合を担当。`TimelineViewModel.factory` / `ScheduledViewModel.factory(postRepository, authRepository)`（cacheDir は Application.cacheDir）/ `ArcadeViewModel.factory`（3 リポジトリ）/ `GamePlayerScreen`（4 引数）/ UI/API 刷新バッチの `ProfileScreen(onOpenProfile: (String) -> Unit = {})`（`ProfileRoutes` と `PostCard.onProfileClick` から接続）の接続、`AuthRepository(authManager, api)` / `VaultManager(...)` / `MultiplayerRepository(api, authManager)` の組み立て、`clearAccountScopedState()` を含む。権限は変更なし。リリース署名の秘密情報は環境変数 / Gradle プロパティ経由のみで、`RELEASE_KEYSTORE_PATH`（絶対パスまたはプロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` がすべて揃いキーストアが存在する場合のみ署名、未設定時は unsigned フォールバック。`appVersionName` / `appVersionCode` でバージョンを上書きできる。`.github/workflows/release.yml` の署名 Secrets は `RELEASE_KEYSTORE_BASE64` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` で、値やデコード結果をログへ出さず、`$RUNNER_TEMP` のキーストアを `if: always()` で削除する。 |
| QA / Release | `app/src/test/**` の追加・修正、ビルド設定レビュー、エミュレータ / 実機スモーク、リリースビルド確認、`docs/screenshots/**` | ビルド設定の変更自体は Core / Integration 経由。テストコードは QA が所有し、機能スライスは自身のテストを追加してよいが、他スライスのテストファイルは触らない。`UpstreamAlignmentModelsTest` / `MediaAnchorFormatTest` / `GameLoaderProxyTest`（`?v=` クエリ保持） / `CountFormatTest` / `ComposerTextTest` / `RecentSearchesTest` / `UserSocialModelsTest` を含む JVM 単体テスト群（固定件数は文書に記載せず列挙のみ）と `testDebugUnitTest assembleDebug assembleRelease lintDebug` の実行、バージョン上書き（`-PappVersionName` / `-PappVersionCode`）と署名パス（相対 / 絶対）のビルド確認、`.github/workflows/release.yml` の YAML / タグ / バージョン / Secrets 分岐の確認を担当する。UI/API 刷新バッチの未ログイン AVD 確認（タイムライン導線バー + FAB / 6 アクション / 共有 / `MediaViewer` / 検索 3 タブ・トレンド・候補・履歴 / プロフィール統計 + フォロー一覧シート / 設定グループ / テーマ保持 / アーケード `formatCount`）と未ログイン限定の再検証未実施・ナビゲーション既知挙動を記録し、スクリーンショット 11 ファイルは未更新のまま維持する。 |

### 重複・境界の明示

- **1 ファイルにつき同時に 1 オーナー**。上表で共有と書かれたファイル（`FlaxiaPulseApp.kt`、`MainActivity.kt`、`FlaxiaNavHost.kt`、`FlaxiaApi.kt`、`libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`strings.xml`）は、機能スライスのサブエージェントからは**読み取り専用**とする。
- `FlaxiaApi.kt` はコアの HTTP エンジン部（`Core 基盤`）だけが編集し、エンドポイントは各 `*Api.kt` 拡張ファイル（Post / User / Notification / Auth / Game / Search / Extras スライス）が所有する。
- `AuthRepository.kt`（`AuthRepository(authManager, api)` / `createSrpProof`）は Settings / Auth UI スライス、`AuthCall.kt` と `AuthManager.kt` / `CookieStore.kt` / `Pkce.kt` は Core 基盤が所有する。`UserRepository.kt` のプロフィール更新 / アバター / 称号 / ゲーム称号追加分は User data スライスが所有し、`ProfileEditScreen` / `ProfileEditViewModel` は ProfileEdit UI スライスが所有する。`NameColors.kt` は ProfileEdit UI スライスが所有する。
- `data/preferences/AppPreferences.kt` は Settings / Auth UI スライスが所有し、Integration は `MainActivity` で購読するだけにする。
- `crowd/**`（`CrowdBackgroundController.kt` / `CrowdMinimalBootstrap.kt` / `CrowdBackgroundService.kt` と `app/src/test/.../crowd/CrowdMinimalBootstrapTest.kt`）は Crowd スライスが所有し、`AndroidManifest.xml` のサービス / 権限追加と `MainActivity.kt` の `open_settings` extra 処理は Integration のみが編集する。`SettingsScreen` への `CrowdSettingsSection` 埋め込みは Settings オーナーが行う。`CrowdMinimalBootstrap` のピン留め定数（`CROWD_MINIMAL_TARGET_URL` / `CROWD_FALLBACK_URL` / `@flaxia/node` 0.11.7 のエントリ・orchestrator・siteId・capabilities・Theia adapter pins 8 件）は Crowd スライスが上流更新時に同期し、`CrowdMinimalBootstrapTest` で固定する。
- `ui/multiplayer/**` / `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` は削除済み。専用画面 / ルートは復活させず、ネイティブ WebSocket マルチプレイは `data/api/MultiplayerModels.kt` / `MultiplayerApi.kt`・`data/multiplayer/**`・`repository/MultiplayerRepository.kt`・`GamePlayerScreen` の `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` が所有する（WebView へのセッション Cookie 同期は行わず、読み込み前 / 破棄時の `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否のみ）。`FlaxiaNavHost.kt` は `GamePlayerScreen` を 4 引数で接続するだけにする。
- `data/vault/**` と `data/api/VaultModels.kt` / `VaultApi.kt` / `repository/VaultRepository.kt`、`util/Bip39.kt` / `Srp.kt` は Vault スライスが所有し、`ui/settings/VaultSettingsSection.kt` は Settings スライスが所有する。`VaultRepository` は GET / items / 削除 / Theia を `authedCall` で呼び、削除の 404 は無視、保存の 409 は `KEY_CHANGED` として再ロックする。`POST/PUT /api/vault/keys`（`enableVault` / `updateVaultKeys`）は誤パスワード 401 でアプリセッションを破棄しないため `authedCall` を通さない（Cookie は送信）。`AppContainer` の `VaultManager(vaultRepository, recommendationRepository, authRepository)` 組み立てと認証購読ロックは Integration のみが編集する。
- `data/api/RecommendationModels.kt` / `RecommendationApi.kt` / `repository/RecommendationRepository.kt` / `util/RecommendationMath.kt` は Recommendation スライスが所有し、Timeline UI はその契約を利用する。`getRecommendedPosts` は任意認証（401 でセッションを破棄しない）、`getProfileSources` は `authedCall`。プロファイルベクトルは端末外へ出さない。
- `util/ScheduledTime.kt` と `ui/scheduled/**` / `strings_scheduled.xml` は Scheduled Posts スライスが所有し、`PostModels` / `PostApi` / `PostRepository` の予約投稿部分（`rescheduleScheduledPost` / `downloadAttachment`）と `util/MediaTypes.kt` は Post data オーナーが実装する。Timeline UI オーナーはコンポーザーの予約投稿 UI を `ScheduledTime` 契約に合わせて実装する。UI/API 刷新バッチの `quotedPostId`（`CreatePostRequest` / `CommitPostRequest` / `createPost` / `createScheduledPost` / `commitPost` / `rescheduleScheduledPost` の引き継ぎ）は Post data オーナーが実装し、Timeline Composer は `PostRepository` 契約を利用する。
- `util/CountFormat.kt` / `util/PostShare.kt` / `ui/components/MediaViewer.kt` / `ui/components/VideoEmbed.kt`（`VideoEmbed` + `AudioEmbed`）/ 共通 drawable `ic_share.xml` / `ic_quote.xml` / `ic_play.xml` / `ic_pause.xml` / `ic_document.xml` は Shared UI が所有する。`MediaViewer` は全画面 `HorizontalPager` + ピンチ / パン / ダブルタップズーム、`VideoEmbed` はプラットフォーム `VideoView`（16:9、初期再生なし、再生 / 一時停止、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI、ExoPlayer 不使用、先頭フレームシークなし）、`AudioEmbed` は `MediaPlayer`（自動再生なし）。`VideoEmbed` の再生位置 ±2000ms コメントオーバーレイ（再生中 250ms ポーリング、最新 500 件、静的積み重ね、流れるダンマクではない）は `PostRepository.getMediaComments`（公開・`authedCall` なし）をベストエフォートで呼ぶ。`PostCard` の 6 行動作・共有 / 引用ダイアログ・複数画像カルーセル・リンクプレビューカード・コンパクトリアクション・ドキュメントカードは Shared UI が所有する。
- `util/ComposerText.kt` と `app/src/test/.../util/ComposerTextTest.kt` は Timeline UI が所有する。`util/RecentSearches.kt` と `app/src/test/.../util/RecentSearchesTest.kt` は Search が所有し、検索履歴は専用 `SharedPreferences` `flaxia_search_prefs` / `recent_searches` のみを使う（他 prefs と混在させない）。`ui/profile/FollowListSheet.kt`（`ProfileFollowListSheet`）は Profile UI、`ui/settings/SettingsComponents.kt` は Settings / Auth UI が所有する。`UserListPage` / `UserSuggestionsResponse` / `getFollowers` / `getFollowing` / `getUserSuggestions`（公開の任意認証、`authedCall` なし）は User data、`SearchRepository.suggestUsers` は Search が所有する。`app/src/test/.../data/api/UserSocialModelsTest.kt` は User data が所有する。
- `work/**` は Notification / Push スライスが所有し、WorkManager の依存追加（`libs.versions.toml` / `app/build.gradle.kts`）と `AndroidManifest.xml` の `POST_NOTIFICATIONS` は Integration が行う。`MainActivity.kt` の `open_notifications` extra 処理も Integration のみが編集する。バックグラウンド通知トグル UI は Settings スライスが所有し、`NotificationPollScheduler` の定数 / API を利用する。
- `ui/components/PostExtras.kt` と `util/LinkText.kt` は Extras スライスが所有し、`PostCard.kt` は Shared UI オーナーが Extras の `PostLinkPreview` / `ReportPostDialog` / `StampPickerContent` を呼び出すだけにする。`util/MediaUrls.kt` と `strings_components.xml` は Shared UI オーナーが所有し、Extras は必要な追加を依頼する。
- `util/UploadLimits.kt` と `repository/MediaUploader.kt` は Plus スライスが所有し、Timeline / Thread / Scheduled UI スライスはそれらを呼び出す（呼び出し追加は自身の ViewModel 内で行う）。
- `util/GameLoaderProxy.kt` と `app/src/test/.../util/GameLoaderProxyTest.kt` は Arcade / Player スライスが所有し、`GamePlayerScreen` の WebView プロキシ / Service Worker から利用する。対象は `https://flaxia.app` 既定ポートへのリテラル GET の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` のみで、`https://sandbox.flaxia.app` から Cookie なし（リダイレクト無効、16MB 上限）で取得し SDK は無改変で返す（最大 5 回デコード検証でパストラバーサル等と残存 `%XX` を拒否、`?v=` クエリ保持、ヘッダは自前生成のみ、失敗は合成 502、オリジン書き換えは行わない）。
- `util/MediaAnchorFormat.kt` と `app/src/test/.../util/MediaAnchorFormatTest.kt` は Thread UI スライスが所有し、動画コメントの再生位置整形 / パース / 動画添付判定 / 上限定数を提供する。`PostCard.kt` の `media_anchor` アンカーバッジは Shared UI オーナーが実装する。`util/WebViewStorageCleanup.kt` は Integration（`clearAccountScopedState()`）が所有し、ログアウト / アカウント切替時の WebView Cookie / DOM ストレージ / フォームデータ削除に使う（通常更新では使わない、WebView HTTP キャッシュは消さない）。
- `app/src/test/.../data/api/UpstreamAlignmentModelsTest.kt` は Post data スライスが所有し、`GameVersion` / `TrendingTag` / `SuggestedTag` / `Post.media_anchor` / `MediaComment` / `ReplyCommitRequest.media` のパース / シリアライズを固定する。`.github/**`（`workflows/android.yml` / `workflows/release.yml` / `dependabot.yml`）と `app/build.gradle.kts` の任意リリース署名・バージョン上書きは Integration / Core が管理し、秘密情報をコミットしない。
- 依存追加は `gradle/libs.versions.toml` と `app/build.gradle.kts` の両方を編集する必要があるため、**Core 基盤または Integration の統合タスクでのみ**行う。

## 共有ファイル / 統合ポイント一覧とルール

| 共有ファイル / ポイント | ルール |
|---|---|
| `FlaxiaPulseApp.kt` / `AppContainer` | リポジトリ・API・認証・`AppPreferences`・`ExtrasRepository`・`recommendationRepository`・`vaultRepository`・`multiplayerRepository`・`vaultManager` の組み立ては Integration タスクで行う。`AppContainer.httpClient`（公開、`ConnectionPool(8, 5, TimeUnit.MINUTES)`、認証 API 応答用の HTTP ディスクキャッシュなし）を保持し、`FlaxiaPulseApp` は Coil 3 の `SingletonImageLoader.Factory` を実装してメモリキャッシュ（RAM の 20%）、ディスクキャッシュ（`cacheDir/image_cache`、100MB）、`OkHttpNetworkFetcherFactory(callFactory = { httpClient })` を設定する（`container` 未初期化時のフォールバック `OkHttpClient` には connect 15 秒 / read 30 秒 / write 30 秒のタイムアウト）。`AuthRepository(authManager, api)`、`VaultManager(vaultRepository, recommendationRepository, authRepository)`、`MultiplayerRepository(api, authManager)` を組み立てる。`authState` を購読し、`LoggedOut` / ユーザー名変更時に `clearAccountScopedState()`（`vaultManager.lock()`、`CrowdBackgroundController.stopForAccountChange(appContext)`、`clearWebViewStorage(appContext)`（メインスレッドで `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`、`WebViewDatabase.clearFormData`）、`clearImageCaches()`（`Dispatchers.IO` で Coil メモリ / ディスクキャッシュをクリア）。WebView HTTP キャッシュは明示的に消さない）を呼ぶ。`CookieStore`（Core 基盤所有）の `saveFromResponse` は `flaxia.app` / `*.flaxia.app`（大文字小文字無視）のホストのみ Cookie を保存する（`CookieStoreDomainTest`）。機能スライスは新しいリポジトリや依存を要求するに留め、ファイルを編集しない。 |
| `MainActivity.kt` | ディープリンク受信、通知タップ（`NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS`）・Crowd 通知タップ（`CrowdBackgroundController.EXTRA_OPEN_SETTINGS`）の受信、テーマ購読（`AppPreferences.themeMode` → `FlaxiaPulseTheme(darkTheme=...)`）、Compose ホスト。Interface 先行で必要なコールバックを定義し、変更は Integration のみ。 |
| `ui/navigation/FlaxiaNavHost.kt` | `*Routes.kt` のルート定義を import して接続するだけにする（`arcade` / `game/{postId}` / `search` / `saved` / `settings` / `account/edit` / `scheduled` を含む）。ボトムバーは 4 タブ（ホーム / アーケード / 通知 / 設定）。`multiplayer/{postId}` ルートは削除済み。`TimelineViewModel.factory(postRepository, authRepository)` / `ScheduledViewModel.factory(postRepository, authRepository)`（cacheDir は Application.cacheDir）/ `ArcadeViewModel.factory(gameRepository, postRepository, authRepository)` / `GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` を接続する。機能側は `XxxRoutes.kt` にルート名・引数・遷移ヘルパーを定義してから Integration に接続を依頼する。 |
| `data/api/FlaxiaApi.kt`（エンジン部） | 認証・JSON・エラー変換（`parseApiError` は `code` を `errorCode` に優先し `error` を `message` に残す）・User-Agent・HTTP ヘルパー・`downloadToFile`（Cookie 付きストリーミング + 上限 / キャンセル）など共通挙動の変更は Core 基盤 / Integration のみ。機能エンドポイントは追加しない。 |
| `gradle/libs.versions.toml` / `app/build.gradle.kts` | 依存追加・バージョン更新は統合担当のみ（WorkManager 2.12.0 は追加済み。第 2 拡張・M7・最終拡張・上流整合バッチでは新規依存なし。Vault 暗号 / BIP-39 / SRP は純 JVM/JCA、推薦数学・プロトコル変換は Kotlin 標準ライブラリ・OkHttp WebSocket のみ）。`build.gradle.kts` の任意リリース署名（環境変数または Gradle プロジェクトプロパティの `RELEASE_KEYSTORE_PATH`（絶対パスまたはプロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`、キーストア存在必須、未設定時は unsigned フォールバック、秘密情報は渡すだけでコミットしない）とバージョン上書き（`appVersionName` 既定 `0.1.0` / `appVersionCode` 既定 `1`）も Core / Integration のみ編集する。サブエージェントは「必要な依存と理由」を報告する。 |
| `AndroidManifest.xml` / `proguard-rules.pro` | 権限（`INTERNET` / `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK`）・`CrowdBackgroundService` の `specialUse` 宣言 / property・intent-filter・R8 ルールの変更は Core 基盤 / Integration のみ。 |
| `ui/theme/**` | デザイン変更は Shared UI または統合タスクで実施し、機能スライスからは触らない。`FlaxiaPulseTheme(darkTheme)` はテーマ切替の契約。 |
| `res/values/strings.xml` | 共通文字列（4 タブのナビゲーションラベル: `nav_home` / `nav_arcade` / `nav_notifications` / `nav_settings` 等）のみ Integration が編集。機能固有文字列は各 `strings_<feature>.xml` に追加する。 |
| `res/values/strings_components.xml` | Shared UI オーナーが所有。Extras / ProfileEdit 等が必要な文言は依頼する。 |
| `res/drawable/ic_*.xml` | 機能固有アイコン（`ic_arcade.xml` / `ic_stat_notification.xml`）は各スライス、共通アイコン（`ic_attach.xml` / `ic_reply.xml` / `ic_bookmark*.xml` / `ic_favorite*.xml` / `ic_repeat.xml` 等）は Shared UI の所有。追加時は重複に注意する。 |
| `docs/**`, `README.md`, `AGENTS.md`, `.opencode/**` | ドキュメント・設定は Integration が単独編集する（スクリーンショット `docs/screenshots/**` は QA / designer が更新する。11 ファイルの PNG を維持する）。 |
| `.github/**`（`workflows/android.yml`, `workflows/release.yml`, `dependabot.yml`） | CI（`main` push / pull_request / `workflow_dispatch`、JDK 21、Android SDK `platforms;android-37.1` / `build-tools;37.0.0`、`testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace`、成果物アップロード）、Release（`v*` タグ / `workflow_dispatch` 入力 `tag`、`testDebugUnitTest lintDebug assembleRelease` を `-PappVersionName` / `-PappVersionCode` 付きで実行、`FlaxiaPulse-<tag>.apk` を artifact + GitHub Release へ公開）、Dependabot（週次 gradle / github-actions、最大 5 PR、グループ化、自動マージなし）は Integration が単独編集する。機能スライスは編集せず、CI / リリース要件が必要なら報告する。秘密情報（署名キーストア / パスワード / base64）を CI 定義へ直接書かない。 |
| `.github/workflows/android.yml` / `.github/workflows/release.yml` / リリース署名 | `android.yml` は `./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace` を実行し、テスト / Lint / APK 成果物をアップロードする（内容は変更しない）。`release.yml` は `v*` タグ push / `workflow_dispatch` 入力 `tag` でバージョン（`TAG` から `v` を除いた `VERSION_NAME`、`GITHUB_RUN_NUMBER` の `VERSION_CODE`）を解決し、シークレット `RELEASE_KEYSTORE_BASE64` があれば `$RUNNER_TEMP/release.keystore` に `umask 077` でデコードして `RELEASE_KEYSTORE_PATH` に絶対パスを渡し、`apksigner verify`（可能時）とサマリーで署名状態を記録、未設定時は unsigned フォールバックをログ・サマリーに明記して継続する。ローカル / 外部の署名は GitHub Secrets / 環境変数で `RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` を渡す。バージョン上書きは `-PappVersionName` / `-PappVersionCode`（既定 `0.1.0` / `1`）。 |

**インターフェース先行の原則:** 共有ファイルの変更が必要な場合は、先に DTO・API 拡張関数・Repository のシグネチャ・Route 名・文字列リソース名・WebView / Intent の extra 名・Manifest のコンポーネント名を確定し、機能スライスはその契約に向けて実装する。共有ファイル本体の変更は統合タスクに集約する。

## 並列化の進め方

1. **調査を並列化する**  
   `explore`（コードベース調査）や `librarian`（外部ドキュメント・上流 API 確認）を同時起動し、担当スライスに関係する既存コード・API 仕様を先に把握する。読み取り専用エージェントは編集担当と並行して走らせてよい。
2. **契約を先に確定する**  
   実装前に DTO フィールド、`*Api.kt` の拡張関数シグネチャ、Repository の suspend 関数、`*Routes.kt` のルート名・引数、文字列リソース名、`CrowdBackgroundController` / `CrowdMinimalBootstrap`（`CROWD_MINIMAL_TARGET_URL` / `CROWD_FALLBACK_URL` / `isCrowdMinimalBootstrapRequest` / `shouldBlockCrowdBackgroundResource` / `buildCrowdMinimalBootstrapHtml` / `crowdMinimalCsp` / `crowdMinimalResponseHeaders` とピン留め定数）/ `SettingsRoutes` / `ScheduledRoutes` の定数、`GamePlayerScreen` の 4 引数シグネチャと JS ブリッジ契約（`FlaxiaAndroidGame` / `GAME_BRIDGE_JS` / 許可タイプ）、`TimelineViewModel` / `ScheduledViewModel` コンストラクタ、`VaultManager`（`enableVault` / `rotateVaultEnvelope` / 3 引数コンストラクタ）/ `VaultCrypto` / `Bip39` / `Srp` の公開 API と AAD コンテキスト、`RecommendationMath` の関数契約、`MultiplayerProtocol` / `MultiplayerSession` のメッセージ変換・エラーコードを決める。契約が決まれば各スライスは独立に実装できる。
3. **独立スライスを `general` サブエージェントで並列実装する**  
   各サブエージェントには「編集可パス」「編集禁止パス」「参照すべき契約・既存パターン」「検証コマンド」「報告形式」を明示し、互いに素なパスを割り当てる。
4. **統合タスクを実行する**  
   `AppContainer` / `FlaxiaNavHost.kt` / `MainActivity.kt` / `AndroidManifest.xml` / `strings.xml` の接続、依存関係の追加、ビルド確認を行う。依存関係は `taskwrite` のタスクグラフで管理する。
5. **レビュー・セキュリティ・デザイン・QA を並列実行する**  
   統合後、`reviewer`（差分レビュー）、`security`（秘密情報・権限・WebView / FGS 監査）、`designer`（UI 一貫性・ダークテーマ）、エミュレータ QA を必要に応じて同時に走らせる。
6. **commit / push は統合担当のみ**  
   サブエージェントは commit / push しない。統合担当が変更ファイルを確認し、パスを明示してコミットする（`git add -A` は避ける）。push / GitHub 操作は人間の確認を経る。

### タスクグラフのサンプル（MVP + 拡張フェーズ 1）

`taskwrite` で以下のような依存関係を定義する（ID と依存関係の例）:

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T0 | 契約確定・既存調査 | — | 読み取り専用（`explore` / `librarian`） |
| T1 | Core 基盤整備 | T0 | `data/api/FlaxiaApi.kt` エンジン部, `Json.kt`, `ApiException.kt`, `data/auth/**`, `repository/AuthCall.kt` |
| T2 | Post data スライス | T1 | `PostModels.kt`, `PostApi.kt`, `PostRepository.kt` |
| T3 | User data スライス | T1 | `UserModels.kt`, `UserApi.kt`, `UserRepository.kt` |
| T4 | Auth / Account UI | T1 | `AuthModels.kt`, `AuthApi.kt`, `AuthRepository.kt`, `ui/account/**`, `strings_account.xml`（後に Settings UI へ置換。ProfileEdit のみ残る） |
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

拡張フェーズ 1 の追加タスク例（MVP の T0–T12 の後に実行）:

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T13 | Post data 拡張 | T2 | `PostModels.kt`, `PostApi.kt`, `PostRepository.kt`, `app/src/test/.../PostExpansionModelsTest.kt` |
| T14 | User data 拡張（プロフィール更新 / アバター） | T3 | `UserModels.kt`, `UserApi.kt`, `UserRepository.kt`, `app/src/test/.../UserProfileModelsTest.kt` |
| T15 | ProfileEdit UI | T4, T14 | `ui/account/ProfileEditScreen.kt`, `ProfileEditViewModel.kt`, `strings_account.xml` |
| T16 | Arcade スライス | T1 | `GameModels.kt`, `GameApi.kt`, `GameRepository.kt`, `ui/arcade/**`, `strings_arcade.xml`, `ic_arcade.xml`, `GameModelsTest.kt` |
| T17 | Search スライス | T1 | `SearchModels.kt`, `SearchApi.kt`, `SearchRepository.kt`, `ui/search/**`, `strings_search.xml`, `SearchModelsTest.kt` |
| T18 | Saved スライス | T13 | `ui/saved/**`, `strings_saved.xml` |
| T19 | Notification / Push スライス | T1, T8 | `work/**`, `ui/notifications/**`（当時はバックグラウンド通知トグルを含む。第 2 拡張で設定画面へ移動）, `strings_notifications.xml`, `ic_stat_notification.xml` |
| T20 | Shared UI 拡張 | T0 | `ui/components/**`（PostCard の編集 / 削除・リアクション・投票・ゲーム）, `util/MediaUrls.kt`, `res/drawable/ic_attach.xml`, `strings_components.xml` |
| T21 | Integration 拡張 | T13–T20 | `FlaxiaPulseApp.kt`（Game / Search Repository）, `FlaxiaNavHost.kt`（新ルート + 4 タブボトムバー）, `MainActivity.kt`（通知 extra）, `AndroidManifest.xml`（`POST_NOTIFICATIONS`）, `gradle/libs.versions.toml` / `app/build.gradle.kts`（WorkManager 2.12.0）, `strings.xml` |
| T22 | QA / 検証 / スクリーンショット | T21 | `app/src/test/**`, `docs/screenshots/**`, `testDebugUnitTest` / `assembleDebug` / `assembleRelease` / エミュレータスモーク |
| T23 | レビュー / セキュリティ監査 | T21 | 読み取り専用（`reviewer` / `security`、T22 と並列可） |

```text
T0 ─▶ T20
T2 ─▶ T13 ─▶ T18
T3 ─▶ T14 ─▶ T15
T1 ─┬─▶ T16
    ├─▶ T17
    └─▶ T19
T13,T14,T15,T16,T17,T18,T19,T20 ─▶ T21 ─┬─▶ T22
                                         └─▶ T23
```

### 第 2 拡張フェーズ（M6）の追加タスク例（T24–T33）

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T24 | 契約確定・既存調査 2 | T23 | 読み取り専用。API 仕様（Flaxia+ / チャンク / リンクプレビュー / 通報 / バグ報告 / スタンプ / 称号 / 設定 / Crowd / SWF / マルチプレイ）と既存パターンの確認 |
| T25 | Plus / メディアアップロード | T24 | `util/UploadLimits.kt`, `repository/MediaUploader.kt`, `UploadLimitsTest.kt`, `MediaUploaderTest.kt`。Timeline / Thread ViewModel の呼び出し更新は Timeline / Thread オーナーへ依頼 |
| T26 | Extras data + UI | T24, T9 | `ExtrasModels.kt`, `ExtrasApi.kt`, `ExtrasRepository.kt`, `ExtrasModelsTest.kt`, `ui/components/PostExtras.kt`, `util/LinkText.kt`, `LinkTextTest.kt`, `MediaUrlsResolveTest.kt`。`PostCard.kt` / `MediaUrls.resolveUrl` / `strings_components.xml` の追加は Shared UI へ依頼 |
| T27 | ProfileEdit 拡張（称号 / 色 / ヘッダー） | T24, T14, T25 | `UserModels.kt`（`Title` 等）, `UserApi.kt`（`getMyTitles` / `equipTitle` / `buildEquipTitleJson` / `updateProfileMultipart`）, `UserRepository.kt`, `UserTitlesModelsTest.kt`, `UserProfileModelsTest.kt`, `ui/account/**`, `strings_account.xml`, `util/NameColors.kt`, `NameColorsTest.kt` |
| T28 | Settings / Auth UI / テーマ + BugReport / Stamp UI | T24, T26, T27 | `data/preferences/AppPreferences.kt`, `AuthModels.kt`, `AuthApi.kt`, `AuthRepository.kt`, `ui/settings/**`（Settings / BugReportDialog / StampSettingsSection）, `strings_settings.xml`, `strings_extras_settings.xml`。`strings_account.xml` の変更は T27 と調整 |
| T29 | Crowd スライス + 同意シート | T24, T28 | `crowd/**`（`CrowdMinimalBootstrap.kt` 含む）, `ui/crowd/**`, `strings_crowd.xml`, `app/src/test/.../crowd/CrowdMinimalBootstrapTest.kt`。Manifest / MainActivity / SettingsScreen への接続は Integration / Settings と調整 |
| T30 | Player 改善（SWF / フォーカス） | T24, T16 | `ui/arcade/**`（GamePlayerScreen / GamePlayerViewModel / ArcadeRoutes）, `strings_arcade.xml`。当時のマルチプレイ専用画面は M7 で削除済み（現状は `GamePlayerScreen` 内の `FlaxiaAndroidGame` JS ブリッジ + ネイティブ WebSocket マルチプレイ） |
| T31 | Integration 2 | T25–T30 | `FlaxiaPulseApp.kt`（AppPreferences / ExtrasRepository、M7 で Recommendation / Vault を追加）, `ui/navigation/FlaxiaNavHost.kt`（settings / account/edit / game 接続 + 4 タブ 設定、旧 multiplayer ルートは M7 で削除）, `MainActivity.kt`（テーマ購読 / open_settings / auth）, `AndroidManifest.xml`（FGS 権限 / `CrowdBackgroundService` specialUse / property）, `res/values/strings.xml`（`nav_settings`）, `ui/theme/**` が必要なら調整 |
| T32 | QA / ドキュメント / スクリーンショット | T31 | `app/src/test/**`, `docs/**`, `README.md`, `AGENTS.md`, `docs/screenshots/**`, `testDebugUnitTest` / `assembleDebug` / `assembleRelease` / `lintDebug` / エミュレータスモーク |
| T33 | レビュー / セキュリティ監査 2 | T31 | 読み取り専用（`reviewer` / `security`、T32 と並列可。WebView Cookie 同期 / CSP 除去 / FGS / 権限 / 秘密情報を重点確認） |

```text
T24 ─┬─▶ T25 ─┬─▶ T28 ─▶ T29 ─┐
     │        │               │
     ├─▶ T26 ─┤               │
     │        │               │
     ├─▶ T27 ─┘               │
     ├─▶ T30 ◀─ T16           │
     │                        ▼
     └──────────────────────▶ T31 ─┬─▶ T32
                                   └─▶ T33
```

T31 は T25〜T30 の完了を待ち、T32（QA / ドキュメント）と T33（レビュー / セキュリティ）は並列実行できる。

### 第 3 拡張（M7: Vault / 推薦 / 予約投稿 / アーケード刷新 / ネイティブマルチプレイ）

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T34 | 契約確定・既存調査 3 | T33 | 読み取り専用。Vault 暗号（Web 互換プリミティブ）、`/api/vault/*`、`/api/posts/recommended`、`/api/recommendations/profile-sources`、`/api/posts/scheduled`、`/api/posts/:id/publish-now`、アーケード `recommended` / 縦スワイプフィード、サンドボックス JS ブリッジ / ネイティブマルチプレイ / Vault 有効化・ローテーション / ゲーム称号 / 予約投稿編集の仕様確認 |
| T35 | Vault 暗号 + VaultManager + data（最終拡張で有効化 / ローテーション追加） | T34 | `data/api/VaultModels.kt`, `VaultApi.kt`, `data/vault/VaultCrypto.kt`, `VaultManager.kt`, `repository/VaultRepository.kt`, `util/Bip39.kt`, `util/Srp.kt`, `data/vault/*Test.kt`（`VaultCryptoTest`, `VaultManagerDraftTest`, `VaultManagerRecommendationTest`, `VaultManagerProvisionTest`）, `VaultProvisionModelsTest.kt`, `Bip39Test.kt`, `SrpTest.kt` |
| T36 | Recommendation data + math | T34 | `data/api/RecommendationModels.kt`, `RecommendationApi.kt`, `repository/RecommendationRepository.kt`, `util/RecommendationMath.kt`, `RecommendationModelsTest.kt`, `RecommendationMathTest.kt` |
| T37 | Scheduled time + Post data 予約投稿（最終拡張で削除 + 再作成編集追加） | T34 | `util/ScheduledTime.kt`, `PostModels.kt` / `PostApi.kt` / `PostRepository.kt` の予約投稿部分（`rescheduleScheduledPost`）, `util/MediaTypes.kt`, `ScheduledTimeTest.kt`, `ScheduledPostModelsTest.kt`, `ScheduledRescheduleModelsTest.kt`, `MediaTypesTest.kt` |
| T38 | Scheduled UI（最終拡張で `EditScheduledDialog` / `reschedulePost` 追加） | T37 | `ui/scheduled/**`（`ScheduledScreen`, `ScheduledViewModel`, `ScheduledRoutes`）, `strings_scheduled.xml` |
| T39 | Timeline UI 拡張（3 タブ / おすすめ / 下書き / 予約投稿 UI） | T34, T35, T36, T37 | `ui/timeline/**`（`TimelineScreen`, `TimelineViewModel`, `TimelineRoutes`, `TimelineDraftsPanel`）, `strings_timeline.xml`。`TimelineViewModel` コンストラクタ更新 |
| T40 | Settings / Vault UI | T34, T35 | `ui/settings/VaultSettingsSection.kt`, `SettingsScreen` への埋め込み, `strings_vault.xml` |
| T41 | Arcade 縦スワイプフィード刷新 | T34 | `ui/arcade/ArcadeScreen.kt`, `ArcadeViewModel.kt`, `ArcadeRoutes.kt`, `data/api/GameApi.kt` / `GameModels.kt`（必要なら）, `data/repository/GameRepository.kt`, `strings_arcade.xml`。`ArcadeViewModel.factory(gameRepository, postRepository, authRepository)` |
| T42 | Native Multiplayer（専用 UI 削除 + GamePlayer JS ブリッジ + ネイティブ WS） | T34, T41 | `data/api/MultiplayerModels.kt`, `MultiplayerApi.kt`, `data/multiplayer/**`（`MultiplayerProtocol.kt`, `MultiplayerSession.kt`）, `repository/MultiplayerRepository.kt`, `ui/arcade/GamePlayerScreen.kt`（`FlaxiaAndroidGame` / `GAME_BRIDGE_JS` / 称号 / スコア / ID / ゲームローダー・SDK プロキシ / Service Worker キャッシュ）, `strings_arcade.xml`, `util/GameLoaderProxy.kt`, `MultiplayerModelsTest.kt`, `MultiplayerProtocolTest.kt`, `MultiplayerSessionTest.kt`, `GameLoaderProxyTest.kt`。`ui/multiplayer/**` と `strings_multiplayer.xml` は削除 |
| T43 | Integration 3 | T35–T42 | `FlaxiaPulseApp.kt`（`recommendationRepository` / `vaultRepository` / `multiplayerRepository` / `vaultManager`、`AuthRepository(authManager, api)` / `VaultManager(vaultRepository, recommendationRepository, authRepository)`、認証購読によるロック）, `ui/navigation/FlaxiaNavHost.kt`（`scheduled` 接続、`multiplayer/{postId}` 削除、`TimelineViewModel` / `ScheduledViewModel` / `ArcadeViewModel` / `GamePlayerScreen` の新シグネチャ接続）, `res/values/strings.xml`（必要なら）, Manifest（権限追加なし） |
| T44 | QA / ドキュメント / スクリーンショット 3 | T43 | `app/src/test/**`, `docs/**`, `README.md`, `AGENTS.md`, `docs/screenshots/**`, `testDebugUnitTest` / `assembleDebug` / `assembleRelease` / `lintDebug` / エミュレータスモーク |
| T45 | レビュー / セキュリティ監査 3 | T43 | 読み取り専用（`reviewer` / `security`、T44 と並列可。Vault 鍵・パスワード・フレーズ・ペイロード・SRP 証明の非ログ / 非永続、`POST/PUT /api/vault/keys` の 401 でセッションを破棄しないこと、推薦プロファイルローカル保持、プレイヤーの Cookie 隔離（`session` 失効 + 全 Cookie 削除 + flush / サードパーティ Cookie 拒否）、ネイティブ WS チケット / URL 非ログ、ゲームブリッジの許可タイプ / origin 検証、予約投稿検証を重点確認） |

```text
T34 ─┬─▶ T35 ─┬─▶ T40 ─┐
     │        │         │
     ├─▶ T36 ─┼─▶ T39 ◀─┼─ T37 ─▶ T38 ─┐
     │        │         │                │
     ├─▶ T37 ─┘         │                │
     ├─▶ T41 ─▶ T42 ────┤                │
     │                  ▼                ▼
     └────────────────────────────────▶ T43 ─┬─▶ T44
                                              └─▶ T45
```

T43 は T35〜T42 の完了を待ち、T44（QA / ドキュメント）と T45（レビュー / セキュリティ）は並列実行できる。

### 最終拡張（ネイティブマルチプレイ / Vault 有効化・ローテーション / ゲーム称号・スコア / 予約投稿編集）

| ID | タスク | 依存先 | 所有 / 編集パス（例） |
|---|---|---|---|
| T46 | 契約確定・既存調査 4 | T45 | 読み取り専用。`/api/multiplayer/*` と `wss://flaxia.app/api/ws/multiplayer`、`POST/PUT /api/vault/keys`、`POST /api/auth/reauth/start`、`GET /api/theia/sessions?keys=1`、`POST /api/titles/game` / `/award`、`/api/multiplayer/scores`、上流 SRP / BIP-39 / ゲームローダー / SDK 配信仕様（同一オリジン / Service Worker）の確認 |
| T47 | Vault 有効化・ローテーション + SRP / BIP-39 | T46, T35 | `data/api/VaultModels.kt`, `VaultApi.kt`, `AuthApi.kt`（`startReauth`）, `AuthModels.kt`, `data/vault/VaultManager.kt`, `repository/VaultRepository.kt`, `repository/AuthRepository.kt`, `util/Bip39.kt`, `util/Srp.kt`, `VaultProvisionModelsTest.kt`, `VaultManagerProvisionTest.kt`, `Bip39Test.kt`, `SrpTest.kt` |
| T48 | Settings Vault UI（有効化 / ローテーション） | T47, T40 | `ui/settings/VaultSettingsSection.kt`, `strings_vault.xml` |
| T49 | ネイティブマルチプレイ + ゲームブリッジ / ゲームローダー・SDK プロキシ | T46, T42 | `data/api/MultiplayerModels.kt`, `MultiplayerApi.kt`, `data/multiplayer/**`, `repository/MultiplayerRepository.kt`, `util/GameLoaderProxy.kt`, `ui/arcade/GamePlayerScreen.kt`（`FlaxiaAndroidGame` / `GAME_BRIDGE_JS` / 称号 / スコア / ID / ゲームローダー・SDK プロキシ / Service Worker キャッシュ）, `strings_arcade.xml`, `MultiplayerModelsTest.kt`, `MultiplayerProtocolTest.kt`, `MultiplayerSessionTest.kt`, `GameLoaderProxyTest.kt` |
| T50 | ゲーム称号 API + エラーコード修正 | T46 | `data/api/UserModels.kt`（`GameTitleRequest` 等）, `UserApi.kt`（`createGameTitle` / `awardGameTitle`）, `repository/UserRepository.kt`, `data/api/FlaxiaApi.kt` エンジン部（`parseApiError` の `code` 優先）, `data/api/ApiException.kt`, `GameTitleModelsTest.kt` |
| T51 | 予約投稿編集（削除 + 再作成） | T46, T37, T38 | `util/MediaTypes.kt`, `repository/PostRepository.kt`（`rescheduleScheduledPost` / `downloadAttachment`）, `data/api/FlaxiaApi.kt` エンジン部（`downloadToFile`）, `ui/scheduled/ScheduledScreen.kt` / `ScheduledViewModel.kt`, `strings_scheduled.xml`, `MediaTypesTest.kt`, `ScheduledRescheduleModelsTest.kt` |
| T52 | Integration 4 | T47–T51 | `FlaxiaPulseApp.kt`（`AuthRepository(authManager, api)` / `VaultManager(vaultRepository, recommendationRepository, authRepository)` / `multiplayerRepository`）, `ui/navigation/FlaxiaNavHost.kt`（`ScheduledViewModel.factory` の接続）, `README.md`, `AGENTS.md`, `docs/**` |
| T53 | QA / 検証 / ドキュメント最終化 | T52 | `app/src/test/**`, `docs/**`, `README.md`, `AGENTS.md`, `testDebugUnitTest` / `assembleDebug` / `assembleRelease` / `lintDebug` / エミュレータスモーク |
| T54 | レビュー / セキュリティ監査 4 | T52 | 読み取り専用（`reviewer` / `security`、T53 と並列可。`POST/PUT /api/vault/keys` の 401 非破棄、SRP 証明 / チケット / パスワード非ログ、Cookie 同期なし、ゲームローダー / SDK プロキシの許可パス・トラバーサル / エンコード拒否・上流ヘッダ非転送・16MB / 64MB 上限・リダイレクト無効・Cookie なし・合成 502・Service Worker 参照カウント・プレイヤーの Cookie 隔離を重点確認、ゲームブリッジ origin / source 検証、予約投稿再アップロードの一時ファイル削除を重点確認） |

```text
T46 ─┬─▶ T47 ─▶ T48 ─┐
     ├─▶ T49 ────────┤
     ├─▶ T50 ────────┼─▶ T52 ─┬─▶ T53
     └─▶ T51 ────────┘        └─▶ T54
T47,T49,T50,T51 ─▶ T52（T48 も完了後）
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
  - 機能固有文字列は `strings_<feature>.xml` へ。`res/values/strings.xml` と `docs/screenshots/**` は触らない

### 制約
- git commit / push は禁止（変更は作業ツリーに残し、統合担当が確認・コミットする）。
- 他の並列エージェントのファイルに触れない。共有ファイルに変更が必要なら、編集せず必要内容を報告する。
- 全面フォーマット変更や無関係なリファクタリングをしない。
- 新しい依存が必要なら追加せず、`libs.versions.toml` 追加案と理由を報告する。
- 秘密情報（Cookie、verifier、session、WebView に同期するセッション値等）をログ・UI・テスト出力に含めない。添付バイナリやアップロード URL もログ出力しない。
- プレサインドストレージへの PUT を `authedCall` でラップしない。WebView の許可リスト・Cookie クリーンアップ・`allowFileAccess=false` を維持する。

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
- **実装とレビューの並列化**: T11 / T22 / T32 / T44（テスト・ビルド）と T12 / T23 / T33 / T45（`reviewer` / `security`）を同じ統合結果に対して同時実行する。
- **デザイン並列**: 画面変更時は `designer` に UI 一貫性・アクセシビリティ・ダークテーマ・スクリーンショット更新を別軸で確認させる。
- 読み取り専用エージェントには編集禁止を明示し、出力は「結論・該当ファイル・行番号・リスク」に絞らせる。

## 検証戦略

1. **スライス単位**: 担当スライス完了時に `./gradlew testDebugUnitTest` と必要に応じて `./gradlew compileDebugKotlin`（または `assembleDebug`）でコンパイルとテストを確認する。他スライス未完了で全体がコンパイルできない場合は、その事実と依存先を報告する。
2. **統合後**: `./gradlew testDebugUnitTest assembleDebug assembleRelease` を実行し、必要なら `./gradlew lintDebug` も実行する。R8 有効のリリースビルドが通ることを確認する。テスト件数などの変動する数値はドキュメントに固定せず「JVM 単体テスト群」と記載する。バージョン上書き（`-PappVersionName` / `-PappVersionCode`）と絶対 / 相対パスの `RELEASE_KEYSTORE_PATH` での署名ビルドもローカルで検証する。
3. **エミュレータ / 実機スモーク**: タイムライン 3 タブ表示（おすすめ / フォロー中 / 全体、既定おすすめ）とおすすめのログイン / Vault 解除 / ロック中 / 未ログイン各フォールバック、4 タブボトムバー（ホーム / アーケード / 通知 / 設定）、設定タブのグループ化（`SettingsComponents`、セクション順 アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報、ログインカード / プロフィールヘッダー、Vault 状態ピル、テーマ 3 択と永続化）、予約投稿一覧導線、Vault セクション（未ログイン案内 / 状態 / 有効化（24 語フレーズ + パスワード）/ ローテーション（新フレーズ + Theia セッションインベントリ）/ パスワード・リカバリーフレーズ解除 / ロック / ログアウトでロック）、コンポーザーの下書き保存 / 下書きパネル（読み込み / 削除 / すべて削除 / 最大 20 件 / ロック中の設定案内）、予約投稿（ピッカー / 検証 / 予約投稿しました / 一覧 / 今すぐ公開 / 削除 / 編集（`EditScheduledDialog`・添付再アップロード・元投稿削除・失敗時再同期））、タイムライン導線バー + スクロール FAB + コンポーザー候補、アーケード縦スワイプフィード（ログイン中 recommended / 未ログイン shuffle、Fresh / コメント / Bookmark / 共有、先読み / 終端、件数 `formatCount`、トップバー更新アイコンなし、1 ページ目のみ引っ張って更新 best-effort）、ゲームプレイヤー（サンドボックス フォーカスモード / レガシー SWF の Ruffle / 戻る / フルスクリーン / エラーオーバーレイ / ゲームローダー・SDK プロキシ（トップレベル origin `flaxia.app`・プロキシ 200 と byte-identical SDK・Service Worker 登録 / アクティブ化・キャッシュ再生と WVFS フォールバックの両方でプレイ可能・破棄時の全 Cookie 削除 + flush と Service Worker 解除・`adb logcat -d -b crash` 空）/ ゲーム内マルチプレイ導線 + ゲームブリッジ: 未ログイン時の `MULTIPLAYER_ERROR UNAUTHENTICATED` / ルーム作成・参加・チケット・ネイティブ WS / チャット / スコア送信 / 称号作成・獲得 / `PLAYER_IDENTITY` / `REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED` / `REQUEST_FRESH`（ログイン中 `FRESH_GRANTED`、未ログイン・失敗 `FRESH_DENIED` + Toast）/ `REQUEST_COMPOSE`（未ログイン時ログイン案内（ゲームへ応答なし）、ログイン中 200 文字切り詰めプリフィル投稿ダイアログ（検証 / カウンター / `createPost` / 失敗時維持 / キャンセル非投稿 / ゲームへ応答なし・GamePlayer 内に留まる））/ 切断・破棄時のソケットクローズ・全 Cookie 削除 + flush / サードパーティ Cookie 拒否、ゲームバージョン（「バージョン」ダイアログ、最新 / `vN` 選択で `?post=<id>` / `&v=<versionId>` に再読み込み、changelog / 相対時刻 / 使用中、SWF 非表示、取得エラー無視、プロキシ `?v=` 保持）、スレッド（動画コメントパネル: 複数動画チップ / 最新 500 件 + 引っ張って更新 / 読み込み・エラー・空 / 自分表示、本文 1–100 文字 + `ss` / `m:ss` / `h:mm:ss`（0〜3 時間）+ 位置 + 色でアンカー付き返信送信 → 一覧更新、PostCard `▶ m:ss` バッジ、`VideoEmbed` インライン再生（プラットフォーム `VideoView`・初期再生なし・再生位置 ±2 秒の静的コメントオーバーレイ・250ms ポーリング）と `AudioEmbed`（`MediaPlayer`）、手動 timestamp、未ログイン案内）、添付付き投稿 / 返信（Free / Flaxia+ 上限、25MB 超チャンク）、編集 / 削除、各トグル、絵文字 / カスタムスタンプリアクション、アンケート投票、リンクプレビュー、通報（DMCA）、検索（3 タブ: 投稿 / ユーザー / ゲーム、投稿タブのクエリ空でトレンドタグ（投稿数 / 割合）と検索履歴（最大 10 件・個別削除 / 確認付き全削除 / タップ復元）、入力中 280ms デバウンスの `@` / `#` サジェストチップ（タップでユーザーはユーザータブ / タグは `#tag` 投稿検索）、`#tag` 単一トークンのタグ投稿モード（`#tag` ヘッダー / `#` のみは入力促し / 空白を含む `#` は通常検索）、検索実行時の `@name` ユーザータブ切替、結果の引っ張って更新、エラー非ブロッキング）、`PullToRefreshBox` 統一、`CountFormat` 表記、UI/API 刷新バッチの未ログイン AVD 確認結果（導線バー / FAB / 6 アクション / 区切り線なし / 共有ダイアログ / `MediaViewer` / 検索 3 タブ・トレンド・`@` `#` 候補・`#tag` モード・`@name` 切替・履歴 / プロフィール統計 / フォロー一覧シート → プロフィール遷移（`1.2k`）/ 設定グループ・テーマ保持 / アーケード `formatCount`）と、ログイン限定操作（コンポーザー候補 / 引用送信 / フォロー一覧トグル）の再検証未実施・未ログイン時ナビゲーション既知挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings）、ブックマーク / Fresh 一覧（`PullToRefreshBox`、トップバー更新アイコンなし）、プロフィール（176dp カバー + 統計カード（`formatCount`）+ `PullToRefreshBox`）、プロフィールのフォロー / フォロワー一覧シート（`ProfileFollowListSheet`、行内フォロートグル、行タップでプロフィール遷移）、プロフィール編集（ヘッダー / 表示名色 / 称号 / アバター）、通知（`PullToRefreshBox`）、設定のバックグラウンド通知トグルと権限要求（Android 13+）、通知タップで通知タブ遷移、カスタムスタンプ管理、バグ報告、Crowd 同意シート / バックグラウンド実行（同意シートは公式 Crowd スイッチ ON で自動クローズ・FGS 自動開始、OFF で停止、公式スイッチ OFF で `consent_confirmed=false`、`https://flaxia.app/?crowd_bg=minimal` の main-frame 要求に対してのみ最小ブートストラップが `shouldInterceptRequest` で返り、`flaxia.app` / `*.flaxia.app` の画像 / フォント / メディアが 204 で遮断され、`/crowd/*` / `/api/*` と外部ホストは通過し、ピン留め不整合時は `https://flaxia.app/` へフォールバックすること）/ 通知タップで設定タブ遷移、ログアウト / アカウント切替クリーンアップ（Vault ロック、Crowd 背景停止 + `background_enabled=false` / `consent_confirmed=false` + 通知 2001 キャンセル、WebView の全 Cookie / DOM ストレージ / フォームデータ削除、Coil 画像キャッシュクリア。WebView HTTP キャッシュは明示的にクリアしないことを含む）、設定タブの「Flaxia+ / 課金プラン」行、CI / 任意リリース署名（環境変数 / Gradle プロパティ設定時の署名付きビルド、未設定時 unsigned フォールバック）、バージョン上書き（`-PappVersionName` / `-PappVersionCode`）、ダーク / ライトテーマを確認する。設定タブのログイン / 新規登録はカード表示で確認する。リリースワークフロー（`.github/workflows/release.yml`）は YAML 構文、タグ / バージョン解決、署名 Secrets あり / なしの分岐、`FlaxiaPulse-<tag>.apk` のパッケージと GitHub Release の作成 / 上書きを確認する（GitHub 上での実実行は未確認）。スクリーンショットは `docs/screenshots/` に配置する（QA / designer が所有。11 ファイル: `timeline-light.png` / `timeline-dark.png` / `thread-light.png` / `profile-light.png` / `notifications-light.png` / `search-light.png` / `arcade-light.png` / `game-light.png` / `game-swf-light.png` / `settings-light.png` / `stamp-picker.png`）。
4. **競合・ブロック時の対応**:
   - 共有ファイルの変更が必要になったら、自分で編集せず `NEED MORE` / `ESCALATE` で統合担当に依頼する。
   - 他スライスとの契約不一致やビルド失敗が他スライス起因なら、`taskwrite` で該当タスクを `blocked` にし、`reason` に原因と依存先を記録する。
   - 統合担当はタスクグラフを更新し、依存関係を解消してから並列タスクを再開する。
   - 競合が起きたファイルは統合担当が一方の変更を取り込み、必要なら契約を見直してから再実行する。

### スクリーンショット一覧（`docs/screenshots/`）

- `timeline-light.png` / `timeline-dark.png`（タイムラインのライト / ダーク）
- `thread-light.png`（スレッド）
- `profile-light.png`（プロフィール）
- `notifications-light.png`（通知）
- `search-light.png`（検索）
- `arcade-light.png`（アーケード）
- `game-light.png`（ゲームプレイヤー）
- `game-swf-light.png`（レガシー SWF ゲームプレイヤー）
- `settings-light.png`（設定 / ログイン未ログイン）
- `stamp-picker.png`（カスタムスタンプピッカー）
- 旧アカウント画面 / マルチプレイ専用画面のスクリーンショットは廃止・削除済み（`settings-light.png` へ置換）。スクリーンショットは上記 11 ファイル（`docs/screenshots/`）で固定。

## アンチパターン

- 巨大な god file への追記（`FlaxiaApi.kt` へのエンドポイント追加、全機能を抱える単一リポジトリの復活）。
- 他スライスのファイル編集、並列エージェントの作業中ファイルへの越境編集。
- 共有ファイル（`FlaxiaNavHost.kt`、`FlaxiaPulseApp.kt`、`MainActivity.kt`、`AndroidManifest.xml`、`strings.xml`、`libs.versions.toml` 等）の同時編集。
- 全面フォーマット変更や無関係なリファクタリングによる差分の肥大化。
- 依存の無断追加（`libs.versions.toml` / `build.gradle.kts` の独断変更）。
- テスト・ビルド未実行のまま「完了」報告。
- 秘密情報（Cookie、PKCE verifier、session、WebView に同期するセッション値、パスワード）のログ・UI・テスト出力への露出。添付バイナリやアップロード URL のログ出力も行わない。
- WebView で任意 URL を開く、非公開投稿をゲームプレイヤーに渡す、`allowFileAccess` / `allowContentAccess` を有効にする、許可リスト外のホストをアプリ内表示する（ゲームプレイヤーは `flaxia.app` ローダー + `sandbox.flaxia.app` アセットプロキシ（許可パスのみ）、Crowd は `flaxia.app` に限定。マルチプレイはネイティブ WebSocket で行い公式アーケードへ切り替えない）。
- ゲームローダーのプロキシ範囲を広げる（`https://flaxia.app` 既定ポートへのリテラル GET `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` 以外をプロキシする、リダイレクトを追従する、16MB 本文上限 / 64 件・64MB キャッシュ上限を外す）、SDK のオリジンを書き換える、プロキシ取得にアプリのセッション Cookie を付ける、`..` / `%2e%2e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 残存 `%XX` を通す、上流の CSP / X-Frame-Options / Set-Cookie をコピーして返す、プロキシ失敗時に null を返して WebView の通常ネットワークへフォールバックさせる、または Service Worker クライアントの参照カウント管理を壊す（最初のサンドボックス WebView で登録されず / 最後の破棄で解除されず、`/game-loader/sw.js` が同一オリジンで提供されずローカルキャッシュ再生が壊れる）。
- SWF の main-frame 以外で CSP を除去する、SWF 取得クライアントにセッション CookieJar を付ける、Ruffle の `preferredRenderer` を外す（wgpu-webgl で一部端末が落ちる）。
- Crowd バックグラウンド WebView にフル SPA（`https://flaxia.app/`）を通常読み込みさせる、`isCrowdMinimalBootstrapRequest` の fail-closed 判定を緩める（`crowd_bg=minimal` 完全一致・リテラル `GET`・`https`・host `flaxia.app`・既定ポート -1 / 443・パス `/` 以外を許可する）、非 main-frame（`request.isForMainFrame` が false）の要求に最小ブートストラップを返す、`CrowdMinimalBootstrap.kt` の CSP / インライン script SHA-256 / JSON エスケープ / 静的 `console.error`（例外 / URL 詳細を出さない）を外す、背景 WebView の `flaxia.app` / `*.flaxia.app` 向け画像・フォント・メディア遮断（`/crowd/*` / `/api/*` は除外）を壊す、失敗時のフォールバック先（`https://flaxia.app/`）を失う、または上流 `@flaxia/node` 更新時にピン留めしたバージョン / 設定 / capabilities / Theia adapter pins を同期しない。
- `AppContainer.httpClient` を共有せず Coil 用に別の `OkHttpClient` を作る、認証 API 応答を HTTP ディスクキャッシュへ保存する、Coil のメモリ / ディスクキャッシュ上限を外す、ログアウト / アカウント切替時に Coil キャッシュをクリアしない（`clearImageCaches()` を省略する）、フォールバック `OkHttpClient` のタイムアウトを外す、または `FlaxiaPulseApp` の `SingletonImageLoader.Factory` 設定を迂回して画像ごとにクライアントを生成する。Compose の `remember` / `derivedStateOf` を外してページスワイプのたびに一覧全体を再コンポーズさせる。
- `CookieStore.saveFromResponse` の書き込みホスト限定（`isAllowedCookieHost`: `flaxia.app` / `*.flaxia.app`、大文字小文字無視）を迂回・緩和して外部ホスト（Coil のリンクプレビュー画像等）からの Cookie を保存する、または送信側の Domain マッチを壊す。
- プレサインドストレージ PUT を `authedCall` でラップする（ストレージ 401 でログアウトする）／prepare / commit を `authedCall` なしで呼ぶ。
- 誤った旧 Flaxia+ アップロード上限（4 件 / 25MB 固定など）を残す（正しくは Flaxia+ 32 件 / 128MB / 合計 256MB。Free 4 件 / 25MB / 合計 50MB）。
- 添付を prepare / PUT（またはチャンク PUT + finalize）/ commit の順序を守らず送信する、`attachments[].key` の代わりに `r2_key` を送る、上限・MIME をクライアントで検証しない、上限付き読み込み（`BoundedRead`）を使わない。
- Flaxia Crowd を UI から直接 Service / Notification / SharedPreferences で操作する（`CrowdBackgroundController` 経由にする）、公式同意確認なしで `background_enabled` を立てる、常駐通知の停止アクション / 開示文を省く、`foregroundServiceType` / property を Manifest から外す。
- バグ報告を公開同意・スクリーンショット公開同意なしで送信する、スクリーンショット / スタンプ / ヘッダー / アバターを 5MB 上限なしで読み込む。
- 自分の投稿を通報可能にする、著作権カテゴリで DMCA 項目を検証しない。
- 専用 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` を復活させる、またはゲームブリッジで許可タイプ以外 / opaque origin 以外のメッセージを転送する（ネイティブ WS は `GamePlayerScreen` 内の `MultiplayerSession` + `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` が担当）。WebRTC P2P を実装しようとする（リレー専用）。称号をクライアントで偽装する（ゲーム称号は `POST /api/titles/game` / `/award` のゲームスコープ API のみ、プラットフォーム既存称号のクレームは不可）。
- Vault の VK / KEK / パスワード / リカバリーフレーズ / 平文ペイロード / SRP 証明をログ・UI・テスト出力に出す、`SharedPreferences` 等へ VK を永続化する、ロック時にゼロ化しない、AAD コンテキストやワイヤー形式 `base64(iv).base64(ciphertext)` を Web 互換から外す、BIP-39 の既存ワードリストを差し替える / 有効化・ローテーションでチェックサムを省く（既存フレーズのロック解除は語数チェック + AEAD 失敗判定のみを維持）。`POST/PUT /api/vault/keys` を `authedCall` でラップする（誤パスワード 401 でログアウトする）。
- 推薦プロファイルベクトルをサーバーへ送る / ログに出す、Vault ロック解除なしでプロファイル再構築する、クライアントランキングの失敗でフィード全体をエラー表示する（サーバー順へフォールバックする）。
- 予約投稿の日時を手組み文字列で送る、厳格 ISO 8601 / 明示オフセット / 未来 / 最大 365 日先 / 妥当な暦日の検証を省く、予約投稿作成後にタイムラインを即時更新する（一覧のみ）、編集 / 再スケジュール API を捏造する。
- ゲームブリッジで許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）以外を転送する、`event.origin === 'null'` / iframe source 検証を外す、`REQUEST_COMPOSE` を未ログインで開く / 200 文字超を切り詰めない / 失敗時にダイアログを閉じる / ゲームへ応答を返す（上流 `openComposer` は void）/ スレッドへ遷移する、`REQUEST_FRESH` を未ログイン / 401 で成功扱いにする、`REQUEST_FULLSCREEN` に `FULLSCREEN_DENIED` を返す（通常は `FULLSCREEN_GRANTED`）、ネイティブ WS の URL / チケット / セッション値をログに出す、WebView にセッション Cookie を同期する、またはプレイヤーの Cookie 隔離（読み込み前 / 破棄時の `session` host-only + Domain 失効・`CookieManager.removeAllCookies` + flush・`setAcceptThirdPartyCookies(false)`・Crowd バックグラウンド有効中にグローバル `acceptCookie(false)` を行う / 無効時に復元しない）を壊す、破棄時に JS インターフェース削除・ソケット切断・WebView 破棄をしない。
- ゲームバージョン選択で SWF にバージョンボタンを出す、取得エラーをクラッシュ / エラーダイアログにする、プロキシが `?v=` クエリを落とす、`?v=` を未検証の任意値として上流 URL に渡す（パス / クエリ検証は既存の `GameLoaderProxy` に従う）。
- インラインメディア / メディアビューアで ExoPlayer を使う（`VideoEmbed` はプラットフォーム `VideoView` のみ）、自動再生 / 先頭フレームシークを行う、再生位置 ±2000ms のコメントを流れるダンマクとして実装する、最新 500 件超の履歴ページング UI を前提にする、破棄時に `stopPlayback` / `MediaPlayer.release` をしない、`MediaViewer` 以外の独自全画面画像ビューアを作る、`PostCard` のアクション行に区切り線を復活させる / 6 アクション（返信 / Fresh / Reload / Bookmark / 共有 / 引用）以外を追加する、共有で外部アプリへ直接遷移して内部ダイアログを出さない、`QuotePostDialog` を未ログインで開く / 200 文字超を送らない / `quotedPostId` を予約投稿の作成・commit・再作成で落とす、`quotedPostId` を null のとき JSON に明示的に含める（省略する）、`QuotePostDialog` 成功後にスレッドへ遷移する。`ReplyCommitRequest.media` が null のとき `media: null` を明示的に送る。
- 検索にタグ専用タブを復活させる（投稿 / ユーザー / タグ / ゲーム）、`strings_search` の `search_tab_tags` を復活させる、トレンドタグパネルを投稿タブ以外に置く、`#tag` 単一トークン以外でタグ投稿 API を使う、`@name` 検索でユーザータブへ切り替えない、`@` / `#` 候補を無制御デバウンスにする（検索 280ms / コンポーザー 250ms）、検索履歴を `flaxia_search_prefs` 以外の prefs に保存する / 10 件超を保持する / タップ復元で先頭の `#` / `@` を落とす。
- 画面上部の更新ボタン / 更新アイコン / 手動 `LinearProgressIndicator`（タイムライン、Thread 動画コメント、Saved、Scheduled、Profile、Arcade、Search）を復活させる、`PullToRefreshBox` の空 / エラー状態をスクロール不可にする、Arcade の引っ張って更新を全ページで必須にする（1 ページ目のみの best-effort）、`GamePlayerScreen` 独自の再読み込み UI を削除する、件数表示で `CountFormat.formatCount` を使わず生数値を出す（プロフィール統計 / 通知 / アーケード / 投稿アクション）。
- プロフィールで `ProfileScreen(onOpenProfile)` の配線を `FlaxiaNavHost.kt` から外す、フォロー一覧シートで未ログイン / 自分自身 / pending / エラーを処理しない、統計カードをタップ不能にする、予約投稿 / 投稿で `quotedPostId` を保持しない。
- 設定画面のセクション順（アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報）を崩す、`SettingsComponents` を迂回して画面ごとに別カード / 行実装を増やす、既存の Vault / Crowd / スティッカー / 課金プラン / サポートの機能・ダイアログを落とす、フォロー / フォロワー一覧やユーザーサジェストの公開 GET を `authedCall` でラップする（401 でセッションを破棄してしまう）。
- ログアウト / アカウント切替時に `clearAccountScopedState()` を省略する、Crowd の `background_enabled` / `consent_confirmed` を残す / 通知 2001 をキャンセルしない、WebView の Cookie / DOM ストレージ / フォームデータを残す、`clearWebViewStorage` をメインスレッド外から呼ぶ、通常の画面更新でクリーンアップを呼ぶ、または WebView HTTP キャッシュも確実に消えるとドキュメントで主張する（明示的にクリアしない）。
- リリース署名のキーストア / パスワード / エイリアス / base64 を `build.gradle.kts`、CI 定義、ドキュメント、リポジトリへ書き込む / コミットする、未設定時に署名設定を無理に作ってビルドを失敗させる（unsigned フォールバックにする）、CI ワークフローで `lintDebug` / テスト / リリースビルドを省略する、Dependabot に自動マージを設定する、リリースワークフローでタグ検証（`v` 始まり）・署名状態のサマリー / 警告・キーストア削除（`if: always()`）・既存 Release の冪等更新を省く、またはストア提出で単調増加の `versionCode` が必要なのに `GITHUB_RUN_NUMBER` の再実行同一値・タグと versionCode の対応を考慮せず固定値 / 不定値でリリースする。
- サブエージェントによる commit / push、`git add -A` でのステージング。

## 将来の選択肢

現在は軽量性とビルド速度を優先し、単一モジュール `app` 内のファイル分離で並列開発を成立させている。機能数や担当者が増え、ファイル分離では衝突コストが大きくなった場合に限り、Gradle multi-module 構成（例: `core:network`、`core:auth`、`feature:timeline`、`feature:thread` など）へ段階的に移行する余地を残す。移行時も本ドキュメントの所有権マップと契約先行の考え方をそのままモジュール境界に対応させる。
