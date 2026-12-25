# 休日スキップリマインダー / Holiday Skip Reminder

平日・休日などの生活パターンに合わせ、必要な日にだけ通知するAndroidアプリです。完全趣味で制作しています。無料・広告なし。

- 日本の祝日・振替休日の自動判定（オン／オフ）
- 例外カレンダー、カテゴリー別の通知・通知休止
- 完了までの催促、端末内の予定・履歴、設定のバックアップと復元
- 現在のUIは日本語のみ。日本の祝日に対応しています。

## ビルド

Android SDK 36、Build Tools 36.0.0、JDK 17以上、Gradle Wrapper 9.3.1。
Linux/macOS: `./gradlew :app:testDebugUnitTest :app:assembleRelease`
Windows: `gradlew.bat :app:testDebugUnitTest :app:assembleRelease`

未署名APKは `app/build/outputs/apk/release/` に作成されます。署名鍵や認証情報はリポジトリに含めません。
再現可能なビルドを目指し、配布版のリリース日を固定します。F-Droidの独立環境での再現確認は今後の掲載申請で行います。

## Privacy / プライバシー

インターネット通信権限、広告、アカウント登録はありません。予定や履歴は端末内に保存します。設定のバックアップは利用者自身が選んだ場所に書き出します。端末の通知表示やバックアップファイルの扱いにはご注意ください。
Android OSの省電力制御等により通知が遅れる場合があります。重要な通知の唯一の手段としての使用は避けてください。

English: A Japanese-language, offline reminder for routines that should skip Japanese holidays or user-defined days off. No ads, account, or cloud synchronization.

## License

GPL-3.0-only. Copyright (C) 2026 Plainworks Lab.

See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md). Third-party components remain under their own licenses.
