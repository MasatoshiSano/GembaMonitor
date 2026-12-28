# シグナルタワー監視アプリ / Signal Tower Monitor

Android端末1台の背面カメラで複数設備の信号灯（積層表示灯）を同時監視し、点灯・消灯・点滅を判定するアプリです。設備ごとの状態と変化時刻を記録し、同じWi-Fi上のPCやスマートフォンから確認できます。

![システム構成図](docs/architecture.svg)

## 主な機能

- 1〜5灯の信号灯を複数設備に登録。赤・黄・緑・青・白・橙・紫・水色から各段を設定し、同じ色も位置別に識別します。
- 設備登録、発光面指定、点灯色の自動推定、点灯・消灯校正を順に案内するウィザード。端末に日本語の読み上げ音声がある場合は音声案内にも対応します。
- 各段の明るさと色を校正し、点灯・消灯・点滅を独立判定。照明条件別の見本を追加できます。
- 端末内SQLiteの状態履歴と、同一Wi-Fiで閲覧できる設備別のタイムライン。
- 設備と状態の組み合わせ別のメール通知ルール、複数宛先、Gmail SMTPと確認付きテスト送信。

## 操作方法

1. Android端末を横向きに固定し、監視する信号灯を背面カメラの画角内に入れます。カメラ権限を許可します。
2. 「設備を登録」を選び、設備名・灯数を設定します。音声または画面の案内に従います。
3. カメラ画面で設備の全体を囲みます。続いて案内される各段の発光面を囲みます。枠を描くたびに自動で次の段へ進みます。
4. 各灯を点灯させ、「点灯したので色を確認」を押します。推定色を確認し、必要に応じて色を修正します。
5. 点灯見本と消灯見本を順番に登録します。対象の灯がすべて指定の状態になったことを確認して保存してください。状態が混在する場合は個別校正、後でまとめて登録する場合は一括校正が使えます。
6. 必要な設備を追加し、上部の「監視開始」を押します。状態が確定するまで数秒待ちます。
7. 「履歴」で設備別の変化を確認します。朝・昼・夜などの条件で再校正するときは「設備設定」から追加見本を登録します。

### PCから監視する

Androidアプリに表示されたURL（例 `http://端末のIPアドレス:8080/`）を、同じWi-Fiに接続したPCのブラウザーで開きます。

- 現在状態が設備ごとのカードで表示されます。
- 15分・1時間・8時間・24時間・全履歴の時間軸を切り替えられます（設備ごとに取得した直近250件の範囲）。
- すべての設備を共通の時間軸で比較でき、個別の変化履歴も開けます。
- 点灯は実線、点滅は縞模様、消灯は灰色、中断・判定待ちは濃色で表示します。

## Gmailのアプリパスワードを作成する

アプリパスワードは、このアプリがGmail SMTPで送信するときに使用する16文字の認証情報です。発行にはGoogleアカウントの2段階認証が必要です。

1. 送信元として使うGoogleアカウントにログインします。
2. [Googleの2段階認証設定](https://myaccount.google.com/signinoptions/two-step-verification) を開き、有効になっていることを確認します。
3. [アプリパスワード作成画面](https://myaccount.google.com/apppasswords) を開きます。本人確認を求められた場合は、Googleの画面で操作してください。
4. アプリ名として `シグナルタワー` と入力し、「作成」を押します。
5. 発行されたアプリパスワードを、Androidアプリの「通知」→「Gmail 接続・送信設定」に送信元のGmailアドレスと一緒に入力し、保存します。

認証情報はソースコード、GitHub、チャット、メール本文に記載しないでください。アプリパスワードはアプリ起動中だけ保持し、再起動時は再入力が必要です。アカウントの種類や管理設定によって作成できない場合があります。詳細は[Google公式ヘルプ](https://support.google.com/mail/answer/185833?hl=ja)を参照してください。

### 通知の設定とテスト送信

1. 「通知」で対象設備と、通知する各段の状態（消灯・点灯・点滅）を選択します。
2. 宛先・件名・本文を登録します。複数宛先はカンマ区切りで入力できます。
3. 件名と本文の `{machine}` は設備名、`{state}` は状態に展開されます。「文面プレビュー」で確認して保存します。
4. 送信テストは自動送信を無効にしたまま、宛先を1件にして「テスト送信（1通）」を選択し、確認画面から送信します。
5. 本番の自動通知を行う場合のみ、Gmail接続設定で本番メール送信を有効にします。

## 別のPCのCodexで開発を再開する

ソースは [GitHub](https://github.com/MasatoshiSano/SignalTowerMonitor) の `main` ブランチで共有します。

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
```

Codexで取得した `SignalTowerMonitor` フォルダーをプロジェクトとして開き、次のように依頼してください。

> AGENTS.mdとHANDOFF.mdを読み、READMEの手順で開発環境を確認してください。自動試験を実行し、HANDOFF.mdの優先タスクから開発を継続してください。ダウンロード・インストールや実メールの送信は事前に確認してください。

### 2. 開発環境を準備する

このプロジェクトはJavaとAndroid標準APIを使用しています。外部AndroidライブラリやGradleプラグインは不要です。

### 必要な開発環境

- Windows PowerShell
- Git（ソース取得と同期用）
- JDK 17
- Android SDK Platform 36、Build Tools 36.0.0
- USBインストール用 Android SDK Platform Tools（ADB）
- 対象端末 Android 6.0（API 23）以上、背面カメラ

既存のインストール先を `JAVA_HOME` と `ANDROID_HOME`（または `ANDROID_SDK_ROOT`）に設定します。以下はPowerShellの現在のセッション用の設定例です。実際のJDKとSDKのパスに置き換えてください。

```powershell
$env:JAVA_HOME = 'C:\Path\To\jdk-17'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
& "$env:JAVA_HOME\bin\java.exe" -version
Test-Path "$env:ANDROID_HOME\platforms\android-36\android.jar"
Test-Path "$env:ANDROID_HOME\build-tools\36.0.0\aapt2.exe"
Test-Path "$env:ANDROID_HOME\platform-tools\adb.exe"
```

JDK 17が表示され、各 `Test-Path` が `True` になることを確認します。不足する場合は [Android SDK](https://developer.android.com/studio) やJDKの導入を検討してください。Codexによるダウンロード・インストールは利用者の事前承認が必要です。プロジェクトのスクリプトはダウンロードや依存関係のインストールを実行しません。

### 3. 自動試験とAPKのビルド

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\test-core.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-apk.ps1
```

`test-core.ps1` の4種類の試験がすべてPASSとなることを確認します。APKビルドはSDKとJDKを明示的に指定することもできます。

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

複数端末が接続されている場合は、対象端末を `adb -s <端末シリアル>` で指定します。端末のホーム画面からアプリを開いて動作を確認します。v0.3.0のホーム画面上のアプリ名は「信号灯モニター」です。今後「シグナルタワー」に統一する方針です。

### 5. 作業内容を同期する

既に取得済みのPCでは、作業前に `git status --short --branch` で未同期の変更を確認します。作業ツリーがきれいな状態で `git pull --ff-only` を実行します。変更後は自動試験を実行し、HANDOFF.md の実装状況・履歴・次の作業を更新します。

公開リポジトリへの書き込みには権限のあるGitHubアカウントが必要です。差分を確認して公開可能なファイルだけをステージし、コミットして `git push` します。Gmail認証情報、端末の個別設定、校正見本、履歴DB、署名鍵、APK、実機試験のログはGitHubへ同期しません。端末内の設定と履歴は、ソースをクローンしても別端末へコピーされません。

### macOS・Linuxでの開発

現時点のAPK生成スクリプトはWindows向けです。純Javaの自動試験はJDK 17があれば、macOS・Linuxでも以下の手順で実行できます（この手順は当該OSで未検証）。

```sh
mkdir -p build/core-tests
javac -encoding UTF-8 --release 8 -d build/core-tests \
  app/src/main/java/jp/skydive/signaltower/Detector.java \
  app/src/main/java/jp/skydive/signaltower/FrameFeatures.java \
  app/src/main/java/jp/skydive/signaltower/MailMessage.java \
  app/src/main/java/jp/skydive/signaltower/DashboardPage.java \
  tests/DetectorAcceptance.java tests/ImageAcceptance.java \
  tests/MailMessageAcceptance.java tests/DashboardAcceptance.java
for test in DetectorAcceptance ImageAcceptance jp.skydive.signaltower.MailMessageAcceptance jp.skydive.signaltower.DashboardAcceptance; do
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
| ダッシュボード | 設備カード、共通時間軸、個別履歴、期間切替、自動更新時の表示保持 |

画像試験はPNGをJDKで読み込み、アプリと共通のNV21画像処理と検出ロジックを使用します。実機で画像を撮影するテストには[テスト画像ビューア](tests/fixture-viewer.html)を開いて使います。生成した制御画像の詳細は[画像入力試験](tests/fixtures/README.md)を参照してください。

## ソース構成

Javaソースは `app/src/main/java/jp/skydive/signaltower/` にあります。

| ファイル | 内容 |
|---|---|
| `MainActivity.java` | 監視画面、設定ウィザード、カメラ、音声案内 |
| `FrameFeatures.java` / `Detector.java` | 発光面の特徴取得と時系列判定 |
| `Store.java` | 設備設定、校正およびSQLite履歴 |
| `BrowserServer.java` / `DashboardPage.java` | LANでのブラウザー閲覧とダッシュボード |
| `Mailer.java` / `MailMessage.java` | SMTP、通知文面、送信制御 |

[要件・基本設計書](docs/requirements-design.md) · [構成図](docs/architecture.svg)

## 運用条件

アプリを前面に表示した状態で監視します。端末を固定・給電し、実物の信号灯と現場の照明で校正してください。履歴は端末内で保存し、設備ごとに直近250件を画面表示します。LAN内のブラウザー閲覧は信頼できるネットワークで利用してください。設備の安全制御は専用機器で行い、本アプリは状態監視の補助として使用します。
