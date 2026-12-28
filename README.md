# 現場モニター / Signal Tower Monitor

Android端末1台の背面カメラで複数設備の信号灯（積層表示灯）と作業エリアの人数を同時監視するアプリです。点灯・消灯・点滅、人数、変化時刻を記録し、同じWi-Fi上のPCやスマートフォンから確認できます。

![システム構成図](docs/architecture.svg)

## 主な機能

- 1〜5灯の信号灯を複数設備に登録。赤・黄・緑・青・白・橙・紫・水色から各段を設定し、同じ色も位置別に識別します。
- 設備登録、発光面指定、点灯色の自動推定、点灯・消灯校正を順に案内するウィザード。端末に日本語の読み上げ音声がある場合は音声案内にも対応します。
- 各段の明るさと色を校正し、点灯・消灯・点滅を独立判定。照明条件別の見本を追加できます。
- 端末内SQLiteの状態履歴と、同一Wi-Fiで閲覧できる設備別のタイムライン。
- エリア別の人物検出・人数集計、入退場による人数の変化、開始・終了時刻と継続時間。信号灯と人数を共通の時間軸で確認できます。
- 設備と状態の組み合わせ別のメール通知ルール、複数宛先、Gmail SMTPと確認付きテスト送信。

## 操作方法

「はじめての設定を開始」を押すと、次の8段階を画面と音声で案内します。

1. スマホを横向きに固定し、カメラに映ることを確認します。カメラ権限を許可します。
2. 映像で監視する設備の信号灯全体を指で囲みます。
3. 設備の名前を入力します。
4. 信号灯の段数を1〜5から選びます。
5. ランプを点灯して「位置を自動認識する」を押します。番号と推定色付きの枠を確認します。違う枠をタップするか「修正する段を選ぶ」を選び、＋と−で拡大・縮小し、枠の内側をドラッグして移動、角をドラッグしてサイズを調整できます。位置を認識できないときは手動で上から順に囲めます。
6. すべてのランプを点灯し、認識された色を確認します。自動認識できない色は選び直せます。全部を同時に点灯できない場合は「1段ずつ登録する」を選びます。
7. ランプを消灯し、消えた状態を保存します。1段ずつの登録も可能です。
8. 「監視を開始する」を押すか、別の設備を追加します。

途中まで保存して後から設定を続けることもできます。「履歴」で設備別の変化を確認し、朝・昼・夜などの条件が変わったときは「設備」から見本を追加します。

設定済み・設定途中の設備は「設備」→「設定を確認・変更」から削除できます。「登録済みの設備を管理」では一括削除もできます。削除する設備の設定、見本、履歴、通知条件が削除されます。

v0.4.1から新規設備では、画面上に表示される映像と同じ座標の色・明るさの特徴量で判定します。旧バージョンで登録済みの設備の判定が不安定な場合は、「設備」→「設定を確認・変更」→「判定が違う場合：見本を登録し直す」を選択し、点灯と消灯の見本を登録し直してください。設備名、発光面の位置、履歴、通知条件は保持されます。

### PCから監視する

Androidアプリに表示されたURL（例 `http://端末のIPアドレス:8080/`）を、同じWi-Fiに接続したPCのブラウザーで開きます。

- 現在状態が設備ごとのカードで表示されます。
- 15分・1時間・8時間・24時間・直近250件の時間軸を切り替えられます（設備ごとに取得した直近250件の範囲）。
- 開始日と終了日をカレンダーで選び「この期間を表示」を押すと、両日を含む指定期間の変化履歴を端末のデータベースから取得します。現在状態のカードは引き続き最新値を表示します。
- すべての設備を共通の時間軸で比較でき、個別の変化履歴も開けます。
- 点灯は実線、点滅は縞模様、消灯は灰色、中断・判定待ちは濃色で表示します。
- 人数エリアを登録すると、現在の人数、人数別の色付きタイムライン、人数が継続した区間の開始・終了と時間を表示します。信号灯と同じ時刻目盛りとカレンダーフィルターを使います。

### 人数エリアを登録する

1. 「人数」→「人数エリアを追加」を選び、カメラ映像上で数えたい作業場所を指で囲みます。
2. エリア名を入力し、「組み合わせる設備」で対応する信号灯を選んで「このエリアを保存」を押します。必要に応じ、拡大・移動・角の調整で範囲を修正し、別のエリアも追加します。
3. 「人数・設備の監視を開始」を押します。カメラ映像に検出した人物の枠と足元の点が表示され、登録エリアの人数が更新されます。
4. 「履歴」またはPCの同一Wi-Fi画面を開くと、信号灯と人数を同じ時間軸で比較できます。人数エリアの「人数の滞在履歴」を開くと、開始・終了・人数・継続時間を確認できます。

既存の人数エリアは「人数」画面の各カードにある「組み合わせ」から設備とのセットを変更できます。1設備に複数エリアを登録でき、単独表示も選べます。設定を変えると既存の履歴も新しい組み合わせで表示されます。設備を削除した場合は人数エリアとその履歴を保持し、単独表示に戻します。

PCでは信号灯を実物と同じ上からの段順・灯色で縦に表示し、消灯・点灯・点滅を色、模様、状態文字で区別します。組み合わせた人数エリアは同じ設備カードの囲い内に人物マークと人数を表示します。0人は空の囲い、判定待ちは点線の囲いです。人数が多いときは一部を「＋N人」で表示します。各設備の「時間軸を見る」で、信号灯各段と人数エリアを一つの時刻目盛りの下で確認できます。

人物枠の足元中心が指定エリア内にある場合に計数します。重なるエリアではそれぞれに計数されます。登録エリア全体を周辺の余白とともに切り出して拡大し、人物検出を端末内で行います。写真・顔・個人IDは記録しません。人数は短時間の変動を確認してから記録し、検出できない時間や監視停止は判定待ち・中断として扱います。遠距離の人物、遮蔽、画面端、服装や照明によって計数誤差が生じるため設置条件で確認してください。

## Gmailのアプリパスワードを作成する

アプリパスワードは、このアプリがGmail SMTPで送信するときに使用する16文字の認証情報です。発行にはGoogleアカウントの2段階認証が必要です。

1. 送信元として使うGoogleアカウントにログインします。
2. [Googleの2段階認証設定](https://myaccount.google.com/signinoptions/two-step-verification) を開き、有効になっていることを確認します。
3. [アプリパスワード作成画面](https://myaccount.google.com/apppasswords) を開きます。本人確認を求められた場合は、Googleの画面で操作してください。
4. アプリ名として `現場モニター` と入力し、「作成」を押します。
5. 発行されたアプリパスワードを、Androidアプリの「通知」→「送信元（Gmail）を設定する」に接続用Gmailアドレスと一緒に入力し、保存します。

AndroidのGmail設定内「アプリパスワードの作り方・リンク」から、Googleの2段階認証設定、アプリパスワード作成、公式ヘルプへ直接移動できます。

認証情報はソースコード、GitHub、チャット、メール本文に記載しないでください。アプリパスワードはアプリ起動中だけ保持し、再起動時は再入力が必要です。アカウントの種類や管理設定によって作成できない場合があります。詳細は[Google公式ヘルプ](https://support.google.com/mail/answer/185833?hl=ja)を参照してください。

### 通知専用の送信元を使う

独自ドメインがない場合は、[Googleアカウントの作成](https://accounts.google.com/signup)から通知専用のGmailアドレスを作成できます。希望するユーザー名の空き状況は登録画面で確認してください。そのアカウントでアプリパスワードを発行し、接続用Gmailアドレスとして設定します。

- 「送信者名」は受信メールに表示する名前です。初期値は「現場モニター（自動通知）」です。
- `noreply@example.com` のような独自ドメインのアドレスは、アドレスを保有し、Googleアカウントで送信元として承認されている場合に「別の送信元アドレス（任意）」へ設定できます。[Google公式の別アドレス送信設定](https://support.google.com/mail/answer/22370?hl=ja)
- 別の送信元を空欄にすると接続用Gmailから送信します。テスト送信時は受信メールで表示名・送信元を確認してください。Google側の設定により接続用アカウントが表示されることがあります。

### 通知の設定とテスト送信

1. 「通知」で対象設備を選び、「通知条件を追加」を押します。各段の消灯・点灯・点滅を選択すると、左側の信号灯の絵がその場で変化します。全段が指定された状態に一致した場合に通知します。点滅は縞模様でも示します。
2. 宛先・件名・本文を登録します。複数宛先はカンマ区切りで直接入力するか、「登録済みから選ぶ」で複数選択できます。保存した宛先はアプリ内の宛先一覧に登録され、別の通知条件でも再利用できます。
3. 件名と本文の `{machine}` は設備名、`{state}` は状態に展開されます。「文面プレビュー」で確認して保存します。
4. 接続用Gmailと受信者に表示する送信元を設定します。送信テストは自動送信を無効にしたまま、宛先を1件にして「テスト送信（1通）」を選択し、送信元・宛先・文面を確認して送信します。
5. 本番の自動通知を行う場合のみ、「自動通知を有効にする」を選び、確認画面で有効にします。

「設定済みの通知」では、すべての設備の通知を設備ごとのカードで確認できます。カードには信号灯の条件、宛先、件名が表示されます。「編集する」からメール文面・宛先に加えて通知条件も変更でき、不要になった条件は確認付きで削除できます。同じ設備・状態の通知がすでに存在する場合は、登録済みの条件を編集します。

「宛先一覧」では登録済みメールアドレスの確認・追加・削除ができます。宛先一覧から削除しても、そのアドレスを使用中の既存通知条件は保持されます。既存通知の宛先を変更する場合は各通知の編集画面を使ってください。

## 別のPCのCodexで開発を再開する

ソースは [GitHub](https://github.com/MasatoshiSano/SignalTowerMonitor) の `main` ブランチで共有します。

現在のアプリは **v0.5.1（versionCode 9）** です。信号灯と人数エリアのセット表示、縦型信号灯と人数マーク、共通タイムラインまで実装し、Pixel 10aでのUSB更新とPCの実機LAN表示を検証済みです。最新の試験状況や未実装機能は [HANDOFF.md](HANDOFF.md) を確認してください。

| ファイル | 内容 |
|---|---|
| [AGENTS.md](AGENTS.md) | Codexが参照する設計方針、作業・検証のルール |
| [HANDOFF.md](HANDOFF.md) | 実装済み・未実装の機能、検証結果、作業履歴、優先タスク |
| [docs/requirements-design.md](docs/requirements-design.md) | 要件・基本設計 |

### 1. ソースを取得してCodexで開く

Gitが利用できるPCで、開発用フォルダーに移動して実行します。

```powershell
git clone https://github.com/MasatoshiSano/SignalTowerMonitor.git
Set-Location SignalTowerMonitor
git status --short --branch
git log -1 --oneline
```

Codexで取得した `SignalTowerMonitor` フォルダーをプロジェクトとして開き、次のように依頼してください。

> AGENTS.mdとHANDOFF.mdを読み、READMEの手順で開発環境を確認してください。自動試験を実行し、HANDOFF.mdの優先タスクから開発を継続してください。ダウンロード・インストールや実メールの送信は事前に確認してください。

すでにクローン済みのPCでは、プロジェクトを開いたうえで `git status --short --branch` を確認し、未コミット変更がない場合に `git pull --ff-only` を実行します。Codexが開くフォルダーは `AGENTS.md` と `README.md` が存在するリポジトリ直下です。

### 2. 開発環境を準備する

このプロジェクトはJavaとAndroid標準APIを使用しています。人数検出にはGoogle LiteRT 1.4.2とEfficientDet-Lite0の学習済みモデルを利用します。Gradleプラグインは不要です。

### 必要な開発環境

- Windows PowerShell
- Git（ソース取得と同期用）
- JDK 17
- Android SDK Platform 36、Build Tools 36.0.0
- USBインストール用 Android SDK Platform Tools（ADB）
- 対象端末 Android 6.0（API 23）以上、背面カメラ（Manifestの最低要件。実機検証はAndroid 10端末とPixel 10a）
- 任意：PCブラウザー自動試験にはNode.js 22以上とMicrosoft Edge。制御画像の再生成にはPythonとPillow。

既存のインストール先を `JAVA_HOME` と `ANDROID_HOME`（または `ANDROID_SDK_ROOT`）に設定します。以下はPowerShellの現在のセッション用の設定例です。実際のJDKとSDKのパスに置き換えてください。

```powershell
$env:JAVA_HOME = 'C:\Path\To\jdk-17'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:JAVA_HOME\bin\java.exe" -version
Test-Path "$env:ANDROID_HOME\platforms\android-36\android.jar"
Test-Path "$env:ANDROID_HOME\build-tools\36.0.0\aapt2.exe"
Test-Path "$env:ANDROID_HOME\build-tools\36.0.0\d8.bat"
Test-Path "$env:ANDROID_HOME\build-tools\36.0.0\zipalign.exe"
Test-Path "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat"
Test-Path "$env:ANDROID_HOME\platform-tools\adb.exe"
```

JDK 17が表示され、各 `Test-Path` が `True` になることを確認します。不足する場合は [Android SDK](https://developer.android.com/studio) やJDKの導入を検討してください。Codexによるダウンロード・インストールは利用者の事前承認が必要です。

初回APKビルドには人物検出の配布ファイル3点が必要です。まず取得済みかをオフラインで確認します。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\prepare-people-deps.ps1
```

ファイルが不足している場合のみ、利用者の承認後に以下を実行します。ファイルのバージョンとSHA-256は `prepare-people-deps.ps1` で固定され、APKビルド時にも検証されます。既に取得済みの場合は再ダウンロード不要です。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\prepare-people-deps.ps1 -Download
```

配布元は [Google LiteRT Android](https://ai.google.dev/edge/litert/android) と [TensorFlow公式EfficientDet-Lite0サンプル](https://github.com/tensorflow/examples/blob/master/lite/examples/object_detection/raspberry_pi/setup.sh) です。LiteRTとモデルのライセンスはApache 2.0です。依存ファイルは `build/people-deps/` に置き、APKに同梱されます。通常の `build-apk.ps1` はネットワークに接続せず、不足やハッシュ不一致を報告します。

### 3. 自動試験とAPKのビルド

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\test-core.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-apk.ps1
```

`test-core.ps1` の9種類の試験がすべてPASSとなることを確認します。APKビルドはSDKとJDKを明示的に指定することもできます。

純Java試験はJDK 17とリポジトリ内の画像だけで実行でき、Android SDK・人物検出モデルの取得前でも試せます。新しいPCではまず純Java試験で開発の基準を確立できます。任意のPCブラウザー自動試験は以下で実行できます。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\test-browser.ps1
```

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-apk.ps1 -Sdk "$env:ANDROID_HOME" -JavaHome "$env:JAVA_HOME"
```

APKは `build/SignalTowerMonitor-debug.apk` に生成します。再ビルド時は `build/debug.keystore` をローカルに保持すると、同じ署名で更新インストールできます。この鍵はリポジトリには含めません。

別PCでは新しい鍵が生成されるため、それまでのAPKと署名が異なる場合があります。既存の端末アプリを更新する必要があるときは、元PCの署名鍵を利用者の承認のうえ非公開の方法で新PCの `build/debug.keystore` に移してください。署名の違いにより更新に失敗した場合は、既存の端末設定・校正・履歴を保護するため、利用者の承認を得るまでアンインストールやデータ消去を行わないでください。

### 4. USBで実機にインストールする

Android端末で開発者向けオプションとUSBデバッグを有効にし、USB接続します。端末にUSBデバッグの許可が表示された場合は確認してください。`devices -l` で対象端末を確認し、利用者の許可を得てAPKを導入します。

```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" devices -l
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r build\SignalTowerMonitor-debug.apk
```

複数端末が接続されている場合は、対象端末を `adb -s <端末シリアル>` で指定します。ホーム画面の信号灯と人物のアイコン「現場モニター」を開きます。

インストール後はアプリの起動、登録済み設備・人数エリア、通知の自動送信が無効であることを確認します。PC閲覧用URLはアプリの「監視」→「PCで状態・履歴を見る」で確認できます。LANのIPアドレスは端末・ネットワークによって異なります。

### 5. 作業内容を同期する

既に取得済みのPCでは、作業前に `git status --short --branch` で未同期の変更を確認します。作業ツリーがきれいな状態で `git pull --ff-only` を実行します。変更後は自動試験を実行し、HANDOFF.md の実装状況・履歴・次の作業を更新します。

公開リポジトリへの書き込みには権限のあるGitHubアカウントが必要です。差分を確認して公開可能なファイルだけをステージし、コミットして `git push` します。Gmail認証情報、端末の個別設定、校正見本、履歴DB、署名鍵、APK、実機試験のログはGitHubへ同期しません。端末内の設定と履歴は、ソースをクローンしても別端末へコピーされません。

手元だけで保持するスクリーンショット・試験資料・認証情報は `build/` または `local-private/` に置きます。APK、LiteRT配布ファイル、人物検出モデル、署名鍵の実体はGitHubに含めず、別PCでビルド時に取得・準備します。公開前に `git status --short --branch`、`git diff --check`、`git diff --cached --name-only`、`git diff --cached --check` で変更を確認してください。端末や利用者の具体的なIP、端末シリアル、アドレスがドキュメントに含まれていないことも確認します。

### 別PCの初回完了チェック

- [ ] GitHubの `main` と作業ディレクトリのコミットを確認
- [ ] JDK 17で純Java試験9種類がPASS
- [ ] Android SDKの必要ツール、固定された人物検出依存ファイル3点のハッシュ検証
- [ ] ビルドとAPK署名検証成功（必要な場合）
- [ ] 既存実機への更新が必要な場合は同一署名鍵・利用者の承認を確認
- [ ] HANDOFF.mdの次のタスクを確認して開発開始

### macOS・Linuxでの開発

現時点のAPK生成スクリプトはWindows向けです。純Javaの自動試験はJDK 17があれば、macOS・Linuxでも以下の手順で実行できます（この手順は当該OSで未検証）。

```sh
mkdir -p build/core-tests
javac -encoding UTF-8 --release 8 -d build/core-tests \
  app/src/main/java/jp/skydive/signaltower/Detector.java \
  app/src/main/java/jp/skydive/signaltower/FrameFeatures.java \
  app/src/main/java/jp/skydive/signaltower/MailMessage.java \
  app/src/main/java/jp/skydive/signaltower/DashboardPage.java \
  app/src/main/java/jp/skydive/signaltower/SetupGuide.java \
  app/src/main/java/jp/skydive/signaltower/LampLocator.java \
  app/src/main/java/jp/skydive/signaltower/RegionEditor.java \
  app/src/main/java/jp/skydive/signaltower/NotificationCondition.java \
  app/src/main/java/jp/skydive/signaltower/RecipientDirectory.java \
  app/src/main/java/jp/skydive/signaltower/PeopleCounter.java \
  app/src/main/java/jp/skydive/signaltower/PeopleFrame.java \
  tests/DetectorAcceptance.java tests/ImageAcceptance.java \
  tests/MailMessageAcceptance.java tests/DashboardAcceptance.java tests/SetupGuideAcceptance.java tests/LampLocatorAcceptance.java tests/NotificationConditionAcceptance.java tests/RecipientDirectoryAcceptance.java tests/PeopleCounterAcceptance.java
for test in DetectorAcceptance ImageAcceptance jp.skydive.signaltower.MailMessageAcceptance jp.skydive.signaltower.DashboardAcceptance jp.skydive.signaltower.SetupGuideAcceptance jp.skydive.signaltower.LampLocatorAcceptance jp.skydive.signaltower.NotificationConditionAcceptance jp.skydive.signaltower.RecipientDirectoryAcceptance jp.skydive.signaltower.PeopleCounterAcceptance; do
  java -cp build/core-tests "$test" || exit 1
done
```

APK生成はWindowsで行うか、利用するOSに合わせて `build-apk.ps1` のビルド工程を移植してください。画像試験のPNGはリポジトリに含まれます。PythonとPillowは制御画像自体を再生成するときだけ必要です。

## テスト

| 試験 | 内容 |
|---|---|
| 検出ロジック | 1〜5灯の363通り、校正、点滅安定性、設備間の独立性 |
| 画像入力 | 制御画像9枚、3設備11灯、3種類の照明、色推定、点滅、回転 |
| メール | 複数宛先の検証、設備・状態の差し込み、オフライン文面作成 |
| ダッシュボード | 縦型信号灯と人数のカード、設備と人数エリアのセット、共通時刻目盛り、人数の継続時間、個別履歴、カレンダーの境界、期間切替、表示保持 |
| 設定ガイド | 8段階の進捗、1〜5灯の案内順、途中設定の再開、監視開始の条件 |
| ランプ位置と表示映像による判定 | 3照明・3設備11灯の位置推定・色確認、点灯・消灯・点滅、枠の移動・サイズ変更、同じ状態の見本の誤登録防止 |
| 通知条件 | 1〜5灯の全363組み合わせと表示状態の一致、段別選択、登録済み条件の重複防止、条件変更 |
| 宛先一覧 | 旧通知条件からの移行、複数選択と手動入力の併用、重複除外、既存条件からの独立した削除、入力検証 |
| 人数検出の集計・座標 | 複数エリア独立集計、足元基準、重複除外、0/1/2人の安定化、中断・再開、NV21回転と余白・切り出し座標 |

画像試験はPNGをJDKで読み込み、アプリと共通のNV21画像処理と検出ロジックを使用します。実機で画像を撮影するテストには[テスト画像ビューア](tests/fixture-viewer.html)を開いて使います。生成した制御画像の詳細は[画像入力試験](tests/fixtures/README.md)を参照してください。

PCブラウザーのカレンダー操作は、既存のNode.js（22以上）、Microsoft Edge、JDK 17があるWindows環境で `powershell -NoProfile -ExecutionPolicy Bypass -File .\test-browser.ps1` を実行して再現できます。合成3設備・11灯・2人数エリアのローカル試験で、撮影やメール送信は行いません。スクリーンショットは `build/browser-test/group-current.png`、`calendar-dashboard.png`、`people-dashboard.png` に生成されます。

## ソース構成

Javaソースは `app/src/main/java/jp/skydive/signaltower/` にあります。

| ファイル | 内容 |
|---|---|
| `MainActivity.java` / `SetupGuide.java` | 監視画面、設定ウィザード、カメラ、音声案内と登録順 |
| `FrameFeatures.java` / `Detector.java` | 発光面の特徴取得と時系列判定 |
| `LampLocator.java` / `RegionEditor.java` | ランプ位置・色の推定、表示映像の特徴取得、枠の位置と大きさの調整 |
| `Store.java` | 設備設定、校正およびSQLite履歴 |
| `BrowserServer.java` / `DashboardPage.java` | LANでのブラウザー閲覧とダッシュボード |
| `Mailer.java` / `MailMessage.java` | SMTP、通知文面、送信制御 |
| `NotificationCondition.java` / `SignalTowerView.java` | 視覚的な通知条件選択と保存済み条件の信号灯イラスト |
| `RecipientDirectory.java` | 端末内の再利用可能なメール宛先一覧 |
| `PeopleDetector.java` / `PeopleFrame.java` | 端末内人物モデル推論、NV21画像変換、プレビューとの座標整合 |
| `PeopleCounter.java` | 人数エリア別集計、重複検出除外、時間的安定化・中断 |
| `prepare-people-deps.ps1` | 固定バージョンの人物モデル・LiteRT依存確認と承認後の取得 |

[要件・基本設計書](docs/requirements-design.md) · [構成図](docs/architecture.svg)

## 運用条件

アプリを前面に表示した状態で監視します。端末を固定・給電し、実物の信号灯と現場の照明で校正してください。履歴は端末内に保存し、標準表示では設備ごとに直近250件、PCのカレンダー検索では指定期間の履歴を表示します。LAN内のブラウザー閲覧は信頼できるネットワークで利用してください。設備の安全制御は専用機器で行い、本アプリは状態監視の補助として使用します。
