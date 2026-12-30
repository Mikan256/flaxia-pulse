# Flaxia Pulse

Flaxia の公開 REST API を利用する軽量 Android クライアント（Kotlin + Jetpack Compose）。

**ステータス:** MVP・拡張フェーズ・第 2 拡張フェーズまで実装済み（実機での本番ログイン確認・リリース署名は準備中。一部機能に制限あり）

## 概要

Flaxia（<https://flaxia.app/>）の公開 REST API を利用し、タイムライン閲覧（おすすめ / フォロー中 / 全体の 3 タブ）、Vault と暗号化下書き、予約投稿、投稿・返信・リアクション・プロフィール・通知といった基本機能に加え、アーケード / ゲームプレイヤー（レガシー SWF 対応の縦スワイプフィード）、サンドボックスゲーム起点のマルチプレイ（公式 Web へのハンドオフ）、メディア添付（Flaxia+ プラン上限・チャンクアップロード対応）、投稿の編集・削除、絵文字 / カスタムスタンプリアクション、アンケート、リンクプレビュー、通報、検索、ブックマーク / Fresh 一覧、プロフィール編集（ヘッダー・表示名色・称号）、バグ報告、カスタムスタンプ管理、設定タブ（テーマ永続化・通知・Vault）、Flaxia Crowd のオプトイン・バックグラウンド参加を Android ネイティブ UI で提供する軽量クライアントです。Web アプリの全機能を再実装するのではなく、Android らしい操作感と軽量性を優先します。

## 機能一覧

- **ナビゲーション**: ボトムナビ 4 タブ（ホーム / アーケード / 通知 / 設定）
- **タイムライン**: おすすめ / フォロー中 / 全体の 3 タブ（既定はおすすめ）。全体は `GET /api/posts`、フォロー中は `GET /api/posts?following=true`（ログイン必須）、おすすめは `GET /api/posts/recommended`。おすすめはログイン済みかつ Vault ロック解除時、ローカルに保存した 768 次元の推薦プロファイルとサーバーが返す int8 量子化ベクトル / base score を使って端末内でランキング（`util/RecommendationMath.kt`: 正規化コサイン、base score の [0,1] クランプ、personal weight 0.45、MMR λ 0.75、著者ごと最大 2 件、安定タイブレーク）する。プロファイルは Vault の `reco-profile-v1` に暗号化保存し端末外へ出さない（TTL 15 分、欠損 / 失効時は `GET /api/recommendations/profile-sources` から加重平均 → L2 正規化で再構築）。未ログイン / Vault ロック中 / プロファイルなし / API エラー時はクライアントランキングを使わずサーバー順のおすすめフィードへフォールバック。カーソルページネーション、引っ張って更新、トップバーからの検索遷移に対応
- **スレッド**: 投稿詳細と返信一覧の表示、テキスト + 添付 1 件の返信（25MB 超はチャンクアップロード）
- **認証**: 設定タブのアカウントセクションからシステムブラウザ + PKCE（`auth.flaxia.app`）+ ディープリンク（`flaxia://auth/callback`）+ セッション Cookie 交換、新規登録（`mode=register`）、ログアウト
- **Vault / 下書き**: 設定タブの Vault セクションで既存の `/api/vault/keys` エンベロープを使い、パスワードまたはリカバリーフレーズから PBKDF2-HMAC-SHA256 / AES-GCM で Vault をロック解除（メモリ内のみ保持・ロック / ログアウト / ユーザー名変更でゼロ化）。暗号化下書き（`post_draft`、Web 互換 JSON、保存上限 20 件）をコンポーザーから保存・一覧（`TimelineDraftsPanel`）・読み込み・削除できる。アプリからの保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは読み込みを拒否してコンポーザーを開かず、日本語メッセージ（限定公開 / 非公開 / ダイレクト）を表示する（誤って public として投稿しないため。削除 / すべて削除は可能）。Vault の有効化 / プロビジョニング等は公式 Web のみ。
- **投稿**: テキスト投稿（1–200 文字）、画像・音声・動画・ドキュメントの添付。Flaxia+ 判定（`/api/me` の `badge_type == "flaxia_plus"`）に応じて Free は最大 4 件 / 各 25MB / 合計 50MB、Flaxia+ は最大 32 件 / 各 128MB / 合計 256MB。25MB 超のファイルは 16MB パート（最大 8）のチャンクアップロード + finalize を自動実行。コンポーザーから Vault へ下書き保存（テキストのみ、visibility `public` 固定、保存上限 20 件）・読み込み（非 public は拒否）・削除が可能
- **予約投稿**: コンポーザーの「予約投稿」チップから Material 3 の日付 / 時刻ピッカー（2 段階）で公開日時を指定。`util/ScheduledTime.kt` が厳格な ISO 8601（明示的なタイムゾーンオフセット、妥当な暦日、未来、最大 365 日先）を検証し UTC `.SSSZ` に正規化。テキストのみは `POST /api/posts/commit {text, scheduledAt}`、添付付きは prepare → PUT（チャンク対応）→ commit `{postId, text, attachments, scheduledAt}`。タイムラインの TopAppBar と設定のアカウント行から予約投稿一覧（`scheduled` ルート）を開き、予約中カードの「今すぐ公開」（`POST /api/posts/:id/publish-now`）・削除（確認付き）が可能。予約投稿の編集・再スケジュールは非対応
- **投稿の編集・削除**: 自分の投稿のオーバーフローメニューから本文編集（添付は保持）・削除（確認ダイアログあり）
- **リアクション**: Fresh / Reload / Bookmark のトグルに加え、16 種のプリセット絵文字リアクションチップ + カスタムスタンプの送信（`:name:` キー）・画像表示。ピッカーはプリセット 16 種と取得済みカスタムスタンプ（5 分キャッシュ）を表示
- **アンケート**: 投稿内の投票カード、単一選択での投票・変更（期限前）、結果と進捗バー表示
- **リンクプレビュー**: ログイン中かつ通常サイズの投稿カードで、本文の最初の http(s) URL のプレビューカード（タイトル・説明・画像・サイト名）を表示。タップで外部ブラウザ。読み込み中 / 失敗 / 未ログイン / コンパクト表示では非表示
- **通報**: ログイン中かつ自分の投稿以外のオーバーフローメニューから通報（11 カテゴリ、著作権侵害は DMCA 入力付き）
- **検索**: 投稿 / ユーザー / タグ / ゲームの 4 タブ検索（`/api/search/v2` とタグ投稿一覧のカーソルページネーション）
- **ブックマーク / Fresh 一覧**: 設定画面のログイン済みプロフィールカードから遷移する保存済み投稿一覧（2 タブ、カーソルページネーション）
- **アーケード / ゲームプレイヤー**: 本家風の全画面縦スワイプフィード（`VerticalPager`、1 ページ 1 ゲーム）。全画面サムネイル + グラデーションスクリム、中央のプレイボタン / ページタップで `GamePlayerScreen` へ、右側のフローティングアクションレールから Fresh（rose アクティブ / 件数）・コメント（スレッド）・Bookmark（アクティブ / 件数）・共有（`https://flaxia.app/arcade/<postId>` を外部ブラウザで開く）、左下にタイトル / 作成者アバター・名前・ユーザー名（プロフィールへ）・相対時刻 / タイプチップ、スワイプヒント、末尾手前の先読みページネーション、読み込み中 / 終端表示、更新、Snackbar、空 / エラー / 読み込み表示。ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset` で取得し、実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除。ゲーム投稿カードからの「ゲームをプレイ」導線もある。レガシー SWF（`swfKey` が `swf/` で始まる投稿）は `https://flaxia.app/api/ogp-player/<postId>` の Ruffle プレイヤーを WebView で表示し、CSP を main-frame のみ除去して WebGL で動作。zip / HTML / wvfs は `https://sandbox.flaxia.app/game-loader/player?post=<postId>` を表示し、ローダー UI を隠してゲームを全画面フォーカス表示する
- **マルチプレイ（サンドボックス連携）**: 専用画面 / ルート / TopAppBar ボタンは持たず、サンドボックスゲームから `FlaxiaAndroidMultiplayer.connect(gameId, roomId)` JS ブリッジ（`@JavascriptInterface`）または `window.message` の `{type:'MULTIPLAYER_CONNECT', gameId, roomId?}` で起動する（1 ページ読み込みにつき 1 回のみ。1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセット）。未ログイン時は日本語のログイン案内ダイアログ（設定タブのアカウントへ）を表示。ログイン時はセッション Cookie を HttpOnly で同期して同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替え、公式 Web の `MultiplayerManager` がルーム・チャット・準備・WebRTC P2P / リレーを処理する。Web モードでは小さなバナー「公式 Web のマルチプレイ画面」を表示し、破棄時にセッション Cookie を削除する（非 Web モードでも読み込み前に stale `session` Cookie を削除）
- **プロフィール**: ユーザー情報・ヘッダーカバー画像・投稿一覧の表示、フォロー / フォロー解除。設定画面からのプロフィール編集導線
- **プロフィール編集**: 表示名（≤50 文字）・自己紹介（≤200 文字）・アバター（≤5MB、JPEG / PNG / GIF / WebP）・ヘッダー画像（≤5MB、選択 / 削除）・Flaxia+ 限定の表示名色（12 色パレット + デフォルト、非 Plus はロック表示）・所有称号の選択（`/api/titles/me`。称号の獲得 / 解放は未実装）。保存後に `GET /api/me` で認証状態を更新
- **設定**: アカウント（ログイン / 新規登録 / プロフィールカード / プロフィールを見る / プロフィールを編集 / 保存した投稿 / 予約投稿 / ログアウト）、表示（テーマ: システム / ライト / ダーク。即時切替・SharedPreferences 永続化）、通知（バックグラウンド通知トグルと `POST_NOTIFICATIONS` 権限フロー）、Vault（状態表示・パスワード / リカバリーフレーズでのロック解除・ロック）、カスタムスタンプ管理、Flaxia Crowd、サポート（バグを報告）、アプリ情報（バージョン・免責・AGPL-3.0・Flaxia / GitHub リンク）
- **カスタムスタンプ管理**: 設定画面で自分のスタンプ一覧（件数 / 上限表示）、作成（画像 ≤5MB + 名前 `[A-Za-z0-9_]{1,30}`、`:name:` として保存、preview 付き）、削除（確認付き）。Free は最大 5 個、Flaxia+ は最大 1000 個。重複は 409 エラー
- **バグ報告**: 設定画面のサポート行から `BugReportDialog` を開く（ログイン必須）。機能ドロップダウン、概要（≤100）・詳細（≤5000）・再現手順（任意 ≤2000）、スクリーンショット（任意、≤5MB、PNG / JPEG / WebP / GIF、公開同意必須）、診断情報チェックボックス、公開同意チェックボックス。成功時に Issue 番号 / URL（重複時は既存 Issue 案内）を表示し、日本語のエラーメッセージへマッピング
- **Flaxia Crowd**: 設定画面のトグルでオプトイン参加。同意未確認時は公式の Crowd 設定ページを WebView の同意シートで表示し、公式スイッチの状態（granted / ready）を監視して同意を保存。バックグラウンドで実行するとフォアグラウンドサービス（常駐通知 + 停止アクション、WakeLock、オフスクリーン WebView）で公式 SPA の `@flaxia/node` を起動。通知タップで設定タブを開く。公式設定はログイン必須
- **通知**: 通知一覧の表示、画面表示中の 60 秒間隔ポーリング、一括既読。設定画面の通知セクションのトグルでバックグラウンド通知を有効化すると WorkManager が 15 分間隔（ネットワーク接続時）で新着を確認し、ローカル通知（チャンネル `flaxia_notifications`）を投稿。タップで通知タブを開く。Android 13 以降は `POST_NOTIFICATIONS` 権限を要求

### 非ゴール・未実装機能と制約

- **Flaxia Mail**: E2EE Vault の解除にパスワード由来の KEK が必要なため、ユーザー判断でスキップ（未実装）。
- **Vault の高度な管理**: Vault の有効化 / プロビジョニング、鍵ローテーション、リカバリーフレーズ生成、デバイス鍵、QR ペアリングは未実装（公式 Web の設定で行う）。アプリは既存の `/api/vault/keys` エンベロープを使ったロック解除、暗号化下書き（`post_draft`）、推薦プロファイル（`recommendation_profile`）の読み書きのみを提供する。鍵はメモリ内のみで永続化しない。アプリからの下書き保存は visibility `public` 固定で、非 public の下書きは読み込み不可（削除 / すべて削除は可能）。
- **DM**: 上流で削除済みのため未実装。
- **FCM / 真のプッシュ通知**: Firebase は使用せず、WorkManager による 15 分間隔のローカル通知ポーリングで代替。上流サーバーは FCM 登録 `{type:"fcm", endpoint:<token>}` に対応しているため、将来 FCM を追加する余地はある。
- **ネイティブのマルチプレイ**: 上流には `/api/multiplayer/*`（rooms / matchmaking / scores / socket-ticket）と `wss://flaxia.app/api/ws/multiplayer` が存在するが、ネイティブロビー / WebSocket ブリッジは実装していない。マルチプレイはサンドボックスゲームの JS ブリッジから公式 `https://flaxia.app/arcade/<postId>` へハンドオフする方式で、専用画面 / ルートは持たない。ログイン必須で、WebRTC P2P / リレーによる通信量が発生する場合がある。
- **Flaxia Crowd の制約**: 公式 Crowd 設定ページがログイン必須のため Flaxia ログインが必要。モデルのダウンロードは数百MB〜1GB 以上になり、通信・メモリ・バッテリー・発熱を消費する（UI に警告を表示）。フォアグラウンドサービスは `foregroundServiceType="specialUse"` を使用しており、OS / Play ポリシーの影響を受ける場合がある。ログイン済み実機でのランタイム FGS / 本格的なノード実行は未検証。
- **レガシー SWF ゲーム**: `https://flaxia.app/api/ogp-player/<postId>` の Ruffle を unpkg から読み込むため、外部ネットワーク（unpkg）と上流ページの構造に依存する。CSP は main-frame の SWF プレイヤーレスポンスからのみ除去し、セッション Cookie は送らない（QWOP で動作確認済み）。上流の一部レガシー HTML 投稿は 404 を返す（サンドボックスのエラーピル表示、クライアント側では修正不能）。SWF 投稿は上流のアーケード一覧に含まれない。
- **マルチプレイの制約**: サンドボックスゲーム側のマルチプレイ導線と公式 Web の `https://flaxia.app/arcade/<postId>`（公式 `MultiplayerManager`）に依存する。ログインが必要で、P2P / WebRTC 通信量が発生する。JS ブリッジの 1 回フラグは `onPageStarted` とログイン案内ダイアログを閉じたときにリセットし、非 Web モード（サンドボックス / SWF）でも読み込み前に `flaxia.app` 向け stale `session` Cookie を WebView CookieManager から削除する（プロセス終了時の漏えい対策）。ログイン済み実機でのエンドツーエンド確認は未実施。
- **おすすめフィード / Vault の制約**: 推薦プロファイルの再構築は Vault ロック解除中のみ可能で、再構築プロファイルは 768 次元を必須とする（不一致は破棄）。ログイン済み / Vault ロック解除 / API の組み合わせに依存し、Vault がロック中・未ログイン・プロファイルなし・API エラー時はサーバー順のおすすめフィードへフォールバックする。パスワード / リカバリーフレーズはログインセッションとは独立に KEK 導出へ使用する（SRP 不要）。リカバリーフレーズは NFKD 正規化 + 12/15/18/21/24 語の語数チェックのみで、BIP-39 ワードリスト / チェックサム検証は行わない。
- **予約投稿の制約**: 予約投稿の編集・再スケジュール用エンドポイントはなく、編集はサーバーが 400 で拒否する。予約投稿の作成 / 公開 / 削除のログイン済み実機動作は未検証。
- **ログイン済み実行フロー**: ログインが必要な Vault ロック解除・下書き・予約投稿・おすすめクライアントランキング・マルチプレイハンドオフはログイン済み実機でのランタイム検証が未実施。
- **リンクプレビュー**: 認証必須（30 回/分）で、投稿には保存されない。本文の最初の http(s) URL のみ対象。未ログイン・コンパクト表示・読み込み中・失敗時は表示しない。
- **通報**: 自分の投稿は通報不可。著作権侵害カテゴリは DMCA 情報（作品説明 ≤2000、報告者メール、宣誓）が必須。
- **バグ報告**: 公開 Issue として共有される場合があるため公開同意が必須。スクリーンショットは 5MB 以下の PNG / JPEG / WebP / GIF で、公開同意が必要。診断情報はチェック時のみ送信。
- **称号 / 表示名色 / ヘッダー**: 表示名色は Flaxia+ 限定（非 Plus は 403 `plus_required`）。称号は所有済みのものから選択でき、獲得 / 解放機能は実装していない。`language` / `ng_words` は編集できない。
- **メディアアップロードの制限**: 上限は上記の Flaxia+ 判定に従う。返信の添付枠は 1 件（ファイルサイズ上限はプランに従う）。アバターは全プラン 5MB 固定。プレサインドストレージへのアップロード 401 はアプリのセッションをログアウトさせない。アップロードはファイルごとに順次実行し、`IOException` / 5xx は最大 3 回リトライ、4xx は即時失敗。
- **投稿編集**: 本文テキストのみ変更可能。添付の追加・削除はできない（既存添付は保持される）。
- **リアクション / アンケート**: リアクションはプリセット絵文字 16 種と、取得したカスタムスタンプ（`:name:`）のトグル。アンケートは単一選択投票（`optionId` 1 件）で、期限前は投票先を変更できる。
- **オフライン挙動**: オフラインキャッシュ・ミューテーションキューは持たない。失敗時はエラー表示とリトライで対応。
- **その他未実装**: 課金 / 管理画面、Vault の有効化 / プロビジョニング / 鍵ローテーション / リカバリーフレーズ生成 / デバイス鍵 / QR ペアリング（公式 Web 設定のみ）、予約投稿の編集 / 再スケジュール、複数選択アンケート、引用投稿の作成、iOS / デスクトップ対応。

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
| リリース | R8 有効（`isMinifyEnabled` / `isShrinkResources`）、現状は署名なし |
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

- ログイン / 新規登録のボタンは設定タブの「アカウント」セクションにあります。
- 認証は HttpOnly のセッション Cookie で行われ、アプリ側でトークンを保持・表示することはありません。
- 変更系リクエストに `Origin` ヘッダは不要です（付与しません）。サーバーの CSRF ミドルウェアは `Origin` が許可リスト外の場合、または `Sec-Fetch-Site: cross-site` の場合に拒否しますが、ネイティブの OkHttp リクエストは該当しません。
- ディープリンク `flaxia://auth/callback` の intent-filter は `app/src/main/AndroidManifest.xml` に定義されています。

## API 利用一覧

ベース URL: `https://flaxia.app`（認証画面のみ `https://auth.flaxia.app`）。認証列の「任意」は未ログインでも利用できるが、ログイン時はセッション Cookie が付与されることを示します。

| 用途 | メソッド | パス | 認証 | 備考 |
|---|---|---|---|---|
| ログイン交換 | POST | `/api/auth/flaxia/exchange` | 不要 | `{code, verifier}` → `200 {"success":true}` + セッション Cookie |
| ログアウト | POST | `/api/auth/logout` | 必須 | セッションを破棄 |
| 現在のユーザー | GET | `/api/me` | 必須 | `{user: {...}}`。Flaxia+ 判定（`badge_type`）・プロフィール編集 / アバター / ヘッダー / 称号後の再取得にも使用 |
| タイムライン（おすすめ） | GET | `/api/posts/recommended?limit=20&cursor=...` | 任意 | 未ログイン / Vault ロック中はサーバー順。ログイン済み + Vault ロック解除 + 推薦プロファイルありのときは `limit=40&client_rank=1&include_vectors=1&cursor=...` で取得し、`posts` / `next_cursor` / `vectors`（int8 量子化 `{scale, data}` の標準 base64）/ `vector_meta` / `base_scores` を端末内ランキングに使用 |
| 推薦プロファイルソース | GET | `/api/recommendations/profile-sources` | 必須 | 自分のインタラクションシグナル + Crowd 埋め込み基盤の公開投稿埋め込み。加重平均 → L2 正規化で推薦プロファイルを再構築し Vault に暗号化保存 |
| タイムライン（全体） | GET | `/api/posts?limit=20&cursor=...` | 任意 | 返信を除く |
| タイムライン（フォロー中） | GET | `/api/posts?following=true&limit=20&cursor=...` | 必須 | 未ログインは 401 |
| ユーザー投稿一覧 | GET | `/api/posts?username=<name>&limit=20&cursor=...` | 任意 | プロフィール画面で使用 |
| 投稿詳細 | GET | `/api/posts/:id` | 任意 | 投稿単体（ゲームプレイヤーのモード判定にも使用） |
| スレッド | GET | `/api/posts/:id/thread` | 任意 | `{root, replies}` |
| 投稿作成（テキストのみ） | POST | `/api/posts` | 必須 | `{text}`（1–200 文字）→ `201 {id}` |
| 予約投稿作成（テキストのみ） | POST | `/api/posts/commit` | 必須 | `{text, scheduledAt}`（postId なし、`scheduledAt` は UTC `.SSSZ`）→ `{post}`（`status=scheduled`） |
| 予約投稿作成（添付付き） | POST | `/api/posts/commit` | 必須 | prepare → PUT（またはチャンク + finalize）→ `{postId, text, attachments, scheduledAt}` → `{post}` |
| 予約投稿一覧 | GET | `/api/posts/scheduled` | 必須 | `{posts}`（`scheduled_at` 昇順） |
| 予約投稿を今すぐ公開 | POST | `/api/posts/:id/publish-now` | 必須 | `{post}` |
| 予約投稿削除 | DELETE | `/api/posts/:id` | 必須 | 通常の投稿削除と同一 |
| 添付付き投稿 prepare | POST | `/api/posts/prepare` | 必須 | `{files:[{filename, contentType?}]}` → `{postId, uploads:[{key, uploadUrl, kind}]}` |
| 添付バイナリアップロード（単一） | PUT | `uploadUrl`（レスポンスの URL をそのまま解決） | 必須（ストレージ） | 生バイナリ + `Content-Type`。25MB 以下。Free 4 件 / 25MB / 合計 50MB、Flaxia+ 32 件 / 128MB / 合計 256MB（アップロードは `authedCall` を通さない） |
| 添付チャンクアップロード | PUT | `uploadUrl?uploadId=<uuid>&part=<n>&parts=<total>` | 必須（ストレージ） | 25MB 超のファイルを 16MB パート（最大 8）で順次送信。生チャンク + 元の `Content-Type` |
| 添付チャンク finalize | PUT | `uploadUrl?uploadId=<uuid>&parts=<total>&finalize=1` | 必須（ストレージ） | 空ボディで完了 |
| 添付付き投稿 commit | POST | `/api/posts/commit` | 必須 | `{postId, text, attachments:[{key, kind}], scheduledAt?}` → `{post}`（`scheduledAt` 指定時は予約投稿） |
| 返信作成 | POST | `/api/posts/:id/replies/commit` | 必須 | `{replyId, text, hashtags: [], gifKey?}` → `{reply}` |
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
| 検索 | GET | `/api/search/v2?q=&tab=posts&limit=20` | 任意 | `{query, tab, posts, users, games, took_ms}`。`tab` は `posts` / `users` / `games` |
| タグ投稿一覧 | GET | `/api/tags/:tag/posts?limit=20&cursor=...` | 任意 | `{tag, posts, nextCursor}`（`#` は除去して送信） |
| アーケードゲーム一覧 | GET | `/api/games?recommended=true&limit=20&offset=...`（ログイン中） / `?shuffle=true&limit=20&offset=<offset>&token=<token>`（未ログイン） | 任意 | `{games, hasMore, token, offset}`（camelCase。実効 ID `postId.ifBlank{id}` が空のゲームは除外してから重複排除） |
| Vault キーエンベロープ | GET | `/api/vault/keys` | 必須 | `{enabled, salt, recovery_salt, kdf_params{alg:"PBKDF2-SHA256",iterations}, wrapped_vk, recovery_blob, vk_version, devices}` |
| Vault アイテム一覧 | GET | `/api/vault/items?kind=...` | 必須 | `{items:[{id, item_key_wrapped, payload, kind, vk_version, ...}]}`。kind は `post_draft` / `recommendation_profile` |
| Vault アイテム保存 | PUT | `/api/vault/items/:id` | 必須 | `{item_key_wrapped, payload, kind, vk_version}`。409 は鍵バージョン不一致（`KEY_CHANGED` → 再ロック） |
| Vault アイテム削除 | DELETE | `/api/vault/items/:id?vk_version=...` | 必須 | 404 は無視 |
| Vault アイテム一括削除 | DELETE | `/api/vault/items?kind=...&vk_version=...` | 必須 | 404 は無視（下書き全削除） |
| ユーザープロフィール | GET | `/api/users/:username` | 任意 | `{user: {...}}` |
| プロフィール編集 | PATCH | `/api/users/me` | 必須 | multipart: `display_name`(≤50), `bio`(≤200), `name_color`(空で解除、Flaxia+ / admin 限定、12 色パレット), `equipped_title_id`(空で解除、所有称号のみ), `header`(≤5MB JPEG / PNG / GIF / WebP), `remove_header=true` → `{user}` |
| アバター更新 | POST | `/api/users/me/avatar` | 必須 | 生バイナリ（≤5MB、JPEG / PNG / GIF / WebP）→ `{success, avatar_key?}` |
| 称号一覧（自分） | GET | `/api/titles/me` | 必須 | `{titles:[{id, icon?, name, name_ja?, description, description_ja?, sort_order?, awarded_at?, equipped}], equipped_title_id}` |
| 称号装備（単独） | PUT | `/api/titles/me/equipped` | 必須 | `{titleId: string\|null}`（明示 `null` で解除）。ProfileEdit は multipart の `equipped_title_id` に統合 |
| フォロー | POST | `/api/users/:username/follow` | 必須 | `{following: true, followers_count, following_count}` |
| フォロー解除 | DELETE | `/api/users/:username/follow` | 必須 | `{following: false, ...}` |
| 通知一覧 | GET | `/api/notifications` | 必須 | `{notifications: [...], unread_count}`。画面表示中は 60 秒ポーリング、バックグラウンドは WorkManager が 15 分間隔で取得 |
| 通知をすべて既読 | POST | `/api/notifications/read-all` | 必須 | 一括既読 |

### 外部 Web / WebView URL

| 用途 | URL | 備考 |
|---|---|---|
| ゲームプレイヤー（レガシー SWF） | `https://flaxia.app/api/ogp-player/<postId>` | `Post.swfKey` が `swf/` で始まる場合。Ruffle を unpkg から読み込み、main-frame のみ Cookie なしクライアントで CSP を除去 |
| ゲームプレイヤー（zip / HTML / wvfs） | `https://sandbox.flaxia.app/game-loader/player?post=<postId>` | フォーカスモード JS を注入（ローダーヘッダ類を隠しゲームを全画面化） |
| マルチプレイ（サンドボックス連携） | `https://flaxia.app/arcade/<postId>` | サンドボックスの JS ブリッジ / `window.message` からハンドオフ。ログイン時にセッション Cookie を HttpOnly 同期し、破棄時に削除。公式 Web の `MultiplayerManager` が処理 |
| アーケード共有 | `https://flaxia.app/arcade/<postId>` | 共有アクションから外部ブラウザで開く |
| Crowd 同意設定 | `https://flaxia.app/settings?category=crowd` | 同意シートの WebView で表示。ログイン時にセッション Cookie を同期し、破棄時に削除 |
| Crowd バックグラウンドノード | `https://flaxia.app/` | オフスクリーン WebView で共有 localStorage に保存済み同意を使い公式 SPA が `@flaxia/node` を起動 |

補足:

- **ページネーション**: `cursor` に前回レスポンスのページネーション値を指定します。投稿一覧（`/api/posts`、`/api/tags/:tag/posts`、`/api/bookmarks`、`/api/freshs`）は `limit` 最大 50、`/api/posts` は `next_cursor`（snake_case）、保存一覧・タグ投稿は `nextCursor`（camelCase）をそのまま渡します。おすすめのクライアントランキングはバッチ（`limit=40`）をキューに溜めてページ単位で返し、ID で重複排除・世代ガードで古い応答を破棄します。アーケードはログイン中は `recommended=true`、未ログインは `offset` / `token` を次ページに渡します。
- **画像 URL**: 添付画像は `/api/images/{r2_key}`、アバターは `/api/images/{avatar_key}`（`avatar_key` が `null` の場合は `/api/images/default-avatar`）、ヘッダーは `/api/images/{header_key}`。その他の添付は `/api/audio/...`、`/api/video/...`、`/api/documents/...` です。サムネイル（`thumbnail_key` / ゲーム）、アンケート画像（`imageKey`）、レガシー `gifKey` は共通ヘルパー（`util/MediaUrls.kt`）で生成します。API が返す相対 / 絶対 URL（スタンプ画像 `stamp_url`・スタンプ `url`・称号アイコン等）は `MediaUrls.resolveUrl` で解決します。
- **メディアアップロード**: 投稿は `POST /api/posts/prepare` → `PUT uploadUrl`（25MB 以下）または `PUT uploadUrl?uploadId=...&part=...&parts=...` → `PUT ...&finalize=1` → `POST /api/posts/commit` の順。返信は `POST /api/posts/:id/replies/prepare` → PUT（またはチャンク + finalize）→ `POST /api/posts/:id/replies/commit`（`gifKey` を指定、添付は 1 件）。アバターは `POST /api/users/me/avatar` に生バイナリを送信します。コミット時の添付要素は `{key, kind}` で、投稿 DTO の `attachments[].r2_key` とはフィールド名が異なります。`MediaUploader` は上限付き読み込み（`BoundedRead`）、順次アップロード、`IOException` / 5xx を最大 3 回リトライ、`UploadTooLargeException` / `UploadReadException` を扱います。プレサインドストレージへの PUT は `authedCall` を通さず、ストレージの 401 でセッションを破棄しません。
- **検索 / アーケード**: 検索は `/api/search/v2`（`tab=posts` / `users` / `games`）とタグ別 `/api/tags/:tag/posts` を使い、画面では投稿 / ユーザー / タグ / ゲームの 4 タブを提供します。アーケードは本家風の全画面縦スワイプフィード（`VerticalPager`）で、ログイン中は `recommended=true`、未ログインは `shuffle=true&token/offset` で `GET /api/games`（レスポンスは camelCase）を取得します。Fresh / Bookmark は `PostRepository` 経由、コメントはスレッド、共有は `https://flaxia.app/arcade/<postId>` を外部ブラウザで開きます。ゲームプレイヤーは投稿メタデータから SWF かサンドボックスかを判定し、ホスト許可リスト（`sandbox.flaxia.app` / `flaxia.app` / `*.flaxia.app`）外は外部ブラウザへ委譲します。WebView は JavaScript / DOM Storage / フルスクリーン対応、`allowFileAccess` / `allowContentAccess` 無効、ライフサイクル pause / resume、スクロールバー / 長押し無効、エラーオーバーレイ（再試行 / 外部ブラウザ）を備えます。
- **リアクション / スタンプ**: 投稿カードに既存のリアクション（`stamp_url` があれば画像表示）を表示し、ピッカーは 16 種の絵文字と `GET /api/stamps/all` のカスタムスタンプ（5 分キャッシュ）を表示します。スタンプ選択時は `{emoji: ":name:"}` をリアクショントグルへ送信します。
- **リンクプレビュー / 通報 / バグ報告**: プレビューカードはログイン中・非コンパクト・本文に http(s) URL がある場合のみ表示し、インメモリキャッシュ（最大 100 件）を使います。通報ダイアログは自分の投稿以外でオーバーフローメニューから開きます。バグ報告は設定画面のサポート行から開き、ログイン必須・公開同意必須で、スクリーンショットと診断情報の同意チェックを備えます。
- **プロフィール / 称号**: プロフィール編集は multipart `PATCH /api/users/me` を使用し、保存後に `GET /api/me` で認証状態を更新します。表示名色は Flaxia+ / admin 限定で、非 Plus に 403 `plus_required` が返ります。称号は所有済みのものから選択し、`PUT /api/titles/me/equipped` は `{titleId: string|null}` を明示的に送れるようになっています（画面保存は multipart）。称号の獲得 / 解放は実装していません。
- **Vault / 下書き / おすすめ**: Vault は `/api/vault/keys` のエンベロープから PBKDF2-HMAC-SHA256（UTF-8 パスワード、既定 600,000 反復、導出は 1〜10,000,000、エンベロープは 100,000〜10,000,000）で KEK を導出し、AES-GCM で Vault Key（VK, 32 bytes）を展開します。AAD コンテキストは `flaxia.vault.vk.v1`（パスワード）/ `flaxia.vault.vk.recovery.v1`（リカバリー）、アイテム鍵 `flaxia.vault.itemkey.v1:<itemId>`、ペイロード `flaxia.vault.payload.v1:<itemId>`、ワイヤー形式は `base64(iv).base64(ciphertext)`（標準 base64、salt 16 bytes、IV 12 bytes）。VK はメモリ内のみに保持し、ロック・ログアウト・ユーザー名変更時に `fill(0)` でゼロ化します（永続化しない）。鍵状態は鍵世代カウンタと同期して更新し、ロック / ログアウト後に遅れて完了した解除は採用しません（stale unlock を破棄）。解除ダイアログは送信直後にパスワード / リカバリーフレーズ入力をクリアします。下書きは kind `post_draft`、ID は `VaultCrypto.newItemId()`（16 バイトの base64url、`^[A-Za-z0-9_-]{10,40}$`）、保存上限 20 件、暗号化ペイロードは Web 互換 JSON `{"format":1,"kind":"post_draft","value":{"id","text","savedAt","visibility"}}`（visibility は `public` / `unlisted` / `private` / `direct`、既定 `public`、未知値は `private`）。`listDrafts` は壊れた / 復号不能な項目を項目単位でスキップし（`KEY_CHANGED` / `Cancellation` は伝播）、復号できた全下書きを `savedAt` 降順で返します（UI 件数は `min(count, 20)`、保存上限チェックは `>= 20`）。アプリからの下書き保存は visibility `public` 固定で、非 public（`unlisted` / `private` / `direct`）の下書きは `loadDraft` がコンポーザーを開かず、日本語メッセージ（限定公開 / 非公開 / ダイレクト）で読み込みを拒否します（削除 / すべて削除は可能）。設定の Vault セクションでパスワード / リカバリーフレーズ（NFKD 正規化、12/15/18/21/24 語のみ、BIP-39 ワードリスト / チェックサムなし）によるロック解除とロックが可能。推薦プロファイルは `reco-profile-v1` に暗号化保存し、再構築プロファイルは 768 次元を必須として不一致を破棄し、ソースベクトル / スコアは端末外へ送らず、プロファイルベクトルもローカルのみでランキングに使用します。
- **マルチプレイ（サンドボックス連携）/ Crowd**: ゲームプレイヤーのサンドボックス連携マルチプレイと Crowd 同意シートは `CookieStore.sessionCookieValue()` のセッション値を WebView の CookieManager に `session=...; Path=/; Domain=flaxia.app; Secure; HttpOnly` で同期し、flush 後に破棄時の `session=; Max-Age=0; ...` で削除します（値はログに出しません）。マルチプレイはサンドボックス JS ブリッジ（`FlaxiaAndroidMultiplayer.connect(gameId, roomId)`）または `window.message` の `MULTIPLAYER_CONNECT` で 1 回だけ起動し、1 回フラグはページ読み込みごと（`onPageStarted`）とログイン案内ダイアログを閉じたときにリセットします。ログイン時に同じ WebView を公式 `https://flaxia.app/arcade/<postId>` へ切り替えます（未ログインはログイン案内ダイアログ）。非 Web モード（サンドボックス / SWF）でも読み込み前に WebView CookieManager の `flaxia.app` 向け stale `session` Cookie を削除します（プロセス終了時の漏えい対策、Web モード破棄時の削除 + flush は継続）。公式 Web の `MultiplayerManager` が処理し、Web モードでは小さなバナーを表示、フォーカス / SWF JS は注入しません。Crowd は設定画面のトグルでオプトインし、同意未確認時は公式 Crowd 設定ページの同意シートを表示します。バックグラウンド実行は `CrowdBackgroundService`（`specialUse` フォアグラウンドサービス、常駐通知「Flaxia Crowd を実行中」+ 停止アクション、WakeLock、オフスクリーン WebView）が担い、通知タップは `open_settings` extra で設定タブを開きます。
- **バックグラウンド通知**: 設定画面の通知セクションのトグルで有効化すると WorkManager の 15 分間隔（ネットワーク接続時）の周期処理が `GET /api/notifications` を取得し、新着の未読通知があればローカル通知（チャンネル `flaxia_notifications`、通知 ID 1001）を表示します。Android 13 以降は `POST_NOTIFICATIONS` の実行時許可が必要です。Firebase / FCM は使用しません。
- **テーマ**: 設定画面のシステム / ライト / ダークは `AppPreferences`（`flaxia_app_prefs`）に永続化され、`MainActivity` が即時に `FlaxiaPulseTheme` へ反映します。
- **エラー**: レスポンスは `{"error":"message"}` 形式で、HTTP 400 / 401 / 403 / 404 / 409 / 429 / 503 が返ります。403 `plus_required` / `title_not_owned`、409 スタンプ重複 / Vault 鍵バージョン不一致（`KEY_CHANGED` → 再ロック）、429 レート制限、バグ報告の各エラーコードは画面ごとに日本語メッセージへ変換します。Vault の `WRONG_PASSWORD` / `WRONG_RECOVERY_PHRASE` / `INVALID_RECOVERY_PHRASE` / `MALFORMED_ENVELOPE` / `KEY_CHANGED` / `LOCKED` / `NOT_FOUND` / `NETWORK` も日本語メッセージで表示します。
- **予約投稿**: 作成時に `util/ScheduledTime.kt` で厳格な ISO 8601（タイムゾーン必須）・妥当な日時・未来・最大 365 日先を検証し、UTC `.SSSZ` に正規化して送信します。送信後はメッセージ「予約投稿しました」を表示し、タイムラインは即時更新しません（予約投稿一覧に反映）。予約投稿の編集は不可、再スケジュール API はありません。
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
│       │   │   ├── MainActivity.kt          # 単一 Activity・ディープリンク / 通知タップ / Crowd 通知タップ受信・テーマ購読
│       │   │   ├── crowd/                   # CrowdBackgroundController.kt / CrowdBackgroundService.kt
│       │   │   ├── data/
│       │   │   │   ├── api/
│       │   │   │   │   ├── FlaxiaApi.kt     # HTTP エンジン（OkHttp）
│       │   │   │   │   ├── Json.kt          # FlaxiaJson 設定・共有シリアライザ
│       │   │   │   │   ├── ApiException.kt  # エラー変換
│       │   │   │   │   ├── PostModels.kt / UserModels.kt / NotificationModels.kt / AuthModels.kt
│       │   │   │   │   ├── GameModels.kt    # ArcadeGame / ArcadeGamePage（camelCase）
│       │   │   │   │   ├── SearchModels.kt  # SearchResponse / TagPostsPage
│       │   │   │   │   ├── ExtrasModels.kt  # LinkPreview / Report / BugReport / Stamp
│       │   │   │   │   └── PostApi.kt / UserApi.kt / NotificationApi.kt / AuthApi.kt / GameApi.kt / SearchApi.kt / ExtrasApi.kt  # API 拡張
│       │   │   │   ├── auth/                # PKCE・CookieJar・認証状態（AuthManager）
│       │   │   │   ├── preferences/         # AppPreferences.kt（ThemeMode 永続化）
│       │   │   │   ├── vault/               # VaultCrypto.kt（PBKDF2-HMAC-SHA256 / AES-GCM プリミティブ）、VaultManager.kt（状態・VK メモリ保持・下書き・推薦プロファイル）
│       │   │   │   └── repository/          # AuthCall / Auth / Post / User / Notification / Game / Search / Extras / Recommendation / Vault Repository、MediaUploader
│       │   │   ├── ui/
│       │   │   │   ├── theme/               # Material 3 テーマ
│       │   │   │   ├── navigation/          # FlaxiaNavHost（統合担当、4 タブボトムバー: ホーム / アーケード / 通知 / 設定、scheduled ルート）
│       │   │   │   ├── components/          # Common.kt / PostCard.kt（編集・削除・通報・リアクション・投票・ゲーム）/ PostExtras.kt（リンクプレビュー・通報・スタンプピッカー）
│       │   │   │   ├── timeline/            # TimelineScreen / ViewModel / Routes / TimelineDraftsPanel（3 タブ・添付投稿・予約投稿・Vault 下書き）
│       │   │   │   ├── scheduled/           # ScheduledScreen / ScheduledViewModel / ScheduledRoutes（予約投稿一覧・今すぐ公開・削除）
│       │   │   │   ├── thread/              # ThreadScreen / ViewModel / Routes（添付返信・編集・削除）
│       │   │   │   ├── profile/             # ProfileScreen / ViewModel / Routes（ヘッダーカバー含む）
│       │   │   │   ├── notifications/       # NotificationsScreen / ViewModel / Routes（一覧・既読）
│       │   │   │   ├── account/             # ProfileEditScreen / ProfileEditViewModel（旧アカウント UIのファイル群は削除済み）
│       │   │   │   ├── settings/            # SettingsScreen / ViewModel / Routes / BugReportDialog / StampSettingsSection / VaultSettingsSection
│       │   │   │   ├── crowd/               # CrowdSettingsSection（設定内 Crowd トグル + 同意シート）
│       │   │   │   ├── arcade/              # ArcadeScreen（縦スワイプフィード）/ ViewModel / Routes + GamePlayerScreen（4 引数、JS ブリッジ）/ GamePlayerViewModel（WebView / SWF / フォーカス / マルチプレイハンドオフ）
│       │   │   │   ├── search/              # SearchScreen / ViewModel / Routes
│       │   │   │   └── saved/               # SavedScreen / ViewModel / Routes（ブックマーク / Fresh）
│       │   │   ├── util/                    # MediaUrls.kt / TimeFormat.kt / PostText.kt / BoundedRead.kt / LinkText.kt / NameColors.kt / UploadLimits.kt / RecommendationMath.kt / ScheduledTime.kt
│       │   │   └── work/                    # NotificationPollScheduler.kt / NotificationPollWorker.kt
│       │   └── res/
│       │       ├── drawable/                # ic_*.xml（ic_arcade / ic_attach / ic_reply / ic_bookmark / ic_favorite / ic_repeat / ic_stat_notification 等）
│       │       └── values/
│       │           ├── strings.xml          # 共通文字列（ナビゲーションラベル等）
│       │           ├── strings_components.xml
│       │           └── strings_*.xml        # feature 別（timeline / thread / profile / notifications / account / arcade / search / saved / settings / crowd / multiplayer / extras_settings）
│       └── test/java/io/github/mikan256/flaxiapulse/  # JVM 単体テスト群（モデル・PKCE・ユーティリティ・Vault 暗号・推薦数学・予約投稿・アップロード等）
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
