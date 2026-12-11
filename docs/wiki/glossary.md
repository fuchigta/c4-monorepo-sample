---
title: 用語集
type: reference
sources:
  - apps/api/src/main/java/trial/app/EnglishWire.java
related: [business-rules.md, api-spec.md]
updated: 2026-12-11
---

# 用語集（モデルの日本語 ⇔ ワイヤの英語）

モデル（Souther）の語彙は日本語、REST のワイヤ形式は英語。対応表の正本は `EnglishWire.java` で、ここはその写し。

| モデル | ワイヤ | 意味 |
|---|---|---|
| 申請者 | `applicant` | 申請した社員の ID |
| 行き先 / 目的 | `destination` / `purpose` | 自由文（列挙値と同じ文字列でも変換しない） |
| 出張期間（出発日・帰着日） | `period` (`startsOn`・`endsOn`) | 日付 |
| 予定費用 | `estimatedCost` | 円 |
| 理由 | `justification` | 役員承認に回すときの説明 |
| 承認ルート | `route` | `{"type":"ManagerApproval"}` / `{"type":"ExecutiveApproval","justification":…}` |
| 提出済み / 承認済み / 却下済み | `type: Submitted / Approved / Rejected` | 申請の状態 |
| 提出日時・承認日時・却下日時 | `submittedAt`・`approvedAt`・`rejectedAt` | ローカル日時（秒が 0 のときは `HH:mm` まで） |
| 承認者・却下者 | `approvedBy`・`rejectedBy` | 審査した社員の ID |
| 却下コメント | `comment` | 却下の理由 |
| 理由が必要 | `JustificationRequired` | 上限超えで理由がない |
| 権限なし | `NotAuthorized` | 本人審査・職位不足 |
| 社員が見つからない | `UnknownEmployee` | 審査者が台帳にいない |
| 一般職 / 部長 / 役員 | `Staff` / `Manager` / `Executive` | 職位 |

規則そのものは [業務ルール](business-rules.md)。
