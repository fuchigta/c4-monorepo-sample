# 4. 承認依頼の通知は Go の別サービスにし、api から best-effort で呼ぶ

Date: 2026-12-11

## Status

Accepted

## Context

申請が提出されたら、承認ルートに応じた承認者（部長承認なら部長、役員承認なら役員）へ承認依頼を通知したい。
通知の手段（メール・チャット）は将来変わりやすく、申請の規則（コアドメイン）とは変更の理由が異なる。
一方でこのサンプルにメッセージブローカーを足すと、デプロイメント（OCI VM 1 台）が重くなる。

## Decision

- 通知は `services/notifier`（Go）の別コンテナとし、`POST /approval-requests` だけを公開する。
- api は提出が成立して保存した直後に notifier を同期 HTTP で呼ぶ。失敗しても提出は成立させ、警告ログだけ残す（best-effort）。
- 本文は英語キー（`requestId`・`applicant`・`route`・`estimatedCost`）。仕様は [通知仕様](../wiki/notification-spec.md)。

## Consequences

- 申請の正本は api（データベース）にあり、通知が落ちても業務は止まらない。代わりに通知の取りこぼしがありうる。
  本番では送信記録とリトライ（またはアウトボックス）が要る。
- notifier は未知のキーを拒否するので、api 側の本文がずれると 400 になる。`ApprovalRequestNotifierTest` が本文の形を固定する。
- 宛先の決定（ルート → 承認者）は notifier が持つ固定表で、社員台帳とは同期していない（サンプルの割り切り）。
