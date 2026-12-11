# services/notifier — 承認依頼の通知（Go）

仕様は [docs/wiki/notification-spec.md](../../docs/wiki/notification-spec.md)、方針は [ADR 0004](../../docs/adr/0004-notify-approvers-best-effort.md)。

```sh
export PATH="$HOME/.local/go/bin:$PATH"
go build ./... && go vet ./... && go test ./...
go run . -addr :18081
curl -X POST localhost:18081/approval-requests -d '{"requestId":"TR-0001","applicant":"e-001","route":"ManagerApproval","estimatedCost":50000}'
curl localhost:18081/approval-requests      # 送信記録
```
