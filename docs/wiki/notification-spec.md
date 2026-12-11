---
title: 通知仕様
type: spec
sources:
  - services/notifier/main.go
  - apps/api/src/main/java/trial/app/ApprovalRequestNotifier.java
related: [api-spec.md, business-rules.md, ../adr/0004-notify-approvers-best-effort.md]
updated: 2026-12-11
---

# 通知仕様（承認依頼）

notifier（`services/notifier`、Go）は承認依頼を受けて承認者に通知する。方針は [ADR 0004](../adr/0004-notify-approvers-best-effort.md)。

## `POST /approval-requests`

api が提出の成立直後に呼ぶ。本文（未知のキーは 400）:

```json
{"requestId":"TR-0002","applicant":"e-001","route":"ExecutiveApproval","estimatedCost":150000}
```

| route | 宛先 | 根拠 |
|---|---|---|
| `ManagerApproval` | m-001（部長） | [R8](business-rules.md#規則): 部長承認は部長以上が審査 |
| `ExecutiveApproval` | x-001（役員） | R8: 役員承認は役員だけが審査 |

応答は 202 と送信記録。サンプルでは実際のメール・チャット送信はせず、標準出力への JSON ログと
`GET /approval-requests`（送信記録の一覧）だけ。

## 失敗時

api 側は 2 秒でタイムアウトし、どんな失敗（接続不可・5xx・壊れた応答）でも提出は成立させて警告ログを残す（[API 仕様](api-spec.md#通知)）。
