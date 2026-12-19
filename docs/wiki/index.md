---
title: 索引
type: index
updated: 2026-12-19
---

# 出張申請システム wiki — 索引

要件・仕様のページ一覧。llmwiki 形式（各ページは YAML front matter つきの Markdown、ページ同士は相対リンク、
変更は [log.md](log.md) に追記）。設計判断は ADR（`docs/adr/`）、構造は C4 モデル（`architecture/`）にある。

| ページ | 種類 | 要約 | 対応する C4 要素 |
|---|---|---|---|
| [業務ルール](business-rules.md) | 要件 | 承認ルート・金額境界・審査権限・状態遷移。Souther モデルの規則と 1 対 1 | 出張申請システム、API |
| [用語集](glossary.md) | 参照 | 日本語のモデル語彙と英語ワイヤ名の対応 | API |
| [画面仕様](screen-spec.md) | 仕様 | 申請の作成・一覧・承認の画面 | Web フロントエンド |
| [API 仕様](api-spec.md) | 仕様 | REST エンドポイントと OpenAPI、保存の割り切り | API、データベース |
| [通知仕様](notification-spec.md) | 仕様 | 承認依頼の通知（notifier） | 通知サービス |
| [配置](deployment.md) | 仕様 | 本番配置（Cloudflare Pages + OCI VM）と OpenTofu の対応 | デプロイメント図 |
| [C4 ツールの比較](c4-tool-comparison.md) | 評価 | Structurizr DSL と LikeC4 を同じモデルで比べた所見と見立て | （モデル全体） |
| [要件トレースの試行](requirements-trace.md) | 評価 | LikeC4 の種別拡張で要件・機能・画面・API・テストを型付きの辺で結び、マトリクスを生成した試行（LikeC4 のみ）。ビューの層分け（rank）と公式 API での読み取りの結果も | Web フロントエンド、API（`trace.c4`） |

## 設計判断（ADR）

- [0001 コアドメインに Souther を使う](../adr/0001-use-souther-for-core-domain.md)
- [0002 モノレポに全要素を集める](../adr/0002-collect-everything-in-monorepo.md)
- [0003 フロントエンドは React + TypeScript の SPA とする](../adr/0003-react-typescript-spa-frontend.md)
- [0004 承認依頼の通知は Go の別サービスにし、api から best-effort で呼ぶ](../adr/0004-notify-approvers-best-effort.md)
