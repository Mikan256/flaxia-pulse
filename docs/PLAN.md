# Flaxia Pulse 実装計画書

- 対象リポジトリ: `Mikan256/flaxia-pulse`
- パッケージ名 / Application ID: `io.github.mikan256.flaxiapulse`
- アプリ名: Flaxia Pulse
- 文書ステータス: 更新（MVP M0–M3、拡張フェーズ M5、第 2 拡張フェーズ M6、第 3 拡張 M7、最終拡張 M8、上流整合・運用整備バッチ実装済み。M4 は実機スモーク一部 / リリース署名は任意設定で対応済み）

## 1. 概要・背景・目的

### 概要

Flaxia Pulse は、Flaxia（<https://flaxia.app/>）が公開している REST API を利用する軽量な Android クライアントである。Kotlin と Jetpack Compose（Material 3）で実装し、単一モジュール `app` の構成とする。

### 背景

- Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）であり、旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返す。
- ネイティブアプリ向けには、システムブラウザ + PKCE + ディープリンク `flaxia://auth/callback` + `POST /api/auth/flaxia/exchange` によるセッション Cookie 取得経路が用意されている（上流 `docs/auth-redirect.md`）。
- Web アプリの全機能を再実装するのではなく、軽量な Android クライアントとして、閲覧・投稿・メディア・検索・アーケード・通知・設定・Crowd・マルチプレイなど日常的に使う機能をネイティブ UI（一部は WebView）で提供する需要がある。なお Flaxia Mail（E2EE Vault の解除にパスワード由来の KEK が必要）、Theia、マップ、翻訳は別アプリとして分離予定であり Flaxia Pulse のスコープ外とする（Flaxia Pulse に追加しない）。Theia については Vault ローテーション時のセッション鍵インベントリ参照（`GET /api/theia/sessions?keys=1`）のみを扱い、チャット / プレビュー UI は持たない。DM は上流で削除済み、FCM による真のプッシュ通知は採用せず WorkManager のローカル通知ポーリングで代替（このバッチでも変更なし）、オフラインでのゲームダウンロードも未実装。UI/API 刷新バッチ（未コミット）で、共有 / 引用投稿、メディアビューア（画像の全画面ピンチ / ダブルタップズーム）、インライン動画（`VideoEmbed`、プラットフォーム `VideoView`）・音声（`AudioEmbed`、`MediaPlayer`）・ドキュメントカード、検索 3 タブ + ユーザーサジェスト + 検索履歴（`flaxia_search_prefs`）、プロフィールのフォロー / フォロワー一覧シート（`ProfileFollowListSheet`）、設定画面のグループ化刷新（`SettingsComponents`）、各画面の引っ張って更新統一、数値の `formatCount`（k / M / B）表記を追加した。Flaxia Crowd は設定画面のオプトインとフォアグラウンドサービスで参加する。M7 では Vault のロック解除と暗号化下書き、Vault 推薦プロファイル + 端末内ランキングによるおすすめタイムライン、予約投稿、本家風のアーケード縦スワイプフィードを追加し、最終拡張（M8）で Vault 有効化 / エンベロープローテーション、ネイティブ WebSocket マルチプレイ（リレー専用）、ゲーム称号作成 / 獲得・スコア送信・ID 応答、予約投稿編集（削除 + 再作成）、エラーコードの `code` 優先対応を追加した。上流整合・運用整備バッチでは、GitHub Actions CI / Dependabot / 任意リリース署名、ログアウト / アカウント切替時のアカウントスコープクリーンアップ（Vault / Crowd / WebView ストレージ / 画像キャッシュ）、ゲームブリッジの上流整合（フルスクリーン / Fresh / 投稿コンポーズ）、アクセシビリティと文字列リソース整理、ゲームバージョン履歴、タグのトレンド / サジェスト、動画コメント / メディアアンカーを追加した。課金 / プラン管理はアプリ内で実装せず、設定タブの「Flaxia+ / 課金プラン」行から公式 Web `https://flaxia.app/settings?category=billing` をシステムブラウザで開く導線のみを提供する。

### 目的

1. Flaxia のタイムライン・スレッド・プロフィール・通知を Android ネイティブ UI で快適に閲覧できるようにする。
2. PKCE 認証とセッション Cookie 管理を安全かつ確実に実装し、本番 API に対して正しく動作させる。
3. テキスト投稿・返信・メディア添付（Flaxia+ 上限・チャンクアップロード対応）・編集 / 削除・Fresh / Reload / Bookmark・絵文字 / カスタムスタンプリアクション・アンケートという投稿操作を提供する。
4. タイムライン 3 タブ（おすすめ / フォロー中 / 全体）、Vault（ロック解除 / 有効化 / エンベロープローテーション）+ 暗号化下書き、予約投稿（作成 / 公開 / 削除 / 編集（削除 + 再作成））、アーケード（本家風の全画面縦スワイプフィード）/ ゲームプレイヤー（レガシー SWF・サンドボックス・ネイティブ WebSocket マルチプレイ・ゲーム称号 / スコア / ID ブリッジ含む）、検索（3 タブ + 候補 + 履歴）、ブックマーク / Fresh 一覧、共有 / 引用投稿 / メディアビューア / インライン動画・音声、リンクプレビュー、通報、バグ報告、プロフィール編集（ヘッダー・表示名色・称号）とアバター更新、プロフィールのフォロー / フォロワー一覧、設定タブ（グループ化刷新・テーマ永続化・通知・Vault・カスタムスタンプ管理・課金プラン導線（公式 Web への外部リンク））、Flaxia Crowd のバックグラウンド参加、バックグラウンドのローカル通知を提供する。
5. 依存と APK サイズを抑え、保守しやすい単一モジュール構成を維持する。

## 2. スコープ

### 2.1 MVP スコープ

| カテゴリ | 内容 |
|---|---|
| タイムライン | おすすめ / フォロー中 / 全体の 3 タブ（既定はおすすめ）。全体は `GET /api/posts`、フォロー中は `GET /api/posts?following=true`（ログイン必須）、おすすめは `GET /api/posts/recommended`（M7 で Vault 推薦プロファイル + 端末内ランキング対応）。カーソルページネーション、引っ張って更新、追加読み込み。UI/API 刷新バッチでフィード先頭コンポーザー導線バー + スクロール FAB、コンポーザーモーダル（`@` / `#` 候補）へ刷新 |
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
| アーケード / ゲームプレイヤー | ボトムナビの「アーケード」。当時の 2 列グリッドは M7 で本家風の全画面縦スワイプフィード（`VerticalPager`、ログイン中 `recommended=true` / 未ログイン `shuffle=true`、Fresh / コメント / Bookmark / 共有）へ刷新。ゲーム投稿カードのサムネイル + 「ゲームをプレイ」から `GamePlayerScreen`（WebView）を開く | `GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`https://flaxia.app/game-loader/player?post=<postId>` |
| メディアアップロード | 新規投稿に画像・音声・動画・ドキュメントを添付。返信に 1 件添付（`gifKey`）。プロフィールでアバター更新（≤5MB、JPEG / PNG / GIF / WebP） | `POST /api/posts/prepare` → `PUT uploadUrl` → `POST /api/posts/commit`、`POST /api/posts/:id/replies/prepare` → PUT → `POST /api/posts/:id/replies/commit`、`POST /api/users/me/avatar` |
| 投稿の編集・削除 | 自分の投稿にオーバーフローメニュー（編集 / 削除）を表示。編集は本文のみ（添付は保持）、削除は確認ダイアログ付き | `PUT /api/posts/:id {text}`、`DELETE /api/posts/:id` |
| ブックマーク / Fresh 一覧 | ログイン済みプロフィールカードから遷移する保存済み投稿画面。ブックマーク / Fresh の 2 タブ、カーソルページネーション | `GET /api/bookmarks`、`GET /api/freshs`（認証必須、`{posts, nextCursor}` camelCase） |
| 検索 | タイムライン右上の検索アイコンから遷移。投稿 / ユーザー / ゲームの 3 タブ（タグ専用タブは UI/API 刷新バッチで撤去）。投稿タブでクエリ空のときトレンドタグ、入力中の `@` / `#` 候補チップ（280ms デバウンス）、`#tag` 単一トークンはタグ投稿 API（カーソルページネーション + `#tag` ヘッダー）、検索履歴（`flaxia_search_prefs`、最大 10 件）、結果は `PullToRefreshBox` | `GET /api/search/v2?q=&tab=posts\|users\|games&limit=20`、`GET /api/tags/:tag/posts?limit=&cursor=`、`GET /api/tags/trending`、`GET /api/tags/suggest`、`GET /api/users/suggest` |
| リアクション | 投稿 DTO の `reactions` を表示。PostCard にコンパクトなリアクションチップ + 16 種プリセット絵文字ピッカー。カスタムスタンプ画像は受信表示（第 2 拡張で送信・管理も追加）。件数は `formatCount` | `POST /api/posts/:id/reactions {emoji}` → `{emoji, reacted, reactions}`（トグル） |
| アンケート | PostCard 内に投票カード、結果と進捗バー、期限 / 投票済み表示。単一選択で投票・期限前は変更可 | `POST /api/polls/:pollId/vote {optionId}` → `{options, userVote}` |
| プロフィール編集 | 設定画面から遷移（`account/edit`）。表示名（≤50 文字）・自己紹介（≤200 文字）・アバター更新。保存後は `GET /api/me` で認証状態を更新（第 2 拡張でヘッダー・表示名色・称号を追加） | `PATCH /api/users/me` → `{user}`、`GET /api/me` |
| バックグラウンド通知 | WorkManager が 15 分間隔（CONNECTED）で通知を取得し、初回は最終確認時刻を初期化。新着未読があれば要約のローカル通知（チャンネル `flaxia_notifications`、ID 1001）を表示し、タップで通知タブへ遷移。Android 13 以降は `POST_NOTIFICATIONS` を要求（FCM なし） | `GET /api/notifications`（WorkManager `NotificationPollWorker`） |

### 2.2.1 第 2 拡張フェーズで追加した機能（M6）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| Flaxia+ プラン判定・上限 | `/api/me` の `user.badge_type == "flaxia_plus"` を `UploadLimits.forUser(user)` で判定。Free は最大 4 件 / 各 25MB / 合計 50MB、Flaxia+ は最大 **32** 件 / 各 128MB / 合計 256MB。返信 1 枠もプランのファイルサイズ上限に従い、アバターは全プラン 5MB 固定 | `GET /api/me`、`UploadLimits`、`MediaUploader` |
| 25MB 超チャンクアップロード | 16MB パート、最大 8 パート。`PUT uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>`（生チャンク + 元の `Content-Type`）→ `PUT uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1`（空ボディ）。25MB 以下は単一 PUT。`uploadBinary` / `uploadPart` / `finalizeChunkedUpload` は `authedCall` を通さず、ストレージ 401 でログアウトしない。読み込みは `BoundedRead`、順次実行、`IOException` / 5xx は最大 3 回リトライ、4xx 即時失敗、`UploadTooLargeException` / `UploadReadException` | `POST /api/posts/prepare` → PUT / chunk PUT + finalize → `POST /api/posts/commit`（返信も同様）、`POST /api/posts/:id/replies/prepare` |
| ゲームプレイヤー改善・レガシー SWF | SWF 投稿（`Post.swfKey` が `swf/` で始まる）は `https://flaxia.app/api/ogp-player/<postId>` を表示。Ruffle を unpkg から読み込み、main-frame レスポンスのみセッション Cookie なしの専用 OkHttp クライアントで取得して CSP ヘッダを除去（Ruffle は `preferredRenderer: 'webgl'`）。zip / HTML / wvfs は `https://flaxia.app/game-loader/player?post=<postId>`（トップレベルは公式 `https://flaxia.app`）にフォーカスモード JS を注入（ヘッダ / metrics を隠し、`#game` / iframe を全画面化、`#status` は loading / error 時のみ下部ピル）。WebView はテーマ背景・プログレス・初回ローディング・main-frame エラー / HTTP≥400 オーバーレイ（再試行 + 外部ブラウザ）、ライフサイクル pause / resume、keepScreenOn、ホスト許可リスト（`flaxia.app` / `sandbox.flaxia.app` / `*.flaxia.app`）、外部 http(s) 委譲、非 http(s) ブロック、スクロールバー / オーバースクロール / 長押し無効、全画面カスタムビュー、破棄時 destroy。`GamePlayerViewModel` が投稿メタデータでモード判定。SWF は上流アーケード一覧に含まれない。一部レガシー HTML 投稿は上流 404（クライアント側では修正不能）。M7 でサンドボックス連携マルチプレイの JS ブリッジを追加し、最終拡張（M8）でネイティブ WebSocket マルチプレイ（`FlaxiaAndroidGame` / `GAME_BRIDGE_JS` / `MultiplayerSession`、リレー専用）・ゲーム称号 / スコア / ID ブリッジ・ゲームローダー / SDK プロキシへ置き換えた。サンドボックスのトップレベルは公式 `https://flaxia.app/game-loader/player?post=<postId>` で、`/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` は `shouldInterceptRequest` / `ServiceWorkerClient`（`https://flaxia.app` 既定ポートへのリテラル GET のみ、最大 5 回デコード検証、リダイレクト無効、16MB 上限、失敗は合成 502、キャッシュ 64 件・64MB）が `sandbox.flaxia.app` から Cookie なしでプロキシし SDK は無改変で返す | `GET /api/posts/:id`、`https://flaxia.app/api/ogp-player/<postId>`、`https://flaxia.app/game-loader/player?post=<postId>`、`/api/multiplayer/*`、`wss://flaxia.app/api/ws/multiplayer` |
| 設定タブ（旧アカウントを置換） | ボトムナビは ホーム / アーケード / 通知 / 設定。`SettingsRoutes.ROUTE = "settings"`、`PROFILE_EDIT_ROUTE = "account/edit"`。旧アカウント UIのファイル群は削除し、`ProfileEdit` のみ `ui/account` に残す。`AppPreferences`（`flaxia_app_prefs`）が `ThemeMode` `SYSTEM` / `LIGHT` / `DARK` を StateFlow + SharedPreferences で保持し、`MainActivity` が `FlaxiaPulseTheme(darkTheme = ...)` に即時反映（永続化）。UI/API 刷新バッチで `SettingsComponents.kt` の統一カード（20dp 角丸 + 枠線）/ アクセントバー見出し + 説明 / `SettingsRow` / `ActionRow` / `ToggleRow` / アイコンバッジ / ステータスピル / ローディング / ヒントへ刷新し、セクション順を アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報 に統一（ログイン済みは緑グラデーションのプロフィールヘッダー、未ログインはログイン / 新規登録カード、テーマはインライン 3 択、Vault は 未有効 / ロック中 / 解除済み のピル、スタンプは件数ヘッダー、Crowd は説明 + 状態、アプリ情報はコンパクト表示）。アカウント（ログイン / 新規登録 / プロフィールを見る / プロフィールを編集 / 保存した投稿 / 予約投稿 / ログアウト。ログイン状態にかかわらず常時表示の「Flaxia+ / 課金プラン」行を末尾に追加し、公式 Web `https://flaxia.app/settings?category=billing` を `Intent.ACTION_VIEW` でシステムブラウザへ開く。アプリ内 WebView / 課金 API なし）、表示（テーマ 3 択）、通知（バックグラウンド通知トグルを通知画面から移動、`POST_NOTIFICATIONS` 権限フロー）、Vault（`VaultSettingsSection`）、カスタムスタンプ管理、Flaxia Crowd、サポート（バグを報告）、アプリ情報（バージョン `BuildConfig.VERSION_NAME`、免責、AGPL-3.0、Flaxia / GitHub リンク）。既存の機能・ダイアログ・外部リンクは維持 | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout`、`https://flaxia.app/settings?category=billing`（外部ブラウザ） |
| Flaxia Crowd バックグラウンド参加 | 設定画面内 `CrowdSettingsSection` のトグルのみ（専用ルート / 画面なし）。未ログインはトグル無効 + ログイン案内。同意未確認で ON にすると全画面同意シートが公式 `https://flaxia.app/settings?category=crowd` を WebView で表示（セッション Cookie を HttpOnly で同期し破棄時に削除、許可リスト、警告文）。約 1 秒間隔で JS プローブを評価し `'granted'` / `'ready'` / `'none'` を判定（上流ページが非表示の NSFW スイッチ等を事前マウントするため、`querySelectorAll('.settings-switch')` の checkbox を走査して `closest('label')` / 親要素テキストが `/crowd/i`（英語 "Help with Crowd computing" / 日本語 "Crowd への計算協力"）に一致する Crowd スイッチを優先し、なければ可視（`offsetParent !== null` かつ幅・高さ > 0）の先頭スイッチへフォールバック。granted → `consent_confirmed=true`、トグル ON 待ちならシートを閉じて FGS 開始、ready → `consent_confirmed=false`）。`CrowdBackgroundController`（`flaxia_crowd_prefs`, `EXTRA_OPEN_SETTINGS="open_settings"`, `CHANNEL_ID="flaxia_crowd"`, `NOTIFICATION_ID=2001`, `ACTION_START/STOP`, `setEnabled(): Boolean`）。`CrowdBackgroundService` は `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`、権限 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK` / `POST_NOTIFICATIONS`、低重要度常駐通知「Flaxia Crowd を実行中」+ 停止アクション、タップで MainActivity に `open_settings` extra → 設定タブ、`PARTIAL_WAKE_LOCK`、オフスクリーン WebView は `https://flaxia.app/?crowd_bg=minimal` を読み込み、`WebViewClient.shouldInterceptRequest` が `request.isForMainFrame` かつリテラル GET / `https` / host `flaxia.app` / 既定ポート（-1 / 443）/ パス `/` / クエリ完全一致 `crowd_bg=minimal` のみで in-app の最小ブートストラップ HTML（`CrowdMinimalBootstrap.kt`、ピン留めした公式 `/crowd/v0.11.7-0/index.js` を dynamic import して `initFlaxiaNodeConsent()` → `setFlaxiaNodeHostManagedConsent(true)` → `initFlaxiaNode(config)`、保存済み同意で自動起動・未設定 / 拒否は待機してバナーなし、import / 初期化失敗は `https://flaxia.app/` へフォールバック（エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープし、`console.error` は例外 / URL 詳細を含まない静的安全メッセージのみ）、`@flaxia/node` 0.11.7 の orchestrator `https://crowd.flaxia.app` / siteId `flaxia` / capabilities 6 種 / Theia adapter pins 8 件をピン留め、厳格 CSP（`script-src` の SHA-256 ハッシュディレクティブ完全一致）+ インライン script SHA-256 ハッシュ、`Cache-Control: no-store` / `nosniff`）を返し、`flaxia.app` / `*.flaxia.app` の画像・フォント・メディアは 204 で遮断（`/crowd/*` / `/api/*` は対象外、外部ホストは通過）、`setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)`、`mediaPlaybackRequiresUserGesture = true`、`onRenderProcessGone` でクラッシュせず `background_enabled=false` + 停止、`START_NOT_STICKY`、破棄時解放（モデルダウンロードは数百MB〜1GB以上になり得る）。バックグラウンド開始時に同意シート WebView を破棄し、有効中は前景同意 WebView を出さない。制約: Flaxia ログイン必須、ログイン済み実機でのランタイム FGS / 本格ノード実行は未検証、モデルダウンロード数百MB〜1GB以上、メモリ / バッテリー / 発熱、specialUse の OS / Play ポリシー、ピン留めしたバージョン / 設定 / capabilities / Theia adapter pins は上流 Crowd 更新時に手動同期が必要 | `https://flaxia.app/settings?category=crowd`、`https://flaxia.app/?crowd_bg=minimal`、`https://flaxia.app/`（フォールバック）、Foreground Service |
| リンクプレビュー | `GET /api/link-preview?url=`（認証、30 回/分）→ `{title, description, image, siteName, url}`。投稿には保存しない。PostCard で本文の最初の URL（`LinkText.extractFirstUrl` / `hostLabel`）について、ログイン中・非コンパクト時のみ全幅の枠付きカード（画像 84dp・最大高 168dp・2 行テキスト・サイト名）を表示（インメモリキャッシュ最大 100 件）。読み込み中 / 失敗 / 未ログイン / compact では非表示。クリックは外部ブラウザ、画像 URL は http(s) のみ | `GET /api/link-preview?url=` |
| 通報・DMCA | `POST /api/report`（認証）JSON `{post_id, category, dmca?}` → `{success, report_id}`。カテゴリ 11 種（`spam` / `harassment` / `inappropriate` / `misinformation` / `other` / `hate_speech` / `copyright` / `csam` / `malware` / `privacy` / `nsfw_untagged`）。`copyright` は `dmca: {work_description≤2000, reporter_email, sworn:true}` 必須。自分の投稿は不可。PostCard オーバーフローメニューの「通報」はログイン中かつ自分の投稿以外で表示。`ReportPostDialog` にカテゴリ radio・DMCA 入力・エラー / 成功表示 | `POST /api/report` |
| バグ報告 | `POST /api/bug-reports`（認証、multipart）: `feature`（`''` / `timeline` / `arcade` / `chat` / `crowd` / `account` / `other`）、`summary`（≤100、必須）、`details`（≤5000、必須）、`reproduction`（任意 ≤2000）、`language=ja`、`publicConfirmation='true'` 必須、`screenshotConsent`、`diagnosticsConsent`、`diagnostics` JSON（`appVersion`, `commit`, `os`, `browser`, `occurredAt` 各 ≤120・合計 ≤4096）、任意 `screenshot`（≤5MB、PNG / JPEG / WebP / GIF、同意必須）→ `{issueNumber, issueUrl, duplicate?}`。設定画面サポート行から `BugReportDialog`（機能ドロップダウン、カウンター、スクリーンショットピッカー / 同意、診断チェック、公開同意チェック、Issue 番号 / URL の成功画面、日本語エラーマッピング）。ログイン必須 | `POST /api/bug-reports` |
| カスタムスタンプ送信・管理 | `GET /api/stamps/all`（公開、`{stamps:[{id,name,url,user_id?,username?}]}`）、`GET /api/stamps`（自分の）、`POST /api/stamps`（multipart `file` + `name`。名前 `[A-Za-z0-9_]{1,30}`、`:name:` として保存、≤5MB JPEG / PNG / GIF / WebP、Free 5 個 / Flaxia+ 1000 個、重複 409）、`DELETE /api/stamps/:id`。リアクション一覧は `{emoji, count, reacted, stamp_url?}`。カスタムスタンプは既存のトグルに `{emoji: ":name:"}` で送信。リアクションピッカーは 16 種プリセット + 取得したカスタムスタンプ（5 分キャッシュ）を `stamp_url` 画像で表示。受信リアクションも `resolveUrl` で画像表示。設定 `StampSettingsSection` で件数 / 上限、作成ダイアログ（5MB 上限付き読み込み、名前フィルタ、プレビュー）、削除確認 | `GET /api/stamps/all`、`GET /api/stamps`、`POST /api/stamps`、`DELETE /api/stamps/:id`、`POST /api/posts/:id/reactions {emoji: ":name:"}` |
| 称号・表示名色・ヘッダー画像 | `PATCH /api/users/me`（multipart）: `display_name`（≤50）、`bio`（≤200）、`name_color`（空で解除、Flaxia+ / admin 限定、非 Plus は 403 `plus_required`、12 色パレット `#ef4444`, `#f97316`, `#f59e0b`, `#84cc16`, `#22c55e`, `#10b981`, `#14b8a6`, `#06b6d4`, `#3b82f6`, `#6366f1`, `#8b5cf6`, `#ec4899`）、`equipped_title_id`（空で解除、所有称号のみ）、`header`（≤5MB JPEG / PNG / GIF / WebP、画像サイズはサーバー側制限に従う）、`remove_header`。レスポンス `{user}` → `AuthRepository.refreshCurrentUser()`。`GET /api/titles/me` → `{titles:[{id,icon?,name,name_ja?,description,description_ja?,sort_order?,awarded_at?,equipped}], equipped_title_id}`、`PUT /api/titles/me/equipped {titleId: string\|null}`（`buildEquipTitleJson` で明示 `null`）。ProfileEdit UI はヘッダープレビュー / 選択 / 削除（5MB 上限）、Plus 限定 12 色 + デフォルト（ライブプレビュー、非 Plus はロック表示）、所有称号 radio リスト（アイコン URL / テキストフォールバック、読み込み / 再試行 / 空）、既存アバター / 表示名 / 自己紹介を維持。ProfileScreen は `headerUrl` でカバー表示。最終拡張（M8）でゲーム投稿起点の称号作成（`POST /api/titles/game`、ゲーム作者）・獲得（`POST /api/titles/game/award`、ログイン中プレイヤー、冪等、ゲームスコープ）を追加。`GameTitleRequest {postId, titleId, name, nameJa?, description?, descriptionJa?, icon?}` を上流 `POST /api/titles/game` / `/award` に送信する。プラットフォーム既存称号はクレーム不可・管理者向け API / 解放の対象外（所有済み称号の選択・装備のみ）。`language` / `ng_words` は編集しない | `PATCH /api/users/me`、`GET /api/titles/me`、`PUT /api/titles/me/equipped`、`POST /api/titles/game`、`POST /api/titles/game/award` |
| マルチプレイ（サンドボックスゲーム / ネイティブ WebSocket） | M6 当時の専用画面 / ルート / TopAppBar アクション / `strings_multiplayer.xml` は M7 で削除済み。最終拡張（M8）で `GamePlayerScreen` のサンドボックスローダーに `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)` と `GAME_BRIDGE_JS` を注入する方式へ置き換えた。`GAME_BRIDGE_JS` はページごとに `SecureRandom` で生成したトークンをクロージャに保持し、opaque origin（`event.origin === 'null'`）かつゲーム iframe の `contentWindow` に一致する `window.message` の許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）のみを転送、ネイティブは `send` のトークンを定数時間比較（`MessageDigest.isEqual`）し 256k 文字超のペイロードを拒否、ネイティブからは `window.__flaxiaDispatchToGame` で iframe へ `postMessage` する（上流整合バッチでフルスクリーン / Fresh / コンポーズを追加）。`MULTIPLAYER_CONNECT {gameId, roomId?}` は `POST /api/multiplayer/rooms`（`roomId` なしは作成 + 参加）→ `POST /api/multiplayer/rooms/:id/join` → `POST /api/multiplayer/rooms/:roomId/socket-ticket` → `wss://flaxia.app` + `wsUrl` + `?ticket=...` の OkHttp WebSocket（Cookie なし、ping 20 秒、read タイムアウトなし、URL / チケット非ログ）で接続。リレー専用（`MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回、`signal` 無視、`peer_data` は `{v:1,id,data}` 重複排除エンベロープ）、120 秒ハートビート `request_state`、世代ガード、切断 / 破棄時のソケットクローズ + best-effort leave。`POST_SCORE` / `REQUEST_IDENTITY` / `CREATE_TITLE` / `AWARD_TITLE` もネイティブで処理する。WebView へのセッション Cookie 同期は行わない（読み込み前 / 破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` 失効 + 全 Cookie 削除 + flush、サードパーティ Cookie 拒否） | `/api/multiplayer/rooms`、`/api/multiplayer/rooms/:id/join`、`/api/multiplayer/rooms/:id/leave`、`/api/multiplayer/rooms/:roomId/socket-ticket`、`/api/multiplayer/scores`、`wss://flaxia.app/api/ws/multiplayer` |

### 2.2.2 第 3 拡張フェーズで追加した機能（M7）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| タイムライン 3 タブ + おすすめ | おすすめ / フォロー中 / 全体（`TimelineTab.RECOMMENDED` / `FOLLOWING` / `GLOBAL`、既定おすすめ）。全体は `GET /api/posts`（返信を除く）、フォロー中は `GET /api/posts?following=true`（ログイン必須、未ログインは 401 導線）、おすすめは `GET /api/posts/recommended`。おすすめはログイン済み + Vault ロック解除 + 推薦プロファイル（Vault アイテム `reco-profile-v1`、768 次元正規化ベクトル、JSON `{v:1,dim,vector,sourceCount,sourceVersion,builtAt,model:"weighted-mean-v1"}`、TTL 15 分）があるとき `GET /api/posts/recommended?limit=40&client_rank=1&include_vectors=1&cursor=...` を呼び、`posts` / `next_cursor` / `vectors`（int8 量子化 `{scale, data}` 標準 base64 × scale、`vector_meta` の dim、768 次元）/ `base_scores` を端末内ランキング（`util/RecommendationMath.kt`: `decodeEncodedVector`、正規化コサイン、base score の [0,1] クランプ、`personalWeight=0.45`、MMR `lambda=0.75`、著者ごと最大 2 件、安定タイブレーク）に使用。プロファイルベクトルは端末外へ出さない。プロファイル欠損 / 失効時は `GET /api/recommendations/profile-sources`（自分のインタラクションシグナル + Crowd 埋め込み基盤の公開投稿埋め込み）から加重平均 → L2 正規化で再構築し、暗号化して Vault に保存（Vault ロック解除中のみ）。未ログイン / Vault ロック中 / プロファイルなし / API エラー時はサーバー順のおすすめフィード（`client_rank` / `include_vectors` なし）へフォールバック。バッチキュー、ID 重複排除、世代ガード、認証 / Vault 状態遷移時のおすすめ再取得 | `GET /api/posts/recommended`、`GET /api/recommendations/profile-sources`、Vault `reco-profile-v1` |
| Vault + 暗号化下書き | `/api/vault/keys` エンベロープ（`enabled`, `salt`, `recovery_salt`, `kdf_params{alg:"PBKDF2-SHA256",iterations}`, `wrapped_vk`, `recovery_blob`, `vk_version`, `devices`）。クライアント暗号 `data/vault/VaultCrypto.kt`（純 JVM/JCA）: 手動 PBKDF2-HMAC-SHA256（UTF-8 パスワード）、AES-GCM-128、AAD コンテキスト `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1` / `flaxia.vault.itemkey.v1:<itemId>` / `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式 `base64(iv).base64(ciphertext)`（標準 base64）、salt 16 / VK 32 / IV 12 bytes、反復は導出 1..10,000,000（既定 600,000、エンベロープ検証 100,000..10,000,000）。既存リカバリーフレーズのロック解除は NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみ（BIP-39 ワードリスト / チェックサムは既存フレーズの解除では検証せず、誤フレーズは AES-GCM 失敗で `WRONG_RECOVERY_PHRASE`）。`VaultManager` は `VaultState` StateFlow（`Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`）、VK をメモリのみに保持しロック時に `fill(0)` ゼロ化（永続化しない）。鍵状態は鍵世代カウンタと同期して更新し、ロック / ログアウト後に遅れて完了した解除は採用しない（stale unlock を破棄）。`AppContainer` が認証状態を購読し `LoggedOut` / ユーザー名変更時にロック。設定画面 `VaultSettingsSection` で状態表示、パスワード（マスク）/ リカバリーフレーズ（複数行）解除、ロック、日本語エラー（解除ダイアログは送信直後に秘密入力をクリア）。下書きは kind `post_draft`、ID は `VaultCrypto.newItemId()`（16 バイト base64url、`^[A-Za-z0-9_-]{10,40}$`）、Web 互換暗号化ペイロード `{"format":1,"kind":"post_draft","value":{"id","text","savedAt" (epoch ms),"visibility"}}`（visibility `public` / `unlisted` / `private` / `direct`、既定 `public`、未知値は `private`、`normalizeDraftVisibility`）、保存上限 20 件（`listDrafts` は壊れた / 復号不能な項目を項目単位でスキップし、`KEY_CHANGED` / `Cancellation` は伝播。復号できた全下書きを返し、UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`）。アプリからの保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは `loadDraft` がコンポーザーを開かず、日本語メッセージ（unlisted→限定公開、direct→ダイレクト、private / その他→非公開）で拒否する（削除 / すべて削除は可能）。コンポーザーに「下書きに保存」（テキストのみ、添付は保存されない注記、保存後シートを閉じる）と「下書き (N)」→ `TimelineDraftsPanel`（ロック中は設定で解除案内 → Settings、解除済みはスニペット / 時刻 / 読み込む / 削除 / すべて削除確認、x/20、空 / 読み込み / エラー）。public 下書きの読み込みは本文へ反映し添付 / 予約日時をクリア。Vault API は `GET /api/vault/keys`、`GET /api/vault/items?kind=`、`PUT /api/vault/items/:id`、`DELETE /api/vault/items/:id?vk_version=`、`DELETE /api/vault/items?kind=&vk_version=`（すべて `authedCall`、409 は `KEY_CHANGED` で再ロック、削除 404 は無視）。公式 `/api/vault/*` は auth authority へ sessionGrant でプロキシされるが、解除にはセッション Cookie + パスワード / リカバリーフレーズが必要（SRP 不要）。M7 時点ではロック解除と下書き・推薦プロファイルのみだったが、最終拡張（M8）で有効化とエンベロープローテーション / リカバリーフレーズ生成を追加した（VK 自体のデバイス失効ローテーション・デバイス鍵 / QR ペアリングは公式 Web 設定のみ） | `/api/vault/keys`、`/api/vault/items`、`/api/vault/items/:id` |
| 予約投稿 | Post DTO に `status` / `scheduled_at` を追加。`util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット）・妥当な暦日・未来・最大 365 日先を検証し UTC `.SSSZ` に正規化（上流 `scheduled-time.ts` と一致）。コンポーザーの「予約投稿」FilterChip + 2 段階 Material 3 `DatePickerDialog` / `TimePicker`、選択済みチップに整形日時（`formatScheduledDateTime`）と解除。テキストのみは `POST /api/posts/commit {text, scheduledAt}`（postId なし）、添付付きは prepare → PUT（チャンク対応）→ `POST /api/posts/commit {postId, text, attachments, scheduledAt}`（`PostRepository.createScheduledPost` / `commitPost(..., scheduledAt)`）。サーバーが `status=scheduled` を設定。送信後メッセージ「予約投稿しました」、タイムラインは即時更新しない。一覧 `GET /api/posts/scheduled` → `{posts}`（`scheduled_at` 昇順）、今すぐ公開 `POST /api/posts/:id/publish-now` → `{post}`、削除 `DELETE /api/posts/:id`。サーバーの編集は 400、再スケジュール API なし（最終拡張 M8 でクライアント側の削除 + 再作成による編集 UI を追加）。Timeline TopAppBar の DateRange アクション（ログイン中）と設定アカウント行「予約投稿」から `ScheduledRoutes.ROUTE="scheduled"` へ遷移。`ScheduledScreen` / `ScheduledViewModel` は push 遷移、ログイン案内、読み込み / エラー / 空、予約中チップ + 予約日時 + 作者 + 本文 + 添付プレビューのカード、今すぐ公開、確認付き削除、投稿ごと pending、メッセージ。取得と公開 / 削除後の状態更新には世代 / ユーザーガードを適用し、古い応答を無視する | `GET /api/posts/scheduled`、`POST /api/posts/commit`、`POST /api/posts/:id/publish-now`、`DELETE /api/posts/:id` |
| アーケード本家風刷新 | 全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。全画面サムネイル + グラデーションスクリム、中央プレイボタン / ページタップ → GamePlayer、右側フローティングアクションレール Fresh（rose アクティブ / 件数）/ コメント（reply アイコン + 件数 → スレッド）/ Bookmark（アクティブ / 件数）/ 共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザ）、左下タイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前の先読みページネーション、読み込み中 / 終端表示、Snackbar、空 / エラー / 読み込み。UI/API 刷新バッチでトップバーの更新アイコンと手動 `LinearProgressIndicator` を撤去し、1 ページ目のみの `PullToRefreshBox`（best-effort、空 / エラーはスクロール可能）へ統一、件数 / 説明は `formatCount` 表記。ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset`（`GameApi.getGames(recommended=...)` / `GameRepository`）。`ArcadeViewModel(gameRepository, postRepository, authRepository)` が Fresh / Bookmark を `PostRepository` 経由でトグル（ログイン案内、pending ガード、世代レースガード、認証遷移時の世代更新）。実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。文字列 `arcade_play` / `arcade_tap_to_play` / `arcade_swipe_hint` / `arcade_share` / `arcade_content_*` | `GET /api/games?recommended=true&limit=20&offset=...`、`GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`POST /api/posts/:id/fresh`、`POST /api/posts/:id/bookmark` |
| マルチプレイ UI 削除（M7 当時） | 専用 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` と GamePlayerScreen TopAppBar の「マルチプレイ」ボタンを削除（`multiplayer/{postId}` ルートも削除）。最終拡張（M8）で `GamePlayerScreen` 内の `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` + ネイティブ WebSocket マルチプレイ（リレー専用）へ置き換えた（詳細は 2.2.3） | ネイティブ WS（`/api/multiplayer/*`、`wss://flaxia.app/api/ws/multiplayer`）+ サンドボックスゲームブリッジ |


### 2.2.3 最終拡張フェーズで追加した機能（M8）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| Vault 有効化 / エンベロープローテーション | 埋め込み 2048 語英語 BIP-39 ワードリスト（`util/Bip39.kt`）で 12/15/18/21/24 語（既定 24 語 = 256-bit entropy、Web の `generateRecoveryPhrase` 相当）を生成、NFKD 正規化、チェックサム検証。SRP-6a 再認証（`util/Srp.kt`、上流 `shared/srp.ts` 互換: 2048-bit 群、SHA-256、KDF `sha256-v1` / `pbkdf2-600k-v2`（`srp_kdf` 欠損時は既定）、PBKDF2-HMAC-SHA256 600k）で `POST /api/auth/reauth/start` → `{challenge_id, salt, B, srp_kdf?}` → `{challenge_id, A, M1}` 標準 Base64（単回使用）。`AuthRepository(authManager, api)` の `createSrpProof` が生成。`Disabled` 状態の「Vault を有効化」で 24 語フレーズ（番号付き表示 / 再生成 / コピー / 保存確認チェックボックス）と現在パスワードを入力し、`POST /api/vault/keys {current_srp, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256", iterations:600000}, wrapped_vk, recovery_blob}` → `{enabled:true, vk_version:1, device_id:null}`（デバイスペアリングなし）、VK をメモリ保持して `Unlocked(1)`。`Unlocked` 状態の「鍵をローテーション（リカバリーフレーズ再生成）」は同じ VK を保持し、新 24 語フレーズ + 新 salt / recovery_salt で `wrapped_vk` / `recovery_blob` を既存 `kdf_params` で再ラップ。`GET /api/theia/sessions?keys=1` のインベントリ（`theia_session_keys:[{id, item_key_wrapped, item_key_wrapped_before}]`、before は現在値と同一、全セッションが現在の `vk_version` 一致必須）を添えて `PUT /api/vault/keys {current_srp, vk_version, salt, recovery_salt, kdf_params, wrapped_vk, recovery_blob, theia_session_keys}` → `{enabled:true, vk_version: current+1}`。サーバーは vault_keys / vault_items / Theia セッションの `vk_version` を進める。`VaultManager` は `Unlocked(newVersion)` に更新しプロファイルキャッシュを破棄。成功後に鍵世代 / 状態が変化していた場合は `refreshStatus()` を呼び出してから `VaultException(LOCKED, "サーバー側で Vault が更新されました。もう一度ロック解除してください")` を投げる（stale 成功を採用しない）。誤パスワード 401 は `WRONG_PASSWORD`、409 は `KEY_CHANGED` + 再ロック、404 は `VAULT_DISABLED` + 再ロック。`POST/PUT /api/vault/keys` は誤パスワード 401 でアプリセッションを破棄しないため `authedCall` を通さない（Cookie は送信）。有効化 / ローテーションのダイアログは送信直後・破棄時に秘密入力をクリアし、リカバリーフレーズのクリップボードは閉じる / 再生成 / 送信 / 破棄時にベストエフォートで消去する。パスワード / フレーズはログ・永続化しない。VK 自体のローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリングは未実装（公式 Web 設定のみ） | `POST /api/auth/reauth/start`、`POST /api/vault/keys`、`PUT /api/vault/keys`、`GET /api/theia/sessions?keys=1` |
| ネイティブ WebSocket マルチプレイ | 最終拡張（M8）で旧方式を撤去し、`GamePlayerScreen` のサンドボックスローダーに `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（メインスレッド、ページごとに `SecureRandom` で生成するトークンを定数時間比較（`MessageDigest.isEqual`）、256k 文字超の payload を拒否）と `GAME_BRIDGE_JS` を注入する。`GAME_BRIDGE_JS` はトークンをクロージャに保持し、`window.message` は `origin === 'null'` かつゲーム iframe の `contentWindow` 一致のものだけを許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）でトークン付き転送、ネイティブからは `window.__flaxiaDispatchToGame` で iframe へ `postMessage(obj, '*')`。データ層は `data/api/MultiplayerModels.kt` / `MultiplayerApi.kt`、`repository/MultiplayerRepository.kt`（`createRoom` / `joinRoom` / `leaveRoom` / `createSocketTicket` / `submitScore` は `authedCall`、`getScores` は公開、`openMultiplayerSocket(wsUrl, ticket, listener)` は Cookie なし standalone OkHttp WS、ping 20 秒 / read 0 / URL・チケット非ログ）、`data/multiplayer/MultiplayerProtocol.kt` / `MultiplayerSession.kt`。REST: `POST /api/multiplayer/rooms {gameId, maxPlayers:8, isPublic:true}` → `{roomId, gameId, hostId, maxPlayers, isPublic, createdAt}`、`POST /api/multiplayer/rooms/:id/join` → `{success, roomId, userId, wsUrl}`、`POST /api/multiplayer/rooms/:id/leave`、`POST /api/multiplayer/rooms/:roomId/socket-ticket` → `{ticket}`（60 秒 TTL、30 回/分）、`POST/GET /api/multiplayer/scores`。`MULTIPLAYER_CONNECT {gameId, roomId?}`: `roomId` あれば直接参加、なければルーム作成 → 参加、チケット発行、`wss://flaxia.app` + `wsUrl` + `?ticket=...` へ接続（同一 gameId + roomId の重複 CONNECT は保留 / 接続中は無視、`dispose()` でセッションの子ジョブをキャンセル）、120 秒ごとに `{"type":"request_state"}`（DO inactivity 300 秒対策）、世代ガード + `synchronized` 状態、切断 / 破棄でソケットクローズ + 任意で退室。`buildMultiplayerSocketUrl` は相対または `wss://flaxia.app` / `*.flaxia.app` の絶対 URL のみ許可（`ws://` / `http://` / 他ホストを拒否）、`?ticket=...` を設定し `token` クエリを除去する。リレー専用（WebRTC P2P なし）: ソケット開始時に `MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回送信、サーバーの `signal` は無視、`peer_data` は上流の重複排除エンベロープ `{v:1,id,data}` で送受信 / 展開 / 既出 ID 破棄、上限制限（チャット 500 文字、peer data 64KB、WS フレーム 128KB 等）。サーバー `room_state`→`MULTIPLAYER_ROOM_STATE`、`player_joined/left/ready`、`game_start`→`MULTIPLAYER_GAME_START`、`game_state`→`MULTIPLAYER_STATE`（gameId 注入）、`player_input`→`MULTIPLAYER_PLAYER_INPUT`、`game_over`→`MULTIPLAYER_GAME_OVER`、`host_changed`、`chat`、`error`→`MULTIPLAYER_ERROR`、`peer_data`→`MULTIPLAYER_PEER_DATA`。ゲーム→WS: `MULTIPLAYER_SET_READY`→`ready`、`MULTIPLAYER_START_GAME`→`start_game`、`MULTIPLAYER_INPUT`→`input`（`timestamp` は現在時刻に上書き、ゲーム側 timestamp 無視）、`MULTIPLAYER_CHAT`→`chat`、`MULTIPLAYER_REQUEST_STATE`→`request_state`、`MULTIPLAYER_SEND_PEER_DATA`→`peer_data`（エンベロープラップ）。エラーコードは `UNAUTHENTICATED` / `FORBIDDEN` / `RATE_LIMITED` / `NETWORK` / `ROOM_JOIN_FAILED` / `CONNECTION_ERROR` / `DISCONNECTED` などに日本語メッセージを付与。ゲームローダー / SDK プロキシ: サンドボックスのトップレベルを公式 `https://flaxia.app/game-loader/player?post=<postId>` に変更し、SDK 既定の `allowedOrigins` / `targetOrigin` と一致させる。`WebViewClient.shouldInterceptRequest` と `ServiceWorkerClient`（サンドボックスモードのみ）は `isGameLoaderProxyRequest` で `https://flaxia.app` 既定ポート（-1 / 443）へのリテラル `GET` のみを受け付け、`uri.encodedPath` + `encodedQuery` の最大 5 回パーセントデコード検証（`..` / `%2e%2e` / `%252e%252e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 残存 `%XX` は拒否）を行い、`flaxia.app` の `/game-loader/*`（ローダー HTML / JS モジュール / CSS / SW / worker / 画像等）と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` を `https://sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒タイムアウト、User-Agent、`followRedirects(false)` / `followSslRedirects(false)` で 3xx は失敗）で取得し、本文を改変せず返す（SDK は byte-identical、オリジン書き換えなし）。`/api/*` は `flaxia.app` へそのまま通信する（descriptor / archive は `flaxia.app` URL を返し、`/api/wvfs-zip/*` の 302 は CSP で許可される）。純粋ヘルパーは `util/GameLoaderProxy.kt`（`isGameLoaderProxyRequest` / `isGameLoaderProxyTarget` / `isGameLoaderProxyPath` / `upstreamGameLoaderUrl` / `isGameLoaderHtml` / `isGameShellHtml` / `gameLoaderContentType` / `gameLoaderProxyResponseHeaders` / `gameLoaderCacheTtlMs` / `gameLoaderAllowsStaleFallback` / `isGameLoaderContentLengthAllowed` と定数 `GAME_LOADER_MAX_RESPONSE_BYTES = 16MB` / `GAME_LOADER_CACHE_MAX_ENTRIES = 64` / `GAME_LOADER_CACHE_MAX_TOTAL_BYTES = 64MB`）。レスポンスヘッダは自前生成のみ（`Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin` / `Cache-Control: no-cache` / `X-Content-Type-Options: nosniff` / `Content-Type` + HTML 用 CSP）を返し、上流ヘッダ（CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie 等）は一切コピーしない。トップレベル HTML（`/game-loader/player`）は厳格 CSP（`default-src 'none'; script-src 'self'; style-src 'self'; worker-src 'self'; connect-src 'self'; frame-src 'self' https://sandbox.flaxia.app; base-uri 'none'; form-action 'none'`）、`/game-loader/game-shell.html` のみ上流同等の緩和 CSP（`sandbox allow-scripts allow-pointer-lock; ... blob: 'unsafe-inline' 'unsafe-eval' ... frame-src 'none'; frame-ancestors 'self' https://flaxia.app`）。本文は Content-Length 事前確認 + `readBytesBounded` で 16MB 上限、超過は失敗（合成 502、キャッシュしない）。キャッシュはパス + クエリキーのイン・メモリ `ConcurrentHashMap`（最大 64 件 AND 合計 64MB、古い順に退避、TTL HTML 5 分 / 静的アセット・SDK 30 分、stale フォールバックは static/SDK のみ）。プロキシ対象の取得失敗は WebView の通常ネットワークへフォールバックせず合成 502（`text/plain; charset=utf-8`、`Cache-Control: no-store`、`X-Content-Type-Options: nosniff`、空ボディ）を返す。`ServiceWorkerController.getInstance().setServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付きで登録し最後の破棄で `setServiceWorkerClient(null)` により解除して（失敗時は無害な GET 専用プロキシが残る）`/game-loader/sw.js` を `flaxia.app` で提供、スコープ `https://flaxia.app/game-loader/` の Service Worker がローカルキャッシュ再生（`game-shell.html` iframe、`mode: cache`）と WVFS フォールバック（`mode: wvfs`）を行う。インライン埋め込み SDK・バンドル SDK・`flaxia.app` を含む明示的 `allowedOrigins` のゲームは公式 Web 同様に動作し、`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応（公式 Web でも動作しない）。制約: 未対応エントリ（`.md` / `.DS_Store` 等）を含む ZIP や `<script type="module">` のゲームは WVFS フォールバック（上流ランタイムの挙動）、リレー専用で WebRTC P2P の低遅延経路なし、ログイン済み実機でのライブ実行は未検証 | `/api/multiplayer/rooms`、`/api/multiplayer/rooms/:id/join`、`/api/multiplayer/rooms/:id/leave`、`/api/multiplayer/rooms/:roomId/socket-ticket`、`/api/multiplayer/scores`、`wss://flaxia.app/api/ws/multiplayer` |
| 称号作成 / 獲得・スコア・ID ブリッジ + `ApiException` コード修正 | `POST /api/titles/game`（ゲーム作者、`{postId, titleId, name, nameJa?, description?, descriptionJa?, icon?}` → 201/200 `{title, created}`）と `POST /api/titles/game/award`（ログイン中プレイヤー、同じボディで `name` 必須、冪等、ゲームスコープのみ、プラットフォーム既存称号は対象外 → `{title_id, awarded:true}`）を `GameTitleRequest` / `createGameTitle` / `awardGameTitle`（`UserApi` / `UserRepository`、`authedCall`）で追加。ゲームブリッジは `CREATE_TITLE` / `AWARD_TITLE` を SDK 上限で検証し REST 実行 → 親へ `TITLE_CREATED` / `TITLE_AWARDED {titleId}` + Toast「称号を作成しました」/「称号を獲得しました」、失敗は `TITLE_ERROR {code, message≤500, titleId?}`（`errorCode` が `^[A-Za-z][A-Za-z0-9_]{0,63}$` に一致するサーバー `code` を優先、例 `TITLE_NOT_FOUND` / `TITLE_LIMIT` / `TITLE_CONFLICT` / `INVALID_TITLE` / `RATE_LIMITED` / `FORBIDDEN`、なければ HTTP ステータス 400→`INVALID_TITLE` / 401→`UNAUTHENTICATED` / 403→`FORBIDDEN` / 404→`POST_NOT_FOUND` / 409→`TITLE_CONFLICT` / 429→`RATE_LIMITED` / その他→`INTERNAL`、`IOException`→`NETWORK`）。`POST_SCORE {score, label}` は有限 0..1e9・label ≤64 を検証し `MultiplayerRepository.submitScore(SubmitScoreRequest(gameId=postId, score, label))` → 親へ `SCORE_SUBMITTED {score, label}`、失敗時 Toast「スコアを送信できませんでした」。`REQUEST_IDENTITY` → 親へ `PLAYER_IDENTITY {identity:{userId, username, displayName, avatarKey, equippedTitle:{id, name, nameJa, description, descriptionJa, icon}|null}}`（`AuthState.LoggedIn` と `equipped_title_id` から構築、未ログイン / Loading は null）。称号はゲーム投稿起点のゲーム作者作成 / プレイヤー獲得のみが可能で、プラットフォーム既存称号のクレーム / 管理者 API は対象外（ProfileEdit は所有済み称号の選択・装備のみ）。`ApiException` / `FlaxiaApi.parseApiError` は `errorCode` に JSON の `code` を優先採用し（なければ `error`）、`message` は `error`（なければ HTTP ステータス）のままとして既存のメッセージ判定を維持しつつ称号 / バグ報告 / スタンプ / プロフィール等のコード判定を正確にした。ゲームブリッジのエラーコードはサーバーの `code` が `^[A-Za-z][A-Za-z0-9_]{0,63}$` に一致する場合優先採用する | `POST /api/titles/game`、`POST /api/titles/game/award`、`POST /api/multiplayer/scores` |
| 予約投稿編集（削除 + 再作成） | サーバーに編集 / 再スケジュール API はなく `PUT /api/posts/:id` は 400 のため、`PostRepository.rescheduleScheduledPost(oldPost, newText, newScheduledAt, workDir, maxFileBytes)` でクライアント側に「新しい予約投稿を作成 → 元の予約投稿を削除」を実装。添付なしは `createScheduledPost(newText, newScheduledAt)` → `deletePost(oldPost.id)`。添付ありは position 順に `UploadFileSpec` を構築（`util/MediaTypes.kt` の `filenameForKey` / `contentTypeForKey`、拡張子マップ、URL デコード済み最終セグメント / パストラバーサルフォールバック）、`preparePostUpload` → 添付ごとに所有者認証付き `downloadAttachment`（エンジン `FlaxiaApi.downloadToFile(url, destination, maxBytes)`、セッション Cookie、`Accept: */*`、UA、Content-Length / ストリーミング上限 → `ApiException(413, "too_large")`、64KB バッファ、キャンセル `ensureActive`、部分ファイル削除）→ `MediaUploader` で順次 / チャンク再アップロード → `commitPost(newPostId, newText, newAttachments, scheduledAt)` → 旧投稿削除。エラーは伝播（新規作成後に削除失敗した場合は UI が一覧を再同期）、一時ファイル cleanup、メディアバイトはログ出力しない。UI は予約カードの「編集」→ `EditScheduledDialog`: 注記「保存すると新しい予約投稿を作成し、元の予約投稿を削除します（添付メディアは再アップロードされます）」、本文（プリフィル、x/200 + 検証）、現在 / 選択後の予約日時と 2 段階 Material 3 `DatePickerDialog` / `TimePicker`、インライン `rescheduleError`、確認「更新」（保留中「更新中…」+ spinner）、キャンセル、成功時 `rescheduledPostId` で自動クローズ。`ScheduledViewModel(postRepository, authRepository, cacheDir: File? = null)` に `pendingEditIds`（`pendingIds` に含む）/ `rescheduleError` / `rescheduledPostId`、`reschedulePost(post, newText, newLocalDateTime)`（`PostText`・`ScheduledTime` ローカル→オフセット付き ISO→UTC 検証、ログイン / ステータス / cacheDir ガード、`UploadLimits.forUser(user).maxFileBytes`、一意一時ディレクトリ、世代 / アカウントガード、成功時は元投稿 ID の位置を置換 +「予約投稿を更新しました」、失敗時はエラー表示と一覧再同期）、`clearRescheduleError()`、`consumeRescheduledPostId()` を追加。`rescheduleScheduledPost` は開始時・commit 前・旧投稿削除前に `isStillScheduled(oldId)`（`getScheduledPosts()` 再確認）を行い、新規作成後に旧投稿が既に予約でなくなっていれば新規投稿をベストエフォート削除（ロールバック）して 409 `old_not_scheduled` を投げ、旧投稿削除の 404 は許容する。`ScheduledViewModel` は `old_not_scheduled` を「予約投稿は既に公開または削除されています」に変換する。添付はダウンロード後に `MediaTypes.sniffContentType`（失敗時 `contentTypeForKey` フォールバック）で Content-Type を判定してから `preparePostUpload` / アップロードする。一時ファイルは finally で削除する | `POST /api/posts/commit`、`POST /api/posts/prepare`、`PUT uploadUrl`（チャンク含む）、`GET attachment`、`DELETE /api/posts/:id` |

### 2.2.4 上流整合・運用整備バッチ（M8 後）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| CI / Dependabot / 任意リリース署名 | `.github/workflows/android.yml`（`main` への push / pull_request / `workflow_dispatch`、JDK 21、Android SDK `platforms;android-37.1` / `build-tools;37.0.0`、`testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace`、テスト / Lint / APK レポートを成果物アップロード・保持 7 日）。`.github/dependabot.yml`（週次 gradle / github-actions、最大 5 PR、グループ化、自動マージなし）。`app/build.gradle.kts` は環境変数または Gradle プロジェクトプロパティの `RELEASE_KEYSTORE_PATH`（絶対パスまたはプロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` がすべて揃いキーストアが存在する場合のみ `release` 署名を有効化し、未設定時は unsigned APK にフォールバック。アプリバージョンは Gradle プロパティ `appVersionName`（既定 `0.1.0`）/ `appVersionCode`（既定 `1`）で上書き可能。秘密情報はコミットしない | `.github/workflows/android.yml`、`.github/dependabot.yml`、`app/build.gradle.kts` |
| Release ワークフロー | `.github/workflows/release.yml`（名称 `Release`、`v*` タグ push / `workflow_dispatch` の必須入力 `tag`（例: `v0.1.0`）、`permissions: contents: write`、`concurrency: release-${{ github.ref }}` で cancel-in-progress false）。JDK 21 + Android SDK `platforms;android-37.1` / `build-tools;37.0.0` + Gradle キャッシュ。タグから `VERSION_NAME="${TAG#v}"`、`VERSION_CODE="${GITHUB_RUN_NUMBER}"` を決定し `testDebugUnitTest lintDebug assembleRelease -PappVersionName -PappVersionCode` を実行。Secrets `RELEASE_KEYSTORE_BASE64` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` があればキーストアを `$RUNNER_TEMP/release.keystore` に `umask 077` でデコードし絶対パスの `RELEASE_KEYSTORE_PATH` を渡して署名（終了時に `if: always()` で削除）、なければ unsigned フォールバックをログ・サマリーに表示。`app-release.apk`（署名）または `app-release-unsigned.apk` を `FlaxiaPulse-<tag>.apk` にコピーし `apksigner verify --verbose --print-certs`（可能時）、artifact アップロード、`gh release view` の有無で `gh release upload --clobber` または `gh release create --title "Flaxia Pulse <tag>" --generate-notes` を冪等に実行 | `.github/workflows/release.yml` |
| ログアウト / アカウント切替クリーンアップ | `AppContainer.clearAccountScopedState()` を `LoggedOut` / ユーザー名変更時に実行: Vault ロック（既存）、`CrowdBackgroundController.stopForAccountChange(appContext)`（`background_enabled=false` / `consent_confirmed=false` 保存、サービス停止、通知 ID 2001 キャンセル）、`util/WebViewStorageCleanup.kt` の `clearWebViewStorage(appContext)`（メインスレッドへ投稿し `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`、`WebViewDatabase.clearFormData` を best-effort）、既存の `clearImageCaches()`（Coil メモリ / ディスク）。WebView の HTTP キャッシュは明示的にクリアしない（ゲームプレイヤーはセッション Cookie を同期せず、Crowd 同意シートは破棄時に失効させる） | `FlaxiaPulseApp.kt`、`CrowdBackgroundController.kt`、`util/WebViewStorageCleanup.kt` |
| ゲームブリッジ上流整合 | `GAME_BRIDGE_JS` の許可タイプに `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` を追加。`REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED`（プレイヤーは既に全画面、`FULLSCREEN_DENIED` ヘルパーあり）。`REQUEST_FRESH` → ログイン中のみ `PostRepository.toggleFresh(postId)`（`authedCall`）で成功 `FRESH_GRANTED`、未ログイン / 401 はログイン案内 Toast + `FRESH_DENIED`、失敗はエラー Toast + `FRESH_DENIED`。`REQUEST_COMPOSE {text?}` → 未ログインならログイン案内 Toast（ゲームへ応答しない）、ログイン中は `PostText.MAX_LENGTH`（200 文字）へ切り詰めた本文をプリフィルした投稿ダイアログ（1–200 文字検証 + カウンター、`PostRepository.createPost`、失敗時ダイアログ維持、キャンセル非投稿、上流 `openComposer` は応答を返さないためゲームへ応答せず GamePlayer 内に留まりスレッドへ遷移しない）。文字列 `arcade_compose_*` / `arcade_fresh_*` | `GamePlayerScreen.kt`、`PostRepository`、`strings_arcade.xml` |
| アクセシビリティ / 文字列 | 視認ラベルがあるアイコンの重複 `contentDescription` を `null` に整理（`TitleIcon`、`ScheduledScreen` 編集アイコン、スタンプ画像、PostCard の一部アイコン等）、クリック可能な行 / アバター / アクションカード / 通知 / 検索ユーザー / スタンプピッカー / 設定行に `Role.Button`、Crowd スイッチに `contentDescription`。`NotificationsScreen` のハードコード文言を `strings_notifications.xml` へ移動（`notification_extra_count_format` / `poll_ended` 含む）、ProfileScreen の凍結通知を `strings_profile.xml` の `profile_frozen_notice` へ移動。ViewModel / `ScheduledTime` の純粋メッセージは低優先度のため未リソース化のまま維持 | `ui/**`、`strings_notifications.xml`、`strings_profile.xml` |
| ゲームバージョン / タグ API | `PostModels.kt` に `MediaAnchor` / `MediaComment` / `MediaCommentsResponse` / `GameVersion` / `GameVersionsResponse`。`PostApi.getPostVersions(postId)`（`GET /api/posts/:id/versions`、`GamePlayerScreen` から直接呼び出し）と `SearchModels.kt` の `TrendingTag` / `SuggestedTag` / `TrendingTagsResponse` / `TagSuggestionsResponse`、`SearchApi.getTrendingTags(recent_count)` / `getTagSuggestions(q, limit)` / `SearchRepository.trendingTags` / `suggestTags`（`#` 除去、空クエリは空、`recent_count` 10..1000、`limit` 1..20）。`GamePlayerScreen` はサンドボックスで TopAppBar「バージョン」→ 履歴ダイアログ（最新 / `vN` / changelog / 相対時刻 / 使用中、選択で `?post=<id>` または `?post=<id>&v=<versionId>` にキー再作成・再読み込み、SWF 非表示、取得エラー無視）。`SearchScreen` / `SearchViewModel` の 3 タブは投稿 / ユーザー / ゲーム（タグ専用タブ撤去）、投稿タブのクエリ空でトレンドパネル、`#tag` 単一トークンのタグ投稿モード、入力中 280ms デバウンスの `@` / `#` サジェストチップ（ユーザー / タグで遷移先が異なる）、検索実行時の `@name` ユーザータブ切替、検索履歴（`RecentSearchesStore`、`flaxia_search_prefs`、最大 10 件）、結果の `PullToRefreshBox`、エラー非ブロッキング | `GET /api/posts/:id/versions`、`GET /api/tags/trending`、`GET /api/tags/suggest` |
| 動画コメント / メディアアンカー | `Post.media_anchor`（`@SerialName("media_anchor")`、`MediaAnchor(attachmentKey, timeMs, position="danmaku", color?)`）、`ReplyCommitRequest.media`（任意、null のとき JSON に含めない）、`MediaComment` / `MediaCommentsResponse`。`PostApi.getMediaComments(postId, key, after, limit)`（`GET /api/posts/:id/media-comments`、`limit` 500..1000・既定 500、公開）、`PostRepository.getMediaComments`（公開、`authedCall` を通さない）、`PostRepository.createReply(..., media)`（既存 `authedCall` 内）。`util/MediaAnchorFormat.kt`（`MAX_TIME_MS = 3 時間`、`MAX_COMMENT_LENGTH = 100`、位置 3 種 `danmaku` / `top` / `bottom`、色 9 色、`formatMediaTime` / `parseMediaTime`（`ss` / `m:ss` / `h:mm:ss`、0〜3 時間）、`isVideoAttachmentKey`）。`ThreadViewModel` はリポジトリ経由のみで `FlaxiaApi` 直接呼び出し / 手動ログアウトをしない。Thread UI は動画添付があるルートで「動画コメント」パネル（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 引っ張って更新、読み込み / エラー / 空、時間 / 位置 / 色 / ユーザー名 / 相対時刻 / 自分）とコンポーザー（本文 1–100 文字 + 再生位置 + 位置 + 色、送信でアンカー付き返信 → 返信一覧 / 動画コメント一覧を更新、ログイン / エラー処理）を表示。`PostCard` は `media_anchor` に `▶ m:ss` バッジ（位置 / 色 / contentDescription）。UI/API 刷新バッチで `PostCard` の `VideoEmbed`（プラットフォーム `VideoView`、16:9、初期再生なし、再生 / 一時停止、ライフサイクル pause / 破棄時 `stopPlayback`、`getMediaComments` をベストエフォート取得して再生位置 ±2000ms のコメントを静的積み重ね表示、再生中 250ms ポーリング、最新 500 件）と `AudioEmbed`（`MediaPlayer`、自動再生なし）を追加（ExoPlayer 不使用、先頭フレームシークなし、流れるダンマクではない）。履歴ページング UI は最新 500 件 + 更新のみ | `GET /api/posts/:id/media-comments`、`POST /api/posts/:id/replies/commit`（`media`）、`strings_thread.xml`、`strings_components.xml` |
| スコープ / 制約の明記 | **Theia は別アプリ分離予定**（Flaxia Pulse は Vault ローテーション用の Theia セッション鍵インベントリ参照のみ、チャット / プレビュー UI なし）。**FCM は未実装のまま**（WorkManager 15 分間隔ポーリングを維持、このバッチで変更なし）。**オフラインでのゲームダウンロードも未実装**。動画コメントはインライン動画 `VideoEmbed`（プラットフォーム `VideoView`、16:9、初期再生なし、ExoPlayer 不使用 / 先頭フレームシークなし、再生位置 ±2000ms の静的コメントオーバーレイ・再生中 250ms ポーリング・最新 500 件、流れるダンマクではない）と `AudioEmbed`（`MediaPlayer`、自動再生なし）、手動 timestamp コンポーザー、最新 500 件 + 引っ張って更新のみ。ログアウト時の WebView HTTP キャッシュは明示的にクリアしない | README / AGENTS / PLAN / PARALLEL |

### 2.2.5 UI/API 刷新バッチ（M8 後・未コミット）

| カテゴリ | 内容 | 主な API / 仕組み |
|---|---|---|
| 共有 / 引用投稿 | PostCard のアクション行を返信 / Fresh / Reload / Bookmark / 共有 / 引用の 6 等分に統一し、本文とアクション行の区切り線を撤去。共有は内部ダイアログ（`PostShare.postUrl(postId)` = `https://flaxia.app/thread/<postId>` の表示・コピー、`Intent.ACTION_SEND` システム共有シート、`PostShare.generateShareText(text, 280)`、引用投稿への案内）。引用は内部 `QuotePostDialog`（引用元プレビュー、本文 1–200 文字検証 + カウンター、`PostRepository.createPost(text, quotedPostId = post.id)`、成功 Toast「引用投稿しました」、ログイン / エラー処理）。`CreatePostRequest` / `CommitPostRequest` に camelCase `quotedPostId?` を追加（null は JSON に含めない）。予約投稿の作成 / commit と `rescheduleScheduledPost`（削除 + 再作成）は `quotedPostId` を引き継ぐ | `POST /api/posts {text, quotedPostId?}`、`POST /api/posts/commit {text, scheduledAt, quotedPostId?}`、`POST /api/posts/commit {postId, text, attachments, scheduledAt, quotedPostId?}`、`util/PostShare.kt` |
| メディアビューア / インライン動画・音声 / ドキュメント | 画像は 1 枚なら 16:9 全幅、複数なら横スクロール `LazyRow` カルーセル（角丸カード + `1/N` オーバーレイ）で表示し、タップで全画面 `MediaViewer`（`ui/components/MediaViewer.kt`、`HorizontalPager`、ピンチ / パン / ダブルタップズーム、閉じる / 戻る、ページ表示）。動画は `VideoEmbed`（`ui/components/VideoEmbed.kt`、`AndroidView` + プラットフォーム `VideoView`、16:9、初期再生なし、再生 / 一時停止、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI、`PostRepository.getMediaComments` をベストエフォート取得して再生位置 ±2000ms のコメントを `danmaku` / `top` / `bottom`・色付きで静的な積み重ね表示、再生中 250ms ポーリング、最新 500 件）。音声は `AudioEmbed`（`MediaPlayer`、自動再生なし、再生 / 一時停止、進捗・時間、エラー、ライフサイクル pause、破棄時 release）。ドキュメントは種類ラベル + `filenameForKey` のファイル名カード（外部ブラウザで開く）。リンクプレビューは全幅の枠付きカード（画像 84dp・最大高 168dp・2 行テキスト・サイト名）に刷新。リアクションチップはコンパクト化（最小 36dp / 絵文字 14sp / スタンプ 16dp / 件数 labelSmall、ピッカーは 48dp）。制限: ExoPlayer 不使用（自動再生 / 先頭フレームシークなし）、コメントは流れるダンマクではなく静的スタック | `ui/components/MediaViewer.kt`、`ui/components/VideoEmbed.kt`、`PostCard.kt`、`PostRepository.getMediaComments`、`drawable/ic_share.xml` / `ic_quote.xml` / `ic_play.xml` / `ic_pause.xml` / `ic_document.xml` |
| 件数表記 / 引っ張って更新統一 | `util/CountFormat.kt` の `formatCount(Long / Int)`（1000 未満は生値、`1.0k` / `1.0M` / `1.0B`、`HALF_UP`、負値は 0）を投稿アクション / リアクション / アンケート / プロフィール統計 / 通知 / アーケードに適用。トップバーの手動更新ボタン / アイコン（タイムライン、Thread 動画コメントの更新 TextButton、Saved、Scheduled、Profile、Arcade の更新アイコン + 手動 `LinearProgressIndicator`、検索）を撤去し、`PullToRefreshBox` に統一（空 / エラー状態もスクロール可能）。タイムライン全タブ + 下書きパネル、Thread フィードと動画コメントパネル（`ThreadUiState.isRefreshing` / `VideoCommentsUiState.isRefreshing`、`refresh()` / `refreshVideoComments()`）、Saved / Scheduled（読み込み済みまたは投稿あり）、Notifications（読み込み / エラー / 一覧）、Search（結果 / タグ / トレンド / 空）、Profile（`isRefreshing`）。Arcade は 1 ページ目のみの best-effort（`PullToRefreshBox` を `VerticalPager` の 1 ページ目に限定、空 / エラーはスクロール可能）。`GamePlayerScreen` の独自の再読み込み UI は不変 | `util/CountFormat.kt`、各画面の `PullToRefreshBox`、`CountFormatTest` |
| タイムライン刷新 | フィード先頭にスクロールするコンポーザー導線バー（アバター +「いまどうしてる？」ピル）、導線 / ヘッダーが隠れたときだけ表示する + FAB（未ログイン時はログイン導線、タブごとの `LazyListState`）、`TextFieldValue` によるカーソル対応コンポーザーモーダル（タイトル / 閉じる、作者アバター・表示名・@ユーザー名、文字数カウンター、`@` ユーザー / `#` タグ候補カード（250ms デバウンス、`container.userRepository.getUserSuggestions` / `container.searchRepository.suggestTags`、`util/ComposerText.kt` の `activeCompletionToken` / `applyCompletion`、上限 8）、添付 / 下書き / 予約投稿 / 保存の整理されたセクション、フッター）。全タブ + 空 / エラーで `PullToRefreshBox`（`fillParentMaxSize`）、トップバー / 下書きパネルの更新ボタン撤去。所属上限・予約投稿・Vault 下書き・drafts 同期は維持 | `GET /api/posts`（3 タブ）、`GET /api/users/suggest`、`GET /api/tags/suggest`、`ui/timeline/**`、`util/ComposerText.kt` |
| 検索 3 タブ + 候補 + 履歴 | 検索画面のタブを 投稿 / ユーザー / ゲーム の 3 つに変更（タグ専用タブと `strings_search` の `search_tab_tags` を撤去）。トレンドタグは投稿タブでクエリ空のときに表示。`#tag` の単一トークンはタグ投稿 API（`getTagPosts`、`nextCursor`、`#tag` ヘッダー）、`#` のみは入力を促し、空白を含む `#` は通常検索。入力中の `@` ユーザー / `#` タグ候補は `SearchViewModel.SUGGEST_DEBOUNCE_MS = 280` ms デバウンス（`SearchRepository.suggestUsers` / `suggestTags`、上限 10）。タップでユーザーは `@` なしユーザー名 + ユーザータブ検索、タグは `#tag` 入力 + 投稿タグ検索。検索実行時の `@name` はユーザータブへ切り替えて `@` を除去（明示的なタブ選択は尊重）。検索履歴は `RecentSearchesStore(context)`（`util/RecentSearches.kt`、専用 `SharedPreferences` `flaxia_search_prefs` / キー `recent_searches`、`MAX_ENTRIES = 10`、新しい順、完全一致重複排除）をクエリ空時に検索バー下へ表示し、個別 × 削除 / 確認付き全削除 / タップで `#` / `@` を尊重して復元。結果は `PullToRefreshBox`、エラーはパネル内で非ブロッキング | `GET /api/search/v2`、`GET /api/tags/:tag/posts`、`GET /api/tags/trending`、`GET /api/tags/suggest`、`GET /api/users/suggest`、`ui/search/**`、`util/RecentSearches.kt` |
| プロフィール / フォロー一覧シート | 176dp カバー（画像または緑グラデーション、角丸ボトム）+ 上半分に重なる 102dp リング内の 96dp アバター、表示名・バッジ・称号・表示名色、横 3 列の統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、クリック可能 + アクセシビリティ）、`PullToRefreshBox`（トップバーの更新ボタン撤去）。`ProfileFollowListSheet`（`ui/profile/FollowListSheet.kt`、`ModalBottomSheet`、フォロー中 / フォロワーのタブ、読み込み / エラー / 空、もっと見るページネーション、行にアバター・表示名・ユーザー名、行ごとのフォロー / フォロー解除ボタン + 保留スピナー + インラインエラー、自分自身はボタン非表示、未ログインはログイン案内、401 / エラーは `toUserMessage`、行 / アバタータップでシートを閉じて `onOpenProfile(username)` 遷移、再オープン時に再取得）。`ProfileViewModel` は `ProfileFollowListKind` / `isRefreshing` / `followListKind` / `followListUsers` / `followListLoading` / `followListError` / `followListLoadingMore` / `followListLoadMoreError` / `followListHasMore` / `followListCursor` / `followListPendingUsernames` / `followListActionError` と `refresh` / `openFollowList` / `refreshFollowList` / `closeFollowList` / `loadMoreFollowList` / `toggleFollowInList` を追加（コンストラクタ / factory 不変）。`ProfileScreen(onOpenProfile: (String) -> Unit = {})` を `FlaxiaNavHost.kt` が `ProfileRoutes` と `PostCard.onProfileClick` から接続 | `GET /api/users/:username/followers` / `following?limit=1..50&cursor=...`（`UserListPage(users, nextCursor, hasMore)`、ワイヤーは snake_case `next_cursor` / `has_more`、公開の任意認証で `authedCall` を通さない）、既存の follow / unfollow、`ui/profile/**` |
| 設定画面のグループ化刷新 | `ui/settings/SettingsComponents.kt` の統一カード（20dp 角丸 + 枠線）/ アクセントバー付きセクション見出し + 説明 / `SettingsRow` / `ActionRow` / `ToggleRow` / アイコンバッジ / ステータスピル / ローディング / ヒント。既存機能・ダイアログ・外部リンクを維持しつつ、順序を アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報 に統一。ログイン済みは緑グラデーションのプロフィールヘッダー、未ログインはログイン / 新規登録カード、テーマはインライン 3 択、通知は権限状態 / フロー、Vault は状態ピル（未有効 / ロック中 / 解除済み）+ ロック中ヘッダー、スタンプは件数ヘッダー + `:name:` + 区切り線付き一覧、Crowd は説明カード + トグル + 同意 / 実行状態、アプリ情報はコンパクト表示 | `ui/settings/SettingsComponents.kt`、`SettingsScreen.kt`、`VaultSettingsSection.kt`、`StampSettingsSection.kt`、`ui/crowd/CrowdSettingsSection.kt` |
| ソーシャル API / テスト | `UserListPage(users, nextCursor, hasMore)`（`next_cursor` / `has_more` snake_case）・`UserSuggestionsResponse`、`UserApi.getFollowers` / `getFollowing`（`limit` 1..50） / `getUserSuggestions`（`limit` 1..20）、`UserRepository.getFollowers` / `getFollowing` / `getUserSuggestions`、`SearchRepository.suggestUsers(query, limit)`。いずれも公開の任意認証 GET で `authedCall` を通さない（401 でセッションを破棄しない）。テスト `CountFormatTest` / `ComposerTextTest` / `RecentSearchesTest` / `UserSocialModelsTest` を追加 | `GET /api/users/:username/followers`、`GET /api/users/:username/following`、`GET /api/users/suggest`、`util/CountFormat.kt`、`util/ComposerText.kt`、`util/RecentSearches.kt`、`util/PostShare.kt` |

### 2.3 非スコープ / 制約（未実装）

- **別アプリ分離予定（スコープ外）**: Flaxia Mail は E2EE Vault の解除にパスワード由来の KEK が必要なため別アプリとして分離予定（未実装）。Theia も別アプリとして分離予定であり、Flaxia Pulse では Vault ローテーション時の Theia セッション鍵インベントリ参照のみを行い、Theia のチャット / プレビュー UI は持たない。マップ / 翻訳も別アプリとして分離予定であり、Flaxia Pulse には含めない。
- **Vault の制約**: Vault の有効化（24 語 BIP-39 リカバリーフレーズ + SRP-6a 再認証 + `POST /api/vault/keys`）とエンベロープローテーション（同じ VK を新フレーズ + 新 salt で再ラップ、Theia セッション鍵インベントリ更新、`PUT /api/vault/keys` で `vk_version` +1）は実装済み。VK 自体のローテーション（デバイス失効経由）、デバイス鍵、QR ペアリングは対象外（Flaxia Web 版の設定のみ）。アプリは既存 `/api/vault/keys` エンベロープでのロック解除、暗号化下書き（`post_draft`、保存上限 20 件・アプリからの保存は visibility `public` 固定、非 public の下書きは読み込み拒否・削除は可）、推薦プロファイル（`recommendation_profile` / `reco-profile-v1`）の読み書きも提供する。VK はメモリ内のみで永続化しない（鍵状態は鍵世代カウンタと同期し、ロック / ログアウト後の遅延解除は破棄）。公式 `/api/vault/*` は auth authority へ sessionGrant でプロキシされるが、解除にはセッション Cookie に加えてパスワード / リカバリーフレーズによるローカル KEK 導出が必要（ロック解除は SRP 不要、有効化 / ローテーションは SRP 再認証プルーフを使用）。既存リカバリーフレーズのロック解除は NFKD 正規化 + 12/15/18/21/24 語の語数チェック + AEAD 失敗判定のみで、BIP-39 ワードリスト / チェックサムは新規有効化 / ローテーションの生成時に厳格検証する。誤パスワード 401 によるセッション非破棄（`POST/PUT /api/vault/keys` は `authedCall` を通さない）と、鍵世代不一致時の再ロック（`LOCKED`）を適用する。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager の 15 分間隔ポーリングで代替（このバッチでも変更なし）。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しており、将来追加する余地はある。
- **動画コメント / インラインメディアの制約**: 動画添付がある投稿のスレッドで「動画コメント」パネルを開ける（本文 1–100 文字、位置は流れる / 上 / 下、色はデフォルト + 9 色、一覧は最新 500 件 + 引っ張って更新のみで履歴ページング UI は持たない。`GET /api/posts/:id/media-comments` は公開の任意認証、投稿はログイン必須。`Post.media_anchor` は投稿カードに `▶ m:ss` バッジを表示する）。UI/API 刷新バッチで `PostCard` に `VideoEmbed`（プラットフォーム `VideoView`、16:9、初期再生なし、再生 / 一時停止、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI）と `AudioEmbed`（`MediaPlayer`、自動再生なし）を追加し、`VideoEmbed` は `PostRepository.getMediaComments` をベストエフォートで取得して再生位置 ±2000ms のコメントを静的な積み重ね（流れるダンマクではない）でオーバーレイ表示する（再生中 250ms ポーリング、最新 500 件）。ExoPlayer は使用せず、自動再生・先頭フレームシークは行わない。動画コメントパネルのコンポーザーは手動 timestamp 入力のまま。
- **ログアウト / アカウント切替のクリーンアップ制約**: Vault ロック、Crowd 背景停止 + 設定クリア、WebView の全 Cookie / DOM ストレージ / フォームデータ削除、Coil 画像キャッシュクリアを行う。WebView の HTTP キャッシュは明示的にクリアしない（ゲームプレイヤーはセッション Cookie を同期せず、Crowd 同意シートは破棄時にセッション Cookie を失効させる）。
- **オフラインでのゲームダウンロード**: 未実装（アーケード / ゲームプレイヤーはオンライン前提）。オフラインキャッシュ / ミューテーションキューも持たない。
- **マルチプレイの制約**: ネイティブ WebSocket マルチプレイ（`/api/multiplayer/*` の rooms / join / leave / socket-ticket / scores、`wss://flaxia.app/api/ws/multiplayer`）は実装済み（リレー専用、ログイン必須、専用画面 / ルートなし、`GamePlayerScreen` のサンドボックスゲームブリッジから起動）。WebRTC P2P は使用しない（`MULTIPLAYER_P2P_STATE` は常に `disconnected`）。サンドボックスのトップレベルは公式 `https://flaxia.app/game-loader/player` で、`/game-loader/*` と `/sdk/game.js` `/sdk/multiplayer.js` は `shouldInterceptRequest`（GET のみ）が `sandbox.flaxia.app` から Cookie なしでプロキシし SDK は無改変で返す。インライン埋め込み SDK / バンドル SDK / `flaxia.app` を含む `allowedOrigins` のゲームは公式 Web 同様に動作し、`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応（公式 Web でも動作しない）。未対応エントリを含む ZIP や `<script type="module">` のゲームは WVFS フォールバック（上流の挙動）。ログイン必須。
- **おすすめ / 推薦プロファイルの制約**: プロファイル再構築は Vault ロック解除中のみ可能。再構築プロファイルは 768 次元を必須として不一致を破棄する。プロファイル欠損 / 失効時は `GET /api/recommendations/profile-sources` から再構築し、取得失敗時は保存済みプロファイルへフォールバック、保存もなければサーバー順フィード。未ログイン / Vault ロック中 / API エラー時はクライアントランキングを使用しない。プロファイルベクトルは端末外へ出さない。
- **予約投稿の制約**: サーバーに予約投稿の編集 / 再スケジュール用エンドポイントはなく `PUT` は 400。アプリの編集はクライアント側の削除 + 再作成（添付はダウンロードして再アップロード）で代替する。日時は厳格な ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先のみ（`util/ScheduledTime.kt`）。
- **ログイン済み実行フロー / UI・API 刷新バッチの未検証**: Vault 有効化 / ローテーション / 解除（パスワード / リカバリーフレーズ）と下書き、おすすめクライアントランキング、予約投稿の作成 / 公開 / 削除 / 編集、ネイティブマルチプレイ、ゲーム称号作成 / 獲得、スコア送信、動画コメントの投稿、ゲームブリッジの Fresh / コンポーズは、ログイン済み実機でのランタイム検証が未実施。UI/API 刷新バッチでは未ログインのエミュレータ AVD でタイムラインのコンポーザー導線バー + スクロール FAB、6 アクション / 区切り線なし / コンパクトなリアクション / 画像表示、共有ダイアログ、`MediaViewer` の開閉、検索の 3 タブ / トレンド / `#` 候補 / `#tag` モード / `@` 候補 / ユーザータブ切替 / 履歴、プロフィール統計カード + アクセシビリティ、フォロー一覧シートからプロフィール遷移（`1.2k` 表記）、設定のグループ化セクション表示とテーマ切替（ダーク / ライト / システム、再起動後も保持）、アーケードの `formatCount` 表示を確認済み。ログイン限定のコンポーザーモーダル候補、引用投稿の送信、フォロー一覧のフォロートグルは AVD が未ログインだったため同バッチ後の再検証は未実施（コンパイル / JVM テストは通過）。既知の未ログイン時ナビゲーション挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings に戻る）は観測されたが未修正。`docs/screenshots/` の 11 ファイルは同バッチで未更新。クラッシュログ確認（`adb logcat -d -b crash`）は同バッチの最終確認で 0 件。
- **称号の作成 / 獲得 / 解放**: ゲーム投稿の SDK / API（ゲームブリッジ）からはゲーム作者によるゲーム称号の作成（`POST /api/titles/game`）とログイン中プレイヤーによる獲得（`POST /api/titles/game/award`、冪等、ゲームスコープ）が可能。プラットフォーム既存称号はクレーム / 管理者向け API / 解放の対象外で、ProfileEdit は所有済み称号の選択・装備のみ。`language` / `ng_words` は編集しない。アプリ内課金 / プラン管理 API は対象外（設定タブの「Flaxia+ / 課金プラン」行から公式 Web `https://flaxia.app/settings?category=billing` を外部ブラウザで開く導線のみ）。管理画面は対象外。
- **Flaxia Crowd の制約**: 公式 Crowd 設定ページがログイン必須のため Flaxia ログインが必要。ログイン済み実機でのランタイム FGS / 本格的なノード実行は未検証。モデルダウンロードは数百MB〜1GB 以上になり、通信・メモリ・バッテリー・発熱を消費する。フォアグラウンドサービス `specialUse` は OS / Play ポリシーの影響を受ける場合がある。
- **レガシー SWF / ゲームプレイヤー**: SWF は `https://flaxia.app/api/ogp-player/<postId>` の Ruffle を unpkg から読み込むため外部ネットワークと上流ページ構造に依存する。CSP は main-frame のみ Cookie なしクライアントで除去する（QWOP で動作確認済み）。zip / HTML / wvfs は `https://flaxia.app/game-loader/player`（`/game-loader/*` と SDK は `sandbox.flaxia.app` から Cookie なしプロキシ、https 既定ポートのリテラル GET のみ・最大 5 回デコード検証・16MB 上限・失敗は合成 502、Service Worker は参照カウント登録 / 解除）に依存し、上流の一部レガシー HTML 投稿は 404 を返す（サンドボックスのエラーピル表示、クライアント側では修正不能）。未対応エントリ（`.md` / `.DS_Store` 等）を含む ZIP や `<script type="module">` のゲームは WVFS フォールバックになる（上流の挙動）。SWF 投稿は上流の `/api/games` に出ない。ゲームプレイヤーは公開ゲーム投稿の `postId` のみを渡し、非公開投稿を読み込まない。
- **リンクプレビュー / 通報 / バグ報告**: プレビューは認証必須（30 回/分）で投稿に保存されず、本文の最初の URL のみ・未ログイン / コンパクト / 失敗時は非表示。通報は自分の投稿不可、著作権は DMCA 必須。バグ報告は公開同意必須で公開 Issue が作成される場合があり、スクリーンショットは 5MB 以下 + 公開同意、診断情報はチェック時のみ。
- **カスタムスタンプ**: 名前は `[A-Za-z0-9_]{1,30}`、画像は 5MB 以下の JPEG / PNG / GIF / WebP。Free 5 個 / Flaxia+ 1000 個。重複は 409。
- **メディアアップロード**: 投稿上限は Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB。返信は 1 件枠でファイルサイズ上限はプランに従う。アバターは全プラン 5MB。25MB 超は 16MB パート・最大 8 のチャンク + finalize。プレサインドストレージ PUT は `authedCall` を経由しない（ストレージ 401 でセッションを破棄しない）。
- **投稿編集**: 本文のみで添付は変更不可（保持）。リアクションはプリセット 16 種 + カスタムスタンプ、アンケートは単一選択投票のみ。引用投稿の作成（`quotedPostId`）と共有ダイアログ（内部ダイアログ + システム共有シート）は UI/API 刷新バッチで実装済み（予約投稿の引用は `quotedPostId` を引き継ぐ）。
- **オフラインキャッシュ・ミューテーションキュー**: 持たない。失敗時はエラー表示とリトライで対応。
- **その他**: 複数選択アンケート、iOS / デスクトップ対応、ウィジェット、アプリ内課金 / プラン管理 API（設定の「Flaxia+ / 課金プラン」行から公式 Web `https://flaxia.app/settings?category=billing` へ外部ブラウザで開くのみ）、管理画面、Vault の VK ローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリング（公式 Web 設定のみ）、予約投稿のネイティブ編集 / 再スケジュール API（クライアント側の削除 + 再作成で代替）、インライン動画の ExoPlayer 対応 / 自動再生 / 先頭フレームシーク / 流れるダンマク。Flaxia Mail / マップ / 翻訳は別アプリとして分離予定で Flaxia Pulse のスコープ外。

## 3. 想定ユーザー体験と画面一覧

### 3.1 想定ユーザー体験

- **未ログイン時**: 起動するとタイムラインの「おすすめ」タブ（サーバー順フィード）が表示される。タイムラインは おすすめ / フォロー中 / 全体 の 3 タブと `PullToRefreshBox`、フィード先頭のコンポーザー導線バー + スクロール FAB。ボトムナビはホーム / アーケード / 通知 / 設定の 4 タブ。フォロー中タブや Fresh / Reload / Bookmark、リアクション、投票、通知、フォロー操作、編集 / 削除、下書き、予約投稿を選ぶと設定タブ（アカウントセクション）へ誘導される。閲覧・検索・アーケード（未ログインは shuffle フィード）はそのまま可能。設定タブからシステムブラウザでログイン / 新規登録できる。アーケード / ゲームプレイヤーのサンドボックスゲームのマルチプレイは、未ログイン時にゲームへ `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED", ...}` を返す（ログインは設定タブから）。
- **ログイン時**: システムブラウザで認証を済ませてアプリに戻ると、タイムラインまたは設定タブに復帰する。投稿（添付含む、Flaxia+ 上限とチャンクアップロード対応）・予約投稿（コンポーザーのチップ / 日付・時刻ピッカー）・返信（添付含む）・各トグル・絵文字 / カスタムスタンプリアクション・アンケート投票・フォロー・プロフィール編集（ヘッダー / 表示名色 / 称号 / アバター）・ブックマーク / Fresh 一覧・予約投稿一覧（今すぐ公開・削除・編集（新しい予約投稿の作成 + 元の削除））・通知確認・リンクプレビュー・通報・バグ報告・カスタムスタンプ管理・Flaxia Crowd 参加・Vault の有効化（24 語 BIP-39 フレーズ + 現在パスワード + SRP 再認証）/ エンベロープローテーション（新フレーズ生成 + Theia セッションインベントリ + `vk_version` +1）/ ロック解除（設定タブの Vault セクション、パスワード / リカバリーフレーズ）と暗号化下書き（保存上限 20 件、visibility `public` 固定保存 / 非 public は読み込み拒否）が行える。Vault をロック解除すると、おすすめタブは Vault の推薦プロファイル + 端末内ランキングを使い、下書きをコンポーザーから読み書きできる。Vault はログアウト / ユーザー名変更で自動ロックされる。
- **日常操作**: タイムライン（おすすめ / フォロー中 / 全体）から投稿をタップしてスレッドを開き、返信を読む / 書く。動画添付があるスレッドでは「動画コメント」パネルから再生位置（手動タイムスタンプ）付きコメントを閲覧・投稿できる。検索アイコンから投稿 / ユーザー / ゲームの 3 タブで検索し、投稿タブのクエリ空ではトレンドタグと検索履歴、入力中は `@` / `#` 候補チップからユーザー / タグを選べる（`#tag` 単一トークンはタグ投稿モード、`@name` はユーザータブ切替）。アーケードの全画面縦スワイプフィードからゲームを選んで WebView でプレイし（SWF は ogp-player、それ以外はサンドボックスでバージョン履歴選択可）、サンドボックスゲーム内のマルチプレイ導線（`FlaxiaAndroidGame` JS ブリッジ）からネイティブ WebSocket マルチプレイ（ルーム作成 / 参加、チャット、リレー、スコア送信、称号作成 / 獲得、フルスクリーン / Fresh / 投稿コンポーズ要求）を利用する。タイムライン TopAppBar / 設定の「予約投稿」から予約投稿一覧を開き、今すぐ公開・削除・編集（削除 + 再作成）できる。通知は画面表示中は 60 秒間隔で更新され、設定タブでバックグラウンド通知を有効にすると 15 分間隔のローカル通知で新着を知らせる。設定タブでテーマを即時に切り替え、Vault を有効化 / ローテーション / ロック解除し、Crowd をオプトインしてバックグラウンド実行できる。ログアウト / アカウント切替時はアカウントスコープの状態（Vault / Crowd / WebView データ / 画像キャッシュ）がクリーンアップされる。

### 3.2 画面一覧

| 画面 | 目的 | 主な操作 | 主な API | 想定ファイル |
|---|---|---|---|---|
| タイムライン（Timeline） | おすすめ / フォロー中 / 全体の閲覧（既定おすすめ） | 3 タブ切替、全タブ + 空 / エラーで `PullToRefreshBox`、追加読み込み、おすすめの端末内ランキング（ログイン + Vault 解除 + 推薦プロファイル）とサーバー順フォールバック、フィード先頭コンポーザー導線バー + スクロール FAB（未ログインはログイン導線）、新規投稿モーダル（`TextFieldValue`、`@` / `#` 候補 250ms デバウンス）、各トグル、リアクション、投票、編集 / 削除、通報、リンクプレビュー、投稿タップ、TopAppBar の予約投稿導線（ログイン中）、検索アイコンから検索 | `GET /api/posts/recommended`（`client_rank=1&include_vectors=1`）、`GET /api/recommendations/profile-sources`、`GET /api/posts`、`GET /api/posts?following=true`、`GET /api/users/suggest`、`GET /api/tags/suggest`、各トグル、`reactions`、`vote`、`PUT/DELETE /api/posts/:id`、`/api/link-preview`、`/api/report` | `ui/timeline/TimelineScreen.kt`、`TimelineViewModel.kt`、`TimelineRoutes.kt`、`TimelineDraftsPanel.kt` |
| スレッド（Thread） | 投稿詳細と返信一覧 + 動画コメント | 返信一覧の閲覧、テキスト + 添付 1 件の返信、各トグル、リアクション、投票、編集 / 削除、通報、リンクプレビュー、引用 / 返信先表示、フィードと動画コメントパネルを個別に `PullToRefreshBox`。動画添付があるルートでは「動画コメント」パネル（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 引っ張って更新、読み込み / エラー / 空、時間 / 位置 / 色 / ユーザー名 / 相対時刻 / 自分）とコンポーザー（本文 1–100 文字 + 再生位置 `ss` / `m:ss` / `h:mm:ss`（0〜3 時間）+ 位置（流れる / 上 / 下）+ 色（デフォルト + 9 色））でアンカー付き返信を送信し、返信一覧 / 動画コメント一覧を更新（`ThreadViewModel` はリポジトリ経由のみ、`FlaxiaApi` 直接呼び出し / 手動ログアウトなし）。`PostCard` 側の `VideoEmbed` インライン再生（プラットフォーム `VideoView`、初期再生なし、静的コメントオーバーレイ）とは自動連動せず、動画コメントパネルのコンポーザーは手動 timestamp | `GET /api/posts/:id/thread`、`GET /api/posts/:id`、`GET /api/posts/:id/media-comments?key=&after=&limit=500..1000`、返信 prepare / PUT / chunk / commit（`media` 任意）、各トグル | `ui/thread/ThreadScreen.kt`、`ThreadViewModel.kt`、`ThreadRoutes.kt` |
| 投稿作成（Composer） | 新規テキスト + 添付投稿 / 予約投稿 / Vault 下書き | モーダル（タイトル / 閉じる、作者アバター・表示名・@ユーザー名、`TextFieldValue` 入力（≤200 文字、カウンター表示）、`@` ユーザー / `#` タグ候補カード（250ms デバウンス、`container.userRepository.getUserSuggestions` / `container.searchRepository.suggestTags`、上限 8）、ファイル添付（Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB）、「予約投稿」FilterChip + 2 段階 Date/Time ピッカー、送信、結果通知、「下書きに保存」（テキストのみ / 添付は保存されない注記 / visibility `public` 固定 / 保存上限 20 件）、「下書き (N)」→ `TimelineDraftsPanel`（ロック中は設定案内、解除済みは読み込む / 削除 / すべて削除。非 public の下書きは読み込み拒否）、フッターのキャンセル / 送信。引用投稿は PostCard の `QuotePostDialog` 側で別途行う | `POST /api/posts`（`quotedPostId` 任意）、`POST /api/posts/prepare` → PUT / チャンク PUT + finalize → `POST /api/posts/commit`（`scheduledAt` / `quotedPostId` 任意）、`POST /api/posts/commit {text, scheduledAt, quotedPostId?}`（テキストのみ）、`GET /api/users/suggest`、`GET /api/tags/suggest`、Vault `POST/GET/DELETE /api/vault/items` | `ui/timeline/TimelineScreen.kt`（ComposerSheet）、`TimelineDraftsPanel.kt`、`TimelineViewModel.kt` |
| 予約投稿（Scheduled） | 予約投稿の一覧・今すぐ公開・削除・編集（削除 + 再作成） | 予約中チップ + 予約日時 + 作者 + 本文 + 添付プレビューのカード、今すぐ公開、確認付き削除、投稿ごと pending、ログイン案内、読み込み / エラー / 空表示、`PullToRefreshBox`（トップバーの更新アイコンは撤去）、「編集」→ `EditScheduledDialog`（注記、本文プリフィル + x/200 検証、現在 / 変更後の日時表示 + 2 段階 Date/Time ピッカー、インラインエラー、確認「更新」/「更新中…」spinner、キャンセル、成功時自動クローズ）。編集は開始・commit 前・旧削除前に旧投稿の予約状態を再確認し、既に公開 / 削除済みなら 409 `old_not_scheduled`（新規作成後はロールバック）、旧投稿の `quotedPostId` を引き継ぐ | `GET /api/posts/scheduled`、`POST /api/posts/:id/publish-now`、`DELETE /api/posts/:id`、`POST /api/posts/commit`、`POST /api/posts/prepare` → PUT / チャンク + finalize → `POST /api/posts/commit`、添付ダウンロード（`FlaxiaApi.downloadToFile`） | `ui/scheduled/ScheduledScreen.kt`（`EditScheduledDialog`）、`ScheduledViewModel.kt`、`ScheduledRoutes.kt` |
| 返信作成（Reply） | スレッドへのテキスト / 添付返信 + 動画コメント（アンカー付き返信） | テキスト入力（≤200 文字）、添付 1 件（`gifKey`、プランのファイル上限）、返信送信、結果通知。動画コメントは本文 1–100 文字 + 再生位置（`parseMediaTime`、0〜3 時間）+ 位置 + 色を `media` として送信（ログイン必須、未ログインはログイン案内） | `POST /api/posts/:id/replies/prepare` → PUT / chunk + finalize → `POST /api/posts/:id/replies/commit`（通常 / `media` 付き） | `ui/thread/ThreadScreen.kt`（返信入力 / `VideoCommentComposer`）、`ThreadViewModel.kt` |
| プロフィール（Profile） | ユーザー情報と投稿一覧 | 176dp カバー（画像または緑グラデーション、角丸ボトム）+ 上半分に重なる 102dp リング内の 96dp アバター、表示名・バッジ・称号・表示名色、横 3 列の統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、タップ可能 + アクセシビリティ）、`PullToRefreshBox`（トップバーの更新ボタン撤去）、フォロー / フォロー解除、投稿一覧の閲覧と追加読み込み、スレッドへ遷移、リアクション / 投票 / 編集 / 削除 / 通報 / プレビュー / ゲーム。統計から `ProfileFollowListSheet`（`ModalBottomSheet`、フォロー中 / フォロワーのタブ、読み込み / エラー / 空、もっと見るページネーション、行ごとのフォロー / フォロー解除 + 保留スピナー + インラインエラー、自分自身はボタン非表示、未ログインはログイン案内、行タップでシートを閉じて `onOpenProfile(username)` 遷移、再オープン時に再取得） | `GET /api/users/:username`、`GET /api/users/:username/followers` / `following?limit=1..50&cursor=...`（`UserListPage` snake_case `next_cursor` / `has_more`、公開の任意認証）、`GET /api/posts?username=`、follow / unfollow | `ui/profile/ProfileScreen.kt`、`ProfileViewModel.kt`、`ProfileRoutes.kt`、`FollowListSheet.kt` |
| プロフィール編集（ProfileEdit） | 自分のプロフィール編集 | ヘッダー画像の選択 / 削除（≤5MB）、アバター更新（≤5MB）、表示名（≤50）・自己紹介（≤200）、Flaxia+ 限定 12 色 + デフォルトのライブプレビュー、所有称号の radio 選択、保存 | `PATCH /api/users/me`（multipart）、`POST /api/users/me/avatar`、`GET /api/titles/me`、`PUT /api/titles/me/equipped`（単独 API も実装）、`GET /api/me` | `ui/account/ProfileEditScreen.kt`、`ProfileEditViewModel.kt` |
| 通知（Notifications） | 通知一覧と未読数 | `PullToRefreshBox`（読み込み / エラー / 一覧、エラーはスクロール可能）、通知タップで関連スレッドへ遷移、すべて既読（バックグラウンド通知トグルは設定画面へ移動）。未読タイトル / 追加アクター件数は `formatCount` 表記。手動更新ボタンは持たない | `GET /api/notifications`、`POST /api/notifications/read-all` | `ui/notifications/NotificationsScreen.kt`、`NotificationsViewModel.kt`、`NotificationsRoutes.kt` |
| 設定 / ログイン（Settings） | 認証・予約投稿導線・テーマ・通知・Vault・スタンプ・Crowd・サポート・アプリ情報 | `SettingsComponents.kt` の統一カード / アクセントバー見出し / 行コンポーネントによるグループ化刷新（順序: アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報）。未ログイン時のログイン / 新規登録カード、ログイン済みの緑グラデーションプロフィールヘッダー / プロフィールを見る / 編集 / 保存した投稿 / 予約投稿 / ログアウト（ログアウト / アカウント切替時は Vault ロック + Crowd 停止 + WebView ストレージ削除 + 画像キャッシュクリア）、インラインのテーマ 3 択、バックグラウンド通知トグル + 権限状態 / フロー、Vault セクション（状態ピル 未有効 / ロック中 / 解除済み + ロック中ヘッダー / パスワード・リカバリーフレーズ解除ダイアログ（送信直後に秘密入力をクリア）/ ロック / `Disabled` 時の「Vault を有効化」（24 語フレーズ番号付き・再生成・コピー・保存確認 + 現在パスワード、秘密入力は送信直後 / 破棄時にクリア、クリップボードは閉じる / 再生成 / 送信 / 破棄時に消去）/ `Unlocked` 時の「鍵をローテーション（リカバリーフレーズ再生成）」/ 未ログイン案内 / 日本語エラー）、カスタムスタンプ管理（件数ヘッダー / `:name:` / 区切り線付き一覧）、Crowd トグル + 同意シート（説明カード + 状態）、バグを報告、課金プラン行（常時表示・公式 Web `https://flaxia.app/settings?category=billing` を外部ブラウザで開く）、アプリ情報をコンパクト表示 | `https://auth.flaxia.app/login`、`POST /api/auth/flaxia/exchange`、`GET /api/me`、`POST /api/auth/logout`、`POST /api/auth/reauth/start`、`GET/PUT/DELETE /api/vault/*`、`POST/PUT /api/vault/keys`、`GET /api/theia/sessions?keys=1`、通知は WorkManager、Crowd は公式設定 WebView、課金は公式 Web 外部リンク | `ui/settings/SettingsScreen.kt`、`SettingsViewModel.kt`、`SettingsRoutes.kt`、`SettingsComponents.kt`、`BugReportDialog.kt`、`StampSettingsSection.kt`、`VaultSettingsSection.kt`、`ui/crowd/CrowdSettingsSection.kt` |
| アーケード（Arcade） | 本家風の全画面縦スワイプゲームフィード | `VerticalPager` で 1 ページ 1 ゲーム、全画面サムネイル + スクリム、中央プレイボタン / ページタップ → GamePlayer、右側レール Fresh / コメント（スレッド）/ Bookmark / 共有（外部ブラウザ）、左下タイトル / 作成者（プロフィールへ）/ 相対時刻 / タイプチップ、スワイプヒント、末尾手前先読み、読み込み中 / 終端、Snackbar、空 / エラー / 読み込み。トップバーの更新アイコンと手動 `LinearProgressIndicator` は撤去し、1 ページ目のみの `PullToRefreshBox`（best-effort、空 / エラーはスクロール可能）へ統一。件数 / 説明は `formatCount` | ログイン中 `GET /api/games?recommended=true&limit=20&offset=...`、未ログイン `GET /api/games?shuffle=true&limit=20&offset=...&token=...`、`POST /api/posts/:id/fresh` / `bookmark` | `ui/arcade/ArcadeScreen.kt`、`ArcadeViewModel.kt`、`ArcadeRoutes.kt` |
| ゲームプレイヤー（GamePlayer） | WebView でゲームをプレイ + バージョン選択 + ネイティブ WebSocket マルチプレイ / ゲームブリッジ | 投稿メタデータから SWF / サンドボックスを判定、読み込み / エラー / 再試行 / 外部ブラウザ、戻る / 履歴戻る、コメント（スレッド）へ遷移、フルスクリーン表示、フォーカスモード / SWF ビューポート調整、ゲームローダー / SDK プロキシ。サンドボックスでは TopAppBar「バージョン」から `GET /api/posts/:id/versions` の履歴ダイアログ（最新 / `vN` / changelog / 相対時刻 / 使用中）を開き、選択で `?post=<id>` または `?post=<id>&v=<versionId>` にキー再作成・再読み込み（SWF 非表示、取得エラー無視）。サンドボックスの `FlaxiaAndroidGame.send(token, json)`（ページごとの SecureRandom トークンを定数時間比較、256k 文字超を拒否）+ `GAME_BRIDGE_JS`（`origin === 'null'` かつ iframe source 一致の `MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` のみトークン付き転送）と `window.__flaxiaDispatchToGame` で、`MULTIPLAYER_CONNECT` → ルーム作成 / 参加 → socket-ticket → ネイティブ WebSocket（リレー専用、重複 CONNECT 無視、120 秒 `request_state`、切断 / 破棄でソケットクローズ・子ジョブキャンセル）、未ログイン / エラーは `MULTIPLAYER_ERROR`、称号作成 / 獲得は `TITLE_CREATED` / `TITLE_AWARDED` / `TITLE_ERROR`、スコアは `SCORE_SUBMITTED`、ID は `PLAYER_IDENTITY`、フルスクリーンは `FULLSCREEN_GRANTED`、Fresh は `FRESH_GRANTED` / `FRESH_DENIED`（Toast）、コンポーズはログイン確認後 200 文字切り詰めプリフィルの投稿ダイアログ（送信で `createPost`、失敗時維持、キャンセル非投稿、ゲームへ応答なし・GamePlayer 内に留まる）。ゲームローダー / SDK プロキシはトップレベル公式 `https://flaxia.app` で `https://flaxia.app` 既定ポートへのリテラル GET のみを対象に `/game-loader/*` と `/sdk/game.js` `/sdk/multiplayer.js` を `sandbox.flaxia.app` から Cookie なし取得（リダイレクト無効、16MB 上限、失敗は合成 502、ヘッダは自前生成のみ、SDK 無改変 / byte-identical、`?v=` クエリ保持）、イン・メモリキャッシュ（最大 64 件 AND 合計 64MB、HTML 5 分 / 静的・SDK 30 分 TTL、static/SDK のみ stale フォールバック）+ Service Worker の参照カウント登録 / 解除によるローカルキャッシュ再生（`game-shell.html` / `mode: cache`）/ WVFS フォールバック（`mode: wvfs`）、読み込み前 / 破棄時の全 Cookie 削除 + flush / サードパーティ Cookie 拒否 | `GET /api/posts/:id`、`GET /api/posts/:id/versions`、`https://flaxia.app/api/ogp-player/<postId>`、`https://flaxia.app/game-loader/player?post=<postId>`（`&v=<versionId>`）、`/api/multiplayer/*`、`wss://flaxia.app/api/ws/multiplayer`、`POST /api/titles/game`、`POST /api/titles/game/award`、`POST /api/posts`（コンポーズ） | `ui/arcade/GamePlayerScreen.kt`、`GamePlayerViewModel.kt` |
| 検索（Search） | 投稿 / ユーザー / ゲームの 3 タブ検索 | キーワード入力、3 タブ切替、結果からの遷移、投稿タブのクエリ空でトレンドタグパネル（投稿数 / 割合）、`#tag` 単一トークンのタグ投稿モード（`#tag` ヘッダー、`#` のみは入力促し、空白を含む `#` は通常検索）、入力中 280ms デバウンスの `@` / `#` サジェストチップ（ユーザーは `@` なしユーザー名 + ユーザータブ、タグは `#tag` + 投稿検索）、検索実行時の `@name` ユーザータブ切替、検索履歴（`RecentSearchesStore`、最大 10 件、表示 / 個別削除 / 確認付き全削除 / タップ復元）、結果の `PullToRefreshBox`、リアクション / 投票 / 編集 / 削除 / 通報 / プレビュー、エラー非ブロッキング | `GET /api/search/v2`、`GET /api/tags/:tag/posts`、`GET /api/tags/trending?recent_count=100`、`GET /api/tags/suggest?q=&limit=10`、`GET /api/users/suggest?q=&limit=10` | `ui/search/SearchScreen.kt`、`SearchViewModel.kt`、`SearchRoutes.kt` |
| 保存した投稿（Saved） | ブックマーク / Fresh の一覧 | タブ切替、`PullToRefreshBox`（トップバーの更新アイコン撤去）、追加読み込み、各投稿操作（リアクション / 投票 / 編集 / 削除 / プレイ / 通報 / プレビュー） | `GET /api/bookmarks`、`GET /api/freshs` | `ui/saved/SavedScreen.kt`、`SavedViewModel.kt`、`SavedRoutes.kt` |

## 4. システム構成

### 4.1 モジュール構成

単一モジュール `app` とし、過剰なレイヤー分割や DI フレームワークは導入しない。Application クラス（`FlaxiaPulseApp.kt`）の `AppContainer` で依存を組み立て、Activity / ViewModel から利用する。機能スライスごとにファイルを分離し、並列開発しやすい構成を維持する（[PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md)）。

```text
app/src/main/java/io/github/mikan256/flaxiapulse/
├── FlaxiaPulseApp.kt              # Application + AppContainer（統合担当。recommendationRepository / vaultRepository / multiplayerRepository / vaultManager を保持。AuthRepository(authManager, api) / VaultManager(vaultRepository, recommendationRepository, authRepository) / MultiplayerRepository(api, authManager) を組み立て、ログアウト / ユーザー名変更で clearAccountScopedState()（Vault ロック + CrowdBackgroundController.stopForAccountChange + clearWebViewStorage + Coil キャッシュクリア））
├── MainActivity.kt                # 単一 Activity。Compose ルート、テーマ購読、ディープリンク / 通知タップ / Crowd 通知タップ受信
├── crowd/
│   ├── CrowdBackgroundController.kt # 設定永続化、通知チャンネル、PendingIntent、FGS 開始 / 停止、stopForAccountChange（ログアウト / アカウント切替時に設定クリア + 停止 + 通知 2001 キャンセル）
│   ├── CrowdMinimalBootstrap.kt    # 背景 WebView 用の最小ブートストラップ HTML / ヘッダ / CSP / fail-closed 判定（isForMainFrame は Service 側）/ リテラルエスケープ / 静的 console.error / リソース遮断判定 / @flaxia/node 0.11.7 ピン留め定数
│   └── CrowdBackgroundService.kt    # specialUse FGS、常駐通知、WakeLock、オフスクリーン WebView（CROWD_MINIMAL_TARGET_URL、最小ブートストラップ応答・リソース遮断）、ライフサイクル
├── data/
│   ├── api/
│   │   ├── FlaxiaApi.kt            # OkHttp ベースの HTTP エンジン（Call.await、execute/get/post/put/patch/delete、parseApiError は code 優先、downloadToFile は Cookie 付き上限付きストリーミング + キャンセル）
│   │   ├── Json.kt                 # FlaxiaJson 設定と共有シリアライザ（HashtagsSerializer 含む）
│   │   ├── ApiException.kt         # HTTP エラー・ネットワークエラーの型付き表現、toUserMessage、errorCode（JSON code 優先）
│   │   ├── PostModels.kt           # Post（status / scheduled_at / media_anchor / quoted_post_id 含む）/ Attachment / MediaAnchor / MediaComment / MediaCommentsResponse / GameVersion / GameVersionsResponse / ReactionSummary / Poll / 作成（CreatePostRequest の quotedPostId）/ 返信・トグル・アップロード・編集・予約投稿 DTO（CommitPostRequest の quotedPostId）/ ScheduledPostsResponse
│   │   ├── UserModels.kt           # User / Title / MyTitlesResponse / EquippedTitleResponse / ProfileUpdateRequest / UploadableFile / GameTitleRequest / GameTitleCreateResponse / GameTitleAwardResponse / UserListPage(users, nextCursor, hasMore)（snake_case next_cursor / has_more）/ UserSuggestionsResponse / 更新・アバター DTO
│   │   ├── NotificationModels.kt   # Notification / NotificationActor / NotificationList
│   │   ├── AuthModels.kt           # ExchangeRequest / Response / ReauthStartResponse / SrpProof
│   │   ├── GameModels.kt           # ArcadeGame / ArcadeGamePage（camelCase）
│   │   ├── SearchModels.kt         # SearchResponse / TagPostsPage / TrendingTag / SuggestedTag / TrendingTagsResponse / TagSuggestionsResponse
│   │   ├── ExtrasModels.kt         # LinkPreview / DmcaInfo / ReportRequest / ReportResponse / ReportCategories / Stamp / StampsResponse / BugReportInput / BugReportResponse
│   │   ├── RecommendationModels.kt # EncodedVector / VectorMeta / RecommendedPostsResponse / RecommendationProfile / ProfileSource / ProfileSourcesResponse
│   │   ├── VaultModels.kt          # VaultKdfParams / VaultDevice / VaultKeysResponse / VaultItem / VaultItemsResponse / SaveVaultItemRequest / VaultItemCiphertext / VaultEnableRequest / VaultEnableResponse / TheiaSessionKey / TheiaSessionsResponse / TheiaSessionKeyInventoryEntry / VaultUpdateKeysRequest / VaultKeyUpdateResponse
│   │   ├── MultiplayerModels.kt    # CreateRoomRequest / RoomCreateResponse / RoomJoinResponse / LeaveRoomResponse / SocketTicketResponse / SubmitScoreRequest / SubmitScoreResponse / ScoreEntry / ScoresResponse
│   │   ├── AuthApi.kt              # FlaxiaApi 拡張: exchange / me / logout / startReauth
│   │   ├── PostApi.kt              # FlaxiaApi 拡張: getPosts / getPost / getThread / getPostVersions / getMediaComments / createPost(text, quotedPostId?) / createReply(..., media) / toggle* / prepare / uploadBinary / uploadPart / finalizeChunkedUpload / commit(..., quotedPostId?) / update / delete / bookmarks / freshs / reactions / vote
│   │   ├── UserApi.kt              # FlaxiaApi 拡張: getUser / getFollowers / getFollowing / getUserSuggestions / follow / unfollow / updateProfile / uploadAvatar / getMyTitles / buildEquipTitleJson / equipTitle / updateProfileMultipart / createGameTitle / awardGameTitle
│   │   ├── NotificationApi.kt      # FlaxiaApi 拡張: getNotifications / markAllNotificationsRead
│   │   ├── GameApi.kt              # FlaxiaApi 拡張: getGames
│   │   ├── SearchApi.kt            # FlaxiaApi 拡張: searchV2 / getTagPosts / getTrendingTags / getTagSuggestions
│   │   ├── ExtrasApi.kt            # FlaxiaApi 拡張: getLinkPreview / reportPost / submitBugReport / getAllStamps / getMyStamps / createStamp / deleteStamp
│   │   ├── RecommendationApi.kt    # FlaxiaApi 拡張: getRecommendedPosts（client_rank / include_vectors）/ getRecommendationProfileSources
│   │   ├── VaultApi.kt             # FlaxiaApi 拡張: getVaultKeys / getVaultItems / putVaultItem / deleteVaultItem / deleteVaultItemsByKind / getTheiaSessionKeys / enableVault / updateVaultKeys
│   │   └── MultiplayerApi.kt       # FlaxiaApi 拡張: createRoom / joinRoom / leaveRoom / createMultiplayerSocketTicket / submitMultiplayerScore / getMultiplayerScores
│   ├── auth/
│   │   ├── Pkce.kt                 # code_verifier / code_challenge (S256) / state 生成
│   │   ├── AuthState.kt            # 認証状態（Loading / LoggedOut / LoggedIn）
│   │   ├── CookieStore.kt          # OkHttp CookieJar（アプリ専用領域へ永続化、sessionCookieValue、書き込みホスト限定 flaxia.app / *.flaxia.app）
│   │   └── AuthManager.kt          # セッション管理・認証状態・401 処理・PKCE 一時値・refreshCurrentUser
│   ├── preferences/
│   │   └── AppPreferences.kt       # ThemeMode（SYSTEM / LIGHT / DARK）の StateFlow + SharedPreferences（flaxia_app_prefs）
│   ├── multiplayer/
│   │   ├── MultiplayerProtocol.kt  # ゲームブリッジ JSON パース / MULTIPLAYER_* ↔ WS フレーム変換 / peer_data エンベロープ・重複排除 / P2P_STATE relay-only / 上限制限
│   │   └── MultiplayerSession.kt   # ルーム作成・参加・退室 / socket-ticket / ネイティブ WS 接続 / 世代ガード / 120 秒 request_state / 切断・破棄
│   ├── vault/
│   │   ├── VaultCrypto.kt          # 純 JVM/JCA: PBKDF2-HMAC-SHA256 / AES-GCM / AAD コンテキスト / newItemId / リカバリーフレーズ正規化 / 語数検証
│   │   └── VaultManager.kt         # VaultState StateFlow / VK メモリ保持・fill(0) ゼロ化 / 下書き CRUD / 推薦プロファイル / enableVault / rotateVaultEnvelope
│   └── repository/
│       ├── AuthCall.kt             # authedCall(authManager)（sessionVersion / stale-401 ガード）
│       ├── AuthRepository.kt       # (authManager, api) 認証フロー、exchange、logout、me、refreshCurrentUser、createSrpProof（SRP 再認証）、状態管理
│       ├── PostRepository.kt       # タイムライン、スレッド、getMediaComments（公開・authedCall なし）、投稿（createPost(text, quotedPostId)）、返信（createReply は authedCall 内で media 任意送信）、トグル、アップロード、編集 / 削除、保存一覧、リアクション、投票、rescheduleScheduledPost（quotedPostId 引き継ぎ）/ downloadAttachment
│       ├── UserRepository.kt       # プロフィール、ユーザー投稿、フォロー、getFollowers / getFollowing / getUserSuggestions（公開・authedCall なし）、プロフィール更新（multipart）、アバター、称号、createGameTitle / awardGameTitle
│       ├── NotificationRepository.kt # 通知一覧、既読化
│       ├── GameRepository.kt       # アーケードゲーム一覧
│       ├── SearchRepository.kt     # 検索 v2、タグ投稿一覧、trendingTags / suggestTags / suggestUsers（公開、# / @ 除去、空クエリは空）
│       ├── ExtrasRepository.kt     # リンクプレビュー、通報、バグ報告、スタンプ
│       ├── RecommendationRepository.kt # おすすめ投稿（任意認証）/ プロファイルソース（authedCall）
│       ├── VaultRepository.kt      # /api/vault/*（items / keys GET / Theia は authedCall、POST/PUT /api/vault/keys は直接呼び出し、削除 404 無視）
│       ├── MultiplayerRepository.kt # rooms create/join/leave / socket-ticket / scores（authedCall）/ getScores 公開 / openMultiplayerSocket（Cookie なし OkHttp WS、ping 20 秒、read 0）
│       └── MediaUploader.kt        # 上限付き読み込み、単一 / チャンク PUT、finalize、リトライ、UploadTooLargeException / UploadReadException
├── ui/
│   ├── theme/                      # Color.kt / Theme.kt（darkTheme 引数）/ Type.kt
│   ├── navigation/FlaxiaNavHost.kt # NavHost + 4 タブボトムバー（ホーム / アーケード / 通知 / 設定）（統合担当）
│   ├── components/                 # Common.kt、PostCard.kt（編集 / 削除 / 通報メニュー、6 アクション行（返信 / Fresh / Reload / Bookmark / 共有 / 引用、区切り線なし）、共有 / 引用ダイアログ、リアクション、投票、複数画像カルーセル、ゲームサムネイル、VideoEmbed / AudioEmbed）、PostExtras.kt（リンクプレビュー、通報ダイアログ、スタンプピッカー、キャッシュ）、MediaViewer.kt（全画面 pager / ピンチ・パン・ダブルタップズーム）、VideoEmbed.kt（VideoEmbed + AudioEmbed）
│   ├── timeline/                   # TimelineScreen.kt / TimelineViewModel.kt / TimelineRoutes.kt / TimelineDraftsPanel.kt（3 タブ・引っ張って更新・フィード先頭コンポーザー導線バー + スクロール FAB・`@` / `#` 候補付きコンポーザーモーダル・下書き・予約投稿）
│   ├── scheduled/                  # ScheduledScreen.kt（EditScheduledDialog 含む）/ ScheduledViewModel.kt（postRepository, authRepository, cacheDir）/ ScheduledRoutes.kt（予約投稿一覧・今すぐ公開・削除・編集（削除 + 再作成）、PullToRefreshBox）
│   ├── thread/                     # ThreadScreen.kt / ThreadViewModel.kt / ThreadRoutes.kt（動画コメントパネル + アンカー付き返信コンポーザー、リポジトリ経由のみ、フィード / 動画コメント個別 PullToRefreshBox）
│   ├── profile/                    # ProfileScreen.kt / ProfileViewModel.kt / ProfileRoutes.kt / FollowListSheet.kt（ProfileFollowListSheet。176dp カバー + 統計カード + PullToRefreshBox + フォロー / フォロワー一覧シート、onOpenProfile 遷移）
│   ├── notifications/              # NotificationsScreen.kt / NotificationsViewModel.kt / NotificationsRoutes.kt（PullToRefreshBox、formatCount）
│   ├── account/                    # ProfileEditScreen.kt / ProfileEditViewModel.kt（ProfileEdit のみ。旧 Account 類は削除）
│   ├── settings/                   # SettingsScreen.kt / SettingsViewModel.kt / SettingsRoutes.kt / SettingsComponents.kt（グループ化刷新） / BugReportDialog.kt / StampSettingsSection.kt / VaultSettingsSection.kt
│   ├── crowd/                      # CrowdSettingsSection.kt（設定内 Crowd トグル + 同意シート）
│   ├── arcade/                     # ArcadeScreen.kt（VerticalPager 縦スワイプフィード、1 ページ目のみの PullToRefreshBox、formatCount）/ ArcadeViewModel.kt（recommended / shuffle、Fresh / Bookmark）/ ArcadeRoutes.kt / GamePlayerScreen.kt（4 引数、FlaxiaAndroidGame JS ブリッジ + GAME_BRIDGE_JS + ネイティブ WS マルチプレイ + 称号 / スコア / ID / フルスクリーン / Fresh / コンポーズ + ゲームバージョン選択（`?v=`）+ ゲームローダー・SDK プロキシ + Service Worker キャッシュ）/ GamePlayerViewModel.kt（SWF / フォーカス）
│   ├── search/                     # SearchScreen.kt / SearchViewModel.kt / SearchRoutes.kt（3 タブ、投稿タブのトレンド、280ms デバウンスの @ / # サジェスト、#tag モード、@name ユーザータブ切替、RecentSearchesStore 履歴、PullToRefreshBox）
│   └── saved/                      # SavedScreen.kt / SavedViewModel.kt / SavedRoutes.kt（PullToRefreshBox）
├── util/
│   ├── MediaUrls.kt                # 添付・アバター・ヘッダー・サムネイル・画像 URL 生成と resolveUrl
│   ├── PostText.kt                 # 投稿 / 返信テキストの検証（1–200 文字）、ハッシュタグ抽出
│   ├── BoundedRead.kt              # InputStream.readBytesBounded(maxBytes) による上限付き読み込み
│   ├── LinkText.kt                 # 本文から最初の URL 抽出、ホスト表示
│   ├── NameColors.kt               # 12 色パレット、表示名色正規化
│   ├── UploadLimits.kt             # Free / Plus 上限、チャンク定数、forUser
│   ├── RecommendationMath.kt       # 量子化ベクトルデコード / 正規化コサイン / 推薦プロファイル / ランキング
│   ├── ScheduledTime.kt            # 予約日時の検証・整形（ISO 8601 / UTC .SSSZ）
│   ├── Bip39.kt                    # 埋め込み 2048 語英語ワードリスト / 12/15/18/21/24 語生成（既定 24 語）/ NFKD 正規化 / チェックサム検証
│   ├── Srp.kt                      # 上流 compatible SRP-6a（2048-bit 群 / SHA-256 / KDF sha256-v1・pbkdf2-600k-v2 既定）/ SrpProof（標準 Base64）
│   ├── MediaTypes.kt               # 拡張子 / Content-Type 推定 / filenameForKey（URL デコード + パストラバーサルフォールバック）
│   ├── GameLoaderProxy.kt          # サンドボックスゲームローダー / SDK プロキシの純粋ヘルパー（https 既定ポートへのリテラル GET の /game-loader/* と完全一致の /sdk/game.js / /sdk/multiplayer.js を最大 5 回デコード検証で判定し sandbox.flaxia.app から Cookie なし取得。対象パス / 上流 URL（`?v=` クエリ保持）/ 自前生成ヘッダ / TTL / stale 可否 / 16MB 本文上限 / キャッシュ 64 件・64MB 定数。SDK は無改変）
│   ├── MediaAnchorFormat.kt       # 動画コメントの整形 / パース（MAX_TIME_MS = 3 時間、MAX_COMMENT_LENGTH = 100、formatMediaTime、parseMediaTime（ss / m:ss / h:mm:ss、0..3h）、isVideoAttachmentKey、位置 3 種 / 色 9 色定数）
│   ├── WebViewStorageCleanup.kt   # clearWebViewStorage(context): メインスレッドで CookieManager.removeAllCookies + flush、WebStorage.deleteAllData、WebViewDatabase.clearFormData を best-effort 実行（ログアウト / アカウント切替専用、WebView HTTP キャッシュは消さない）
│   ├── CountFormat.kt             # formatCount(Long / Int): 1000 未満は生値、1.0k / 1.0M / 1.0B、HALF_UP、負値は 0
│   ├── ComposerText.kt            # @ ユーザー / # タグの CompletionToken / CompletionEdit、activeCompletionToken / applyCompletion
│   ├── RecentSearches.kt          # RecentSearchesStore(context): 専用 SharedPreferences flaxia_search_prefs / recent_searches、MAX_ENTRIES = 10、新しい順・完全一致重複排除、encode / decode / updateHistory
│   ├── PostShare.kt               # postUrl = https://flaxia.app/thread/<id>、arcadeUrl = https://flaxia.app/arcade/<id>、generateShareText(text, maxLength = 280)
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
└── ic_*.xml（ic_arcade / ic_attach / ic_stat_notification / ic_reply / ic_bookmark / ic_bookmark_filled / ic_favorite / ic_favorite_filled / ic_repeat / ic_share / ic_quote / ic_play / ic_pause / ic_document 等）

app/src/test/java/io/github/mikan256/flaxiapulse/
├── data/api/                  # ApiModelsTest / PostExpansionModelsTest / ExtrasModelsTest / GameModelsTest / SearchModelsTest / UserProfileModelsTest / UserTitlesModelsTest / UserSocialModelsTest / RecommendationModelsTest / ScheduledPostModelsTest / ScheduledRescheduleModelsTest / VaultProvisionModelsTest / GameTitleModelsTest / MultiplayerModelsTest / UpstreamAlignmentModelsTest
├── crowd/                     # CrowdMinimalBootstrapTest
├── data/auth/                 # PkceTest / AuthCallbackTest / CookieStoreDomainTest
├── data/multiplayer/          # MultiplayerProtocolTest / MultiplayerSessionTest
├── data/vault/                # VaultCryptoTest / VaultManagerDraftTest / VaultManagerRecommendationTest / VaultManagerProvisionTest
├── data/repository/           # MediaUploaderTest
└── util/                      # MediaUrlsTest / MediaUrlsResolveTest / PostTextTest / TimeFormatTest / BoundedReadTest / LinkTextTest / NameColorsTest / UploadLimitsTest / RecommendationMathTest / ScheduledTimeTest / Bip39Test / SrpTest / MediaTypesTest / GameLoaderProxyTest / MediaAnchorFormatTest / CountFormatTest / ComposerTextTest / RecentSearchesTest
```

リポジトリ直下には CI / リリース / 依存更新設定として `.github/workflows/android.yml`（JDK 21 + Android SDK `platforms;android-37.1` / `build-tools;37.0.0`、`testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace`、テスト / Lint / APK の成果物アップロード）、`.github/workflows/release.yml`（`v*` タグ push / `workflow_dispatch` 入力 `tag` で `testDebugUnitTest lintDebug assembleRelease` をバージョン上書き付きで実行し、`FlaxiaPulse-<tag>.apk` を成果物 + GitHub Release へ公開）、`.github/dependabot.yml`（週次 gradle / github-actions、最大 5 PR、グループ化、自動マージなし）を配置する。`app/build.gradle.kts` は `RELEASE_KEYSTORE_PATH`（絶対パスまたはプロジェクトルート基準）/ `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` が環境変数または Gradle プロジェクトプロパティで揃う場合のみ `release` 署名を有効化し、未設定時は unsigned APK にフォールバックする。バージョンは `appVersionName`（既定 `0.1.0`）/ `appVersionCode`（既定 `1`）で上書きでき、リリースワークフローはタグから `v` を除いた値と `GITHUB_RUN_NUMBER` を渡す。

### 4.2 レイヤーと責務

| レイヤー | 責務 | 使用技術 |
|---|---|---|
| `data/api` | HTTP 通信、JSON シリアライズ / デシリアライズ、エラー変換、`User-Agent` 付与、Cookie 自動付与、生バイナリの PUT / POST、multipart、チャンククエリ。domain 別の DTO と `FlaxiaApi` 拡張 API を分離 | OkHttp 5.5.1、kotlinx.serialization 1.13.0 |
| `data/auth` | PKCE パラメータ生成、state 検証、Cookie の永続化、認証状態（StateFlow）、セッション管理（`AuthManager`）、WebView 用 `sessionCookieValue()` | OkHttp `CookieJar`、`SharedPreferences`（MODE_PRIVATE） |
| `data/preferences` | テーマ設定（`ThemeMode`）の永続化と StateFlow 公開 | `SharedPreferences`（`flaxia_app_prefs`） |
| `data/vault` | Vault 鍵導出・AES-GCM 暗号化（純 JVM/JCA）、Vault 状態と VK のメモリ保持 / ゼロ化、暗号化下書き、推薦プロファイルのキャッシュ / 再構築 / 暗号化保存、Vault 有効化（24 語 BIP-39 + SRP-6a 再認証）/ エンベロープローテーション（Theia セッションインベントリ + `PUT /api/vault/keys`） | JCA（PBKDF2-HMAC-SHA256、AES-GCM-128）、StateFlow |
| `data/repository` | 画面から使いやすい suspend 関数の提供、ドメインモデルへの変換、URL ヘルパーの適用。認証必須呼び出しは `AuthCall.kt` の `authedCall` に集約し、`sessionVersion` と stale 401 ガードで認証切れを扱う。ストレージ PUT と Vault の `POST/PUT /api/vault/keys` は `authedCall` を通さず（401 でセッションを破棄しない）、`MultiplayerRepository.getScores` と `PostRepository.getMediaComments` は公開。`PostRepository.createReply(..., media)` は既存 `authedCall` 内で `media` を送信する。`MediaUploader` は読み込み・チャンク・リトライ、`PostRepository.rescheduleScheduledPost` は開始・commit 前・旧削除前の再確認 + 旧競合時ロールバック + 添付の Content-Type sniff / 再アップロード、`UserRepository` はゲーム称号作成 / 獲得および公開の任意認証 `getFollowers` / `getFollowing` / `getUserSuggestions`（`authedCall` を通さない）、`MultiplayerRepository` は REST + Cookie なし standalone WebSocket、`SearchRepository` はトレンドタグ / サジェスト（`suggestUsers` 含む）を担当。`RecommendationRepository` のおすすめ投稿取得は任意認証、`VaultRepository` は削除 404 を無視し、保存 409 を Vault 側で `KEY_CHANGED` として扱う | Kotlin Coroutines |
| `ui`（ViewModel） | 画面状態（immutable な `XxxUiState`）の保持・更新、入力検証、リポジトリ呼び出し、エラーメッセージ化、`UploadLimits` に基づく添付の読み込み / 上限チェック。`ThreadViewModel` は動画コメントも `PostRepository` 経由のみで扱い `FlaxiaApi` 直接呼び出し / 手動ログアウトをしない。`SearchViewModel` は検索履歴（`RecentSearchesStore`）と 280ms デバウンスの `@` / `#` サジェスト状態（`SUGGEST_DEBOUNCE_MS = 280`）を保持。`ProfileViewModel` は `ProfileFollowListKind` / `isRefreshing` / フォロー一覧ページネーション / 行内フォロートグル状態を保持（コンストラクタ / factory 不変）。`TimelineViewModel` はコンポーザーの `@` / `#` 候補（250ms デバウンス）を保持 | ViewModel + StateFlow |
| `ui`（Compose） | 宣言的 UI、イベントの ViewModel への委譲、ナビゲーション。各 feature は `*Routes.kt` にルート定義を持つ。ゲームプレイヤー（SWF / サンドボックスローダー、バージョン選択、JS ブリッジ）・Crowd 同意シートは WebView を利用し、マルチプレイは GamePlayer 内の JS ブリッジ + ネイティブ WebSocket で処理する。動画コメントパネル / アンカー付き返信、PostCard のメディアアンカーバッジ、共有 / 引用ダイアログ、`MediaViewer`、`VideoEmbed` / `AudioEmbed`、検索 3 タブ・トレンド / `@` / `#` サジェスト / 履歴、`ProfileFollowListSheet`、`SettingsComponents` のグループ化 UI、`PullToRefreshBox` 統一、`CountFormat` 表記、ゲーム内投稿コンポーズダイアログを含む | Jetpack Compose + Material 3、Navigation Compose、Coil 3、Android WebView |
| `crowd` | Crowd オプトイン設定の永続化、フォアグラウンドサービス、常駐通知、WakeLock、オフスクリーン WebView（最小ブートストラップ応答・背景リソース遮断）、通知タップ用 PendingIntent | Android Service / NotificationCompat / WebView |
| `work` | WorkManager による 15 分間隔のバックグラウンド通知ポーリング（有効化状態 / 最終確認時刻の保存、通知チャンネル、ローカル通知の PendingIntent） | AndroidX WorkManager 2.12.0、NotificationCompat |
| `res/values` | 共通文字列は `strings.xml` / `strings_components.xml`、機能固有は `strings_<feature>.xml` に分離 | Android 文字列リソース |

- API クライアントは OkHttp の `OkHttpClient`（`AppContainer.httpClient`、`ConnectionPool(8, 5, TimeUnit.MINUTES)`、認証 API 応答用の HTTP ディスクキャッシュなし）を 1 つ共有し、`CookieJar` として `CookieStore` を設定する。Coil 3 の画像読み込みも `FlaxiaPulseApp` の `SingletonImageLoader.Factory` 経由で同じ `httpClient` を共有し、メモリキャッシュ（RAM の 20%）とディスクキャッシュ（`cacheDir/image_cache`、100MB）を設定する（`container` 未初期化時のフォールバック `OkHttpClient` には connect 15 秒 / read 30 秒 / write 30 秒のタイムアウトを設定）。`AppContainer` は `authState` 購読で `LoggedOut` / ユーザー名変更時に `clearAccountScopedState()`（Vault ロック、`CrowdBackgroundController.stopForAccountChange` による Crowd 停止 + `background_enabled=false` / `consent_confirmed=false` + 通知 2001 キャンセル、`clearWebViewStorage` による全 Cookie / DOM ストレージ / フォームデータ削除、`Dispatchers.IO` での Coil メモリ / ディスクキャッシュクリア）を実行する。WebView の HTTP キャッシュは明示的にクリアしない。`CookieStore` は `saveFromResponse` でリクエストホストが `flaxia.app` / `*.flaxia.app`（大文字小文字無視）の場合のみ Cookie を保存し（送信は Domain マッチ）、外部ホスト（Coil のリンクプレビュー画像等）から Cookie を書き込ませない。SWF プレイヤーの main-frame 取得用に Cookie を持たない専用 OkHttp クライアント（`swfPlayerClient`）を別途持つ。
- JSON は `Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true; isLenient = true; coerceInputValues = true }` を設定し、API 側のフィールド追加・欠損でクラッシュしないようにする。
- 認証が必要なリクエストも特別なヘッダー操作は不要（CookieJar が `Cookie` を自動付与する）。`Origin` ヘッダは付与しない。
- WebView でログイン済みの公式ページを開くのは Crowd 同意シートのみ。`CookieStore.sessionCookieValue()` を Crowd 同意シートの WebView の `CookieManager` に HttpOnly で同期し、画面破棄時に期限切れ削除する。値はログ・UI に出力しない。ゲームプレイヤーはセッション Cookie を同期せず、読み込み前 / 破棄時に `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否を行う（Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)`、有効時は Crowd 認証を壊さないためグローバル無効化しない）。
- Vault の鍵導出・暗号化は `data/vault/VaultCrypto.kt` に集約し、追加依存は使わない（純 JVM/JCA）。プロファイルベクトルはローカルのみでランキングに使用する。
- Crowd のバックグラウンドサービスは公式サイトの localStorage に保存された同意を共有 WebView データディレクトリ経由で利用するが、フル SPA ではなく `https://flaxia.app/?crowd_bg=minimal` の main-frame 要求（`request.isForMainFrame` かつ厳密一致）に対してのみ最小ブートストラップ（`CrowdMinimalBootstrap.kt`、`@flaxia/node` 0.11.7 のピン留めエントリ / 設定 / Theia adapter pins、エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープ、保存済み同意で自動起動、失敗時は静的 `console.error` のみで `https://flaxia.app/` へフォールバック）を返す。背景 WebView では非必須の画像 / フォント / メディアを 204 で遮断する。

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
- 最終拡張（M8）でも権限・Manifest コンポーネントの追加はない（Vault は既存の `INTERNET` とセッション Cookie のみ、ネイティブ WebSocket マルチプレイは `INTERNET` のみ、ゲームプレイヤーの WebView は既存の WebView 権限のみ）。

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
- セッション Cookie は `CookieStore`（OkHttp `CookieJar` 実装）がアプリ専用の `SharedPreferences`（`flaxia_cookies`、`MODE_PRIVATE`、`allowBackup=false`）へ永続化する。`saveFromResponse` はリクエストホストが `flaxia.app` / `*.flaxia.app`（大文字小文字無視、`isAllowedCookieHost`）の場合のみ Cookie を保存し（外部ホストは拒否）、`loadForRequest` は Domain マッチで送信する。以降の API 呼び出しでは OkHttp が自動で `Cookie` ヘッダを付与する。
- ログイン状態の確認は `GET /api/me` の成功（200）で行う。401 の場合は未ログインとして扱う。
- ログアウトは設定画面から `POST /api/auth/logout` を呼び、成功（または失敗・401）後にローカルの Cookie を削除し、`AuthState` を `LoggedOut` に戻す。
- ログイン済みの `CookieStore.sessionCookieValue()` は Crowd 同意シートの WebView にのみ HttpOnly で同期し、画面破棄時に削除する。ゲームプレイヤー（SWF / サンドボックス）はセッション Cookie を同期せず、読み込み前 / 破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` で失効させ、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する（Crowd バックグラウンド無効時のみ表示中 `setAcceptCookie(false)`、破棄時に元の値へ復元）。ゲーム内マルチプレイは短命チケット（`?ticket=...`）の Cookie なしネイティブ WebSocket で認証する。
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
3. タイムラインはおすすめタブに戻り（サーバー順フィードへフォールバック）、フォロー中タブはログイン導線を表示する。`AppContainer.clearAccountScopedState()` により Vault は自動ロックされ、鍵と下書き / 推薦プロファイルのキャッシュがメモリから破棄され、Crowd バックグラウンドは停止 + オプトイン設定クリア + 通知 2001 キャンセルされ、WebView の全 Cookie / DOM ストレージ / フォームデータが削除され、Coil の画像キャッシュがクリアされる（WebView の HTTP キャッシュは明示的に削除しない）。ゲームプレイヤーのマルチプレイは未ログイン時にゲームへ `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED", ...}` を返し、アクティブな接続は切断される。ログイン中ユーザーの変更（アカウント切替）でも同じクリーンアップを行う。

### 5.4 CSRF と `Origin` ヘッダ

サーバーの CSRF ミドルウェアは、state-changing リクエストに対してのみ、`Origin` ヘッダが存在して許可リスト（`https://flaxia.app`、`capacitor://localhost`、`https://localhost`、`tauri://localhost`）に含まれない場合、または `Sec-Fetch-Site: cross-site` の場合に拒否する。OkHttp からの素のリクエストは `Origin` ヘッダを付与しないため通過する。**明示的に `Origin` を設定しないこと。**

### 5.5 WebView へのセッション同期

- `CookieStore.sessionCookieValue()` を WebView に同期するのは Crowd 同意シート（`CrowdSettingsSection` の `CrowdConsentSheet`）のみ。ゲームプレイヤー（SWF / サンドボックス）はアプリのセッション Cookie を同期しない。
- 同期は `CookieManager.getInstance().setCookie("https://flaxia.app", "session=<value>; Path=/; Domain=flaxia.app; Secure; HttpOnly")` + `flush()`。値はログ・UI・エラーに出力しない。画面破棄時に `session=; Max-Age=0; Path=/; Domain=flaxia.app; Secure; HttpOnly` で削除 + flush し、`stopLoading` / `about:blank` / `destroy` する。
- ゲームプレイヤーは読み込み前と破棄時に、`flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` の双方で `Max-Age=0` 失効させ、`CookieManager.removeAllCookies { flush() }` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する（SWF / サンドボックス両モード）。Crowd バックグラウンド無効時はプレイヤー表示中 `setAcceptCookie(false)` にして破棄時に元の値へ復元するが、Crowd バックグラウンド有効時は共有 CookieManager の認証を壊さないためグローバルな `acceptCookie(false)` は行わない（プロキシ / SWF 取得は Cookie なし、読み込み前 / 破棄時の全 Cookie 削除 + flush、サードパーティ Cookie 拒否で緩和）。SWF の main-frame 取得も Cookie なしの専用 OkHttp クライアントを使う。
- ゲーム内マルチプレイは WebView のセッションを使わず、`MultiplayerRepository.openMultiplayerSocket` の Cookie なし standalone OkHttp WebSocket + 短命チケット（`?ticket=...`、URL / チケットは非ログ）で接続する。アプリの CookieJar は共有しない。
- WebView の許可ホストは `flaxia.app` / `*.flaxia.app`（ゲームプレイヤーは `sandbox.flaxia.app` も含む）。それ以外の http(s) は外部ブラウザへ委譲し、その他のスキームはブロックする。
- Crowd バックグラウンドサービスは `https://flaxia.app/?crowd_bg=minimal` の main-frame 要求に対してのみ最小ブートストラップ（`shouldInterceptRequest` が `request.isForMainFrame` かつ厳密一致で判定）を返し、共有 WebView データディレクトリの localStorage を利用する。フル SPA は失敗時のみ `https://flaxia.app/` へフォールバック読み込みする。
- ログアウト / アカウント切替時の WebView クリーンアップ: `util/WebViewStorageCleanup.kt` の `clearWebViewStorage(appContext)` がメインスレッドで `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`（DOM ストレージ / IndexedDB）、`WebViewDatabase.clearFormData` を best-effort で実行する。通常の画面更新では呼ばない。WebView の HTTP キャッシュは明示的にクリアしない（Crowd 同意シートは破棄時にセッション Cookie を失効、ゲームプレイヤーはセッション Cookie を同期しないことで緩和）。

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
| 7b | ゲームバージョン一覧 | GET | `/api/posts/:id/versions` | 任意 | パス `id` | `{versions: [{id, versionNumber, changelog?, thumbnailKey?, createdAt}]}` | GamePlayer（`PostApi.getPostVersions`） |
| 8 | スレッド | GET | `/api/posts/:id/thread` | 任意 | パス `id` | `{root, replies}` | Thread / PostRepository |
| 8b | 動画コメント一覧 | GET | `/api/posts/:id/media-comments?key=<attachment_key>&after=<cursor>&limit=<500..1000>` | 任意 | クエリ `key`, `after?`, `limit`（500〜1000、既定 500） | `{comments: [{id, timeMs, text, position, color?, username, displayName?, mine, createdAt}], cursor?}` | Thread（動画コメントパネル）/ PostRepository（公開、`authedCall` を通さない） |
| 9 | 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | JSON `{text, quotedPostId?}`（1–200 文字。`quotedPostId` は引用投稿時のみ camelCase、null は省略） | `201 {id}` | Timeline（ComposerSheet / QuotePostDialog、添付なし）/ PostRepository |
| 10 | 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | JSON `{files: [{filename, contentType?}]}` | `{postId, uploads: [{key, uploadUrl, kind}]}` | Timeline / PostRepository |
| 11 | 添付バイナリアップロード（単一） | PUT | `uploadUrl`（`prepare` が返す URL。`https://flaxia.app` を基準に解決） | 必須（ストレージ） | 生バイナリ + `Content-Type`（≤25MB、Free 4 件 / Flaxia+ 32 件） | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 12 | 添付チャンクアップロード | PUT | `uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>` | 必須（ストレージ） | 16MB パートの生バイナリ + 元の `Content-Type`（最大 8 パート、25MB 超のファイル） | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 13 | 添付チャンク finalize | PUT | `uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1` | 必須（ストレージ） | 空ボディ | 成功レスポンス | Timeline / PostRepository（`authedCall` を通さない） |
| 14 | 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | JSON `{postId, text, attachments: [{key, kind}], scheduledAt?, quotedPostId?}`（`scheduledAt` は予約投稿用 UTC `.SSSZ`、`quotedPostId` は任意の引用投稿） | `{post}` | Timeline / PostRepository |
| 15 | 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | JSON `{replyId (UUID), text, hashtags: [], gifKey?, media?}`（`media` は `{attachmentKey, timeMs, position, color?}`、null のとき省略） | `{reply}` | Thread（返信入力 / 動画コメント）/ PostRepository |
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
| 34 | 検索 v2 | GET | `/api/search/v2?q=<query>&tab=posts&limit=20` | 任意 | クエリ `q`, `tab`（`posts` / `users` / `games`）, `limit` | `{query, tab, posts, users, games, took_ms}` | Search（3 タブ: 投稿 / ユーザー / ゲーム）/ SearchRepository |
| 35 | タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | パス `tag`（`#` 除去）、クエリ `limit`, `cursor` | `{tag, posts, nextCursor}`（camelCase） | Search（投稿タブの `#tag` 単一トークンモード）/ SearchRepository |
| 35b | トレンドタグ | GET | `/api/tags/trending?recent_count=<10..1000>` | 任意 | クエリ `recent_count`（既定 100） | `{tags: [{tag, count, percentage}]}` | Search（投稿タブでクエリ空）/ SearchRepository |
| 35c | タグサジェスト | GET | `/api/tags/suggest?q=<prefix>&limit=<1..20>` | 任意 | クエリ `q`（`#` 除去・トリム、空は送らない）, `limit`（既定 10） | `{tags: [{tag, count}]}` | Search（280ms デバウンス）/ Composer（250ms デバウンス）/ SearchRepository |
| 35d | ユーザーサジェスト | GET | `/api/users/suggest?q=<prefix>&limit=<1..20>` | 任意（公開、`authedCall` を通さない） | クエリ `q`（`@` 除去・トリム、空は送らない）, `limit`（既定 10、1..20） | `{users: [User]}`（`UserSuggestionsResponse`） | Search（280ms デバウンス）/ Composer（250ms デバウンス）/ SearchRepository / UserRepository |
| 36 | アーケードゲーム一覧 | GET | `/api/games?recommended=true&limit=20&offset=...`（ログイン中） / `/api/games?shuffle=true&limit=20&offset=<offset>&token=<token>`（未ログイン） | 任意 | クエリ `recommended` または `shuffle`, `limit`, `offset`, `token`（任意で `cursor`） | `{games, hasMore, token, offset}`（camelCase。`postId.ifBlank{id}` で重複排除） | Arcade / GameRepository |
| 37 | ユーザープロフィール | GET | `/api/users/:username` | 任意 | パス `username` | `{user: {id, username, display_name, bio, avatar_key, header_key, badge_type, name_color, title_*, followers_count, following_count, posts_count, is_following, is_blocked, ...}}` | Profile / UserRepository |
| 38 | フォロー | POST | `/api/users/:username/follow` | 必須 | なし | `{following: true, followers_count, following_count}` | Profile / UserRepository |
| 39 | フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | なし | `{following: false, followers_count, following_count}` | Profile / UserRepository |
| 39b | フォロワー一覧 | GET | `/api/users/:username/followers?limit=<1..50>&cursor=...` | 任意（公開、`authedCall` を通さない） | パス `username`、クエリ `limit`（1..50）、`cursor` | `{users: [User], next_cursor, has_more}`（`UserListPage`、snake_case。401 でセッション破棄しない） | ProfileFollowListSheet / UserRepository |
| 39c | フォロー中一覧 | GET | `/api/users/:username/following?limit=<1..50>&cursor=...` | 任意（公開、`authedCall` を通さない） | 同上 | 同上 | ProfileFollowListSheet / UserRepository |
| 40 | プロフィール編集 | PATCH | `/api/users/me` | 必須 | multipart: `display_name`(≤50), `bio`(≤200), `name_color`(空で解除、Flaxia+ / admin 限定、非 Plus 403 `plus_required`), `equipped_title_id`(空で解除、所有称号のみ), `header`(≤5MB JPEG / PNG / GIF / WebP), `remove_header=true` | `{user}` | ProfileEdit / UserRepository |
| 41 | アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ + `Content-Type`（≤5MB、JPEG / PNG / GIF / WebP） | `{success, avatar_key?}` | ProfileEdit / UserRepository |
| 42 | 称号一覧（自分） | GET | `/api/titles/me` | 必須 | なし | `{titles: [{id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped}], equipped_title_id}` | ProfileEdit / UserRepository |
| 43 | 称号装備（単独） | PUT | `/api/titles/me/equipped` | 必須 | JSON `{titleId: string\|null}`（`buildEquipTitleJson` が明示 `null`） | `{equipped_title_id}` | UserRepository（画面保存は #40 に統合） |
| 44 | 通知一覧 | GET | `/api/notifications` | 必須 | なし | `{notifications: [...], unread_count}` | Notifications / NotificationRepository / NotificationPollWorker |
| 45 | 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | なし | 成功レスポンス | Notifications / NotificationRepository |
| 46 | 旧プロフィール編集（互換） | PATCH | `/api/users/me` | 必須 | JSON `{display_name (≤50), bio (≤200)}` | `{user}` | UserRepository（画面は multipart #40 を使用） |
| 47 | 予約投稿作成（テキストのみ） | POST | `/api/posts/commit` | 必須 | JSON `{text, scheduledAt, quotedPostId?}`（`postId` なし、`scheduledAt` は UTC `.SSSZ`、`quotedPostId` 任意） | `{post}`（`status=scheduled`） | Timeline / PostRepository（`createScheduledPost`） |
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

URL の組み立ては `util/MediaUrls.kt` に集約し、画面・ViewModel で文字列連結をしない。画像は 1 枚なら 16:9 全幅、複数なら横スクロールの `LazyRow` カルーセル（`1/N` オーバーレイ）で表示し、タップで全画面 `MediaViewer`（`HorizontalPager`、ピンチ / パン / ダブルタップズーム）を開く。動画は `VideoEmbed`（プラットフォーム `VideoView`、16:9、初期再生なし、再生 / 一時停止、`getMediaComments` の再生位置 ±2000ms コメントを静的積み重ね表示・250ms ポーリング・最新 500 件）、音声は `AudioEmbed`（`MediaPlayer`、自動再生なし）、ドキュメントは種類ラベル + `filenameForKey` のファイル名カードとして表示し、それぞれ外部アプリ（`ACTION_VIEW`）で開く導線も提供する（ExoPlayer 不使用、先頭フレームシークなし、流れるダンマクではない）。リンクプレビューは全幅の枠付きカード（画像 84dp・最大高 168dp・2 行テキスト・サイト名）。アップロード系 API の `attachments` 入力は `{key, kind}` であり、投稿 DTO の `attachments[].r2_key` とは異なることに注意する。

### 6.2 外部 WebView URL

| 用途 | URL | 備考 |
|---|---|---|
| レガシー SWF プレイヤー | `https://flaxia.app/api/ogp-player/<postId>` | `Post.swfKey` が `swf/` で始まる場合。`https://flaxia.app` 既定ポート GET の main-frame のみ Cookie なしクライアントで取得し CSP 除去、取得失敗時は合成 502 |
| サンドボックスゲームプレイヤー | `https://flaxia.app/game-loader/player?post=<postId>`（バージョン選択時は `&v=<versionId>`） | zip / HTML / wvfs。フォーカスモード JS・`FlaxiaAndroidGame` / `GAME_BRIDGE_JS` を注入。トップレベルは公式 `flaxia.app`。`shouldInterceptRequest` / `ServiceWorkerClient`（`https://flaxia.app` 既定ポートへのリテラル GET のみ、`uri.encodedPath` + `encodedQuery` の最大 5 回デコード検証で `..` / `%2e%2e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 残存 `%XX` 拒否）が `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を `https://sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒、User-Agent、リダイレクト無効で 3xx は失敗）で取得して無改変で返す（SDK は byte-identical、生成ヘッダのみで上流 CSP 等はコピーしない、本文 16MB 上限、失敗は合成 502 でキャッシュしない）。`/api/*` は `flaxia.app` へそのまま。イン・メモリキャッシュ（最大 64 件 AND 合計 64MB、HTML 5 分 / 静的・SDK 30 分 TTL、static/SDK のみ stale フォールバック）、`ServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付き登録 / 最後の破棄で `setServiceWorkerClient(null)` 解除（`/game-loader/sw.js`、スコープ `https://flaxia.app/game-loader/`）、ローカルキャッシュ再生（`game-shell.html`、`mode: cache`）と WVFS フォールバック（`mode: wvfs`）。トップレベル HTML は厳格 CSP、`game-shell.html` のみ緩和 CSP。プレイヤー WebView は読み込み前 / 破棄時に `session` 失効（host-only + Domain）+ 全 Cookie 削除 + flush、サードパーティ Cookie 拒否、Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)` |
| アーケード共有 | `https://flaxia.app/arcade/<postId>` | 共有アクションから外部ブラウザで開く（WebView では読み込まない）。`util/PostShare.kt` の `arcadeUrl` と同じ形式 |
| 投稿共有リンク | `https://flaxia.app/thread/<postId>` | 投稿カードの共有ダイアログで表示・コピー・共有シートへ渡す（`PostShare.postUrl`） |
| 課金 / プラン管理 | `https://flaxia.app/settings?category=billing` | 設定タブの「Flaxia+ / 課金プラン」行からシステムブラウザ（`Intent.ACTION_VIEW`）で開く。アプリ内 WebView / 課金 API は使わない |
| Crowd 同意設定 | `https://flaxia.app/settings?category=crowd` | 同意シート。セッション Cookie を HttpOnly 同期 |
| Crowd バックグラウンドノード | `https://flaxia.app/?crowd_bg=minimal`（失敗時フォールバック `https://flaxia.app/`） | オフスクリーン WebView の `shouldInterceptRequest` が `request.isForMainFrame` かつ厳密一致時のみ最小ブートストラップ HTML を返し（エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープ、`console.error` は静的安全メッセージのみ）、ピン留めした `/crowd/v0.11.7-0/index.js` で `@flaxia/node` を初期化。背景の画像 / フォント / メディアは 204 で遮断 |

ゲーム内マルチプレイは WebView の外部ページではなく、GamePlayer 内の JS ブリッジからネイティブ WebSocket（`wss://flaxia.app/api/ws/multiplayer`、相対 / `wss://flaxia.app` / `*.flaxia.app` のみ許可、`?ticket=...`）へ接続する。専用のマルチプレイ画面 / ルート / WebView ページは持たない。Theia のセッション鍵インベントリ API（`/api/theia/sessions?keys=1`）は Vault ローテーション専用で、Theia 自体は別アプリ分離予定（チャット / プレビュー UI なし）。

### 6.3 エラーレスポンス

エラー時は `{"error":"message"}`（任意で `"code"`）形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返る。`data/api/ApiException.kt` で以下に変換する。

| 種類 | 例 | アプリでの扱い |
|---|---|---|
| `ApiException.Http(status, errorCode, message)` | 400, 403, 404, 409, 429, 503 | `errorCode` は JSON の `code` を優先（なければ `error`）、`message` は `error`（なければ HTTP ステータス）。メッセージ表示。400 は入力検証、403 `plus_required` / `title_not_owned`、409 スタンプ重複 / Vault 鍵バージョン不一致（`KEY_CHANGED` → 再ロック）/ 予約投稿の公開済み / 編集時の `old_not_scheduled`、429 は待機を促す。バグ報告・称号・スタンプ・プロフィールはエラーコードごとに日本語メッセージへ変換 |
| `ApiException.Unauthorized`（status 401） | 401 | 認証切れ。`authedCall` 経由の呼び出しのみ未ログイン扱いにしてログイン導線を表示。プレサインドストレージ PUT・Vault の `POST/PUT /api/vault/keys`（`WRONG_PASSWORD`）・公開のマルチプレイスコア取得の 401 はセッションを破棄しない |
| `ApiException.AuthMoved`（410 / `authentication_moved`） | 410 | PKCE フローへ誘導するエラー表示（通常は発生しない） |
| ネットワーク / `IOException` | 接続不可、タイムアウト | 「ネットワークに接続できません」＋リトライ。アップロードは最大 3 回リトライ |
| WebView エラー / HTTP≥400 | ゲームプレイヤー（SWF / サンドボックス）・Crowd 同意シート | 画面内オーバーレイで表示し、再試行 / 外部ブラウザで開く。サンドボックスの 404 はエラーピル |
| `VaultException(kind, message)` | `WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `NOT_FOUND` / `VAULT_DISABLED` / `NETWORK` / `GENERIC` | `VaultSettingsSection` / `TimelineViewModel` が日本語メッセージへ変換。409 保存は再ロック（`KEY_CHANGED`）、削除 404 は無視、誤パスワード / 誤フレーズは AES-GCM 失敗で判定。有効化 / ローテーション後の鍵世代不一致は `LOCKED`「サーバー側で Vault が更新されました。もう一度ロック解除してください」 |
| 予約投稿 | 400 編集不可 / 409 公開済み / `old_not_scheduled` / 404 削除済み / 日時検証エラー | 日本語メッセージを表示し、一覧を再取得 / 画面へ反映する。編集時の `old_not_scheduled` は「予約投稿は既に公開または削除されています」 |

`FlaxiaApi.parseApiError` は `errorCode` に JSON の `code` を優先採用し（なければ `error`）、`message` に `error`（なければ `HTTP <status>`）を設定する。既存のメッセージ文字列判定を壊さず、称号・バグ報告・スタンプ・プロフィール等のエラーコード判定を正確にする。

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
| `media_anchor` | `MediaAnchor?` | アンカー付き返信（動画コメント）の再生位置情報。`@SerialName("media_anchor")`。`MediaAnchor(attachmentKey="", timeMs=0, position="danmaku", color=null)` |

レスポンスラッパー・補助 DTO:

- `PostPage(posts, nextCursor)`（`@SerialName("next_cursor")`、任意で `count`）
- `ThreadResponse(root, replies)`
- `SavedPostsPage(posts, nextCursor)`（**camelCase** `nextCursor`。`GET /api/bookmarks` / `GET /api/freshs`）
- `ReactionSummary(emoji, count, reacted, stamp_url)`、`ReactionToggleResponse(emoji, reacted, reactions)`
- `Poll(id, question, multipleChoice, endsAt, imageKey, options: List<PollOption>, userVote, expired)`。`PollOption(id, poll_id, label, votes_count)` は **snake_case** の `poll_id` / `votes_count` を `@SerialName` で対応付け
- `PollVoteResponse(options, userVote)`
- `PostResponse(post)`、`CreatePostResponse(id)`、`ReplyCommitResponse(reply)`、`FreshResponse` / `ReloadResponse` / `BookmarkResponse`、`ScheduledPostsResponse(posts)`（`GET /api/posts/scheduled`）
- 動画コメント / メディアアンカー / ゲームバージョン:
  - `MediaAnchor(attachmentKey, timeMs, position = "danmaku", color?)`（camelCase、`attachmentKey` / `timeMs` / `position` / `color`。`ReplyCommitRequest.media` は null のとき JSON に含めない）
  - `MediaComment(id, timeMs, text, position, color?, username, displayName?, mine, createdAt)`、`MediaCommentsResponse(comments, cursor?)`（`GET /api/posts/:id/media-comments`）
  - `GameVersion(id, versionNumber, changelog?, thumbnailKey?, createdAt)`、`GameVersionsResponse(versions)`（`GET /api/posts/:id/versions`）
  - `util/MediaAnchorFormat.kt`: `MAX_TIME_MS = 10_800_000L`（3 時間）、`MAX_COMMENT_LENGTH = 100`、`POSITIONS = [danmaku, top, bottom]`、`COLORS = [white, red, orange, yellow, green, blue, purple, pink, gray]`、`formatMediaTime(timeMs)`（`m:ss` / `h:mm:ss`、負値は `0:00`）、`parseMediaTime(input)`（`ss` / `m:ss` / `h:mm:ss`、0〜3 時間、不正・負値・範囲外は null）、`isVideoAttachmentKey(key)`（`video/` または `.mp4` / `.webm` / `.mov` / `.m4v`）
- アップロード / 編集 DTO:
  - `UploadFileSpec(filename, contentType?)`、`PreparePostRequest(files)`、`PreparedUpload(key, uploadUrl, kind)`、`PreparePostResponse(postId, uploads)`
  - `AttachmentInput(key, kind?)`、`CommitPostRequest(postId?, text, attachments?, scheduledAt?, quotedPostId?)`（**添付入力は `key` であり `r2_key` ではない**。テキストのみの予約投稿は `postId` / `attachments` なしで `{text, scheduledAt, quotedPostId?}`、添付付き予約投稿は `{postId, text, attachments, scheduledAt, quotedPostId?}`。`quotedPostId` は camelCase、null は JSON に含めない）
  - `PrepareReplyRequest(filename, contentType?)`、`PrepareReplyResponse(replyId, gifUploadUrl, gifKey)`、`ReplyCommitRequest(replyId, text, hashtags, gifKey?)`
- `CreatePostRequest(text, quotedPostId?)`（`quotedPostId` は camelCase、引用投稿時のみ設定し null は JSON に含めない）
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
- `UserListPage(users, nextCursor, hasMore)`（`@SerialName("next_cursor")` / `@SerialName("has_more")` の snake_case、`users` 空デフォルト、`hasMore` 既定 false。`GET /api/users/:username/followers` / `following` のレスポンス）、`UserSuggestionsResponse(users)`（`GET /api/users/suggest`）
- `UpdateProfileRequest(display_name, bio)`（互換 JSON 用）、`ProfileUpdateRequest(displayName, bio, nameColor?, equippedTitleId?, removeHeader)`（multipart 用）
- `UploadableFile(bytes, filename, contentType)`
- `AvatarUploadResponse(success, avatar_key)`
- `Title(id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped)`
- `MyTitlesResponse(titles, equipped_title_id)`、`EquippedTitleResponse(equipped_title_id)`
- `GameTitleRequest(postId, titleId, name, nameJa?, description?, descriptionJa?, icon?)`（`POST /api/titles/game` / `/award`。`titleId` は `^[A-Za-z0-9._:-]+$`・≤128、`name` ≤64、`nameJa?` ≤64、`description?` / `descriptionJa?` ≤200、`icon?` ≤512 をクライアント検証）、`GameTitleCreateResponse(title, created)`、`GameTitleAwardResponse(title_id, awarded)`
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
- ログアウト / ユーザー名変更時に `AppContainer.clearAccountScopedState()` が VaultManager をロックし、VK とキャッシュを破棄する。併せて Crowd バックグラウンドを停止 + オプトイン設定クリア（`background_enabled=false` / `consent_confirmed=false` / 通知 2001 キャンセル）、`clearWebViewStorage` で WebView の全 Cookie / DOM ストレージ / フォームデータを削除、Coil のメモリ / ディスク画像キャッシュをクリアする（WebView の HTTP キャッシュは明示的に消さない）。
- `Loading` の間は起動時に保存済み Cookie で `GET /api/me` を試し、成功なら `LoggedIn`、401 なら Cookie を消して `LoggedOut` へ遷移する。ネットワークエラー時は Cookie を保持し `LoggedOut` 表示。
- 認証が必要な操作を未ログインで行おうとした場合は設定タブ（ログイン導線）へ誘導する。

### 7.5 アーケード / ゲームプレイヤー（`data/api/GameModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `ArcadeGame` | `id`, `postId`, `title`, `username`, `displayName?`, `avatarKey?`, `badgeType?`, `type?`, `payloadKey?`, `thumbnailKey?`, `freshCount`, `replyCount`, `bookmarkCount`, `impressions`, `isFreshed`, `isBookmarked`, `createdAt` | `GET /api/games` の要素。レスポンスは **camelCase** |
| `ArcadeGamePage` | `games: List<ArcadeGame>`, `hasMore: Boolean`, `token: String?`, `offset: Int` | ページネーションは `offset` と `token` を次回リクエストへ渡す。一覧の重複排除キーは `postId`（空の場合は `id`） |

- アーケード一覧は本家風の全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。ログイン中は `GET /api/games?recommended=true&limit=20&offset=...`、未ログインは `shuffle=true&limit=20&offset=...&token=...` を呼び、実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。全画面サムネイル + グラデーションスクリム、中央プレイボタン / ページタップ → GamePlayer、右側レール Fresh（rose アクティブ / 件数）/ コメント（スレッド）/ Bookmark（アクティブ / 件数）/ 共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザ）、左下タイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前先読み、読み込み中 / 終端、更新、Snackbar、空 / エラー / 読み込み。`ArcadeViewModel(gameRepository, postRepository, authRepository)` が Fresh / Bookmark をトグル（ログイン案内、pending / 世代ガード、認証遷移時の世代更新）。
- `GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` は `postId` から `GamePlayerViewModel` で `GET /api/posts/:id` を取得し、`Post.swfKey` が `swf/` で始まれば SWF モード（`https://flaxia.app/api/ogp-player/<postId>`）、それ以外はサンドボックスモード（`https://flaxia.app/game-loader/player?post=<postId>`）を選択する。
- ゲームバージョン: サンドボックスモードでは `container.api.getPostVersions(postId)`（`GET /api/posts/:id/versions`、任意認証、失敗は無視）で取得した履歴を TopAppBar「バージョン」ボタンからダイアログ表示する（最新 + 各バージョンの `vN` / changelog / 相対時刻 / 使用中、読み込み / エラー / 空）。選択すると最新は `?post=<postId>`、特定版は `?post=<postId>&v=<versionId>` として WebView をキー再作成・再読み込みする。SWF モードではボタン / ダイアログを出さない。プロキシは `v` クエリを保持する（`GameLoaderProxyTest` の `?v=` ケース）。
- SWF モードでは `shouldInterceptRequest` が main-frame の SWF プレイヤー URL のみを専用の Cookie なし OkHttp クライアントで取得し、`CSP` 系・エンコーディング系ヘッダを除いて返す。HTML に `preferredRenderer: 'webgl'` の Ruffle 設定スクリプトを注入する。
- サンドボックスモードでは `SANDBOX_FOCUS_JS` をページ読み込み後に注入し、ローダーのヘッダ / metrics / output を非表示、`#game` と iframe を全画面化、`#status` を loading / error 時のみ下部ピルとして表示する。あわせて `onPageFinished` でページごとに `SecureRandom` で生成したトークン付き `GAME_BRIDGE_JS` を注入し、`@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（`WebView.post` でメインスレッド、トークンを定数時間比較、256k 文字超の payload を拒否）を提供する。`GAME_BRIDGE_JS` は `window.addEventListener('message')` で `event.origin === 'null'` かつ `event.source` がゲーム iframe（`#game iframe, main iframe`、なければ全 iframe）の `contentWindow` に一致し、`type` が `MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` のものだけをトークン付きでネイティブへ転送する（複数回注入防止フラグ付き）。ネイティブからの応答は `window.__flaxiaDispatchToGame(msg)` が各ゲーム iframe の `contentWindow.postMessage(obj, '*')` へ送る。
- ゲームブリッジのフルスクリーン / Fresh / コンポーズ: `REQUEST_FULLSCREEN` は常に `FULLSCREEN_GRANTED`（プレイヤーは既に全画面、`FULLSCREEN_DENIED` ヘルパーも存在）。`REQUEST_FRESH` はログイン中のみ `PostRepository.toggleFresh(postId)`（`authedCall`）で成功時に `FRESH_GRANTED`、未ログイン / 401 はログイン案内 Toast + `FRESH_DENIED`、失敗はエラー Toast + `FRESH_DENIED`。`REQUEST_COMPOSE {text?}` は未ログインならログイン案内 Toast を出して何もしない。ログイン中は `text` を 200 文字（`PostText.MAX_LENGTH`）へ切り詰めてプリフィルした `ComposePostDialog` を開き、1–200 文字検証 + カウンター、送信で `PostRepository.createPost`（成功で閉じて Toast「投稿しました」、失敗時はダイアログを維持してエラー表示）、キャンセルは投稿しない。上流 `openComposer` は応答を返さないためゲームへ応答せず、GamePlayer 内に留まりスレッドへ遷移しない。文字列は `arcade_compose_*` / `arcade_fresh_*`。
- ゲーム内マルチプレイ（リレー専用）: `MULTIPLAYER_CONNECT {gameId, roomId?}` は `MultiplayerSession` がルーム作成（`roomId` なし）/ 参加（`roomId` あり）→ socket-ticket → ネイティブ WebSocket（`wss://flaxia.app` + `wsUrl` + `?ticket=...`、Cookie なし、ping 20 秒 / read タイムアウトなし）へ接続する。同一 `gameId` + `roomId` の重複 CONNECT は保留 / 接続中は無視、世代ガード + `synchronized` 状態、120 秒ごとに `{"type":"request_state"}` を送信、`dispose()` でセッション子ジョブをキャンセルしソケットを閉じて best-effort で退室する。`MultiplayerProtocol` が `MULTIPLAYER_*` ↔ サーバーフレームを変換し、`MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回送信、サーバーの `signal` は無視、`peer_data` は `{v:1,id,data}` 重複排除エンベロープで処理する。未ログイン / エラーは `MULTIPLAYER_ERROR`（`UNAUTHENTICATED` / `FORBIDDEN` / `RATE_LIMITED` / `NETWORK` / `ROOM_JOIN_FAILED` / `CONNECTION_ERROR` / `DISCONNECTED` 等 + 日本語メッセージ）。
- ゲームブリッジの称号 / スコア / ID: `CREATE_TITLE` / `AWARD_TITLE` はフィールドをクライアント検証して `UserRepository.createGameTitle` / `awardGameTitle`（`authedCall`、`POST /api/titles/game` / `/award`）を呼び、成功で `TITLE_CREATED` / `TITLE_AWARDED {titleId}` + Toast、失敗で `TITLE_ERROR {code, message≤500, titleId?}`（サーバーの `code` が `^[A-Za-z][A-Za-z0-9_]{0,63}$` に一致すれば優先、なければ HTTP ステータス 400→`INVALID_TITLE` / 401→`UNAUTHENTICATED` / 403→`FORBIDDEN` / 404→`POST_NOT_FOUND` / 409→`TITLE_CONFLICT` / 429→`RATE_LIMITED` / その他→`INTERNAL`、`IOException`→`NETWORK`）。`POST_SCORE {score, label}` は有限数値 0..1e9・label ≤64 を検証して `MultiplayerRepository.submitScore(SubmitScoreRequest(gameId=postId, score, label))` → 成功で `SCORE_SUBMITTED {score, label}`、失敗で Toast「スコアを送信できませんでした」。`REQUEST_IDENTITY` → `PLAYER_IDENTITY {identity:{userId, username, displayName, avatarKey, equippedTitle:{...}|null}}`（未ログイン / Loading は null）。`REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED`（`FULLSCREEN_DENIED` ヘルパーも存在）、`REQUEST_FRESH` → ログイン中のみ `PostRepository.toggleFresh(postId)` で `FRESH_GRANTED` / 未ログイン・失敗は `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` → 未ログイン時ログイン案内 Toast（ゲームへ応答しない）/ ログイン中 200 文字切り詰めプリフィルの投稿ダイアログ（1–200 検証 + カウンター、`PostRepository.createPost`、失敗時維持、キャンセル非投稿、上流 `openComposer` は void のためゲームへ応答せず GamePlayer 内に留まる）。上流整合バッチで `REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED`、`REQUEST_FRESH` → `PostRepository.toggleFresh` で `FRESH_GRANTED` / `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` → 未ログイン時ログイン案内 / ログイン中 200 文字切り詰めプリフィルの投稿ダイアログ（`createPost`、失敗時維持 / キャンセル非投稿 / ゲームへ応答なし）を追加。
- ゲームローダー / SDK プロキシ（`util/GameLoaderProxy.kt`）: サンドボックスモードの `shouldInterceptRequest` / `ServiceWorkerClient` は `isGameLoaderProxyRequest` で `https://flaxia.app` 既定ポート（-1 / 443）へのリテラル `GET` のみ（null / 空 / 小文字 `get` / HTTP / 非既定ポートは拒否）を受け付け、`uri.encodedPath` + `encodedQuery` の最大 5 回パーセントデコード検証（`..` / `%2e%2e` / `%252e%252e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 残存 `%XX` 拒否）で `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` を対象とし、`https://sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒タイムアウト、User-Agent、`followRedirects(false)` / `followSslRedirects(false)` で 3xx は失敗）で取得し、本文を改変せず返す。`/api/*` は `flaxia.app` へそのまま通信する（`/api/wvfs-zip/*` の 302 は CSP で許可）。レスポンスヘッダは自前生成のみ（`Content-Type` / `Cache-Control: no-cache` / `X-Content-Type-Options: nosniff` / `Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin` + HTML 用 CSP）で、上流の CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie 等は一切コピーしない。トップレベル HTML（`/game-loader/player`）には厳格 CSP、`/game-loader/game-shell.html` のみ上流同等の緩和 CSP を付与する。本文は Content-Length 事前確認 + `readBytesBounded` で 16MB 上限、超過は失敗（合成 502、キャッシュしない）。イン・メモリキャッシュはパス + クエリキーの `ConcurrentHashMap`（最大 64 件 AND 合計 64MB、古い順に退避、TTL は HTML 5 分 / 静的アセット・SDK 30 分、取得失敗時の stale フォールバックは static/SDK のみ）。プロキシ対象の取得失敗は WebView の通常ネットワークへフォールバックせず合成 502（`text/plain; charset=utf-8`、`Cache-Control: no-store`、`X-Content-Type-Options: nosniff`）を返す。`ServiceWorkerController.getInstance().setServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付きで登録し最後の破棄で `setServiceWorkerClient(null)` により解除して（失敗時は無害な GET 専用プロキシが残る）`/game-loader/sw.js` を `flaxia.app` で提供（スコープ `https://flaxia.app/game-loader/`）。SDK は無改変のため、インライン埋め込み SDK・バンドル SDK・`flaxia.app` を含む明示的 `allowedOrigins` のゲームも公式 Web 同様に動作する（`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応、公式 Web でも動作しない）。未対応エントリを含む ZIP や `<script type="module">` のゲームは WVFS フォールバック（上流の挙動）。
- ゲームプレイヤーはアプリのセッション Cookie を使用せず、WebView に同期もしない。読み込み前と破棄時に `clearWebViewCookieJarAndSession()` が `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` の双方で `Max-Age=0` 失効させ、`CookieManager.removeAllCookies { flush() }` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する。Crowd バックグラウンド無効時は表示中 `setAcceptCookie(false)` にして破棄時に元の値へ復元するが、有効時は共有 CookieManager の認証を壊さないためグローバル無効化しない。破棄時は `removeJavascriptInterface("FlaxiaAndroidGame")`・`stopLoading`・`about:blank`・`destroy`、`MultiplayerSession.dispose()` を行う。専用 `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` / TopAppBar の「マルチプレイ」アクションは削除済み。
- ゲーム投稿は `Post.payloadKey` または `Post.swfKey` が存在する投稿を対象とし、PostCard にサムネイルと「ゲームをプレイ」ボタンを表示する。SWF 投稿は上流のアーケード一覧に含まれない。
- WebView 設定詳細は「4.2」「12. セキュリティ」「API 不変条件」参照。一部レガシー HTML 投稿は上流で 404 を返す（サンドボックスのエラーピル）。

### 7.6 検索（`data/api/SearchModels.kt`）

| 型 | フィールド | 説明 |
|---|---|---|
| `SearchResponse` | `query`, `tab`, `posts: List<Post>`, `users: List<User>`, `games: List<Post>`, `took_ms: Long?` | `GET /api/search/v2` のレスポンス。`games` は `Post` の配列 |
| `TagPostsPage` | `tag`, `posts: List<Post>`, `nextCursor: String?` | `GET /api/tags/:tag/posts` のレスポンス。**camelCase** の `nextCursor` をカーソルとしてそのまま渡す |
| `TrendingTag` / `TrendingTagsResponse` | `tag`, `count`, `percentage` / `tags: List<TrendingTag>` | `GET /api/tags/trending?recent_count=10..1000`（UI は既定 100）。投稿タブでクエリ空のときに表示（投稿数・割合） |
| `SuggestedTag` / `TagSuggestionsResponse` | `tag`, `count` / `tags: List<SuggestedTag>` | `GET /api/tags/suggest?q=&limit=1..20`（UI は検索 280ms / コンポーザー 250ms デバウンス、`#` 除去・空クエリは送らない） |
| `UserSuggestionsResponse`（`UserModels.kt`） | `users: List<User>` | `GET /api/users/suggest?q=&limit=1..20`（公開、`@` 除去・空クエリは送らない。検索 280ms / コンポーザー 250ms デバウンス） |

検索画面は投稿（`tab=posts`）/ ユーザー（`users`）/ ゲーム（`games`）の 3 タブを持ち（タグ専用タブは UI/API 刷新バッチで撤去、`strings_search` の `search_tab_tags` も削除）、入力先頭の `#` を除去して送信する。投稿タブではクエリが空のときにトレンドタグパネル（読み込み / エラー + 再試行 / 空）、`#tag` の単一トークンはタグ投稿 API（`#` のみは入力を促す、空白を含む `#` は通常検索）、入力中は 280ms デバウンスの `@` / `#` 候補チップを表示し、タップでユーザーは `@` なしユーザー名 + ユーザータブ検索、タグは `#tag` 入力 + 投稿タグ検索を実行する。検索実行時の `@name` はユーザータブへ切り替えて `@` を除去し、明示的なタブ選択は尊重する。検索履歴は `util/RecentSearches.kt` の `RecentSearchesStore(context)`（専用 `SharedPreferences` `flaxia_search_prefs` / キー `recent_searches`、`MAX_ENTRIES = 10`、新しい順、完全一致重複排除、`encode` / `decode` / `updateHistory`）をクエリ空時に検索バー下へ表示し、個別削除 / 確認付き全削除 / タップで `#` / `@` を尊重して復元する。結果は `PullToRefreshBox` で引っ張って更新する。取得エラーはパネル内に非ブロッキング表示し、他の操作を妨げない。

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
| 検索履歴 | `util/RecentSearches.kt`、専用 `SharedPreferences` `flaxia_search_prefs` / `recent_searches` | 最大 `MAX_ENTRIES = 10` 件、新しい順、完全一致重複排除、UTF-8 エンコード済みリスト。検索画面のクエリ空時リストに使用（個別削除 / 確認付き全削除 / タップ復元） |
| 件数 / 補完 / 共有 | `util/CountFormat.kt` / `util/ComposerText.kt` / `util/PostShare.kt` | `formatCount`（`1.0k` / `1.0M` / `1.0B`、`HALF_UP`、1000 未満生値、負値 0）、`@` / `#` 補完トークンと `applyCompletion`、`postUrl`（`https://flaxia.app/thread/<id>`）/ `arcadeUrl` / `generateShareText(text, 280)` |
| アップロード上限 | `util/UploadLimits.kt` | `CHUNK_THRESHOLD_BYTES = 25MB`、`CHUNK_BYTES = 16MB`、`MAX_CHUNKS = 8`、`FREE(4, 25MB, 50MB)`、`PLUS(32, 128MB, 256MB)`、`forUser(user)`（`badgeType == "flaxia_plus"` で PLUS） |
| スタンプ上限 | `ui/settings/StampSettingsSection.kt` 定数 | Free 5 個、Flaxia+ 1000 個、名前最大 30 文字、画像最大 5MB |
| プロフィール編集上限 | `ui/account/ProfileEditViewModel.kt` 定数 | 表示名 50、自己紹介 200、アバター / ヘッダー 5MB、許可 MIME: JPEG / PNG / GIF / WebP |
| Vault | `data/vault/VaultManager.kt`（メモリのみ） | `VaultState`（`Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)`）、VK（32 bytes）をメモリのみ保持しロック時に `fill(0)`、永続化なし。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語のみ |
| 下書き / 推薦プロファイル | Vault アイテム（`post_draft` / `recommendation_profile`） | 下書き保存上限 20 件（アプリ保存は visibility `public` 固定、非 public は読み込み不可）、ID は `base64url(16 bytes)` で `^[A-Za-z0-9_-]{10,40}$`、推薦プロファイル ID は `reco-profile-v1`（768 次元、TTL 15 分） |
| 予約投稿 | `util/ScheduledTime.kt` | 厳格 ISO 8601（明示オフセット）、妥当な暦日、未来、最大 365 日先、UTC `.SSSZ` 正規化 |
| バグ報告上限 | `ui/settings/BugReportDialog.kt` 定数 | 概要 100、詳細 5000、再現手順 2000、スクリーンショット 5MB |
| アカウント切替クリーンアップ | `FlaxiaPulseApp.kt` / `util/WebViewStorageCleanup.kt` / `CrowdBackgroundController.kt` | ログアウト / ユーザー名変更時に `clearAccountScopedState()`（Vault ロック、Crowd `stopForAccountChange`、WebView 全 Cookie / DOM ストレージ / フォームデータ削除、Coil 画像キャッシュクリア）。WebView HTTP キャッシュは明示的に消さない |
| 動画コメント上限 | `util/MediaAnchorFormat.kt` | 再生位置 0..10,800,000ms（3 時間）、本文 ≤100 文字、位置 3 種、色 9 色（+ デフォルト null）、一覧取得は `limit` 500..1000（既定 500） |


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
| `VaultEnableRequest` / `VaultEnableResponse` | `current_srp`, `salt`, `recovery_salt`, `kdf_params`, `wrapped_vk`, `recovery_blob` → `enabled`, `vk_version`, `device_id?` | `POST /api/vault/keys`（有効化、`vk_version:1`、`device_id` は返るがデバイスペアリングなし） |
| `TheiaSessionKey` / `TheiaSessionsResponse` | `id`, `item_key_wrapped`, `item_key_wrapped_before?` / `sessions?` | `GET /api/theia/sessions?keys=1`（Theia セッション鍵インベントリ） |
| `TheiaSessionKeyInventoryEntry` | `id`, `item_key_wrapped`, `item_key_wrapped_before` | ローテーションで送る `theia_session_keys` 要素（before は現在値と同一） |
| `VaultUpdateKeysRequest` / `VaultKeyUpdateResponse` | `current_srp`, `vk_version`, `salt`, `recovery_salt`, `kdf_params`, `wrapped_vk`, `recovery_blob`, `theia_session_keys` → `enabled`, `vk_version` | `PUT /api/vault/keys`（エンベロープローテーション、`vk_version` +1） |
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
- `VaultManager`: `refreshStatus()` で `/api/vault/keys` を取得し `Unknown` / `Disabled` / `Locked` / `Unlocked(vkVersion)` を更新。`unlockWithPassword` / `unlockWithRecoveryPhrase` は `Dispatchers.Default` で KEK 導出・VK 展開し、メモリにのみ保持。鍵状態は鍵世代カウンタ（`keyGeneration`）と同期して更新し、ロック / ログアウト後に遅れて完了した解除 / 有効化 / ローテーションは採用しない（成功後に世代 / 状態が変化していれば `refreshStatus()` してから `VaultException(LOCKED, "サーバー側で Vault が更新されました。もう一度ロック解除してください")`）。`lock()` で VK を `fill(0)` してクリアし `Locked`（Vault 無効時は `Disabled`）。`enableVault(password, recoveryPhrase)` は 24 語 BIP-39 フレーズ検証 + SRP-6a 再認証プルーフ + 新規 VK 生成 + パスワード / フレーズ由来 KEK でラップし `POST /api/vault/keys` → `Unlocked(1)`。`rotateVaultEnvelope(password, newRecoveryPhrase)` は同じ VK を新フレーズ + 新 salt / recovery_salt で既存 `kdf_params` で再ラップし、Theia セッションが全件現在の `vk_version` と一致することを確認して `PUT /api/vault/keys` → `Unlocked(current+1)` + プロファイルキャッシュクリア。`generateRecoveryPhrase()` は 24 語 BIP-39 を生成。誤パスワード 401 は `WRONG_PASSWORD`（`POST/PUT /api/vault/keys` は `authedCall` を通さずセッション非破棄）、409 は `KEY_CHANGED` / ローテーション競合、404 は `VAULT_DISABLED`。`listDrafts` は `savedAt` 降順で復号できた全下書きを返し、壊れた / 復号不能な項目は項目単位でスキップする（`KEY_CHANGED` / `Cancellation` は伝播）。UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`。`saveDraft` / `deleteDraft` / `deleteAllDrafts` / `newDraftId`。`getRecommendationProfile(force)` はメモリキャッシュ（15 分）→ Vault 保存プロファイル（`reco-profile-v1`、dim・vkVersion 検証、15 分 TTL）→ 必要に応じて `profile-sources` から再構築・暗号化保存（再構築プロファイルは dim 768 を必須とし、不一致は破棄。保存 409 等の失敗でもフィードを壊さずメモリベクトルを維持）。ソース取得失敗時は失効済み保存プロファイルへフォールバック。Vault ロック中は `null`。鍵・パスワード・フレーズ・平文はログ出力しない。解除 / 有効化 / ローテーションのダイアログは送信直後・破棄時に秘密入力をクリアし、リカバリーフレーズのクリップボードは閉じる / 再生成 / 送信 / 破棄時にベストエフォートで消去する。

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
- 編集（削除 + 再作成）: `PostRepository.rescheduleScheduledPost` は開始時・commit 前・旧投稿削除前に `getScheduledPosts()` で `isStillScheduled(oldId)` を再確認し、既に予約でなければ 409 `old_not_scheduled` を投げる。新規予約投稿の作成後に旧投稿が予約でなくなっていれば `rollbackCreatedPost` で新規投稿を削除してから 409 `old_not_scheduled` を投げる。旧投稿削除の 404 は許容する。添付はダウンロード後に `MediaTypes.sniffContentType`（失敗時 `contentTypeForKey` フォールバック）で Content-Type を決めて `preparePostUpload` → `MediaUploader` で再アップロードする。一時ファイルは finally で削除する。`ScheduledViewModel` は `old_not_scheduled` を「予約投稿は既に公開または削除されています」に変換する。

### 7.12 Multiplayer（`data/api/MultiplayerModels.kt` / `data/multiplayer/**` / `repository/MultiplayerRepository.kt`）

| 型 / 機能 | フィールド / 定義 | 説明 |
|---|---|---|
| `CreateRoomRequest` / `RoomCreateResponse` | `gameId`, `maxPlayers: Int = 8`, `isPublic: Boolean = true`, `metadata?` → `roomId`, `gameId`, `hostId`, `maxPlayers`, `isPublic`, `createdAt` | `POST /api/multiplayer/rooms`（`authedCall`） |
| `RoomJoinResponse` / `LeaveRoomResponse` / `SocketTicketResponse` | `success`, `roomId`, `userId`, `wsUrl` / `success` / `ticket` | `POST /api/multiplayer/rooms/:id/join`、`/leave`、`/socket-ticket`（60 秒 TTL、30 回/分、`authedCall`） |
| `SubmitScoreRequest` / `SubmitScoreResponse` / `ScoreEntry` / `ScoresResponse` | `gameId`, `score`, `label?`, `metadata?` → `id`, `score`, `label?` / `entries?` | `POST /api/multiplayer/scores`（`authedCall`）、`GET /api/multiplayer/scores/:gameId?limit=50&userId=...`（公開、`authedCall` を通さない） |
| `MultiplayerRepository.openMultiplayerSocket(wsUrl, ticket, listener)` | Cookie なし standalone OkHttp WebSocket（connect 15 秒、read タイムアウトなし、ping 20 秒、`User-Agent: FlaxiaPulse/<version>`）。`buildMultiplayerSocketUrl` は相対または `wss://flaxia.app` / `*.flaxia.app` の絶対 URL のみ許可（`ws://` / HTTP / 他ホストを拒否）、`?ticket=...` を設定し `token` クエリを除去する。URL / チケットはログ非出力 | `wsUrl` は `https://` に変換して接続 |
| `MultiplayerProtocol.kt` | `parseGameBridgeMessage` / `extractType` / `multiplayerErrorMessage` / `p2pRelayMessages()` / `serverMessageToParentMessages` / `gameMessageToWsMessages` / `mapPeerData` | `MULTIPLAYER_*` ↔ WS フレーム変換、`MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回、`signal` 無視、`peer_data` の `{v:1,id,data}` エンベロープ / 重複排除、サイズ上限（チャット 500 文字、peer data 64KB、WS フレーム 128KB、ID 128 文字） |
| `MultiplayerSession.kt` | `MultiplayerConnectionState`（`Disconnected` / `Connecting` / `Connected(roomId, userId, isHost)`）、`connect(gameId, roomId?)` / `disconnect()` / `dispose()` / `handleGameMessage(json)` | ルーム作成 / 参加 / 退室、socket-ticket、ネイティブ WS 接続、世代カウンタ + `synchronized` ガード、同一 `gameId` + `roomId` の重複 CONNECT を保留 / 接続中は無視、120 秒ハートビート `request_state`、`dispose()` で子ジョブキャンセル + ソケットクローズ + best-effort leave。エラー `UNAUTHENTICATED` / `FORBIDDEN` / `RATE_LIMITED` / `NETWORK` / `ROOM_JOIN_FAILED` / `CONNECTION_ERROR` / `DISCONNECTED` |

- `MultiplayerRepository` の `createRoom` / `joinRoom` / `leaveRoom` / `createSocketTicket` / `submitScore` は `authedCall`、`getScores` は公開、`openMultiplayerSocket` は Cookie なしクライアント。
- 専用のマルチプレイ画面 / ルート / `strings_multiplayer.xml` は持たず、`GamePlayerScreen` の `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` から起動する。リレー専用（WebRTC P2P なし、`MULTIPLAYER_P2P_STATE` は常に `disconnected`）。

## 8. 画面遷移

### 8.1 ナビゲーション構成

Navigation Compose で単一 Activity 内にルートを定義する。ルート名・引数定義・遷移ヘルパーは各 feature の `*Routes.kt`（`TimelineRoutes.kt` / `ThreadRoutes.kt` / `ProfileRoutes.kt` / `NotificationsRoutes.kt` / `SettingsRoutes.kt` / `ScheduledRoutes.kt` / `ArcadeRoutes.kt` / `SearchRoutes.kt` / `SavedRoutes.kt`）が所有し、`ui/navigation/FlaxiaNavHost.kt` は統合担当がそれらを接続する。ボトムバーは ホーム（タイムライン）/ アーケード / 通知 / 設定 の 4 タブ。`SettingsRoutes.ROUTE = "settings"`、`SettingsRoutes.PROFILE_EDIT_ROUTE = "account/edit"`（ProfileEdit の互換ルート名）、`ScheduledRoutes.ROUTE = "scheduled"`。専用のマルチプレイルートは持たない（`multiplayer/{postId}` は削除済み）。

```text
Timeline (start) ← ホーム（タブ: おすすめ / フォロー中 / 全体。既定おすすめ）
 ├─ Bottom bar: ホーム / アーケード / 通知 / 設定
 ├─ 検索アイコン ──────────────▶ Search
 │                               ├─ 投稿 / ユーザー / ゲーム（3 タブ。投稿タブのクエリ空でトレンド、`@` / `#` 候補、検索履歴）
 │                               └─ Post タップ ─▶ Thread / Profile / GamePlayer
 ├─ Post タップ ──────────────▶ Thread(postId)
 │                               ├─ 動画添付あり: 「動画コメント」パネル（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 更新、本文 1–100 文字 + 再生位置 + 位置 + 色でアンカー付き返信）
 │                               ├─ 返信入力 ─成功─▶ Thread へ戻る
 │                               ├─ 所有者のみ 編集 / 削除（確認ダイアログ）
 │                               ├─ ログイン中 & 他人 通報（ReportPostDialog）
 │                               ├─ ログイン中 & 非コンパクト リンクプレビュー
 │                               └─ ユーザー名 / アバター ─▶ Profile(username)
 ├─ フィード先頭コンポーザー導線バー / スクロール FAB ─▶ Timeline 内の ComposerSheet（モーダル。`@` / `#` 候補 250ms デバウンス、添付可 / 予約投稿チップ / 下書き保存・読み込み）─成功─▶ タイムライン更新（予約投稿時は一覧のみ）
 ├─ TopAppBar 予約投稿（ログイン中）─▶ Scheduled（scheduled）
 ├─ 投稿者アバター / 名前 ─────▶ Profile(username)
 ├─ 投稿カードの「ゲームをプレイ」▶ GamePlayer(postId)
 │                               ├─ SWF or サンドボックス（投稿メタデータで判定）
 │                               ├─ サンドボックス JS ブリッジ（FlaxiaAndroidGame / GAME_BRIDGE_JS）─▶ ネイティブ WS マルチプレイ（ルーム作成 / 参加 / チャット / リレー）・称号作成 / 獲得・スコア送信・PLAYER_IDENTITY・フルスクリーン（FULLSCREEN_GRANTED）・Fresh（FRESH_GRANTED / FRESH_DENIED）・投稿コンポーズダイアログ（createPost、ゲームへ応答なし）
 │                               ├─ サンドボックス: TopAppBar「バージョン」─▶ 履歴ダイアログ（最新 / `?v=<versionId>` 選択で再読み込み、SWF 非表示）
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
 │    ├─ Vault（状態 / パスワード・リカバリーフレーズ解除 / ロック / 有効化（24 語フレーズ + SRP）/ エンベロープローテーション）─▶ VaultSettingsSection
 │    ├─ カスタムスタンプ管理 ─▶ StampSettingsSection（作成 / 削除）
 │    ├─ Flaxia Crowd ─▶ 同意シート WebView（未確認時）─▶ CrowdBackgroundService
 │    ├─ サポート：バグを報告 ─▶ BugReportDialog（ログイン中）
 │    ├─ アプリ情報（バージョン / ライセンス / Flaxia / GitHub）
 │    └─ ログアウト（確認ダイアログ）─▶ LoggedOut / 未ログイン状態へ（Vault 自動ロック + Crowd 停止 / WebView ストレージ削除 / 画像キャッシュクリア）
 ├─ プロフィール（Profile）─▶ 統計カードから `ProfileFollowListSheet`（フォロー中 / フォロワー一覧）。行タップで `onOpenProfile(username)` → Profile(username)
 ├─ 通知タップ（EXTRA_OPEN_NOTIFICATIONS）─▶ Notifications
 ├─ Crowd 通知タップ（EXTRA_OPEN_SETTINGS）─▶ Settings
 └─ フォロー中タブ / 各トグル / リアクション / 投票 / 編集 / 削除 / フォロー / 下書き / 予約投稿（未ログイン時）─▶ Settings（ログイン導線）
```

ルート一覧（定義は各 feature の `*Routes.kt`、接続は `ui/navigation/FlaxiaNavHost.kt`）:

| ルート | 引数 | 画面 |
|---|---|---|
| `timeline` | なし | TimelineScreen（`TimelineRoutes.kt`、ホームタブ） |
| `arcade` | なし | ArcadeScreen（`ArcadeRoutes.kt`、アーケードタブ） |
| `game/{postId}` | `postId` | GamePlayerScreen（`ArcadeRoutes.kt`、4 引数。サンドボックス JS ブリッジ + ネイティブ WebSocket マルチプレイ + 称号 / スコア / ID + ゲームローダー / SDK プロキシ + Service Worker キャッシュを内包） |
| `notifications` | なし | NotificationsScreen（`NotificationsRoutes.kt`、通知タブ） |
| `settings` | なし | SettingsScreen（`SettingsRoutes.kt`、設定タブ。旧アカウント UIを置換。Vault セクション含む） |
| `account/edit` | なし | ProfileEditScreen（`SettingsRoutes.PROFILE_EDIT_ROUTE`。`ui/account` に配置） |
| `scheduled` | なし | ScheduledScreen（`ScheduledRoutes.kt`、予約投稿一覧） |
| `thread/{postId}` | `postId` | ThreadScreen（`ThreadRoutes.kt`） |
| `profile/{username}` | `username` | ProfileScreen（`ProfileRoutes.kt`。`ProfileScreen(onOpenProfile: (String) -> Unit = {})` を `FlaxiaNavHost.kt` が `ProfileRoutes` と `PostCard.onProfileClick` から接続） |
| `search` | なし | SearchScreen（`SearchRoutes.kt`） |
| `saved` | なし | SavedScreen（`SavedRoutes.kt`） |

新規投稿（ComposerSheet）、Vault 下書きパネル（`TimelineDraftsPanel`）、返信入力 / 動画コメントパネル、プロフィールのフォロー一覧シート（`ProfileFollowListSheet`）は独立したルートを持たず、それぞれ Timeline 画面、Thread 画面、Profile 画面の UI（シート / ダイアログ）として実装する。保存済みの下書き読み込みは public の下書きのみコンポーザー本文へ反映し、添付・予約日時をクリアする（非 public はコンポーザーを開かず日本語メッセージで拒否）。検索画面は投稿 / ユーザー / ゲームの 3 タブを持ち、投稿タブのクエリ空でトレンドタグパネル（`GET /api/tags/trending?recent_count=100`）、入力中 280ms デバウンスの `@` / `#` 候補チップ、`#tag` 単一トークンはタグ投稿モード、クエリ空で検索履歴（`RecentSearchesStore`）を表示し、取得エラーはパネル内に非ブロッキング表示する（検索ルート自体は追加されない）。プロフィール編集は `ui/account/` パッケージ内にあり、ルートは `account/edit`。設定画面は `SettingsComponents` のグループ化 UI で描画し、Crowd の同意シートと Vault 解除ダイアログは独立ルートではなく `CrowdSettingsSection` / `VaultSettingsSection` 内の全画面 `Dialog` として実装する。Pull-to-refresh は各画面内で行い、更新専用ルートは持たない。

### 8.2 ディープリンク

`MainActivity`（`launchMode="singleTask"`）が `onCreate` と `onNewIntent` の両方で Intent を処理する。`flaxia://auth/callback` を受け取った場合:

1. scheme が `flaxia` であることを確認し、`AuthRepository.handleAuthCallback(rawUrl)` → `AuthManager.handleCallback` に渡す。
2. `Pkce.parseAuthCallback` で scheme / host / path / `code` / `state` を検証し、保存済み `state` と一致する場合のみ `exchange` → `GET /api/me` を実行する。
3. 成功時は `AuthState.LoggedIn` になり、元の画面（通常は設定タブ）へ戻る。失敗時は `AuthState.LoggedOut` + `lastAuthError` を設定画面のアカウントセクションに表示する。

### 8.3 ログイン導線

- 未ログインで認証必須操作を行った場合、操作を中断して `settings` ルートへ遷移する。ログイン完了後は元の画面へ戻せる。
- フォロー中タブは未ログイン時に「ログインしてフォロー中を見る」旨の空状態とログインボタンを表示する（401 を都度連打しない）。おすすめタブは未ログインでもサーバー順フィードを表示する。
- 保存一覧・プロフィール編集・リアクション / 投票 / 編集 / 削除・通報・下書き・予約投稿なども未ログイン時はログイン導線またはログイン要求メッセージを表示する。予約投稿画面はログイン案内と戻る操作を表示し、予約投稿の作成ボタンはログイン中のみ TopAppBar に表示する。動画コメント送信は未ログイン時にログイン案内を表示する。ゲームプレイヤーのマルチプレイは未ログイン時にゲームへ `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED", ...}` を返し、必要なら設定タブのアカウントへ誘導する。ゲームブリッジの Fresh は未ログイン / 401 で `FRESH_DENIED` + ログイン案内 Toast、コンポーズは未ログイン時にログイン案内 Toast（ゲームへ応答しない）。

### 8.4 通知タップ / Crowd 通知タップからの遷移

バックグラウンド通知の `PendingIntent` は `MainActivity` 向けの Intent に `NotificationPollScheduler.EXTRA_OPEN_NOTIFICATIONS = "open_notifications"`（true）を付与する。`MainActivity` の `onCreate` / `onNewIntent` で extra を検出すると extra を削除し、`openNotificationsSignal` をインクリメントして `FlaxiaNavHost`（`FlaxiaPulseRoot`）の `LaunchedEffect` 経由で `notifications` ルートへ遷移する。

Crowd バックグラウンドサービスの通知タップは `CrowdBackgroundController.EXTRA_OPEN_SETTINGS = "open_settings"`（true）を付与し、`MainActivity` が extra を消費して `openSettingsSignal` をインクリメントし、`settings` ルートへ遷移させる。

### 8.5 テーマ切替

設定画面の「表示」セクションの `SingleChoiceSegmentedButtonRow` で `ThemeMode` を選ぶと、`AppPreferences.setThemeMode` が即時に StateFlow を更新して `flaxia_app_prefs` に保存する。`MainActivity` が `themeMode` を購読して `FlaxiaPulseTheme(darkTheme = ...)` を再構成する。ログイン URL の `theme` 引数も現在のテーマ（SYSTEM は端末設定）に合わせる。

### 8.6 ゲームプレイヤー / ネイティブ WebSocket マルチプレイ

- `GamePlayerScreen(postId, postRepository, onBack, onOpenThread)` は `GamePlayerViewModel.load(postId)` で投稿メタデータを取得し、`Post.swfKey` が `swf/` で始まるかで SWF / サンドボックスの URL と JS を切り替える。TopAppBar は 戻る / コメント（スレッド）/ 更新（専用の「マルチプレイ」ボタンは削除済み）。サンドボックスでは投稿のバージョン履歴（`GET /api/posts/:id/versions`）を「バージョン」ダイアログから選択でき、最新（`?post=<id>`）または `?post=<id>&v=<versionId>` にキー再作成して再読み込みする（changelog / 相対時刻 / 使用中表示、SWF では非表示、取得エラーは無視）。フルスクリーンは `onShowCustomView` のカスタムビューを `Box` 上に重ね、`BackHandler` で閉じる。
- サンドボックスモードでは、ページ読み込みごとに `SecureRandom` で生成したトークン付き `GAME_BRIDGE_JS` を `onPageFinished` で注入し、`@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（`WebView.post` でメインスレッド、トークンを定数時間比較、256k 文字超の payload を拒否）を提供する。`GAME_BRIDGE_JS` は `event.origin === 'null'` かつゲーム iframe の `contentWindow` 一致の `window.message` のうち許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）のみをトークン付きで転送し、ネイティブからは `window.__flaxiaDispatchToGame` で各ゲーム iframe の `contentWindow.postMessage(obj, '*')` へ応答する。`REQUEST_FULLSCREEN` は `FULLSCREEN_GRANTED`（`FULLSCREEN_DENIED` ヘルパーあり）、`REQUEST_FRESH` はログイン中のみ `PostRepository.toggleFresh(postId)` で `FRESH_GRANTED` / 未ログイン・失敗は `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` は未ログイン時にログイン案内 Toast（ゲームへ応答しない）、ログイン中は 200 文字切り詰めプリフィルの `ComposePostDialog`（1–200 検証 + カウンター、送信で `PostRepository.createPost`、失敗時ダイアログ維持、キャンセル非投稿、上流 `openComposer` は応答を返さないためゲームへ応答せず GamePlayer 内に留まる）。
- `MultiplayerSession` は `MULTIPLAYER_CONNECT {gameId, roomId?}` でルーム作成（`roomId` なし）/ 参加（`roomId` あり）→ socket-ticket → Cookie なし OkHttp WebSocket（`wss://flaxia.app` + `wsUrl` + `?ticket=...`、ping 20 秒 / read タイムアウトなし）へ接続する。同一 `gameId` + `roomId` の重複 CONNECT は保留 / 接続中は無視、世代ガード + `synchronized` 状態、120 秒ごとの `request_state`、`dispose()` でセッション子ジョブをキャンセルしソケットクローズ + best-effort leave。リレー専用で `MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回送信し `signal` は無視、`peer_data` は `{v:1,id,data}` 重複排除エンベロープを使う。未ログイン / 失敗は `MULTIPLAYER_ERROR`（`UNAUTHENTICATED` 等）をゲームへ返す。
- `CREATE_TITLE` / `AWARD_TITLE` は `UserRepository.createGameTitle` / `awardGameTitle`（ゲーム作者によるゲーム称号作成 / ログイン中プレイヤーの獲得、ゲームスコープのみ、プラットフォーム既存称号は対象外）→ `TITLE_CREATED` / `TITLE_AWARDED` / `TITLE_ERROR` + Toast、`POST_SCORE` は `submitScore(gameId=postId)` → `SCORE_SUBMITTED` / 失敗 Toast、`REQUEST_IDENTITY` は `PLAYER_IDENTITY`（未ログイン / Loading は null）。
- ゲームローダー / SDK プロキシ: サンドボックスのトップレベルは公式 `https://flaxia.app/game-loader/player?post=<postId>` で、`shouldInterceptRequest` / `ServiceWorkerClient`（`https://flaxia.app` 既定ポートへのリテラル GET のみ、最大 5 回デコード検証）が `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を `sandbox.flaxia.app` から Cookie なし OkHttp（10 秒、リダイレクト無効で 3xx は失敗）で取得し、本文無改変で返す（SDK 無改変、オリジン書き換えなし、16MB 上限、失敗は合成 502）。`/api/*` は `flaxia.app` へそのまま。イン・メモリキャッシュ（最大 64 件 AND 合計 64MB、HTML 5 分 / 静的・SDK 30 分、static/SDK のみ stale フォールバック）、Service Worker（参照カウントで最初のサンドボックス WebView から登録 / 最後の破棄で解除、スコープ `https://flaxia.app/game-loader/`、`/game-loader/sw.js`、ローカルキャッシュ再生 `game-shell.html` / `mode: cache`、WVFS フォールバック `mode: wvfs`）、厳格 / 緩和 CSP、CORS / CORP ヘッダ、上流ヘッダはコピーしない。
- 許可リスト（`flaxia.app` / `*.flaxia.app`、ゲームプレイヤーは `sandbox.flaxia.app` も含む）、外部 http(s) の外部ブラウザ委譲、プログレス / エラー / ライフサイクル / `BackHandler` は維持する。プロキシ取得も Cookie なしで、トップレベルが `flaxia.app` でも WebView にセッション Cookie は同期しない。読み込み前と破棄時に `session` Cookie を host-only と `Domain=flaxia.app` で失効させ、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する（Crowd バックグラウンド無効時のみ表示中 `setAcceptCookie(false)`、破棄時に元の値へ復元、有効時は Crowd 認証のためグローバル無効化しない）。破棄時に `removeJavascriptInterface("FlaxiaAndroidGame")`・`MultiplayerSession.dispose()`・`stopLoading` / `about:blank` / `destroy` する。WebView にセッション Cookie は同期しない。
- 専用の `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` / `onOpenMultiplayer` は削除済み。ネイティブ WebSocket マルチプレイはリレー専用で、WebRTC P2P / ロビー UI は持たない。

### 8.7 ブラウザ起動の失敗

設定画面のログイン / 外部リンク起動では `ActivityNotFoundException` 等を捕捉し、`ブラウザを開けませんでした` を Snackbar 表示する。ゲームプレイヤーのエラーオーバーレイやアーケード共有アクション（`arcade_share_open_failed`）では外部ブラウザ起動失敗時にメッセージを表示する。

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

- 更新（`PullToRefreshBox` による引っ張って更新）時はカーソルとリストをリセットして先頭から取得する。トップバーの手動更新ボタン / アイコンは撤去済みで、空 / エラー状態もスクロール可能な `PullToRefreshBox` 内に置く。タイムライン（全タブ + 下書きパネル）、Thread（フィードと動画コメントパネルを `ThreadUiState.isRefreshing` / `VideoCommentsUiState.isRefreshing` で個別制御、`refresh()` / `refreshVideoComments()`）、Saved / Scheduled（読み込み済みまたは投稿あり）、Notifications、Search、Profile が対応する。アーケードは 1 ページ目のみの best-effort（`PullToRefreshBox` を `VerticalPager` の 1 ページ目に限定、空 / エラーはスクロール可能）。`GamePlayerScreen` の独自の再読み込み UI は維持する。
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
- 401 を受けた場合は `authedCall` 経由の呼び出しのみ `AuthState` を `LoggedOut` に遷移させ、ログイン導線を表示する（フォロー中タブは未ログイン表示に切り替える）。プレサインドストレージへの PUT（`uploadBinary` / `uploadPart` / `finalizeChunkedUpload`）、Vault の `POST/PUT /api/vault/keys`（誤パスワード 401 → `WRONG_PASSWORD`）、公開の `GET /api/multiplayer/scores` は `authedCall` を通さないため、401 でセッションを破棄しない。おすすめ投稿取得は任意認証のため 401 でセッションを破棄せず、サーバー順フィードへフォールバックする。
- 403 `plus_required` は「Flaxia+ 限定の機能です」、403 `title_not_owned` は「選択した称号を装備できません」、409 スタンプ重複は専用メッセージへ変換する。
- 429 を受けた場合はメッセージを表示し、同一操作の連打を抑える（可能なら `Retry-After` を尊重）。
- 410 `authentication_moved` は PKCE フローを使っていれば発生しないが、受信時は「ログイン方式が変更されました。再度ログインしてください」と表示して設定タブへ誘導する。
- トグル操作（Fresh / Reload / Bookmark）は楽観的に UI を更新し、失敗時に元の状態へロールバックしてエラーを表示する。連打時は進行中のリクエストを無視するか順次処理する。リアクション・アンケート投票はレスポンスの `reactions` / `options` / `userVote` で該当投稿を更新し、二重実行を抑止する。
- 投稿・返信は送信中にボタンを無効化し、二重送信を防ぐ。失敗時は入力内容を保持したままエラーを表示する。添付の読み込み失敗・サイズ超過・件数超過・合計超過はタップ時 / 送信前にエラー表示する。アップロードは `UploadTooLargeException` / `UploadReadException` / `IOException` / `ApiException` をそれぞれ適切なメッセージに変換する。
- 編集・削除は自分の投稿のみメニューを表示し、削除前に確認ダイアログを出す。編集失敗時はダイアログを閉じずエラーを表示し、削除成功時は一覧から除去（スレッドでは前画面へ戻る）する。
- リンクプレビューは失敗時に何も表示しない。通報・バグ報告・スタンプはダイアログ内にエラーを表示し、必要なら再試行可能にする。
- ゲームプレイヤー（SWF / サンドボックス）/ Crowd 同意シートは main-frame のエラー / HTTP≥400 でオーバーレイ（再試行 / 外部ブラウザ）を表示する。サンドボックスの一部レガシー HTML 投稿の 404 はサンドボックス側のエラーピルが表示される。ゲームブリッジの称号作成 / 獲得失敗は `TITLE_ERROR`（サーバー `code` 優先、なければ HTTP ステータス / `NETWORK` マッピング）と Toast、スコア送信失敗は Toast「スコアを送信できませんでした」、Fresh は未ログイン / 401 でログイン案内 Toast + `FRESH_DENIED`、その他失敗でエラー Toast + `FRESH_DENIED`、コンポーズは未ログイン時にログイン案内 Toast（ゲームへ応答しない）・送信失敗時はダイアログを維持してエラー表示、マルチプレイ失敗は `MULTIPLAYER_ERROR`（日本語メッセージ）でゲームへ返す。ゲームバージョン取得失敗は静かに無視する（ダイアログ非表示）。
- 動画コメントは本文 1–100 文字・再生位置 0〜3 時間（`ss` / `m:ss` / `h:mm:ss`）・位置 3 種・色 9 色 + デフォルトをクライアント検証し、不正な位置 / 範囲外の時間は送信しない。未ログイン時はログイン案内、取得 / 送信エラーは日本語メッセージで表示してパネル内 / スレッドに表示する。一覧は最新 500 件 + 更新のみで、それ以前の履歴ページング UI は持たない。
- Vault エラーは `VaultException` の種別（`WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `VAULT_DISABLED` / `NOT_FOUND` / `NETWORK` / `GENERIC`）ごとに日本語メッセージへ変換する。保存の 409 は `KEY_CHANGED` として再ロックし、下書き一覧の鍵不一致も同様に扱う。削除の 404 は無視する。誤パスワード 401 はセッションを破棄せず `WRONG_PASSWORD`。有効化 / ローテーション後に鍵世代が変化していた場合は `refreshStatus()` のうえ `LOCKED`「サーバー側で Vault が更新されました。もう一度ロック解除してください」。
- 予約投稿は日時検証エラーを日本語で表示し、送信失敗時は入力と予約日時を保持する。一覧で 409（すでに公開済み）・404（削除済み）・401（ログイン要求）を表示し、成功時は一覧を更新する（公開時は「予約投稿を公開しました」、削除時は「予約投稿を削除しました」）。編集時は失敗でダイアログを閉じず `rescheduleError` を表示し、`old_not_scheduled` は「予約投稿は既に公開または削除されています」、409 / 404 / 401 / 検証エラー等は一覧を再同期する。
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
- ゲームブリッジは `origin === 'null'` かつゲーム iframe の `contentWindow` 一致、`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` のみ、ページごとの `SecureRandom` トークン（`MessageDigest.isEqual` で定数時間比較）、payload 256k 文字上限を検証する。称号は `titleId`（`^[A-Za-z0-9._:-]+$`・≤128）・`name`（≤64）・`nameJa?`（≤64）・`description?` / `descriptionJa?`（≤200）・`icon?`（≤512）、スコアは有限数値 0..1e9・`label` ≤64 を検証する。コンポーズは `text` を 200 文字（`PostText.MAX_LENGTH`）へ切り詰めてプリフィルし、1–200 文字を検証する。`MultiplayerConnectRequest`（`gameId`, `roomId?`）や WS フレームは上限（チャット 500 文字、peer data 64KB、WS フレーム 128KB、ID 128 文字）と型を検証し、不正フレームは無視する。
- カスタムスタンプは名前 1–30 文字の `[A-Za-z0-9_]`（入力時にフィルタ）・画像 5MB 以下の JPEG / PNG / GIF / WebP。作成数上限（Free 5 / Flaxia+ 1000）で追加ボタンを無効化。
- アンケートは期限切れ（`expired`）または未ログイン時は投票不可。投票済みでも期限前は別の選択肢へ変更できる。
- ユーザー名等のパス引数は `URLEncoder` / `HttpUrl.Builder.addPathSegment` で安全にエンコードする。タグ検索の `#` は送信前に除去する。
- Vault のパスワードは空を拒否し、KDF 反復は導出 1..10,000,000 / エンベロープ 100,000..10,000,000、salt 16 bytes / VK 32 bytes / IV 12 bytes / wrapped 形式 `base64(iv).base64(ciphertext)` を検証する。既存リカバリーフレーズのロック解除は NFKD 正規化後の語数が 12/15/18/21/24 のみ許可し、BIP-39 の語彙 / チェックサムは検証しない。有効化 / ローテーションでは `Bip39.generateMnemonic(wordCount = 24)` の 24 語（埋め込み 2048 語・NFKD・チェックサム検証）を生成 / 検証し、SRP-6a 再認証の `current_srp`（単回使用）を付与する。下書きは本文非空、アプリからの保存は visibility `public` 固定で、非 public の下書きは読み込みを拒否（削除は可）、visibility を `public` / `unlisted` / `private` / `direct` に正規化（未知値は `private`）、保存上限 20 件、ID は `^[A-Za-z0-9_-]{10,40}$`。
- 予約投稿は `util/ScheduledTime.kt` で厳格な ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先を検証し、UTC `.SSSZ` へ正規化して送信する。コンポーザーは 2 段階ピッカーでローカル日時を選び、`formatLocalDateTimeForSchedule` でオフセット付き文字列へ変換してから検証する。編集（削除 + 再作成）では本文・日時を再検証し、添付の Content-Type を `MediaTypes.sniffContentType`（フォールバック `contentTypeForKey`）で判定、開始・commit 前・旧削除前に旧投稿の予約状態を再確認し、新規作成後の競合はロールバックして 409 `old_not_scheduled` とする。一時ファイルは finally で削除する。
- アーケードのゲームは実効 ID `postId.ifBlank{id}` が空のものを除外してから重複排除する。共有 URL は `https://flaxia.app/arcade/<postId>` の固定ベースに投稿 ID を付ける。

## 11. パフォーマンス・軽量性方針

- **依存最小化**: 必須ライブラリのみ（Compose、Lifecycle / Navigation、OkHttp、kotlinx.serialization、Coroutines、Coil、WorkManager）。Retrofit、Hilt / Koin、Room、Firebase / FCM 等は導入しない。Material Icons は `material-icons-core` のみを使う。WorkManager はバックグラウンド通知ポーリング専用に限定し、Crowd は依存を追加せず Android の Foreground Service を使う。
- **単一モジュール**: `app` のみ。ビルド設定と依存管理を `gradle/libs.versions.toml` に集約する。
- **APK サイズ**: リリースビルドで R8（`isMinifyEnabled = true`、`isShrinkResources = true`）を有効化し、不要リソースを削減する。Coil は必要なコンポーネントのみを使い、アニメーション画像等の不要な拡張は追加しない。署名なしリリース APK（`app-release-unsigned.apk`）を出力する（サイズは依存追加に伴い変動する）。
- **画像**: Coil 3 + OkHttp ネットワーク層を利用し、`FlaxiaPulseApp` が `SingletonImageLoader.Factory` を実装してメモリキャッシュ（RAM の 20%）、ディスクキャッシュ（`cacheDir/image_cache`、100MB）、共有 `AppContainer.httpClient` による `OkHttpNetworkFetcherFactory(callFactory = { httpClient })` を設定する（`container` 未初期化時のフォールバック `OkHttpClient` には connect 15 秒 / read 30 秒 / write 30 秒のタイムアウト）。`AppContainer` は `LoggedOut` / ユーザー名変更時に Vault ロックと併せて `clearImageCaches()`（`Dispatchers.IO` で `SingletonImageLoader.get(appContext)` のメモリ / ディスクキャッシュをクリア）を呼び、画像キャッシュをアカウント間で持ち越さない。`CookieStore.saveFromResponse` は `flaxia.app` / `*.flaxia.app`（大文字小文字無視）のホストのみ Cookie を保存し、外部ホスト（Coil のリンクプレビュー画像等）が Cookie を書き込めないようにする（`CookieStoreDomainTest`）。一覧では `AsyncImage` に表示サイズを指定してデコード負荷を抑え、アバターは円形クロップの共通コンポーネントにする。プレースホルダー / エラー画像を設定する。ゲームサムネイル・アンケート画像・スタンプ画像も同じく Coil で表示する。
- **ゲームプレイヤー**: WebView はゲームプレイヤー（SWF / サンドボックスローダー）と Crowd 系画面でのみ使用し、ゲームプレイヤーは `sandbox.flaxia.app` / `flaxia.app` の許可リストに限定する。画面破棄時にクライアント / ChromeClient・JS インターフェースを外し、`MultiplayerSession.dispose()`・`stopLoading` / `about:blank` / `destroy` で解放し、ファイル / コンテンツアクセスを無効化する。ライフサイクルに応じて `onPause` / `onResume` し、不要なスクロールバー / オーバースクロール / 長押しを無効化する。ゲームローダー / SDK プロキシは `https://flaxia.app` 既定ポートへのリテラル GET のみ（最大 5 回デコード検証）を対象に `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を Cookie なしクライアント（`sdkFetchClient`、10 秒タイムアウト、リダイレクト無効、16MB 上限）で `sandbox.flaxia.app` から取得し、ヘッダは自前生成のみ、失敗は合成 502、イン・メモリキャッシュ（パス + クエリ、最大 64 件 AND 合計 64MB、古い順に退避、TTL HTML 5 分 / 静的・SDK 30 分、static/SDK のみ stale フォールバック）と Service Worker（参照カウントで登録 / 解除、同じプロキシ、`/game-loader/sw.js`、ローカルキャッシュ再生）で再取得を抑える。読み込み前 / 破棄時のクッキーは全削除 + flush、サードパーティ Cookie 拒否、Crowd バックグラウンド無効時のみ `acceptCookie(false)`。ページごとのブリッジトークンは `SecureRandom` 生成 + 定数時間比較 + 256k payload 上限で保護する。
- **ネイティブ WebSocket マルチプレイ**: 単一のネイティブ WebSocket 接続を 20 秒 ping / read タイムアウトなしで維持し、120 秒ごとの `request_state` で DO の inactivity を避ける。切断 / 破棄でソケットを閉じ子ジョブをキャンセルする。`peer_data` の重複排除エンベロープとサイズ上限で通信量と再送を抑える。
- **アーケード**: `VerticalPager`（1 ページ 1 ゲーム）で全画面サムネイルを表示し、末尾手前で次ページを先読みする。`LazyColumn` と同様にページ単位のキーを使い、実効 ID `postId.ifBlank{id}` が空のゲームは除外し、重複を除いて連結する。
- **Vault / おすすめ**: PBKDF2-HMAC-SHA256 の導出と AES-GCM 処理、SRP-6a 再認証、BIP-39 フレーズ生成 / 検証、推薦プロファイルの構築 / ランキングは `Dispatchers.Default` で行いメインスレッドをブロックしない。VK はメモリのみに保持し、ロック時に即時ゼロ化。秘密入力は送信直後 / 破棄時にクリアし、コピーしたフレーズのクリップボードは閉じる / 再生成 / 送信 / 破棄時にベストエフォートで消去する。推薦プロファイルはメモリ / Vault の 15 分 TTL キャッシュを使い、ベクトルは端末内に留める。
- **SWF プレイヤー**: main-frame のみ Cookie なしの専用 OkHttp クライアント（15 秒タイムアウト）で取得し、Ruffle 設定を注入して CSP を除去する。対象は `https://flaxia.app` 既定ポートの `GET` のみ、取得失敗時は null ではなく合成 502 を返す。HTML 本文だけをメモリで書き換え、他のリソースは通常の WebView 読み込みに任せる。
- **サンドボックス フォーカスモード**: 注入 JS は CSS スタイルを直接変更（CSP の `style-src 'self'` 下でも動くよう `<style>` を注入しない）。`MutationObserver` と 500ms のタイマー（30 秒で停止）で DOM 変化に追従する。
- **リスト**: `LazyColumn` / `LazyVerticalGrid` に安定した `key`（投稿 ID、`postId` + インデックス等）を指定し、ページサイズは 20 件。スクロール末尾から一定件数手前で追加読み込みを開始する。
- **通信**: OkHttp の `AppContainer.httpClient` を API と Coil で共有し、`ConnectionPool(8, 5, TimeUnit.MINUTES)` と HTTP/2 を利用する（認証 API 応答の HTTP ディスクキャッシュは持たない）。ページネーションは 1 ページ 20 件に抑え、不要な再取得を避ける。リンクプレビューはインメモリキャッシュ（最大 100 件）、カスタムスタンプ一覧は 5 分キャッシュ。通知の前面ポーリングは画面表示中のみ 60 秒間隔、バックグラウンドは WorkManager の 15 分間隔（ネットワーク接続時）で、バッテリーと通信量を抑える。
- **アップロード**: ファイルは順次アップロードし、25MB 以下は単一 PUT（`readBytesBounded(25MB)`）、25MB 超は 16MB ずつ `ByteArray` に読み出してチャンク PUT（最大 8 パート）→ finalize。全体を一度にメモリへ載せず、宣言サイズがある場合は事前に上限超過を弾く。アップロード URL はレスポンスの値をそのまま使い、`https://flaxia.app` を基準に解決する。`IOException` / 5xx は指数バックオフで最大 3 回リトライ、4xx は即時失敗。
- **UI**: 状態は ViewModel の `StateFlow` に集約し、Composable の再コンポーズ範囲を最小化する。画像以外の重い処理をメインスレッドで行わない（ファイル読み込みは `Dispatchers.IO`）。整形済み日時 / 添付ラベル / 画像 URL / 凍結通知文字列は `remember` し（`ScheduledScreen` の `ScheduledPostCard` / `EditScheduledDialog`、`TimelineScreen` の `ComposerSheet`、`ProfileScreen`）、アーケードの終端表示は `derivedStateOf`（キー: pager / games / hasMore）で判定してページスワイプごとのフィード再コンポーズを避け、タイプチップも `remember` する。Search / Saved / Thread は既存の安定した `key` と均質なリストで追加変更なし。テーマ切替は `AppPreferences.themeMode` の StateFlow 購読で即時反映し、再起動後も維持する。
- **Crowd**: オフスクリーン WebView は `RENDERER_PRIORITY_IMPORTANT` で優先度を上げ、`PARTIAL_WAKE_LOCK` で計算継続を補助する。背景 WebView はフル SPA を読み込まず `https://flaxia.app/?crowd_bg=minimal` の最小ブートストラップ（`CrowdMinimalBootstrap.kt`、リテラル GET / `https` / host / 既定ポート / パス `/` / クエリ完全一致の fail-closed 判定かつ `request.isForMainFrame` のときだけ `shouldInterceptRequest` が返す in-app HTML、エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープ、インライン module script SHA-256 ハッシュディレクティブ完全一致の CSP、ピン留めした `/crowd/v0.11.7-0/index.js` で `@flaxia/node` 0.11.7 を初期化、保存済み同意で自動起動、失敗時は静的安全メッセージのみの `console.error` で `https://flaxia.app/` へフォールバック）を使い、`flaxia.app` / `*.flaxia.app` の画像・フォント・メディアを 204 で遮断する（`/crowd/*` / `/api/*` は対象外）。モデルのダウンロード・通信・メモリ・バッテリー・発熱が大きいため、オプトイン + 警告表示 + 常駐通知の停止アクションを必須とする。ユーザーがトグル OFF または通知の停止を押したら即座にサービス・WebView・WakeLock を解放する。
- **起動**: 起動時に `GET /api/me` の結果を待たずにタイムライン（おすすめのサーバー順フィード）の取得を並行して開始できるようにする（未ログインでも閲覧可能なため）。ログイン済み + Vault 解除済みになればおすすめをクライアントランキングへ切り替える。
- **アカウント切替クリーンアップ**: ログアウト / ユーザー名変更時に `clearAccountScopedState()` が Vault ロック（即時ゼロ化）、Crowd 停止 + オプトイン設定クリア + 通知キャンセル、WebView の全 Cookie / DOM ストレージ / フォームデータ削除（メインスレッドで best-effort）、Coil 画像キャッシュクリア（`Dispatchers.IO`）を実行する。WebView HTTP キャッシュは明示的に消さない。通常の画面更新では実行しない。
- **ゲームバージョン / タグ**: バージョン履歴は選択時のみ WebView をキー再作成して再読み込みし、失敗時は既存表示を維持する。検索のタグサジェストは 280ms デバウンス + Job キャンセルで入力ごとのリクエストを抑え、トレンド / サジェスト取得エラーはパネル内表示で他の検索・画面操作を妨げない。動画コメント一覧は `limit` 500..1000（既定 500）で最新 500 件 + 更新のみを取得する。

## 12. セキュリティ

- **認証情報の扱い**: セッション Cookie は HttpOnly で、OkHttp の `CookieJar` によりアプリ専用領域（`SharedPreferences` `MODE_PRIVATE`、`android:allowBackup="false"`）へ保存する。`CookieStore.saveFromResponse` はリクエストホストが `flaxia.app` / `*.flaxia.app`（大文字小文字無視、`isAllowedCookieHost`）の場合のみ Cookie を保存し、外部ホスト（Coil のリンクプレビュー画像等）が Cookie を書き込めないようにする（送信は Domain マッチ、`CookieStoreDomainTest`）。Cookie、PKCE verifier、state、パスワード、WebView に同期したセッション値等をログ・クラッシュレポート・UI・URL に出力しない。リリースビルドでは HTTP ロギングインターセプタを無効化し、デバッグ時もヘッダー（`Cookie`、`Set-Cookie`）は出力しない。
- **ディープリンク検証**: `flaxia://auth/callback` の受信時に scheme / host / path を検証し、`state` が保存値と一致しない限り `code` を交換しない。state は十分なエントロピー（例: 32 バイトの Base64URL）で生成し、使用後は破棄する。PKCE は S256 のみを使用する。
- **接続先の制限**: API は `https://flaxia.app`、認可画面は `https://auth.flaxia.app`、ゲームプレイヤーは `https://flaxia.app/game-loader/player?post=<postId>` または `https://flaxia.app/api/ogp-player/<postId>`、アーケード共有は `https://flaxia.app/arcade/<postId>`（外部ブラウザ）、Crowd 同意シートは `https://flaxia.app/settings?category=crowd`、Crowd バックグラウンドは `https://flaxia.app/?crowd_bg=minimal`（最小ブートストラップ。`shouldInterceptRequest` が `request.isForMainFrame` かつ strict に一致した場合のみ in-app HTML を返し、エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープ、`console.error` は例外 / URL 詳細を含まない静的安全メッセージのみ、失敗時は `https://flaxia.app/` へフォールバック）を基本とする。WebView は `sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app` への遷移のみ内部で許可し、それ以外の http(s) は外部ブラウザへ委譲、非 http(s) スキームはブロックする。ゲームプレイヤーで非公開 / 未公開投稿を読み込まない（公開ゲーム投稿の `postId` のみを渡す）。ネイティブ WebSocket の URL は相対または `wss://flaxia.app` / `*.flaxia.app` の絶対 URL のみ許可し、`ws://` / `http://` / 他ホストを拒否、`?ticket=...` を設定して `token` クエリを除去する。ゲームローダー / SDK プロキシ（`shouldInterceptRequest` / `ServiceWorkerClient`、サンドボックスモードのみ）は `https://flaxia.app` 既定ポートへのリテラル GET のみを対象（`https` / host / port / メソッド検証）に、`uri.encodedPath` + `encodedQuery` を最大 5 回デコード検証して `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` のみを `https://sandbox.flaxia.app` から Cookie なしクライアント（`sdkFetchClient`、リダイレクト無効で 3xx は失敗、16MB 上限）で取得し本文を無改変で返す（`..` / `%2e%2e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 残存 `%XX` は拒否、`/api/*` は通信に回す）。レスポンスヘッダは自前生成のみ（`Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin`、トップレベル HTML は厳格 CSP、`game-shell.html` のみ緩和 CSP）で、上流の CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie 等はコピーしない。取得失敗は WebView へフォールバックせず合成 502（`text/plain`、`Cache-Control: no-store`）を返しキャッシュしない。`ServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付きで登録し最後の破棄で `setServiceWorkerClient(null)` により解除して（失敗時は無害な GET 専用プロキシが残る）`/game-loader/sw.js` を `flaxia.app` で提供する。ユーザー入力や API レスポンス由来の URL をそのまま外部ブラウザで開かない（添付 URL は `util/MediaUrls.kt` の固定ベース URL + キーで生成し、アップロード URL は `https://flaxia.app` を基準に解決する。リンクプレビュー / スタンプ / 称号の外部 URL は `http(s)` のみ開く / 表示し、スタンプ URL は `MediaUrls.resolveUrl` を通す）。WebView は `allowFileAccess = false`、`allowContentAccess = false`、JavaScript / DOM Storage のみ有効化し、ファイルアクセスや任意の HTTP コンテンツ読み込みを許可しない。平文 HTTP は使用しない（`usesCleartextTraffic="false"`）。
- **WebView セッション同期**: `CookieStore.sessionCookieValue()` を WebView の CookieManager に `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` で同期し `flush()` するのは Crowd 同意シートのみ。値はログに出さず、画面破棄時に `session=; Max-Age=0; ...` で削除 + flush する。ゲームプレイヤー（サンドボックス / SWF）はセッション Cookie を同期せず、読み込み前と破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` で失効させ、`CookieManager.removeAllCookies { flush() }` + `flush()` で全 Cookie を削除し、`setAcceptThirdPartyCookies(this, false)` を設定する（プロセス終了時の漏えい対策）。Crowd バックグラウンド無効時はプレイヤー表示中 `setAcceptCookie(false)` にして破棄時に元の値へ復元、有効時は共有 CookieManager の認証を壊さないためグローバル無効化しない。SWF の main-frame 取得は Cookie を持たない専用 OkHttp クライアントを使い、アプリの CookieJar を共有しない。
- **ゲームプレイヤーの JS ブリッジ / ゲームローダー・SDK プロキシ**: `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（`WebView.post` でメインスレッド）はページごとに `SecureRandom` で生成したトークンを `MessageDigest.isEqual`（定数時間）で比較し、256k 文字超の payload を拒否する。`GAME_BRIDGE_JS` はトークンをクロージャに保持し、`event.origin === 'null'` かつ `event.source` がゲーム iframe の `contentWindow` に一致する `window.message` の許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）のみを転送する。`REQUEST_FRESH` は `toggleFresh`（`authedCall`）のみ、`REQUEST_COMPOSE` は最大 200 文字へ切り詰めた本文をプリフィルした投稿ダイアログで 1–200 文字検証後に `createPost`（`authedCall`）を呼び、ゲームへは応答を返さない（上流 `openComposer` は void）。ネイティブからは `window.__flaxiaDispatchToGame` で各ゲーム iframe へ `postMessage(obj, '*')` する。ゲームローダー / SDK プロキシは `util/GameLoaderProxy.kt` の純粋ヘルパーで対象パス（最大 5 回デコード検証）/ 上流 URL（`?v=` クエリ保持）/ 自前生成ヘッダ / TTL / 16MB 本文上限 / キャッシュ上限を検証し、SDK を無改変で返す（オリジン書き換えは行わない、失敗は合成 502、上流ヘッダはコピーしない）。トップレベルが公式 `https://flaxia.app` でも WebView にアプリのセッション Cookie は同期せず、読み込み前 / 破棄時に `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否を行い、プロキシ取得は Cookie なしクライアントを使う（Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)`、有効時は Crowd 認証のためグローバル無効化しない）。許可リスト・`allowFileAccess=false`・`allowContentAccess=false`・外部ブラウザ委譲を維持する。破棄時に `removeJavascriptInterface("FlaxiaAndroidGame")`・`MultiplayerSession.dispose()`・`destroy()` を行う。
- **Vault 暗号 / 鍵管理**: Vault はクライアント側（`data/vault/VaultCrypto.kt`、純 JVM/JCA）で完結する。パスワード / リカバリーフレーズ（UTF-8）から PBKDF2-HMAC-SHA256（既定 600,000 回、導出 1..10,000,000、エンベロープ 100,000..10,000,000）で KEK を導出し、AES-GCM-128 で VK（32 bytes）を展開する。AAD コンテキストは `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1` / `flaxia.vault.itemkey.v1:<itemId>` / `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式は標準 base64 の `base64(iv).base64(ciphertext)`、salt 16 / IV 12 bytes。VK / KEK / パスワード / リカバリーフレーズ / 平文下書き / SRP 証明はログ・UI・クラッシュレポートに出さず、`SharedPreferences` 等へ永続化しない。VK はメモリのみに保持し、`lock()`・ログアウト・ユーザー名変更時に `fill(0)` でゼロ化する。有効化（24 語 BIP-39 + SRP-6a 再認証 + `POST /api/vault/keys`、`Unlocked(1)`）とエンベロープローテーション（同じ VK を新フレーズ + 新 salt で再ラップ、Theia セッション鍵インベントリ確認 + `PUT /api/vault/keys`、`vk_version` +1、`Unlocked(newVersion)` + キャッシュクリア）を実装済み。`POST/PUT /api/vault/keys` は誤パスワード 401 でセッションを破棄しないため `authedCall` を通さず Cookie のみ送信し、401 は `WRONG_PASSWORD`、409 は `KEY_CHANGED` / ローテーション競合、404 は `VAULT_DISABLED`、成功後の鍵世代不一致は `refreshStatus()` + `LOCKED`。秘密入力は送信直後 / 破棄時にクリアし、リカバリーフレーズのクリップボードは閉じる / 再生成 / 送信 / 破棄時にベストエフォートで消去する。VK 自体のローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリングは未実装（公式 Web 設定のみ）。
- **おすすめ / 推薦プロファイルのプライバシー**: 推薦プロファイル（768 次元、`reco-profile-v1`、TTL 15 分）は Vault に暗号化保存され、プロファイルベクトルは端末内のランキングにのみ使用してサーバーへ送らない。サーバーが返す `vectors`（int8 量子化）/ `base_scores` / `sources`（`profile-sources`）は端末内処理にのみ使い、ログへ出さない。未ログイン / Vault ロック中 / API エラー時はサーバー順フィードへフォールバックし、ユーザー操作を妨げない。
- **予約投稿の検証**: `util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット必須）・妥当な暦日（うるう年含む）・現在より未来・最大 365 日先を検証し、UTC `.SSSZ` に正規化してから送信する。編集 / 再スケジュール API は存在しない（編集はサーバーが 400）ため、クライアント側で開始・commit 前・旧削除前に旧投稿の予約状態を再確認し、新規作成後に競合したらロールバック + 409 `old_not_scheduled` とする。添付は Content-Type を sniff して再アップロードし、一時ファイルは finally で削除、バイト列はログ出力しない。
- **ログアウト時の Vault / 画像キャッシュ**: `AppContainer` が `authState` を購読し、`LoggedOut` またはログイン中ユーザー名の変更時に `clearAccountScopedState()` を呼び、`vaultManager.lock()` で VK・キャッシュ・下書き表示を破棄する。併せて `CrowdBackgroundController.stopForAccountChange(appContext)`（`background_enabled=false` / `consent_confirmed=false` / サービス停止 / 通知 ID 2001 キャンセル）、`util/WebViewStorageCleanup.kt` の `clearWebViewStorage(appContext)`（メインスレッドで `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`、`WebViewDatabase.clearFormData`）、`clearImageCaches()`（`Dispatchers.IO` で Coil のメモリ / ディスクキャッシュをクリア）を行い、アカウント間の状態持ち越しを防ぐ。WebView の HTTP キャッシュは明示的にクリアしない（ゲームプレイヤーはセッション Cookie を同期せず、Crowd 同意シートは破棄時にセッション Cookie を失効させる）。
- **SWF の CSP 除去範囲**: `shouldInterceptRequest` は SWF プレイヤーの main-frame URL（`https://flaxia.app` 既定ポートの GET）かつ SWF モードのときだけ応答を差し替え、CSP ヘッダのみ除去する（取得失敗時は null ではなく合成 502）。任意 URL のヘッダ改変や他サイトの CSP 無効化は行わない。Ruffle 設定とビューポート調整 JS は自前のレスポンス HTML にのみ注入する。
- **CSRF**: `Origin` ヘッダを付与しない（OkHttp の通常リクエストで通過する）。WebView による `Origin` 偽装や、認証必須 API に対する独自ヘッダ偽装は行わない。ゲームプレイヤーは公式 `https://flaxia.app` オリジンのローダーだが、アプリのセッション Cookie を WebView に同期せず、プロキシ取得も Cookie なしである（Crowd 同意シートのみ同期）。プレイヤーは読み込み前 / 破棄時に全 Cookie を削除 + flush し、サードパーティ Cookie を拒否、Crowd バックグラウンド無効時のみ `acceptCookie(false)`（有効時は Crowd 背景認証を壊さないためグローバル無効化しない）。ネイティブ WebSocket は Cookie を使わず短命のチケット認証（`?ticket=...`、URL / チケット非ログ）で接続する。
- **ログアウト**: `POST /api/auth/logout` 後にローカル Cookie を確実に削除し、Vault をロックする。旧セッションの遅延 401 は `sessionVersion` ガードで新セッションを破棄しない。
- **アップロード / ローカル通知 / ファイル読み込み**: 添付・アバター・ヘッダー・スクリーンショット・スタンプの生バイナリやパス、Cookie をログに出力しない。アップロードはユーザーが選択したファイルのみを送信し、クライアント側の件数 / サイズ / MIME 制限（`UploadLimits`、`BoundedRead`）を適用する。通知の有効化状態と最終確認時刻は `MODE_PRIVATE` の `SharedPreferences`（`flaxia_push_prefs`）に保存し、秘匿情報を含めない。
- **動画コメント / メディアアンカー**: アンカー付き返信は本文 1–100 文字、再生位置 0〜3 時間（`parseMediaTime` で厳格検証）、位置は `danmaku` / `top` / `bottom`、色は 9 色 + null のみ許可し、それ以外は送信しない。`Post.media_anchor` は DTO のデフォルト値付きでパースし、未知フィールド / 欠損で落ちない。`getMediaComments` は公開の任意認証で `authedCall` を通さず、`createReply(..., media)` は `authedCall` 内で送信する。
- **Crowd**: オプトインは設定画面のトグルと公式設定ページでの同意が必須。同意シートには開示文（モデルのダウンロード・通信・メモリ・バッテリー・発熱）を表示する。同意状態は `flaxia_crowd_prefs` に保存し、公式設定ページで `ready` に戻ると `consent_confirmed=false` に同期する。フォアグラウンドサービスは `startForeground` を呼び、常駐通知に停止アクションを付ける。`onRenderProcessGone` でクラッシュせず安全に停止する。WebView のオフスクリーン読み込みは `http(s)` かつ `flaxia.app` / `*.flaxia.app` のみ許可し、`allowFileAccess` / `allowContentAccess` を無効化する。最小ブートストラップの応答は `Content-Type: text/html; charset=utf-8` / `Cache-Control: no-store` / `X-Content-Type-Options: nosniff` / 厳格 CSP（インライン module script は SHA-256 ハッシュのみ許可、`connect-src` は orchestrator と Hugging Face / CDN に限定）を自前生成し、背景 WebView の `flaxia.app` / `*.flaxia.app` 向け画像・フォント・メディアは 204 で遮断する。ピン留めした `@flaxia/node` 0.11.7 のバージョン / 設定 / capabilities / Theia adapter pins は上流 Crowd 更新時に手動同期が必要で、同期漏れ時は通常 SPA フォールバックに切り替わる。
- **ネイティブ WebSocket マルチプレイ**: ログイン必須（未ログイン / セッション切れは `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED"}`）。REST の `createRoom` / `joinRoom` / `leaveRoom` / `createSocketTicket` / `submitScore` は `authedCall`、`getScores` は公開。socket-ticket は 60 秒 TTL・30 回/分で、`openMultiplayerSocket` は Cookie なし standalone OkHttp WebSocket（connect 15 秒、read タイムアウトなし、ping 20 秒、User-Agent 付与、CookieJar なし）。接続 URL は相対または `wss://flaxia.app` / `*.flaxia.app` の絶対 URL のみ許可し、`ws://` / HTTP / 他ホストを拒否、`?ticket=...` を設定し `token` クエリを除去、URL / チケットはログ出力しない。リレー専用（WebRTC P2P なし、`MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回、`signal` は無視、`peer_data` は `{v:1,id,data}` 重複排除 + 64KB 上限、チャット 500 文字、WS フレーム 128KB）。世代ガード + `synchronized` 状態で古い接続 / コールバックを破棄し、`disconnect()` / `dispose()` でソケットを閉じ子ジョブをキャンセル + best-effort leave。専用画面 / ルートは持たず、`GamePlayerScreen` のサンドボックスゲームブリッジ（origin / iframe source / token 検証済み）から起動する。称号作成 / 獲得はゲームスコープの API（`POST /api/titles/game` / `/award`）のみで、ゲーム作者 / ログイン中プレイヤーに限定され、プラットフォーム既存称号は対象外。スコアは有限 0..1e9・label ≤64 をクライアント検証する。
- **バグ報告 / 通報**: バグ報告は公開同意チェック必須で、スクリーンショット添付時は公開同意も必須。送信前にクライアント側で文字数 / 画像サイズ / MIME / 同意を検証する。通報は自分の投稿不可、著作権は宣誓チェックとメール形式を検証する。DMCA 内容やメールをログに出力しない。
- **依存とリソース**: 署名鍵・keystore・`local.properties`・`.env` 等をリポジトリに含めない（`.gitignore` 済み）。依存は公式ライブラリに限定し、バージョンは `libs.versions.toml` で固定する。
- **権限**: `INTERNET`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`WAKE_LOCK` のみを使用する。`POST_NOTIFICATIONS` は Android 13 以降でバックグラウンド通知を有効にする際（設定画面）に実行時要求し、ユーザーが許可しない限り通知を投稿しない。Crowd の `WAKE_LOCK` は長時間取得せず、サービス停止・破棄・エラー時に解放する。ファイル選択はシステムのピッカー（Storage Access Framework / `ActivityResultContracts`）を使うため、ストレージ・カメラ・位置情報権限は追加しない。
- **ライセンス**: 本プロジェクトは AGPL-3.0。派生配布時はソースの公開義務と著作権表示の維持に留意する。

## 13. テスト方針

### 13.1 JVM 単体テスト（`app/src/test/java/io/github/mikan256/flaxiapulse/...`）

純粋ロジックと API パース、アップロード制御を中心にテストする。実行コマンドは `./gradlew testDebugUnitTest`。モデル・認証・ユーティリティ・メディア URL・アップロードの JVM 単体テスト群（`app/src/test`）が整備されている。

- **認証まわり**（`data/auth/PkceTest.kt`、`data/auth/AuthCallbackTest.kt`、`data/auth/CookieStoreDomainTest.kt`）: RFC 7636 のテストベクタに一致する `code_challenge`（S256）の生成、verifier / state の長さ・文字種、ログイン URL のパラメータ（register / light テーマ）、state 不一致時の拒否、コールバック URL のパース（欠損・不正スキーム・host 違い・URL エンコード）、`CookieStore.isAllowedCookieHost` の書き込みドメイン限定（`flaxia.app` / `*.flaxia.app` を大文字小文字無視で許可、`evilflaxia.app` / `flaxia.app.evil.com` / `evil.com` / 空 / 空白を拒否）。
- **テキスト検証**（`util/PostTextTest.kt`）: 0 文字・空白のみ・1 文字・200 文字・201 文字、絵文字 / サロゲートペアを含む文字数、ハッシュタグ抽出。
- **メディア URL**（`util/MediaUrlsTest.kt`、`util/MediaUrlsResolveTest.kt`）: `avatar_key == null` で `/api/images/default-avatar`、非 null で `/api/images/{key}`、attachment の `kind` ごとのパス、レガシー GIF / ヘッダー URL、`resolveUrl` の相対 / 絶対 / 空白処理。
- **基本 JSON パース**（`data/api/ApiModelsTest.kt`）: 固定 JSON フィクスチャから `Post`、`PostPage`（`next_cursor` あり / なし）、`ThreadResponse`、`User`、`NotificationList`、`FollowResponse`、各トグルレスポンスをパースできること。未知フィールドの無視、null / 欠損のデフォルト値、`attachments` や `hashtags`（文字列 / 配列両対応）の扱い、返信 commit リクエストのシリアライズ。
- **拡張モデル**（`data/api/PostExpansionModelsTest.kt`、`data/api/UserProfileModelsTest.kt`、`data/api/UserTitlesModelsTest.kt`）: `reactions` / `poll` を含む `Post`、`SavedPostsPage` の camelCase `nextCursor`、`ReactionToggleResponse`、`PollVoteResponse`、投稿 / 返信の prepare レスポンス、`gifKey` 付き返信 commit リクエスト、プロフィール更新 / アバター更新レスポンス、称号一覧 / 装備レスポンス、`buildEquipTitleJson` の明示 `null` と ID、`ProfileUpdateRequest` / `UploadableFile`。
- **Extras モデル**（`data/api/ExtrasModelsTest.kt`）: リンクプレビュー、通報レスポンス、DMCA あり / なしの `ReportRequest` シリアライズ、11 カテゴリ定数、スタンプ一覧 / 作成 / 削除レスポンス、バグ報告レスポンス（`success` デフォルト含む）。
- **おすすめ / 予約投稿モデル**（`data/api/RecommendationModelsTest.kt`、`data/api/ScheduledPostModelsTest.kt`）: `client_rank` あり / なしの `RecommendedPostsResponse`（`vectors` / `vector_meta` / `base_scores` / `next_cursor`、デフォルト値）、`ProfileSourcesResponse`、`RecommendationProfile` の camelCase パース / シリアライズ、予約投稿の `status` / `scheduled_at`、`ScheduledPostsResponse`、`CommitPostRequest` の `scheduledAt` / `postId` / `attachments` あり・なしのシリアライズ、`publish-now` / commit の `PostResponse`。
- **アーケード**（`data/api/GameModelsTest.kt`）: camelCase の `ArcadeGamePage`、欠損フィールドのデフォルト値、nullable なサムネイル。
- **件数表記**（`util/CountFormatTest.kt`）: `formatCount` の 1000 未満生値、`1.0k` / `1.0M` / `1.0B`、`HALF_UP` 境界、負値 0。
- **コンポーザー補完 / 検索履歴**（`util/ComposerTextTest.kt`、`util/RecentSearchesTest.kt`）: `@`（ASCII `[A-Za-z0-9_]`）/ `#`（文字・数字・`_`・`-`）のトークン検出と `applyCompletion`、`RecentSearchesStore` の最大 10 件・新しい順・完全一致重複排除・UTF-8 エンコード / デコード・専用 `flaxia_search_prefs`。
- **ソーシャル / 引用モデル**（`data/api/UserSocialModelsTest.kt`）: `UserListPage` の snake_case `next_cursor` / `has_more`、`UserSuggestionsResponse`、`CreatePostRequest` / `CommitPostRequest` の `quotedPostId` シリアライズ。
- **検索**（`data/api/SearchModelsTest.kt`）: 投稿 / ユーザー / ゲーム各タブの `SearchResponse`、camelCase `nextCursor` の `TagPostsPage`、空結果。
- **上流整合モデル**（`data/api/UpstreamAlignmentModelsTest.kt`）: `GameVersionsResponse` / `GameVersion` と欠損フィールドのデフォルト、`TrendingTagsResponse` / `TrendingTag` / `TagSuggestionsResponse` / `SuggestedTag` と空デフォルト、`Post.media_anchor`（`@SerialName("media_anchor")`）のパース / 欠損 / null、`MediaCommentsResponse` / `MediaComment` / `cursor`、`ReplyCommitRequest.media` あり / null（`color` 省略・`media` 自体の省略）のシリアライズ。
- **メディアアンカー整形**（`util/MediaAnchorFormatTest.kt`）: `formatMediaTime` の `m:ss` / `h:mm:ss` / 負値 `0:00`、`parseMediaTime` の `ss` / `m:ss` / `h:mm:ss` / 3 時間（`10_800_000ms`）境界 / 不正・負値・範囲外拒否、`isVideoAttachmentKey` の `video/`・拡張子・大文字小文字・境界、`MAX_COMMENT_LENGTH = 100` / 位置 3 種 / 色 9 色の定数。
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
- **Vault 有効化 / ローテーション**（`data/api/VaultProvisionModelsTest.kt`、`data/vault/VaultManagerProvisionTest.kt`）: `VaultEnableRequest` / `VaultEnableResponse` / `VaultUpdateKeysRequest` / `TheiaSessionsResponse` / `TheiaSessionKeyInventoryEntry` のパース / シリアライズ、24 語 BIP-39 フレーズ、SRP 再認証プルーフの単回使用、`POST /api/vault/keys` 有効化（`vk_version:1` / `Unlocked(1)`）、Theia セッションインベントリ取得と `PUT /api/vault/keys` ローテーション（`vk_version` +1 / `Unlocked(newVersion)` / プロファイルキャッシュクリア）、誤パスワード 401 がセッションを破棄せず `WRONG_PASSWORD`、409 が `KEY_CHANGED` + 再ロック、成功後の鍵世代不一致が `refreshStatus()` のうえ `LOCKED`「サーバー側で Vault が更新されました。もう一度ロック解除してください」になること。
- **BIP-39 / SRP**（`util/Bip39Test.kt`、`util/SrpTest.kt`）: 埋め込み 2048 語ワードリスト、12/15/18/21/24 語生成（既定 24 語 = 256-bit entropy）、NFKD 正規化、チェックサム / 不正語彙の拒否、SRP-6a の既知ベクタ、KDF `sha256-v1` / `pbkdf2-600k-v2` 選択、証明形状（`challenge_id` / `A` / `M1` 標準 Base64）、エラー処理。
- **Multiplayer**（`data/api/MultiplayerModelsTest.kt`、`data/multiplayer/MultiplayerProtocolTest.kt`、`data/multiplayer/MultiplayerSessionTest.kt`）: REST DTO（rooms / join / leave / socket-ticket / scores）のパース、`buildMultiplayerSocketUrl` の相対 / `wss://flaxia.app` / `*.flaxia.app` 許可と `ws://` / HTTP / 他ホスト拒否・`?ticket` 付与・`token` 除去、`MULTIPLAYER_*` ↔ WS 変換、`MULTIPLAYER_P2P_STATE {state:"disconnected"}` 1 回、`signal` 無視、`peer_data` の `{v:1,id,data}` エンベロープ / 重複排除、サイズ上限（チャット 500 文字 / peer data 64KB / WS 128KB）、ルーム作成 / 参加 / チケット / ソケット接続、同一 gameId + roomId の重複 CONNECT 無視、世代ガード + `synchronized`、120 秒 `request_state`、切断 / 破棄時のソケットクローズ + 子ジョブキャンセル + best-effort leave、エラーコード / 日本語メッセージ。
- **称号 / エラーコード**（`data/api/GameTitleModelsTest.kt`）: `GameTitleRequest` / `GameTitleCreateResponse` / `GameTitleAwardResponse` のパース / シリアライズ、`ApiException.errorCode` が JSON の `code` を優先し（なければ `error`）`message` を維持すること、ゲームブリッジのサーバーコード正規表現（`^[A-Za-z][A-Za-z0-9_]{0,63}$`）と HTTP ステータス / `IOException` マッピング。
- **予約投稿編集 / メディア種類**（`data/api/ScheduledRescheduleModelsTest.kt`、`util/MediaTypesTest.kt`）: 編集の削除 + 再作成、添付ダウンロード → `sniffContentType`（フォールバック `contentTypeForKey`）→ 再アップロード、開始時・commit 前・旧削除前の `isStillScheduled` 再確認、新規作成後の旧投稿競合で新規をロールバックして 409 `old_not_scheduled`、旧削除 404 許容、失敗時の再同期、一時ファイル削除。拡張子 / Content-Type 推定 / `filenameForKey` の URL デコード + パストラバーサルフォールバック / `sniffContentType`。
- **ゲームローダー / SDK プロキシ**（`util/GameLoaderProxyTest.kt`）: `isGameLoaderProxyRequest`（リテラル `GET` のみ / `https` のみ / host `flaxia.app` / ポート -1・443 のみ、null / 空 / 小文字 `get` / HTTP / 非既定ポート拒否）と `isGameLoaderProxyTarget` / `isGameLoaderProxyPath`（`/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js`）、上流 URL（`https://sandbox.flaxia.app`、クエリ保持。`/game-loader/player?post=abc123&v=2.0.1` など `?v=` クエリ保持ケースを含む）、`isGameLoaderHtml` / `isGameShellHtml`、Content-Type、生成レスポンスヘッダ（厳格 / 緩和 CSP、`Access-Control-Allow-Origin: *` / `Cross-Origin-Resource-Policy: cross-origin`、`Cache-Control: no-cache`、Set-Cookie を含まない）、`GAME_LOADER_MAX_RESPONSE_BYTES`（16MB）と `isGameLoaderContentLengthAllowed`、`GAME_LOADER_CACHE_MAX_ENTRIES` / `GAME_LOADER_CACHE_MAX_TOTAL_BYTES` の正値と合計 ≥ 単体上限、TTL（HTML 5 分 / 静的アセット・SDK 30 分）、stale フォールバックは static/SDK のみ、パストラバーサル（`..` / `%2e%2e` / `%252e%252e` / `%2f` / `%5c` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメント / 残存 `%XX`）拒否。
- **スケジュール / 帳票補足**: `ScheduledViewModel` の `old_not_scheduled` → 「予約投稿は既に公開または削除されています」変換、`VaultManager` の鍵世代不一致 / 秘密入力クリア、`GamePlayerScreen` のブリッジトークン検証（定数時間比較・256k 上限）は `VaultManagerProvisionTest` / `Multiplayer*Test` / `MediaTypesTest` / 各ユニットで担保する。
- **Crowd 最小ブートストラップ**（`crowd/CrowdMinimalBootstrapTest.kt`）: `@flaxia/node` 0.11.7 のピン留め定数（`CROWD_MINIMAL_TARGET_URL` / `CROWD_FALLBACK_URL` / `CROWD_NODE_VERSION` / `CROWD_NODE_ENTRY` / orchestrator / siteId / capabilities 6 種）と Theia adapter pins 8 件（e0..e7 の URL / SHA-256 / `maxBytes = 80_767_200` / revision）の一致、`isCrowdMinimalBootstrapRequest` の fail-closed 判定（リテラル `GET` のみ / `https` / host `flaxia.app` / ポート -1・443 のみ / パス `/` / クエリ完全一致 `crowd_bg=minimal`、null / 空 / 小文字 `get` / HTTP / 追加クエリ / フラグメント / トラバーサルを拒否）、`shouldBlockCrowdBackgroundResource` の画像・フォント・メディア拡張子遮断と `/crowd/*` / `/api/*` / JS / WASM / CSS / JSON / HTML 非遮断、最小 HTML のモジュール import / `initFlaxiaNodeConsent` / `setFlaxiaNodeHostManagedConsent` / `initFlaxiaNode(config)` / `onConsentRequired` no-op / `fileSourceOrigins` / `ccRangeOrigins` / フォールバック URL / フォールバック URL・エントリのエスケープ済みリテラル、`escapeJsonForInlineScript` の `<` / U+2028 / U+2029 エスケープ、`crowdMinimalCsp()` のディレクティブとインライン module script の SHA-256 ハッシュ（`script-src 'self' 'wasm-unsafe-eval' blob: 'sha256-...'` の完全一致ディレクティブ）、`console.error` が静的安全メッセージのみ（例外 / URL 詳細を渡さない）であること、`crowdMinimalResponseHeaders()` の 4 ヘッダ（`Content-Type: text/html; charset=utf-8` / `Cache-Control: no-store` / `X-Content-Type-Options: nosniff` / CSP）。
- 今後の拡充候補: エラー変換の詳細、ViewModel / リポジトリの状態遷移（`kotlinx-coroutines-test`、必要なら OkHttp `Interceptor` によるフェイク応答）、Worker の初回 / 新着判定、通知ポーリング、Crowd 同意状態遷移、Timeline のおすすめ状態遷移（認証 / Vault 解除の組み合わせ）、ScheduledViewModel の公開 / 削除 / 編集ダイアログ遷移、GamePlayer の JS ブリッジ / SDK キャッシュ状態遷移、`SearchViewModel` の候補 / 履歴遷移、`ProfileViewModel` のフォロー一覧状態遷移、`MediaViewer` / `VideoEmbed` の UI 状態。

### 13.2 ビルド / 静的チェック

- `./gradlew testDebugUnitTest` で JVM 単体テスト群が成功すること（検証済み）。
- `./gradlew assembleDebug` が成功すること（検証済み）。
- `./gradlew lintDebug` でエラーなし（検証済み）。
- リリースビルド（`./gradlew assembleRelease`）で R8 が通り、kotlinx.serialization / `NotificationPollWorker` の keep ルールが機能すること（検証済み。署名設定未指定時は unsigned APK、`RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` を環境変数または Gradle プロジェクトプロパティですべて指定しキーストアが存在する場合は署名付き APK。`RELEASE_KEYSTORE_PATH` は絶対パスも可）。バージョン上書き（`-PappVersionName=... -PappVersionCode=...`、既定 `0.1.0` / `1`）で `BuildConfig.VERSION_NAME` / `versionName` / `versionCode` が反映されること。
- CI（`.github/workflows/android.yml`）は `main` への push / pull_request / `workflow_dispatch` で JDK 21 + Android SDK `platforms;android-37.1` / `build-tools;37.0.0` をセットアップし、`./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace` を実行、テスト / Lint レポートと APK を成果物アップロード（保持 7 日）。`.github/dependabot.yml` は週次 gradle / github-actions 更新（最大 5 PR、グループ化、自動マージなし）。
- リリース（`.github/workflows/release.yml`）は `v*` タグ push または `workflow_dispatch`（必須入力 `tag`）で起動し、`VERSION_NAME`（タグから `v` を除く）と `VERSION_CODE`（`GITHUB_RUN_NUMBER`）を `-PappVersionName` / `-PappVersionCode` に渡し、署名 Secrets `RELEASE_KEYSTORE_BASE64` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` があれば署名付き、なければ unsigned の `FlaxiaPulse-<tag>.apk` を artifact + GitHub Release へ公開する（Release が既存なら APK を上書き、新規なら自動作成ノート付きで作成）。`GITHUB_RUN_NUMBER` は workflow 実行ごとに単調増加だが同一 run の再実行では同じ値になるため、ストア提出用の厳密な単調 versionCode 管理が必要な場合は追加の上書きを検討する。キーストア / パスワード等の秘密情報はコミットせず、ログへ出力しない。

### 13.3 任意のエミュレータ / 実機スモークテスト

1. 未ログインで起動 → タイムラインは おすすめ / フォロー中 / 全体 の 3 タブで、既定のおすすめはサーバー順フィードが表示され、全タブ共通の `PullToRefreshBox`（空 / エラー時もスクロール可能）で引っ張って更新でき、追加読み込みできる。フィード先頭のコンポーザー導線バー + スクロール FAB（未ログイン時はログイン導線）、新規投稿モーダル（`@` / `#` 候補 250ms デバウンス）を確認する。全体でも追加読み込みできる。ボトムナビの 4 タブ（ホーム / アーケード / 通知 / 設定）が表示される。
2. フォロー中タブ → ログイン導線（設定タブ）が表示される。アーケードは全画面縦スワイプフィード（未ログインは shuffle）が表示され、スワイプ移動・Fresh / コメント / Bookmark / 共有・作成者プロフィール・先読み / 終端表示が動作し、ページタップでプレイヤー（WebView）が開く。SWF 投稿（例: QWOP）で Ruffle が動作し、サンドボックス投稿でフォーカスモード表示となる。
3. 設定タブのログイン → システムブラウザで `auth.flaxia.app` が開き、認証後にアプリへ戻り、exchange 成功でプロフィールカードにユーザー名が表示される。
4. テキスト投稿（200 文字境界を含む）→ タイムラインに反映される。添付付き投稿（画像 / 音声等）が prepare → PUT（25MB 超はチャンク + finalize）→ commit で成功し、カードに表示される。Free / Flaxia+ で上限表示が変わる。
5. スレッドを開いて返信（添付なし / 添付ありの両方）→ 返信が表示される。
6. Fresh / Reload / Bookmark をそれぞれトグルし、件数と状態が更新される。絵文字リアクションとカスタムスタンプ送信がトグルされ（スタンプは画像表示）、アンケートに投票・変更できる。
7. 自分の投稿を編集（本文のみ）・削除（確認あり）→ 一覧に反映され、スレッド削除時は前画面へ戻る。他人の投稿に通報メニューがあり、著作権カテゴリで DMCA 入力できる。投稿カードのアクションは返信 / Fresh / Reload / Bookmark / 共有 / 引用の 6 等分で区切り線がなく、共有ダイアログ（リンクコピー / システム共有シート）、引用ダイアログ（1–200 検証、`quotedPostId` で作成）、引用送信後の引用表示を確認する。複数画像カルーセル → `MediaViewer`（ピンチ / パン / ダブルタップズーム）、`VideoEmbed`（初期再生なし・静的コメントオーバーレイ）、`AudioEmbed`、ドキュメントカード、コンパクトなリアクション、`formatCount` 表記を確認する。
8. リンクを含む投稿でプレビューカードが表示され（ログイン中・通常表示）、タップで外部ブラウザが開く。
9. 検索画面で投稿 / ユーザー / ゲームの 3 タブを切り替えられる（タグ専用タブなし）。投稿タブでクエリ空のときにトレンドタグ（投稿数・割合）、検索バー下に検索履歴（最大 10 件、個別削除 / 確認付き全削除 / タップ復元）が表示される。`#tag` の単一トークンはタグ投稿モード（`#tag` ヘッダー、`#` のみは入力促し、追加読み込み）、入力中は 280ms デバウンスの `@` / `#` サジェストチップが表示され、タップでユーザーはユーザータブ検索、タグは `#tag` 入力 + 投稿タグ検索が実行される。`@name` での検索はユーザータブへ切り替わり `@` が除去される。結果は `PullToRefreshBox` で更新でき、取得エラーはパネル内に非ブロッキング表示される。
10. 設定 → 保存一覧（ブックマーク / Fresh のタブ切替・追加読み込み、`PullToRefreshBox`）、プロフィール編集（表示名・自己紹介・アバター・ヘッダー・表示名色の Plus 判定・所有称号）が動作する。プロフィールに 176dp カバー + 102dp リング内 96dp アバター、横 3 列統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`）、`PullToRefreshBox` が表示される。
11. プロフィールでフォロー / フォロー解除が反映される。統計カードから `ProfileFollowListSheet` を開き（フォロー中 / フォロワーのタブ、読み込み / エラー / 空、もっと見るページネーション、行ごとのフォロー / フォロー解除 + 保留スピナー + インラインエラー、自分自身はボタンなし、未ログインはログイン案内）、行タップでシートを閉じてプロフィールへ遷移する。
12. 通知一覧が表示され、既読化で未読数が 0 になる。設定タブのバックグラウンド通知トグルで権限要求（Android 13+）・有効化・ローカル通知のタップで通知タブ遷移を確認する。
13. 設定タブでテーマ（システム / ライト / ダーク）を切り替えると即時反映され、再起動後も維持される。
14. 設定のカスタムスタンプ管理で作成・削除・上限表示・重複エラーを確認する。バグ報告ダイアログで必須項目・同意チェック・スクリーンショット・成功画面（Issue 番号 / URL）を確認する。
15. Flaxia Crowd トグル ON で同意シートが公式設定ページを表示し、公式スイッチ ON で同意保存・シートクローズ・サービス開始（常駐通知）を確認する。OFF / 通知の停止で停止する。通知タップで設定タブが開く。バックグラウンド WebView では `https://flaxia.app/?crowd_bg=minimal` の最小ブートストラップが返り（ログイン済みで同意保存済みなら `@flaxia/node` が自動起動）、`flaxia.app` / `*.flaxia.app` の画像 / フォント / メディアが 204 で遮断され、`/crowd/*` / `/api/*` と外部ホストは通ること、ピン留め不整合時は `https://flaxia.app/` の通常 SPA へフォールバックして最小ブートストラップがサービスを破綻させないことを確認する。
16. ゲームプレイヤーのサンドボックスゲームブリッジ（`FlaxiaAndroidGame.send(token, json)` / `GAME_BRIDGE_JS` / `window.__flaxiaDispatchToGame`）を確認する。未ログイン時は `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED"}`、ログイン時はルーム作成 / 参加 → socket-ticket → ネイティブ WebSocket（リレー専用、チャット / peer data、120 秒 `request_state`、切断 / 破棄でソケットクローズ + 子ジョブキャンセル）、称号作成 / 獲得（`TITLE_CREATED` / `TITLE_AWARDED` / `TITLE_ERROR`）、スコア送信（`SCORE_SUBMITTED` / 失敗 Toast）、`PLAYER_IDENTITY`（装備称号含む）、ゲームローダー / SDK プロキシ（トップレベル origin `flaxia.app`、プロキシ 200 と byte-identical SDK、Service Worker 登録 / アクティブ化、キャッシュ再生（`game-shell.html` / `mode: cache`）と WVFS フォールバック（`mode: wvfs`）の両方でプレイ可能、`adb logcat -d -b crash` 空）、読み込み前 / 破棄時の `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否と WebView destroy を確認する。
17. ログアウト → Cookie がクリアされ未ログイン状態に戻る。
18. 機内モードで各操作を失敗させ、エラー表示とリトライが機能することを確認する。
19. 設定タブの Vault セクションで未ログイン案内・Vault 状態（Disabled / Locked）を確認し、ログイン後にパスワード / リカバリーフレーズで解除 → ロック、誤パスワード / 誤フレーズ / 不正フレーズの日本語エラー、ログアウト / ユーザー名変更での自動ロックを確認する。
20. Vault 解除後にコンポーザーで「下書きに保存」（テキストのみ・添付なし注記・保存後クローズ）→「下書き (N)」パネルで読み込む / 削除 / すべて削除（確認）・x/20・ロック中の設定案内を確認する。
21. 予約投稿（テキストのみ / 添付付き）を「予約投稿」チップ + 2 段階ピッカーで作成し、「予約投稿しました」表示・タイムライン非更新・予約投稿一覧の予約中カード・今すぐ公開・確認付き削除・日時検証エラーを確認する。
22. ログイン中 + Vault 解除でおすすめタブがクライアントランキング（サーバー順フォールバック含む）へ切り替わり、Vault ロック / ログアウトでサーバー順に戻ることを確認する。
23. 設定タブの Vault セクションで `Disabled` 状態の「Vault を有効化」（24 語 BIP-39 フレーズ番号付き表示 / 再生成 / コピー / 保存確認 + 現在パスワード + SRP 再認証 → `Unlocked(1)`、ダイアログ破棄 / 送信後の秘密入力・クリップボード消去、誤パスワード 401 でセッションが維持されること）を確認する。`Unlocked` 状態で「鍵をローテーション（リカバリーフレーズ再生成）」→ Theia セッションインベントリ + `PUT /api/vault/keys` → `vk_version` +1、`LOCKED` / `KEY_CHANGED` エラー表示、ロック / ログアウトで `fill(0)` ゼロ化を確認する。
24. 予約投稿一覧の「編集」→ `EditScheduledDialog`（本文プリフィル / x/200、日時変更、添付の再ダウンロード + `sniffContentType` 再アップロード、新規作成 + 旧削除、旧投稿が既に公開 / 削除済みの場合の 409 `old_not_scheduled` / 新規ロールバック・「予約投稿は既に公開または削除されています」、一覧再同期）を確認する。
25. ゲーム内から称号作成 / 獲得（ゲーム作者 / プレイヤー、ゲームスコアのみ、プラットフォーム既存称号は対象外）と `TITLE_ERROR` のサーバーコード優先マッピング、スコア送信失敗 Toast、未ログイン時の `UNAUTHENTICATED` を確認する。
26. 通知タップ / Crowd 通知タップの遷移、テーマ切替の永続化、Crowd 同意シートの Cookie 同期 / 破棄 / バックグラウンド停止、SWF / サンドボックス両モードで読み込み前 / 破棄時の `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否、Crowd バックグラウンド無効時の `acceptCookie(false)` と破棄時復元を確認する。
27. ゲームプレイヤーで非公開 / 未公開投稿を開かず、許可リスト外 URL が外部ブラウザへ委譲され、`allowFileAccess` / `allowContentAccess` が無効であること、プロキシ対象が `https://flaxia.app` 既定ポートへのリテラル GET の `/game-loader/*` と `/sdk/game.js` `/sdk/multiplayer.js` に限定されパストラバーサル等（デコード後含む）が拒否され、16MB 上限超過 / 取得失敗が合成 502 でキャッシュされず、SDK が無改変で返ることを確認する。
28. ゲームバージョン: サンドボックスゲームで TopAppBar「バージョン」から履歴ダイアログ（最新 / `vN` / changelog / 相対時刻 / 使用中）を表示し、特定バージョン選択で `?post=<id>&v=<versionId>` に WebView が再読み込みされること、最新選択でクエリなしに戻ること、SWF 投稿ではボタン / ダイアログが表示されないこと、取得エラーが静かに無視されることを確認する。
29. 動画コメント: 動画添付を含む投稿のスレッドで「動画コメント」パネルを開き（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 引っ張って更新、読み込み / エラー / 空、時間 / 位置 / 色 / ユーザー名 / 相対時刻 / 自分）、本文 1–100 文字 + 再生位置（`ss` / `m:ss` / `h:mm:ss`、0〜3 時間）+ 位置（流れる / 上 / 下）+ 色（デフォルト + 9 色）でアンカー付き返信を送信して一覧が更新されること、フィードとパネルが個別に引っ張って更新できること、PostCard の `▶ m:ss` バッジ（位置 / 色 / contentDescription）、`VideoEmbed` のインライン再生（プラットフォーム `VideoView`、初期再生なし、再生 / 一時停止、再生位置 ±2 秒の静的コメントオーバーレイ、再生中 250ms ポーリング）と `AudioEmbed`（`MediaPlayer`、自動再生なし）、手動 timestamp のコンポーザーを確認する。
30. ゲームブリッジの `REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED`、`REQUEST_FRESH` → ログイン中 `FRESH_GRANTED` / 未ログイン・失敗 `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` → 未ログイン時ログイン案内 Toast（ゲームへ応答なし）/ ログイン中 200 文字切り詰めプリフィル投稿ダイアログ（検証 / カウンター / 失敗時維持 / キャンセル非投稿 / ゲームへ応答なし / GamePlayer 内に留まる）を確認する。
31. ログアウト / アカウント切替クリーンアップ: Vault ロック、Crowd 背景停止 + `background_enabled=false` / `consent_confirmed=false` + 通知 2001 キャンセル、WebView の全 Cookie / DOM ストレージ / フォームデータ削除、Coil 画像キャッシュクリアを確認する（WebView の HTTP キャッシュは明示的にクリアされないことを含む）。アカウント切替（別ユーザーでログイン）でも同様に動作することを確認する。
32. UI/API 刷新バッチ: タイムラインのコンポーザー導線バー + スクロール FAB（タブごとの `LazyListState`）、投稿モーダルの `TextFieldValue` カーソル対応入力と `@` / `#` 候補（250ms デバウンス、完了適用）、下書き同期、全タブ共通 `PullToRefreshBox` を確認する。
33. 設定画面のグループ化（`SettingsComponents.kt` の統一カード / アクセントバー見出し / 行・アクション・トグル行 / アイコンバッジ / ステータスピル / ローディング / ヒント、順序 アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報、ログイン済み緑グラデーションヘッダー / 未ログインログインカード、インライン 3 択テーマ、通知権限状態、Vault 状態ピル（未有効 / ロック中 / 解除済み）、スタンプ件数ヘッダー、Crowd 説明 + 状態、コンパクトアプリ情報、既存ダイアログ / リンク維持）を確認する。
34. 引っ張って更新統一: Thread / Saved / Scheduled / Notifications / Search / Profile の `PullToRefreshBox`、空 / エラー状態のスクロール、アーケードは 1 ページ目のみの best-effort でトップバーの更新アイコン / 手動進捗バーがないこと、`GamePlayerScreen` の再読み込み UI が従来どおりであることを確認する。
35. 未ログイン AVD での確認結果: タイムラインの導線バー + スクロール FAB、6 アクション / 区切り線なし / コンパクトリアクション / 画像表示、共有ダイアログ、`MediaViewer` 開閉、検索 3 タブ / トレンド / `#` / `@` 候補 / `#tag` モード / `@name` ユーザータブ切替 / 履歴、プロフィール統計カード + アクセシビリティ、フォロー一覧シート → プロフィール遷移（`1.2k` 表記）、設定グループ表示とテーマ保持、アーケードの `formatCount` を確認済み。ログイン限定のコンポーザーモーダル候補 / 引用投稿送信 / フォロー一覧のフォロートグルは同バッチ後の再検証が未実施。既知の未ログイン時ナビゲーション挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings に戻る）は未修正。クラッシュログ確認（`adb logcat -d -b crash`）は 0 件。スクリーンショット 11 ファイルは未更新。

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

### M4: ビルド / テスト / リリース準備（残タスクあり）

- 完了: JVM 単体テスト群（`./gradlew testDebugUnitTest`）、`./gradlew assembleDebug`、`./gradlew assembleRelease`（R8 / リソース縮小有効、unsigned APK）、`./gradlew lintDebug`（エラー 0）。
- 完了: README / ドキュメント整備、スクリーンショットの `docs/screenshots/` 追加（タイムラインのライト / ダーク（3 タブ）、スレッド、プロフィール、通知、検索、アーケード（縦スワイプフィード）、ゲームプレイヤー、レガシー SWF ゲーム、設定 / ログイン、カスタムスタンプピッカー）。
- 残り: 実機 / エミュレータでの本番アカウントによるログイン〜認証必須機能のスモークテスト、バージョン `0.1.0` のタグ / リリースノート作成、AGPL-3.0 表示の最終確認。リリース署名は任意設定（環境変数 / Gradle プロパティの `RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` がすべて指定されキーストアが存在する場合のみ署名、未設定時は unsigned フォールバック）として実装済み。CI / Dependabot も導入済み。リリースワークフロー（`.github/workflows/release.yml`、`v*` タグ / `workflow_dispatch` 入力 `tag`、Secrets `RELEASE_KEYSTORE_BASE64` 等）とバージョン上書き（`appVersionName` / `appVersionCode`）も追加済み（GitHub 上での実実行は未確認）。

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
- 完了: Flaxia Crowd（`ui/crowd/CrowdSettingsSection.kt`、`crowd/CrowdBackgroundController.kt`、`crowd/CrowdBackgroundService.kt`、`crowd/CrowdMinimalBootstrap.kt`、`strings_crowd.xml`、Manifest の `specialUse` サービス / 権限 / プロパティ）。同意シート WebView（公式 `https://flaxia.app/settings?category=crowd`、Cookie 同期 / 削除、許可リスト、開示文、Crowd ラベル付き / 可視の `.settings-switch` チェックボックスの JS 監視（非表示の事前マウントスイッチを除外））、`flaxia_crowd_prefs`、通知チャンネル `flaxia_crowd` / ID 2001 / 停止アクション、`open_settings` extra で設定タブ遷移、オフスクリーン WebView + `PARTIAL_WAKE_LOCK` + `onRenderProcessGone` 対応。制約は 2.3 参照。
- 完了: リンクプレビュー（`LinkText.kt`、`ExtrasApi` / `ExtrasRepository` / `ExtrasModels`、PostCard の `PostLinkPreview`、インメモリキャッシュ、`LinkTextTest` / `MediaUrlsResolveTest`）。
- 完了: 通報（`ReportCategories` 11 種、`ReportPostDialog`、DMCA 検証、オーバーフローメニュー「通報」）。
- 完了: バグ報告（`BugReportDialog.kt`、`BugReportInput` / `BugReportResponse`、multipart、スクリーンショット 5MB 上限、診断 JSON、公開同意、Issue 表示、日本語エラーマッピング、`strings_extras_settings.xml`）。
- 完了: カスタムスタンプ（`StampSettingsSection.kt`、`StampCache`、リアクションピッカー拡張、`:name:` 送信、`stamp_url` 画像表示、Free 5 / Plus 1000、5MB・MIME・名前検証、409 重複、`ExtrasModelsTest`）。
- 完了: プロフィール編集拡張（ヘッダー画像 ≤5MB、`remove_header`、Flaxia+ 限定 12 色 + デフォルトのライブプレビュー、所有称号 radio、`GET /api/titles/me`、`PUT /api/titles/me/equipped`、multipart `PATCH /api/users/me`、`NameColors.kt`、`UserTitlesModelsTest`、`NameColorsTest`）。ProfileScreen にヘッダーカバー表示。M6 時点では所有済み称号の選択・装備のみだった（M8 でゲーム投稿起点の称号作成 / 獲得をゲームブリッジに追加）。
- 完了（M7 で置換）: M6 では専用の `MultiplayerScreen` / `MultiplayerRoutes` / `strings_multiplayer.xml` と GamePlayerScreen の「マルチプレイ」アクションを実装したが、M7 でこれらを削除し、`GamePlayerScreen` 内のサンドボックス JS ブリッジ方式へ移行した（M8 でネイティブ WebSocket マルチプレイへ置換）。
- 追加テスト: `ExtrasModelsTest.kt`、`UserTitlesModelsTest.kt`、`MediaUploaderTest.kt`、`LinkTextTest.kt`、`MediaUrlsResolveTest.kt`、`NameColorsTest.kt`、`UploadLimitsTest.kt` を追加。
- 検証: JVM 単体テスト群、デバッグ / リリースビルド、Lint エラー 0 を確認済み（数値は変動するためテスト件数は明記しない）。

### M7: 第 3 拡張フェーズ（実装完了）

- 完了: タイムライン 3 タブ（おすすめ / フォロー中 / 全体、既定おすすめ）と Vault 推薦プロファイル + 端末内ランキング（`util/RecommendationMath.kt`、`RecommendationModels.kt` / `RecommendationApi.kt` / `RecommendationRepository.kt`、`GET /api/posts/recommended` の `client_rank=1&include_vectors=1`、`GET /api/recommendations/profile-sources`、`reco-profile-v1`、TTL 15 分、サーバー順フォールバック、バッチキュー / 重複排除 / 世代ガード）。テスト `RecommendationModelsTest.kt` / `RecommendationMathTest.kt`。
- 完了: Vault 暗号 + マネージャ（`data/vault/VaultCrypto.kt`、`VaultManager.kt`、`VaultModels.kt` / `VaultApi.kt` / `VaultRepository.kt`、`VaultState`、VK メモリのみ + `fill(0)` ゼロ化、`flaxia.vault.*` AAD コンテキスト、PBKDF2-HMAC-SHA256 / AES-GCM-128、ワイヤー形式 `base64(iv).base64(ciphertext)`、リカバリーフレーズ NFKD + 語数検証、`/api/vault/*` の `authedCall` / 409 `KEY_CHANGED` / 削除 404 無視）。設定 `VaultSettingsSection.kt` と `strings_vault.xml`、`AppContainer` の認証購読による自動ロック。テスト `VaultCryptoTest.kt` / `VaultManagerDraftTest.kt` / `VaultManagerRecommendationTest.kt`。
- 完了: Vault 下書き（kind `post_draft`、`VaultCrypto.newItemId()`、Web 互換 JSON、visibility 正規化、保存上限 20 件、アプリからの保存は visibility `public` 固定、非 public の下書きは読み込み拒否・削除可、コンポーザーの「下書きに保存」/「下書き (N)」、`TimelineDraftsPanel.kt`、ロック中は設定案内、読み込み / 削除 / すべて削除）。
- 完了: 予約投稿（`Post` の `status` / `scheduled_at`、`ScheduledPostsResponse`、`util/ScheduledTime.kt` の厳格 ISO 8601 / 未来 / 最大 365 日先 / UTC `.SSSZ` 正規化、テキストのみ `POST /api/posts/commit {text, scheduledAt}`、添付付き commit `scheduledAt`、`GET /api/posts/scheduled`、`POST /api/posts/:id/publish-now`、削除、コンポーザーの「予約投稿」FilterChip + 2 段階ピッカー / 選択済みチップ、Timeline TopAppBar と設定アカウント行からの導線、`ScheduledScreen` / `ScheduledViewModel` / `ScheduledRoutes`、`strings_scheduled.xml`）。テスト `ScheduledTimeTest.kt` / `ScheduledPostModelsTest.kt`。M7 時点は編集非対応（M8 でクライアント側の削除 + 再作成による編集を追加）。
- 完了: アーケード本家風刷新（`VerticalPager` 全画面縦スワイプフィード、全画面サムネイル + スクリム、中央プレイ / ページタップ、右側レール Fresh / コメント / Bookmark / 共有、左下タイトル / 作成者 / 相対時刻 / タイプチップ、スワイプヒント、先読み / 終端 / 更新 / Snackbar / 空 / エラー / 読み込み、ログイン中 `recommended=true` / 未ログイン `shuffle=true&token/offset`、`ArcadeViewModel(gameRepository, postRepository, authRepository)`、`postId.ifBlank{id}` 重複排除、`strings_arcade.xml` の `arcade_play` / `arcade_tap_to_play` / `arcade_swipe_hint` / `arcade_share` / `arcade_content_*`）。
- 完了: マルチプレイ専用 UI 削除（`ui/multiplayer/**` / `strings_multiplayer.xml` / `multiplayer/{postId}` ルート / GamePlayer TopAppBar アクションを削除、`GamePlayerScreen` 4 引数化）。M7 時点のゲーム内マルチプレイ方式は M8 で `FlaxiaAndroidGame` / `GAME_BRIDGE_JS` + ネイティブ WebSocket マルチプレイ（リレー専用）へ置き換えた。
- 統合: `AppContainer` に `recommendationRepository` / `vaultRepository` / `vaultManager`、`FlaxiaNavHost` に `scheduled` 接続・旧 `multiplayer/{postId}` 削除、`TimelineViewModel` 新コンストラクタ / `ArcadeViewModel` 3 リポジトリ factory / `GamePlayerScreen` 4 引数の接続。権限・依存の追加はなし。
- ドキュメント / スクリーンショット: README / AGENTS / PLAN / PARALLEL を 3 タブ・Vault・予約投稿・アーケード刷新・マルチプレイへ更新。`docs/screenshots/` は `timeline-light.png` / `timeline-dark.png`（3 タブ）、`arcade-light.png`（縦スワイプフィード）等を更新し、不要になった旧画面のスクリーンショットを削除、`stamp-picker.png` を追加（M8 でも 11 ファイルを維持し追加のスクリーンショット変更なし）。
- 検証: JVM 単体テスト群（新規 Vault / Recommendation / Scheduled テスト含む）と `assembleDebug` / `assembleRelease` / `lintDebug` を最終統合で確認する。ログイン済み実機での Vault 解除・下書き・予約投稿・おすすめクライアントランキング・マルチプレイは未検証。

### M8: 最終拡張フェーズ（実装完了）

- 完了: Vault 有効化 / エンベロープローテーション（`util/Bip39.kt` 24 語 BIP-39、`util/Srp.kt` SRP-6a 再認証、`POST/PUT /api/vault/keys` 直接呼び出し（`authedCall` を通さず 401 でセッション非破棄）、`GET /api/theia/sessions?keys=1` インベントリ、`vk_version` +1、プロファイルキャッシュクリア、鍵世代不一致時 `refreshStatus()` + `LOCKED`、`VaultSettingsSection` の有効化 / ローテーション UI、秘密入力 / クリップボードクリア、`VaultManager(vaultRepository, recommendationRepository, authRepository)` / `AuthRepository(authManager, api)` 配線、`VaultProvisionModelsTest` / `VaultManagerProvisionTest` / `Bip39Test` / `SrpTest`）。
- 完了: ネイティブ WebSocket マルチプレイ + サンドボックスゲームブリッジ + ゲームローダー / SDK プロキシ（`data/api/MultiplayerModels.kt` / `MultiplayerApi.kt`、`repository/MultiplayerRepository.kt`、`data/multiplayer/MultiplayerProtocol.kt` / `MultiplayerSession.kt`、`GamePlayerScreen` の `FlaxiaAndroidGame.send(token, json)`（ページごと `SecureRandom` トークン / 定数時間比較 / 256k 上限）+ `GAME_BRIDGE_JS`（origin 'null' / iframe source 一致 / 許可タイプ / トークン付き転送）+ `window.__flaxiaDispatchToGame`、サンドボックスのトップレベルを公式 `https://flaxia.app/game-loader/player?post=<postId>` へ変更、`shouldInterceptRequest` / `ServiceWorkerClient`（`https://flaxia.app` 既定ポートへのリテラル GET のみ、`uri.encodedPath` + `encodedQuery` の最大 5 回デコード検証）による `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` の `https://sandbox.flaxia.app` からの Cookie なし OkHttp 取得（`sdkFetchClient`、10 秒、リダイレクト無効で 3xx は失敗、本文 16MB 上限、失敗は合成 502、本文無改変 / byte-identical SDK）、`util/GameLoaderProxy.kt` の純粋ヘルパー、イン・メモリキャッシュ（パス + クエリ、最大 64 件 AND 合計 64MB、古い順に退避、HTML 5 分 / 静的・SDK 30 分 TTL、static/SDK のみ stale フォールバック）、`ServiceWorkerClient` を最初のサンドボックス WebView で参照カウント付きで登録し最後の破棄で `setServiceWorkerClient(null)` 解除（`/game-loader/sw.js`、スコープ `https://flaxia.app/game-loader/`、ローカルキャッシュ再生 `game-shell.html` / `mode: cache`、WVFS フォールバック `mode: wvfs`）、ヘッダは自前生成のみ（厳格 / 緩和 CSP、上流ヘッダはコピーしない）、`/api/*` は `flaxia.app` へそのまま、読み込み前 / 破棄時の `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否・Crowd バックグラウンド無効時のみ表示中 `acceptCookie(false)`、ルーム作成 / 参加 / 退室、socket-ticket、WS（ping 20 秒 / read 0 / URL 許可リスト / `?ticket` / `token` 除去 / 非ログ）、リレー専用（`MULTIPLAYER_P2P_STATE {state:"disconnected"}` 1 回、`signal` 無視、`peer_data` `{v:1,id,data}` 重複排除）、120 秒 `request_state`、重複 CONNECT 無視、世代 / `synchronized` ガード、`dispose()` 子ジョブキャンセル、エラーコード日本語メッセージ。テスト `MultiplayerModelsTest` / `MultiplayerProtocolTest` / `MultiplayerSessionTest` / `GameLoaderProxyTest`）。
- 完了: ゲーム称号作成 / 獲得・スコア送信・プレイヤー ID 応答（`GameTitleRequest` / `createGameTitle` / `awardGameTitle`（`POST /api/titles/game` / `/award`、ゲーム作者 / ログイン中プレイヤー、ゲームスコープのみ、プラットフォーム既存称号は対象外）、`GamePlayerScreen` の `CREATE_TITLE` / `AWARD_TITLE` → `TITLE_CREATED` / `TITLE_AWARDED` / `TITLE_ERROR`（サーバー `code` 正規表現優先 → HTTP ステータス / `NETWORK` マッピング）、`POST_SCORE` → `SCORE_SUBMITTED` / 失敗 Toast、`REQUEST_IDENTITY` → `PLAYER_IDENTITY`（装備称号含む）、`ApiException.errorCode` が JSON `code` 優先 / `message` は `error`。上流整合バッチで `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` を追加。テスト `GameTitleModelsTest`）。
- 完了: 予約投稿編集（`PostRepository.rescheduleScheduledPost` のクライアント側削除 + 再作成、開始時 / commit 前 / 旧削除前の `isStillScheduled` 再確認、新規作成後のロールバック + 409 `old_not_scheduled`、旧削除 404 許容、添付ダウンロード後の `MediaTypes.sniffContentType`（フォールバック `contentTypeForKey`）再アップロード、一時ファイル削除、`EditScheduledDialog` / `ScheduledViewModel` の `old_not_scheduled` → 「予約投稿は既に公開または削除されています」、`MediaTypesTest` / `ScheduledRescheduleModelsTest`）。
- 統合: `AppContainer` の `AuthRepository(authManager, api)` / `VaultManager(vaultRepository, recommendationRepository, authRepository)` / `MultiplayerRepository(api, authManager)`、`FlaxiaNavHost` の `ScheduledViewModel` factory、権限 / 依存追加なし、ドキュメント / README / AGENTS / PLAN / PARALLEL を M8 最終状態へ更新、スクリーンショット 11 ファイル維持（追加変更なし）。
- 検証: JVM 単体テスト群、デバッグ / リリースビルド、Lint を確認済み（テスト件数は変動するため明記しない）。エミュレータでサンドボックスのトップレベル origin `flaxia.app`、プロキシ 200 と byte-identical SDK、Service Worker 登録 / アクティブ化、キャッシュ再生と WVFS フォールバックの両方でプレイ可能、`adb logcat -d -b crash` 空を確認済み。ログイン済み実機での Vault 有効化 / ローテーション / 解除、ネイティブマルチプレイ、称号作成 / 獲得、スコア送信、予約投稿編集は未検証。

### 上流整合・運用整備バッチ（M8 後・実装完了）

- 完了: CI / Dependabot / 任意リリース署名（`.github/workflows/android.yml`、`.github/dependabot.yml`、`app/build.gradle.kts` の `RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`（環境変数または Gradle プロジェクトプロパティ、未設定時 unsigned フォールバック）、秘密情報はコミットしない）。
- 完了: ログアウト / アカウント切替クリーンアップ（`AppContainer.clearAccountScopedState()`、`CrowdBackgroundController.stopForAccountChange`、`util/WebViewStorageCleanup.kt` の `clearWebViewStorage`（メインスレッドで `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`、`WebViewDatabase.clearFormData`）、既存 Vault ロック / Coil キャッシュクリア。WebView HTTP キャッシュは明示的にクリアしない）。
- 完了: ゲームブリッジ上流整合（`REQUEST_FULLSCREEN` → `FULLSCREEN_GRANTED`、`REQUEST_FRESH` → `PostRepository.toggleFresh` で `FRESH_GRANTED` / `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` → 未ログイン時ログイン案内 / ログイン中 200 文字切り詰めプリフィルの投稿ダイアログ（`createPost`、失敗時維持、キャンセル非投稿、ゲームへ応答なし・GamePlayer 内に留まる）、`arcade_compose_*` / `arcade_fresh_*`）。
- 完了: アクセシビリティ / 文字列整理（重複 `contentDescription` の `null` 化、クリック可能な行 / カード / 通知 / ユーザー / ピッカー / 設定行への `Role.Button`、Crowd スイッチの `contentDescription`、`NotificationsScreen` 文言の `strings_notifications.xml` 移動（`notification_extra_count_format` / `poll_ended`）、`ProfileScreen` 凍結通知の `profile_frozen_notice` 移動。ViewModel / `ScheduledTime` の純粋メッセージは低優先度で維持）。
- 完了: ゲームバージョン / タグ API（`GameVersion` / `GameVersionsResponse`、`PostApi.getPostVersions`、`GET /api/posts/:id/versions`、`GamePlayerScreen` のバージョンボタン / ダイアログ / `?post=<id>` または `?v=<versionId>` 再読み込み / SWF 非表示 / エラー無視 / プロキシ `?v=` 保持。`TrendingTag` / `SuggestedTag` / `TrendingTagsResponse` / `TagSuggestionsResponse`、`SearchApi` / `SearchRepository` の `getTrendingTags(recent_count)` / `getTagSuggestions(q, limit)`、UI/API 刷新バッチで検索 3 タブ化（タグ専用タブ / `search_tab_tags` 撤去）、トレンドパネルは投稿タブへ移動、`@` ユーザー / `#` タグの 280ms デバウンスサジェストチップ（タップで `#tag` 検索 / ユーザータブ検索）、`#tag` 単一トークンのタグ投稿モード、`@name` ユーザータブ切替、`GET /api/users/suggest`、検索履歴（`flaxia_search_prefs`）、エラー非ブロッキング）。
- 完了: 動画コメント / メディアアンカー（`Post.media_anchor` / `MediaAnchor` / `MediaComment` / `MediaCommentsResponse`、`ReplyCommitRequest.media` 任意（null で省略）、`PostApi.getMediaComments` / `PostRepository.getMediaComments`（公開、`authedCall` なし）、`PostRepository.createReply(..., media)`（`authedCall` 内）、`util/MediaAnchorFormat.kt`（3 時間 / 100 文字 / 位置 3 種 / 色 9 色、`formatMediaTime` / `parseMediaTime` / `isVideoAttachmentKey`）、`ThreadViewModel` のリポジトリ経由のみ・`FlaxiaApi` 直接呼び出し / 手動ログアウトなし、Thread UI の「動画コメント」パネル（トップバー切替 / 戻る、複数動画チップ、最新 500 件 + 更新、読み込み / エラー / 空、時間 / 位置 / 色 / ユーザー名 / 相対時刻 / 自分）+ アンカー付き返信コンポーザー（本文 1–100 文字、位置、色、ログイン / エラー処理）、`PostCard` の `▶ m:ss` バッジ + インライン動画 `VideoEmbed`（プラットフォーム `VideoView`、初期再生なし、再生位置 ±2000ms の静的コメントオーバーレイ、250ms ポーリング、最新 500 件）と `AudioEmbed`（`MediaPlayer`）、手動 timestamp / 履歴ページング UI なし / ExoPlayer 不使用）。
- 完了: スコープ / 制約の明記（**Theia は別アプリ分離予定**、Flaxia Pulse は Vault ローテーション用のセッション鍵インベントリ参照のみでチャット / プレビュー UI なし。**FCM は未実装を維持**（WorkManager 15 分間隔ポーリング、このバッチで変更なし）。**オフラインでのゲームダウンロードは未実装**。ログアウト時の WebView HTTP キャッシュは明示的にクリアしない）。
- 追加テスト: `data/api/UpstreamAlignmentModelsTest.kt`（11 テスト: `GameVersion` / `TrendingTag` / `SuggestedTag` / `Post.media_anchor` / `MediaComment` / `ReplyCommitRequest.media` のパース / シリアライズ）、`util/MediaAnchorFormatTest.kt`（6 テスト）、`util/GameLoaderProxyTest.kt` の `?v=` クエリ保持ケース（12 テスト）。全体で 41 スイート / 255 テスト（件数は変動するためドキュメントでは固定しない）。
- 検証: `./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug` 成功、`git diff --check`、エミュレータでタイムライン / アーケード画像（Coil / OkHttp）、設定タブの課金行、検索（3 タブ / トレンド / 候補 / `#tag` モード / 履歴）の実 API 表示、`adb logcat -d -b crash` 空を確認。ログイン済み実機での動画コメント投稿 / バージョン切替 / ブリッジ Fresh・コンポーズ / ログアウトクリーンアップの一部は未検証（別途スモーク）。CI ワークフローの GitHub 上での実行は未確認（ローカルで同等コマンドを検証）。

### 最適化（M8 後・実装完了）

- 完了: Crowd バックグラウンドの最小ブートストラップ（`crowd/CrowdMinimalBootstrap.kt`）。背景 WebView は `https://flaxia.app/?crowd_bg=minimal` を読み込み、`shouldInterceptRequest` が `request.isForMainFrame` かつリテラル GET / `https` / host `flaxia.app` / 既定ポート（-1 / 443）/ パス `/` / クエリ完全一致 `crowd_bg=minimal` のときだけ in-app の最小 HTML を返す。ピン留めした公式 `/crowd/v0.11.7-0/index.js`（`@flaxia/node` 0.11.7）を dynamic import し、`await initFlaxiaNodeConsent()` → `setFlaxiaNodeHostManagedConsent(true)` → `initFlaxiaNode(config)` を実行（保存済み同意 `granted` で自動起動、未設定 / 拒否は待機してバナーなし）。config は orchestrator `https://crowd.flaxia.app`、siteId `flaxia`、capabilities 6 種、Theia adapter pins 8 件（URL / SHA-256 / `maxBytes = 80_767_200` / revision）、host-managed consent no-op、`fileSourceOrigins` / `ccRangeOrigins = [window.location.origin]`。失敗時は `location.replace('https://flaxia.app/')` で通常 SPA へフォールバック（エントリ / フォールバックリテラルは `escapeJsonForInlineScript` でエスケープし、`console.error` は例外 / URL 詳細を含まない静的安全メッセージのみ）。レスポンスは `text/html; charset=utf-8` / `no-store` / `nosniff` / 厳格 CSP（インライン module script は SHA-256 ハッシュ、`connect-src` は orchestrator + Hugging Face / CDN）。背景 WebView では `flaxia.app` / `*.flaxia.app` の画像 / フォント / メディアを 204 で遮断（`/crowd/*` / `/api/*` は対象外、外部ホストは通過）し、`mediaPlaybackRequiresUserGesture = true`。テスト `CrowdMinimalBootstrapTest`。
- 完了: 画像 / ネットワーク最適化（`FlaxiaPulseApp.kt`）。`AppContainer.httpClient` を公開し `ConnectionPool(8, 5, TimeUnit.MINUTES)` を設定（認証 API 応答用の HTTP ディスクキャッシュなし）。`FlaxiaPulseApp` が Coil 3 の `SingletonImageLoader.Factory` を実装し、メモリキャッシュ（RAM の 20%）、ディスクキャッシュ（`cacheDir/image_cache`、100MB）、共有 `httpClient` の `OkHttpNetworkFetcherFactory(callFactory = { client })` を設定（`container` 未初期化時は connect 15 秒 / read 30 秒 / write 30 秒の素の `OkHttpClient` にフォールバック）。`AppContainer` は `LoggedOut` / ユーザー名変更時に Vault ロックと併せて `clearImageCaches()`（`Dispatchers.IO` で `SingletonImageLoader.get(appContext)` のメモリ / ディスクキャッシュをクリア）を呼ぶ。`CookieStore.saveFromResponse` は `isAllowedCookieHost` により `flaxia.app` / `*.flaxia.app`（大文字小文字無視）のホストのみ Cookie を保存し、外部ホスト（Coil のリンクプレビュー画像等）が Cookie を書き込めない（`CookieStoreDomainTest`）。`PostCard` / `PostExtras` / `Common` は既存のサイズ指定・`hashtagAnnotatedString` の `remember` で追加変更なし。
- 完了: Compose micro-optimizations（`ScheduledScreen`: 整形済み予約日時・添付ラベルの `remember`、`TimelineScreen`: `ComposerSheet` の整形済み予約日時の `remember`、`ProfileScreen`: ヘッダー画像 URL・凍結通知文字列の `remember`、`ArcadeScreen`: 終端バッジ条件の `derivedStateOf`（pager / games / hasMore）と `typeLabel` の `remember`）。Search / Saved / Thread は既存の安定 `key` と均質なリストのため追加変更なし。
- ドキュメント: README / AGENTS / PLAN / PARALLEL を Crowd 最小ブートストラップ（`CrowdMinimalBootstrap.kt` / `CrowdMinimalBootstrapTest`、ピン留め同期リスク、背景リソース遮断、フォールバック）と画像 / ネットワーク / Compose 最適化へ更新。

### UI/API 刷新バッチ（M8 後・実装完了・未コミット）

- 完了: 共有 / 引用投稿（`PostCard` 6 等分アクション行・区切り線撤去、内部共有ダイアログ + `Intent.ACTION_SEND`、`PostShare`（`postUrl` / `arcadeUrl` / `generateShareText`）、`QuotePostDialog`、`CreatePostRequest` / `CommitPostRequest` / `PostApi.createPost` / `commit` / `PostRepository.createPost` / `createScheduledPost` / `commitPost` の `quotedPostId`（camelCase、null 省略）、`rescheduleScheduledPost` の `quotedPostId` 引き継ぎ）。
- 完了: メディアビューア / インライン動画・音声 / ドキュメント（`ui/components/MediaViewer.kt`、`ui/components/VideoEmbed.kt`（`VideoEmbed` + `AudioEmbed`）、複数画像横 `LazyRow` カルーセル + `1/N`、`PostCard` のリンクプレビュー全幅カード刷新、コンパクトなリアクションチップ、`drawable/ic_share.xml` / `ic_quote.xml` / `ic_play.xml` / `ic_pause.xml` / `ic_document.xml`）。
- 完了: 件数表記 / 引っ張って更新統一（`util/CountFormat.kt` の `formatCount` を投稿 / リアクション / アンケート / プロフィール / 通知 / アーケードへ適用、各画面のトップバー更新ボタン / アイコン / 手動 progress を撤去し `PullToRefreshBox` に統一、Arcade は 1 ページ目のみ best-effort、`GamePlayerScreen` の再読み込み UI は不変、`ThreadUiState.isRefreshing` / `VideoCommentsUiState.isRefreshing` と `refresh()` / `refreshVideoComments()`）。
- 完了: タイムライン刷新（フィード先頭コンポーザー導線バー + スクロール FAB（タブごとの `LazyListState`）、`TextFieldValue` コンポーザーモーダル、`@` / `#` 候補 250ms デバウンス（`UserRepository.getUserSuggestions` / `SearchRepository.suggestTags`、`ComposerText` の `CompletionToken` / `applyCompletion`）、全タブ `PullToRefreshBox`、drafts 同期、既存の上限 / 予約投稿 / 下書き維持）。
- 完了: 検索 3 タブ + 候補 + 履歴（タグ専用タブ / `search_tab_tags` 撤去、投稿タブにトレンドタブ移設、`#tag` 単一トークンは `getTagPosts` + `#tag` ヘッダー + cursor、`#` のみは入力促し、空白を含む `#` は通常検索、280ms デバウンスの `@` / `#` 候補（`SearchRepository.suggestUsers` / `suggestTags`）、タップでユーザーは Users タブ検索 / タグは `#tag` Posts 検索、`@name` 送信はユーザータブ切替 + `@` 除去、`RecentSearchesStore`（専用 `flaxia_search_prefs` / `recent_searches`、最大 10 件、個別削除 / 確認付き全削除 / タップ復元）、`PullToRefreshBox`）。
- 完了: プロフィール / フォロー一覧（176dp カバー + 96dp アバター / 102dp リング、横 3 列統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、タップ可能）、`PullToRefreshBox`、`ProfileFollowListSheet`（`ui/profile/FollowListSheet.kt`、`ModalBottomSheet`、フォロー中 / フォロワー、ページネーション、行内 follow / unfollow + pending / error、自分 / 未ログイン処理、行タップで `onOpenProfile(username)`）、`ProfileViewModel` の `ProfileFollowListKind` / `isRefreshing` / `followList*` 状態と `refresh` / `openFollowList` / `refreshFollowList` / `closeFollowList` / `loadMoreFollowList` / `toggleFollowInList`（コンストラクタ / factory 不変）、`ProfileScreen(onOpenProfile: (String) -> Unit = {})` を `FlaxiaNavHost.kt` で `ProfileRoutes` / `PostCard.onProfileClick` に接続）。
- 完了: 設定画面のグループ化刷新（`ui/settings/SettingsComponents.kt`、統一カード / 枠線 / アクセントバー見出し / `SettingsRow` / `ActionRow` / `ToggleRow` / アイコンバッジ / ステータスピル / ローディング / ヒント、順序 アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報、ログイン済みグラデーションヘッダー / 未ログインログインカード、インラインテーマ、通知権限状態、Vault 状態ピル（未有効 / ロック中 / 解除済み）、スタンプ件数、Crowd 説明 + 状態、コンパクトアプリ情報、既存機能 / ダイアログ / リンク維持）。
- 完了: ソーシャル API（`UserListPage(users, nextCursor, hasMore)` snake_case `next_cursor` / `has_more`、`UserSuggestionsResponse`、`UserApi.getFollowers` / `getFollowing`（`limit` 1..50） / `getUserSuggestions`（1..20）、`UserRepository.getFollowers` / `getFollowing` / `getUserSuggestions`、`SearchRepository.suggestUsers`。公開の任意認証 GET で `authedCall` を通さない）。追加テスト: `CountFormatTest` / `ComposerTextTest` / `RecentSearchesTest` / `UserSocialModelsTest`（テスト件数は固定しない）。
- ドキュメント: README / AGENTS / PLAN / PARALLEL を UI/API 刷新バッチへ更新。`docs/screenshots/` の 11 ファイルは未更新。
- 検証（同バッチ）: 未ログイン AVD でタイムライン導線バー + スクロール FAB、6 アクション / 区切り線なし / 画像、共有ダイアログ、`MediaViewer` 開閉、検索 3 タブ / トレンド / `#` / `@` 候補 / `#tag` モード / `@name` ユーザータブ切替 / 履歴、プロフィール統計カード + アクセシビリティ、フォロー一覧シート → プロフィール遷移（`1.2k` 表記）、設定グループ表示 + テーマ保持、アーケード `formatCount` を確認。ログイン限定のコンポーザーモーダル候補 / 引用投稿送信 / フォロー一覧トグルは再検証未実施。既知の未ログイン時ナビゲーション挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings に戻る）は未修正。クラッシュログ（`adb logcat -d -b crash`）0 件。ログイン済み実機での Vault / 予約投稿 / おすすめランキング / ネイティブマルチプレイ / 称号・スコア / 動画コメント投稿は未検証のまま。

## 15. リスクと対応

| リスク | 影響 | 対応 |
|---|---|---|
| インライン動画 / メディア表示の制約（`VideoEmbed` はプラットフォーム `VideoView`、ExoPlayer 不使用、自動再生 / 先頭フレームシーク不可、コメントは静的積み重ね / 250ms ポーリング / 最新 500 件、`AudioEmbed` は `MediaPlayer` で自動再生なし、スクリーンショット / バッテリー / ライフサイクル破棄漏れ） | 再生体験の制約、メモリ / 音声リーク | `VideoEmbed` / `AudioEmbed` は初期再生せずユーザー操作で再生、ライフサイクル paused と破棄時 `stopPlayback` / `release` を徹底、エラー UI を表示。`MediaViewer` は全画面 `HorizontalPager` + ピンチ / パン / ダブルタップズームのみ。制約を README / AGENTS / 本計画に明記する。 |
| 上流の認証 API 変更（`auth.flaxia.app` の URL / パラメータ変更、410 `authentication_moved` の再発） | ログイン不能 | 旧 SRP へフォールバックせず、PKCE フローを単一経路として維持する。410 は専用エラーで表示し、上流 `docs/auth-redirect.md` / `docs/auth-authority-transition.md` の変更を追う。認可 URL の組み立てを `data/auth/AuthManager.kt` / `Pkce.kt` に集約する。 |
| レート制限（429）・一時的な 503 | 操作失敗、ポーリング過多 | ページサイズ 20、通知は 60 秒間隔、トグル連打を抑止する。429 時は待機メッセージを表示する。書き込みキューは持たず、ユーザーによる再試行に委ねる。 |
| 投稿 / 返信の文字数制限（200 文字）の解釈違い | 400 エラー、入力不能 | `util/PostText.kt` でサーバーと同じ UTF-16 コード単位（`String.length`）で 1–200 文字を検証し、カウンターを表示する。境界値の単体テストを用意する。 |
| メディア URL の誤生成・壊れた画像 | 画像が表示されない | `util/MediaUrls.kt` に URL 生成を集約し、単体テストで `avatar_key == null`、添付 kind ごとのパス、`resolveUrl`（スタンプ等）を検証する。Coil のエラープレースホルダーを表示する。 |
| API 仕様のドリフト（フィールド追加・欠損・型変更） | クラッシュ | `ignoreUnknownKeys = true`、`explicitNulls = false`、デフォルト値、`coerceInputValues` を利用し、パースのフィクスチャテストをローカルで回す。 |
| アップロード上限の不一致・大きなファイル / タイムアウト | アップロード失敗、OOM | Flaxia+ 判定を `UploadLimits.forUser` に集約し、Free 4 / 25MB / 50MB、Plus 32 / 128MB / 256MB をテストで固定する。25MB 超は 16MB チャンク（最大 8）+ finalize。読み込みは `BoundedRead`、ファイルは順次処理、`IOException` / 5xx は最大 3 回リトライ、4xx は即時失敗。プレサインドストレージ PUT の 401 は `authedCall` を通さずセッションを守る。 |
| ストレージ 401 による誤ログアウト | セッション消失 | `uploadBinary` / `uploadPart` / `finalizeChunkedUpload` を `authedCall` でラップしない。 |
| レガシー SWF の CSP / unpkg 依存 / Ruffle 初期化 | SWF が遊べない | main-frame のみ CSP ヘッダを除去し、Ruffle を `preferredRenderer: 'webgl'` に固定（wgpu-webgl のシェーダ uniform 問題回避）。unpkg が利用できない場合は動作しない旨を制約として明記する。QWOP で検証済み。 |
| レガシー HTML 投稿の上流 404 | サンドボックスでゲームが表示されない | クライアント側では修正不能。サンドボックスのエラーピル / エラーオーバーレイで再試行・外部ブラウザを提供し、制約として明記する。 |
| ゲームプレイヤー WebView の安全性 | 任意 URL の読み込み、プライベート投稿の露出、ファイルアクセス、ブリッジ悪用 | ゲームプレイヤーは公開ゲーム投稿の `postId` のみを SWF / サンドボックス URL に渡す。`flaxia.app` / `sandbox.flaxia.app` / `*.flaxia.app` 以外は外部ブラウザへ委譲し、非 http(s) をブロック、`allowFileAccess` / `allowContentAccess = false`、破棄時に WebView を解放する。ブリッジはページごとのトークンを定数時間比較し 256k 文字超の payload を拒否、`origin === 'null'` + iframe source 一致 + 許可タイプのみ転送、ゲームローダー / SDK プロキシは `https://flaxia.app` 既定ポートへのリテラル GET の `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` のみを Cookie なし（リダイレクト無効）で `sandbox.flaxia.app` から取得し SDK を無改変で返し（最大 5 回デコード検証でトラバーサル拒否、16MB 上限、失敗は合成 502、ヘッダは自前生成のみで上流 CSP / X-Frame-Options / Set-Cookie はコピーしない、厳格 / 緩和 CSP、キャッシュ 64 件・64MB、Service Worker は参照カウントで登録 / 解除）、セッション Cookie は同期せず読み込み前 / 破棄時に `session` 失効 + 全 Cookie 削除 + flush・サードパーティ Cookie 拒否（Crowd バックグラウンド無効時のみ `acceptCookie(false)`）を行う。 |
| WebView へのセッション同期（Crowd 同意シートのみ） | Cookie の残留・漏えい | 同期先を `flaxia.app` に限定し、HttpOnly / Secure / Domain を指定して flush。値はログに出さず、画面破棄時に `Max-Age=0` で削除 + flush し、WebView を破棄する。ゲームプレイヤー（サンドボックス / SWF）はセッション Cookie を同期せず、読み込み前 / 破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` を host-only + Domain で失効させ `CookieManager.removeAllCookies` + flush で全 Cookie を削除、`setAcceptThirdPartyCookies(this, false)`、Crowd バックグラウンド無効時のみ表示中 `setAcceptCookie(false)`（破棄時に復元、有効時は Crowd 認証のためグローバル無効化しない）。 |
| Flaxia Crowd の FGS / バッテリー / 発熱 / ポリシー | 端末負荷、Play ポリシー審査、実行失敗、上流追従漏れ | オプトイン + 公式設定ページでの同意 + 開示文（数百MB〜1GB以上のダウンロード、通信・メモリ・バッテリー・発熱）を必須にする。`specialUse` プロパティを宣言し、常駐通知に停止アクションを付ける。トグル OFF / 通知の停止 / `onRenderProcessGone` で確実に停止する。背景 WebView は最小ブートストラップ（`crowd_bg=minimal` 完全一致 + `request.isForMainFrame` の fail-closed 判定 + 厳格 CSP + インライン script SHA-256 ハッシュディレクティブ + エスケープ済みリテラル + 静的安全メッセージのみの `console.error` + 背景リソース 204 遮断）でフル SPA を避け、`@flaxia/node` 0.11.7 のピン留め値（エントリ / orchestrator / siteId / capabilities / Theia adapter pins 8 件）は上流 Crowd 更新時に手動同期し、検証テストで固定する。import / 初期化失敗時は `https://flaxia.app/` の通常 SPA へフォールバックするため同期漏れでサービスが完全に停止しない（省電力効果は失われる）。公式設定がログイン必須な点、実機での本格ノード未検証、OS / Play ポリシーの影響を制約として明記する。 |
| マルチプレイのサンドボックス SDK / WS / WebRTC の制約 | サンドボックス側のブリッジ仕様変更で動作しない、WS 接続失敗、通信量 | ゲームブリッジ（`FlaxiaAndroidGame.send(token, json)` + `GAME_BRIDGE_JS` + `__flaxiaDispatchToGame`、origin / iframe source / トークン / 256k 上限）からネイティブ WebSocket（`wss://flaxia.app` + `wsUrl` + `?ticket=...`、Cookie なし、URL 許可リスト、非ログ）へ接続し、ルーム作成 / 参加 / 退室・socket-ticket・scores を REST（`authedCall`、`getScores` 公開）で処理する。リレー専用（WebRTC P2P なし、`MULTIPLAYER_P2P_STATE` は `disconnected`、`signal` 無視、`peer_data` 重複排除エンベロープ + 64KB 上限）、120 秒 `request_state`、重複 CONNECT 無視、世代 / `synchronized` ガード、切断 / 破棄でソケットクローズ + 子ジョブキャンセル + best-effort leave。ゲームローダー / SDK プロキシは `https://flaxia.app` 既定ポートへのリテラル GET のみを対象に `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を `sandbox.flaxia.app` から Cookie なし（リダイレクト無効、16MB 上限、失敗は合成 502、ヘッダは自前生成のみ）で取得し SDK は無改変で返す（イン・メモリキャッシュ最大 64 件 AND 合計 64MB、HTML 5 分 / 静的・SDK 30 分 TTL、static/SDK のみ stale フォールバック、Service Worker は参照カウントで登録 / 解除によるローカルキャッシュ再生と WVFS フォールバック）。インライン埋め込み SDK / バンドル SDK / `flaxia.app` を含む `allowedOrigins` のゲームは公式 Web 同様に動作し、`flaxia.app` を含まない `allowedOrigins` のみ未対応（公式 Web でも動作しない）。未対応エントリを含む ZIP や `<script type="module">` は WVFS フォールバック（上流の挙動）。専用画面 / ルートは持たない。 |
| Vault 暗号 / 鍵管理の不具合・秘密情報漏えい | 下書きが復号不能、鍵・パスワード漏えい、ロック解除不能 | Web 互換の PBKDF2-HMAC-SHA256 / AES-GCM-128 / AAD コンテキスト / ワイヤー形式をテストで固定する。VK はメモリのみで `fill(0)` ゼロ化し、パスワード / フレーズ / 平文 / SRP 証明をログ・UI に出さず、送信直後 / 破棄時に秘密入力をクリア、コピーしたリカバリーフレーズのクリップボードは閉じる / 再生成 / 送信 / 破棄時にベストエフォートで消去する。有効化（24 語 BIP-39 + SRP-6a + `POST /api/vault/keys`）とエンベロープローテーション（Theia セッションインベントリ + `PUT /api/vault/keys`、`vk_version` +1）は実装済み。`POST/PUT /api/vault/keys` は `authedCall` を通さず誤パスワード 401 でセッションを破棄せず `WRONG_PASSWORD`、409 は `KEY_CHANGED` + 再ロック、削除 404 は無視。成功後の鍵世代不一致は `refreshStatus()` + `LOCKED`「サーバー側で Vault が更新されました。もう一度ロック解除してください」。VK 自体のデバイス失効ローテーション・デバイス鍵 / QR ペアリングはセキュリティ / 制約として明記する（公式 Web 設定のみ）。 |
| おすすめのサーバー / Vault 状態依存 | クライアントランキングが使えない、フィードが空になる、プロファイル漏えい | ログイン中 + Vault 解除 + 推薦プロファイルありのときだけ `client_rank=1&include_vectors=1` を使用し、プロファイル欠損 / 失効時は `profile-sources` から再構築（Vault 解除中のみ）。API エラー / プロファイルなしはサーバー順フィードへフォールバックし、バッチキュー / 重複排除 / 世代ガードで古い応答を破棄する。プロファイルベクトルは端末外へ送らない。 |
| 予約投稿の日時解釈違い / 編集（削除 + 再作成）の競合 | 400 エラー、意図しない即時公開、旧投稿の二重処理 / 新規投稿の孤立 | サーバーと同じ厳格 ISO 8601（明示オフセット）・妥当な暦日・未来・最大 365 日先を `ScheduledTime` で検証し、UTC `.SSSZ` に正規化する。予約投稿作成後はタイムラインを更新せず一覧を導線にする。編集は `rescheduleScheduledPost` が開始時・commit 前・旧削除前に `isStillScheduled` を再確認し、新規作成後に旧投稿が予約でなくなっていれば新規投稿をベストエフォート削除（ロールバック）して 409 `old_not_scheduled`、旧削除の 404 は許容、`ScheduledViewModel` は「予約投稿は既に公開または削除されています」に変換し一覧を再同期する。添付はダウンロード後に `sniffContentType`（フォールバック `contentTypeForKey`）で Content-Type を決め再アップロードし、一時ファイルは finally で削除する。サーバーに編集 / 再スケジュール API はなく `PUT` は 400 であることを制約として明記する。 |
| リンクプレビュー / 通報 / バグ報告 / スタンプの悪用・公開情報 | レート制限、公開 Issue、プライバシー | プレビューは認証必須・30 回/分・キャッシュ・非表示条件あり。通報は自分の投稿不可・DMCA 検証。バグ報告は公開同意 + 公開 Issue の注意書き、スクリーンショットは 5MB 上限 + 公開同意、診断情報はチェック時のみ。スタンプは名前 / MIME / 5MB / 上限 / 409 を検証する。 |
| 称号・表示名色の権限エラー | 非 Plus ユーザー / 非ゲーム作者の操作失敗、既存称号の未対応 | 非 Plus には色選択 UI をロック表示し、403 `plus_required` / `title_not_owned` を日本語メッセージへ変換する。称号は所有済み一覧の ID のみ選択可（それ以外は `onSelectTitle` で拒否）。ゲームブリッジはゲーム作者の `CREATE_TITLE`（`POST /api/titles/game`）とログイン中プレイヤーの `AWARD_TITLE`（`/award`、冪等、ゲームスコープ）を処理し、失敗時は `errorCode`（サーバー `code` 正規表現優先 → HTTP ステータス / `NETWORK` マッピング）で `TITLE_ERROR` を返す。プラットフォーム既存称号のクレーム / 管理者 API / 解放は対象外であることを明記する。 |
| AGPL-3.0 ライセンス | 配布・公開時の義務違反 | リポジトリを公開し、`LICENSE` と著作権表示を維持する。派生配布時は対応するソースを提供する。依存ライブラリのライセンス（Apache-2.0 等）との互換性を確認する。 |
| セッション Cookie の漏えい・ディープリンクの悪用 | アカウント乗っ取り | Cookie はアプリ専用領域に保存しログ出力しない。`allowBackup=false`。ディープリンクは `flaxia://auth/callback` に限定し、state 不一致時は交換しない。接続先を `https://flaxia.app` / `https://auth.flaxia.app` に固定する。 |
| 同時開発によるファイル競合 | ビルド破損、コミット混入 | 機能スライスごとの所有権マップと共有ファイルの統合担当制限を [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) で運用する。サブエージェントは担当パス外を編集せず、`git add -A` を避けてパスを明示して統合担当がコミットする。 |
| バックグラウンド通知の遅延・権限 | 新着通知が最大 15 分遅延、権限拒否で通知されない | WorkManager の 15 分間隔（OS の Doze / スケジュールにより遅延しうる）を前提とし、プッシュ通知ではない旨を明記する。画面表示中は 60 秒ポーリングを併用する。Android 13 以降は設定画面のトグル操作時に `POST_NOTIFICATIONS` を要求し、拒否時は案内を表示する。 |
| Flaxia Mail / Theia / マップ / 翻訳・DM・FCM・WebRTC P2P・VK デバイス失効ローテーション・プラットフォーム称号クレーム・予約投稿 API・オフラインゲームダウンロード・動画コメントの制約 | ユーザー期待との齟齬 | Flaxia Mail（E2EE Vault のパスワード由来 KEK が必要）/ Theia / マップ / 翻訳は別アプリとして分離予定で Flaxia Pulse のスコープ外（未実装）。Theia は Vault ローテーション用のセッション鍵インベントリ参照のみ（チャット / プレビュー UI なし）。DM は上流削除済み。FCM はサーバー登録 `{type:"fcm", endpoint:<token>}` があるため将来追加可能（現状は WorkManager 15 分間隔ポーリングを維持、このバッチで変更なし）。マルチプレイはネイティブ WebSocket（リレー専用、WebRTC P2P なし）を実装済みで専用画面 / ルートは持たない。Vault は有効化 / エンベロープローテーション / ロック解除 / 下書き / 推薦プロファイルを実装済みで、VK 自体のデバイス失効ローテーション・デバイス鍵 / QR ペアリングのみ Flaxia Web 版の設定（アプリ未実装）。予約投稿の編集はクライアント側の削除 + 再作成で実装済みだがサーバーに編集 / 再スケジュール API はない。プラットフォーム既存称号のクレーム / 管理者 API はない。オフラインでのゲームダウンロードは未実装。動画コメントはインライン動画 `VideoEmbed`（プラットフォーム `VideoView`、16:9、ExoPlayer 不使用 / 先頭フレームシークなし、初期再生なし、再生位置 ±2000ms の静的なコメントオーバーレイ・250ms ポーリング・最新 500 件、流れるダンマクではない）と `AudioEmbed`（`MediaPlayer`、自動再生なし）、手動 timestamp コンポーザー、最新 500 件 + 引っ張って更新のみ（履歴ページング UI なし）。ログアウト時の WebView HTTP キャッシュは明示的にクリアしない。これらを README / 本書 / 制約に明記する。 |
| 上流の公開停止・利用規約変更 | アプリ利用不可 | 非公式クライアントである旨と利用者責任を README に明記する。API 変更時は速やかに追従または開発停止を判断する。 |

## 16. 将来拡張

最終拡張（M8）と上流整合・運用整備バッチまでに実装済みの機能（Flaxia+ 上限 / チャンクアップロード、SWF / フォーカスモード、設定タブ / テーマ永続化、Crowd、リンクプレビュー / 通報 / バグ報告 / カスタムスタンプ、称号 / 表示名色 / ヘッダー、Vault 有効化 / エンベロープローテーション / ロック解除 / 暗号化下書き / おすすめクライアントランキング、予約投稿と削除 + 再作成の編集、アーケード縦スワイプフィード、サンドボックス JS ブリッジ + ネイティブ WebSocket マルチプレイ（リレー専用）、ゲーム称号作成 / 獲得 / スコア送信 / ID 応答 / フルスクリーン / Fresh / コンポーズ / ゲームローダー / SDK プロキシ、ゲームバージョン選択、タグのトレンド / サジェスト、動画コメント / メディアアンカー、ログアウト / アカウント切替クリーンアップ、CI / 任意リリース署名）の先に検討する機能:

- **FCM による真のプッシュ通知**: 上流の FCM 登録 API（`{type:"fcm", endpoint:<token>}`）と Firebase Messaging を利用したリアルタイム通知。現状は WorkManager の 15 分間隔ローカル通知ポーリング。
- **Flaxia Mail / Theia / マップ / 翻訳**: 別アプリとして分離予定であり Flaxia Pulse のスコープ外（追加予定はない）。Flaxia Mail は E2EE Vault の解除（パスワード由来の KEK 導出）が必要。Theia は別アプリとして分離予定で、Flaxia Pulse は Vault ローテーション用の Theia セッション鍵インベントリ参照のみを持ち、チャット / プレビュー UI は追加しない。ユーザー判断でスキップし、別アプリ側で検討する。
- **オフラインでのゲームダウンロード**: 現状はオンライン前提（サンドボックスの Service Worker ローカルキャッシュ再生は実行中のゲームローダー向けであり、投稿のオフライン保存 / ダウンロード UI はない）。要望次第で検討する。
- **動画コメント / インラインメディアの拡張**: 現状は `VideoEmbed`（プラットフォーム `VideoView`、初期再生なし、静的コメントオーバーレイ）と `AudioEmbed`（`MediaPlayer`）および手動 timestamp 入力と最新 500 件 + 引っ張って更新のみ。ExoPlayer 導入による自動再生 / 先頭フレームシーク / 再生位置連動の流れるダンマク、履歴ページング UI、既存コメントの編集 / 削除は将来候補（アンカー付き返信としての投稿・表示は実装済み）。
- **WebRTC P2P マルチプレイ**: 現状はネイティブ WebSocket のリレー専用（`/api/multiplayer/*` と `wss://flaxia.app/api/ws/multiplayer` は実装済み、`MULTIPLAYER_P2P_STATE` は `disconnected`、`signal` は無視）。低遅延 P2P 経路は上流のシグナリング対応後に検討する。専用のマルチプレイルート / ロビー UI は持たない方針を維持する。
- **Vault の残機能**: VK 自体のローテーション（デバイス失効経由）、デバイス鍵、QR ペアリングは現状 Flaxia Web 版の設定のみ（アプリの有効化 / エンベロープローテーション / ロック解除 / 下書き / 推薦プロファイルは実装済み）。アプリ対応の要否を別途検討する。
- **予約投稿のネイティブ編集 API**: サーバーに対応エンドポイントが用意された場合、クライアント側の削除 + 再作成（添付再ダウンロード + 再アップロード、旧投稿の再確認 / ロールバック）をネイティブ編集へ置き換える。
- **プラットフォーム既存称号のクレーム / 管理者 API / 実績**: ゲーム投稿のゲーム称号作成 / 獲得（ゲームスコープ、`POST /api/titles/game` / `/award`）は実装済み。プラットフォーム既存称号のクレーム・管理者向け API・実績条件表示は上流対応待ち。`language` / `ng_words` の編集は対象外。
- **複数選択アンケート / その他**: 複数選択アンケートは未実装（現状は単一選択投票と引用表示のみ）。引用投稿の作成（`quotedPostId`）と共有ダイアログ / システム共有シートは UI/API 刷新バッチで実装済み。複数アカウント、ウィジェット、ExoPlayer によるインライン動画強化、Flaxia Crowd のより省電力なネイティブ実行（現状は最小ブートストラップ + WebView）も将来候補。

## 並列開発戦略

開発速度を上げるため、本プロジェクトはサブエージェントを並列に動かすことを前提に、衝突を構造で防ぐ。詳細な所有権マップ・依頼テンプレート・タスクグラフ例は [PARALLEL_DEVELOPMENT.md](PARALLEL_DEVELOPMENT.md) を参照。

- **ワークストリーム分解**: Core 基盤（`FlaxiaApi.kt` エンジン部 / `Json.kt` / `ApiException.kt` / `data/auth/**` / `AuthCall.kt` / ビルド設定）、Post data（予約投稿含む）/ MediaUploader / Flaxia+ 上限、Vault（暗号 / マネージャ / 下書き / 推薦プロファイル）、Recommendation（おすすめ取得 / 数学）、Scheduled Posts（検証 / UI / ルート）、User data / 称号、Notification / Push、Settings / Auth UI（ProfileEdit 含む・Vault セクション）、Crowd、Extras（リンクプレビュー / 通報 / バグ報告 / スタンプ）、Timeline UI（3 タブ / 下書きパネル / 予約投稿コンポーザー）、Thread UI、Profile UI、Arcade / Player（縦スワイプフィード / SWF / フォーカス）、Native Multiplayer（GamePlayer JS ブリッジ / ネイティブ WebSocket / 称号・スコア・ID）、Search、Saved、Shared UI、Integration、QA / Release に分ける。
- **インターフェース先行**: DTO（`*Models.kt`）、`FlaxiaApi` 拡張関数（`*Api.kt`）、Repository の suspend 関数、feature-local な `*Routes.kt` のルート名・引数、`strings_<feature>.xml` の文字列名を先に確定してから、各スライスを互いに素なパスで並列実装する。
- **共有ファイルは統合担当のみ**: `FlaxiaPulseApp.kt`（`AppContainer`）、`MainActivity.kt`、`ui/navigation/FlaxiaNavHost.kt`、`data/api/FlaxiaApi.kt`（エンジン部）、`gradle/libs.versions.toml`、`app/build.gradle.kts`（任意リリース署名・バージョン上書き含む）、`AndroidManifest.xml`、`proguard-rules.pro`、`ui/theme/**`、`res/values/strings.xml`、`README.md`、`AGENTS.md`、`docs/**`、`.opencode/**`、`.github/**`（CI / リリース / Dependabot）。機能スライスはこれらを編集せず、変更が必要なら統合タスクへ依頼する。
- **タスクグラフによる依存管理**: `taskwrite` で「契約確定 → Core 基盤 → 各機能スライス → 統合（AppContainer / NavHost / strings / Manifest）→ 検証・レビュー・QA」の依存関係を定義し、並列実行可能なタスクを同時に走らせる。ブロック時は理由を記録して統合担当へエスカレーションする。
- **検証とリリース**: スライス単位はコンパイル / テスト、統合後は `./gradlew testDebugUnitTest assembleDebug assembleRelease`（必要に応じて `lintDebug`）とエミュレータスモークで確認する。

### 現在の実装状況

- MVP M0–M3、拡張フェーズ（M5）、第 2 拡張フェーズ（M6）、第 3 拡張（M7）、最終拡張（M8）、上流整合・運用整備バッチ、最適化（Crowd 最小ブートストラップ / 画像・ネットワーク設定 / Compose micro-optimizations）、UI/API 刷新バッチ（共有 / 引用投稿 / メディアビューア / インライン動画・音声 / `CountFormat` / `PullToRefreshBox` 統一 / タイムライン刷新 / 検索 3 タブ・候補・履歴 / プロフィール + フォロー一覧シート / 設定グループ化 / ソーシャル API）は実装済み（UI/API 刷新バッチは未コミット）。JVM 単体テスト群（モデル / 認証 / ユーティリティ / メディア URL / アップロード制御 / Vault 暗号 / Vault 有効化・ローテーション / BIP-39 / SRP / 推薦数学 / 予約投稿 / 予約投稿編集 / メディア種類 / 上流整合モデル / メディアアンカー整形 / Multiplayer / 称号 / ゲームローダー / SDK プロキシ / Crowd 最小ブートストラップ / 件数表記 / コンポーザー補完 / 検索履歴 / ソーシャル・引用モデル等）、デバッグ / リリースビルド（R8 有効、署名未設定時は unsigned APK）、Lint エラー 0 を確認済み。テスト件数は変動するためドキュメントでは固定しない。
- ドキュメント（`README.md`、`docs/PLAN.md`、`AGENTS.md`、`docs/PARALLEL_DEVELOPMENT.md`）と `.opencode/opencode.jsonc` の instructions を最終状態（3 タブ / Vault 有効化・エンベロープローテーション・下書き / 予約投稿と編集 / アーケード刷新 / サンドボックス JS ブリッジ + ネイティブ WebSocket マルチプレイ / ゲーム称号・スコア・ID / ゲームローダー / SDK プロキシ / ゲームバージョン / タグのトレンド・サジェスト / 動画コメント・メディアアンカー + `VideoEmbed` / ログアウト・アカウント切替クリーンアップ / CI・任意リリース署名 / アクセシビリティ / UI/API 刷新バッチ）へ更新済み。T6b ハードニング（ログアウト / ユーザー名変更時の Coil キャッシュクリア + Crowd 停止 + WebView ストレージ削除、フォールバック `OkHttpClient` タイムアウト、`CookieStore.saveFromResponse` の書き込みドメイン限定 + `CookieStoreDomainTest`、Crowd 最小ブートストラップの `isForMainFrame` 必須 / エスケープ済みリテラル / 静的 `console.error`）も反映。
- スクリーンショットは `docs/screenshots/` の 11 ファイル（`timeline-light.png` / `timeline-dark.png`（3 タブ）、`thread-light.png`、`profile-light.png`、`notifications-light.png`、`search-light.png`、`arcade-light.png`（縦スワイプフィード）、`game-light.png`、`game-swf-light.png`、`settings-light.png`、`stamp-picker.png`）を維持（上流整合バッチ / UI/API 刷新バッチで追加変更なし）。旧アカウント画面 / マルチプレイ専用画面のスクリーンショットは削除済み。
- 残タスク: 実機 / エミュレータでの本番アカウントによる認証必須機能のエンドツーエンド確認（ログイン、Vault 有効化 / エンベロープローテーション / 解除（パスワード / リカバリーフレーズ）と下書き、おすすめクライアントランキング、予約投稿の作成 / 公開 / 削除 / 編集（削除 + 再作成）、引用投稿の送信、添付投稿 / チャンクアップロード、編集 / 削除、リアクション / スタンプ、アンケート、保存一覧、プロフィール編集（ヘッダー / 色 / 称号）、プロフィールのフォロー一覧トグル、コンポーザーの `@` / `#` 候補、バグ報告、通知、Crowd 同意シート / FGS、ゲームプレイ（SWF / サンドボックス / ネイティブ WebSocket マルチプレイ / ゲーム称号作成・獲得 / スコア送信 / プレイヤー ID / バージョン切替 / ブリッジ Fresh・コンポーズ）、動画コメント投稿 / `VideoEmbed` 再生、ログアウト / アカウント切替クリーンアップ）、未ログイン時ナビゲーション挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings に戻る）の修正、バージョン `0.1.0` のタグ / リリースノート作成。CI ワークフローの GitHub 上での実行確認も残る（ローカルで同等コマンドは検証済み）。
- 既知の制限: Flaxia Mail / Theia / マップ / 翻訳は別アプリ分離予定でスコープ外（未実装、Flaxia Mail は E2EE Vault のパスワード由来 KEK が必要、Theia は Vault ローテーション用のセッション鍵インベントリ参照のみ）、DM は上流削除済み、FCM は未実装（WorkManager 15 分間隔ポーリングで代替、このバッチで変更なし）、WebRTC P2P マルチプレイは未実装（ネイティブ WebSocket はリレー専用）、Vault の VK 自体のデバイス失効ローテーション / デバイス鍵 / QR ペアリングは未実装（Flaxia Web 版の設定のみ、有効化 / エンベロープローテーション / 解除 / 下書き / 推薦プロファイルは実装済み）、推薦プロファイル再構築は Vault 解除中のみ、予約投稿の編集はクライアント側の削除 + 再作成で実装済みだがサーバーに編集 / 再スケジュール API はない、プラットフォーム既存称号のクレーム / 管理者 API は提供していない（ゲーム称号の作成 / 獲得はゲームブリッジで実装済み）、Crowd はログイン必須 + 実機での本格ノード未検証 + モデルダウンロード大、SWF は unpkg 依存、一部レガシー HTML 投稿は上流 404、リンクプレビューは認証必須 / 最初の URL のみ、バグ報告は公開 Issue になり得る、オフラインでのゲームダウンロードは未実装、動画コメントは `VideoEmbed`（プラットフォーム `VideoView`、ExoPlayer 不使用、初期再生なし、静的コメントオーバーレイ / 250ms ポーリング / 最新 500 件、流れるダンマクではない）と手動 timestamp コンポーザー、最新 500 件 + 引っ張って更新のみ、ログアウト時の WebView HTTP キャッシュは明示的にクリアしない。UI/API 刷新バッチのログイン限定操作（コンポーザー候補 / 引用送信 / フォロー一覧のフォロートグル）は同バッチ後の再検証が未実施。ログイン済み実機での Vault 有効化 / ローテーション / ロック解除、予約投稿、おすすめクライアントランキング、ネイティブマルチプレイ、称号作成 / 獲得、スコア送信、動画コメント投稿は未検証。
