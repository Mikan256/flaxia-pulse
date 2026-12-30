# Flaxia Pulse 実装計画書

- 対象リポジトリ: `Mikan256/flaxia-pulse`
- パッケージ名 / Application ID: `io.github.mikan256.flaxiapulse`
- アプリ名: Flaxia Pulse
- 文書ステータス: 更新（MVP M0–M3、拡張フェーズ M5、第 2 拡張フェーズ M6、第 3 拡張 M7 実装済み、M4 進行中）

## 1. 概要・背景・目的

### 概要

Flaxia Pulse は、Flaxia（<https://flaxia.app/>）が公開している REST API を利用する軽量な Android クライアントである。Kotlin と Jetpack Compose（Material 3）で実装し、単一モジュール `app` の構成とする。

### 背景

- Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）であり、旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返す。
- ネイティブアプリ向けには、システムブラウザ + PKCE + ディープリンク `flaxia://auth/callback` + `POST /api/auth/flaxia/exchange` によるセッション Cookie 取得経路が用意されている（上流 `docs/auth-redirect.md`）。
- Web アプリの全機能を再実装するのではなく、軽量な Android クライアントとして、閲覧・投稿・メディア・検索・アーケード・通知・設定・Crowd・マルチプレイなど日常的に使う機能をネイティブ UI（一部は公式 Web や WebView）で提供する需要がある。なお Flaxia Mail（E2EE Vault の解除にパスワード由来の KEK が必要）はユーザー判断でスキップし、DM は上流で削除済み、FCM による真のプッシュ通知は採用せず WorkManager のローカル通知ポーリングで代替する。Flaxia Crowd は設定画面のオプトインとフォアグラウンドサービスで参加する。M7 では Vault のロック解除と暗号化下書き、Vault 推薦プロファイル + 端末内ランキングによるおすすめタイムライン、予約投稿、本家風のアーケード縦スワイプフィード、サンドボックスゲーム起点の公式 Web マルチプレイハンドオフを追加した。

### 目的

1. Flaxia のタイムライン・スレッド・プロフィール・通知を Android ネイティブ UI で快適に閲覧できるようにする。
2. PKCE 認証とセッション Cookie 管理を安全かつ確実に実装し、本番 API に対して正しく動作させる。
3. テキスト投稿・返信・メディア添付（Flaxia+ 上限・チャンクアップロード対応）・編集 / 削除・Fresh / Reload / Bookmark・絵文字 / カスタムスタンプリアクション・アンケートという投稿操作を提供する。
4. タイムライン 3 タブ（おすすめ / フォロー中 / 全体）、Vault + 暗号化下書き、予約投稿、アーケード（本家風の全画面縦スワイプフィード）/ ゲームプレイヤー（レガシー SWF・サンドボックス・マルチプレイハンドオフ含む）、検索、ブックマーク / Fresh 一覧、リンクプレビュー、通報、バグ報告、プロフィール編集（ヘッダー・表示名色・称号）とアバター更新、設定タブ（テーマ永続化・通知・Vault・カスタムスタンプ管理）、Flaxia Crowd のバックグラウンド参加、バックグラウンドのローカル通知を提供する。
5. 依存と APK サイズを抑え、保守しやすい単一モジュール構成を維持する。

## 2. スコープ

### 2.1 MVP スコープ

| カテゴリ | 内容 |
|---|---|
| タイムライン | おすすめ / フォロー中 / 全体の 3 タブ（既定はおすすめ）。全体は `GET /api/posts`、フォロー中は `GET /api/posts?following=true`（ログイン必須）、おすすめは `GET /api/posts/recommended`（M7 で Vault 推薦プロファイル + 端末内ランキング対応）。カーソルページネーション、引っ張って更新、追加読み込み |
| スレッド | 投稿詳細と返信一覧（`GET /api/posts/:id/thread`、必要に応じて `GET /api/posts/:id`） |
| 認証 | PKCE + システムブラウザ + ディープリンク `flaxia://auth/callback` + exchange。セッション Cookie 永続化。ログアウト。 |
| 投稿 | テキスト投稿（1–200 文字）。テキスト返信（`POST /api/posts/:id/replies/commit`）。 |
| リアクション | Fresh / Reload / Bookmark のトグル（それぞれ `POST /api/posts/:id/fresh`、`/reload`、`/bookmark`） |
| プロフィール | ユーザー情報・投稿一覧（`GET /api/users/:username`、`GET /api/posts?username=`）。フォロー / フォロー解除。 |
| 通知 | 通知一覧（`GET /api/notifications`）、60 秒ポーリング、一括既読（`POST /api/notifications/read-all`） |
| 設定 / Me | 現在のユーザー情報（`GET /api/me`）、ログイン / ログアウト、テーマ表示 |

### 2.2 拡張フェーズで追加した機能（M5）

| カテゴリ | 内容 | 主な API |
|---|---|---|
| アーケード / ゲームプレイヤー | ボトムナビの「アーケード」。当時の 2 列グリッドは M7 で本家風の全画面縦スワイプフィード（`VerticalPager`、ログイン中 `recommended=true` / 未ログイン `shuffle=true`、Fresh / コメント / Bookmark / 共有）へ刷新。ゲーム投稿カードのサムネイル + 「ゲームをプレイ」から `GamePlayerScreen`（WebView）を開く | `GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`https://sandbox.flaxia.app/game-loader/player?post=<postId>` |
| メディアアップロード | 新規投稿に画像・音声・動画・ドキュメントを添付。返信に 1 件添付（`gifKey`）。プロフィールでアバター更新（≤5MB、JPEG / PNG / GIF / WebP） | `POST /api/posts/prepare` → `PUT uploadUrl` → `POST /api/posts/commit`、`POST /api/posts/:id/replies/prepare` → PUT → `POST /api/posts/:id/replies/commit`、`POST /api/users/me/avatar` |
| 投稿の編集・削除 | 自分の投稿にオーバーフローメニュー（編集 / 削除）を表示。編集は本文のみ（添付は保持）、削除は確認ダイアログ付き | `PUT /api/posts/:id {text}`、`DELETE /api/posts/:id` |
| ブックマーク / Fresh 一覧 | ログイン済みプロフィールカードから遷移する保存済み投稿画面。ブックマーク / Fresh の 2 タブ、カーソルページネーション | `GET /api/bookmarks`、`GET /api/freshs`（認証必須、`{posts, nextCursor}` camelCase） |
| 検索 | タイムライン右上の検索アイコンから遷移。投稿 / ユーザー / タグ / ゲームの 4 タブ。タグタブはカーソルページネーション | `GET /api/search/v2?q=&tab=posts\|users\|games&limit=20`、`GET /api/tags/:tag/posts?limit=&cursor=` |
| リアクション | 投稿 DTO の `reactions` を表示。PostCard にリアクションチップ + 16 種プリセット絵文字ピッカー。カスタムスタンプ画像は受信表示（第 2 拡張で送信・管理も追加） | `POST /api/posts/:id/reactions {emoji}` → `{emoji, reacted, reactions}`（トグル） |
| アンケート | PostCard 内に投票カード、結果と進捗バー、期限 / 投票済み表示。単一選択で投票・期限前は変更可 | `POST /api/polls/:pollId/vote {optionId}` → `{options, userVote}` |
| プロフィール編集 | 設定画面から遷移（`account/edit`）。表示名（≤50 文字）・自己紹介（≤200 文字）・アバター更新。保存後は `GET /api/me` で認証状態を更新（第 2 拡張でヘッダー・表示名色・称号を追加） | `PATCH /api/users/me` → `{user}`、`GET /api/me` |
| バックグラウンド通知 | WorkManager が 15 分間隔（CONNECTED）で通知を取得し、初回は最終確認時刻を初期化。新着未読があれば要約のローカル通知（チャンネル `flaxia_notifications`、ID 1001）を表示し、タップで通知タブへ遷移。Android 13 以降は `POST_NOTIFICATIONS` を要求（FCM なし） | `GET /api/notifications`（WorkManager `NotificationPollWorker`） |

### 2.2.1 第 2 拡張フェーズで追加した機能（M6）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| Flaxia+ プラン判定・上限 | `/api/me` の `user.badge_type == "flaxia_plus"` を `UploadLimits.forUser(user)` で判定。Free は最大 4 件 / 各 25MB / 合計 50MB、Flaxia+ は最大 **32** 件 / 各 128MB / 合計 256MB。返信 1 枠もプランのファイルサイズ上限に従い、アバターは全プラン 5MB 固定 | `GET /api/me`、`UploadLimits`、`MediaUploader` |
| 25MB 超チャンクアップロード | 16MB パート、最大 8 パート。`PUT uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>`（生チャンク + 元の `Content-Type`）→ `PUT uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1`（空ボディ）。25MB 以下は単一 PUT。`uploadBinary` / `uploadPart` / `finalizeChunkedUpload` は `authedCall` を通さず、ストレージ 401 でログアウトしない。読み込みは `BoundedRead`、順次実行、`IOException` / 5xx は最大 3 回リトライ、4xx 即時失敗、`UploadTooLargeException` / `UploadReadException` | `POST /api/posts/prepare` → PUT / chunk PUT + finalize → `POST /api/posts/commit`（返信も同様）、`POST /api/posts/:id/replies/prepare` |
| ゲームプレイヤー改善・レガシー SWF | SWF 投稿（`Post.swfKey` が `swf/` で始まる）は `https://flaxia.app/api/ogp-player/<postId>` を表示。Ruffle を unpkg から読み込み、main-frame レスポンスのみセッション Cookie なしの専用 OkHttp クライアントで取得して CSP ヘッダを除去（Ruffle は `preferredRenderer: 'webgl'`）。zip / HTML / wvfs は sandbox `https://sandbox.flaxia.app/game-loader/player?post=<postId>` にフォーカスモード JS を注入（ヘッダ / metrics を隠し、`#game` / iframe を全画面化、`#status` は loading / error 時のみ下部ピル）。WebView はテーマ背景・プログレス・初回ローディング・main-frame エラー / HTTP≥400 オーバーレイ（再試行 + 外部ブラウザ）、ライフサイクル pause / resume、keepScreenOn、ホスト許可リスト（`flaxia.app` / `sandbox.flaxia.app` / `*.flaxia.app`）、外部 http(s) 委譲、非 http(s) ブロック、スクロールバー / オーバースクロール / 長押し無効、全画面カスタムビュー、破棄時 destroy。`GamePlayerViewModel` が投稿メタデータでモード判定。SWF は上流アーケード一覧に含まれない。一部レガシー HTML 投稿は上流 404（クライアント側では修正不能）。M7 でサンドボックス連携マルチプレイの JS ブリッジ（`FlaxiaAndroidMultiplayer` / `MULTIPLAYER_BRIDGE_JS`）と公式 `https://flaxia.app/arcade/<postId>` への同一 WebView ハンドオフを追加 | `GET /api/posts/:id`、`https://flaxia.app/api/ogp-player/<postId>`、`https://sandbox.flaxia.app/game-loader/player?post=<postId>`、`https://flaxia.app/arcade/<postId>` |
| 設定タブ（旧アカウントを置換） | ボトムナビは ホーム / アーケード / 通知 / 設定。`SettingsRoutes.ROUTE = "settings"`、`PROFILE_EDIT_ROUTE = "account/edit"`。旧アカウント UIのファイル群は削除し、`ProfileEdit` のみ `ui/account` に残す。`AppPreferences`（`flaxia_app_prefs`）が `ThemeMode` `SYSTEM` / `LIGHT` / `DARK` を StateFlow + SharedPreferences で保持し、`MainActivity` が `FlaxiaPulseTheme(darkTheme = ...)` に即時反映（永続化）。設定画面のセクション: アカウント（ログイン / 新規登録 / プロフィールカード / プロフィールを見る / プロフィールを編集 / 保存した投稿 / ログアウト）、表示（テーマ 3 択）、通知（バックグラウンド通知トグルを通知画面から移動、`POST_NOTIFICATIONS` 権限フロー）、カスタムスタンプ管理、Flaxia Crowd、サポート（バグを報告）、アプリ情報（バージョン `BuildConfig.VERSION_NAME`、免責、AGPL-3.0、Flaxia / GitHub リンク） | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout` |
| Flaxia Crowd バックグラウンド参加 | 設定画面内 `CrowdSettingsSection` のトグルのみ（専用ルート / 画面なし）。未ログインはトグル無効 + ログイン案内。同意未確認で ON にすると全画面同意シートが公式 `https://flaxia.app/settings?category=crowd` を WebView で表示（セッション Cookie を HttpOnly で同期し破棄時に削除、許可リスト、警告文）。約 1 秒間隔で JS `document.querySelector('.settings-switch').checked` を監視し `'granted'` / `'ready'` / `'none'` を判定（granted → `consent_confirmed=true`、トグル ON 待ちならシートを閉じて FGS 開始、ready → `consent_confirmed=false`）。`CrowdBackgroundController`（`flaxia_crowd_prefs`, `EXTRA_OPEN_SETTINGS="open_settings"`, `CHANNEL_ID="flaxia_crowd"`, `NOTIFICATION_ID=2001`, `ACTION_START/STOP`, `setEnabled(): Boolean`）。`CrowdBackgroundService` は `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`、権限 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK` / `POST_NOTIFICATIONS`、低重要度常駐通知「Flaxia Crowd を実行中」+ 停止アクション、タップで MainActivity に `open_settings` extra → 設定タブ、`PARTIAL_WAKE_LOCK`、オフスクリーン WebView で公開 `https://flaxia.app/` を共有 WebView データ / localStorage で読み込み公式 SPA が `@flaxia/node` を自動起動、`setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)`、`onRenderProcessGone` でクラッシュせず `background_enabled=false` + 停止、`START_NOT_STICKY`、破棄時解放。バックグラウンド開始時に同意シート WebView を破棄し、有効中は前景同意 WebView を出さない。制約: Flaxia ログイン必須、ログイン済み実機でのランタイム FGS / 本格ノード実行は未検証、モデルダウンロード数百MB〜1GB以上、メモリ / バッテリー / 発熱、specialUse の OS / Play ポリシー | `https://flaxia.app/settings?category=crowd`、`https://flaxia.app/`、Foreground Service |
| リンクプレビュー | `GET /api/link-preview?url=`（認証、30 回/分）→ `{title, description, image, siteName, url}`。投稿には保存しない。PostCard で本文の最初の URL（`LinkText.extractFirstUrl` / `hostLabel`）について、ログイン中・非コンパクト時のみプレビューカードを表示（インメモリキャッシュ最大 100 件）。読み込み中 / 失敗 / 未ログイン / compact では非表示。クリックは外部ブラウザ、画像 URL は http(s) のみ | `GET /api/link-preview?url=` |
| 通報・DMCA | `POST /api/report`（認証）JSON `{post_id, category, dmca?}` → `{success, report_id}`。カテゴリ 11 種（`spam` / `harassment` / `inappropriate` / `misinformation` / `other` / `hate_speech` / `copyright` / `csam` / `malware` / `privacy` / `nsfw_untagged`）。`copyright` は `dmca: {work_description≤2000, reporter_email, sworn:true}` 必須。自分の投稿は不可。PostCard オーバーフローメニューの「通報」はログイン中かつ自分の投稿以外で表示。`ReportPostDialog` にカテゴリ radio・DMCA 入力・エラー / 成功表示 | `POST /api/report` |
| バグ報告 | `POST /api/bug-reports`（認証、multipart）: `feature`（`''` / `timeline` / `arcade` / `chat` / `crowd` / `account` / `other`）、`summary`（≤100、必須）、`details`（≤5000、必須）、`reproduction`（任意 ≤2000）、`language=ja`、`publicConfirmation='true'` 必須、`screenshotConsent`、`diagnosticsConsent`、`diagnostics` JSON（`appVersion`, `commit`, `os`, `browser`, `occurredAt` 各 ≤120・合計 ≤4096）、任意 `screenshot`（≤5MB、PNG / JPEG / WebP / GIF、同意必須）→ `{issueNumber, issueUrl, duplicate?}`。設定画面サポート行から `BugReportDialog`（機能ドロップダウン、カウンター、スクリーンショットピッカー / 同意、診断チェック、公開同意チェック、Issue 番号 / URL の成功画面、日本語エラーマッピング）。ログイン必須 | `POST /api/bug-reports` |
| カスタムスタンプ送信・管理 | `GET /api/stamps/all`（公開、`{stamps:[{id,name,url,user_id?,username?}]}`）、`GET /api/stamps`（自分の）、`POST /api/stamps`（multipart `file` + `name`。名前 `[A-Za-z0-9_]{1,30}`、`:name:` として保存、≤5MB JPEG / PNG / GIF / WebP、Free 5 個 / Flaxia+ 1000 個、重複 409）、`DELETE /api/stamps/:id`。リアクション一覧は `{emoji, count, reacted, stamp_url?}`。カスタムスタンプは既存のトグルに `{emoji: ":name:"}` で送信。リアクションピッカーは 16 種プリセット + 取得したカスタムスタンプ（5 分キャッシュ）を `stamp_url` 画像で表示。受信リアクションも `resolveUrl` で画像表示。設定 `StampSettingsSection` で件数 / 上限、作成ダイアログ（5MB 上限付き読み込み、名前フィルタ、プレビュー）、削除確認 | `GET /api/stamps/all`、`GET /api/stamps`、`POST /api/stamps`、`DELETE /api/stamps/:id`、`POST /api/posts/:id/reactions {emoji: ":name:"}` |
| 称号・表示名色・ヘッダー画像 | `PATCH /api/users/me`（multipart）: `display_name`（≤50）、`bio`（≤200）、`name_color`（空で解除、Flaxia+ / admin 限定、非 Plus は 403 `plus_required`、12 色パレット `#ef4444`, `#f97316`, `#f59e0b`, `#84cc16`, `#22c55e`, `#10b981`, `#14b8a6`, `#06b6d4`, `#3b82f6`, `#6366f1`, `#8b5cf6`, `#ec4899`）、`equipped_title_id`（空で解除、所有称号のみ）、`header`（≤5MB JPEG / PNG / GIF / WebP、画像サイズはサーバー側制限に従う）、`remove_header`。レスポンス `{user}` → `AuthRepository.refreshCurrentUser()`。`GET /api/titles/me` → `{titles:[{id,icon?,name,name_ja?,description,description_ja?,sort_order?,awarded_at?,equipped}], equipped_title_id}`、`PUT /api/titles/me/equipped {titleId: string\|null}`（`buildEquipTitleJson` で明示 `null`）。ProfileEdit UI はヘッダープレビュー / 選択 / 削除（5MB 上限）、Plus 限定 12 色 + デフォルト（ライブプレビュー、非 Plus はロック表示）、所有称号 radio リスト（アイコン URL / テキストフォールバック、読み込み / 再試行 / 空）、既存アバター / 表示名 / 自己紹介を維持。ProfileScreen は `headerUrl` でカバー表示。称号の獲得 / 解放は未実装（所有分の選択のみ）、`language` / `ng_words` は編集しない | `PATCH /api/users/me`、`GET /api/titles/me`、`PUT /api/titles/me/equipped` |
| マルチプレイ（サンドボックス連携） | M6 当時は専用 `MultiplayerRoutes.ROUTE="multiplayer/{postId}"` / `MultiplayerScreen` を持っていたが、M7 で専用画面 / ルート / TopAppBar アクション / `strings_multiplayer.xml` を削除。現在はサンドボックスゲームから `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`@JavascriptInterface`）または `window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` で 1 回だけ起動し、未ログインは日本語ログイン案内 AlertDialog、ログイン中はセッション Cookie を HttpOnly 同期して同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替える（Web モードは小さなバナー表示、フォーカス / SWF JS 非注入、破棄時 Cookie 削除）。公式 Web の `MultiplayerManager` がルーム / チャット / 準備 / WebRTC P2P / リレーを処理。上流のネイティブ API（`/api/multiplayer/*`、`wss://flaxia.app/api/ws/multiplayer`）は参照のみでネイティブロビー / WS ブリッジは未実装 | `https://flaxia.app/arcade/<postId>`（サンドボックス JS ブリッジ経由） |

### 2.2.2 第 3 拡張フェーズで追加した機能（M7）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| タイムライン 3 タブ + おすすめ | おすすめ / フォロー中 / 全体（`TimelineTab.RECOMMENDED` / `FOLLOWING` / `GLOBAL`、既定おすすめ）。全体は `GET /api/posts`（返信を除く）、フォロー中は `GET /api/posts?following=true`（ログイン必須、未ログインは 401 導線）、おすすめは `GET /api/posts/recommended`。おすすめはログイン済み + Vault ロック解除 + 推薦プロファイル（Vault アイテム `reco-profile-v1`、768 次元正規化ベクトル、JSON `{v:1,dim,vector,sourceCount,sourceVersion,builtAt,model:"weighted-mean-v1"}`、TTL 15 分）があるとき `GET /api/posts/recommended?limit=40&client_rank=1&include_vectors=1&cursor=...` を呼び、`posts` / `next_cursor` / `vectors`（int8 量子化 `{scale, data}` 標準 base64 × scale、`vector_meta` の dim、768 次元）/ `base_scores` を端末内ランキング（`util/RecommendationMath.kt`: `decodeEncodedVector`、正規化コサイン、base score の [0,1] クランプ、`personalWeight=0.45`、MMR `lambda=0.75`、著者ごと最大 2 件、安定タイブレーク）に使用。プロファイルベクトルは端末外へ出さない。プロファイル欠損 / 失効時は `GET /api/recommendations/profile-sources`（自分のインタラクションシグナル + Crowd 埋め込み基盤の公開投稿埋め込み）から加重平均 → L2 正規化で再構築し、暗号化して Vault に保存（Vault ロック解除中のみ）。未ログイン / Vault ロック中 / プロファイルなし / API エラー時はサーバー順のおすすめフィード（`client_rank` / `include_vectors` なし）へフォールバック。バッチキュー、ID 重複排除、世代ガード、認証 / Vault 状態遷移時のおすすめ再取得 | `GET /api/posts/recommended`、`GET /api/recommendations/profile-sources`、Vault `reco-profile-v1` |
| Vault + 暗号化下書き | `/api/vault/keys` エンベロープ（`enabled`, `salt`, `recovery_salt`, `kdf_params{alg:"PBKDF2-SHA256",iterations}`, `wrapped_vk`, `recovery_blob`, `vk_version`, `devices`）。クライアント暗号 `data/vault/VaultCrypto.kt`（純 JVM/JCA）: 手動 PBKDF2-HMAC-SHA256（UTF-8 パスワード）、AES-GCM-128、AAD コンテキスト `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1` / `flaxia.vault.itemkey.v1:<itemId>` / `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式 `base64(iv).base64(ciphertext)`（標準 base64）、salt 16 / VK 32 / IV 12 bytes、反復は導出 1..10,000,000（既定 600,000、エンベロープ検証 100,000..10,000,000）。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみ（BIP-39 ワードリスト / チェックサムなし、誤フレーズは AES-GCM 失敗で `WRONG_RECOVERY_PHRASE`）。`VaultManager` は `VaultState` StateFlow（`Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`）、VK をメモリのみに保持しロック時に `fill(0)` ゼロ化（永続化しない）。鍵状態は鍵世代カウンタと同期して更新し、ロック / ログアウト後に遅れて完了した解除は採用しない（stale unlock を破棄）。`AppContainer` が認証状態を購読し `LoggedOut` / ユーザー名変更時にロック。設定画面 `VaultSettingsSection` で状態表示、パスワード（マスク）/ リカバリーフレーズ（複数行）解除、ロック、日本語エラー（解除ダイアログは送信直後に秘密入力をクリア）。下書きは kind `post_draft`、ID は `VaultCrypto.newItemId()`（16 バイト base64url、`^[A-Za-z0-9_-]{10,40}$`）、Web 互換暗号化ペイロード `{"format":1,"kind":"post_draft","value":{"id","text","savedAt" (epoch ms),"visibility"}}`（visibility `public` / `unlisted` / `private` / `direct`、既定 `public`、未知値は `private`、`normalizeDraftVisibility`）、保存上限 20 件（`listDrafts` は壊れた / 復号不能な項目を項目単位でスキップし、`KEY_CHANGED` / `Cancellation` は伝播。復号できた全下書きを返し、UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`）。アプリからの保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは `loadDraft` がコンポーザーを開かず、日本語メッセージ（unlisted→限定公開、direct→ダイレクト、private / その他→非公開）で拒否する（削除 / すべて削除は可能）。コンポーザーに「下書きに保存」（テキストのみ、添付は保存されない注記、保存後シートを閉じる）と「下書き (N)」→ `TimelineDraftsPanel`（ロック中は設定で解除案内 → Settings、解除済みはスニペット / 時刻 / 読み込む / 削除 / すべて削除確認、x/20、空 / 読み込み / エラー）。public 下書きの読み込みは本文へ反映し添付 / 予約日時をクリア。Vault API は `GET /api/vault/keys`、`GET /api/vault/items?kind=`、`PUT /api/vault/items/:id`、`DELETE /api/vault/items/:id?vk_version=`、`DELETE /api/vault/items?kind=&vk_version=`（すべて `authedCall`、409 は `KEY_CHANGED` で再ロック、削除 404 は無視）。公式 `/api/vault/*` は auth authority へ sessionGrant でプロキシされるが、解除にはセッション Cookie + パスワード / リカバリーフレーズが必要（SRP 不要）。Vault の有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリングは未実装（Web 設定のみ） | `/api/vault/keys`、`/api/vault/items`、`/api/vault/items/:id` |
| 予約投稿 | Post DTO に `status` / `scheduled_at` を追加。`util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット）・妥当な暦日・未来・最大 365 日先を検証し UTC `.SSSZ` に正規化（上流 `scheduled-time.ts` と一致）。コンポーザーの「予約投稿」FilterChip + 2 段階 Material 3 `DatePickerDialog` / `TimePicker`、選択済みチップに整形日時（`formatScheduledDateTime`）と解除。テキストのみは `POST /api/posts/commit {text, scheduledAt}`（postId なし）、添付付きは prepare → PUT（チャンク対応）→ `POST /api/posts/commit {postId, text, attachments, scheduledAt}`（`PostRepository.createScheduledPost` / `commitPost(..., scheduledAt)`）。サーバーが `status=scheduled` を設定。送信後メッセージ「予約投稿しました」、タイムラインは即時更新しない。一覧 `GET /api/posts/scheduled` → `{posts}`（`scheduled_at` 昇順）、今すぐ公開 `POST /api/posts/:id/publish-now` → `{post}`、削除 `DELETE /api/posts/:id`。編集は 400、再スケジュール API なし。Timeline TopAppBar の DateRange アクション（ログイン中）と設定アカウント行「予約投稿」から `ScheduledRoutes.ROUTE="scheduled"` へ遷移。`ScheduledScreen` / `ScheduledViewModel` は push 遷移、ログイン案内、読み込み / エラー / 空、予約中チップ + 予約日時 + 作者 + 本文 + 添付プレビューのカード、今すぐ公開、確認付き削除、投稿ごと pending、メッセージ。取得と公開 / 削除後の状態更新には世代 / ユーザーガードを適用し、古い応答を無視する | `GET /api/posts/scheduled`、`POST /api/posts/commit`、`POST /api/posts/:id/publish-now`、`DELETE /api/posts/:id` |
| アーケード本家風刷新 | 全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。全画面サムネイル + グラデーションスクリム、中央プレイボタン / ページタップ → GamePlayer、右側フローティングアクションレール Fresh（rose アクティブ / 件数）/ コメント（reply アイコン + 件数 → スレッド）/ Bookmark（アクティブ / 件数）/ 共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザ）、左下タイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前の先読みページネーション、読み込み中 / 終端表示、更新、Snackbar、空 / エラー / 読み込み。ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset`（`GameApi.getGames(recommended=...)` / `GameRepository`）。`ArcadeViewModel(gameRepository, postRepository, authRepository)` が Fresh / Bookmark を `PostRepository` 経由でトグル（ログイン案内、pending ガード、世代レースガード、認証遷移時の世代更新）。実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。文字列 `arcade_play` / `arcade_tap_to_play` / `arcade_swipe_hint` / `arcade_share` / `arcade_content_*` | `GET /api/games?recommended=true&limit=20&offset=...`、`GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`POST /api/posts/:id/fresh`、`POST /api/posts/:id/bookmark` |
| マルチプレイ UI 削除 + サンドボックスハンドオフ | 専用 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` と GamePlayerScreen TopAppBar の「マルチプレイ」ボタンを削除（`multiplayer/{postId}` ルートも削除）。`GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` に `@JavascriptInterface` の `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`WebView.post` でメインスレッド）と注入 `MULTIPLAYER_BRIDGE_JS`（`window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` を監視）を追加。1 ページ読み込みにつき 1 回のみ発火し、1 回フラグは `onPageStarted`（ページ読み込みごと）とログイン案内ダイアログを閉じたときにリセットする。非 Web モード（サンドボックス / SWF）でも読み込み前に WebView CookieManager の `flaxia.app` 向け stale `session` Cookie を削除する（プロセス終了時の漏えい対策）。未ログインは AlertDialog で日本語ログイン案内（設定タブのアカウント）+ 閉じる。ログイン中 + セッション Cookie ありは `CookieStore.sessionCookieValue()` を `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` で CookieManager に同期（flush、値はログに出さない）し、同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替え。公式 Web の `MultiplayerManager` がルーム / チャット / 準備 / WebRTC P2P / リレーを処理。Web モードは小さなバナー「公式 Web のマルチプレイ画面」を表示し、フォーカス / SWF JS は注入しない。破棄時に `session=; Max-Age=0; ...` で Cookie 削除 + flush + WebView destroy。既存の許可リスト / プログレス / エラー / ライフサイクル / BackHandler を維持。ネイティブ WS / ロビーは未実装、上流 `/api/multiplayer/*` と `wss` は参照のみ | サンドボックス JS ブリッジ → `https://flaxia.app/arcade/<postId>` |


### 2.3 非スコープ / 制約（未実装）

- **Flaxia Mail**: E2EE Vault の解除にパスワード由来の KEK が必要なため、ユーザー判断でスキップ（未実装）。
- **Vault の高度な管理 / 制約**: Vault の有効化 / プロビジョニング、鍵ローテーション、リカバリーフレーズ生成、デバイス鍵、QR ペアリングは未実装（公式 Web 設定のみ）。アプリは既存 `/api/vault/keys` エンベロープでのロック解除、暗号化下書き（`post_draft`、保存上限 20 件・アプリからの保存は visibility `public` 固定、非 public の下書きは読み込み拒否・削除は可）、推薦プロファイル（`recommendation_profile` / `reco-profile-v1`）の読み書きのみ。VK はメモリ内のみで永続化しない（鍵状態は鍵世代カウンタと同期し、ロック / ログアウト後の遅延解除は破棄）。公式 `/api/vault/*` は auth authority へ sessionGrant でプロキシされるが、解除にはセッション Cookie に加えてパスワード / リカバリーフレーズによるローカル KEK 導出が必要（SRP 不要）。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみで、BIP-39 ワードリスト / チェックサム検証は行わない。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager の 15 分間隔ポーリングで代替。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しており、将来追加する余地はある。
- **ネイティブのマルチプレイ WS / ロビー**: 未実装。サンドボックスゲームの JS ブリッジから公式 Web の `https://flaxia.app/arcade/<postId>` へハンドオフする方式で、専用画面 / ルートは持たない。ログイン必須、P2P / WebRTC 通信量が発生する場合がある。上流 `/api/multiplayer/*` と `wss` は参照のみ。
- **おすすめ / 推薦プロファイルの制約**: プロファイル再構築は Vault ロック解除中のみ可能。再構築プロファイルは 768 次元を必須として不一致を破棄する。プロファイル欠損 / 失効時は `GET /api/recommendations/profile-sources` から再構築し、取得失敗時は保存済みプロファイルへフォールバック、保存もなければサーバー順フィード。未ログイン / Vault ロック中 / API エラー時はクライアントランキングを使用しない。プロファイルベクトルは端末外へ出さない。
- **予約投稿の制約**: 予約投稿の編集はサーバーが 400 で拒否し、再スケジュール用エンドポイントはない。日時は厳格な ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先のみ（`util/ScheduledTime.kt`）。
- **ログイン済み実行フローの未検証**: Vault 解除（パスワード / リカバリーフレーズ）と下書き、おすすめクライアントランキング、予約投稿の作成 / 公開 / 削除、サンドボックス連携マルチプレイのログイン済みハンドオフは、ログイン済み実機でのランタイム検証が未実施。
- **称号の獲得 / 解放**: 未実装（所有済み称号の選択・装備のみ）。`language` / `ng_words` は編集しない。課金 / 管理画面 / Flaxia Mail は対象外。Vault はロック解除・下書き・推薦プロファイルのみで、有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリングは対象外。
- **Flaxia Crowd の制約**: 公式 Crowd 設定ページがログイン必須のため Flaxia ログインが必要。ログイン済み実機でのランタイム FGS / 本格的なノード実行は未検証。モデルダウンロードは数百MB〜1GB 以上になり、通信・メモリ・バッテリー・発熱を消費する。フォアグラウンドサービス `specialUse` は OS / Play ポリシーの影響を受ける場合がある。
- **レガシー SWF / ゲームプレイヤー**: SWF は `https://flaxia.app/api/ogp-player/<postId>` の Ruffle を unpkg から読み込むため外部ネットワークと上流ページ構造に依存する。CSP は main-frame のみ Cookie なしクライアントで除去する（QWOP で動作確認済み）。zip / HTML / wvfs は `sandbox.flaxia.app` のローダーに依存し、上流の一部レガシー HTML 投稿は 404 を返す（サンドボックスのエラーピル表示、クライアント側では修正不能）。SWF 投稿は上流の `/api/games` に出ない。ゲームプレイヤーは公開ゲーム投稿の `postId` のみを渡し、非公開投稿を読み込まない。
- **リンクプレビュー / 通報 / バグ報告**: プレビューは認証必須（30 回/分）で投稿に保存されず、本文の最初の URL のみ・未ログイン / コンパクト / 失敗時は非表示。通報は自分の投稿不可、著作権は DMCA 必須。バグ報告は公開同意必須で公開 Issue が作成される場合があり、スクリーンショットは 5MB 以下 + 公開同意、診断情報はチェック時のみ。
- **カスタムスタンプ**: 名前は `[A-Za-z0-9_]{1,30}`、画像は 5MB 以下の JPEG / PNG / GIF / WebP。Free 5 個 / Flaxia+ 1000 個。重複は 409。
- **メディアアップロード**: 投稿上限は Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB。返信は 1 件枠でファイルサイズ上限はプランに従う。アバターは全プラン 5MB。25MB 超は 16MB パート・最大 8 のチャンク + finalize。プレサインドストレージ PUT は `authedCall` を経由しない（ストレージ 401 でセッションを破棄しない）。
- **投稿編集**: 本文のみで添付は変更不可（保持）。リアクションはプリセット 16 種 + カスタムスタンプ、アンケートは単一選択投票のみ。引用投稿の作成は未実装。
- **オフラインキャッシュ・ミューテーションキュー**: 持たない。失敗時はエラー表示とリトライで対応。
- **その他**: 複数選択アンケート、引用投稿の作成、iOS / デスクトップ対応、ウィジェット、共有シート対応、課金、Vault の高度な管理、管理画面、予約投稿の編集 / 再スケジュール。

## 3. 想定ユーザー体験と画面一覧

### 3.1 想定ユーザー体験

- **未ログイン時**: 起動するとタイムラインの「おすすめ」タブ（サーバー順フィード）が表示される。タイムラインは おすすめ / フォロー中 / 全体 の 3 タブ。ボトムナビはホーム / アーケード / 通知 / 設定の 4 タブ。フォロー中タブや Fresh / Reload / Bookmark、リアクション、投票、通知、フォロー操作、編集 / 削除、下書き、予約投稿を選ぶと設定タブ（アカウントセクション）へ誘導される。閲覧・検索・アーケード（未ログインは shuffle フィード）はそのまま可能。設定タブからシステムブラウザでログイン / 新規登録できる。アーケード / ゲームプレイヤーのサンドボックス連携マルチプレイは、未ログイン時に日本語のログイン案内ダイアログを表示する（ログインは設定タブから）。
- **ログイン時**: システムブラウザで認証を済ませてアプリに戻ると、タイムラインまたは設定タブに復帰する。投稿（添付含む、Flaxia+ 上限とチャンクアップロード対応）・予約投稿（コンポーザーのチップ / 日付・時刻ピッカー）・返信（添付含む）・各トグル・絵文字 / カスタムスタンプリアクション・アンケート投票・フォロー・プロフィール編集（ヘッダー / 表示名色 / 称号 / アバター）・ブックマーク / Fresh 一覧・予約投稿一覧・通知確認・リンクプレビュー・通報・バグ報告・カスタムスタンプ管理・Flaxia Crowd 参加・Vault のロック解除（設定タブの Vault セクション、パスワード / リカバリーフレーズ）と暗号化下書き（保存上限 20 件、visibility `public` 固定保存 / 非 public は読み込み拒否）が行える。Vault をロック解除すると、おすすめタブは Vault の推薦プロファイル + 端末内ランキングを使い、下書きをコンポーザーから読み書きできる。Vault はログアウト / ユーザー名変更で自動ロックされる。
- **日常操作**: タイムライン（おすすめ / フォロー中 / 全体）から投稿をタップしてスレッドを開き、返信を読む / 書く。検索アイコンから投稿 / ユーザー / タグ / ゲームを検索する。アーケードの全画面縦スワイプフィードからゲームを選んで WebView でプレイし（SWF は ogp-player、それ以外はサンドボックス）、サンドボックスゲーム内のマルチプレイ導線（JS ブリッジ）から同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へハンドオフする。タイムライン TopAppBar / 設定の「予約投稿」から予約投稿一覧を開き、今すぐ公開・削除できる。通知は画面表示中は 60 秒間隔で更新され、設定タブでバックグラウンド通知を有効にすると 15 分間隔のローカル通知で新着を知らせる。設定タブでテーマを即時に切り替え、Vault をロック解除し、Crowd をオプトインしてバックグラウンド実行できる。

### 3.2 画面一覧

| 画面 | 目的 | 主な操作 | 主な API | 想定ファイル |
|---|---|---|---|---|
| タイムライン（Timeline） | おすすめ / フォロー中 / 全体の閲覧（既定おすすめ） | 3 タブ切替、更新、追加読み込み、おすすめの端末内ランキング（ログイン + Vault 解除 + 推薦プロファイル）とサーバー順フォールバック、各トグル、リアクション、投票、編集 / 削除、通報、リンクプレビュー、投稿タップ、FAB で新規投稿、TopAppBar の予約投稿導線（ログイン中）、検索アイコンから検索 | `GET /api/posts/recommended`（`client_rank=1&include_vectors=1`）、`GET /api/recommendations/profile-sources`、`GET /api/posts`、`GET /api/posts?following=true`、各トグル、`reactions`、`vote`、`PUT/DELETE /api/posts/:id`、`/api/link-preview`、`/api/report` | `ui/timeline/TimelineScreen.kt`、`TimelineViewModel.kt`、`TimelineRoutes.kt`、`TimelineDraftsPanel.kt` |
| スレッド（Thread） | 投稿詳細と返信一覧 | 返信一覧の閲覧、テキスト + 添付 1 件の返信、各トグル、リアクション、投票、編集 / 削除、通報、リンクプレビュー、引用 / 返信先表示 | `GET /api/posts/:id/thread`、`GET /api/posts/:id`、返信 prepare / PUT / chunk / commit、各トグル | `ui/thread/ThreadScreen.kt`、`ThreadViewModel.kt`、`ThreadRoutes.kt` |
| 投稿作成（Composer） | 新規テキスト + 添付投稿 / 予約投稿 / Vault 下書き | テキスト入力（≤200 文字、カウンター表示）、ファイル添付（Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB）、「予約投稿」FilterChip + 2 段階 Date/Time ピッカー、送信、結果通知、「下書きに保存」（テキストのみ / 添付は保存されない注記 / visibility `public` 固定 / 保存上限 20 件）、「下書き (N)」→ `TimelineDraftsPanel`（ロック中は設定案内、解除済みは読み込む / 削除 / すべて削除。非 public の下書きは読み込み拒否） | `POST /api/posts`、`POST /api/posts/prepare` → PUT / チャンク PUT + finalize → `POST /api/posts/commit`（`scheduledAt` 任意）、`POST /api/posts/commit {text, scheduledAt}`（テキストのみ）、Vault `POST/GET/DELETE /api/vault/items` | `ui/timeline/TimelineScreen.kt`（ComposerSheet）、`TimelineDraftsPanel.kt`、`TimelineViewModel.kt` |
| 予約投稿（Scheduled） | 予約投稿の一覧・今すぐ公開・削除 | 予約中チップ + 予約日時 + 作者 + 本文 + 添付プレビューのカード、今すぐ公開、確認付き削除、投稿ごと pending、ログイン案内、読み込み / エラー / 空表示 | `GET /api/posts/scheduled`、`POST /api/posts/:id/publish-now`、`DELETE /api/posts/:id` | `ui/scheduled/ScheduledScreen.kt`、`ScheduledViewModel.kt`、`ScheduledRoutes.kt` |
| 返信作成（Reply） | スレッドへのテキスト / 添付返信 | テキスト入力（≤200 文字）、添付 1 件（`gifKey`、プランのファイル上限）、返信送信、結果通知 | `POST /api/posts/:id/replies/prepare` → PUT / chunk + finalize → `POST /api/posts/:id/replies/commit` | `ui/thread/ThreadScreen.kt`（返信入力）、`ThreadViewModel.kt` |
| プロフィール（Profile） | ユーザー情報と投稿一覧 | ヘッダーカバー表示、フォロー / フォロー解除、投稿一覧の閲覧と追加読み込み、スレッドへ遷移、リアクション / 投票 / 編集 / 削除 / 通報 / プレビュー / ゲーム | `GET /api/users/:username`、`GET /api/posts?username=`、follow / unfollow | `ui/profile/ProfileScreen.kt`、`ProfileViewModel.kt`、`ProfileRoutes.kt` |
| プロフィール編集（ProfileEdit） | 自分のプロフィール編集 | ヘッダー画像の選択 / 削除（≤5MB）、アバター更新（≤5MB）、表示名（≤50）・自己紹介（≤200）、Flaxia+ 限定 12 色 + デフォルトのライブプレビュー、所有称号の radio 選択、保存 | `PATCH /api/users/me`（multipart）、`POST /api/users/me/avatar`、`GET /api/titles/me`、`PUT /api/titles/me/equipped`（単独 API も実装）、`GET /api/me` | `ui/account/ProfileEditScreen.kt`、`ProfileEditViewModel.kt` |
| 通知（Notifications） | 通知一覧と未読数 | 一覧更新、通知タップで関連スレッドへ遷移、すべて既読（バックグラウンド通知トグルは設定画面へ移動） | `GET /api/notifications`、`POST /api/notifications/read-all` | `ui/notifications/NotificationsScreen.kt`、`NotificationsViewModel.kt`、`NotificationsRoutes.kt` |
| 設定 / ログイン（Settings） | 認証・予約投稿導線・テーマ・通知・Vault・スタンプ・Crowd・サポート・アプリ情報 | 未ログイン時のログイン / 新規登録、ログイン済みのプロフィールカード / プロフィールを見る / 編集 / 保存した投稿 / 予約投稿 / ログアウト、テーマ 3 択、バックグラウンド通知トグル + 権限要求、Vault セクション（状態表示 / パスワード・リカバリーフレーズ解除ダイアログ（送信直後に秘密入力をクリア）/ ロック / 未ログイン案内 / 日本語エラー）、カスタムスタンプ管理、Crowd トグル + 同意シート、バグを報告、バージョン / ライセンス / リンク表示 | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout`、`GET/PUT/DELETE /api/vault/*`、通知は WorkManager、Crowd は公式設定 WebView | `ui/settings/SettingsScreen.kt`、`SettingsViewModel.kt`、`SettingsRoutes.kt`、`BugReportDialog.kt`、`StampSettingsSection.kt`、`VaultSettingsSection.kt`、`ui/crowd/CrowdSettingsSection.kt` |
| アーケード（Arcade） | 本家風の全画面縦スワイプゲームフィード | `VerticalPager` で 1 ページ 1 ゲーム、全画面サムネイル + スクリム、中央プレイボタン / ページタップ → GamePlayer、右側レール Fresh / コメント（スレッド）/ Bookmark / 共有（外部ブラウザ）、左下タイトル / 作成者（プロフィールへ）/ 相対時刻 / タイプチップ、スワイプヒント、末尾手前先読み、読み込み中 / 終端、更新、Snackbar、空 / エラー / 読み込み | ログイン中 `GET /api/games?recommended=true&limit=20&offset=...`、未ログイン `GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`POST /api/posts/:id/fresh` / `bookmark` | `ui/arcade/ArcadeScreen.kt`、`ArcadeViewModel.kt`、`ArcadeRoutes.kt` |
| ゲームプレイヤー（GamePlayer） | WebView でゲームをプレイ + サンドボックス連携マルチプレイ | 投稿メタデータから SWF / サンドボックスを判定、読み込み / エラー / 再試行 / 外部ブラウザ、戻る / 履歴戻る、コメント（スレッド）へ遷移、フルスクリーン表示、フォーカスモード / SWF ビューポート調整。サンドボックスの JS ブリッジ（`FlaxiaAndroidMultiplayer.connect` / `window.message` の `MULTIPLAYER_CONNECT`、1 ページ 1 回）でマルチプレイ起動: 未ログインはログイン案内ダイアログ、ログイン中はセッション Cookie を HttpOnly 同期して同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替え（Web モードバナー、フォーカス / SWF JS 非注入、破棄時 Cookie 削除） | `GET /api/posts/:id`、`https://flaxia.app/api/ogp-player/<postId>`、`https://sandbox.flaxia.app/game-loader/player?post=<postId>`、`https://flaxia.app/arcade/<postId>` | `ui/arcade/GamePlayerScreen.kt`、`GamePlayerViewModel.kt` |
| 検索（Search） | 投稿 / ユーザー / タグ / ゲーム検索 | キーワード入力、4 タブ切替、結果からの遷移、タグ投稿の追加読み込み、リアクション / 投票 / 編集 / 削除 / 通報 / プレビュー | `GET /api/search/v2`、`GET /api/tags/:tag/posts` | `ui/search/SearchScreen.kt`、`SearchViewModel.kt`、`SearchRoutes.kt` |
| 保存した投稿（Saved） | ブックマーク / Fresh の一覧 | タブ切替、更新、追加読み込み、各投稿操作（リアクション / 投票 / 編集 / 削除 / プレイ / 通報 / プレビュー） | `GET /api/bookmarks`、`GET /api/freshs` | `ui/saved/SavedScreen.kt`、`SavedViewModel.kt`、`SavedRoutes.kt` |

## 4. システム構成

### 4.1 モジュール構成

単一モジュール `app` とし、過剰なレイヤー分割や DI フレームワークは導入しない。Application クラス（`FlaxiaPulseApp.kt`）の `AppContainer` で依存を組み立て、Activity / ViewModel から利用する。機能スライスごとにファイルを分離し、並列開発しやすい構成を維持する（[PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md)）。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
├── FlaxiaPulseApp.kt              # Application + AppContainer（統合担当。recommendationRepository / vaultRepository / vaultManager を保持し、ログアウト / ユーザー名変更で Vault をロック）
├── MainActivity.kt                # 単一 Activity。Compose ルート、テーマ購読、ディープリンク / 通知タップ / Crowd 通知タップ受信
├── crowd/
│   ├── CrowdBackgroundController.kt # 設定永続化、通知チャンネル、PendingIntent、FGS 開始 / 停止
│   └── CrowdBackgroundService.kt    # specialUse FGS、常駐通知、WakeLock、オフスクリーン WebView、ライフサイクル
├── data/
│   ├── api/
│   │   ├── FlaxiaApi.kt            # OkHttp ベースの HTTP エンジン（Call.await、execute/get/post/put/patch/delete）
│   │   ├── Json.kt                 # FlaxiaJson 設定と共有シリアライザ（HashtagsSerializer 含む）
│   │   ├── ApiException.kt         # HTTP エラー・ネットワークエラーの型付き表現、toUserMessage
│   │   ├── PostModels.kt           # Post（status / scheduled_at 含む）/ Attachment / ReactionSummary / Poll / 作成・返信・トグル・アップロード・編集・予約投稿 DTO / ScheduledPostsResponse
│   │   ├── UserModels.kt           # User / Title / MyTitlesResponse / EquippedTitleResponse / ProfileUpdateRequest / UploadableFile / 更新・アバター DTO
│   │   ├── NotificationModels.kt   # Notification / NotificationActor / NotificationList
│   │   ├── AuthModels.kt           # ExchangeRequest / Response
│   │   ├── GameModels.kt           # ArcadeGame / ArcadeGamePage（camelCase）
│   │   ├── SearchModels.kt         # SearchResponse / TagPostsPage
│   │   ├── ExtrasModels.kt         # LinkPreview / DmcaInfo / ReportRequest / ReportResponse / ReportCategories / Stamp / StampsResponse / BugReportInput / BugReportResponse
│   │   ├── RecommendationModels.kt # EncodedVector / VectorMeta / RecommendedPostsResponse / RecommendationProfile / ProfileSource / ProfileSourcesResponse
│   │   ├── VaultModels.kt          # VaultKdfParams / VaultDevice / VaultKeysResponse / VaultItem / VaultItemsResponse / SaveVaultItemRequest / VaultItemCiphertext
│   │   ├── AuthApi.kt              # FlaxiaApi 拡張: exchange / me / logout
│   │   ├── PostApi.kt              # FlaxiaApi 拡張: getPosts / getPost / getThread / create* / toggle* / prepare / uploadBinary / uploadPart / finalizeChunkedUpload / commit / update / delete / bookmarks / freshs / reactions / vote
│   │   ├── UserApi.kt              # FlaxiaApi 拡張: getUser / follow / unfollow / updateProfile / uploadAvatar / getMyTitles / buildEquipTitleJson / equipTitle / updateProfileMultipart
│   │   ├── NotificationApi.kt      # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
│   │   ├── GameApi.kt              # FlaxiaApi 拡張: getGames
│   │   ├── SearchApi.kt            # FlaxiaApi 拡張: searchV2 / getTagPosts
│   │   ├── ExtrasApi.kt            # FlaxiaApi 拡張: getLinkPreview / reportPost / submitBugReport / getAllStamps / getMyStamps / createStamp / deleteStamp
│   │   ├── RecommendationApi.kt    # FlaxiaApi 拡張: getRecommendedPosts（client_rank / include_vectors）/ getRecommendationProfileSources
│   │   └── VaultApi.kt             # FlaxiaApi 拡張: getVaultKeys / getVaultItems / putVaultItem / deleteVaultItem / deleteVaultItemsByKind
│   ├── auth/
│   │   ├── Pkce.kt                 # code_verifier / code_challenge (S256) / state 生成
│   │   ├── AuthState.kt            # 認証状態（Loading / LoggedOut / LoggedIn）
│   │   ├── CookieStore.kt          # OkHttp CookieJar（アプリ専用領域へ永続化、sessionCookieValue）
│   │   └── AuthManager.kt          # セッション管理・認証状態・401 処理・PKCE 一時値・refreshCurrentUser
│   ├── preferences/
│   │   └── AppPreferences.kt       # ThemeMode（SYSTEM / LIGHT / DARK）の StateFlow + SharedPreferences（flaxia_app_prefs）
│   ├── vault/
│   │   ├── VaultCrypto.kt          # 純 JVM/JCA: PBKDF2-HMAC-SHA256 / AES-GCM / AAD コンテキスト / newItemId / リカバリーフレーズ正規化
│   │   └── VaultManager.kt         # VaultState StateFlow / VK メモリ保持・fill(0) ゼロ化 / 下書き CRUD / 推薦プロファイル TTL・再構築・暗号化保存
│   └── repository/
│       ├── AuthCall.kt             # authedCall(authManager)（sessionVersion / stale-401 ガード）
│       ├── AuthRepository.kt       # 認証フロー、exchange、logout、me、refreshCurrentUser、状態管理
│       ├── PostRepository.kt       # タイムライン、スレッド、投稿、返信、トグル、アップロード、編集 / 削除、保存一覧、リアクション、投票
│       ├── UserRepository.kt       # プロフィール、ユーザー投稿、フォロー、プロフィール更新（multipart）、アバター、称号
│       ├── NotificationRepository.kt # 通知一覧、既読化
│       ├── GameRepository.kt       # アーケードゲーム一覧
│       ├── SearchRepository.kt     # 検索 v2、タグ投稿一覧
│       ├── ExtrasRepository.kt     # リンクプレビュー、通報、バグ報告、スタンプ
│       ├── RecommendationRepository.kt # おすすめ投稿（任意認証）/ プロファイルソース（authedCall）
│       ├── VaultRepository.kt      # /api/vault/*（authedCall、削除 404 無視）
│       └── MediaUploader.kt        # 上限付き読み込み、単一 / チャンク PUT、finalize、リトライ、UploadTooLargeException / UploadReadException
├── ui/
│   ├── theme/                      # Color.kt / Theme.kt（darkTheme 引数）/ Type.kt
│   ├── navigation/FlaxiaNavHost.kt # NavHost + 4 タブボトムバー（ホーム / アーケード / 通知 / 設定）（統合担当）
│   ├── components/                 # Common.kt、PostCard.kt（編集 / 削除 / 通報メニュー、リアクション、投票、ゲームサムネイル）、PostExtras.kt（リンクプレビュー、通報ダイアログ、スタンプピッカー、キャッシュ）
│   ├── timeline/                   # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt / TimelineDraftsPanel.kt（3 タブ・下書き・予約投稿コンポーザー）
│   ├── scheduled/                  # ScheduledScreen.kt / ScheduledViewModel.kt / ScheduledRoutes.kt（予約投稿一覧・今すぐ公開・削除）
│   ├── thread/                     # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt
│   ├── profile/                    # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt
│   ├── notifications/              # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt
│   ├── account/                    # ProfileEditScreen.kt / ProfileEditViewModel.kt（ProfileEdit のみ。旧 Account 類は削除）
│   ├── settings/                   # SettingsScreen.kt / SettingsViewModel.kt / SettingsRoutes.kt / BugReportDialog.kt / StampSettingsSection.kt / VaultSettingsSection.kt
│   ├── crowd/                      # CrowdSettingsSection.kt（設定内 Crowd トグル + 同意シート）
│   ├── arcade/                     # ArcadeScreen.kt（VerticalPager 縦スワイプフィード）/ ArcadeViewModel.kt（recommended / shuffle、Fresh / Bookmark）/ ArcadeRoutes.kt / GamePlayerScreen.kt（4 引数、JS ブリッジ + 公式 Web ハンドオフ）/ GamePlayerViewModel.kt（SWF / フォーカス）
│   ├── search/                     # SearchScreen.kt / SearchViewModel.kt / SearchRoutes.kt
│   └── saved/                      # SavedScreen.kt / SavedViewModel.kt / SavedRoutes.kt
├── util/
│   ├── MediaUrls.kt                # 添付・アバター・ヘッダー・サムネイル・画像 URL 生成と resolveUrl
│   ├── PostText.kt                 # 投稿 / 返信テキストの検証（1–200 文字）、ハッシュタグ抽出
│   ├── BoundedRead.kt              # InputStream.readBytesBounded(maxBytes) による上限付き読み込み
│   ├── LinkText.kt                 # 本文から最初の URL 抽出、ホスト表示
│   ├── NameColors.kt               # 12 色パレット、表示名色正規化
│   ├── UploadLimits.kt             # Free / Plus 上限、チャンク定数、forUser
│   ├── RecommendationMath.kt       # 量子化ベクトルデコード / 正規化コサイン / 推薦プロファイル / ランキング
│   ├── ScheduledTime.kt            # 予約日時の検証・整形（ISO 8601 / UTC .SSSZ）
│   └── TimeFormat.kt               # ISO 8601 日時の表示整形
└── work/
    ├── NotificationPollScheduler.kt # WorkManager 周期実行の登録 / 解除、通知チャンネル、有効化・最終確認時刻の保存
    └── NotificationPollWorker.kt   # 15 分間隔で通知を取得し、新着未読の要約ローカル通知を投稿

app/src/main/res/values/
├── strings.xml（共通）, strings_components.xml
├── strings_timeline.xml, strings_thread.xml, strings_profile.xml, strings_notifications.xml,
├── strings_account.xml（ProfileEdit + 設定画面の共通アカウント文言）, strings_scheduled.xml,
├── strings_arcade.xml, strings_search.xml, strings_saved.xml, strings_settings.xml,
├── strings_vault.xml, strings_crowd.xml,
└── strings_extras_settings.xml（カスタムスタンプ管理・バグ報告）

app/src/main/res/drawable/
└── ic_*.xml（ic_arcade / ic_attach / ic_stat_notification / ic_reply / ic_bookmark / ic_bookmark_filled / ic_favorite / ic_favorite_filled / ic_repeat 等）

app/src/test/java/io/github/mikan256/flaxiapulse/
├── data/api/                  # ApiModelsTest / PostExpansionModelsTest / ExtrasModelsTest / GameModelsTest / SearchModelsTest / UserProfileModelsTest / UserTitlesModelsTest / RecommendationModelsTest / ScheduledPostModelsTest
├── data/auth/                 # PkceTest / AuthCallbackTest
├── data/vault/                # VaultCryptoTest / VaultManagerDraftTest / VaultManagerRecommendationTest
├── data/repository/           # MediaUploaderTest
└── util/                      # MediaUrlsTest / MediaUrlsResolveTest / PostTextTest / TimeFormatTest / BoundedReadTest / LinkTextTest / NameColorsTest / UploadLimitsTest / RecommendationMathTest / ScheduledTimeTest
```

### 4.2 レイヤーと責務

| レイヤー | 責務 | 使用技術 |
|---|---|---|
| `data/api` | HTTP 通信、JSON シリアライズ / デシリアライズ、エラー変換、`User-Agent` 付与、Cookie 自動付与、生バイナリの PUT / POST、multipart、チャンククエリ。domain 別の DTO と `FlaxiaApi` 拡張 API を分離 | OkHttp 5.5.1、kotlinx.serialization 1.13.0 |
| `data/auth` | PKCE パラメータ生成、state 検証、Cookie の永続化、認証状態（StateFlow）、セッション管理（`AuthManager`）、WebView 用 `sessionCookieValue()` | OkHttp `CookieJar`、`SharedPreferences`（MODE_PRIVATE） |
| `data/preferences` | テーマ設定（`ThemeMode`）の永続化と StateFlow 公開 | `SharedPreferences`（`flaxia_app_prefs`） |
| `data/vault` | Vault 鍵導出・AES-GCM 暗号化（純 JVM/JCA）、Vault 状態と VK のメモリ保持 / ゼロ化、暗号化下書き、推薦プロファイルのキャッシュ / 再構築 / 暗号化保存 | JCA（PBKDF2-HMAC-SHA256、AES-GCM-128）、StateFlow |
| `data/repository` | 画面から使いやすい suspend 関数の提供、ドメインモデルへの変換、URL ヘルパーの適用。認証必須呼び出しは `AuthCall.kt` の `authedCall` に集約し、`sessionVersion` と stale 401 ガードで認証切れを扱う。ストレージ PUT は `authedCall` を通さない。`MediaUploader` は読み込み・チャンク・リトライを担当。`RecommendationRepository` のおすすめ投稿取得は任意認証、`VaultRepository` は削除 404 を無視し、保存 409 を Vault 側で `KEY_CHANGED` として扱う | Kotlin Coroutines |
| `ui`（ViewModel） | 画面状態（immutable な `XxxUiState`）の保持・更新、入力検証、リポジトリ呼び出し、エラーメッセージ化、`UploadLimits` に基づく添付の読み込み / 上限チェック | ViewModel + StateFlow |
| `ui`（Compose） | 宣言的 UI、イベントの ViewModel への委譲、ナビゲーション。各 feature は `*Routes.kt` にルート定義を持つ。ゲームプレイヤー（サンドボックス連携マルチプレイの公式 Web ハンドオフ含む）・Crowd 同意シートは WebView を利用 | Jetpack Compose + Material 3、Navigation Compose、Coil 3、Android WebView |
| `crowd` | Crowd オプトイン設定の永続化、フォアグラウンドサービス、常駐通知、WakeLock、オフスクリーン WebView、通知タップ用 PendingIntent | Android Service / NotificationCompat / WebView |
| `work` | WorkManager による 15 分間隔のバックグラウンド通知ポーリング（有効化状態 / 最終確認時刻の保存、通知チャンネル、ローカル通知の PendingIntent） | AndroidX WorkManager 2.12.0、NotificationCompat |
| `res/values` | 共通文字列は `strings.xml` / `strings_components.xml`、機能固有は `strings_<feature>.xml` に分離 | Android 文字列リソース |

- API クライアントは OkHttp の `OkHttpClient` を 1 つ共有し、`CookieJar` として `CookieStore` を設定する。SWF プレイヤーの main-frame 取得用に Cookie を持たない専用 OkHttp クライアント（`swfPlayerClient`）を別途持つ。
- JSON は `Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true; isLenient = true; coerceInputValues = true }` を設定し、API 側のフィールド追加・欠損でクラッシュしないようにする。
- 認証が必要なリクエストも特別なヘッダー操作は不要（CookieJar が `Cookie` を自動付与する）。`Origin` ヘッダは付与しない。
- WebView でログイン済み公式ページ（ゲームプレイヤーのサンドボックス連携マルチプレイハンドオフ・Crowd 同意シート）を開く場合のみ、`CookieStore.sessionCookieValue()` を WebView の `CookieManager` に HttpOnly で同期し、画面破棄時に期限切れ削除する。値はログ・UI に出力しない。
- Vault の鍵導出・暗号化は `data/vault/VaultCrypto.kt` に集約し、追加依存は使わない（純 JVM/JCA）。プロファイルベクトルはローカルのみでランキングに使用する。
- Crowd のバックグラウンドサービスは公式サイトの localStorage に保存された同意を利用するため、アプリの WebView データディレクトリを共有する。

### 4.3 主要な依存

| 用途 | ライブラリ / バージョン |
|---|---|
| UI | Compose BOM 2026.12.00、Material 3、Material Icons Core |
| ライフサイクル / ViewModel | Lifecycle 2.11.1、Activity Compose 1.13.1 |
| ナビゲーション | Navigation Compose 2.10.2 |
| HTTP | OkHttp 5.5.1 |
| JSON | kotlinx.serialization 1.13.0 |
| 画像 | Coil 3.7.0（`coil-compose`、`coil-network-okhttp`） |
| バックグラウンド処理 | WorkManager 2.12.0（`work-runtime-ktx`、15 分間隔のローカル通知ポーリング）+ Android Foreground Service（Crowd、追加依存なし） |
| コルーチン | kotlinx-coroutines-android 1.11.0 |
| テスト | JUnit 4.13.2、kotlinx-coroutines-test 1.11.0 |

Vault 暗号は純 JVM/JCA（追加依存なし）、推薦数学・予約投稿検証は Kotlin 標準ライブラリのみで実装する。M7 でも依存追加はない。

### 4.4 権限・Manifest

- 権限は `INTERNET`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`WAKE_LOCK`。
- `CrowdBackgroundService` は `exported="false"`、`foregroundServiceType="specialUse"`、`stopWithTask="false"`、`PROPERTY_SPECIAL_USE_FGS_SUBTYPE="Voluntary Flaxia Crowd distributed compute node"`。
- `android:allowBackup="false"`。
- ストレージ・カメラ・位置情報権限は追加しない（ファイル選択はシステムピッカー）。
- R8 で `NotificationPollWorker` のコンストラクタとクラス名を keep する。
- M7 でも権限・Manifest コンポーネントの追加はない（Vault は既存の `INTERNET` とセッション Cookie のみ、マルチプレイハンドオフは既存の WebView 権限のみ）。

## 5. 認証フロー詳細

### 5.1 方針

- 旧 SRP エンドポイント（`POST /api/auth/login/start` / `POST /api/auth/login/verify`）は本番で 410 `authentication_moved` を返すため使用しない。
- 認証画面は `https://auth.flaxia.app/login` を**システムブラウザ**（`Intent.ACTION_VIEW`）で開く。Custom Tabs は `flaxia://` スキームへの復帰が制限される場合があるため使わない。
- ログイン / 新規登録の UI は設定タブ（`SettingsScreen`）のアカウントセクションにある。`SettingsViewModel.createLoginUrl(register, darkTheme)` が `AuthRepository.createLoginUrl` を呼ぶ。
- PKCE（RFC 7636）の `code_verifier`（ランダム 64 バイト程度の Base64URL）と `code_challenge = BASE64URL(SHA256(verifier))`、およびランダムな `state` をアプリ側で生成し、共有設定（`flaxia_auth`、MODE_PRIVATE）へ一時保存する。
- 認可 URL:

```text
https://auth.flaxia.app/login?code_challenge=<S256>&state=<state>&return_uri=flaxia://auth/callback&lang=ja&theme=<light|dark>
```

`theme` は設定中の `ThemeMode`（SYSTEM は端末のダーク設定）に合わせる。新規登録時は `mode=register` を付与する。

- ディープリンク `flaxia://auth/callback?code=...&state=...` を受信したら、scheme / host / path と `code` の存在、および `state` の一致を検証する。不一致・欠損時は交換リクエストを送信せずエラーを表示する。
- 検証後、`POST /api/auth/flaxia/exchange` に `{code, verifier}` を送信する。成功時は `200 {"success":true}` と `Set-Cookie: session=...`（HttpOnly）が返り、OkHttp の `CookieJar` が保存する。
- セッション Cookie は `CookieStore`（OkHttp `CookieJar` 実装）がアプリ専用の `SharedPreferences`（`flaxia_cookies`、`MODE_PRIVATE`、`allowBackup=false`）へ永続化する。以降の API 呼び出しでは OkHttp が自動で `Cookie` ヘッダを付与する。
- ログイン状態の確認は `GET /api/me` の成功（200）で行う。401 の場合は未ログインとして扱う。
- ログアウトは設定画面から `POST /api/auth/logout` を呼び、成功（または失敗・401）後にローカルの Cookie を削除し、`AuthState` を `LoggedOut` に戻す。
- ログイン済みの `CookieStore.sessionCookieValue()` は、ゲームプレイヤーのサンドボックス連携マルチプレイ（公式 `https://flaxia.app/arcade/<postId>` へのハンドオフ後）と Crowd 同意シートの WebView にのみ HttpOnly で同期する。同期した Cookie は画面破棄時に削除する。
- Vault のロック解除はセッション Cookie とは独立に、パスワードまたはリカバリーフレーズからローカルで KEK を導出する（SRP 不要）。VK はメモリ内のみに保持し、ロック・ログアウト・ユーザー名変更時にゼロ化する。

### 5.2 シーケンス図

```mermaid
sequenceDiagram
    actor U as ユーザー
    participant A as Flaxia Pulse (MainActivity / AuthManager)
    participant B as システムブラウザ
    participant AU as auth.flaxia.app
    participant API as flaxia.app API

    U->>A: 設定タブの「ログイン」をタップ
    A->>A: verifier / code_challenge (S256) / state を生成して保存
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
        A-->>U: ログイン完了。設定タブ / 元の画面へ戻る
    end
```

### 5.3 ログアウト

1. 設定画面のアカウントセクションから確認ダイアログ経由で `POST /api/auth/logout` を呼ぶ。
2. 成否にかかわらずローカルの Cookie をクリアし、`AuthState` を `LoggedOut` にする。
3. タイムラインはおすすめタブに戻り（サーバー順フィードへフォールバック）、フォロー中タブはログイン導線を表示する。Vault は自動ロックされ、鍵と下書き / 推薦プロファイルのキャッシュがメモリから破棄される。サンドボックス連携マルチプレイは未ログイン案内ダイアログになる。

### 5.4 CSRF と `Origin` ヘッダ

サーバーの CSRF ミドルウェアは、state-changing リクエストに対してのみ、`Origin` ヘッダが存在して許可リスト（`https://flaxia.app`、`capacitor://localhost`、`https://localhost`、`tauri://localhost`）に含まれない場合、または `Sec-Fetch-Site: cross-site` の場合に拒否する。OkHttp からの素のリクエストは `Origin` ヘッダを付与しないため通過する。**明示的に `Origin` を設定しないこと。**

### 5.5 WebView へのセッション同期

- 対象はゲームプレイヤーのサンドボックス連携マルチプレイ（`GamePlayerScreen`、公式 `https://flaxia.app/arcade/<postId>` へハンドオフした Web モード）と Crowd 同意シート（`CrowdSettingsSection` の `CrowdConsentSheet`）のみ。専用のマルチプレイ画面 / ルートは持たない。
- `CookieManager.getInstance().setCookie("https://flaxia.app", "session=<value>; Path=/; Domain=flaxia.app; Secure; HttpOnly")` で同期し、`flush()` する。値はログ・UI・エラーに出力しない。
- サンドボックス連携マルチプレイは `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`@JavascriptInterface`、`WebView.post` でメインスレッド）または `MULTIPLAYER_BRIDGE_JS` が監視する `window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` で 1 ページ読み込みにつき 1 回のみ起動する（1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセット）。未ログイン時は AlertDialog でログイン案内を表示し、ログイン中は同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替える。非 Web モードでは読み込み前に stale `session` Cookie を CookieManager から削除する。Web モードでは小さなバナーを表示し、フォーカス / SWF JS は注入しない。
- WebView の許可ホストは `flaxia.app` / `*.flaxia.app`（ゲームプレイヤーは `sandbox.flaxia.app` も含む）。それ以外の http(s) は外部ブラウザへ委譲し、その他のスキームはブロックする。
- 画面破棄時に `session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly` で Cookie を削除 + flush し、WebView を `stopLoading` / `about:blank` / `destroy` する。
- ゲームプレイヤーの通常のサンドボックスモードと SWF モードはセッションを同期しない（SWF の main-frame 取得も Cookie なしクライアント）。Crowd バックグラウンドサービスは共有 WebView データディレクトリの localStorage を利用する。

## 6. API マッピング表

ベース URL: `https://flaxia.app`。認証列は「必須」「任意（ログイン時は Cookie 送信）」「不要」。全リクエストに `User-Agent: FlaxiaPulse/<versionName>`（`BuildConfig.VERSION_NAME`、`buildFeatures.buildConfig = true`）を付与する。

| # | 用途 | メソッド | パス | 認証 | リクエスト | 主なレスポンス | 使用画面 / リポジトリ |
|---|---|---|---|---|---|---|---|
| 1 | ログイン交換 | POST | `/api/auth/flaxia/exchange` | 不要 | `{code, verifier}` | `200 {"success":true}` + `Set-Cookie: session=...` | AuthRepository |
| 2 | ログアウト | POST | `/api/auth/logout` | 必須 | なし | 成功レスポンス | AuthRepository |
| 3 | 現在のユーザー | GET | `/api/me` | 必須 | なし | `{user: {id, username, display_name, avatar_key, header_key, badge_type, name_color, equipped_title_id, title_*, followers_count, following_count, posts_count, ...}}` | AuthRepository / Settings / Flaxia+ 判定 |
| 4 | タイムライン（おすすめ） | GET | `/api/posts/recommended?limit=20&cursor=...` | 任意 | クエリ `limit`, `cursor`。ログイン中 + Vault 解除 + 推薦プロファイルありは `limit=40&client_rank=1&include_vectors=1` を追加 | `{posts, next_cursor, vectors: {id: {scale, data}}, vector_meta: {dim?, encoding?}, base_scores: {id: score}}`（`client_rank=1` 時。未ログイン / ロック中はサーバー順） | Timeline / RecommendationRepository |
| 4b | 推薦プロファイルソース | GET | `/api/recommendations/profile-sources` | 必須 | なし | `{v, dim, encoding?, sources: [{post_id, kind, weight, created_at?, vector?}], source_version}` | RecommendationRepository / VaultManager（プロファイル再構築） |
| 5 | タイムライン（フォロー中） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須（未ログインは 401） | クエリ `following=true`, `limit`, `cursor` | `{posts: [...], next_cursor}` | Timeline / PostRepository |
| 5b | タイムライン（全体） | GET | `/api/posts?limit=20&cursor=...` | 任意 | クエリ `limit`, `cursor` | `{posts: [...], next_cursor}`（返信を除く） | Timeline / PostRepository |
| 6 | ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | クエリ `username`, `limit`, `cursor` | `{posts: [...], next_cursor}` | Profile / PostRepository |
| 7 | 投稿詳細 | GET | `/api/posts/:id` | 任意 | パス `id` | 投稿 | Thread / GamePlayer / PostRepository |
| 8 | スレッド | GET | `/api/posts/:id/thread` | 任意 | パス `id` | `{root, replies}` | Thread / PostRepository |
| 9 | 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | JSON `{text}`（1–200 文字） | `201 {id}` | Timeline（ComposerSheet、添付なし）/ PostRepository |
| 10 | 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | JSON `{files: [{filename, contentType?}]}` | `{postId, uploads: [{key, uploadUrl, kind}]}` | Timeline / PostRepository |
| 11 | 添付バイナリアップロード（単一） | PUT | `uploadUrl`（`prepare` が返す URL。`https://flaxia.app` を基準に解決） | 必須（ストレージ） | 生バイナリ + `Content-Type`（≤25MB、Free 4 件 / Flaxia+ 32 件） | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 12 | 添付チャンクアップロード | PUT | `uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>` | 必須（ストレージ） | 16MB パートの生バイナリ + 元の `Content-Type`（最大 8 パート、25MB 超のファイル） | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 13 | 添付チャンク finalize | PUT | `uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1` | 必須（ストレージ） | 空ボディ | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 14 | 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | JSON `{postId, text, attachments: [{key, kind}], scheduledAt?}`（`scheduledAt` は予約投稿用 UTC `.SSSZ`） | `{post}` | Timeline / PostRepository |
| 15 | 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | JSON `{replyId (UUID), text, hashtags: [], gifKey?}` | `{reply}` | Thread（返信入力）/ PostRepository |
| 16 | 返信添付 prepare | POST | `/api/posts/:id/replies/prepare` | 必須 | JSON `{filename, contentType?}` | `{replyId, gifUploadUrl, gifKey}` | Thread / PostRepository |
| 17 | 返信添付アップロード | PUT | `gifUploadUrl`（単一）または `gifUploadUrl?uploadId=...&part=...&parts=...` + finalize | 必須（ストレージ） | 生バイナリ / チャンク + `Content-Type`（1 件、プランのファイルサイズ上限） | 成功レスポンス | Thread / PostRepository（`authedCall` を通さない） |
| 18 | 投稿編集 | PUT | `/api/posts/:id` | 必須 | JSON `{text}`（本文のみ。添付は保持） | `{post}` | Timeline / Thread / Profile / Search / Saved / PostRepository |
| 19 | 投稿削除 | DELETE | `/api/posts/:id` | 必須 | なし（自分の投稿のみ） | 成功レスポンス | Timeline / Thread / Profile / Search / Saved / PostRepository |
| 20 | Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | なし | `{freshed, is_freshed, fresh_count}` | 各投稿カード / PostRepository |
| 21 | Reload トグル | POST | `/api/posts/:id/reload` | 必須 | なし | `{reloaded, is_reloaded, reload_count}` | 各投稿カード / PostRepository |
| 22 | Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | なし | `{bookmarked, is_bookmarked, bookmark_count}` | 各投稿カード / PostRepository |
| 23 | リアクショントグル | POST | `/api/posts/:id/reactions` | 必須 | JSON `{emoji}`（プリセット 16 種または `":name:"` スタンプ） | `{emoji, reacted, reactions}` | PostCard / 各画面 ViewModel / PostRepository |
| 24 | リンクプレビュー | GET | `/api/link-preview?url=<url>` | 必須（30 回/分） | クエリ `url` | `{title, description, image, siteName, url}` | PostCard / `PostExtras.kt` / ExtrasRepository |
| 25 | 通報 | POST | `/api/report` | 必須 | JSON `{post_id, category, dmca?}`（`dmca`: `{work_description≤2000, reporter_email, sworn:true}`、`copyright` 必須） | `{success, report_id}` | `ReportPostDialog` / ExtrasRepository |
| 26 | バグ報告 | POST | `/api/bug-reports` | 必須 | multipart: `feature`, `summary`(≤100), `details`(≤5000), `reproduction`(≤2000), `language=ja`, `publicConfirmation='true'`, `screenshotConsent`, `diagnosticsConsent`, `diagnostics` JSON, 任意 `screenshot`(≤5MB、同意必須) | `{issueNumber, issueUrl, duplicate?}` | `BugReportDialog` / ExtrasRepository |
| 27 | カスタムスタンプ一覧（公開） | GET | `/api/stamps/all` | 不要 | なし | `{stamps: [{id, name, url, user_id?, username?}]}` | リアクションピッカー / ExtrasRepository（5 分キャッシュ） |
| 28 | 自分のスタンプ一覧 | GET | `/api/stamps` | 必須 | なし | `{stamps: [...]}` | `StampSettingsSection` / ExtrasRepository |
| 29 | スタンプ作成 | POST | `/api/stamps` | 必須 | multipart `file` + `name`（`[A-Za-z0-9_]{1,30}`、`:name:`、≤5MB JPEG / PNG / GIF / WebP。Free 5 / Flaxia+ 1000、重複 409） | `{id, name, url}` | `StampSettingsSection` / ExtrasRepository |
| 30 | スタンプ削除 | DELETE | `/api/stamps/:id` | 必須 | パス `id` | `{deleted}` | `StampSettingsSection` / ExtrasRepository |
| 31 | アンケート投票 | POST | `/api/polls/:pollId/vote` | 必須 | JSON `{optionId}`（単一選択） | `{options, userVote}` | PostCard / 各画面 ViewModel / PostRepository |
| 32 | ブックマーク一覧 | GET | `/api/bookmarks?limit=20&cursor=...` | 必須 | クエリ `limit`, `cursor` | `{posts, nextCursor}`（camelCase） | Saved / PostRepository |
| 33 | Fresh 一覧 | GET | `/api/freshs?limit=20&cursor=...` | 必須 | クエリ `limit`, `cursor` | `{posts, nextCursor}`（camelCase） | Saved / PostRepository |
| 34 | 検索 v2 | GET | `/api/search/v2?q=<query>&tab=posts&limit=20` | 任意 | クエリ `q`, `tab`（`posts` / `users` / `games`）, `limit` | `{query, tab, posts, users, games, took_ms}` | Search / SearchRepository |
| 35 | タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | パス `tag`（`#` 除去）、クエリ `limit`, `cursor` | `{tag, posts, nextCursor}`（camelCase） | Search（タグタブ）/ SearchRepository |
| 36 | アーケードゲーム一覧 | GET | `/api/games?recommended=true&limit=20&offset=...`（ログイン中） / `/api/games?shuffle=true&limit=20&offset=<offset>&token=<token>`（未ログイン） | 任意 | クエリ `recommended` または `shuffle`, `limit`, `offset`, `token`（任意で `cursor`） | `{games, hasMore, token, offset}`（camelCase。`postId.ifBlank{id}` で重複排除） | Arcade / GameRepository |
| 37 | ユーザープロフィール | GET | `/api/users/:username` | 任意 | パス `username` | `{user: {id, username, display_name, bio, avatar_key, header_key, badge_type, name_color, title_*, followers_count, following_count, posts_count, is_following, is_blocked, ...}}` | Profile / UserRepository |
| 38 | フォロー | POST | `/api/users/:username/follow` | 必須 | なし | `{following: true, followers_count, following_count}` | Profile / UserRepository |
| 39 | フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | なし | `{following: false, followers_count, following_count}` | Profile / UserRepository |
| 40 | プロフィール編集 | PATCH | `/api/users/me` | 必須 | multipart: `display_name`(≤50), `bio`(≤200), `name_color`(空で解除、Flaxia+ / admin 限定、非 Plus 403 `plus_required`), `equipped_title_id`(空で解除、所有称号のみ), `header`(≤5MB JPEG / PNG / GIF / WebP), `remove_header=true` | `{user}` | ProfileEdit / UserRepository |
| 41 | アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ + `Content-Type`（≤5MB、JPEG / PNG / GIF / WebP） | `{success, avatar_key?}` | ProfileEdit / UserRepository |
| 42 | 称号一覧（自分） | GET | `/api/titles/me` | 必須 | なし | `{titles: [{id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped}], equipped_title_id}` | ProfileEdit / UserRepository |
| 43 | 称号装備（単独） | PUT | `/api/titles/me/equipped` | 必須 | JSON `{titleId: string\|null}`（`buildEquipTitleJson` が明示 `null`） | `{equipped_title_id}` | UserRepository（画面保存は #40 に統合） |
| 44 | 通知一覧 | GET | `/api/notifications` | 必須 | なし | `{notifications: [...], unread_count}` | Notifications / NotificationRepository / NotificationPollWorker |
| 45 | 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | なし | 成功レスポンス | Notifications / NotificationRepository |
| 46 | 旧プロフィール編集（互換） | PATCH | `/api/users/me` | 必須 | JSON `{display_name (≤50), bio (≤200)}` | `{user}` | UserRepository（画面は multipart #40 を使用） |
| 47 | 予約投稿作成（テキストのみ） | POST | `/api/posts/commit` | 必須 | JSON `{text, scheduledAt}`（`postId` なし、`scheduledAt` は UTC `.SSSZ`） | `{post}`（`status=scheduled`） | Timeline / PostRepository（`createScheduledPost`） |
| 48 | 予約投稿一覧 | GET | `/api/posts/scheduled` | 必須 | なし | `{posts}`（`scheduled_at` 昇順） | Scheduled / PostRepository |
| 49 | 予約投稿を今すぐ公開 | POST | `/api/posts/:id/publish-now` | 必須 | なし | `{post}` | Scheduled / PostRepository |
| 50 | Vault キーエンベロープ | GET | `/api/vault/keys` | 必須 | なし | `{enabled, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256",iterations}, wrapped_vk, recovery_blob, vk_version, devices}` | VaultRepository / VaultManager |
| 51 | Vault アイテム一覧 | GET | `/api/vault/items?kind=...` | 必須 | クエリ `kind`（`post_draft` / `recommendation_profile`） | `{items: [{id, item_key_wrapped, payload, kind, vk_version, created_at?, updated_at?}]}` | VaultManager / VaultRepository |
| 52 | Vault アイテム保存 | PUT | `/api/vault/items/:id` | 必須 | JSON `{item_key_wrapped, payload, kind, vk_version}` | 成功レスポンス（409 は鍵バージョン不一致） | VaultManager / VaultRepository |
| 53 | Vault アイテム削除 | DELETE | `/api/vault/items/:id?vk_version=...` | 必須 | クエリ `vk_version` | 成功レスポンス（404 は無視） | VaultManager / VaultRepository |
| 54 | Vault アイテム一括削除 | DELETE | `/api/vault/items?kind=...&vk_version=...` | 必須 | クエリ `kind`, `vk_version` | 成功レスポンス（404 は無視） | VaultManager（下書き全削除）/ VaultRepository |

`GET /api/me` の `user.badge_type == "flaxia_plus"` を Flaxia+ 判定に使用し、アップロード上限（`UploadLimits.forUser`）・表示名色・スタンプ上限に反映する。

予約投稿の `DELETE /api/posts/:id` は通常の投稿削除（#19）と同一。予約投稿の編集はサーバーが 400 で拒否し、再スケジュール用エンドポイントはない。`/api/vault/*` は公式では auth authority へ sessionGrant でプロキシされるが、ロック解除にはセッション Cookie に加えてクライアントでのパスワード / リカバリーフレーズ KEK 導出が必要（SRP 不要）。

### 6.1 添付・画像 URL

| 種類 | 条件 | URL |
|---|---|---|
| 添付画像 | `attachments[].kind == "image"` | `https://flaxia.app/api/images/{r2_key}` |
| 音声 | `attachments[].kind == "audio"` | `https://flaxia.app/api/audio/{r2_key}` |
| 動画 | `attachments[].kind == "video"` | `https://flaxia.app/api/video/{r2_key}` |
| ドキュメント | `attachments[].kind == "document"` | `https://flaxia.app/api/documents/{r2_key}` |
| アバター | `avatar_key` が非 null | `https://flaxia.app/api/images/{avatar_key}` |
| アバター | `avatar_key` が null | `https://flaxia.app/api/images/default-avatar` |
| ヘッダー画像 | `header_key` が非 null | `https://flaxia.app/api/images/{header_key}`（`MediaUrls.headerUrl`） |
| ゲームサムネイル / `thumbnail_key` | 非 null | `https://flaxia.app/api/images/{thumbnail_key}`（`MediaUrls.thumbnailUrl`） |
| アンケート画像 | `poll.imageKey` が非 null | `https://flaxia.app/api/images/{imageKey}`（`MediaUrls.imageUrl`） |
| レガシー GIF | `gif_key` が非 null | `https://flaxia.app/api/images/{gif_key}`（`MediaUrls.legacyGifUrl`） |
| カスタムスタンプ / リアクションの `stamp_url` | API が返す相対 / 絶対 URL | `MediaUrls.resolveUrl(value)`（`http(s)`・`//`・`/` 先頭・それ以外は `https://flaxia.app/` 基準）。`http(s)` のみ Coil で表示 |
| 称号アイコン | API が返す相対 / 絶対 URL | `MediaUrls.resolveUrl(icon)`（URL または `/` 始まりのとき。それ以外はテキストとして表示） |

URL の組み立ては `util/MediaUrls.kt` に集約し、画面・ViewModel で文字列連結をしない。画像・サムネイル・アンケート画像・スタンプ画像は Coil で表示し、音声・動画・ドキュメントは PostCard で種類ラベルを表示したうえで、外部アプリ（`ACTION_VIEW`）で開く導線を提供する。アップロード系 API の `attachments` 入力は `{key, kind}` であり、投稿 DTO の `attachments[].r2_key` とは異なることに注意する。

### 6.2 外部 WebView URL

| 用途 | URL | 備考 |
|---|---|---|
| レガシー SWF プレイヤー | `https://flaxia.app/api/ogp-player/<postId>` | `Post.swfKey` が `swf/` で始まる場合。main-frame のみ Cookie なしクライアントで取得し CSP 除去 |
| サンドボックスゲームプレイヤー | `https://sandbox.flaxia.app/game-loader/player?post=<postId>` | zip / HTML / wvfs。フォーカスモード JS を注入 |
| マルチプレイ（サンドボックス連携） | `https://flaxia.app/arcade/<postId>` | サンドボックスの JS ブリッジ（`FlaxiaAndroidMultiplayer.connect`）または `window.message` の `MULTIPLAYER_CONNECT` からハンドオフ。ログイン時にセッション Cookie を HttpOnly 同期し、破棄時に削除。公式 Web の `MultiplayerManager` が処理 |
| アーケード共有 | `https://flaxia.app/arcade/<postId>` | 共有アクションから外部ブラウザで開く |
| Crowd 同意設定 | `https://flaxia.app/settings?category=crowd` | 同意シート。セッション Cookie を HttpOnly 同期 |
| Crowd バックグラウンドノード | `https://flaxia.app/` | オフスクリーン WebView、共有 localStorage |

### 6.3 エラーレスポンス

エラー時は `{"error":"message"}` 形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返る。`data/api/ApiException.kt` で以下に変換する。

| 種類 | 例 | アプリでの扱い |
|---|---|---|
| `ApiException.Http(status, message)` | 400, 403, 404, 409, 429, 503 | メッセージ表示。400 は入力検証（予約投稿の編集は編集不可）、403 `plus_required` / `title_not_owned`、409 スタンプ重複 / Vault 鍵バージョン不一致（`KEY_CHANGED` → 再ロック）/ 予約投稿の公開済み、429 は待機を促す。バグ報告はエラーコードごとに日本語メッセージへ変換 |
| `ApiException.Unauthorized`（status 401） | 401 | 認証切れ。`authedCall` 経由の呼び出しのみ未ログイン扱いにしてログイン導線を表示。プレサインドストレージ PUT の 401 はセッションを破棄しない |
| `ApiException.AuthMoved`（410 / `authentication_moved`） | 410 | PKCE フローへ誘導するエラー表示（通常は発生しない） |
| ネットワーク / `IOException` | 接続不可、タイムアウト | 「ネットワークに接続できません」＋リトライ。アップロードは最大 3 回リトライ |
| WebView エラー / HTTP≥400 | ゲーム・サンドボックス連携マルチプレイ（公式アーケード）・Crowd 同意シート | 画面内オーバーレイで表示し、再試行 / 外部ブラウザで開く。サンドボックスの 404 はエラーピル |
| `VaultException(kind, message)` | `WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `NOT_FOUND` / `VAULT_DISABLED` / `NETWORK` / `GENERIC` | `VaultSettingsSection` / `TimelineViewModel` が日本語メッセージへ変換。409 保存は再ロック（`KEY_CHANGED`）、削除 404 は無視、誤パスワード / 誤フレーズは AES-GCM 失敗で判定 |
| 予約投稿 | 400 編集不可 / 409 公開済み / 404 削除済み / 日時検証エラー | 日本語メッセージを表示し、一覧を再取得 / 画面へ反映する |

実際の `FlaxiaApi.parseApiError` は `{"error": "..."}` を `ApiException(status, error, message)` として返す（エラーコード専用フィールドは現状ない）。バグ報告の `errorCode` 判定は将来の構造化エラーにも備えたフォールバックとして動作する。

## 7. データモデル

DTO は kotlinx.serialization の `@Serializable` とし、API のフィールド名（snake_case / camelCase）を `@SerialName` で対応付ける。省略可能・将来追加されうるフィールドにはデフォルト値を設定する。`Json { ignoreUnknownKeys = true }` により未知フィールドは無視する。

### 7.1 Post（`data/api/PostModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | 投稿 ID |
| `user_id` | `String?` | 投稿者 ID |
| `username` | `String` | 投稿者ユーザー名 |
| `display_name` | `String?` | 表示名 |
| `avatar_key` | `String?` | アバターキー。null はデフォルトアバター |
| `badge_type` | `String?` | バッジ（例: `flaxia_plus`） |
| `name_color` | `String?` | 表示名の色 |
| `equipped_title_id` | `String?` | 装備中の称号 ID |
| `title_name` / `title_name_ja` | `String?` | 装備称号名（英 / 日） |
| `title_icon` | `String?` | 称号アイコン URL |
| `author_language` | `String?` | 投稿者の言語 |
| `text` | `String` | 本文 |
| `hashtags` | `List<String>`（JSON では文字列配列） | ハッシュタグ（`HashtagsSerializer` が文字列 / 配列両対応） |
| `mentions` | `JsonElement?` | メンション |
| `gif_key` / `thumbnail_key` / `payload_key` / `swf_key` | `String?` | レガシー / ゲーム用メディアキー。`payload_key` / `swf_key` はゲーム投稿判定、`swf_key` が `swf/` で始まるとレガシー SWF モード、`thumbnail_key` はサムネイル表示、`gif_key` はレガシー GIF に使用 |
| `fresh_count` / `reload_count` / `bookmark_count` / `reply_count` / `impressions` | `Int` | カウンタ |
| `parent_id` / `root_id` | `String?` | 返信階層 |
| `depth` | `Int` | スレッド深さ |
| `status` | `String?` | 投稿ステータス（予約投稿は `scheduled`） |
| `scheduled_at` | `String?` | 予約公開日時（予約投稿。ISO 8601 UTC `.SSSZ`） |
| `created_at` | `String` | ISO 8601 作成日時（カーソルに使用） |
| `quoted_post_id` / `quoted_post` | `String?` / `Post?` | 引用投稿 |
| `attachments` | `List<Attachment>` | `{r2_key, kind, position}`、`kind` は `image` / `audio` / `video` / `document` |
| `reactions` | `List<ReactionSummary>` | `{emoji, count, reacted, stamp_url}`。`stamp_url` はカスタムスタンプ表示用（`resolveUrl` で表示） |
| `poll` | `Poll?` | アンケート（`id`, `question`, `multipleChoice`, `endsAt`, `imageKey`, `options`, `userVote`, `expired`） |
| `is_freshed` / `is_reloaded` / `is_bookmarked` | `Boolean` | ビューアのトグル状態 |
| `ai_indexed` | `Boolean?` | AI インデックス済みか |

レスポンスラッパー・補助 DTO:

- `PostPage(posts, nextCursor)`（`@SerialName("next_cursor")`、任意で `count`）
- `ThreadResponse(root, replies)`
- `SavedPostsPage(posts, nextCursor)`（**camelCase** `nextCursor`。`GET /api/bookmarks` / `GET /api/freshs`）
- `ReactionSummary(emoji, count, reacted, stamp_url)`、`ReactionToggleResponse(emoji, reacted, reactions)`
- `Poll(id, question, multipleChoice, endsAt, imageKey, options: List<PollOption>, userVote, expired)`。`PollOption(id, poll_id, label, votes_count)` は **snake_case** の `poll_id` / `votes_count` を `@SerialName` で対応付け
- `PollVoteResponse(options, userVote)`
- `PostResponse(post)`、`CreatePostResponse(id)`、`ReplyCommitResponse(reply)`、`FreshResponse` / `ReloadResponse` / `BookmarkResponse`、`ScheduledPostsResponse(posts)`（`GET /api/posts/scheduled`）
- アップロード / 編集 DTO:
  - `UploadFileSpec(filename, contentType?)`、`PreparePostRequest(files)`、`PreparedUpload(key, uploadUrl, kind)`、`PreparePostResponse(postId, uploads)`
  - `AttachmentInput(key, kind?)`、`CommitPostRequest(postId?, text, attachments?, scheduledAt?)`（**添付入力は `key` であり `r2_key` ではない**。テキストのみの予約投稿は `postId` / `attachments` なしで `{text, scheduledAt}`、添付付き予約投稿は `{postId, text, attachments, scheduledAt}`）
  - `PrepareReplyRequest(filename, contentType?)`、`PrepareReplyResponse(replyId, gifUploadUrl, gifKey)`、`ReplyCommitRequest(replyId, text, hashtags, gifKey?)`
- `CreatePostRequest(text)`
- チャンクアップロードは専用 DTO を持たず、`FlaxiaApi.uploadPart` / `finalizeChunkedUpload` が `uploadUrl` にクエリ（`uploadId`, `part`, `parts`, `finalize=1`）を付けて PUT する。

### 7.2 User / Title（`data/api/UserModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | ユーザー ID |
| `username` | `String` | ユーザー名（一意） |
| `display_name` | `String?` | 表示名 |
| `bio` | `String?` | プロフィール文 |
| `avatar_key` | `String?` | アバターキー |
| `header_key` | `String?` | ヘッダー画像キー |
| `badge_type` | `String?` | バッジ（Flaxia+ 判定は `"flaxia_plus"`） |
| `name_color` | `String?` | 表示名の色 |
| `equipped_title_id` | `String?` | 装備中の称号 ID |
| `title_name` / `title_name_ja` / `title_description` / `title_description_ja` / `title_icon` | `String?` | 装備称号 |
| `followers_count` / `following_count` / `posts_count` | `Int` | 件数 |
| `is_following` | `Boolean?` | ビューアがフォロー中か |
| `is_blocked` | `Boolean?` | ブロック関係 |
| `created_at` / `frozen` / `frozen_reason` | `String?` / `Boolean?` / `String?` | 補助情報 |
| `language` / `ng_words` | `String?` / `List<String>?` | 編集対象外（参照のみ） |

レスポンスラッパー / 関連 DTO:

- `UserResponse(user)`（`GET /api/me`、`GET /api/users/:username`、`PATCH /api/users/me`）
- `FollowResponse(following, followersCount, followingCount)`
- `UpdateProfileRequest(display_name, bio)`（互換 JSON 用）、`ProfileUpdateRequest(displayName, bio, nameColor?, equippedTitleId?, removeHeader)`（multipart 用）
- `UploadableFile(bytes, filename, contentType)`
- `AvatarUploadResponse(success, avatar_key)`
- `Title(id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped)`
- `MyTitlesResponse(titles, equipped_title_id)`、`EquippedTitleResponse(equipped_title_id)`
- `buildEquipTitleJson(titleId: String?)` は `{titleId: null}` または `{titleId: "..."}` を明示的にシリアライズする
- 表示名色パレットは `util/NameColors.kt` の `NAME_COLOR_PALETTE`（12 色、昇順で固定）と `normalizeNameColor`（小文字化・パレット内のみ許可）

### 7.3 Notification（`data/api/NotificationModels.kt`）

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | `String` | 通知 ID |
| `type` | `String` | 通知種別 |
| `post_id` | `String?` | 関連投稿 ID |
| `post_text_preview` | `String?` | 投稿のプレビュー |
| `read` | `Boolean` | 既読か |
| `created_at` | `String` | 作成日時 |
| `actor` | `NotificationActor?` | 主要アクター（`username`, `display_name`, `avatar_key`, `badge_type`, `name_color`, `title_*`） |
| `actors` | `List<NotificationActor?>?` | 複数アクター |
| `actor_id` | `String?` | アクター ID |
| `actor_data` | `JsonElement?` | アクター情報（形式揺れに備える） |

レスポンスラッパー: `NotificationList(notifications, unreadCount)`（`@SerialName("unread_count")`）。

### 7.4 AuthState（`data/auth/AuthState.kt`）

```kotlin
sealed interface AuthState {
    data object Loading : AuthState                 // 起動直後（GET /api/me 確認中）
    data object LoggedOut : AuthState
    data class LoggedIn(val user: User) : AuthState
}
```

- `AuthManager` が `StateFlow<AuthState>` と `lastAuthError` を保持し、`AuthRepository` 経由でアプリ全体に公開する。PKCE 交換中は `Loading`、失敗時は `LoggedOut` + `lastAuthError` で表現する（旧 `Exchanging` / `Error` 状態は簡素化済み）。
- 未ログイン（`LoggedOut`）でもおすすめ / 全体タイムラインやプロフィール閲覧は可能。
- ログアウト / ユーザー名変更時に `VaultManager` が自動ロックされ、VK とキャッシュを破棄する。
- `Loading` の間は起動時に保存済み Cookie で `GET /api/me` を試し、成功なら `LoggedIn`、401 なら Cookie を消して `LoggedOut` へ遷移する。ネットワークエラー時は Cookie を保持し `LoggedOut` 表示。
- 認証が必要な操作を未ログインで行おうとした場合は設定タブ（ログイン導線）へ誘導する。

### 7.5 アーケード / ゲームプレイヤー（`data/api/GameModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `ArcadeGame` | `id`, `postId`, `title`, `username`, `displayName?`, `avatarKey?`, `badgeType?`, `type?`, `payloadKey?`, `thumbnailKey?`, `freshCount`, `replyCount`, `bookmarkCount`, `impressions`, `isFreshed`, `isBookmarked`, `createdAt` | `GET /api/games` の要素。レスポンスは **camelCase** |
| `ArcadeGamePage` | `games: List<ArcadeGame>`, `hasMore: Boolean`, `token: String?`, `offset: Int` | ページネーションは `offset` と `token` を次回リクエストへ渡す。一覧の重複排除キーは `postId`（空の場合は `id`） |

- アーケード一覧は本家風の全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。ログイン中は `GET /api/games?recommended=true&limit=20&offset=...`、未ログインは `shuffle=true&limit=20&offset=...&token=...` を呼び、実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。全画面サムネイル + グラデーションスクリム、中央プレイボタン / ページタップ → GamePlayer、右側レール Fresh（rose アクティブ / 件数）/ コメント（スレッド）/ Bookmark（アクティブ / 件数）/ 共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザ）、左下タイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前先読み、読み込み中 / 終端、更新、Snackbar、空 / エラー / 読み込み。`ArcadeViewModel(gameRepository, postRepository, authRepository)` が Fresh / Bookmark をトグル（ログイン案内、pending / 世代ガード、認証遷移時の世代更新）。
- `GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` は `postId` から `GamePlayerViewModel` で `GET /api/posts/:id` を取得し、`Post.swfKey` が `swf/` で始まれば SWF モード（`https://flaxia.app/api/ogp-player/<postId>`）、それ以外はサンドボックスモード（`https://sandbox.flaxia.app/game-loader/player?post=<postId>`）を選択する。
- SWF モードでは `shouldInterceptRequest` が main-frame の SWF プレイヤー URL のみを専用の Cookie なし OkHttp クライアントで取得し、`CSP` 系・エンコーディング系ヘッダを除いて返す。HTML に `preferredRenderer: 'webgl'` の Ruffle 設定スクリプトを注入する。
- サンドボックスモードでは `SANDBOX_FOCUS_JS` をページ読み込み後に注入し、ローダーのヘッダ / metrics / output を非表示、`#game` と iframe を全画面化、`#status` を loading / error 時のみ下部ピルとして表示する。あわせて `@JavascriptInterface` の `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`WebView.post` でメインスレッド）と `MULTIPLAYER_BRIDGE_JS`（`window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` を監視）を提供し、1 ページ読み込みにつき 1 回だけマルチプレイハンドオフを起動する（1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセット）。
- マルチプレイハンドオフ: 未ログイン時は AlertDialog で日本語ログイン案内（設定タブのアカウント）+ 閉じる。ログイン中 + セッション Cookie ありなら `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` を CookieManager に同期（flush、値はログに出さない）し、同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替える。公式 Web の `MultiplayerManager` がルーム / チャット / 準備 / WebRTC P2P / リレーを処理する。Web モードは小さなバナー「公式 Web のマルチプレイ画面」を表示し、フォーカス / SWF JS は注入しない。破棄時に `session=; Max-Age=0; ...` で Cookie を削除 + flush し WebView を destroy する。Web モード破棄時の削除に加え、非 Web モード（サンドボックス / SWF）でも読み込み前に stale `session` Cookie を CookieManager から削除する。専用 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` / TopAppBar の「マルチプレイ」アクションは削除済み。
- ゲーム投稿は `Post.payloadKey` または `Post.swfKey` が存在する投稿を対象とし、PostCard にサムネイルと「ゲームをプレイ」ボタンを表示する。SWF 投稿は上流のアーケード一覧に含まれない。
- WebView 設定詳細は「4.2」「12. セキュリティ」「API 不変条件」参照。一部レガシー HTML 投稿は上流で 404 を返す（サンドボックスのエラーピル）。

### 7.6 検索（`data/api/SearchModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `SearchResponse` | `query`, `tab`, `posts: List<Post>`, `users: List<User>`, `games: List<Post>`, `took_ms: Long?` | `GET /api/search/v2` のレスポンス。`games` は `Post` の配列 |
| `TagPostsPage` | `tag`, `posts: List<Post>`, `nextCursor: String?` | `GET /api/tags/:tag/posts` のレスポンス。**camelCase** の `nextCursor` をカーソルとしてそのまま渡す |

検索画面は投稿（`tab=posts`）/ ユーザー（`users`）/ タグ（`GET /api/tags/:tag/posts`）/ ゲーム（`games`）の 4 タブを持ち、タグは入力先頭の `#` を除去して送信する。

### 7.7 Extras（`data/api/ExtrasModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `LinkPreview` | `title`, `description`, `image`, `siteName`, `url`（すべてデフォルト `""`） | `GET /api/link-preview` のレスポンス |
| `DmcaInfo` | `work_description`, `reporter_email`, `sworn` | 著作権侵害通報用 DMCA 情報 |
| `ReportRequest` | `post_id`, `category`, `dmca?` | `POST /api/report` のリクエスト |
| `ReportResponse` | `success`, `report_id?` | 通報レスポンス |
| `ReportCategories` | 11 カテゴリ定数 + `ALL` | `spam`, `harassment`, `inappropriate`, `misinformation`, `other`, `hate_speech`, `copyright`, `csam`, `malware`, `privacy`, `nsfw_untagged` |
| `Stamp` | `id`, `name`, `url`, `user_id?`, `username?`, `created_at?` | スタンプ（`url` は `resolveUrl` で表示） |
| `StampsResponse` | `stamps: List<Stamp>` | 一覧レスポンス |
| `CreateStampResponse` | `id`, `name`, `url` | 作成レスポンス |
| `DeleteStampResponse` | `deleted` | 削除レスポンス |
| `BugReportInput`（非 Serialize、画面から組み立て） | `feature`, `summary`, `details`, `reproduction`, `language`, `publicConfirmation`, `screenshot: ByteArray?`, `screenshotFilename?`, `screenshotContentType?`, `screenshotConsent`, `diagnosticsConsent`, `diagnostics?` | multipart 送信内容 |
| `BugReportResponse` | `success`（デフォルト true）, `issueNumber?`, `issueUrl?`, `duplicate` | バグ報告レスポンス（201 で `issueNumber` / `issueUrl`、200 重複で `duplicate: true`） |

- `LinkPreviewCache`（インメモリ最大 100 件）と `StampCache`（5 分 TTL）は `ui/components/PostExtras.kt` に置く。
- スタンプ送信キーは `stampReactionKey(name)` が `":name:"` 形式へ正規化する。

### 7.8 ローカル設定・アップロード上限

| 対象 | 保存先 / 定義 | 内容 |
|---|---|---|
| テーマ | `data/preferences/AppPreferences.kt`、`flaxia_app_prefs` / `theme_mode` | `ThemeMode`（`SYSTEM` = "system", `LIGHT` = "light", `DARK` = "dark"）を `StateFlow` で保持し即時保存。`MainActivity` が `FlaxiaPulseTheme(darkTheme=...)` に反映 |
| 通知ポーリング | `work/NotificationPollScheduler.kt`、`flaxia_push_prefs` | `enabled`、`last_seen_created_at` |
| Crowd | `crowd/CrowdBackgroundController.kt`、`flaxia_crowd_prefs` | `background_enabled`、`consent_confirmed` |
| Cookie | `data/auth/CookieStore.kt`、`flaxia_cookies` | シリアライズした Cookie 一覧（`sessionCookieValue()` で `flaxia.app` の session 値を取得） |
| PKCE 一時値 | `data/auth/AuthManager.kt`、`flaxia_auth` | `pending_verifier`、`pending_state`（使用後削除） |
| アップロード上限 | `util/UploadLimits.kt` | `CHUNK_THRESHOLD_BYTES = 25MB`、`CHUNK_BYTES = 16MB`、`MAX_CHUNKS = 8`、`FREE(4, 25MB, 50MB)`、`PLUS(32, 128MB, 256MB)`、`forUser(user)`（`badgeType == "flaxia_plus"` で PLUS） |
| スタンプ上限 | `ui/settings/StampSettingsSection.kt` 定数 | Free 5 個、Flaxia+ 1000 個、名前最大 30 文字、画像最大 5MB |
| プロフィール編集上限 | `ui/account/ProfileEditViewModel.kt` 定数 | 表示名 50、自己紹介 200、アバター / ヘッダー 5MB、許可 MIME: JPEG / PNG / GIF / WebP |
| Vault | `data/vault/VaultManager.kt`（メモリのみ） | `VaultState`（`Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`）、VK（32 bytes）をメモリのみ保持しロック時に `fill(0)`、永続化なし。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語のみ |
| 下書き / 推薦プロファイル | Vault アイテム（`post_draft` / `recommendation_profile`） | 下書き保存上限 20 件（アプリ保存は visibility `public` 固定、非 public は読み込み不可）、ID は `base64url(16 bytes)` で `^[A-Za-z0-9_-]{10,40}$`、推薦プロファイル ID は `reco-profile-v1`（768 次元、TTL 15 分） |
| 予約投稿 | `util/ScheduledTime.kt` | 厳格 ISO 8601（明示オフセット）、妥当な暦日、未来、最大 365 日先、UTC `.SSSZ` 正規化 |
| バグ報告上限 | `ui/settings/BugReportDialog.kt` 定数 | 概要 100、詳細 5000、再現手順 2000、スクリーンショット 5MB |


### 7.9 Recommendation（`data/api/RecommendationModels.kt` / `util/RecommendationMath.kt`）

| 型 | フィールド / 定義 | 説明 |
|---|---|---|
| `EncodedVector` | `scale: Double`, `data: String` | int8 量子化ベクトル。`data` は標準 base64。復号は各バイトを符号付き int8 として `signed * scale` |
| `VectorMeta` | `dim: Int?`, `encoding: String?` | `vector_meta`。`dim` 未指定時は 768 次元として扱う |
| `RecommendedPostsResponse` | `posts: List<Post>`, `next_cursor` → `nextCursor: String?`, `vectors: Map<String, EncodedVector>`, `vector_meta` → `vectorMeta: VectorMeta?`, `base_scores` → `baseScores: Map<String, Double>` | `GET /api/posts/recommended` のレスポンス。`client_rank=1&include_vectors=1` 時にベクトル / base score を含む |
| `RecommendationProfile` | `v: Int = 1`, `dim: Int`, `vector: List<Double>`, `sourceCount: Int`, `sourceVersion: String`, `builtAt: String`, `model: String = "weighted-mean-v1"` | Vault アイテム `reco-profile-v1` の値。768 次元正規化ベクトル、TTL 15 分。JSON は camelCase、端末外へ出さない |
| `ProfileSource` | `post_id` → `postId`, `kind`, `weight: Double`, `created_at` → `createdAt: String?`, `vector: EncodedVector?` | 推薦プロファイルソース（自分のインタラクションシグナル / Crowd 埋め込み基盤の公開投稿埋め込み） |
| `ProfileSourcesResponse` | `v: Int`, `dim: Int`, `encoding: String?`, `sources: List<ProfileSource>`, `source_version` → `sourceVersion: String` | `GET /api/recommendations/profile-sources` のレスポンス |

- `util/RecommendationMath.kt`: `RECOMMENDATION_VECTOR_DIM = 768`、`RECOMMENDATION_PROFILE_TTL_MS = 15 分`、`MAX_VECTOR_DIM = 4096`。
- `decodeEncodedVector(encoded, dim?)`: 非有限 / 負の scale、空 / 不正 base64、空データ、4096 超、dim 不一致を拒否して `null`。
- `cosineSimilarity` / `normalizedCosine`（cosine [-1,1] を [0,1] へ写像）/ `normalizeVector` / `weightedMeanVector`（dim 不一致・非正 / 非有限 weight・非有限値を無視して加重平均 → L2 正規化）。
- `isValidRecommendationProfile` / `buildRecommendationProfile(response, now)`（`weighted-mean-v1`、ソースから正規化プロファイルを構築）。
- `rankCandidates(items, profile, getVector, getBaseScore, limit, personalWeight = 0.45, mmrLambda = 0.75, maxPerAuthor = 2)`: base score を [0,1] にクランプ、プロファイルありは `(1 - personalWeight) * base + personalWeight * normalizedCosine`、MMR `lambda * combined - (1 - lambda) * maxSimilarity`、著者ごと最大 2 件、安定タイブレーク。プロファイルなし / ベクトル欠損時は base score 順（サーバー順）を保持。
- タイムライン `TimelineViewModel` はバッチキュー、ID 重複排除、世代ガード、バッチ末尾の次カーソル解決、認証 / Vault 解除状態変化時のおすすめタブ再取得を行う。

### 7.10 Vault（`data/api/VaultModels.kt` / `data/vault/VaultCrypto.kt` / `VaultManager.kt`）

| 型 | フィールド / 定義 | 説明 |
|---|---|---|
| `VaultKdfParams` | `alg: String = "PBKDF2-SHA256"`, `iterations: Int = 600_000` | KDF パラメータ。エンベロープ検証は 100,000..10,000,000、導出自体は 1..10,000,000 を受け付ける |
| `VaultDevice` | `id`, `label`, `state`, `created_at?` | デバイス情報（参照表示のみ） |
| `VaultKeysResponse` | `enabled`, `salt?`, `recovery_salt?`, `kdf_params?`, `wrapped_vk?`, `recovery_blob?`, `vk_version?`, `devices` | `GET /api/vault/keys` |
| `VaultItem` | `id`, `item_key_wrapped`, `payload`, `kind`, `vk_version`, `created_at?`, `updated_at?` | `GET /api/vault/items?kind=` の要素 |
| `VaultItemsResponse` | `items: List<VaultItem>` | 一覧レスポンス |
| `SaveVaultItemRequest` | `item_key_wrapped`, `payload`, `kind`, `vk_version` | `PUT /api/vault/items/:id` リクエスト |
| `VaultItemCiphertext` | `itemId`, `itemKeyWrapped`, `payload` | クライアント暗号化結果（ワイヤー値は `base64(iv).base64(ciphertext)`） |
| `VaultDraft` | `id`, `text`, `savedAt: Long`（epoch ms）, `visibility: String = "public"` | 下書きの平文値 |
| `StoredVaultDraftEnvelope`（internal） | `format: Int = 1`, `kind: String = "post_draft"`, `value: VaultDraft` | Web 互換の暗号化ペイロード平文 JSON。visibility は `public` / `unlisted` / `private` / `direct`、未知値は `private`、欠損は `public` |
| `StoredRecommendationEnvelope`（internal） | `format: Int = 1`, `kind: String = "recommendation_profile"`, `value: RecommendationProfile` | Vault 推薦プロファイルのペイロード |
| `VaultState` | `Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)` | `VaultManager.state: StateFlow<VaultState>` |
| `VaultErrorKind` | `WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `VAULT_DISABLED` / `LOCKED` / `KEY_CHANGED` / `NOT_FOUND` / `NETWORK` / `GENERIC` | `VaultException(kind, message, cause)` の種別 |

- `VaultCrypto`: `VAULT_KEY_BYTES = 32`、`VAULT_SALT_BYTES = 16`、`VAULT_IV_BYTES = 12`、`DEFAULT_KDF_ITERATIONS = 600_000`、AAD コンテキスト `CONTEXT_VK_PASSWORD = "flaxia.vault.vk.v1"` / `CONTEXT_VK_RECOVERY = "flaxia.vault.vk.recovery.v1"` / `CONTEXT_ITEM_KEY = "flaxia.vault.itemkey.v1"` / `CONTEXT_PAYLOAD = "flaxia.vault.payload.v1"`（アイテムは `:itemId` 連結）。`deriveKek` は UTF-8 パスワードバイトに対する手動 PBKDF2-HMAC-SHA256（32 bytes）。`unwrapVaultKeyWithPassword` / `unwrapVaultKeyWithRecovery` はエンベロープ形状を KDF 前に検証し、誤パスワード / 誤フレーズは `WrongVaultSecretException`。`encryptItem` / `decryptItem` はランダム 32 bytes のアイテム鍵を VK でラップし、ペイロードをアイテム鍵で暗号化する。`newItemId()` は 16 バイトの base64url（パディングなし、22 文字）。`normalizeRecoveryPhrase` は NFKD + trim + 空白畳み込み、`isValidRecoveryPhrase` は 12/15/18/21/24 語の語数のみを検証（BIP-39 ワードリスト / チェックサムなし）。
- `VaultManager`: `refreshStatus()` で `/api/vault/keys` を取得し `Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)` を更新。`unlockWithPassword` / `unlockWithRecoveryPhrase` は `Dispatchers.Default` で KEK 導出・VK 展開し、メモリにのみ保持。鍵状態は鍵世代カウンタ（`keyGeneration`）と同期して更新し、ロック / ログアウト後に遅れて完了した解除は採用しない（stale unlock を破棄）。`lock()` で VK を `fill(0)` してクリアし `Locked`（Vault 無効時は `Disabled`）。`listDrafts` は `savedAt` 降順で復号できた全下書きを返し、壊れた / 復号不能な項目は項目単位でスキップする（`KEY_CHANGED` / `Cancellation` は伝播）。UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`。`saveDraft` / `deleteDraft` / `deleteAllDrafts` / `newDraftId`。`getRecommendationProfile(force)` はメモリキャッシュ（15 分）→ Vault 保存プロファイル（`reco-profile-v1`、dim・vkVersion 検証、15 分 TTL）→ 必要に応じて `profile-sources` から再構築・暗号化保存（再構築プロファイルは dim 768 を必須とし、不一致は破棄。保存 409 等の失敗でもフィードを壊さずメモリベクトルを維持）。ソース取得失敗時は失効済み保存プロファイルへフォールバック。Vault ロック中は `null`。鍵・パスワード・フレーズ・平文はログ出力しない。解除ダイアログは送信直後にパスワード / リカバリーフレーズ入力をクリアする。

### 7.11 予約投稿（`util/ScheduledTime.kt` / `PostModels.kt`）

| 型 | フィールド / 定義 | 説明 |
|---|---|---|
| `Post.status` / `Post.scheduled_at` | `String?` / `String?` | 予約投稿は `status = scheduled`、`scheduled_at` に ISO 8601 UTC 日時 |
| `ScheduledPostsResponse` | `posts: List<Post>` | `GET /api/posts/scheduled`（`scheduled_at` 昇順） |
| `ScheduledTimeResult` | `Valid(isoUtc: String)` / `Invalid(message: String)` | `validateScheduledAt(input, now)` の結果 |
| `MAX_SCHEDULE_AHEAD_DAYS` | `365L` | 予約可能な最大先日数 |

- `validateScheduledAt(input, now = Instant.now())`: 厳格な ISO 8601 日時（`YYYY-MM-DDTHH:mm[:ss][.SSS]` + `Z` または `±HH:MM` の明示オフセット）のみ許可。月 / 日（うるう年含む）/ 時 / 分 / 秒 / オフセット範囲を検証し、現在より未来・最大 365 日先まで。成功時は UTC の `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`（`.SSSZ`）に正規化。エラーは日本語（「予約日時を指定してください」「予約日時の形式が正しくありません…」「予約日時が正しい日時ではありません」「予約日時は未来の日時を指定してください」「予約日時は1年以内に指定してください」）。
- `formatLocalDateTimeForSchedule(dateTime, zone)`: コンポーザーのローカル日時ピッカー値をオフセット付き ISO 8601 文字列へ変換。
- `formatScheduledDateTime(iso, zone)`: 端末タイムゾーンで `yyyy/MM/dd HH:mm` に整形（解釈不能時はトリム済み入力をそのまま返す）。

## 8. 画面遷移

### 8.1 ナビゲーション構成

Navigation Compose で単一 Activity 内にルートを定義する。ルート名・引数定義・遷移ヘルパーは各 feature の `*Routes.kt`（`TimelineRoutes.kt` / `ThreadRoutes.kt` / `ProfileRoutes.kt` / `NotificationsRoutes.kt` / `SettingsRoutes.kt` / `ScheduledRoutes.kt` / `ArcadeRoutes.kt` / `SearchRoutes.kt` / `SavedRoutes.kt`）が所有し、`ui/navigation/FlaxiaNavHost.kt` は統合担当がそれらを接続する。ボトムバーは ホーム（タイムライン）/ アーケード / 通知 / 設定 の 4 タブ。`SettingsRoutes.ROUTE = "settings"`、`SettingsRoutes.PROFILE_EDIT_ROUTE = "account/edit"`（ProfileEdit の互換ルート名）、`ScheduledRoutes.ROUTE = "scheduled"`。専用のマルチプレイルートは持たない（`multiplayer/{postId}` は削除済み）。

```text
Timeline (start) ← ホーム（タブ: おすすめ / フォロー中 / 全体。既定おすすめ）
 ├─ Bottom bar: ホーム / アーケード / 通知 / 設定
 ├─ 検索アイコン ──────────────▶ Search
 │                               ├─ 投稿 / ユーザー / タグ / ゲーム（4 タブ）
 │                               └─ Post タップ ─▶ Thread / Profile / GamePlayer
 ├─ Post タップ ──────────────▶ Thread(postId)
 │                               ├─ 返信入力 ─成功─▶ Thread へ戻る
 │                               ├─ 所有者のみ 編集 / 削除（確認ダイアログ）
 │                               ├─ ログイン中 & 他人 通報（ReportPostDialog）
 │                               ├─ ログイン中 & 非コンパクト リンクプレビュー
 │                               └─ ユーザー名 / アバター ─▶ Profile(username)
 ├─ FAB（新規投稿）───────────▶ Timeline 内の ComposerSheet（添付可 / 予約投稿チップ / 下書き保存・読み込み）─成功─▶ タイムライン更新（予約投稿時は一覧のみ）
 ├─ TopAppBar 予約投稿（ログイン中）─▶ Scheduled（scheduled）
 ├─ 投稿者アバター / 名前 ─────▶ Profile(username)
 ├─ 投稿カードの「ゲームをプレイ」▶ GamePlayer(postId)
 │                               ├─ SWF or サンドボックス（投稿メタデータで判定）
 │                               ├─ サンドボックス JS ブリッジ（1 ページ 1 回）─▶ 未ログイン案内 or 公式 https://flaxia.app/arcade/<postId>（同一 WebView ハンドオフ / Web モードバナー）
 │                               └─ コメント ─▶ Thread(postId)
 ├─ アーケード（VerticalPager 縦スワイプフィード）
 │    ├─ ページタップ / プレイ ─▶ GamePlayer(postId)
 │    ├─ 右側レール: Fresh / コメント（スレッド）/ Bookmark / 共有（外部ブラウザ）
 │    └─ 作成者アバター / 名前 ─▶ Profile(username)
 ├─ 通知タブ
 │    └─ 通知タップ ──────────▶ Thread(postId)（post_id がある場合）
 ├─ 設定タブ（Settings, settings）
 │    ├─ 未ログイン時 ─▶ ログイン / 新規登録（システムブラウザ）─▶ ディープリンクで復帰
 │    ├─ ログイン済み ─▶ プロフィールカード、プロフィールを見る
 │    ├─ プロフィールを編集 ─▶ ProfileEdit（account/edit）─▶ PATCH multipart / avatar / titles
 │    ├─ 保存した投稿 ─▶ Saved
 │    ├─ 予約投稿 ─▶ Scheduled（scheduled）
 │    ├─ 表示（テーマ 3 択）─▶ AppPreferences 即時反映・永続化
 │    ├─ 通知（バックグラウンド通知トグル + 権限要求）─▶ WorkManager（15 分間隔）
 │    ├─ Vault（状態 / パスワード・リカバリーフレーズ解除 / ロック）─▶ VaultSettingsSection
 │    ├─ カスタムスタンプ管理 ─▶ StampSettingsSection（作成 / 削除）
 │    ├─ Flaxia Crowd ─▶ 同意シート WebView（未確認時）─▶ CrowdBackgroundService
 │    ├─ サポート：バグを報告 ─▶ BugReportDialog（ログイン中）
 │    ├─ アプリ情報（バージョン / ライセンス / Flaxia / GitHub）
 │    └─ ログアウト（確認ダイアログ）─▶ LoggedOut / 未ログイン状態へ（Vault 自動ロック）
 ├─ 通知タップ（EXTRA_OPEN_NOTIFICATIONS）─▶ Notifications
 ├─ Crowd 通知タップ（EXTRA_OPEN_SETTINGS）─▶ Settings
 └─ フォロー中タブ / 各トグル / リアクション / 投票 / 編集 / 削除 / フォロー / 下書き / 予約投稿（未ログイン時）─▶ Settings（ログイン導線）
```

ルート一覧（定義は各 feature の `*Routes.kt`、接続は `ui/navigation/FlaxiaNavHost.kt`）:

| ルート | 引数 | 画面 |
|---|---|---|
| `timeline` | なし | TimelineScreen（`TimelineRoutes.kt`、ホームタブ） |
| `arcade` | なし | ArcadeScreen（`ArcadeRoutes.kt`、アーケードタブ） |
| `game/{postId}` | `postId` | GamePlayerScreen（`ArcadeRoutes.kt`、4 引数。サンドボックス連携マルチプレイの公式 Web ハンドオフを内包） |
| `notifications` | なし | NotificationsScreen（`NotificationsRoutes.kt`、通知タブ） |
| `settings` | なし | SettingsScreen（`SettingsRoutes.kt`、設定タブ。旧アカウント UIを置換。Vault セクション含む） |
| `account/edit` | なし | ProfileEditScreen（`SettingsRoutes.PROFILE_EDIT_ROUTE`。`ui/account` に配置） |
| `scheduled` | なし | ScheduledScreen（`ScheduledRoutes.kt`、予約投稿一覧） |
| `thread/{postId}` | `postId` | ThreadScreen（`ThreadRoutes.kt`） |
| `profile/{username}` | `username` | ProfileScreen（`ProfileRoutes.kt`） |
| `search` | なし | SearchScreen（`SearchRoutes.kt`） |
| `saved` | なし | SavedScreen（`SavedRoutes.kt`） |

新規投稿（ComposerSheet）、Vault 下書きパネル（`TimelineDraftsPanel`）、返信入力は独立したルートを持たず、それぞれ Timeline 画面と Thread 画面の UI として実装する。保存済みの下書き読み込みは public の下書きのみコンポーザー本文へ反映し、添付・予約日時をクリアする（非 public はコンポーザーを開かず日本語メッセージで拒否）。プロフィール編集は `ui/account/` パッケージ内にあり、ルートは `account/edit`。Crowd の同意シートと Vault 解除ダイアログは独立ルートではなく `CrowdSettingsSection` / `VaultSettingsSection` 内の全画面 `Dialog` として実装する。

### 8.2 ディープリンク

`MainActivity`（`launchMode="singleTask"`）が `onCreate` と `onNewIntent` の両方で Intent を処理する。`flaxia://auth/callback` を受け取った場合:

1. scheme が `flaxia` であることを確認し、`AuthRepository.handleAuthCallback(rawUrl)` → `AuthManager.handleCallback` に渡す。
2. `Pkce.parseAuthCallback` で scheme / host / path / `code` / `state` を検証し、保存済み `state` と一致する場合のみ `exchange` → `GET /api/me` を実行する。
3. 成功時は `AuthState.LoggedIn` になり、元の画面（通常は設定タブ）へ戻る。失敗時は `AuthState.LoggedOut` + `lastAuthError` を設定画面のアカウントセクションに表示する。

### 8.3 ログイン導線

- 未ログインで認証必須操作を行った場合、操作を中断して `settings` ルートへ遷移する。ログイン完了後は元の画面へ戻せる。
- フォロー中タブは未ログイン時に「ログインしてフォロー中を見る」旨の空状態とログインボタンを表示する（401 を都度連打しない）。おすすめタブは未ログインでもサーバー順フィードを表示する。
- 保存一覧・プロフィール編集・リアクション / 投票 / 編集 / 削除・通報・下書き・予約投稿なども未ログイン時はログイン導線またはログイン要求メッセージを表示する。予約投稿画面はログイン案内と戻る操作を表示し、ゲームプレイヤーのサンドボックス連携マルチプレイは未ログイン時にログイン案内 AlertDialog を表示する。予約投稿の作成ボタンはログイン中のみ TopAppBar に表示する。

### 8.4 通知タップ / Crowd 通知タップからの遷移

バックグラウンド通知の `PendingIntent` は `MainActivity` 向けの Intent に `NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS = "open_notifications"`（true）を付与する。`MainActivity` の `onCreate` / `onNewIntent` で extra を検出すると extra を削除し、`openNotificationsSignal` をインクリメントして `FlaxiaNavHost`（`FlaxiaPulseRoot`）の `LaunchedEffect` 経由で `notifications` ルートへ遷移する。

Crowd バックグラウンドサービスの通知タップは `CrowdBackgroundController.EXTRA_OPEN_SETTINGS = "open_settings"`（true）を付与し、`MainActivity` が extra を消費して `openSettingsSignal` をインクリメントし、`settings` ルートへ遷移させる。

### 8.5 テーマ切替

設定画面の「表示」セクションの `SingleChoiceSegmentedButtonRow` で `ThemeMode` を選ぶと、`AppPreferences.setThemeMode` が即時に StateFlow を更新して `flaxia_app_prefs` に保存する。`MainActivity` が `themeMode` を購読して `FlaxiaPulseTheme(darkTheme = ...)` を再構成する。ログイン URL の `theme` 引数も現在のテーマ（SYSTEM は端末設定）に合わせる。

### 8.6 ゲームプレイヤー / サンドボックス連携マルチプレイ

- `GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` は `GamePlayerViewModel.load(postId)` で投稿メタデータを取得し、`Post.swfKey` が `swf/` で始まるかで SWF / サンドボックスの URL と JS を切り替える。TopAppBar は 戻る / コメント（スレッド）/ 更新（専用の「マルチプレイ」ボタンは M7 で削除）。フルスクリーンは `onShowCustomView` のカスタムビューを `Box` 上に重ね、`BackHandler` で閉じる。
- サンドボックスモードでは WebView に `@JavascriptInterface` の `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`WebView.post` でメインスレッドへ）を追加し、`onPageFinished` で `MULTIPLAYER_BRIDGE_JS` を注入して `window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` を監視する。ブリッジ / メッセージは 1 ページ読み込みにつき 1 回だけ処理し（1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセット）、非 Web モードでは読み込み前に stale `session` Cookie を CookieManager から削除する。
- ハンドオフ時は `AuthState` と `CookieStore.sessionCookieValue()` を確認し、未ログインなら日本語のログイン案内 AlertDialog（設定タブのアカウント + 閉じる）を表示する。ログイン中 + セッション Cookie ありなら `session=<value>; Path=/; Domain=flaxia.app; Secure; HttpOnly` を CookieManager に同期（flush、値はログに出さない）し、同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替える（`multiplayerMode` 状態）。公式 Web の `MultiplayerManager` がルーム / チャット / 準備 / WebRTC P2P / リレーを処理する。
- Web モードでは小さなバナー「公式 Web のマルチプレイ画面」を表示し、サンドボックス フォーカス JS / SWF 用 JS は注入しない。許可リスト（`flaxia.app` / `*.flaxia.app`、ゲームプレイヤーは `sandbox.flaxia.app` も含む）、外部 http(s) の外部ブラウザ委譲、プログレス / エラー / ライフサイクル / `BackHandler` は維持する。破棄時に `session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly` で WebView の Cookie を削除 + flush し、`stopLoading` / `about:blank` / `destroy` する。
- 専用の `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` / `onOpenMultiplayer` は削除済み。ネイティブ WS / ロビーは実装しない（上流 `/api/multiplayer/*` と `wss` は参照のみ）。

### 8.7 ブラウザ起動の失敗

設定画面のログイン / 外部リンク起動では `ActivityNotFoundException` 等を捕捉し、`ブラウザを開けませんでした` を Snackbar 表示する。ゲームプレイヤー / 公式 Web マルチプレイのエラーオーバーレイやアーケード共有アクション（`arcade_share_open_failed`）では外部ブラウザ起動失敗時にメッセージを表示する。

## 9. ページネーションとカーソル

- タイムライン（おすすめ / フォロー中 / 全体 / ユーザー投稿）はすべてカーソル方式のページネーションを使う。
- おすすめのクライアントランキング（ログイン中 + Vault 解除 + 推薦プロファイルあり）は `limit=40&client_rank=1&include_vectors=1&cursor=...` のレスポンスをバッチとしてキューに溜め、ローカルに `rankCandidates` を適用して 20 件程度のページ単位で返す。ID で重複排除し、同一カーソルの無限ループを避け、世代ガードで古い応答を破棄する。プロファイルなし / Vault ロック中 / API エラー時は `client_rank` なしのサーバー順ページネーションへフォールバックする。
- 初回読み込み: `GET /api/posts?limit=20`（Following は `following=true`、ユーザー投稿は `username=<name>` を併用）。`cursor` は付けない。
- 追加読み込み: 直前のレスポンスの `next_cursor` を `cursor` クエリに設定して呼び出す。`next_cursor` が null または空文字なら終端とみなし、それ以上読み込まない。
- 保存済み投稿（`GET /api/bookmarks` / `GET /api/freshs`）とタグ投稿（`GET /api/tags/:tag/posts`）は **camelCase** の `nextCursor` を `cursor` にそのまま渡し、null / 空で終端。画面ごとにタブ切り替え時にリストとカーソルをリセットする。
- アーケードはログイン中 `GET /api/games?recommended=true&limit=20&offset=...`、未ログイン時は `GET /api/games?shuffle=true&limit=20&offset=...&token=...` を使う。初回は `offset` / `token` なし、追加読み込みでは前回レスポンスの `offset` / `token` を渡し、`hasMore` が false なら終端。末尾手前で先読みし、取得結果は実効 ID `postId.ifBlank{id}` が空のゲームを除外してから重複排除して連結する。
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
- バックグラウンド通知は WorkManager の周期処理（15 分間隔、`NetworkType.CONNECTED`、一意名 `flaxia_notification_poll`、`ExistingPeriodicWorkPolicy.UPDATE`）で `GET /api/notifications` を取得する。初回実行時は最新通知の `created_at`（通知がなければ現在時刻）を最終確認時刻として保存し、通知は出さない。以降は最終確認時刻より新しい未読通知があれば要約のローカル通知（チャンネル `flaxia_notifications`、小アイコン `ic_stat_notification`、通知 ID 1001）を投稿し、最終確認時刻を更新する。5xx / `IOException` は `Result.retry()`、その他は成功扱い。FCM は使用しない。有効化トグルは設定画面にあり、Android 13 以降は `POST_NOTIFICATIONS` の許可がない限り通知を投稿しない。
- リンクプレビューは URL キーのインメモリキャッシュ（最大 100 件、上限超過で全消去）、カスタムスタンプ一覧は 5 分 TTL のプロセスキャッシュ（`StampCache`）を使用する。

## 10. エラー処理・オフライン挙動

### 10.1 方針

- **オフラインキャッシュやミューテーションキューは持たない。** ネットワーク操作はオンライン前提とし、失敗時はエラー表示とリトライで対応する。書き込み（投稿・返信・トグル・フォロー）はキューに積まず、その場で失敗をユーザーに伝える。
- すべての HTTP 呼び出しを `ApiException` に正規化し、ViewModel がユーザー向けメッセージへ変換する。
- 画面ごとに `error` と `isLoading` を UI 状態に持ち、初回読み込み失敗は画面中央のエラー + 再試行、追加読み込み失敗はリスト下部のエラー + 再試行、操作失敗は `Snackbar` またはダイアログ内エラーで通知する。
- 401 を受けた場合は `authedCall` 経由の呼び出しのみ `AuthState` を `LoggedOut` に遷移させ、ログイン導線を表示する（フォロー中タブは未ログイン表示に切り替える）。プレサインドストレージへの PUT（`uploadBinary` / `uploadPart` / `finalizeChunkedUpload`）は `authedCall` を通さないため、ストレージの 401 でセッションを破棄しない。おすすめ投稿取得は任意認証のため 401 でセッションを破棄せず、サーバー順フィードへフォールバックする。
- 403 `plus_required` は「Flaxia+ 限定の機能です」、403 `title_not_owned` は「選択した称号を装備できません」、409 スタンプ重複は専用メッセージへ変換する。
- 429 を受けた場合はメッセージを表示し、同一操作の連打を抑える（可能なら `Retry-After` を尊重）。
- 410 `authentication_moved` は PKCE フローを使っていれば発生しないが、受信時は「ログイン方式が変更されました。再度ログインしてください」と表示して設定タブへ誘導する。
- トグル操作（Fresh / Reload / Bookmark）は楽観的に UI を更新し、失敗時に元の状態へロールバックしてエラーを表示する。連打時は進行中のリクエストを無視するか順次処理する。リアクション・アンケート投票はレスポンスの `reactions` / `options` / `userVote` で該当投稿を更新し、二重実行を抑止する。
- 投稿・返信は送信中にボタンを無効化し、二重送信を防ぐ。失敗時は入力内容を保持したままエラーを表示する。添付の読み込み失敗・サイズ超過・件数超過・合計超過はタップ時 / 送信前にエラー表示する。アップロードは `UploadTooLargeException` / `UploadReadException` / `IOException` / `ApiException` をそれぞれ適切なメッセージに変換する。
- 編集・削除は自分の投稿のみメニューを表示し、削除前に確認ダイアログを出す。編集失敗時はダイアログを閉じずエラーを表示し、削除成功時は一覧から除去（スレッドでは前画面へ戻る）する。
- リンクプレビューは失敗時に何も表示しない。通報・バグ報告・スタンプはダイアログ内にエラーを表示し、必要なら再試行可能にする。
- ゲームプレイヤー（サンドボックス連携マルチプレイの公式 Web 含む）/ Crowd 同意シートは main-frame のエラー / HTTP≥400 でオーバーレイ（再試行 / 外部ブラウザ）を表示する。サンドボックスの一部レガシー HTML 投稿の 404 はサンドボックス側のエラーピルが表示される。
- Vault エラーは `VaultException` の種別（`WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `VAULT_DISABLED` / `NOT_FOUND` / `NETWORK` / `GENERIC`）ごとに日本語メッセージへ変換する。保存の 409 は `KEY_CHANGED` として再ロックし、下書き一覧の鍵不一致も同様に扱う。削除の 404 は無視する。
- 予約投稿は日時検証エラーを日本語で表示し、送信失敗時は入力と予約日時を保持する。一覧で 409（すでに公開済み）・404（削除済み）・401（ログイン要求）を表示し、成功時は一覧を更新する（公開時は「予約投稿を公開しました」、削除時は「予約投稿を削除しました」）。
- おすすめクライアントランキングのバッチ取得失敗は保存済みフィードを維持してサイレントにフォールバックし、初期取得自体が失敗した場合はサーバー順フィードのエラー表示 / 再試行へ切り替える。
- バックグラウンド通知の Worker は 5xx と `IOException` で `Result.retry()`、その他の失敗は成功扱い。通知権限が拒否された場合は通知を投稿せず、画面側で許可を促すメッセージを表示する。
- Crowd のバックグラウンド開始失敗（FGS 開始不可など）は `setEnabled` が false を返し、`background_enabled=false` に戻して「開始できませんでした」を表示する。`onRenderProcessGone` ではクラッシュせず無効化して停止する。

### 10.2 入力検証

- 投稿・返信テキストは 1–200 文字（`util/PostText.kt`）。空白のみの入力は送信不可。文字数は Kotlin の `String.length`（UTF-16 コード単位、JavaScript の `.length` と同等）で数え、サーバー側の制限と一致させる。改行を含む場合はカウンターに反映する。
- 200 文字を超える入力は送信ボタンを無効化し、残り文字数（超過時は超過分）を表示する。
- 投稿添付は画像・音声・動画・PDF（ドキュメント）のみ。件数・ファイルサイズ・合計サイズは `UploadLimits.forUser(user)`（Free 4 / 25MB / 50MB、Flaxia+ 32 / 128MB / 256MB）。返信添付は 1 件、ファイルサイズ上限はプランに従う（Free 25MB / Flaxia+ 128MB）。MIME タイプは ContentResolver と拡張子から判定し、種類を `image` / `audio` / `video` / `document` に対応付ける。読み込みは `readBytesBounded` で上限 + 1 バイト。
- プロフィール編集は表示名（トリム後）1–50 文字、自己紹介 0–200 文字。アバター・ヘッダーは 5MB 以下かつ `image/jpeg` / `image/png` / `image/gif` / `image/webp`。ヘッダー削除は `remove_header=true`。表示名色は 12 色パレット + デフォルトのみで、非 Plus は選択不可（403 `plus_required` を表示）。称号は取得済み一覧にある ID のみ選択可能（それ以外は `title_not_owned` 相当のエラー）。
- リンクプレビューは `http://` / `https://` のみ抽出・外部ブラウザ起動。`LinkText.extractFirstUrl` は日本語句読点・引用符・括弧で停止し、ASCII 括弧の釣り合いを保つ。
- 通報はカテゴリ必須、`copyright` は作品説明（1–2000 文字）・メール形式・宣誓チェックが必須。自分の投稿には通報メニューを出さない。
- バグ報告は概要（1–100）・詳細（1–5000）必須、再現手順 ≤2000、公開同意必須、スクリーンショット添付時は公開同意が必要、画像は 5MB 以下の PNG / JPEG / WebP / GIF。feature は 7 選択肢（未選択 = `""`）。診断情報はチェック時のみ JSON 生成。
- カスタムスタンプは名前 1–30 文字の `[A-Za-z0-9_]`（入力時にフィルタ）・画像 5MB 以下の JPEG / PNG / GIF / WebP。作成数上限（Free 5 / Flaxia+ 1000）で追加ボタンを無効化。
- アンケートは期限切れ（`expired`）または未ログイン時は投票不可。投票済みでも期限前は別の選択肢へ変更できる。
- ユーザー名等のパス引数は `URLEncoder` / `HttpUrl.Builder.addPathSegment` で安全にエンコードする。タグ検索の `#` は送信前に除去する。
- Vault のパスワードは空を拒否し、KDF 反復は導出 1..10,000,000 / エンベロープ 100,000..10,000,000、salt 16 bytes / VK 32 bytes / IV 12 bytes / wrapped 形式 `base64(iv).base64(ciphertext)` を検証する。リカバリーフレーズは NFKD 正規化後の語数が 12/15/18/21/24 のみ許可。下書きは本文非空、アプリからの保存は visibility `public` 固定で、非 public の下書きは読み込みを拒否（削除は可）、visibility を `public` / `unlisted` / `private` / `direct` に正規化（未知値は `private`）、保存上限 20 件、ID は `^[A-Za-z0-9_-]{10,40}$`。
- 予約投稿は `util/ScheduledTime.kt` で厳格な ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先を検証し、UTC `.SSSZ` へ正規化して送信する。コンポーザーは 2 段階ピッカーでローカル日時を選び、`formatLocalDateTimeForSchedule` でオフセット付き文字列へ変換してから検証する。
- アーケードのゲームは実効 ID `postId.ifBlank{id}` が空のものを除外してから重複排除する。共有 URL は `https://flaxia.app/arcade/<postId>` の固定ベースに投稿 ID を付ける。

## 11. パフォーマンス・軽量性方針

- **依存最小化**: 必須ライブラリのみ（Compose、Lifecycle / Navigation、OkHttp、kotlinx.serialization、Coroutines、Coil、WorkManager）。Retrofit、Hilt / Koin、Room、Firebase / FCM 等は導入しない。Material Icons は `material-icons-core` のみを使う。WorkManager はバックグラウンド通知ポーリング専用に限定し、Crowd は依存を追加せず Android の Foreground Service を使う。
- **単一モジュール**: `app` のみ。ビルド設定と依存管理を `gradle/libs.versions.toml` に集約する。
- **APK サイズ**: リリースビルドで R8（`isMinifyEnabled = true`、`isShrinkResources = true`）を有効化し、不要リソースを削減する。Coil は必要なコンポーネントのみを使い、アニメーション画像等の不要な拡張は追加しない。署名なしリリース APK（`app-release-unsigned.apk`）を出力する（サイズは依存追加に伴い変動する）。
- **画像**: Coil 3 + OkHttp ネットワーク層を利用し、メモリ / ディスクキャッシュを活用する。一覧では `AsyncImage` に表示サイズを指定してデコード負荷を抑え、アバターは円形クロップの共通コンポーネントにする。プレースホルダー / エラー画像を設定する。ゲームサムネイル・アンケート画像・スタンプ画像も同じく Coil で表示する。
- **ゲームプレイヤー**: WebView はゲームプレイヤー（サンドボックス連携マルチプレイの公式アーケード含む）/ Crowd 系画面でのみ使用し、ゲームプレイヤーは `sandbox.flaxia.app` / `flaxia.app` の許可リストに限定する。画面破棄時にクライアント / ChromeClient を外し `stopLoading` / `about:blank` / `destroy` で解放し、ファイル / コンテンツアクセスを無効化する。ライフサイクルに応じて `onPause` / `onResume` し、不要なスクロールバー / オーバースクロール / 長押しを無効化する。
- **アーケード**: `VerticalPager`（1 ページ 1 ゲーム）で全画面サムネイルを表示し、末尾手前で次ページを先読みする。`LazyColumn` と同様にページ単位のキーを使い、実効 ID `postId.ifBlank{id}` が空のゲームは除外し、重複を除いて連結する。
- **Vault / おすすめ**: PBKDF2-HMAC-SHA256 の導出と AES-GCM 処理、推薦プロファイルの構築 / ランキングは `Dispatchers.Default` で行いメインスレッドをブロックしない。VK はメモリのみに保持し、ロック時に即時ゼロ化。推薦プロファイルはメモリ / Vault の 15 分 TTL キャッシュを使い、ベクトルは端末内に留める。
- **SWF プレイヤー**: main-frame のみ Cookie なしの専用 OkHttp クライアント（15 秒タイムアウト）で取得し、Ruffle 設定を注入して CSP を除去する。HTML 本文だけをメモリで書き換え、他のリソースは通常の WebView 読み込みに任せる。
- **サンドボックス フォーカスモード**: 注入 JS は CSS スタイルを直接変更（CSP の `style-src 'self'` 下でも動くよう `<style>` を注入しない）。`MutationObserver` と 500ms のタイマー（30 秒で停止）で DOM 変化に追従する。
- **リスト**: `LazyColumn` / `LazyVerticalGrid` に安定した `key`（投稿 ID、`postId` + インデックス等）を指定し、ページサイズは 20 件。スクロール末尾から一定件数手前で追加読み込みを開始する。
- **通信**: OkHttp のコネクションプールと HTTP/2 を共有する。ページネーションは 1 ページ 20 件に抑え、不要な再取得を避ける。リンクプレビューはインメモリキャッシュ（最大 100 件）、カスタムスタンプ一覧は 5 分キャッシュ。通知の前面ポーリングは画面表示中のみ 60 秒間隔、バックグラウンドは WorkManager の 15 分間隔（ネットワーク接続時）で、バッテリーと通信量を抑える。
- **アップロード**: ファイルは順次アップロードし、25MB 以下は単一 PUT（`readBytesBounded(25MB)`）、25MB 超は 16MB ずつ `ByteArray` に読み出してチャンク PUT（最大 8 パート）→ finalize。全体を一度にメモリへ載せず、宣言サイズがある場合は事前に上限超過を弾く。アップロード URL はレスポンスの値をそのまま使い、`https://flaxia.app` を基準に解決する。`IOException` / 5xx は指数バックオフで最大 3 回リトライ、4xx は即時失敗。
- **UI**: 状態は ViewModel の `StateFlow` に集約し、Composable の再コンポーズ範囲を最小化する。画像以外の重い処理をメインスレッドで行わない（ファイル読み込みは `Dispatchers.IO`）。テーマ切替は `AppPreferences.themeMode` の StateFlow 購読で即時反映し、再起動後も維持する。
- **Crowd**: オフスクリーン WebView は `RENDERER_PRIORITY_IMPORTANT` で優先度を上げ、`PARTIAL_WAKE_LOCK` で計算継続を補助する。モデルのダウンロード・通信・メモリ・バッテリー・発熱が大きいため、オプトイン + 警告表示 + 常駐通知の停止アクションを必須とする。ユーザーがトグル OFF または通知の停止を押したら即座にサービス・WebView・WakeLock を解放する。
- **起動**: 起動時に `GET /api/me` の結果を待たずにタイムライン（おすすめのサーバー順フィード）の取得を並行して開始できるようにする（未ログインでも閲覧可能なため）。ログイン済み + Vault 解除済みになればおすすめをクライアントランキングへ切り替える。

## 12. セキュリティ

- **認証情報の扱い**: セッション Cookie は HttpOnly で、OkHttp の `CookieJar` によりアプリ専用領域（`SharedPreferences` `MODE_PRIVATE`、`android:allowBackup="false"`）へ保存する。Cookie、PKCE verifier、state、パスワード、WebView に同期したセッション値等をログ・クラッシュレポート・UI・URL に出力しない。リリースビルドでは HTTP ロギングインターセプタを無効化し、デバッグ時もヘッダー（`Cookie`、`Set-Cookie`）は出力しない。
- **ディープリンク検証**: `flaxia://auth/callback` の受信時に scheme / host / path を検証し、`state` が保存値と一致しない限り `code` を交換しない。state は十分なエントロピー（例: 32 バイトの Base64URL）で生成し、使用後は破棄する。PKCE は S256 のみを使用する。
- **接続先の制限**: API は `https://flaxia.app`、認可画面は `https://auth.flaxia.app`、ゲームプレイヤーは `https://sandbox.flaxia.app/game-loader/player?post=<postId>` または `https://flaxia.app/api/ogp-player/<postId>`、サンドボックス連携マルチプレイのハンドオフ先 / アーケード共有は `https://flaxia.app/arcade/<postId>`、Crowd 同意シートは `https://flaxia.app/settings?category=crowd`、Crowd バックグラウンドは `https://flaxia.app/` のみを基本とする。WebView は `sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` への遷移のみ内部で許可し、それ以外の http(s) は外部ブラウザへ委譲、非 http(s) スキームはブロックする。ゲームプレイヤーで非公開 / 未公開投稿を読み込まない（公開ゲーム投稿の `postId` のみを渡す）。ユーザー入力や API レスポンス由来の URL をそのまま外部ブラウザで開かない（添付 URL は `util/MediaUrls.kt` の固定ベース URL + キーで生成し、アップロード URL は `https://flaxia.app` を基準に解決する。リンクプレビュー / スタンプ / 称号の外部 URL は `http(s)` のみ開く / 表示し、スタンプ URL は `MediaUrls.resolveUrl` を通す）。WebView は `allowFileAccess = false`、`allowContentAccess = false`、JavaScript / DOM Storage のみ有効化し、ファイルアクセスや任意の HTTP コンテンツ読み込みを許可しない。平文 HTTP は使用しない（`usesCleartextTraffic="false"`）。
- **WebView セッション同期**: ゲームプレイヤーのサンドボックス連携マルチプレイ（公式 `https://flaxia.app/arcade/<postId>` へハンドオフした Web モード）と Crowd 同意シートだけが `CookieStore.sessionCookieValue()` を WebView の CookieManager に `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` で同期し `flush()` する。値はログに出さず、画面破棄時に `session=; Max-Age=0; ...` で削除 + flush する。通常のサンドボックス / SWF モードはセッションを使用せず、読み込み前に `flaxia.app` 向け stale `session` Cookie を削除する（プロセス終了時の漏えい対策）。SWF の main-frame 取得は Cookie を持たない専用 OkHttp クライアントを使い、アプリの CookieJar を共有しない。
- **サンドボックス連携マルチプレイの JS ブリッジ**: `FlaxiaAndroidMultiplayer.connect(gameId, roomId)`（`@JavascriptInterface`、`WebView.post` でメインスレッド）と `MULTIPLAYER_BRIDGE_JS`（`window.message` の `MULTIPLAYER_CONNECT`）は 1 ページ読み込みにつき 1 回のみ処理し、1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセットする。未ログインはログイン案内のみ表示する。Web モードではフォーカス / SWF JS を注入せず、許可リスト・`allowFileAccess=false`・`allowContentAccess=false`・外部ブラウザ委譲を維持する。
- **Vault 暗号 / 鍵管理**: Vault はクライアント側（`data/vault/VaultCrypto.kt`、純 JVM/JCA）で完結する。パスワード / リカバリーフレーズ（UTF-8）から PBKDF2-HMAC-SHA256（既定 600,000 回、導出 1..10,000,000、エンベロープ 100,000..10,000,000）で KEK を導出し、AES-GCM-128 で VK（32 bytes）を展開する。AAD コンテキストは `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1` / `flaxia.vault.itemkey.v1:<itemId>` / `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式は標準 base64 の `base64(iv).base64(ciphertext)`、salt 16 / IV 12 bytes。VK / KEK / パスワード / リカバリーフレーズ / 平文下書きはログ・UI・クラッシュレポートに出さず、`SharedPreferences` 等へ永続化しない。VK はメモリのみに保持し、`lock()`・ログアウト・ユーザー名変更時に `fill(0)` でゼロ化する。Vault の有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリングは実装しない（公式 Web のみ）。
- **おすすめ / 推薦プロファイルのプライバシー**: 推薦プロファイル（768 次元、`reco-profile-v1`、TTL 15 分）は Vault に暗号化保存され、プロファイルベクトルは端末内のランキングにのみ使用してサーバーへ送らない。サーバーが返す `vectors`（int8 量子化）/ `base_scores` / `sources`（`profile-sources`）は端末内処理にのみ使い、ログへ出さない。未ログイン / Vault ロック中 / API エラー時はサーバー順フィードへフォールバックし、ユーザー操作を妨げない。
- **予約投稿の検証**: `util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット必須）・妥当な暦日（うるう年含む）・現在より未来・最大 365 日先を検証し、UTC `.SSSZ` に正規化してから送信する。予約投稿の編集 / 再スケジュール API は存在しない（編集はサーバーが 400）。
- **ログアウト時の Vault**: `AppContainer` が `authState` を購読し、`LoggedOut` またはログイン中ユーザー名の変更時に `vaultManager.lock()` を呼び、VK・キャッシュ・下書き表示を破棄する。
- **SWF の CSP 除去範囲**: `shouldInterceptRequest` は SWF プレイヤーの main-frame URL かつ SWF モードのときだけ応答を差し替え、CSP ヘッダのみ除去する。任意 URL のヘッダ改変や他サイトの CSP 無効化は行わない。Ruffle 設定とビューポート調整 JS は自前のレスポンス HTML にのみ注入する。
- **CSRF**: `Origin` ヘッダを付与しない（OkHttp の通常リクエストで通過する）。WebView による `Origin` 偽装や、認証必須 API に対する独自ヘッダ偽装は行わない。ゲームプレイヤーは通常の独立したサンドボックスオリジンのローダーであり、アプリのセッションは使用しない（公式アーケードへのマルチプレイハンドオフ後の Web モードのみ HttpOnly Cookie を同期）。
- **ログアウト**: `POST /api/auth/logout` 後にローカル Cookie を確実に削除し、Vault をロックする。旧セッションの遅延 401 は `sessionVersion` ガードで新セッションを破棄しない。
- **アップロード / ローカル通知 / ファイル読み込み**: 添付・アバター・ヘッダー・スクリーンショット・スタンプの生バイナリやパス、Cookie をログに出力しない。アップロードはユーザーが選択したファイルのみを送信し、クライアント側の件数 / サイズ / MIME 制限（`UploadLimits`、`BoundedRead`）を適用する。通知の有効化状態と最終確認時刻は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_push_prefs`）に保存し、秘匿情報を含めない。
- **Crowd**: オプトインは設定画面のトグルと公式設定ページでの同意が必須。同意シートには開示文（モデルのダウンロード・通信・メモリ・バッテリー・発熱）を表示する。同意状態は `flaxia_crowd_prefs` に保存し、公式設定ページで `ready` に戻ると `consent_confirmed=false` に同期する。フォアグラウンドサービスは `startForeground` を呼び、常駐通知に停止アクションを付ける。`onRenderProcessGone` でクラッシュせず安全に停止する。WebView のオフスクリーン読み込みは `http(s)` かつ `flaxia.app` / `*.flaxia.app` のみ許可し、`allowFileAccess` / `allowContentAccess` を無効化する。
- **マルチプレイ（サンドボックス連携）**: ログイン必須。サンドボックス JS ブリッジ（1 ページ 1 回）から公式 `https://flaxia.app/arcade/<postId>` へ同一 WebView でハンドオフし、WebView は許可リスト + `allowFileAccess` / `allowContentAccess` 無効化、破棄時に WebView と同期 Cookie を破棄する。Web モードではフォーカス / SWF JS を注入しない。P2P / WebRTC 通信量が発生する場合がある。ネイティブの WS トークン / ソケットは扱わない。専用画面 / ルートは持たない。
- **バグ報告 / 通報**: バグ報告は公開同意チェック必須で、スクリーンショット添付時は公開同意も必須。送信前にクライアント側で文字数 / 画像サイズ / MIME / 同意を検証する。通報は自分の投稿不可、著作権は宣誓チェックとメール形式を検証する。DMCA 内容やメールをログに出力しない。
- **依存とリソース**: 署名鍵・keystore・`local.properties`・`.env` 等をリポジトリに含めない（`.gitignore` 済み）。依存は公式ライブラリに限定し、バージョンは `libs.versions.toml` で固定する。
- **権限**: `INTERNET`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`WAKE_LOCK` のみを使用する。`POST_NOTIFICATIONS` は Android 13 以降でバックグラウンド通知を有効にする際（設定画面）に実行時要求し、ユーザーが許可しない限り通知を投稿しない。Crowd の `WAKE_LOCK` は長時間取得せず、サービス停止・破棄・エラー時に解放する。ファイル選択はシステムのピッカー（Storage Access Framework / `ActivityResultContracts`）を使うため、ストレージ・カメラ・位置情報権限は追加しない。
- **ライセンス**: 本プロジェクトは AGPL-3.0。派生配布時はソースの公開義務と著作権表示の維持に留意する。

## 13. テスト方針

### 13.1 JVM 単体テスト（`app/src/test/java/io/github/mikan256/flaxiapulse/...`）

純粋ロジックと API パース、アップロード制御を中心にテストする。実行コマンドは `./gradlew testDebugUnitTest`。モデル・認証・ユーティリティ・メディア URL・アップロードの JVM 単体テスト群（`app/src/test`）が整備されている。

- **認証まわり**（`data/auth/PkceTest.kt`、`data/auth/AuthCallbackTest.kt`）: RFC 7636 のテストベクタに一致する `code_challenge`（S256）の生成、verifier / state の長さ・文字種、ログイン URL のパラメータ（register / light テーマ）、state 不一致時の拒否、コールバック URL のパース（欠損・不正スキーム・host 違い・URL エンコード）。
- **テキスト検証**（`util/PostTextTest.kt`）: 0 文字・空白のみ・1 文字・200 文字・201 文字、絵文字 / サロゲートペアを含む文字数、ハッシュタグ抽出。
- **メディア URL**（`util/MediaUrlsTest.kt`、`util/MediaUrlsResolveTest.kt`）: `avatar_key == null` で `/api/images/default-avatar`、非 null で `/api/images/{key}`、attachment の `kind` ごとのパス、レガシー GIF / ヘッダー URL、`resolveUrl` の相対 / 絶対 / 空白処理。
- **基本 JSON パース**（`data/api/ApiModelsTest.kt`）: 固定 JSON フィクスチャから `Post`、`PostPage`（`next_cursor` あり / なし）、`ThreadResponse`、`User`、`NotificationList`、`FollowResponse`、各トグルレスポンスをパースできること。未知フィールドの無視、null / 欠損のデフォルト値、`attachments` や `hashtags`（文字列 / 配列両対応）の扱い、返信 commit リクエストのシリアライズ。
- **拡張モデル**（`data/api/PostExpansionModelsTest.kt`、`data/api/UserProfileModelsTest.kt`、`data/api/UserTitlesModelsTest.kt`）: `reactions` / `poll` を含む `Post`、`SavedPostsPage` の camelCase `nextCursor`、`ReactionToggleResponse`、`PollVoteResponse`、投稿 / 返信の prepare レスポンス、`gifKey` 付き返信 commit リクエスト、プロフィール更新 / アバター更新レスポンス、称号一覧 / 装備レスポンス、`buildEquipTitleJson` の明示 `null` と ID、`ProfileUpdateRequest` / `UploadableFile`。
- **Extras モデル**（`data/api/ExtrasModelsTest.kt`）: リンクプレビュー、通報レスポンス、DMCA あり / なしの `ReportRequest` シリアライズ、11 カテゴリ定数、スタンプ一覧 / 作成 / 削除レスポンス、バグ報告レスポンス（`success` デフォルト含む）。
- **おすすめ / 予約投稿モデル**（`data/api/RecommendationModelsTest.kt`、`data/api/ScheduledPostModelsTest.kt`）: `client_rank` あり / なしの `RecommendedPostsResponse`（`vectors` / `vector_meta` / `base_scores` / `next_cursor`、デフォルト値）、`ProfileSourcesResponse`、`RecommendationProfile` の camelCase パース / シリアライズ、予約投稿の `status` / `scheduled_at`、`ScheduledPostsResponse`、`CommitPostRequest` の `scheduledAt` / `postId` / `attachments` あり・なしのシリアライズ、`publish-now` / commit の `PostResponse`。
- **アーケード**（`data/api/GameModelsTest.kt`）: camelCase の `ArcadeGamePage`、欠損フィールドのデフォルト値、nullable なサムネイル。
- **検索**（`data/api/SearchModelsTest.kt`）: 投稿 / ユーザー / ゲーム各タブの `SearchResponse`、camelCase `nextCursor` の `TagPostsPage`、空結果。
- **日時整形**（`util/TimeFormatTest.kt`）: ISO 8601 日時の表示整形。
- **Vault 暗号**（`data/vault/VaultCryptoTest.kt`）: 手動 PBKDF2-HMAC-SHA256 の既知ベクタ（`c=1/2/4096`）、反復範囲外の拒否、AAD コンテキスト束縛（異なるコンテキストで復号失敗）、ワイヤー形式 `base64(iv).base64(ciphertext)` のパース / 不正形式拒否、アイテム暗号化のラウンドトリップと itemId 束縛、`newItemId()` のパターン一致と一意性、リカバリーフレーズの NFKD 正規化 / 空白畳み込み / 12・15・18・21・24 語の語数検証、パスワード / リカバリーフレーズでの VK 展開ラウンドトリップ、エンベロープ形状エラーを KDF 前に拒否、誤パスワード / 誤フレーズで `WrongVaultSecretException`。
- **Vault 下書き / 状態**（`data/vault/VaultManagerDraftTest.kt`）: Web 互換 JSON 形状（`format:1` / `kind:post_draft` / `value`）と visibility 正規化（欠損 `public`、未知値 `private`）、ロック / 無効 / 不正入力の拒否、ロック解除 → 保存 → 一覧（`savedAt` 降順・全復号下書き返却・壊れた項目の項目単位スキップ）→ 削除 → 一括削除のラウンドトリップ、解除中のロックで遅延解除を破棄、409 保存の `KEY_CHANGED` 再ロック、削除 404 無視、VK のゼロ化 / 永続化なし。
- **推薦プロファイル**（`data/vault/VaultManagerRecommendationTest.kt`）: 暗号化ペイロードの JSON 形状、ロック中は `null` かつロックでキャッシュクリア、失効した保存プロファイルの再構築・保存・次回解除での利用、保存なし・ソースなしで `null`、ソース取得失敗時の失効保存プロファイルへのフォールバック、保存 409 でもメモリベクトルを維持してロック解除状態を保つこと、不正な `builtAt` / 次元不一致（再構築プロファイルは 768 次元必須）/ vkVersion 不一致の破棄。
- **おすすめ数学 / 予約日時**（`util/RecommendationMathTest.kt`、`util/ScheduledTimeTest.kt`）: int8 量子化デコードと形状検証、コサイン / 正規化コサイン / 正規化 / 加重平均（不正ソース除外）、プロファイル形状検証と構築、プロファイルなしの base score クランプ + 著者上限、プロファイルありの関連度ブレンド / ベクトル欠損フォールバック、MMR λ の効果、著者上限と安定タイブレーク、1024 件超の直接コサイン経路、未来のオフセット / UTC 日時の UTC ミリ秒正規化、欠損 / 空白 / 不正形式 / 過去・現在時刻の拒否、365 日境界、ピッカー日時整形、指定タイムゾーンでの表示整形。
- **上限付き読み込み**（`util/BoundedReadTest.kt`）: 上限内 / 空ストリーム / 上限超過時の `readBytesBounded`、上限 + 1 バイトだけ読むこと、ストリーム例外の伝播。
- **リンク抽出**（`util/LinkTextTest.kt`）: 最初の URL 抽出、日本語句読点・末尾 ASCII 句読点・括弧の扱い、クエリ / パス保持、`hostLabel` の `www.` 除去と無効入力。
- **表示名色**（`util/NameColorsTest.kt`）: 12 色パレットの順序、正規化、無効色の拒否。
- **アップロード上限**（`util/UploadLimitsTest.kt`）: Flaxia+ バッジでの PLUS 選択、それ以外 / 未ログインでの FREE 選択、サーバー上限値との一致、`requiresChunkedUpload` 境界、`chunkCount` の切り上げ。
- **アップロード制御**（`data/repository/MediaUploaderTest.kt`）: 宣言サイズあり / なしの単一 PUT、`IOException` 時のリトライ、25MB 超の PLUS チャンクアップロード、上限超過時の即時例外（ストリームを開かず送信しない）、5xx パートリトライ、4xx の即時失敗、ストリーム欠落 / 読み込みエラー / 早期 EOF の `UploadReadException`、FREE の未宣言超過、PLUS の未宣言超過でのサイズ計測とチャンク化。
- 今後の拡充候補: エラー変換の詳細、ViewModel / リポジトリの状態遷移（`kotlinx-coroutines-test`、必要なら OkHttp `Interceptor` によるフェイク応答）、Worker の初回 / 新着判定、通知ポーリング、Crowd 同意状態遷移、Timeline のおすすめ状態遷移（認証 / Vault 解除の組み合わせ）、ScheduledViewModel の公開 / 削除、GamePlayer の JS ブリッジ状態遷移。

### 13.2 ビルド / 静的チェック

- `./gradlew testDebugUnitTest` で JVM 単体テスト群が成功すること（検証済み）。
- `./gradlew assembleDebug` が成功すること（検証済み）。
- `./gradlew lintDebug` でエラーなし（検証済み）。
- リリースビルド（`./gradlew assembleRelease`）で R8 が通り、kotlinx.serialization / `NotificationPollWorker` の keep ルールが機能すること（検証済み、unsigned APK）。

### 13.3 任意のエミュレータ / 実機スモークテスト

1. 未ログインで起動 → タイムラインは おすすめ / フォロー中 / 全体 の 3 タブで、既定のおすすめはサーバー順フィードが表示され追加読み込みできる。全体でも追加読み込みできる。ボトムナビの 4 タブ（ホーム / アーケード / 通知 / 設定）が表示される。
2. フォロー中タブ → ログイン導線（設定タブ）が表示される。アーケードは全画面縦スワイプフィード（未ログインは shuffle）が表示され、スワイプ移動・Fresh / コメント / Bookmark / 共有・作成者プロフィール・先読み / 終端表示が動作し、ページタップでプレイヤー（WebView）が開く。SWF 投稿（例: QWOP）で Ruffle が動作し、サンドボックス投稿でフォーカスモード表示となる。
3. 設定タブのログイン → システムブラウザで `auth.flaxia.app` が開き、認証後にアプリへ戻り、exchange 成功でプロフィールカードにユーザー名が表示される。
4. テキスト投稿（200 文字境界を含む）→ タイムラインに反映される。添付付き投稿（画像 / 音声等）が prepare → PUT（25MB 超はチャンク + finalize）→ commit で成功し、カードに表示される。Free / Flaxia+ で上限表示が変わる。
5. スレッドを開いて返信（添付なし / 添付ありの両方）→ 返信が表示される。
6. Fresh / Reload / Bookmark をそれぞれトグルし、件数と状態が更新される。絵文字リアクションとカスタムスタンプ送信がトグルされ（スタンプは画像表示）、アンケートに投票・変更できる。
7. 自分の投稿を編集（本文のみ）・削除（確認あり）→ 一覧に反映され、スレッド削除時は前画面へ戻る。他人の投稿に通報メニューがあり、著作権カテゴリで DMCA 入力できる。
8. リンクを含む投稿でプレビューカードが表示され（ログイン中・通常表示）、タップで外部ブラウザが開く。
9. 検索画面で投稿 / ユーザー / タグ / ゲームを検索でき、タグは追加読み込みできる。
10. 設定 → 保存一覧（ブックマーク / Fresh のタブ切替・追加読み込み）、プロフィール編集（表示名・自己紹介・アバター・ヘッダー・表示名色の Plus 判定・所有称号）が動作する。プロフィールにヘッダーカバーが表示される。
11. プロフィールでフォロー / フォロー解除が反映される。
12. 通知一覧が表示され、既読化で未読数が 0 になる。設定タブのバックグラウンド通知トグルで権限要求（Android 13+）・有効化・ローカル通知のタップで通知タブ遷移を確認する。
13. 設定タブでテーマ（システム / ライト / ダーク）を切り替えると即時反映され、再起動後も維持される。
14. 設定のカスタムスタンプ管理で作成・削除・上限表示・重複エラーを確認する。バグ報告ダイアログで必須項目・同意チェック・スクリーンショット・成功画面（Issue 番号 / URL）を確認する。
15. Flaxia Crowd トグル ON で同意シートが公式設定ページを表示し、公式スイッチ ON で同意保存・シートクローズ・サービス開始（常駐通知）を確認する。OFF / 通知の停止で停止する。通知タップで設定タブが開く。
16. ゲームプレイヤーのサンドボックス連携マルチプレイ（JS ブリッジ `FlaxiaAndroidMultiplayer.connect` / `window.message`）を確認する。未ログイン時はログイン案内ダイアログ（設定タブのアカウント）、ログイン時は公式 `https://flaxia.app/arcade/<postId>` へ同一 WebView でハンドオフし Web モードバナーが表示される（フォーカス / SWF JS 非注入、1 ページ 1 回のみ、終了後にセッション Cookie 破棄 + WebView destroy）。
17. ログアウト → Cookie がクリアされ未ログイン状態に戻る。
18. 機内モードで各操作を失敗させ、エラー表示とリトライが機能することを確認する。
19. 設定タブの Vault セクションで未ログイン案内・Vault 状態（Disabled / Locked）を確認し、ログイン後にパスワード / リカバリーフレーズで解除 → ロック、誤パスワード / 誤フレーズ / 不正フレーズの日本語エラー、ログアウト / ユーザー名変更での自動ロックを確認する。
20. Vault 解除後にコンポーザーで「下書きに保存」（テキストのみ・添付なし注記・保存後クローズ）→「下書き (N)」パネルで読み込む / 削除 / すべて削除（確認）・x/20・ロック中の設定案内を確認する。
21. 予約投稿（テキストのみ / 添付付き）を「予約投稿」チップ + 2 段階ピッカーで作成し、「予約投稿しました」表示・タイムライン非更新・予約投稿一覧の予約中カード・今すぐ公開・確認付き削除・日時検証エラーを確認する。
22. ログイン中 + Vault 解除でおすすめタブがクライアントランキング（サーバー順フォールバック含む）へ切り替わり、Vault ロック / ログアウトでサーバー順に戻ることを確認する。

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
- 認証 UI（当初は `ui/account`。第 2 拡張で `ui/settings` へ置換し ProfileEdit のみ残す）、`AndroidManifest.xml` のディープリンク処理、`MainActivity.kt` の `onNewIntent`。
- 単体テスト: PKCE、コールバック検証、モデルパース。

### M2: タイムライン + スレッド + 投稿 / 返信（完了）

- `data/repository/PostRepository.kt`（タイムライン、スレッド、投稿作成、返信、各トグル）。
- `ui/timeline/TimelineScreen.kt` / `TimelineViewModel.kt` / `TimelineRoutes.kt`（M2 当時の 2 タブ、ページネーション、更新、ComposerSheet。M7 で おすすめ / フォロー中 / 全体の 3 タブ・Vault 下書き・予約投稿コンポーザーへ拡張）。
- `ui/thread/ThreadScreen.kt` / `ThreadViewModel.kt` / `ThreadRoutes.kt`（返信入力）。
- `ui/components/` の投稿カード、アバター、ローディング / エラー表示。
- 単体テスト: テキスト検証、日時整形、メディア URL、モデルパース。

### M3: プロフィール + 通知 + 仕上げ（完了）

- `data/repository/UserRepository.kt`（プロフィール、ユーザー投稿、フォロー / フォロー解除）と `ui/profile/ProfileScreen.kt` / `ProfileViewModel.kt` / `ProfileRoutes.kt`。
- `data/repository/NotificationRepository.kt`、`ui/notifications/NotificationsScreen.kt` / `NotificationsViewModel.kt` / `NotificationsRoutes.kt`（60 秒ポーリング、既読化）。
- アカウント / ログイン / ログアウト UI（後に設定タブへ統合）。
- UI 状態の整理、空状態・エラー状態・アクセシビリティ・ダークテーマ対応、ナビゲーションの仕上げ、feature 別 `strings_*.xml` への分離。

### M4: ビルド / テスト / リリース準備（進行中）

- 完了: JVM 単体テスト群（`./gradlew testDebugUnitTest`）、`./gradlew assembleDebug`、`./gradlew assembleRelease`（R8 / リソース縮小有効、unsigned APK）、`./gradlew lintDebug`（エラー 0）。
- 完了: README / ドキュメント整備、スクリーンショットの `docs/screenshots/` 追加（タイムラインのライト / ダーク（3 タブ）、スレッド、プロフィール、通知、検索、アーケード（縦スワイプフィード）、ゲームプレイヤー、レガシー SWF ゲーム、設定 / ログイン、カスタムスタンプピッカー）。
- 残り: 実機 / エミュレータでの本番アカウントによるログイン〜認証必須機能のスモークテスト、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成、AGPL-3.0 表示の最終確認。

### M5: 拡張フェーズ（実装完了）

- 完了: アーケード / ゲームプレイヤー（`GameModels.kt` / `GameApi.kt` / `GameRepository.kt` / `ui/arcade/**` / `strings_arcade.xml` / `ic_arcade.xml`）。
- 完了: メディアアップロード（投稿 prepare / PUT / commit、返信 prepare / PUT / commit `gifKey`、アバター raw アップロード、Composer / Reply UI、Android のファイルピッカー）。
- 完了: 投稿の編集 / 削除（`PUT` / `DELETE`、PostCard のオーバーフローメニュー、Timeline / Thread / Profile / Search / Saved のダイアログと ViewModel 処理）。
- 完了: ブックマーク / Fresh 一覧（`GET /api/bookmarks` / `/api/freshs`、`ui/saved/**`、`strings_saved.xml`、設定画面のプロフィールカードからの導線）。
- 完了: 検索（`/api/search/v2`、`/api/tags/:tag/posts`、`ui/search/**`、`strings_search.xml`、タイムライン検索アイコン）。
- 完了: 絵文字リアクション（プリセット 16 種）とアンケート（単一選択投票、期限・結果表示）。
- 完了: プロフィール編集 / アバター更新（`account/edit`、`ProfileEditScreen/ViewModel`、`PATCH /api/users/me`、`POST /api/users/me/avatar`、保存後の `GET /api/me` 再取得）。
- 完了: バックグラウンド通知（WorkManager 2.12.0、`work/NotificationPollScheduler.kt` / `NotificationPollWorker.kt`、15 分間隔 CONNECTED、通知チャンネル `flaxia_notifications`、`ic_stat_notification`、`POST_NOTIFICATIONS`、通知タップで通知タブへ遷移、R8 で Worker クラス名を保持する `app/proguard-rules.pro` の keep ルール）。
- 追加テスト: `GameModelsTest.kt`、`PostExpansionModelsTest.kt`、`SearchModelsTest.kt`、`UserProfileModelsTest.kt` などを追加。

### M6: 第 2 拡張フェーズ（実装完了）

- 完了: Flaxia+ プラン判定・アップロード上限（`util/UploadLimits.kt`、`UploadLimits.forUser`、Free 4 / 25MB / 50MB、Plus 32 / 128MB / 256MB）と `data/repository/MediaUploader.kt`（`BoundedRead`、単一 PUT / 16MB チャンク PUT / finalize、順次実行、最大 3 回リトライ、`UploadTooLargeException` / `UploadReadException`）。ストレージ PUT は `authedCall` を通さない。Timeline / Thread ViewModel をプラン上限 + チャンク対応へ更新。テスト `UploadLimitsTest.kt` / `MediaUploaderTest.kt`。
- 完了: ゲームプレイヤー改善（`GamePlayerViewModel.kt` で投稿メタデータからモード判定、レガシー SWF 用 `https://flaxia.app/api/ogp-player/<postId>` + Ruffle `preferredRenderer: 'webgl'` + main-frame のみ Cookie なしクライアントで CSP 除去、サンドボックス用 `SANDBOX_FOCUS_JS` によるフォーカスモード、テーマ背景 / プログレス / エラーオーバーレイ / ライフサイクル / keepScreenOn / スクロールバー・長押し無効 / 全画面 / destroy）。QWOP で SWF 動作確認済み。一部レガシー HTML 投稿の上流 404 はクライアント側では修正不能。
- 完了: 設定タブ（`ui/settings/**`、`data/preferences/AppPreferences.kt`、`SettingsRoutes.ROUTE="settings"`、`PROFILE_EDIT_ROUTE="account/edit"`）。旧アカウント UIのファイル群を削除し、ボトムバーを ホーム / アーケード / 通知 / 設定 に変更。テーマ 3 択（システム / ライト / ダーク）を StateFlow + `flaxia_app_prefs` で永続化し `MainActivity` / `FlaxiaPulseTheme(darkTheme=...)` へ即時反映。通知トグルを通知画面から設定画面へ移動。設定セクション: アカウント、表示、通知、カスタムスタンプ管理、Flaxia Crowd、サポート（バグを報告）、アプリ情報。
- 完了: Flaxia Crowd（`ui/crowd/CrowdSettingsSection.kt`、`crowd/CrowdBackgroundController.kt`、`crowd/CrowdBackgroundService.kt`、`strings_crowd.xml`、Manifest の `specialUse` サービス / 権限 / プロパティ）。同意シート WebView（公式 `https://flaxia.app/settings?category=crowd`、Cookie 同期 / 削除、許可リスト、開示文、`.settings-switch` の JS 監視）、`flaxia_crowd_prefs`、通知チャンネル `flaxia_crowd` / ID 2001 / 停止アクション、`open_settings` extra で設定タブ遷移、オフスクリーン WebView + `PARTIAL_WAKE_LOCK` + `onRenderProcessGone` 対応。制約は 2.3 参照。
- 完了: リンクプレビュー（`LinkText.kt`、`ExtrasApi` / `ExtrasRepository` / `ExtrasModels`、PostCard の `PostLinkPreview`、インメモリキャッシュ、`LinkTextTest` / `MediaUrlsResolveTest`）。
- 完了: 通報（`ReportCategories` 11 種、`ReportPostDialog`、DMCA 検証、オーバーフローメニュー「通報」）。
- 完了: バグ報告（`BugReportDialog.kt`、`BugReportInput` / `BugReportResponse`、multipart、スクリーンショット 5MB 上限、診断 JSON、公開同意、Issue 表示、日本語エラーマッピング、`strings_extras_settings.xml`）。
- 完了: カスタムスタンプ（`StampSettingsSection.kt`、`StampCache`、リアクションピッカー拡張、`:name:` 送信、`stamp_url` 画像表示、Free 5 / Plus 1000、5MB・MIME・名前検証、409 重複、`ExtrasModelsTest`）。
- 完了: プロフィール編集拡張（ヘッダー画像 ≤5MB、`remove_header`、Flaxia+ 限定 12 色 + デフォルトのライブプレビュー、所有称号 radio、`GET /api/titles/me`、`PUT /api/titles/me/equipped`、multipart `PATCH /api/users/me`、`NameColors.kt`、`UserTitlesModelsTest`、`NameColorsTest`）。ProfileScreen にヘッダーカバー表示。称号の獲得 / 解放は未実装。
- 完了（M7 で置換）: M6 では専用の `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` と GamePlayerScreen の「マルチプレイ」アクションを実装したが、M7 でこれらを削除し、サンドボックス連携マルチプレイ（JS ブリッジ + 公式 `https://flaxia.app/arcade/<postId>` への同一 WebView ハンドオフ）へ置き換えた。
- 追加テスト: `ExtrasModelsTest.kt`、`UserTitlesModelsTest.kt`、`MediaUploaderTest.kt`、`LinkTextTest.kt`、`MediaUrlsResolveTest.kt`、`NameColorsTest.kt`、`UploadLimitsTest.kt` を追加。
- 検証: JVM 単体テスト群、デバッグ / リリースビルド、Lint エラー 0 を確認済み（数値は変動するためテスト件数は明記しない）。

### M7: 第 3 拡張フェーズ（実装完了）

- 完了: タイムライン 3 タブ（おすすめ / フォロー中 / 全体、既定おすすめ）と Vault 推薦プロファイル + 端末内ランキング（`util/RecommendationMath.kt`、`RecommendationModels.kt` / `RecommendationApi.kt` / `RecommendationRepository.kt`、`GET /api/posts/recommended` の `client_rank=1&include_vectors=1`、`GET /api/recommendations/profile-sources`、`reco-profile-v1`、TTL 15 分、サーバー順フォールバック、バッチキュー / 重複排除 / 世代ガード）。テスト `RecommendationModelsTest.kt` / `RecommendationMathTest.kt`。
- 完了: Vault 暗号 + マネージャ（`data/vault/VaultCrypto.kt`、`VaultManager.kt`、`VaultModels.kt` / `VaultApi.kt` / `VaultRepository.kt`、`VaultState`、VK メモリのみ + `fill(0)` ゼロ化、`flaxia.vault.*` AAD コンテキスト、PBKDF2-HMAC-SHA256 / AES-GCM-128、ワイヤー形式 `base64(iv).base64(ciphertext)`、リカバリーフレーズ NFKD + 語数検証、`/api/vault/*` の `authedCall` / 409 `KEY_CHANGED` / 削除 404 無視）。設定 `VaultSettingsSection.kt` と `strings_vault.xml`、`AppContainer` の認証購読による自動ロック。テスト `VaultCryptoTest.kt` / `VaultManagerDraftTest.kt` / `VaultManagerRecommendationTest.kt`。
- 完了: Vault 下書き（kind `post_draft`、`VaultCrypto.newItemId()`、Web 互換 JSON、visibility 正規化、保存上限 20 件、アプリからの保存は visibility `public` 固定、非 public の下書きは読み込み拒否・削除可、コンポーザーの「下書きに保存」/「下書き (N)」、`TimelineDraftsPanel.kt`、ロック中は設定案内、読み込み / 削除 / すべて削除）。
- 完了: 予約投稿（`Post` の `status` / `scheduled_at`、`ScheduledPostsResponse`、`util/ScheduledTime.kt` の厳格 ISO 8601 / 未来 / 最大 365 日先 / UTC `.SSSZ` 正規化、テキストのみ `POST /api/posts/commit {text, scheduledAt}`、添付付き commit `scheduledAt`、`GET /api/posts/scheduled`、`POST /api/posts/:id/publish-now`、削除、コンポーザーの「予約投稿」FilterChip + 2 段階ピッカー / 選択済みチップ、Timeline TopAppBar と設定アカウント行からの導線、`ScheduledScreen` / `ScheduledViewModel` / `ScheduledRoutes`、`strings_scheduled.xml`）。テスト `ScheduledTimeTest.kt` / `ScheduledPostModelsTest.kt`。編集 / 再スケジュールは非対応。
- 完了: アーケード本家風刷新（`VerticalPager` 全画面縦スワイプフィード、全画面サムネイル + スクリム、中央プレイ / ページタップ、右側レール Fresh / コメント / Bookmark / 共有、左下タイトル / 作成者 / 相対時刻 / タイプチップ、スワイプヒント、先読み / 終端 / 更新 / Snackbar / 空 / エラー / 読み込み、ログイン中 `recommended=true` / 未ログイン `shuffle=true&token/offset`、`ArcadeViewModel(gameRepository, postRepository, authRepository)`、`postId.ifBlank{id}` 重複排除、`strings_arcade.xml` の `arcade_play` / `arcade_tap_to_play` / `arcade_swipe_hint` / `arcade_share` / `arcade_content_*`）。
- 完了: マルチプレイ専用 UI 削除 + サンドボックスハンドオフ（`ui/multiplayer/**` / `strings_multiplayer.xml` / `multiplayer/{postId}` ルート / GamePlayer TopAppBar アクションを削除、`GamePlayerScreen` 4 引数化、`FlaxiaAndroidMultiplayer.connect(gameId, roomId)` `@JavascriptInterface` + `MULTIPLAYER_BRIDGE_JS` の `window.message` `{type:'MULTIPLAYER_CONNECT', ...}` 監視、1 ページ 1 回、未ログイン案内 AlertDialog、ログイン時のセッション Cookie HttpOnly 同期 + `https://flaxia.app/arcade/<postId>` への同一 WebView ハンドオフ、Web モードバナー / フォーカス・SWF JS 非注入、破棄時 Cookie 削除 + WebView destroy）。
- 統合: `AppContainer` に `recommendationRepository` / `vaultRepository` / `vaultManager`、`FlaxiaNavHost` に `scheduled` 接続・旧 `multiplayer/{postId}` 削除、`TimelineViewModel` 新コンストラクタ / `ArcadeViewModel` 3 リポジトリ factory / `GamePlayerScreen` 4 引数の接続。権限・依存の追加はなし。
- ドキュメント / スクリーンショット: README / AGENTS / PLAN / PARALLEL を 3 タブ・Vault・予約投稿・アーケード刷新・サンドボックス連携マルチプレイへ更新。`docs/screenshots/` は `timeline-light.png` / `timeline-dark.png`（3 タブ）、`arcade-light.png`（縦スワイプフィード）等を更新し、不要になった旧画面のスクリーンショットを削除、`stamp-picker.png` を追加。
- 検証: JVM 単体テスト群（新規 Vault / Recommendation / Scheduled テスト含む）と `assembleDebug` / `assembleRelease` / `lintDebug` を最終統合で確認する。ログイン済み実機での Vault 解除・下書き・予約投稿・おすすめクライアントランキング・マルチプレイハンドオフは未検証。

## 15. リスクと対応

| リスク | 影響 | 対応 |
|---|---|---|
| 上流の認証 API 変更（`auth.flaxia.app` の URL / パラメータ変更、410 `authentication_moved` の再発） | ログイン不能 | 旧 SRP へフォールバックせず、PKCE フローを単一経路として維持する。410 は専用エラーで表示し、上流 `docs/auth-redirect.md` / `docs/auth-authority-transition.md` の変更を追う。認可 URL の組み立てを `data/auth/AuthManager.kt` / `Pkce.kt` に集約する。 |
| レート制限（429）・一時的な 503 | 操作失敗、ポーリング過多 | ページサイズ 20、通知は 60 秒間隔、トグル連打を抑止する。429 時は待機メッセージを表示する。書き込みキューは持たず、ユーザーによる再試行に委ねる。 |
| 投稿 / 返信の文字数制限（200 文字）の解釈違い | 400 エラー、入力不能 | `util/PostText.kt` でサーバーと同じ UTF-16 コード単位（`String.length`）で 1–200 文字を検証し、カウンターを表示する。境界値の単体テストを用意する。 |
| メディア URL の誤生成・壊れた画像 | 画像が表示されない | `util/MediaUrls.kt` に URL 生成を集約し、単体テストで `avatar_key == null`、添付 kind ごとのパス、`resolveUrl`（スタンプ等）を検証する。Coil のエラープレースホルダーを表示する。 |
| API 仕様のドリフト（フィールド追加・欠損・型変更） | クラッシュ | `ignoreUnknownKeys = true`、`explicitNulls = false`、デフォルト値、`coerceInputValues` を利用し、パースのフィクスチャテストをローカルで回す。 |
| アップロード上限の不一致・大きなファイル / タイムアウト | アップロード失敗、OOM | Flaxia+ 判定を `UploadLimits.forUser` に集約し、Free 4 / 25MB / 50MB、Plus 32 / 128MB / 256MB をテストで固定する。25MB 超は 16MB チャンク（最大 8）+ finalize。読み込みは `BoundedRead`、ファイルは順次処理、`IOException` / 5xx は最大 3 回リトライ、4xx は即時失敗。プレサインドストレージ PUT の 401 は `authedCall` を通さずセッションを守る。 |
| ストレージ 401 による誤ログアウト | セッション消失 | `uploadBinary` / `uploadPart` / `finalizeChunkedUpload` を `authedCall` でラップしない。 |
| レガシー SWF の CSP / unpkg 依存 / Ruffle 初期化 | SWF が遊べない | main-frame のみ CSP ヘッダを除去し、Ruffle を `preferredRenderer: 'webgl'` に固定（wgpu-webgl のシェーダ uniform 問題回避）。unpkg が利用できない場合は動作しない旨を制約として明記する。QWOP で検証済み。 |
| レガシー HTML 投稿の上流 404 | サンドボックスでゲームが表示されない | クライアント側では修正不能。サンドボックスのエラーピル / エラーオーバーレイで再試行・外部ブラウザを提供し、制約として明記する。 |
| ゲームプレイヤー WebView の安全性 | 任意 URL の読み込み、プライベート投稿の露出、ファイルアクセス | ゲームプレイヤーは公開ゲーム投稿の `postId` のみを SWF / サンドボックス URL に渡す。`flaxia.app` / `sandbox.flaxia.app` / `*.flaxia.app` 以外は外部ブラウザへ委譲し、非 http(s) をブロック、`allowFileAccess` / `allowContentAccess = false`、破棄時に WebView を解放する。 |
| WebView へのセッション同期（サンドボックス連携マルチプレイ / Crowd） | Cookie の残留・漏えい | 同期先を `flaxia.app` に限定し、HttpOnly / Secure / Domain を指定して flush。値はログに出さず、画面破棄時に `Max-Age=0` で削除 + flush し、WebView を破棄する。通常のゲームプレイヤー / SWF は Cookie なし、ハンドオフは JS ブリッジから 1 ページ 1 回のみ。 |
| Flaxia Crowd の FGS / バッテリー / 発熱 / ポリシー | 端末負荷、Play ポリシー審査、実行失敗 | オプトイン + 公式設定ページでの同意 + 開示文（数百MB〜1GB以上のダウンロード、通信・メモリ・バッテリー・発熱）を必須にする。`specialUse` プロパティを宣言し、常駐通知に停止アクションを付ける。トグル OFF / 通知の停止 / `onRenderProcessGone` で確実に停止する。公式設定がログイン必須な点、実機での本格ノード未検証、OS / Play ポリシーの影響を制約として明記する。 |
| マルチプレイのサンドボックス SDK / 公式 Web 依存 / WebRTC 通信量 | サンドボックス側のブリッジ仕様変更で動作しない、通信量増加 | サンドボックスの JS ブリッジ（`FlaxiaAndroidMultiplayer.connect` / `window.message`）から公式 `https://flaxia.app/arcade/<postId>` へ同一 WebView でハンドオフする方式とし、ネイティブ API / WS ブリッジは実装しない。JS ブリッジは 1 ページ 1 回に制限し、未ログイン案内・ログイン必須・P2P / WebRTC 通信量に注意。専用の Multiplayer 画面 / ルートは持たず、許可リストと Cookie クリーンアップを維持する。 |
| Vault 暗号 / 鍵管理の不具合・秘密情報漏えい | 下書きが復号不能、鍵・パスワード漏えい、ロック解除不能 | Web 互換の PBKDF2-HMAC-SHA256 / AES-GCM-128 / AAD コンテキスト / ワイヤー形式をテストで固定する。VK はメモリのみで `fill(0)` ゼロ化し、パスワード / フレーズ / 平文をログ・UI に出さない。409 は `KEY_CHANGED` で再ロック、削除 404 は無視。ロック解除の誤りは日本語メッセージで表示する。Vault の有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成は未実装（Web 設定のみ）と明記する。 |
| おすすめのサーバー / Vault 状態依存 | クライアントランキングが使えない、フィードが空になる、プロファイル漏えい | ログイン中 + Vault 解除 + 推薦プロファイルありのときだけ `client_rank=1&include_vectors=1` を使用し、プロファイル欠損 / 失効時は `profile-sources` から再構築（Vault 解除中のみ）。API エラー / プロファイルなしはサーバー順フィードへフォールバックし、バッチキュー / 重複排除 / 世代ガードで古い応答を破棄する。プロファイルベクトルは端末外へ送らない。 |
| 予約投稿の日時解釈違い / 編集不可 | 400 エラー、意図しない即時公開、編集不能 | サーバーと同じ厳格 ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先を `ScheduledTime` で検証し、UTC `.SSSZ` に正規化する。予約投稿作成後はタイムラインを更新せず一覧を導線にする。編集はサーバーが 400、再スケジュール API はないことを制約として明記する。 |
| リンクプレビュー / 通報 / バグ報告 / スタンプの悪用・公開情報 | レート制限、公開 Issue、プライバシー | プレビューは認証必須・30 回/分・キャッシュ・非表示条件あり。通報は自分の投稿不可・DMCA 検証。バグ報告は公開同意 + 公開 Issue の注意書き、スクリーンショットは 5MB 上限 + 公開同意、診断情報はチェック時のみ。スタンプは名前 / MIME / 5MB / 上限 / 409 を検証する。 |
| 称号・表示名色の権限エラー | 非 Plus ユーザーの操作失敗 | 非 Plus には色選択 UI をロック表示し、403 `plus_required` / `title_not_owned` を日本語メッセージへ変換する。称号は所有済み一覧の ID のみ選択可（それ以外は `onSelectTitle` で拒否）。称号の獲得 / 解放が未実装であることを明記する。 |
| AGPL-3.0 ライセンス | 配布・公開時の義務違反 | リポジトリを公開し、`LICENSE` と著作権表示を維持する。派生配布時は対応するソースを提供する。依存ライブラリのライセンス（Apache-2.0 等）との互換性を確認する。 |
| セッション Cookie の漏えい・ディープリンクの悪用 | アカウント乗っ取り | Cookie はアプリ専用領域に保存しログ出力しない。`allowBackup=false`。ディープリンクは `flaxia://auth/callback` に限定し、state 不一致時は交換しない。接続先を `https://flaxia.app` / `https://auth.flaxia.app` に固定する。 |
| 同時開発によるファイル競合 | ビルド破損、コミット混入 | 機能スライスごとの所有権マップと共有ファイルの統合担当制限を [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) で運用する。サブエージェントは担当パス外を編集せず、`git add -A` を避けてパスを明示して統合担当がコミットする。 |
| バックグラウンド通知の遅延・権限 | 新着通知が最大 15 分遅延、権限拒否で通知されない | WorkManager の 15 分間隔（OS の Doze / スケジュールにより遅延しうる）を前提とし、プッシュ通知ではない旨を明記する。画面表示中は 60 秒ポーリングを併用する。Android 13 以降は設定画面のトグル操作時に `POST_NOTIFICATIONS` を要求し、拒否時は案内を表示する。 |
| Flaxia Mail / DM / FCM / ネイティブマルチプレイ / Vault 管理 / 予約投稿編集の未実装 | ユーザー期待との齟齬 | Mail は対象外、DM は上流削除済み、FCM はサーバー登録 `{type:"fcm", endpoint:<token>}` があるため将来追加可能、マルチプレイはサンドボックス JS ブリッジ + 公式 Web ハンドオフで代替、Vault はロック解除・下書き・推薦プロファイルのみ（有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリングは Web 設定のみ）、予約投稿の編集 / 再スケジュールは非対応であることを README / 本書 / 制約に明記する。 |
| 上流の公開停止・利用規約変更 | アプリ利用不可 | 非公式クライアントである旨と利用者責任を README に明記する。API 変更時は速やかに追従または開発停止を判断する。 |

## 16. 将来拡張

第 3 拡張フェーズまでに実装済みの機能（Flaxia+ 上限 / チャンクアップロード、SWF / フォーカスモード、設定タブ / テーマ永続化、Crowd、リンクプレビュー / 通報 / バグ報告 / カスタムスタンプ、称号 / 表示名色 / ヘッダー、Vault ロック解除 / 暗号化下書き / おすすめクライアントランキング、予約投稿、アーケード縦スワイプフィード、サンドボックス連携マルチプレイハンドオフ）の先に検討する機能:

- **FCM による真のプッシュ通知**: 上流の FCM 登録 API（`{type:"fcm", endpoint:<token>}`）と Firebase Messaging を利用したリアルタイム通知。現状は WorkManager の 15 分間隔ローカル通知ポーリング。
- **Flaxia Mail**: E2EE Vault の解除（パスワード由来の KEK 導出）を含むメール機能。現状はユーザー判断でスキップ。
- **ネイティブのマルチプレイ**: 上流の `/api/multiplayer/*`（rooms / matchmaking / scores / socket-ticket）と `wss://flaxia.app/api/ws/multiplayer` を使ったネイティブロビー・チャット・対戦 UI。現状はサンドボックス JS ブリッジから公式 Web へのハンドオフ。
- **Vault の管理機能**: 有効化 / プロビジョニング、鍵ローテーション、リカバリーフレーズ生成、デバイス鍵、QR ペアリング（現状は公式 Web 設定のみ）。Flaxia Mail の E2EE Vault 対応。
- **予約投稿の編集 / 再スケジュール**: 上流に対応エンドポイントが用意された場合の編集・再スケジュール UI。
- **称号の獲得 / 解放・実績**: 称号の付与条件表示や獲得フロー（現状は所有済み称号の選択のみ）。`language` / `ng_words` の編集。
- **その他**: 複数選択アンケート、引用投稿の作成、複数アカウント、ウィジェット、共有シート対応、Flaxia Crowd のより省電力なネイティブ実行（現状は WebView）。

## 並列開発戦略

開発速度を上げるため、本プロジェクトはサブエージェントを並列に動かすことを前提に、衝突を構造で防ぐ。詳細な所有権マップ・依頼テンプレート・タスクグラフ例は [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) を参照。

- **ワークストリーム分解**: Core 基盤（`FlaxiaApi.kt` エンジン部 / `Json.kt` / `ApiException.kt` / `data/auth/**` / `AuthCall.kt` / ビルド設定）、Post data（予約投稿含む）/ MediaUploader / Flaxia+ 上限、Vault（暗号 / マネージャ / 下書き / 推薦プロファイル）、Recommendation（おすすめ取得 / 数学）、Scheduled Posts（検証 / UI / ルート）、User data / 称号、Notification / Push、Settings / Auth UI（ProfileEdit 含む・Vault セクション）、Crowd、Extras（リンクプレビュー / 通報 / バグ報告 / スタンプ）、Timeline UI（3 タブ / 下書きパネル / 予約投稿コンポーザー）、Thread UI、Profile UI、Arcade / Player（縦スワイプフィード / SWF / フォーカス）、Multiplayer handoff（サンドボックス連携 JS ブリッジ）、Search、Saved、Shared UI、Integration、QA / Release に分ける。
- **インターフェース先行**: DTO（`*Models.kt`）、`FlaxiaApi` 拡張関数（`*Api.kt`）、Repository の suspend 関数、feature-local な `*Routes.kt` のルート名・引数、`strings_<feature>.xml` の文字列名を先に確定してから、各スライスを互いに素なパスで並列実装する。
- **共有ファイルは統合担当のみ**: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`AGENTS.md`、`docs/**`、`.opencode/**`。機能スライスはこれらを編集せず、変更が必要なら統合タスクへ依頼する。
- **タスクグラフによる依存管理**: `taskwrite` で「契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings / Manifest）→ 検証・レビュー・QA」の依存関係を定義し、並列実行可能なタスクを同時に走らせる。ブロック時は理由を記録して統合担当へエスカレーションする。
- **検証とリリース**: スライス単位はコンパイル / テスト、統合後は `./gradlew testDebugUnitTest assembleDebug assembleRelease`（必要に応じて `lintDebug`）とエミュレータスモークで確認する。

### 現在の実装状況

- MVP M0–M3、拡張フェーズ（M5）、第 2 拡張フェーズ（M6）、第 3 拡張（M7）は実装済み。JVM 単体テスト群（モデル / 認証 / ユーティリティ / メディア URL / アップロード制御 / Vault 暗号 / 推薦数学 / 予約投稿等）とデバッグ / リリースビルド（R8 有効の unsigned APK）、Lint エラー 0 を確認済み（M7 の最終検証は統合タスクで実施）。
- ドキュメント（`README.md`、`docs/PLAN.md`、`AGENTS.md`、`docs/PARALLEL_DEVELOPMENT.md`）と `.opencode/opencode.jsonc` の instructions を M7 の最終状態（3 タブ / Vault / 予約投稿 / アーケード刷新 / サンドボックス連携マルチプレイ）へ更新済み。
- スクリーンショットは `docs/screenshots/` に追加済み（`timeline-light.png` / `timeline-dark.png`（3 タブ）、`thread-light.png`、`profile-light.png`、`notifications-light.png`、`search-light.png`、`arcade-light.png`（縦スワイプフィード）、`game-light.png`、`game-swf-light.png`、`settings-light.png`、`stamp-picker.png`）。旧アカウント画面 / マルチプレイ専用画面のスクリーンショットは削除済み。
- 残タスク: 実機 / エミュレータでの本番アカウントによる認証必須機能のエンドツーエンド確認（ログイン、Vault ロック解除（パスワード / リカバリーフレーズ）と下書き、おすすめクライアントランキング、予約投稿の作成 / 公開 / 削除、添付投稿 / チャンクアップロード、編集 / 削除、リアクション / スタンプ、アンケート、保存一覧、プロフィール編集（ヘッダー / 色 / 称号）、バグ報告、通知、Crowd 同意シート / FGS、ゲームプレイ（SWF / サンドボックス / サンドボックス連携マルチプレイハンドオフ））、リリース署名設定、バージョン `0.1.0` のタグ / リリースノート作成。
- 既知の制限: Flaxia Mail / DM / FCM は未実装（理由は 2.3 参照）、ネイティブのマルチプレイ WS / ロビーは未実装（サンドボックス JS ブリッジから公式 `https://flaxia.app/arcade/<postId>` へのハンドオフで代替）、Vault の有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリングは未実装（Web 設定のみ）、推薦プロファイル再構築は Vault 解除中のみ、予約投稿の編集 / 再スケジュールは非対応、称号の獲得 / 解放は未実装、Crowd はログイン必須 + 実機での本格ノード未検証 + モデルダウンロード大、SWF は unpkg 依存、一部レガシー HTML 投稿は上流 404、リンクプレビューは認証必須 / 最初の URL のみ、バグ報告は公開 Issue になり得る。ログイン済み実機での Vault / 予約投稿 / おすすめクライアントランキング / マルチプレイハンドオフは未検証。
