# 2. モノレポに全要素を集める

Date: 2026-12-11

## Status

Accepted

## Context

AI エージェントに仕事を任せるとき、成果を左右するのは「必要なコンテキストを集められるか」である。
フロントエンド・バックエンド・通知サービス・インフラ定義・設計判断（ADR）・要件／仕様がリポジトリや
ツールごとに散らばっていると、エージェントは全体像を組み立てられず、人も変更の影響範囲を見落とす。

## Decision

次のものを 1 つのリポジトリに集め、C4 モデルを入口にして相互にリンクで辿れるようにする。

- `architecture/` — C4 モデル（Structurizr DSL と LikeC4 の両方。比較のため）
- `docs/adr/` — 設計判断（本 ADR を含む）
- `docs/wiki/` — 要件・仕様（llmwiki 形式。[索引](../wiki/index.md)）
- `apps/web`・`apps/api`・`services/notifier` — 各コンテナのコード
- `infra/oci` — デプロイメント図のノードに対応する OpenTofu 定義

モデルの各要素は、対応する ADR・wiki・コードへのリンクを持つ。エージェント向けの入口は `AGENTS.md` に置く。

## Consequences

- エージェントは `AGENTS.md` → `architecture/` → `docs/` → 各アプリの順に読めば全体像が掴める。
- 言語・ビルドツールが混在する（Maven・pnpm・Go・OpenTofu）。ルートでの一括ビルドは用意せず、
  各ディレクトリの README にコマンドを書く。
- モデル・ドキュメント・コードの対応が崩れるとリンク切れになる。リンク検査（`architecture/structurizr/tool`、
  LikeC4 の validate）で検出する。
- デプロイ単位とリポジトリ単位が一致しないので、CI を入れるならパスフィルタが要る（このサンプルでは入れない）。
