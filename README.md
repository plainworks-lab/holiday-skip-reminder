# 休日スキップリマインダー / Holiday Skip Reminder

平日の決まったルーティンを、休日や有休の日には休みたい。
平日・休日などの生活パターンに合わせ、必要な日にだけ通知するAndroidアプリです。完全趣味で制作しています。無料・広告なし。

**対応環境：Android 8.0以上、日本語UI、日本の祝日に対応**

## ダウンロード

**[最新リリースから署名済みAPKをダウンロード](https://github.com/plainworks-lab/holiday-skip-reminder/releases/latest)**

現在はGoogle Play未掲載です。配布元のGitHub Releasesを開き、AssetsにあるAPKをAndroid端末へダウンロードしてインストールします。Androidから提供元のインストール許可を求められた場合は、配布元が正しいことを確認し、必要な場合のみ許可してください。インストール後は不要な許可を解除できます。

初回起動時に通知を許可してください。通知の動作はアプリ内の設定や端末の省電力設定に依存します。

## 画面例

<p>
  <img src="fastlane/metadata/android/ja-JP/images/phoneScreenshots/1.png" alt="今日の予定と完了状況" width="240">
  <img src="fastlane/metadata/android/ja-JP/images/phoneScreenshots/2.png" alt="例外カレンダーで休日を設定する画面" width="240">
</p>

「今日」画面と「例外カレンダー」。画像の予定はデモ用です。

[その他の画面例（ダークモードを含む）](fastlane/metadata/android/ja-JP/images/phoneScreenshots)

## 主な機能

- 日本の祝日・振替休日の自動判定（オン／オフ）
- 曜日・祝日・有休などに合わせた通知時刻の設定
- 例外カレンダー、カテゴリー別の通知・通知休止
- 完了までの催促、端末内の予定・履歴、設定のバックアップと復元
- 現在のUIは日本語のみ。日本の祝日に対応しています。

## 基本的な使い方

例えば、平日の朝だけ「本を読む」と通知したい場合：

1. 「はじめての設定」または設定画面から、休みにする曜日を選び、「祝日も休日扱いにする」をオンにします。
2. 「カテゴリー」からカテゴリーを追加します。「完了ボタンを付ける」は、完了まで催促したい場合のみオンにします。
3. 「リマインダーを追加」で項目名を入力し、「曜日ごとに変える」をオンにして月曜から金曜の時刻を設定します。「休日・祝日・休暇」の時刻は未設定にします。
4. 「予定を保存」を押します。有休など特定の日だけ休日扱いにしたい場合は、予定の「例外カレンダー」から日付を設定できます。

日本の祝日は現行の祝日法に基づき、自動判定します。将来、祝日法や特例で変更された場合は、更新が必要となる場合があります。

## 不具合・改善のご要望

[GitHub Issues](https://github.com/plainworks-lab/holiday-skip-reminder/issues) にてお知らせいただけると参考になります。

不具合の場合、アプリのバージョン、Androidのバージョン、発生した操作・状況が分かると助かります。個人情報や実際の予定、バックアップの中身は載せないでください。

開発した経緯は[Qiitaの記事](https://qiita.com/plainworks-lab/items/304de265945ed802374e)にもまとめています。

## ビルド

Android SDK 36、Build Tools 36.0.0、JDK 17以上、Gradle Wrapper 9.3.1。
Linux/macOS:

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Windows:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
```

未署名APKは `app/build/outputs/apk/release/` に作成されます。署名鍵や認証情報はリポジトリに含めません。
再現可能なビルドを目指し、配布版のリリース日を固定します。F-Droidの独立環境での再現確認は今後の掲載申請で行います。

## Privacy / プライバシー

インターネット通信権限、広告、アカウント登録はありません。予定や履歴は端末内に保存します。設定のバックアップは利用者自身が選んだ場所に書き出します。端末の通知表示やバックアップファイルの扱いにはご注意ください。
Android OSの省電力制御等により通知が遅れる場合があります。重要な通知の唯一の手段としての使用は避けてください。

English: A Japanese-language, offline reminder for routines that should skip Japanese holidays or user-defined days off. No ads, account, or cloud synchronization.

## License

GPL-3.0-only. Copyright (C) 2026 Plainworks Lab.

See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md). Third-party components remain under their own licenses.
