# 1. コアドメインに Souther を使う

Date: 2026-12-11

## Status

Accepted

## Context

出張申請の承認ワークフローは、金額の境界（100,000 円）、理由の要否、承認ルート（部長承認／役員承認）、
本人審査の禁止、職位と審査権限の組み合わせなど、規則が多い。規則をアプリケーションコードの分岐に散らすと、
どの規則がどこで守られているかを人もエージェントも追いにくい。

souther-trial（Souther 0.5.0 の試行）で、同じドメインを Souther でモデル化し、Spring Boot で薄く包んで
動かせること、`souther examples` の gap 報告が「業務に聞くべき質問」を掘り出せることを確かめた。

## Decision

コアドメイン（申請の状態・承認ルール・審査）は Souther で書く（`apps/api/src/main/souther/travel.sou`）。
Java（Spring Boot）は注入する behavior の実装（時刻・社員台帳）と REST の境界だけを持つ。

- モデルの語彙は日本語識別子のまま。REST のワイヤ形式は英語キーで、変換は `EnglishWire` の 1 クラスに閉じ込める。
- 業務上の「だめ」（理由不足・権限なし）は例外ではなく結果のケースとして返す。
- 規則の説明は [業務ルール](../wiki/business-rules.md) に書き、モデルの節と対応させる。

## Consequences

- 規則はコンパイラが網羅性を検査する（結果のケースが増えると Java 側の `switch` がコンパイルエラーになる）。
- Souther は新しい言語で、配布・ビルド（Maven プラグイン）と JVM の環境設定に手間がかかる（`apps/api/scripts/env.sh`）。
- OpenAPI の schema はモデルから自動では出ないので、`WireSchemas` に手で写し、`WireSchemaCoverageTest`（生成型との全フィールド照合）と
  `WireContractTest`（代表ケースの応答）でずれを検査する
  （[API 仕様](../wiki/api-spec.md)）。
- 境界の英語化により、フロントエンド（[0003](0003-react-typescript-spa-frontend.md)）は日本語識別子を意識しない。
