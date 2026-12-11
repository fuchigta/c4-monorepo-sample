---
title: API 仕様
type: spec
sources:
  - apps/api/openapi.json
  - apps/api/src/main/java/trial/app/TravelRequestResourceController.java
  - apps/api/src/main/java/trial/app/TravelRequestController.java
related: [business-rules.md, glossary.md, screen-spec.md, notification-spec.md, ../adr/0001-use-souther-for-core-domain.md]
updated: 2026-12-11
---

# API 仕様

OpenAPI の正本は `apps/api/openapi.json`（起動中は `/v3/api-docs`、Swagger UI は `/swagger-ui.html`）。
キーと列挙値の英語名は [用語集](glossary.md)、規則は [業務ルール](business-rules.md)。

## 保存つき（Web フロントエンド用。このモノレポで追加）

| メソッド・パス | 本文 | 成功 | 失敗 |
|---|---|---|---|
| `GET /travel-requests` | — | 200 `StoredTravelRequest[]` | — |
| `GET /travel-requests/{id}` | — | 200 `StoredTravelRequest` | 404 `NotFound` |
| `POST /travel-requests` | `Draft` | 201 `StoredTravelRequest`（承認依頼を通知） | 400 `InvalidInput`、422 `JustificationRequired` |
| `POST /travel-requests/{id}/review` | `Decision`（`Approve`／`Reject`） | 200 `StoredTravelRequest` | 400、403 `NotAuthorized`、404、409 `AlreadyReviewed`、422 `UnknownEmployee` |

`StoredTravelRequest` は `{"id":"TR-0001","request":{…}}`。`request` は下の stateless API と同じワイヤ形式で、包むだけにしている。

## stateless（souther-trial から引き継ぎ、保存しない）

| メソッド・パス | 本文 | 成功 |
|---|---|---|
| `POST /travel-requests/submit` | `Draft` | 200 `Submitted` |
| `POST /travel-requests/review` | `{"request": Submitted, "decision": Decision}` | 200 `Approved`／`Rejected` |

ワイヤ形式は souther-trial の現行形（findings 12 節: `route` は両ケースともオブジェクト）のまま。

## OpenAPI の作り方と検査

- コントローラは `JsonNode` を受けて生成デコーダに渡すので、springdoc は形を推論できない。
  `WireSchemas`（形だけの record）に英語ワイヤの形を手で写し、注釈から参照している。
- `WireContractTest` が代表ケースの実際の応答を、宣言した schema と突き合わせる（キーの過不足・`type` の値）。
- `OpenApiDocumentTest` がコミット済みの `openapi.json` と実装の出力を突き合わせる。更新は `mvn test -Dopenapi.update=true`。
  更新したら `apps/web` で `pnpm gen:api` を実行する（[画面仕様](screen-spec.md) の型がここから生成される）。

## データの保存（割り切り）

C4 モデルでは PostgreSQL のデータベースを置いているが、サンプルの実装はメモリ上の保存（`InMemoryTravelRequestStore`）だけ。
再起動で消える。`TravelRequestStore` のインターフェースが差し替え点。審査は「現在の状態が提出済みのときだけ差し替える」
比較つき更新で二重審査（409）を防ぐ。

## 通知

提出が成立したら notifier へ承認依頼を送る（best-effort、[通知仕様](notification-spec.md)）。
送れなくても 201 を返し、警告ログだけ残す。
