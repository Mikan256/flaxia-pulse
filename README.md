# Flaxia Pulse

Flaxia の公開 REST API を利用する軽量 Android クライアント（Kotlin + Jetpack Compose）。

**ステータス:** MVP・拡張フェーズ・第 2 拡張フェーズ・第 3 拡張フェーズ（M7 以降の最終拡張を含む）に加え、上流整合・運用整備バッチ（CI / 任意リリース署名 / ログアウト・アカウント切替クリーンアップ / ゲームブリッジ上流整合 / ゲームバージョン / タグトレンド・サジェスト / 動画コメント / アクセシビリティ）まで実装済み。さらに UI/API 刷新バッチ（共有・引用投稿、メディアビューア / インライン動画・音声 / ドキュメントカード、検索 3 タブ + ユーザーサジェスト + 検索履歴、プロフィールのフォロー / フォロワー一覧、設定画面のグループ化刷新、各画面の引っ張って更新統一、数値の k / M / B 表記）を作業ツリーに実装済み（未コミット。ログイン済み実機での一部検証は未実施、スクリーンショットは未更新）

## 概要

Flaxia（<https://flaxia.app/>）の公開 REST API を利用し、タイムライン閲覧（おすすめ / フォロー中 / 全体の 3 タブ）、Vault（ロック解除 / 有効化 / エンベロープローテーション）と暗号化下書き、予約投稿（編集 / 再スケジュールは削除 + 再作成）、投稿・返信・リアクション・プロフィール・通知といった基本機能に加え、投稿カードの共有・引用投稿・メディアビューア（画像の全画面ピンチ / ダブルタップズーム + ページング）・インライン動画 / 音声プレイヤー・ドキュメントカード、アーケード / ゲームプレイヤー（レガシー SWF 対応の縦スワイプフィード、ゲームバージョン切替、ゲーム投稿のネイティブ WebSocket マルチプレイ（リレー専用）・ゲーム称号・スコア・ゲーム内 ID / フルスクリーン / Fresh / 投稿コンポーズのブリッジ）、メディア添付（Flaxia+ プラン上限・チャンクアップロード対応）、動画の再生位置付きコメント（動画コメント / メディアアンカー）、投稿の編集・削除、絵文字 / カスタムスタンプリアクション、アンケート、リンクプレビュー、通報、検索（投稿 / ユーザー / ゲームの 3 タブ、トレンドタグ、`@` / `#` 候補、検索履歴）、ブックマーク / Fresh 一覧、プロフィール（フォロー / フォロワー一覧シート、カバー / 統計カード）とプロフィール編集（ヘッダー・表示名色・称号）、バグ報告、カスタムスタンプ管理、設定タブ（グループ化刷新・テーマ永続化・通知・Vault・課金プラン導線）、Flaxia Crowd のオプトイン・バックグラウンド参加を Android ネイティブ UI で提供する軽量クライアントです。Web アプリの全機能を再実装するのではなく、Android らしい操作感と軽量性を優先します。

> **別アプリ分離予定**: Flaxia Mail は Vault E2EE のパスワード由来 KEK が必要なため、このクライアントには含めず、別アプリとして分離予定です（DM は上流で削除済み）。Theia も別アプリとして分離予定であり、Flaxia Pulse では Vault 鍵ローテーションのための Theia セッション鍵インベントリ（`/api/theia/sessions?keys=1`）のみを扱い、Theia のチャット / プレビュー UI は実装しません。マップ / 翻訳も別アプリとして分離予定であり、Flaxia Pulse のスコープ外です。

## 機能一覧

- **ナビゲーション**: ボトムナビ 4 タブ（ホーム / アーケード / 通知 / 設定）
- **タイムライン**: おすすめ / フォロー中 / 全体の 3 タブ（既定はおすすめ）。全体は `GET /api/posts`、フォロー中は `GET /api/posts?following=true`（ログイン必須）、おすすめは `GET /api/posts/recommended`。おすすめはログイン済みかつ Vault ロック解除時、ローカルに保存した 768 次元の推薦プロファイルとサーバーが返す int8 量子化ベクトル / base score を使って端末内でランキング（`util/RecommendationMath.kt`: 正規化コサイン、base score の [0,1] クランプ、personal weight 0.45、MMR λ 0.75、著者ごと最大 2 件、安定タイブレーク）する。プロファイルは Vault の `reco-profile-v1` に暗号化保存し端末外へ出さない（TTL 15 分、欠損 / 失効時は `GET /api/recommendations/profile-sources` から加重平均 → L2 正規化で再構築）。未ログイン / Vault ロック中 / プロファイルなし / API エラー時はクライアントランキングを使わずサーバー順のおすすめフィードへフォールバック。カーソルページネーション、全タブ共通の引っ張って更新（空 / エラー時も `fillParentMaxSize` でスクロール可能）、フィード先頭にスクロールするコンポーザー導線バー（アバター +「いまどうしてる？」ピル）、導線 / ヘッダーが隠れたときだけ表示する + FAB（未ログイン時はログイン導線）、新規投稿モーダル（タイトル / 閉じる、作者アバター・表示名・@ユーザー名、文字数カウンター、`@` ユーザー / `#` タグ候補カード（250ms デバウンス）、添付 / 下書き / 予約投稿 / 保存の整理されたセクション、フッターのキャンセル / 送信）に対応。トップバーの更新ボタンと下書きパネルの更新ボタンは撤去し、引っ張って更新へ統一。トップバーからの検索遷移と予約投稿導線に対応
- **スレッド / 動画コメント**: 投稿詳細と返信一覧の表示、テキスト + 添付 1 件の返信（25MB 超はチャンクアップロード）。動画添付がある投稿では「動画コメント」パネルを開ける（複数動画の切替、最新 500 件の一覧 + 引っ張って更新、時間 / 表示位置 / 色 / ユーザー名 / 相対時刻 / 自分のコメント表示）。コンポーザーで本文 1–100 文字 + 再生位置（`ss` / `m:ss` / `h:mm:ss`、0〜3 時間）+ 表示位置（流れる / 上 / 下）+ 色（デフォルト + 9 色）を指定すると、`media` アンカー付きの返信として送信される（ログイン必須・エラー表示あり）。`Post.media_anchor` がある投稿カードには `▶ m:ss`（位置・色・contentDescription 付き）のアンカーバッジを表示。動画コメントパネルのコンポーザーは手動タイムスタンプ入力のままで、PostCard 側のインライン動画プレビューとは自動連動しない。動画コメントパネルは引っ張って更新に統一（トップバーの更新ボタンは撤去、返信入力バーは固定でパネル / フィードを個別に引っ張って更新。最新 500 件 + 引っ張って更新のみで履歴ページング UI は持たない）
- **認証 / アカウント切替**: 設定タブのアカウントセクションからシステムブラウザ + PKCE（`auth.flaxia.app`）+ ディープリンク（`flaxia://auth/callback`）+ セッション Cookie 交換、新規登録（`mode=register`）、ログアウト。ログアウトまたはログイン中ユーザー名の変更時はアカウントスコープの状態をクリーンアップする（Vault ロック、Crowd バックグラウンド停止 + `background_enabled=false` / `consent_confirmed=false` + 通知 ID 2001 キャンセル、WebView の全 Cookie / DOM ストレージ / フォームデータ削除、Coil のメモリ / ディスク画像キャッシュクリア）
- **Vault / 下書き**: 設定タブの Vault セクションで既存の `/api/vault/keys` エンベロープを使い、パスワードまたはリカバリーフレーズから PBKDF2-HMAC-SHA256 / AES-GCM で Vault をロック解除（メモリ内のみ保持・ロック / ログアウト / ユーザー名変更でゼロ化）。`Disabled` 状態では「Vault を有効化」から 24 語 BIP-39 リカバリーフレーズを生成（埋め込み 2048 語ワードリスト、番号付き表示 / 再生成 / コピー / 保存確認）し、現在の Flaxia パスワードで SRP-6a 再認証（`POST /api/auth/reauth/start` → 証明）と KEK 導出を行って `POST /api/vault/keys` で Vault を作成（`vk_version:1`、VK をメモリ保持・`Unlocked(1)`）。`Unlocked` 状態では「鍵をローテーション（リカバリーフレーズ再生成）」から同じ VK を新しいリカバリーフレーズ + 新 salt で再ラップし、`GET /api/theia/sessions?keys=1` のセッション鍵インベントリを添えて `PUT /api/vault/keys` でエンベロープを更新（`vk_version` を +1、プロファイルキャッシュをクリア）。パスワード・フレーズ・鍵は送信直後・ダイアログ破棄時にクリアし、コピーしたリカバリーフレーズは破棄 / 再生成時にクリップボードからもベストエフォートで消去し、ログ・永続化しない。操作中に鍵世代 / バージョンが一致しなくなった場合は `refreshStatus()` で再同期し、`LOCKED` メッセージで再ロックする。暗号化下書き（`post_draft`、Web 互換 JSON、保存上限 20 件）をコンポーザーから保存・一覧（`TimelineDraftsPanel`）・読み込み・削除できる。アプリからの保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは読み込みを拒否してコンポーザーを開かず、日本語メッセージ（限定公開 / 非公開 / ダイレクト）を表示する（誤って public として投稿しないため。削除 / すべて削除は可能）。VK 自体のローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリングは引き続き公式 Web のみ。
- **投稿**: テキスト投稿（1–200 文字）、画像・音声・動画・ドキュメントの添付。Flaxia+ 判定（`/api/me` の `badge_type == "flaxia_plus"`）に応じて Free は最大 4 件 / 各 25MB / 合計 50MB、Flaxia+ は最大 32 件 / 各 128MB / 合計 256MB。25MB 超のファイルは 16MB パート（最大 8）のチャンクアップロード + finalize を自動実行。コンポーザーから Vault へ下書き保存（テキストのみ、visibility `public` 固定、保存上限 20 件）・読み込み（非 public は拒否）・削除が可能
- **投稿カード / メディア / 共有 / 引用**: 投稿本文とアクション行の間の区切り線を撤去し、アクション行を返信 / Fresh / Reload / Bookmark / 共有 / 引用の 6 等分に統一。共有は内部ダイアログ（投稿リンク `https://flaxia.app/thread/<postId>` の表示・コピー、システム共有シート `ACTION_SEND`、引用投稿への案内）を表示。引用は内部ダイアログ（引用元プレビュー、本文 1–200 文字検証 + カウンター、送信中状態、`PostRepository.createPost(text, quotedPostId = post.id)`、成功 Toast「引用投稿しました」、ログイン / エラー処理、任意の `onQuotePosted`）。画像は 1 枚なら 16:9 全幅、複数なら横スクロールのカルーセル（角丸カード + `1/N` オーバーレイ）で表示し、タップで全画面 `MediaViewer`（HorizontalPager、ピンチ / パン / ダブルタップズーム、閉じる / 戻る、ページ表示）。動画は `VideoEmbed`（AndroidView + プラットフォーム `VideoView`、16:9、初期再生なし、再生オーバーレイ / タップで再生・一時停止、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI、`PostRepository.getMediaComments` をベストエフォート取得し再生位置 ±2 秒のコメントを `danmaku` / `top` / `bottom`・色付きで静的な積み重ね表示、再生中 250ms ポーリング、最新 500 件）。音声は `AudioEmbed`（`MediaPlayer`、自動再生なし、再生 / 一時停止、進捗・時間、エラー、ライフサイクル pause、破棄時 release）。ドキュメントは種類ラベル + `filenameForKey` のファイル名カード（タップ / 外部ブラウザで開く）。リンクプレビューは全幅の枠付きカード（画像 84dp・最大高 168dp・2 行テキスト、サイト名、外部ブラウザ）。リアクションチップはコンパクト化（最小 36dp / 絵文字 14sp / スタンプ 16dp / 件数 labelSmall、ピッカーは 48dp）、引用投稿カード（画像フォールバック付き）とアンケートを表示。アクション / リアクション / アンケート / アーケード / 通知 / プロフィールの件数は `util/CountFormat.kt` で `1.0k` / `1.0M` / `1.0B` 表記（HALF_UP、1000 未満はそのまま、負値は 0）。制限: ExoPlayer は使わずプラットフォーム `VideoView` のため自動再生 / 先頭フレームシークなし、タイムコメントは流れるダンマクではなく静的スタック、共有は内部ダイアログ + システム共有シートのみ
- **予約投稿**: コンポーザーの「予約投稿」チップから Material 3 の日付 / 時刻ピッカー（2 段階）で公開日時を指定。`util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット、妥当な暦日、未来、最大 365 日先）を検証し UTC `.SSSZ` に正規化。テキストのみは `POST /api/posts/commit {text, scheduledAt}`、添付付きは prepare → PUT（チャンク対応）→ commit `{postId, text, attachments, scheduledAt}`。タイムラインの TopAppBar と設定のアカウント行から予約投稿一覧（`scheduled` ルート）を開き、予約中カードの「今すぐ公開」（`POST /api/posts/:id/publish-now`）・削除（確認付き）・編集（「編集」→ `EditScheduledDialog`）が可能。サーバーに予約投稿の編集 / 再スケジュール API はないため（`PUT` は 400）、編集はクライアント側で「新しい予約投稿を作成 → 元の予約投稿を削除」により実現する（開始時 / commit 前 / 削除前に `isStillScheduled` で元投稿が予約中のままか再確認し、競合時は作成済みの新投稿をロールバックして 409 `old_not_scheduled`、元投稿削除の 404 は許容。添付は順序どおりダウンロードして `MediaTypes.sniffContentType` で Content-Type を判定してから再アップロード、一時ファイル / 作業ディレクトリは finally で掃除、テキストは 1–200 文字検証、日時は再検証、失敗時は一覧を再同期）
- **投稿の編集・削除**: 自分の投稿のオーバーフローメニューから本文編集（添付は保持）・削除（確認ダイアログあり）
- **リアクション**: Fresh / Reload / Bookmark のトグルに加え、16 種のプリセット絵文字リアクションチップ + カスタムスタンプの送信（`:name:` キー）・画像表示。ピッカーはプリセット 16 種と取得済みカスタムスタンプ（5 分キャッシュ）を表示
- **アンケート**: 投稿内の投票カード、単一選択での投票・変更（期限前）、結果と進捗バー表示
- **リンクプレビュー**: ログイン中かつ通常サイズの投稿カードで、本文の最初の http(s) URL のプレビューカード（タイトル・説明・画像・サイト名）を表示。タップで外部ブラウザ。読み込み中 / 失敗 / 未ログイン / コンパクト表示では非表示
- **通報**: ログイン中かつ自分の投稿以外のオーバーフローメニューから通報（11 カテゴリ、著作権侵害は DMCA 入力付き）
- **検索**: 投稿 / ユーザー / ゲームの 3 タブ検索（`/api/search/v2`、タグ専用タブは撤去）。投稿タブではクエリが空のときにトレンドタグパネル（`GET /api/tags/trending`、読み込み / エラー再試行 / 空、投稿数・割合付き）を表示し、タップで `#tag` 検索。`#tag` の単一トークンはタグ投稿 API（`GET /api/tags/:tag/posts`、`nextCursor` ページネーション、`#tag` ヘッダー）を使い、`#` のみは入力を促し、空白を含む `#` は通常検索。入力中の `@` はユーザー候補（`GET /api/users/suggest`）、`#` はタグ候補（`GET /api/tags/suggest`）を 280ms デバウンスでチップ表示し、タップでユーザーは `@` なしユーザー名 + ユーザータブ検索、タグは `#tag` + 投稿タグ検索。検索実行時の `@name` はユーザータブへ切り替えて `@` を除去し、明示的なタブ選択は尊重する。検索履歴は `RecentSearchesStore`（`flaxia_search_prefs`、最大 10 件、新しい順、完全一致重複排除）としてクエリ空時に検索バー下へ表示し、個別 × 削除 / 確認付き全削除 / タップで `#`・`@` を尊重して復元。結果は `PullToRefreshBox` で引っ張って更新（現在のタブ / タグ / トレンド / 空状態）。取得エラーはパネル内に表示して他の操作を妨げない
- **ブックマーク / Fresh 一覧**: 設定画面のログイン済みプロフィールカードから遷移する保存済み投稿一覧（2 タブ、カーソルページネーション）
- **アーケード / ゲームプレイヤー**: 本家風の全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。全画面サムネイル + グラデーションスクリム、中央のプレイボタン / ページタップで `GamePlayerScreen` へ、右側のフローティングアクションレールから Fresh（rose アクティブ / 件数 `formatCount`）・コメント（スレッド / 件数 `formatCount`）・Bookmark（アクティブ / 件数 `formatCount`）・共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザで開く。共有アイコンの重複 contentDescription は除去）、左下にタイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前の先読みページネーション、読み込み中 / 終端表示、1 ページ目のみの `PullToRefreshBox`（best-effort。トップバーの更新ボタンと手動 `LinearProgressIndicator` は撤去）、Snackbar、空 / エラー / 読み込み表示（空 / エラーはスクロール可能な `PullToRefreshBox`）。ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset` で取得し、実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。ゲーム投稿カードからの「ゲームをプレイ」導線もある。レガシー SWF（`swfKey` が `swf/` で始まる投稿）は `https://flaxia.app/api/ogp-player/<postId>` の Ruffle プレイヤーを WebView で表示し、CSP を main-frame のみ除去して WebGL で動作。zip / HTML / wvfs は公式オリジン `https://flaxia.app/game-loader/player?post=<postId>` を表示し、ローダー UI を隠してゲームを全画面フォーカス表示する。トップレベルが公式 `https://flaxia.app` なので SDK の既定 `allowedOrigins` / `targetOrigin` と一致し、SDK は無改変のまま配信される（`/sdk/game.js` / `/sdk/multiplayer.js` は `https://sandbox.flaxia.app` から Cookie なし OkHttp（`sdkFetchClient`、10 秒タイムアウト、User-Agent）で取得して本文を改変せず返す）。インライン埋め込み SDK・バンドル SDK・`flaxia.app` を含む明示的な `allowedOrigins` のゲームも公式 Web 同様に動作する。サンドボックスの `WebViewClient.shouldInterceptRequest` と Service Worker の `ServiceWorkerClient` は同じ `isGameLoaderProxyRequest` 判定を使い、`https://flaxia.app`（既定ポート -1 / 443）へのリテラル `GET` のみで `uri.encodedPath` + `encodedQuery` を検証する。対象は `/game-loader/*`（ローダー HTML / JS モジュール / CSS / SW / worker / 画像等）と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` のみ。`normalizeProxyPathAndQuery` は `..` / `%2e%2e` / `%2f` / バックスラッシュ / 制御文字 / `//` / `;` / `?` / `#` / 空セグメントを拒否し、最大 5 回のパーセントデコード後に残る `%XX` も拒否する。プロキシは `sdkFetchClient`（Cookie なし、10 秒タイムアウト、リダイレクト無効で 3xx は失敗）で `https://sandbox.flaxia.app` から取得し、レスポンスヘッダは `gameLoaderProxyResponseHeaders` が生成したもののみ（上流の CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie はコピーしない）。本文は Content-Length 事前確認 + `readBytesBounded` で 16MB 上限（`GAME_LOADER_MAX_RESPONSE_BYTES`）、超過は失敗（502）でキャッシュしない。イン・メモリキャッシュ（パス + クエリ、最大 64 件 AND 合計 64MB、古い順に退避、HTML 5 分 / 静的アセット・SDK 30 分 TTL、stale フォールバックは static/SDK のみ）と `util/GameLoaderProxy.kt` の純粋ヘルパー（対象判定 / パス検証 / 上流 URL / ヘッダ / TTL / 上限）を使う。`/api/*` は `flaxia.app` へそのまま通信する。プロキシ対象の取得失敗は WebView の通常ネットワークへフォールバックせず合成 502（`text/plain`、`Cache-Control: no-store`）を返す。Service Worker クライアント（同一の許可リスト / Cookie なしプロキシ）は最初のサンドボックス WebView で参照カウント付きで 1 回登録し最後の破棄で `setServiceWorkerClient(null)`（失敗時は無害な GET 専用プロキシが残る）で解除、`/game-loader/sw.js` を `flaxia.app` オリジンで提供し、スコープ `https://flaxia.app/game-loader/` でローカルキャッシュ再生（`game-shell.html` iframe、`mode: cache`）と WVFS フォールバック（`mode: wvfs`）を行う。サンドボックスモードでは投稿のバージョン履歴（`GET /api/posts/:id/versions` → `{versions:[{id, versionNumber, changelog?, thumbnailKey?, createdAt}]}`）を「バージョン」ボタン / ダイアログから選択でき、最新（クエリなし）または `?post=<postId>&v=<versionId>` で URL を再構築して WebView をキー再作成 / 再読み込みする（changelog と相対時刻を表示、SWF では非表示、取得エラーは静かに無視）
- **マルチプレイ（サンドボックスゲーム / ネイティブ WebSocket）**: 専用画面 / ルート / TopAppBar ボタンは持たない。`GamePlayerScreen` がサンドボックスローダーページに `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（メインスレッド。ページごとに `SecureRandom` で生成するトークンを定数時間比較し、256k 文字超の payload を拒否）と `GAME_BRIDGE_JS` を注入し、ゲーム iframe（opaque origin `origin === 'null'` かつ `event.source` 一致）から `MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE` をネイティブへ転送、ネイティブからは `window.__flaxiaDispatchToGame(msg)` で iframe へ `postMessage` する。`REQUEST_FULLSCREEN` は常に `FULLSCREEN_GRANTED`（プレイヤーは既に全画面。`FULLSCREEN_DENIED` ヘルパーもあり）、`REQUEST_FRESH` はログイン中のみ `PostRepository.toggleFresh(postId)` を実行して成功で `FRESH_GRANTED`、未ログイン / 失敗で `FRESH_DENIED` + Toast（ログイン / エラー案内）、`REQUEST_COMPOSE {text?}` はログイン確認後に最大 200 文字へ切り詰めた本文をプリフィルした投稿ダイアログを開く（1–200 文字検証 + カウンター、送信で `PostRepository.createPost`、失敗時はダイアログを維持してエラー表示、キャンセルは投稿しない。上流 `openComposer` は応答を返さないためゲームへ応答せず、GamePlayer 内に留まりスレッドへ遷移しない）。`MULTIPLAYER_CONNECT {gameId, roomId?}` を起点に、`roomId` があれば直接参加、なければ `POST /api/multiplayer/rooms` でルーム作成（`maxPlayers:8, isPublic:true`）→ 参加、`POST /api/multiplayer/rooms/:id/socket-ticket` で 60 秒有効チケットを取得し、`wss://flaxia.app` + `wsUrl` + `?ticket=...` へ OkHttp WebSocket で接続する（Cookie なし・チケット / URL はログ出力しない・ping 20 秒・read タイムアウトなし）。120 秒ごとに `request_state` を送信し、世代ガード付きで切断 / 破棄時にソケットを閉じる（任意で退室）。リレー専用（WebRTC P2P なし）で、ソケット開始時に `MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回通知し、サーバーの `signal` は無視する。`peer_data` は上流の重複排除エンベロープ `{v:1,id,data}` で送受信し、チャット 500 文字・peer data 64KB・WS フレーム 128KB などの上限を適用する。サーバー `room_state` / `player_joined` / `player_left` / `player_ready` / `game_start` / `game_state` / `player_input` / `game_over` / `host_changed` / `chat` / `error` / `peer_data` を `MULTIPLAYER_*` メッセージへ、ゲームの `MULTIPLAYER_SET_READY` / `START_GAME` / `INPUT`（`timestamp` は現在時刻で上書き）/ `CHAT` / `REQUEST_STATE` / `SEND_PEER_DATA` を WS フレームへ変換する。未ログイン時 / セッション切れはゲームへ `MULTIPLAYER_ERROR {code:"UNAUTHENTICATED", message:...}` を返す。`POST_SCORE` は `POST /api/multiplayer/scores`（`gameId = postId`）に送信し `SCORE_SUBMITTED` を返し、`REQUEST_IDENTITY` は `PLAYER_IDENTITY`（ユーザー名・表示名・アバターキー・装備称号、未ログインは null）を返す。`CREATE_TITLE` / `AWARD_TITLE` はゲーム投稿のゲーム作者 / ログイン中プレイヤーとしてのみ称号を作成・獲得し（`POST /api/titles/game` / `POST /api/titles/game/award`、プラットフォーム既存称号は対象外）、`TITLE_CREATED` / `TITLE_AWARDED` または `TITLE_ERROR`（サーバーの `errorCode` が `^[A-Za-z][A-Za-z0-9_]{0,63}$` に一致すれば優先、なければ HTTP ステータスからフォールバック）を返す
- **プロフィール**: 全幅 176dp のカバー（画像または落ち着いた緑のグラデーション、角丸ボトム）+ カバー上半分に重なる 102dp リング内の 96dp アバター、表示名・バッジ・称号・表示名色、横 3 列の統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、クリック可能 + アクセシビリティ）、引っ張って更新（トップバーの更新ボタンは撤去）、投稿一覧の表示、フォロー / フォロー解除。フォロー中 / フォロワー統計から `ProfileFollowListSheet`（ModalBottomSheet、フォロー中 / フォロワーのタブ、読み込み / エラー / 空、もっと見るページネーション、行にアバター・表示名・ユーザー名、行ごとのフォロー / フォロー解除ボタン + 保留スピナー + インラインエラー、自分自身はボタン非表示、未ログインはログイン案内、401 / エラーは `toUserMessage`、行タップでシートを閉じてプロフィールへ遷移、自分の件数補正、再オープン時に再取得）を表示。設定画面からのプロフィール編集導線
- **プロフィール編集**: 表示名（≤50 文字）・自己紹介（≤200 文字）・アバター（≤5MB、JPEG / PNG / GIF / WebP）・ヘッダー画像（≤5MB、選択 / 削除）・Flaxia+ 限定の表示名色（12 色パレット + デフォルト、非 Plus はロック表示）・所有称号の選択（`/api/titles/me`。ゲーム投稿の `CREATE_TITLE` / `AWARD_TITLE` からゲーム作者による称号作成・ログイン中プレイヤーによる獲得は可能だが、プラットフォーム既存称号のクレームや管理者向け API はない）。保存後に `GET /api/me` で認証状態を更新
- **設定**: `SettingsComponents.kt` による統一カード（20dp 角丸 + 枠線）/ アクセントバー付きセクション見出し + 説明 / 行・アクション・トグル行 / アイコンバッジ / ステータスピル・行のグループ化刷新（既存機能・ダイアログ・リンクは維持）。セクション順は アカウント（ログイン済みは緑グラデーションのプロフィールヘッダー、未ログインはログイン / 新規登録カード、プロフィールを見る / 編集 / 保存した投稿 / 予約投稿 / ログアウト確認、常時表示の「Flaxia+ / 課金プラン」行 → 公式 Web `https://flaxia.app/settings?category=billing` をシステムブラウザで開く）、表示（インラインのテーマ 3 択 segmented button: システム / ライト / ダーク、即時切替・`flaxia_app_prefs` 永続化）、通知（バックグラウンド通知スイッチ + `POST_NOTIFICATIONS` 権限状態 / フロー）、Vault（状態ピル 未有効 / ロック中 / 解除済み、ロック中ヘッダー、分離された操作、状態表示・パスワード / リカバリーフレーズ解除・ロック・有効化・鍵ローテーション）、カスタムスタンプ（件数ヘッダー / `:name:` 表示 / 区切り線付き一覧）、Flaxia Crowd（説明カード + バックグラウンドトグル + 同意 / 実行状態）、サポート（バグを報告）、アプリ情報（バージョン・免責・AGPL-3.0・Flaxia / GitHub リンクをコンパクト表示）
- **カスタムスタンプ管理**: 設定画面で自分のスタンプ一覧（件数 / 上限表示）、作成（画像 ≤5MB + 名前 `[A-Za-z0-9_]{1,30}`、`:name:` として保存、preview 付き）、削除（確認付き）。Free は最大 5 個、Flaxia+ は最大 1000 個。重複は 409 エラー
- **バグ報告**: 設定画面のサポート行から `BugReportDialog` を開く（ログイン必須）。機能ドロップダウン、概要（≤100）・詳細（≤5000）・再現手順（任意 ≤2000）、スクリーンショット（任意、≤5MB、PNG / JPEG / WebP / GIF、公開同意必須）、診断情報チェックボックス、公開同意チェックボックス。成功時に Issue 番号 / URL（重複時は既存 Issue 案内）を表示し、日本語のエラーメッセージへマッピング
- **Flaxia Crowd**: 設定画面のトグルでオプトイン参加。同意未確認時は公式の Crowd 設定ページを WebView の同意シートで表示し、公式スイッチの状態（granted / ready）を監視して同意を保存（上流が非表示スイッチを事前マウントするため、`querySelectorAll('.settings-switch')` の checkbox から Crowd ラベル付き / 可視のものを選択して判定し、ON でシート自動クローズ・バックグラウンド自動開始）。バックグラウンドで実行するとフォアグラウンドサービス（常駐通知 + 停止アクション、WakeLock、オフスクリーン WebView）が `https://flaxia.app/?crowd_bg=minimal` の main-frame 要求に対してのみ in-app の `shouldInterceptRequest` で最小ブートストラップを返し、ピン留めした公式 `/crowd/v0.11.7-0/index.js` を動的 import して `initFlaxiaNodeConsent()` / `setFlaxiaNodeHostManagedConsent(true)` / `initFlaxiaNode(config)` を実行する（同意が保存済みなら自動起動、未設定 / 拒否なら待機してバナーなし。エントリ / フォールバックリテラルはスクリプト埋め込み用にエスケープし、失敗時の `console.error` は静的安全メッセージのみ）。読み込み / 初期化に失敗したら `https://flaxia.app/` の通常 SPA へフォールバックし、背景 WebView では非必須の画像 / フォント / メディアリソースを 204 で遮断する。通知タップで設定タブを開く。公式設定はログイン必須
- **通知**: 通知一覧の表示（読み込み / エラー / 一覧を `PullToRefreshBox` でラップ、エラーはスクロール可能）、画面表示中の 60 秒間隔ポーリング、一括既読。未読タイトルと追加アクター件数は `formatCount` 表記。設定画面の通知セクションのトグルでバックグラウンド通知を有効化すると WorkManager が 15 分間隔（ネットワーク接続時）で新着を確認し、ローカル通知（チャンネル `flaxia_notifications`）を投稿。タップで通知タブを開く。Android 13 以降は `POST_NOTIFICATIONS` 権限を要求

### 非ゴール・未実装機能と制約

- **Flaxia Mail / Theia**: このクライアントには含めない。Flaxia Mail は Vault E2EE の解除にパスワード由来の KEK が必要なため別アプリとして分離予定（未実装）。Theia も別アプリとして分離予定（未実装）であり、Flaxia Pulse では Vault ローテーション時の Theia セッション鍵インベントリ参照のみを行い、Theia のチャット / プレビュー UI は持たない。Flaxia Pulse に追加する予定はない。
- **マップ / 翻訳**: 別アプリとして分離予定であり、Flaxia Pulse のスコープ外（未実装）。
- **Vault の高度な管理**: Vault の有効化（24 語 BIP-39 リカバリーフレーズ生成 + SRP-6a 再認証 + `/api/vault/keys` 作成）とエンベロープ / 鍵バージョンのローテーション（同じ VK を新フレーズ + 新 salt で再ラップ、Theia セッション鍵インベントリ更新、`PUT /api/vault/keys` で `vk_version` +1）は実装済み。VK 自体のローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリングはアプリでは対応せず、公式 Web の設定でのみ行う。鍵はメモリ内のみで永続化しない。既存リカバリーフレーズでのロック解除は NFKD 正規化 + 12/15/18/21/24 語の語数チェック + AEAD 失敗判定（`WRONG_RECOVERY_PHRASE`）を維持し、有効化 / ローテーションの新フレーズは BIP-39 ワードリスト / チェックサムを検証する。アプリからの下書き保存は visibility `public` 固定で、非 public の下書きは読み込み不可（削除 / すべて削除は可能）。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager による 15 分間隔のローカル通知ポーリングで代替（このバッチでも変更なし）。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しているため、将来 FCM を追加する余地はある。
- **動画コメント / インラインメディアの制約**: PostCard にはプラットフォーム `VideoView` のインライン動画プレイヤー（`VideoEmbed`）と `MediaPlayer` の音声プレイヤー（`AudioEmbed`）があり、再生位置 ±2 秒の動画コメントを静的な積み重ね（流れるダンマクではない）でオーバーレイ表示する（再生中 250ms ポーリング、最新 500 件）。ExoPlayer は使わず、自動再生・先頭フレームシークは行わない。動画コメントパネルのコンポーザーは手動入力（`ss` / `m:ss` / `h:mm:ss`、0〜3 時間）のまま。コメントは本文 1–100 文字、位置は流れる / 上 / 下、色はデフォルト + 9 色。一覧は `GET /api/posts/:id/media-comments` の最新 500 件 + 引っ張って更新のみで、それ以前の履歴ページング UI は持たない。公開の任意認証エンドポイントだが投稿はログイン必須。アンカー付き返信は既存の返信 commit に `media` を付けて送る。
- **ログアウト / アカウント切替の WebView クリーンアップ**: ログアウトまたはユーザー名変更時に全 Cookie（`CookieManager.removeAllCookies` + flush）、DOM ストレージ / IndexedDB（`WebStorage.deleteAllData`）、フォームデータ（`WebViewDatabase.clearFormData`）を削除する。WebView の HTTP キャッシュは明示的にクリアしない（ゲームプレイヤーはセッション Cookie を同期せず、Crowd 同意シートは破棄時にセッション Cookie を失効させる）。
- **マルチプレイ**: サンドボックスゲーム起点のネイティブ WebSocket マルチプレイ（`/api/multiplayer/*` のルーム作成 / 参加 / 退室 / socket-ticket / スコア、`wss://flaxia.app/api/ws/multiplayer`、リレー専用）を実装済み。専用画面 / ルート / TopAppBar ボタンは持たず、`GamePlayerScreen` の `FlaxiaAndroidGame` JS ブリッジから起動する。WebRTC P2P は使用せず、`MULTIPLAYER_P2P_STATE` は常に `disconnected`（リレーのみ）。ログイン必須。
- **Flaxia Crowd の制約**: 公式 Crowd 設定ページがログイン必須のため Flaxia ログインが必要。モデルのダウンロードは数百MB〜1GB 以上になり、通信・メモリ・バッテリー・発熱を消費する（UI に警告を表示）。フォアグラウンドサービスは `foregroundServiceType="specialUse"` を使用しており、OS / Play ポリシーの影響を受ける場合がある。背景 WebView の最小ブートストラップは上流 `@flaxia/node` 0.11.7 のエントリ URL / 設定（orchestrator `https://crowd.flaxia.app`、siteId `flaxia`、capabilities、Theia adapter pins 8 件の URL / SHA-256 / maxBytes / revision）をクライアントにピン留めしているため、上流の Crowd 更新時には手動で同期する必要がある（同期漏れは `https://flaxia.app/` の通常 SPA へのフォールバックで軽減されるが、最小ブートストラップの省電力効果は失われる）。ピン留め値は `CrowdMinimalBootstrap.kt` に集約し、検証用テストで固定する。ログイン済み実機でのランタイム FGS / 本格的なノード実行は未検証。
- **レガシー SWF ゲーム**: `https://flaxia.app/api/ogp-player/<postId>` の Ruffle を unpkg から読み込むため、外部ネットワーク（unpkg）と上流ページの構造に依存する。CSP は main-frame の SWF プレイヤーレスポンスからのみ除去し、セッション Cookie は送らない（QWOP で動作確認済み）。上流の一部レガシー HTML 投稿は 404 を返す（サンドボックスのエラーピル表示、クライアント側では修正不能）。SWF 投稿は上流のアーケード一覧に含まれない。
- **マルチプレイの制約**: ゲームはサンドボックスローダー（`https://flaxia.app/game-loader/player?post=<postId>`、トップレベルは公式 `https://flaxia.app`）内の iframe で動作し、`shouldInterceptRequest` / `ServiceWorkerClient`（サンドボックスモードのみ、`https://flaxia.app` 既定ポートへのリテラル GET のみ）が `flaxia.app` の `/game-loader/*` と完全一致の `/sdk/game.js` / `/sdk/multiplayer.js` を `https://sandbox.flaxia.app` から Cookie なしクライアント（10 秒タイムアウト、リダイレクト無効）で取得してイン・メモリキャッシュ（最大 64 件 AND 合計 64MB、HTML 5 分 / 静的・SDK 30 分 TTL、static/SDK のみ stale フォールバック）に保持する。本文は 16MB 上限（超過は 502 でキャッシュしない）。SDK はオリジン書き換えなしで byte-identical に返し、インライン埋め込み SDK・バンドル SDK・`allowedOrigins` に `flaxia.app` を含むゲームは公式 Web 同様に動作する。`allowedOrigins` が `flaxia.app` を含まないゲームのみ未対応（公式 Web でも動作しない）。上流の制約として、未対応エントリ（`.md` / `.DS_Store` 等）を含む ZIP や `<script type="module">` を使うゲームは WVFS フォールバックになる。Service Worker（`/game-loader/sw.js`、スコープ `https://flaxia.app/game-loader/`）がローカルキャッシュ再生（`game-shell.html`、`mode: cache`）と WVFS フォールバック（`mode: wvfs`）を担う。トップレベルが `flaxia.app` でも WebView にアプリのセッション Cookie は同期しない。読み込み前 / 破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie（host-only + `Domain=flaxia.app`）を失効させ、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除し、サードパーティ Cookie を拒否する。Crowd バックグラウンドが無効なときはプレイヤー表示中 `setAcceptCookie(false)`（破棄時に元の値へ復元）、Crowd バックグラウンド有効中は認証を壊さないためグローバル無効化を行わない（プロキシ / SWF 取得は Cookie なし、Cookie 掃除 + サードパーティ拒否で緩和）。リレー専用のため WebRTC P2P の低遅延経路はない。ネイティブソケットはチケットをクエリに付与し Cookie は送らない。ログイン済み実機でのライブ実行確認は未実施（エミュレータではトップレベル origin `flaxia.app`、プロキシ 200 と byte-identical SDK、Service Worker 登録 / アクティブ化、キャッシュ再生と WVFS フォールバックの両方でプレイ可能、`adb logcat -d -b crash` 空を確認済み）。
- **おすすめフィード / Vault の制約**: 推薦プロファイルの再構築は Vault ロック解除中のみ可能で、再構築プロファイルは 768 次元を必須とする（不一致は破棄）。ログイン済み / Vault ロック解除 / API の組み合わせに依存し、Vault がロック中・未ログイン・プロファイルなし・API エラー時はサーバー順のおすすめフィードへフォールバックする。パスワード / リカバリーフレーズはログインセッションとは独立に KEK 導出へ使用する（ロック解除は SRP 不要、Vault 有効化 / 鍵ローテーションは SRP-6a 再認証プルーフを使用し、`POST/PUT /api/vault/keys` の誤パスワード 401 はアプリのセッションを破棄しない）。既存リカバリーフレーズのロック解除は NFKD 正規化 + 語数チェック + AEAD 失敗判定のみで、BIP-39 ワードリスト / チェックサム検証は新規有効化 / ローテーション時のみ行う。
- **予約投稿の制約**: 予約投稿の編集 / 再スケジュール用エンドポイントはなく、`PUT /api/posts/:id` は 400 で拒否される。アプリの「編集」はクライアント側で新しい予約投稿を作成して元の予約投稿を削除する方式で、添付メディアはダウンロードして再アップロードする（削除が失敗した場合は作成済みの新しい投稿が残るため一覧を再同期する）。予約投稿の作成 / 公開 / 削除 / 編集のログイン済み実機動作は未検証。
- **ログイン済み実行フロー / UI・API 刷新バッチの未検証と制約**: ログインが必要な Vault 有効化 / ローテーション / ロック解除・下書き・予約投稿・おすすめクライアントランキング・ネイティブマルチプレイ・ゲーム称号 / スコア送信はログイン済み実機でのランタイム検証が未実施。UI/API 刷新バッチでは未ログインのエミュレータ AVD でタイムラインのコンポーザー導線バー + スクロール FAB、6 アクション / 区切り線なし / コンパクトなリアクション / 画像表示、共有ダイアログ、`MediaViewer` の開閉、検索の 3 タブ / トレンド / `#` 候補 / タグモード / `@` 候補 / ユーザータブ切替 / 履歴、プロフィール統計カードからフォロー一覧シート → 行タップでプロフィール遷移（`1.2k` 表記）、設定のグループ化セクション表示とテーマ切替（ダーク / ライト / システム、再起動後も保持）、アーケードの `formatCount` 表示を確認済み。ログイン済み限定のコンポーザーモーダル候補、引用投稿の送信、フォロー一覧のフォロートグルは AVD が未ログインだったため同バッチ後の再検証は未実施（コンパイル / JVM テストは通過）。既知の未ログイン時ナビゲーション挙動（タイムラインのコンポーザー → Settings、アーケード → ホーム経由で戻るまで Settings に戻る）は観測されたが未修正。T7 のクラッシュログ確認は未取得（Conductor で `adb logcat -d -b crash` を確認する余地あり）。`docs/screenshots/` の 11 ファイルは同バッチで未更新。
- **リンクプレビュー**: 認証必須（30 回/分）で、投稿には保存されない。本文の最初の http(s) URL のみ対象。未ログイン・コンパクト表示・読み込み中・失敗時は表示しない。
- **通報**: 自分の投稿は通報不可。著作権侵害カテゴリは DMCA 情報（作品説明 ≤2000、報告者メール、宣誓）が必須。
- **バグ報告**: 公開 Issue として共有される場合があるため公開同意が必須。スクリーンショットは 5MB 以下の PNG / JPEG / WebP / GIF で、公開同意が必要。診断情報はチェック時のみ送信。
- **称号 / 表示名色 / ヘッダー**: 表示名色は Flaxia+ 限定（非 Plus は 403 `plus_required`）。プロフィール編集では所有済みの称号から選択できる。ゲーム投稿からはゲーム SDK / API（`POST /api/titles/game` でゲーム作者が称号作成、`POST /api/titles/game/award` でログイン中プレイヤーが獲得、いずれも認証必須で付与は冪等）でゲーム固有の称号を作成・獲得できるが、プラットフォーム既存称号のクレーム・管理者 API・実績マイルストーンはない。`language` / `ng_words` は編集できない。
- **メディアアップロードの制限**: 上限は上記の Flaxia+ 判定に従う。返信の添付枠は 1 件（ファイルサイズ上限はプランに従う）。アバターは全プラン 5MB 固定。プレサインドストレージへのアップロード 401 はアプリのセッションをログアウトさせない。アップロードはファイルごとに順次実行し、`IOException` / 5xx は最大 3 回リトライ、4xx は即時失敗。
- **投稿編集**: 本文テキストのみ変更可能。添付の追加・削除はできない（既存添付は保持される）。
- **リアクション / アンケート**: リアクションはプリセット絵文字 16 種と、取得したカスタムスタンプ（`:name:`）のトグル。アンケートは単一選択投票（`optionId` 1 件）で、期限前は投票先を変更できる。
- **オフライン挙動**: オフラインキャッシュ・ミューテーションキュー・オフラインでのゲームダウンロードは持たない。失敗時はエラー表示とリトライで対応。
- **その他未実装 / 対象外**: Flaxia Mail / Theia / マップ / 翻訳（別アプリ分離予定・スコープ外）、Vault の VK ローテーション（デバイス失効経由）・デバイス鍵 / QR ペアリング（公式 Web 設定のみ）、予約投稿のネイティブ編集 / 再スケジュール API（クライアント側の削除 + 再作成で代替）、WebRTC P2P マルチプレイ（リレー専用）、プラットフォーム既存称号のクレーム / 管理者 API、複数選択アンケート、アプリ内課金 / プラン管理 API（設定タブの「Flaxia+ / 課金プラン」行から公式 Web `https://flaxia.app/settings?category=billing` をシステムブラウザで開く導線のみで、購入・管理は公式 Web で行う）、オフラインゲームダウンロード、管理画面、iOS / デスクトップ対応。共有は内部ダイアログ + システム共有シート、引用投稿は `quotedPostId` で作成可能。

## 技術スタック

| 項目 | 採用技術 |
|---|---|
| 言語 | Kotlin 2.5.0 |
| UI | Jetpack Compose + Material 3（Compose BOM 2026.12.00） |
| HTTP | OkHttp 5.5.1（Retrofit 不使用） |
| JSON | kotlinx.serialization 1.13.0 |
| 画像 | Coil 3.7.0 |
| バックグラウンド処理 | WorkManager 2.12.0（15 分間隔のローカル通知ポーリング。FCM なし）+ Foreground Service（Flaxia Crowd、`specialUse`） |
| WebView | ゲームプレイヤー（サンドボックス連携マルチプレイ含む）/ Crowd 同意シート / Crowd バックグラウンドサービス |
| アーキテクチャ | ViewModel + StateFlow、単一モジュール `app` |
| ビルド | Android Gradle Plugin 9.5.3 / Gradle 9.9.4（Gradle Wrapper） |
| SDK | minSdk 26、compileSdk（minor 1）/ targetSdk 37 |
| リリース | R8 有効（`isMinifyEnabled` / `isShrinkResources`）。環境変数または Gradle プロパティ（`RELEASE_KEYSTORE_PATH` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`）が揃う場合のみ署名し、未設定時は署名なし APK を出力。バージョンは Gradle プロパティ `appVersionName`（既定 `0.1.0`）/ `appVersionCode`（既定 `1`）で上書き可能 |
| CI | GitHub Actions（`.github/workflows/android.yml`: `main` への push / pull_request と `workflow_dispatch`、JDK 21、Android SDK Platform 37.1 / Build-Tools 37.0.0、`testDebugUnitTest assembleDebug assembleRelease lintDebug`、テスト / Lint / APK レポートを成果物アップロード）。`v*` タグ push / `workflow_dispatch` の `.github/workflows/release.yml`: テスト / Lint / リリースビルド後に GitHub Release へ `FlaxiaPulse-vX.Y.Z.apk` を公開。Dependabot（`.github/dependabot.yml`: 週次 gradle / github-actions、最大 5 PR、グループ化、自動マージなし） |
| パッケージ名 | `io.github.mikan256.flaxiapulse` |
| 権限 | `INTERNET` / `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `WAKE_LOCK`（ストレージ権限なし） |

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

# リリース APK をビルド（R8 有効。署名設定がなければ unsigned APK）
./gradlew assembleRelease

# バージョンを上書きしてビルド（既定は versionName 0.1.0 / versionCode 1）
./gradlew assembleRelease -PappVersionName=0.1.0 -PappVersionCode=1

# 接続済みの実機 / エミュレータへインストール
./gradlew installDebug
```

- デバッグ APK の出力先: `app/build/outputs/apk/debug/app-debug.apk`
- リリース APK の出力先: 署名設定ありは `app/build/outputs/apk/release/app-release.apk`、未設定（unsigned フォールバック）は `app/build/outputs/apk/release/app-release-unsigned.apk`（R8 / リソース縮小有効）
- `installDebug` には `adb devices` で認識される端末が必要です。
- `local.properties` はローカル環境専用のファイルであり、Git 管理外です。`ANDROID_HOME` を設定しない場合は `local.properties` に `sdk.dir=/path/to/Android/Sdk` を記述してください。

### リリース署名（任意）

`app/build.gradle.kts` は環境変数または Gradle プロジェクトプロパティ（`-PRELEASE_KEYSTORE_PATH=...` など）から以下 4 つを読み込みます。すべて指定され、キーストアファイルが存在する場合のみ `release` 署名設定を有効化します。

| 名前 | 内容 |
|---|---|
| `RELEASE_KEYSTORE_PATH` | キーストアファイルのパス（絶対パスまたはプロジェクトルート基準） |
| `RELEASE_KEYSTORE_PASSWORD` | キーストアのパスワード |
| `RELEASE_KEY_ALIAS` | 署名鍵のエイリアス |
| `RELEASE_KEY_PASSWORD` | 署名鍵のパスワード |

いずれかが未設定 / 空の場合やキーストアが見つからない場合は署名設定を作らず、unsigned APK を出力します。キーストア・パスワード・秘密鍵はリポジトリにコミットせず、ローカル環境変数や CI の Secrets など安全な場所で渡してください（`.gitignore` で keystore 等を除外済み）。

### リリース（GitHub Actions）

`.github/workflows/release.yml` は次のトリガーで実行されます。

- `v*` タグの push（例: `v0.1.0`）
- 既存タグを指定する手動実行（`workflow_dispatch` の必須入力 `tag`、例: `v0.1.0`）

`testDebugUnitTest` / `lintDebug` / `assembleRelease` を実行し、`FlaxiaPulse-vX.Y.Z.apk` を成果物および GitHub Release（タイトル `Flaxia Pulse vX.Y.Z`、自動生成ノート付き）へアップロードします。再実行時は既存 Release へ APK を上書き（`--clobber`）します。バージョンはタグから `v` を除いた文字列を `-PappVersionName` に、`GITHUB_RUN_NUMBER` を `-PappVersionCode` に渡します（workflow 実行ごとに増加するため単調増加。同一 run の再実行では同じ versionCode になります）。

リポジトリの Secrets に以下を設定すると署名済み `app-release.apk` が生成されます（未設定時はログに「Signing secrets not configured; building unsigned release」と表示し、署名なし APK にフォールバックします。署名なし APK は端末にインストールできません）。

| Secret 名 | 内容 |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | リリースキーストアの base64 文字列（`base64 -w0 release.keystore` などで生成） |
| `RELEASE_KEYSTORE_PASSWORD` | キーストアのパスワード |
| `RELEASE_KEY_ALIAS` | 署名鍵のエイリアス |
| `RELEASE_KEY_PASSWORD` | 署名鍵のパスワード |

ワークフローはデコードしたキーストアを `$RUNNER_TEMP` に `0600` 相当で一時展開し、`RELEASE_KEYSTORE_PATH` に絶対パスを渡してビルド後に削除します。秘密情報の値はログに出力しません。ローカルの環境変数 / Gradle プロパティによる署名手順は上記のとおり変更ありません。

### CI / 静的チェック

`.github/workflows/android.yml` が `main` への push / pull_request と手動実行（`workflow_dispatch`）で、JDK 21 + Android SDK（`platforms;android-37.1` / `build-tools;37.0.0`）をセットアップし、次を実行します。

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug --stacktrace
```

テストレポート・Lint レポート・デバッグ / リリース APK は失敗時も含めて成果物としてアップロードされます（保持 7 日）。`.github/workflows/android.yml` は変更されていません。`.github/dependabot.yml` は gradle と github-actions を週次（最大 5 PR、グループ化、自動マージなし）で更新チェックします。

その他の確認コマンド:

```bash
./gradlew testDebugUnitTest   # JVM 単体テスト
./gradlew lintDebug           # Android Lint
```

JVM 単体テストにはモデル / 認証 / ユーティリティ / Vault / 推薦 / 予約投稿 / マルチプレイ / ゲームローダープロキシ / Crowd 最小ブートストラップに加え、上流整合モデル（`UpstreamAlignmentModelsTest`: `GameVersion` / `TrendingTag` / `SuggestedTag` / `Post.media_anchor` / `MediaComment` / `ReplyCommitRequest.media` のパース / シリアライズ）、メディアアンカー整形（`MediaAnchorFormatTest`: 時間整形 / パース / 3 時間境界 / 動画キー判定 / 位置・色定数）、ゲームローダープロキシの `?v=` クエリ保持（`GameLoaderProxyTest`）、UI/API 刷新バッチのユーティリティ / モデル（`CountFormatTest`: k / M / B 表記・HALF_UP・境界・負値、`ComposerTextTest`: `@` / `#` トークン検出 / 補完、`RecentSearchesTest`: 最大 10 件・新しい順・重複排除・エンコード / デコード・専用 prefs、`UserSocialModelsTest`: フォロワー / フォロー中 / ユーザーサジェストの snake_case パースと `CreatePostRequest` / `CommitPostRequest` の `quotedPostId` シリアライズ）が含まれます。

## 認証フロー

Flaxia 本番環境の認証は `auth.flaxia.app` に移行済み（`AUTH_AUTHORITY_MODE=flaxia-auth`）です。旧 SRP エンドポイント `POST /api/auth/login/start` は本番で HTTP 410 `{"error":"authentication_moved"}` を返すため、本アプリは **PKCE + ディープリンク方式のみ** を実装します。

1. アプリが PKCE の `code_verifier` と `code_challenge`（S256）、および `state` を生成して端末内に一時保存する
2. システムブラウザで認可画面 `https://auth.flaxia.app/login?code_challenge=<S256>&state=<...>&return_uri=flaxia://auth/callback&lang=ja&theme=light|dark` を開く（新規登録時は任意で `mode=register` を付与）
3. ログイン完了後、`flaxia://auth/callback?code=...&state=...` へリダイレクトされ、アプリが起動する
4. アプリが `state` を検証し、`POST /api/auth/flaxia/exchange` に `{code, verifier}` を送信する → `200 {"success":true}` と `Set-Cookie: session=...`
5. セッション Cookie（HttpOnly）を OkHttp の `CookieJar` でアプリ専用領域に永続化する
6. ログアウトは `POST /api/auth/logout`、ログイン中のユーザー情報は `GET /api/me` で取得する

補足:

- ログイン / 新規登録のボタンは設定タブの「アカウント」セクションにあります。
- 認証は HttpOnly のセッション Cookie で行われ、アプリ側でトークンを保持・表示することはありません。
- 変更系リクエストに `Origin` ヘッダは不要です（付与しません）。サーバーの CSRF ミドルウェアは `Origin` が許可リスト外の場合、または `Sec-Fetch-Site: cross-site` の場合に拒否しますが、ネイティブの OkHttp リクエストは該当しません。
- ディープリンク `flaxia://auth/callback` の intent-filter は `app/src/main/AndroidManifest.xml` に定義されています。

## API 利用一覧

ベース URL: `https://flaxia.app`（認証画面のみ `https://auth.flaxia.app`）。認証列の「任意」は未ログインでも利用できるが、ログイン時はセッション Cookie が付与されることを示します。

| 用途 | メソッド | パス | 認証 | 備考 |
|---|---|---|---|---|
| ログイン交換 | POST | `/api/auth/flaxia/exchange` | 不要 | `{code, verifier}` → `200 {"success":true}` + セッション Cookie |
| SRP 再認証開始 | POST | `/api/auth/reauth/start` | 必須 | Vault 有効化 / 鍵ローテーション用。`{challenge_id, salt, B, srp_kdf?}`（`srp_kdf` は `sha256-v1` / `pbkdf2-600k-v2`、既定 `pbkdf2-600k-v2` = PBKDF2-HMAC-SHA256 600k）→ クライアントで `{challenge_id, A, M1}` を生成（単回使用） |
| ログアウト | POST | `/api/auth/logout` | 必須 | セッションを破棄 |
| 現在のユーザー | GET | `/api/me` | 必須 | `{user: {...}}`。Flaxia+ 判定（`badge_type`）・プロフィール編集 / アバター / ヘッダー / 称号後の再取得にも使用 |
| タイムライン（おすすめ） | GET | `/api/posts/recommended?limit=20&cursor=...` | 任意 | 未ログイン / Vault ロック中はサーバー順。ログイン済み + Vault ロック解除 + 推薦プロファイルありのときは `limit=40&client_rank=1&include_vectors=1&cursor=...` で取得し、`posts` / `next_cursor` / `vectors`（int8 量子化 `{scale, data}` の標準 base64）/ `vector_meta` / `base_scores` を端末内ランキングに使用 |
| 推薦プロファイルソース | GET | `/api/recommendations/profile-sources` | 必須 | 自分のインタラクションシグナル + Crowd 埋め込み基盤の公開投稿埋め込み。加重平均 → L2 正規化で推薦プロファイルを再構築し Vault に暗号化保存 |
| タイムライン（全体） | GET | `/api/posts?limit=20&cursor=...` | 任意 | 返信を除く |
| タイムライン（フォロー中） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須 | 未ログインは 401 |
| ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | プロフィール画面で使用 |
| 投稿詳細 | GET | `/api/posts/:id` | 任意 | 投稿単体（ゲームプレイヤーのモード判定にも使用） |
| ゲームバージョン一覧 | GET | `/api/posts/:id/versions` | 任意 | `{versions:[{id, versionNumber, changelog?, thumbnailKey?, createdAt}]}`。サンドボックスゲームのバージョン選択（`?v=<versionId>`）に使用 |
| スレッド | GET | `/api/posts/:id/thread` | 任意 | `{root, replies}` |
| 動画コメント一覧 | GET | `/api/posts/:id/media-comments?key=<attachment_key>&after=<cursor>&limit=<500..1000>` | 任意 | `{comments:[{id, timeMs, text, position, color?, username, displayName?, mine, createdAt}], cursor?}`。`limit` は 500〜1000 にクランプ（既定 500）、`after` は省略可。公開（`authedCall` を通さない） |
| 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | `{text, quotedPostId?}`（1–200 文字。`quotedPostId` は引用投稿時のみ、null は JSON に含めない camelCase）→ `201 {id}` |
| 予約投稿作成（テキストのみ） | POST | `/api/posts/commit` | 必須 | `{text, scheduledAt, quotedPostId?}`（postId なし、`scheduledAt` は UTC `.SSSZ`。`quotedPostId` は任意）→ `{post}`（`status=scheduled`） |
| 予約投稿作成（添付付き） | POST | `/api/posts/commit` | 必須 | prepare → PUT（またはチャンク + finalize）→ `{postId, text, attachments, scheduledAt, quotedPostId?}` → `{post}` |
| 予約投稿一覧 | GET | `/api/posts/scheduled` | 必須 | `{posts}`（`scheduled_at` 昇順） |
| 予約投稿を今すぐ公開 | POST | `/api/posts/:id/publish-now` | 必須 | `{post}` |
| 予約投稿削除 | DELETE | `/api/posts/:id` | 必須 | 通常の投稿削除と同一 |
| 予約投稿編集（クライアント側） | POST＋DELETE | `/api/posts/commit` + `/api/posts/prepare` / `PUT uploadUrl` / `DELETE /api/posts/:id` | 必須 | サーバーに編集 / 再スケジュール API はない（`PUT` は 400）。アプリは新しい予約投稿を作成して元の予約投稿を削除する（開始時 / commit 前 / 削除前に予約中か再確認し、競合時は新投稿をロールバックして 409 `old_not_scheduled`、元投稿削除の 404 は許容。`oldPost.quotedPostId` を新規作成 commit へ引き継ぐ。添付はダウンロード → `sniffContentType` → 再アップロード、一時ファイルは finally で削除） |
| 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | `{files:[{filename, contentType?}]}` → `{postId, uploads:[{key, uploadUrl, kind}]}` |
| 添付バイナリアップロード（単一） | PUT | `uploadUrl`（レスポンスの URL をそのまま解決） | 必須（ストレージ） | 生バイナリ + `Content-Type`。25MB 以下。Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB（アップロードは `authedCall` を通さない） |
| 添付チャンクアップロード | PUT | `uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>` | 必須（ストレージ） | 25MB 超のファイルを 16MB パート（最大 8）で順次送信。生チャンク + 元の `Content-Type` |
| 添付チャンク finalize | PUT | `uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1` | 必須（ストレージ） | 空ボディで完了 |
| 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | `{postId, text, attachments:[{key, kind}], scheduledAt?, quotedPostId?}` → `{post}`（`scheduledAt` 指定時は予約投稿、`quotedPostId` は任意の引用投稿） |
| 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | `{replyId, text, hashtags: [], gifKey?, media?}` → `{reply}`。`media` は任意の `{attachmentKey, timeMs, position, color?}`（null のとき JSON に含めない）。動画コメントは `text` 1–100 文字・`timeMs` 0〜3 時間・`position` `danmaku`/`top`/`bottom`・`color` は 9 色または null |
| 返信添付 prepare | POST | `/api/posts/:id/replies/prepare` | 必須 | `{filename, contentType?}` → `{replyId, gifUploadUrl, gifKey}` |
| 返信添付アップロード | PUT | `gifUploadUrl`（単一またはチャンク + finalize） | 必須（ストレージ） | 生バイナリ / チャンク + `Content-Type`。1 件、ファイルサイズ上限はプランに従う |
| 投稿編集 | PUT | `/api/posts/:id` | 必須 | `{text}` → `{post}`（本文のみ。添付は保持） |
| 投稿削除 | DELETE | `/api/posts/:id` | 必須 | 自分の投稿のみ |
| Fresh トグル | POST | `/api/posts/:id/fresh` | 必須 | `{freshed, is_freshed, fresh_count}` |
| Reload トグル | POST | `/api/posts/:id/reload` | 必須 | `{reloaded, is_reloaded, reload_count}` |
| Bookmark トグル | POST | `/api/posts/:id/bookmark` | 必須 | `{bookmarked, is_bookmarked, bookmark_count}` |
| リアクショントグル | POST | `/api/posts/:id/reactions` | 必須 | `{emoji}` → `{emoji, reacted, reactions}`。プリセット絵文字 16 種、カスタムスタンプは `emoji: ":name:"` |
| リンクプレビュー | GET | `/api/link-preview?url=<url>` | 必須 | `{title, description, image, siteName, url}`。30 回/分、投稿には保存しない |
| 通報 | POST | `/api/report` | 必須 | `{post_id, category, dmca?}` → `{success, report_id}`。11 カテゴリ、`copyright` は `dmca: {work_description≤2000, reporter_email, sworn:true}` 必須。自分の投稿は不可 |
| バグ報告 | POST | `/api/bug-reports` | 必須 | multipart: `feature`, `summary`(≤100), `details`(≤5000), `reproduction`(≤2000), `language=ja`, `publicConfirmation=true`, `screenshotConsent`, `diagnosticsConsent`, `diagnostics` JSON, 任意 `screenshot`(≤5MB、同意必須) → `{issueNumber, issueUrl, duplicate?}` |
| カスタムスタンプ一覧（公開） | GET | `/api/stamps/all` | 不要 | `{stamps:[{id, name, url, user_id?, username?}]}`。リアクションピッカー用（5 分キャッシュ） |
| 自分のスタンプ一覧 | GET | `/api/stamps` | 必須 | `{stamps: [...]}` |
| スタンプ作成 | POST | `/api/stamps` | 必須 | multipart `file` + `name`（`[A-Za-z0-9_]{1,30}`、`:name:` として保存）。≤5MB JPEG / PNG / GIF / WebP。Free 5 個 / Flaxia+ 1000 個、重複は 409 |
| スタンプ削除 | DELETE | `/api/stamps/:id` | 必須 | `{deleted}` |
| アンケート投票 | POST | `/api/polls/:pollId/vote` | 必須 | `{optionId}` → `{options, userVote}`（単一選択。期限前は変更可） |
| ブックマーク一覧 | GET | `/api/bookmarks?limit=20&cursor=...` | 必須 | `{posts, nextCursor}`（camelCase） |
| Fresh 一覧 | GET | `/api/freshs?limit=20&cursor=...` | 必須 | `{posts, nextCursor}`（camelCase） |
| 検索 | GET | `/api/search/v2?q=&tab=posts&limit=20` | 任意 | `{query, tab, posts, users, games, took_ms}`。`tab` は `posts` / `users` / `games`（画面は投稿 / ユーザー / ゲームの 3 タブ） |
| タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | `{tag, posts, nextCursor}`（`#` は除去して送信）。投稿タブで `#tag` の単一トークン検索時に使用し `nextCursor` でページング |
| トレンドタグ | GET | `/api/tags/trending?recent_count=<10..1000>` | 任意 | `{tags:[{tag, count, percentage}]}`。検索の投稿タブでクエリ空のときに表示（既定 `recent_count=100`） |
| タグサジェスト | GET | `/api/tags/suggest?q=<prefix>&limit=<1..20>` | 任意 | `{tags:[{tag, count}]}`。`#` を除去・トリムし、空クエリはリクエストしない（検索画面は 280ms、コンポーザーは 250ms デバウンス） |
| ユーザーサジェスト | GET | `/api/users/suggest?q=<prefix>&limit=<1..20>` | 任意 | `{users:[User]}`。`@` を除去・トリムし、空クエリはリクエストしない（検索画面は 280ms、コンポーザーは 250ms デバウンス）。公開の任意認証で `authedCall` を通さない |
| アーケードゲーム一覧 | GET | `/api/games?recommended=true&limit=20&offset=...`（ログイン中） / `?shuffle=true&limit=20&offset=<offset>&token=<token>`（未ログイン） | 任意 | `{games, hasMore, token, offset}`（camelCase。実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除） |
| マルチプレイ ルーム作成 | POST | `/api/multiplayer/rooms` | 必須 | `{gameId, maxPlayers:8, isPublic:true}` → `{roomId, gameId, hostId, maxPlayers, isPublic, createdAt}` |
| マルチプレイ ルーム参加 | POST | `/api/multiplayer/rooms/:id/join` | 必須 | 空ボディ → `{success, roomId, userId, wsUrl}` |
| マルチプレイ ルーム退室 | POST | `/api/multiplayer/rooms/:id/leave` | 必須 | 空ボディ → `{success}` |
| マルチプレイ ソケットチケット | POST | `/api/multiplayer/rooms/:roomId/socket-ticket` | 必須 | 空ボディ → `{ticket}`（60 秒 TTL、30 回/分）。ネイティブ WebSocket の `?ticket=...` に使用 |
| マルチプレイ スコア送信 | POST | `/api/multiplayer/scores` | 必須 | `{gameId, score, label?, metadata?}` → `{id, score, label?}` |
| マルチプレイ スコア取得 | GET | `/api/multiplayer/scores/:gameId?limit=50&userId=...` | 公開 | `{scores:[...]}`（公開エンドポイントのため 401 でセッション破棄をしない） |
| マルチプレイ WebSocket | WS | `wss://flaxia.app/api/ws/multiplayer` + `wsUrl` + `?ticket=...` | チケット | OkHttp WebSocket（Cookie なし、ping 20 秒、read タイムアウトなし）。`request_state` を 120 秒ごとに送信。リレー専用 |
| Vault キーエンベロープ | GET | `/api/vault/keys` | 必須 | `{enabled, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256",iterations}, wrapped_vk, recovery_blob, vk_version, devices}` |
| Vault 有効化 | POST | `/api/vault/keys` | 必須 | `{current_srp, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256", iterations:600000}, wrapped_vk, recovery_blob}` → `{enabled:true, vk_version:1, device_id:null}`。誤パスワード 401 でセッションを破棄しないため `authedCall` を通さない（Cookie は送信） |
| Vault 鍵ローテーション | PUT | `/api/vault/keys` | 必須 | `{current_srp, vk_version, salt, recovery_salt, kdf_params, wrapped_vk, recovery_blob, theia_session_keys:[{id, item_key_wrapped, item_key_wrapped_before}]}` → `{enabled:true, vk_version: current+1}`。`authedCall` を通さない。409 は `KEY_CHANGED` として再ロック |
| Theia セッション鍵インベントリ | GET | `/api/theia/sessions?keys=1` | 必須 | `{sessions:[{id, item_key_wrapped, vk_version}]}`。ローテーション前に全セッションが現在の `vk_version` と一致することを確認（`authedCall`）。Theia 自体は別アプリ分離予定で、本アプリは鍵ローテーション用の参照のみ |
| Vault アイテム一覧 | GET | `/api/vault/items?kind=...` | 必須 | `{items:[{id, item_key_wrapped, payload, kind, vk_version, ...}]}`。kind は `post_draft` / `recommendation_profile` |
| Vault アイテム保存 | PUT | `/api/vault/items/:id` | 必須 | `{item_key_wrapped, payload, kind, vk_version}`。409 は鍵バージョン不一致（`KEY_CHANGED` → 再ロック） |
| Vault アイテム削除 | DELETE | `/api/vault/items/:id?vk_version=...` | 必須 | 404 は無視 |
| Vault アイテム一括削除 | DELETE | `/api/vault/items?kind=...&vk_version=...` | 必須 | 404 は無視（下書き全削除） |
| ユーザープロフィール | GET | `/api/users/:username` | 任意 | `{user: {...}}` |
| プロフィール編集 | PATCH | `/api/users/me` | 必須 | multipart: `display_name`(≤50), `bio`(≤200), `name_color`(空で解除、Flaxia+ / admin 限定、12 色パレット), `equipped_title_id`(空で解除、所有称号のみ), `header`(≤5MB JPEG / PNG / GIF / WebP), `remove_header=true` → `{user}` |
| アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ（≤5MB、JPEG / PNG / GIF / WebP）→ `{success, avatar_key?}` |
| 称号一覧（自分） | GET | `/api/titles/me` | 必須 | `{titles:[{id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped}], equipped_title_id}` |
| 称号装備（単独） | PUT | `/api/titles/me/equipped` | 必須 | `{titleId: string\|null}`（明示 `null` で解除）。ProfileEdit は multipart の `equipped_title_id` に統合 |
| ゲーム称号作成（ゲーム作者） | POST | `/api/titles/game` | 必須 | `{postId, titleId, name, nameJa?, description?, descriptionJa?, icon?}` → 201/200 `{title, created}`。ゲーム投稿の `CREATE_TITLE` から呼ぶ |
| ゲーム称号付与（プレイヤー） | POST | `/api/titles/game/award` | 必須 | 同上のボディ（`name` 必須）。冪等。ゲームスコープの称号のみ、プラットフォーム既存称号は対象外 → `{title_id, awarded:true}`。ゲーム投稿の `AWARD_TITLE` から呼ぶ |
| フォロー | POST | `/api/users/:username/follow` | 必須 | `{following: true, followers_count, following_count}` |
| フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | `{following: false, ...}` |
| フォロワー一覧 | GET | `/api/users/:username/followers?limit=<1..50>&cursor=...` | 任意 | `{users:[User], next_cursor, has_more}`（snake_case）。公開の任意認証で `authedCall` を通さない。プロフィールのフォロワー一覧シートで使用 |
| フォロー中一覧 | GET | `/api/users/:username/following?limit=<1..50>&cursor=...` | 任意 | `{users:[User], next_cursor, has_more}`（snake_case）。公開の任意認証で `authedCall` を通さない。プロフィールのフォロー中一覧シートで使用 |
| 通知一覧 | GET | `/api/notifications` | 必須 | `{notifications: [...], unread_count}`。画面表示中は 60 秒ポーリング、バックグラウンドは WorkManager が 15 分間隔で取得 |
| 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | 一括既読 |

### 外部 Web / WebView URL

| 用途 | URL | 備考 |
|---|---|---|
| ゲームプレイヤー（レガシー SWF） | `https://flaxia.app/api/ogp-player/<postId>` | `Post.swfKey` が `swf/` で始まる場合。Ruffle を unpkg から読み込み、`https://flaxia.app` 既定ポート GET の main-frame のみ Cookie なしクライアントで CSP を除去（取得失敗は合成 502） |
| ゲームプレイヤー（zip / HTML / wvfs） | `https://flaxia.app/game-loader/player?post=<postId>`（バージョン選択時は `&v=<versionId>`） | フォーカスモード JS + ゲームブリッジ JS を注入。トップレベルは公式 `https://flaxia.app`。`shouldInterceptRequest` / Service Worker（`https://flaxia.app` 既定ポートへのリテラル GET のみ、パスは最大 5 回デコード検証）が `/game-loader/*` と完全一致の `/sdk/game.js` `/sdk/multiplayer.js` を `https://sandbox.flaxia.app` から Cookie なしクライアント（10 秒、リダイレクト無効）でプロキシし、ヘッダは自前生成のみ（上流の CSP 等はコピーしない）、取得失敗は 502 を返す（SDK は無改変 / byte-identical）。本文 16MB 上限、イン・メモリキャッシュ（HTML 5 分 / 静的・SDK 30 分、最大 64 件 AND 合計 64MB、static/SDK のみ stale フォールバック）、Service Worker は参照カウントで最初のサンドボックス WebView から登録 / 最後の破棄で解除（スコープ `https://flaxia.app/game-loader/`）しローカルキャッシュ再生（`game-shell.html`）/ WVFS フォールバック対応。マルチプレイはネイティブ WebSocket。WebView のセッション Cookie 同期なし・読み込み前 / 破棄時に全 Cookie 削除 + flush、`session` 失効、サードパーティ Cookie 拒否、Crowd バックグラウンド無効時のみ `acceptCookie(false)` |
| アーケード共有 | `https://flaxia.app/arcade/<postId>` | 共有アクションから外部ブラウザで開く（`util/PostShare.kt` の `arcadeUrl` と同じ形式） |
| 投稿共有リンク | `https://flaxia.app/thread/<postId>` | 投稿カードの共有ダイアログで表示・コピー・共有シートへ渡す（`util/PostShare.kt` の `postUrl`） |
| 課金 / プラン管理 | `https://flaxia.app/settings?category=billing` | 設定タブの「Flaxia+ / 課金プラン」行からシステムブラウザ（`Intent.ACTION_VIEW`）で開く。アプリ内 WebView / 課金 API は使わない |
| Crowd 同意設定 | `https://flaxia.app/settings?category=crowd` | 同意シートの WebView で表示。ログイン時にセッション Cookie を同期し、破棄時に削除 |
| Crowd バックグラウンドノード | `https://flaxia.app/?crowd_bg=minimal`（失敗時フォールバック `https://flaxia.app/`） | オフスクリーン WebView の `shouldInterceptRequest` が main-frame（`request.isForMainFrame`）かつリテラル GET / 既定ポート / パス `/` / クエリ完全一致のときだけ最小ブートストラップ HTML を返し、ピン留めした `/crowd/v0.11.7-0/index.js` で `@flaxia/node` を初期化（保存済み同意で自動起動。エントリ / フォールバックリテラルはエスケープ済み、`console.error` は静的安全メッセージのみ）。失敗時は通常 SPA へフォールバック。背景 WebView では画像 / フォント / メディアを 204 で遮断 |

補足:

- **ページネーション**: `cursor` に前回レスポンスのページネーション値を指定します。投稿一覧（`/api/posts`、`/api/tags/:tag/posts`、`/api/bookmarks`、`/api/freshs`）は `limit` 最大 50、`/api/posts` は `next_cursor`（snake_case）、保存一覧・タグ投稿は `nextCursor`（camelCase）をそのまま渡します。おすすめのクライアントランキングはバッチ（`limit=40`）をキューに溜めてページ単位で返し、ID で重複排除・世代ガードで古い応答を破棄します。アーケードはログイン中は `recommended=true`、未ログインは `offset` / `token` を次ページに渡します。
- **画像 URL**: 添付画像は `/api/images/{r2_key}`、アバターは `/api/images/{avatar_key}`（`avatar_key` が `null` の場合は `/api/images/default-avatar`）、ヘッダーは `/api/images/{header_key}`。その他の添付は `/api/audio/...`、`/api/video/...`、`/api/documents/...` です。サムネイル（`thumbnail_key` / ゲーム）、アンケート画像（`imageKey`）、レガシー `gifKey` は共通ヘルパー（`util/MediaUrls.kt`）で生成します。API が返す相対 / 絶対 URL（スタンプ画像 `stamp_url`・スタンプ `url`・称号アイコン等）は `MediaUrls.resolveUrl` で解決します。
- **メディアアップロード**: 投稿は `POST /api/posts/prepare` → `PUT uploadUrl`（25MB 以下）または `PUT uploadUrl?uploadId=...&part=...&parts=...` → `PUT ...&finalize=1` → `POST /api/posts/commit` の順。返信は `POST /api/posts/:id/replies/prepare` → PUT（またはチャンク + finalize）→ `POST /api/posts/:id/replies/commit`（`gifKey` を指定、添付は 1 件）。アバターは `POST /api/users/me/avatar` に生バイナリを送信します。コミット時の添付要素は `{key, kind}` で、投稿 DTO の `attachments[].r2_key` とはフィールド名が異なります。`MediaUploader` は上限付き読み込み（`BoundedRead`）、順次アップロード、`IOException` / 5xx を最大 3 回リトライ、`UploadTooLargeException` / `UploadReadException` を扱います。プレサインドストレージへの PUT は `authedCall` を通さず、ストレージの 401 でセッションを破棄しません。
- **検索 / アーケード**: 検索は `/api/search/v2`（`tab=posts` / `users` / `games`）とタグ別 `/api/tags/:tag/posts` を使い、画面では投稿 / ユーザー / ゲームの 3 タブを提供します（タグ専用タブはなし）。投稿タブではクエリ空のとき `GET /api/tags/trending?recent_count=100` のトレンドパネル、`#tag` の単一トークンはタグ投稿 API（`nextCursor` ページネーション、`#tag` ヘッダー、`#` のみは入力を促す、空白を含む `#` は通常検索）、それ以外は `/api/search/v2` を使います。入力中の `@` / `#` は 280ms デバウンスで `GET /api/users/suggest?q=&limit=10` / `GET /api/tags/suggest?q=&limit=10` の候補チップを表示し、タップでユーザーは `@` なしユーザー名 + ユーザータブ、タグは `#tag` + タグ投稿検索を実行します。検索実行時の `@name` はユーザータブへ切り替えて `@` を除去し、明示的なタブ選択は尊重します。検索履歴は `RecentSearchesStore`（`flaxia_search_prefs`、最大 10 件、新しい順、完全一致重複排除）で保持し、クエリ空時に検索バー下へ表示（個別削除 / 確認付き全削除 / タップ復元）します。結果は `PullToRefreshBox` で更新でき、取得エラーはパネル内に非ブロッキング表示します。アーケードは本家風の全画面縦スワイプフィード（`VerticalPager`）で、ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset` で `GET /api/games`（レスポンスは camelCase）を取得します。Fresh / Bookmark は `PostRepository` 経由、コメントはスレッド、共有は `https://flaxia.app/arcade/<postId>` を外部ブラウザで開きます。Fresh / コメント / Bookmark の件数と contentDescription は `formatCount` 表記、引っ張って更新は 1 ページ目のみの best-effort（トップバーの更新ボタンと手動進捗バーは撤去）です。ゲームプレイヤーは投稿メタデータから SWF かサンドボックスかを判定し、ホスト許可リスト（`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app`）外は外部ブラウザへ委譲します。サンドボックスモードでは `GET /api/posts/:id/versions` のバージョン履歴から最新または `?v=<versionId>` を選んで再読み込みできます（SWF では非表示、取得エラーは無視）。WebView は JavaScript / DOM Storage / フルスクリーン対応、`allowFileAccess` / `allowContentAccess` 無効、ライフサイクル pause / resume、スクロールバー / 長押し無効、エラーオーバーレイ（再試行 / 外部ブラウザ）を備えます。GamePlayer 側の再読み込み UI は従来どおり維持しています。
- **動画コメント / メディアアンカー**: 動画添付を含むスレッドのルート投稿では「動画コメント」パネルを開けます（`ThreadViewModel` はリポジトリ経由のみで `FlaxiaApi` を直接呼ばず、手動ログアウトも行いません）。トップバーの切替 / 戻る、複数動画チップ、最新 500 件の一覧 + 引っ張って更新（`refreshVideoComments()`、トップバーの更新ボタンは撤去）、読み込み / エラー / 空表示、時間（`MediaAnchorFormat.formatMediaTime`）・位置・色・ユーザー名・相対時刻・自分のコメント表示を備えます。`PostCard` には `VideoEmbed`（プラットフォーム `VideoView` の 16:9 インライン再生、初期再生なし）と `AudioEmbed`（`MediaPlayer`、自動再生なし）があり、`VideoEmbed` は `PostRepository.getMediaComments` をベストエフォートで取得して再生位置 ±2000ms のコメントを静的な積み重ねでオーバーレイ表示します（再生中 250ms ポーリング、最新 500 件、位置・色は `MediaAnchorFormat` 準拠）。本文 1–100 文字 + 再生位置（`ss` / `m:ss` / `h:mm:ss`、最大 3:00:00）+ 位置（流れる / 上 / 下）+ 色（デフォルト + 9 色）で送信すると、`PostRepository.createReply(..., media)`（`authedCall`）が `media` アンカー付き返信を投稿し、返信一覧と動画コメント一覧を更新します。`Post.media_anchor` は `MediaAnchor(attachmentKey, timeMs, position, color?)` としてパースし、PostCard に `▶ m:ss`（位置・色・contentDescription 付き）のバッジを表示します。`GET /api/posts/:id/media-comments` は公開の任意認証で `authedCall` を通さず、`limit` は 500〜1000（既定 500）、`after` でカーソル指定可能です。
- **リアクション / スタンプ**: 投稿カードに既存のリアクション（`stamp_url` があれば画像表示）を表示し、ピッカーは 16 種の絵文字と `GET /api/stamps/all` のカスタムスタンプ（5 分キャッシュ）を表示します。スタンプ選択時は `{emoji: ":name:"}` をリアクショントグルへ送信します。
- **メディア / 共有 / 引用 / カウント**: 投稿カードのアクションは返信 / Fresh / Reload / Bookmark / 共有 / 引用の 6 等分で、本文との間に区切り線を置きません。共有ダイアログは `PostShare.postUrl(postId)`（`https://flaxia.app/thread/<id>`）を表示し、`ClipboardManager` でコピー、`Intent.ACTION_SEND` のシステム共有シート、引用投稿への案内を提供します。`PostShare.generateShareText(text, 280)` は改行・連続空白を 1 スペースへ正規化し、トリム後 280 文字で省略記号を付けます（`PostShare.arcadeUrl(id)` は `https://flaxia.app/arcade/<id>`）。引用ダイアログは引用元プレビュー + 本文 1–200 文字（カウンター表示）で、`PostRepository.createPost(text, quotedPostId)` / `createScheduledPost(..., quotedPostId)` / `commitPost(..., quotedPostId)` に camelCase の `quotedPostId` を渡し、null は JSON に含めません。予約投稿の編集（再作成）は元投稿の `quotedPostId` を引き継ぎます。カウントは `CountFormat.formatCount(Long / Int)` で `1.0k` / `1.0M` / `1.0B`（`HALF_UP`、1000 未満は生値、負値は 0）に整形し、投稿アクション / リアクション / アンケート / プロフィール統計 / 通知 / アーケードに適用します。画像は 1 枚なら 16:9 全幅、複数なら `LazyRow` の角丸カルーセル + `1/N` オーバーレイで、タップで全画面 `MediaViewer`（`HorizontalPager`、ピンチ / パン / ダブルタップズーム、閉じる / 戻る、ページインジケータ）を開きます。動画 `VideoEmbed`（プラットフォーム `VideoView`、16:9、初期再生なし、タップ / オーバーレイで再生切替、ライフサイクル pause、破棄時 `stopPlayback`、エラー UI、再生位置 ±2000ms の静的なコメントオーバーレイを 250ms ポーリング）と音声 `AudioEmbed`（`MediaPlayer`、自動再生なし、再生 / 一時停止 / 進捗 / 時間 / エラー / ライフサイクル pause / release）をサポートします。ドキュメント添付は種類ラベル + `filenameForKey` のファイル名カード、リンクプレビューは全幅枠付きカード（画像 84dp・最大高 168dp・2 行テキスト・サイト名・外部ブラウザ）です。ExoPlayer は使用せず、自動再生・先頭フレームシーク・流れるダンマクはありません。
- **メディア / 共有 / 引用 / カウント（検証と保存）**: `util/ComposerText.kt` は `@`（ASCII `[A-Za-z0-9_]`）と `#`（文字・数字・`_`・`-`、空白または先頭を区切り）の `CompletionToken` / `CompletionEdit` を扱い、`activeCompletionToken` と `applyCompletion`（候補の自動プレフィックス / 末尾スペース）を提供します。`util/RecentSearches.kt` の `RecentSearchesStore(context)` は専用 `SharedPreferences` `flaxia_search_prefs` のキー `recent_searches` に `MAX_ENTRIES = 10` 件を新しい順・完全一致重複排除で保存し（`encode` / `decode` / `updateHistory`）、検索画面のクエリ空時リストに使います。検索候補のデバウンスは 280ms（検索画面、`@` ユーザーは `GET /api/users/suggest`、`#` タグは `GET /api/tags/suggest`、いずれも上限 10）、タイムラインコンポーザー内は 250ms（上限 8、ユーザーは `UserRepository.getUserSuggestions`、タグは `SearchRepository.suggestTags`）です。`util/PostShare.kt` は上記の共有 URL と共有テキスト整形を提供します。
- **プロフィールフォロー一覧**: `GET /api/users/:username/followers` / `following` は公開の任意認証（`authedCall` を通さず 401 でセッションを破棄しない）で、レスポンスは `UserListPage(users, nextCursor, hasMore)`（ワイヤーは snake_case の `next_cursor` / `has_more`、`limit` は 1..50）。`ProfileFollowListSheet` は `ModalBottomSheet` でフォロー中 / フォロワーをタブ切替し、行ごとのフォロー / フォロー解除は既存の認証必須トグル API を使います。行タップはシートを閉じて `onOpenProfile(username)`（`FlaxiaNavHost` から `ProfileRoutes` のプロフィール画面へ接続）を呼び、自分自身の行はボタンを出しません。未ログイン時はログイン案内、401 / ネットワークエラーは `toUserMessage` で表示します。
- **設定画面（グループ化刷新）**: `SettingsComponents.kt` の統一カード / セクション見出し / 行コンポーネントで、セクション順を アカウント → 表示 → 通知 → Vault → カスタムスタンプ → Flaxia Crowd → サポート → アプリ情報 に統一しました。Vault は状態ピル（未有効 / ロック中 / 解除済み）+ ロック中ヘッダー、スタンプは件数ヘッダー + `:name:` + 区切り線付き一覧、Crowd は説明カード + バックグラウンドトグル + 同意 / 実行状態を表示します。既存の機能・ダイアログ・外部リンク（Flaxia+ / 課金プランを含む）は維持しています。
- **更新操作の統一**: タイムライン（全タブ + 下書きパネル）、スレッド（フィードと動画コメントパネルを個別）、保存済み一覧、予約投稿、プロフィール、検索結果、通知、アーケード（1 ページ目のみ、best-effort）は `PullToRefreshBox` による引っ張って更新へ統一し、トップバーの手動更新ボタンを撤去しました。空 / エラー状態もスクロール可能な `PullToRefreshBox` 内に置き、更新できるようにしています。GamePlayer は独自の再読み込み / 更新 UI を維持します。
- **リンクプレビュー / 通報 / バグ報告**: プレビューカードはログイン中・非コンパクト・本文に http(s) URL がある場合のみ表示し、インメモリキャッシュ（最大 100 件）を使います。通報ダイアログは自分の投稿以外でオーバーフローメニューから開きます。バグ報告は設定画面のサポート行から開き、ログイン必須・公開同意必須で、スクリーンショットと診断情報の同意チェックを備えます。
- **プロフィール / 称号**: プロフィール画面は 176dp カバー（画像または緑グラデーション、角丸ボトム）+ 102dp リング内 96dp アバター、表示名 / バッジ / 称号 / 表示名色、横 3 列の統計カード（フォロー中 / フォロワー / 投稿数、`formatCount`、統計から `ProfileFollowListSheet`、`onOpenProfile` で他のプロフィールへ遷移）を表示し、`PullToRefreshBox` で更新します（`ProfileViewModel.isRefreshing` / `profileState` はコンストラクタ・factory 不変）。プロフィール編集は multipart `PATCH /api/users/me` を使用し、保存後に `GET /api/me` で認証状態を更新します。表示名色は Flaxia+ / admin 限定で、非 Plus に 403 `plus_required` が返ります。称号は所有済みのものから選択し、`PUT /api/titles/me/equipped` は `{titleId: string|null}` を明示的に送れるようになっています（画面保存は multipart）。ゲーム投稿の `CREATE_TITLE` / `AWARD_TITLE` は `POST /api/titles/game`（ゲーム作者）/ `POST /api/titles/game/award`（ログイン中プレイヤー、冪等、ゲームスコープ）を呼び、成功時に `TITLE_CREATED` / `TITLE_AWARDED {titleId}` をゲームへ返して Toast を表示します。失敗時は `TITLE_ERROR {code, message, titleId?}`（サーバーの `errorCode` が `^[A-Za-z][A-Za-z0-9_]{0,63}$` に一致すれば優先し、なければ HTTP ステータスから `400→INVALID_TITLE` / `401→UNAUTHENTICATED` / `403→FORBIDDEN` / `404→POST_NOT_FOUND` / `409→TITLE_CONFLICT` / `429→RATE_LIMITED` / その他 `INTERNAL` にフォールバック）を返します。プラットフォーム既存称号のクレームや管理者向け API はありません。
- **Vault / 下書き / おすすめ**: Vault は `/api/vault/keys` のエンベロープから PBKDF2-HMAC-SHA256（UTF-8 パスワード、既定 600,000 反復、導出は 1〜10,000,000、エンベロープは 100,000〜10,000,000）で KEK を導出し、AES-GCM で Vault Key（VK, 32 bytes）を展開します。AAD コンテキストは `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1`（リカバリー）、アイテム鍵 `flaxia.vault.itemkey.v1:<itemId>`、ペイロード `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式は `base64(iv).base64(ciphertext)`（標準 base64、salt 16 bytes、IV 12 bytes）。VK はメモリ内のみに保持し、ロック・ログアウト・ユーザー名変更時に `fill(0)` でゼロ化します（永続化しない）。鍵状態は鍵世代カウンタと同期して更新し、ロック / ログアウト後に遅れて完了した解除は採用しません（stale unlock を破棄）。Vault の有効化（`Disabled` 状態の「Vault を有効化」）とエンベロープローテーション（`Unlocked` 状態の「鍵をローテーション（リカバリーフレーズ再生成）」）は、24 語 BIP-39 リカバリーフレーズ（埋め込み 2048 語英語ワードリスト `util/Bip39.kt`、12/15/18/21/24 語生成・NFKD 正規化・チェックサム検証）と、現在パスワードによる SRP-6a 再認証（`util/Srp.kt`、2048-bit 群 / SHA-256 / KDF `sha256-v1`・`pbkdf2-600k-v2` 既定、`POST /api/auth/reauth/start` → `{challenge_id, A, M1}` 標準 Base64）を使います。有効化は `POST /api/vault/keys`（`vk_version:1`、デバイスペアリングなし）で VK をメモリ保持し `Unlocked(1)` にします。ローテーションは同じ VK を保持したまま新フレーズ + 新 salt で再ラップし、`GET /api/theia/sessions?keys=1` のセッション鍵インベントリ（`item_key_wrapped_before` は現在値と同一）を添えて `PUT /api/vault/keys` で `vk_version` を進め（サーバーが vault_keys / vault_items / Theia セッションのバージョンを更新）、`Unlocked(newVersion)` に更新してプロファイルキャッシュを破棄します。誤パスワード 401 は `WRONG_PASSWORD`、409 は `KEY_CHANGED` として再ロックし、`POST/PUT /api/vault/keys` は `authedCall` を通さず（Cookie は送信）誤パスワード 401 でアプリのセッションを破棄しません。パスワード / フレーズは送信直後・ダイアログ破棄時にクリアし、コピーしたリカバリーフレーズは破棄 / 再生成時にクリップボードからもベストエフォートで消去し、ログ・永続化しない。操作中に鍵世代 / バージョンが一致しなくなった場合は `refreshStatus()` で再同期し、`LOCKED` メッセージで再ロックする。既存のリカバリーフレーズによるロック解除は NFKD 正規化 + 12/15/18/21/24 語の語数チェック + AEAD 失敗判定（`WRONG_RECOVERY_PHRASE`）を維持します。解除ダイアログは送信直後にパスワード / リカバリーフレーズ入力をクリアします。下書きは kind `post_draft`、ID は `VaultCrypto.newItemId()`（16 バイトの base64url、`^[A-Za-z0-9_-]{10,40}$`）、保存上限 20 件、暗号化ペイロードは Web 互換 JSON `{"format":1,"kind":"post_draft","value":{"id","text","savedAt","visibility"}}`（visibility は `public` / `unlisted` / `private` / `direct`、既定 `public`、未知値は `private`）。`listDrafts` は壊れた / 復号不能な項目を項目単位でスキップし（`KEY_CHANGED` / `Cancellation` は伝播）、復号できた全下書きを `savedAt` 降順で返します（UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`）。アプリからの下書き保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは `loadDraft` がコンポーザーを開かず、日本語メッセージ（限定公開 / 非公開 / ダイレクト）で読み込みを拒否します（削除 / すべて削除は可能）。推薦プロファイルは `reco-profile-v1` に暗号化保存し、再構築プロファイルは 768 次元を必須として不一致を破棄し、ソースベクトル / スコアは端末外へ送らず、プロファイルベクトルもローカルのみでランキングに使用します。
- **マルチプレイ / Crowd**: マルチプレイは `GamePlayerScreen` のサンドボックスローダーに注入する `@JavascriptInterface` の `FlaxiaAndroidGame.send(token, json)`（メインスレッド。ページごとに `SecureRandom` で生成するトークンを定数時間比較し、256k 文字超の payload を拒否）と `GAME_BRIDGE_JS` で起動します。`window.message` は `origin === 'null'` かつ `event.source` がゲーム iframe の `contentWindow` に一致するものだけを受理し、許可タイプ（`MULTIPLAYER_*` / `CREATE_TITLE` / `AWARD_TITLE` / `POST_SCORE` / `REQUEST_IDENTITY` / `REQUEST_FULLSCREEN` / `REQUEST_FRESH` / `REQUEST_COMPOSE`）を JSON のまま転送します。`REQUEST_FULLSCREEN` は `FULLSCREEN_GRANTED`（`FULLSCREEN_DENIED` ヘルパーもあり）、`REQUEST_FRESH` はログイン中のみ `PostRepository.toggleFresh(postId)` で `FRESH_GRANTED` / 未ログイン・失敗で `FRESH_DENIED` + Toast、`REQUEST_COMPOSE {text?}` はログイン確認後に 200 文字へ切り詰めた本文をプリフィルした投稿ダイアログを開き、送信で `PostRepository.createPost`（失敗時はダイアログ維持、キャンセルは投稿せず、上流 `openComposer` は応答を返さないためゲームへ応答しない）。ネイティブからの返信は `window.__flaxiaDispatchToGame(msg)` が iframe へ `postMessage(obj, '*')` します。`MultiplayerSession` は `MULTIPLAYER_CONNECT {gameId, roomId?}` でルーム参加（`roomId` なしはルーム作成 → 参加）→ socket-ticket（60 秒 TTL）→ `wss://flaxia.app` + `wsUrl` + `?ticket=...` の OkHttp WebSocket 接続を行い、ソケット開始時に `MULTIPLAYER_P2P_STATE {state:"disconnected"}` を 1 回通知、120 秒ごとに `{"type":"request_state"}` を送信、サーバーの `signal` は無視します。`peer_data` は `{v:1,id,data}` の重複排除エンベロープで送受信し、チャット 500 文字・peer data 64KB・WS フレーム 128KB などの上限を適用します。世代ガードと同期化された状態で、切断 / 破棄時はソケットを閉じて（best-effort で退室）`dispose()` を行います。チケット / URL はログ出力せず、WebView へのセッション Cookie 同期も行いません（読み込み前と破棄時に `flaxia.app` / `sandbox.flaxia.app` 向け `session` Cookie を host-only と `Domain=flaxia.app` で失効させ、`CookieManager.removeAllCookies` + `flush()` で全 Cookie を削除し、サードパーティ Cookie を拒否します。Crowd バックグラウンド有効中は認証を壊さないため `acceptCookie(false)` にせず、無効時のみプレイヤー表示中 `acceptCookie(false)` にして破棄時に元の値へ戻します）。`POST_SCORE {score, label}` は有限 0〜1e9・label ≤64 を検証して `POST /api/multiplayer/scores`（`gameId = postId`）に送信し `SCORE_SUBMITTED {score, label}` を返し、`REQUEST_IDENTITY` は `PLAYER_IDENTITY`（ユーザー ID / ユーザー名 / 表示名 / アバターキー / 装備称号、未ログインは null）を返します。`CREATE_TITLE` / `AWARD_TITLE` はゲーム投稿のゲーム作者 / ログイン中プレイヤーとしてのみ称号を作成・獲得し（`POST /api/titles/game` / `POST /api/titles/game/award`、`TITLE_CREATED` / `TITLE_AWARDED` / `TITLE_ERROR`、プラットフォーム既存称号は対象外）、ゲーム SDK が `/sdk/game.js` / `/sdk/multiplayer.js` を読み込む場合、`shouldInterceptRequest` / Service Worker（`https://flaxia.app` 既定ポートへのリテラル GET のみ）が `https://sandbox.flaxia.app` から Cookie なしクライアント（`sdkFetchClient`、10 秒タイムアウト、リダイレクト無効）で取得してイン・メモリキャッシュ（HTML 5 分 / 静的・SDK 30 分 TTL、最大 64 件 AND 合計 64MB、static/SDK のみ stale フォールバック）で返します。本文は 16MB 上限（Content-Length 事前確認 + `readBytesBounded`、超過は 502 でキャッシュしない）、ヘッダは自前生成のみ（上流の CSP / CSP-Report-Only / X-Frame-Options / Set-Cookie はコピーしない）、取得失敗は WebView へフォールバックせず 502 を返します。SDK は無改変（byte-identical）で、オリジン書き換えは行いません。同じプロキシ / 許可リストを使う `ServiceWorkerClient` は最初のサンドボックス WebView で参照カウント付きで登録し、最後の破棄で `setServiceWorkerClient(null)`（失敗時は無害な GET 専用プロキシが残る）で解除して `/game-loader/sw.js` を `flaxia.app` で提供し、スコープ `https://flaxia.app/game-loader/` の Service Worker がローカルキャッシュ再生（`game-shell.html` iframe、`mode: cache`）と WVFS フォールバック（`mode: wvfs`）を担います。`/api/*` は `flaxia.app` へそのまま通信します。Crowd は設定画面のトグルでオプトインし、同意未確認時は公式 Crowd 設定ページの同意シートを表示します（`CookieStore.sessionCookieValue()` を WebView CookieManager に `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` で同期し、flush 後に破棄時の `session=; Max-Age=0; ...` で削除、値はログに出しません）。バックグラウンド実行は `CrowdBackgroundService`（`specialUse` フォアグラウンドサービス、常駐通知「Flaxia Crowd を実行中」+ 停止アクション、WakeLock、オフスクリーン WebView）が担い、背景 WebView は `https://flaxia.app/?crowd_bg=minimal` の main-frame 要求に対してのみ in-app の最小ブートストラップ HTML（ピン留めした `/crowd/v0.11.7-0/index.js` を dynamic import し `initFlaxiaNodeConsent()` → `setFlaxiaNodeHostManagedConsent(true)` → `initFlaxiaNode(config)`）を返し、通常 SPA を読み込まずにノードを起動します。同意が未設定 / 拒否ならバナーなしで待機し、import / 初期化エラー時は `https://flaxia.app/` へフォールバックします（エントリ / フォールバックリテラルはエスケープ済み、`console.error` は例外 / URL 詳細を含まない静的安全メッセージのみ）。背景 WebView では `flaxia.app` / `*.flaxia.app` の画像 / フォント / メディアリソースを 204 で遮断し（`/crowd/*` / `/api/*` は対象外）、外部ホスト（orchestrator / Hugging Face / CDN）はそのまま通します。通知タップは `open_settings` extra で設定タブを開きます。
- **バックグラウンド通知**: 設定画面の通知セクションのトグルで有効化すると WorkManager の 15 分間隔（ネットワーク接続時）の周期処理が `GET /api/notifications` を取得し、新着の未読通知があればローカル通知（チャンネル `flaxia_notifications`、通知 ID 1001）を表示します。Android 13 以降は `POST_NOTIFICATIONS` の実行時許可が必要です。Firebase / FCM は使用しません。
- **テーマ**: 設定画面のシステム / ライト / ダークは `AppPreferences`（`flaxia_app_prefs`）に永続化され、`MainActivity` が即時に `FlaxiaPulseTheme` へ反映します。検索履歴は専用の `flaxia_search_prefs`（キー `recent_searches`）に保存します。
- **エラー**: レスポンスは `{"error":"message", "code"?: "..."}` 形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返ります。`ApiException.errorCode` は JSON の `code` を優先し（なければ `error`）、`message` は `error`（なければ HTTP ステータステキスト）です。403 `plus_required` / `title_not_owned`、409 スタンプ重複 / Vault 鍵バージョン不一致（`KEY_CHANGED` → 再ロック）、429 レート制限、バグ報告・称号の各エラーコードは画面ごとに日本語メッセージへ変換します。Vault の `WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `NOT_FOUND` / `NETWORK` も日本語メッセージで表示します。
- **予約投稿**: 作成時に `util/ScheduledTime.kt` で厳格な ISO 8601（タイムゾーン必須）・妥当な日時・未来・最大 365 日先を検証し、UTC `.SSSZ` に正規化して送信します。送信後はメッセージ「予約投稿しました」を表示し、タイムラインは即時更新しません（予約投稿一覧に反映）。編集（「編集」→ `EditScheduledDialog`）はサーバーに編集 / 再スケジュール API がないため、クライアント側で新しい予約投稿を作成して元の予約投稿を削除します（開始時 / commit 前 / 削除前に `isStillScheduled` を再確認し、競合時は新規作成した投稿をベストエフォートでロールバックして 409 `old_not_scheduled`、元投稿削除の 404 は許容。添付は順序どおりダウンロードし `MediaTypes.sniffContentType` で Content-Type を判定してから `MediaUploader` で再アップロード、一時ファイル / 作業ディレクトリは finally で掃除、テキスト / 日時は再検証、削除失敗時は一覧を再同期）。引用投稿の予約時は `quotedPostId` を commit と編集時の再作成へ引き継ぐ。
- **User-Agent**: 全リクエストに `User-Agent: FlaxiaPulse/<version>` を付与します。
- **パフォーマンス / 画像 / Compose**: `AppContainer.httpClient` は `ConnectionPool(8, 5, TimeUnit.MINUTES)` を設定し、認証 API 応答の HTTP ディスクキャッシュは持ちません。`FlaxiaPulseApp` が Coil 3 の `SingletonImageLoader.Factory` を実装し、メモリキャッシュ（RAM の 20%）、ディスクキャッシュ（`cacheDir/image_cache`、100MB）、共有 OkHttpClient の `OkHttpNetworkFetcherFactory(callFactory = { httpClient })` を設定します（`container` 未初期化時のフォールバック `OkHttpClient` には connect 15 秒 / read 30 秒 / write 30 秒のタイムアウトを設定）。`AppContainer` は認証状態の購読でログアウト / ユーザー名変更時に `clearAccountScopedState()` を呼び、Vault ロック、`CrowdBackgroundController.stopForAccountChange`（`background_enabled=false` / `consent_confirmed=false` / サービス停止 / 通知 ID 2001 キャンセル）、`util/WebViewStorageCleanup.kt` による WebView データ削除（メインスレッドで `CookieManager.removeAllCookies` + flush、`WebStorage.deleteAllData`、`WebViewDatabase.clearFormData`）、Coil のメモリ / ディスクキャッシュクリア（`clearImageCaches()`、`Dispatchers.IO`）を行い、アカウント間で画像・WebView データを持ち越しません。WebView の HTTP キャッシュは明示的にクリアしません（ゲームプレイヤーはセッション Cookie を同期せず、Crowd 同意シートは破棄時にセッション Cookie を失効させます）。`CookieStore.saveFromResponse` はリクエストホストが `flaxia.app` / `*.flaxia.app`（大文字小文字無視）の場合のみ Cookie を保存し（送信は Domain マッチ）、Coil のリンクプレビュー画像等の外部ホストから Cookie を書き込ませません（`CookieStoreDomainTest` で検証）。Compose 側は不要な再コンポーズを避けるため、整形済み日時 / 添付ラベル / ヘッダー画像 URL / 凍結通知などの文字列を `remember` し、アーケードの終端表示を `derivedStateOf` で判定します。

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
│       │   │   ├── MainActivity.kt          # 単一 Activity・ディープリンク / 通知タップ / Crowd 通知タップ受信・テーマ購読
│       │   │   ├── crowd/                   # CrowdBackgroundController.kt / CrowdBackgroundService.kt / CrowdMinimalBootstrap.kt
│       │   │   ├── data/
│       │   │   │   ├── api/
│       │   │   │   │   ├── FlaxiaApi.kt     # HTTP エンジン（OkHttp）
│       │   │   │   │   ├── Json.kt          # FlaxiaJson 設定・共有シリアライザ
│       │   │   │   │   ├── ApiException.kt  # エラー変換
│       │   │   │   │   ├── PostModels.kt / UserModels.kt / NotificationModels.kt / AuthModels.kt  # PostModels に MediaAnchor / MediaComment / MediaCommentsResponse / GameVersion / GameVersionsResponse を含む
│       │   │   │   │   ├── GameModels.kt    # ArcadeGame / ArcadeGamePage（camelCase）
│       │   │   │   │   ├── SearchModels.kt  # SearchResponse / TagPostsPage / TrendingTag / SuggestedTag / TrendingTagsResponse / TagSuggestionsResponse
│       │   │   │   │   ├── ExtrasModels.kt  # LinkPreview / Report / BugReport / Stamp
│       │   │   │   │   ├── RecommendationModels.kt / VaultModels.kt / MultiplayerModels.kt
│       │   │   │   │   ├── PostApi.kt / UserApi.kt / NotificationApi.kt / AuthApi.kt / GameApi.kt / SearchApi.kt / ExtrasApi.kt / RecommendationApi.kt / VaultApi.kt / MultiplayerApi.kt  # API 拡張
│       │   │   │   ├── auth/                # PKCE・CookieJar・認証状態（AuthManager）
│       │   │   │   ├── preferences/         # AppPreferences.kt（ThemeMode 永続化）
│       │   │   │   ├── multiplayer/         # MultiplayerProtocol.kt / MultiplayerSession.kt（WS プロトコル変換・接続・120 秒ハートビート）
│       │   │   │   ├── vault/               # VaultCrypto.kt（PBKDF2-HMAC-SHA256 / AES-GCM プリミティブ）、VaultManager.kt（状態・VK メモリ保持・下書き・推薦プロファイル・有効化 / ローテーション）
│       │   │   │   └── repository/          # AuthCall / Auth(api 依存) / Post / User / Notification / Game / Search / Extras / Recommendation / Vault / Multiplayer Repository、MediaUploader
│       │   │   ├── ui/
│       │   │   │   ├── theme/               # Material 3 テーマ
│       │   │   │   ├── navigation/          # FlaxiaNavHost（統合担当、4 タブボトムバー: ホーム / アーケード / 通知 / 設定、scheduled ルート）
│       │   │   │   ├── components/          # Common.kt / PostCard.kt（編集・削除・通報・リアクション・投票・ゲーム・引用・共有、6 等分アクション）/ PostExtras.kt（リンクプレビュー・通報・共有 / 引用ダイアログ・スタンプピッカー）/ MediaViewer.kt（全画面画像ビューア）/ VideoEmbed.kt（VideoEmbed / AudioEmbed）
│       │   │   │   ├── timeline/            # TimelineScreen / ViewModel / Routes / TimelineDraftsPanel（3 タブ・導線バー / FAB・コンポーザーモーダル + @/# 候補・添付投稿・予約投稿・Vault 下書き）
│       │   │   │   ├── scheduled/           # ScheduledScreen / ScheduledViewModel / ScheduledRoutes（予約投稿一覧・今すぐ公開・削除・編集（削除 + 再作成））
│       │   │   │   ├── thread/              # ThreadScreen / ViewModel / Routes（添付返信・編集・削除・動画コメントパネルの個別引っ張って更新）
│       │   │   │   ├── profile/             # ProfileScreen / ViewModel / Routes / FollowListSheet.kt（カバー / 統計カード / フォロー・フォロワー一覧シート）
│       │   │   │   ├── notifications/       # NotificationsScreen / ViewModel / Routes（一覧・既読）
│       │   │   │   ├── account/             # ProfileEditScreen / ProfileEditViewModel（旧アカウント UIのファイル群は削除済み）
│       │   │   │   ├── settings/            # SettingsScreen / SettingsViewModel / SettingsRoutes / SettingsComponents.kt / BugReportDialog / StampSettingsSection / VaultSettingsSection
│       │   │   │   ├── crowd/               # CrowdSettingsSection（設定内 Crowd トグル + 同意シート）
│       │   │   │   ├── arcade/              # ArcadeScreen（縦スワイプフィード / 1 ページ目のみ引っ張って更新）/ ViewModel / Routes + GamePlayerScreen（4 引数、FlaxiaAndroidGame JS ブリッジ / GAME_BRIDGE_JS / ネイティブ WS マルチプレイ / 称号 / スコア / ID / ゲームローダー・SDK プロキシ / Service Worker キャッシュ）/ GamePlayerViewModel（SWF / フォーカス）
│       │   │   │   ├── search/              # SearchScreen / ViewModel / Routes（投稿 / ユーザー / ゲームの 3 タブ、`@` / `#` 候補、検索履歴）
│       │   │   │   └── saved/               # SavedScreen / ViewModel / Routes（ブックマーク / Fresh）
│       │   │   ├── util/                    # MediaUrls.kt / TimeFormat.kt / PostText.kt / BoundedRead.kt / LinkText.kt / NameColors.kt / UploadLimits.kt / RecommendationMath.kt / ScheduledTime.kt / Bip39.kt / Srp.kt / MediaTypes.kt / GameLoaderProxy.kt / MediaAnchorFormat.kt / WebViewStorageCleanup.kt / CountFormat.kt / ComposerText.kt / RecentSearches.kt / PostShare.kt
│       │   │   └── work/                    # NotificationPollScheduler.kt / NotificationPollWorker.kt
│       │   └── res/
│       │       ├── drawable/                # ic_*.xml（ic_arcade / ic_attach / ic_reply / ic_bookmark / ic_favorite / ic_repeat / ic_share / ic_quote / ic_play / ic_pause / ic_document / ic_stat_notification 等）
│       │       └── values/
│       │           ├── strings.xml          # 共通文字列（ナビゲーションラベル等）
│       │           ├── strings_components.xml
│       │           └── strings_*.xml        # feature 別（timeline / thread / profile / notifications / account / scheduled / arcade / search / saved / settings / vault / crowd / extras_settings）
│       └── test/java/io/github/mikan256/flaxiapulse/  # JVM 単体テスト群（モデル・PKCE・ユーティリティ・BIP39 / SRP・Vault 暗号 / 有効化 / ローテーション・推薦数学・予約投稿・再スケジュール・マルチプレイ・ゲームローダープロキシ・Crowd 最小ブートストラップ・アップロード・上流整合モデル / メディアアンカー整形・CountFormat / ComposerText / RecentSearches / UserSocialModels 等）
├── .github/
│   ├── workflows/android.yml                 # CI（testDebugUnitTest / assembleDebug / assembleRelease / lintDebug、成果物アップロード）
│   ├── workflows/release.yml                 # Release（v* タグ / workflow_dispatch でテスト・Lint・署名付き / 署名なしリリース APK を GitHub Release へ公開）
│   └── dependabot.yml                        # 週次 gradle / github-actions 更新（グループ化、自動マージなし）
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

> **注記:** 今回の UI/API 刷新バッチ（共有・引用、メディアビューア、検索 3 タブ、プロフィール統計 / フォロー一覧、設定画面グループ化刷新、引っ張って更新への統一）では `docs/screenshots/` の 11 ファイルを更新していません。以下の画像は刷新前の画面です。

### タイムライン（ライト）

<img src="docs/screenshots/timeline-light.png" width="360" alt="タイムライン（ライト）">

### タイムライン（ダーク）

<img src="docs/screenshots/timeline-dark.png" width="360" alt="タイムライン（ダーク）">

### スレッド

<img src="docs/screenshots/thread-light.png" width="360" alt="スレッド">

### プロフィール

<img src="docs/screenshots/profile-light.png" width="360" alt="プロフィール">

### 通知

<img src="docs/screenshots/notifications-light.png" width="360" alt="通知">

### 検索

<img src="docs/screenshots/search-light.png" width="360" alt="検索">

### アーケード

<img src="docs/screenshots/arcade-light.png" width="360" alt="アーケード（縦スワイプフィード）">

### ゲームプレイヤー

<img src="docs/screenshots/game-light.png" width="360" alt="ゲームプレイヤー">

### ゲームプレイヤー（レガシー SWF）

<img src="docs/screenshots/game-swf-light.png" width="360" alt="ゲームプレイヤー（レガシー SWF）">

### 設定 / ログイン（未ログイン）

<img src="docs/screenshots/settings-light.png" width="360" alt="設定 / ログイン（未ログイン）">

### カスタムスタンプピッカー

<img src="docs/screenshots/stamp-picker.png" width="360" alt="カスタムスタンプピッカー">

## 免責事項

本アプリは非公式のサードパーティ製クライアントであり、Flaxia および TeamFlaxia とは関係ありません。「Flaxia」の名称・コンテンツ・API はそれぞれの権利者に帰属します。API 仕様は予告なく変更される可能性があり、本アプリの利用は自己責任でお願いします。

## ライセンス

GNU Affero General Public License v3.0（AGPL-3.0）。詳細は [LICENSE](LICENSE) を参照してください。

Copyright (c) Flaxia Pulse contributors.
