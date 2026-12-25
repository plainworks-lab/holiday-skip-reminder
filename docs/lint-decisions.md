# Lint警告の確認

初期の5件を確認した。
- DataExtractionRules：今回扱う履歴・設定は個人データなので、明示的なクラウドバックアップ／端末転送除外を追加した。
- MissingApplicationIcon：既存Android SDKのランチャーアイコンを再利用して同梱した。画像生成は行っていない。
- AndroidGradlePluginVersion（Gradle 9.3.1）：既存の検証済みAGP 9.1.1との組合せを維持。ビルド環境の一斉更新は今回実施しない。
- GradleDependency（Compose BOM 2025.08.01）：既存互換性を維持して固定。今回使うCompose APIでビルド・Lintを確認する。
- GradleDependency（Activity Compose 1.10.1）：既存互換性を維持して固定。通知権限はこの版のActivity Result APIで実装する。

今回の実装で増えたUnusedResourcesとUseKtxは修正した。
残る更新推奨3件は抑制・baseline化しない。依存更新は別の検証可能な変更として扱う。
