---
title: 配置
type: spec
sources:
  - infra/oci/main.tf
  - infra/oci/modules/network/main.tf
  - infra/oci/modules/compute/main.tf
related: [api-spec.md, notification-spec.md, ../adr/0002-collect-everything-in-monorepo.md, ../adr/0003-react-typescript-spa-frontend.md]
updated: 2026-12-11
---

# 配置（本番想定。このサンプルではデプロイしない）

C4 のデプロイメント図と OpenTofu のモジュールを 1 対 1 に対応させる。

| デプロイメント図のノード | 中身 | OpenTofu |
|---|---|---|
| 利用者の端末 › ブラウザ | Web フロントエンド（SPA の実行） | — |
| Cloudflare › Cloudflare Pages | `apps/web/dist` の静的配信 | 対象外（Pages はダッシュボード／wrangler で設定） |
| OCI › VCN | VCN・インターネットゲートウェイ・ルート表・セキュリティリスト | `infra/oci/modules/network` |
| OCI › VCN › パブリックサブネット › VM | api（JVM）・notifier・PostgreSQL が同居 | `infra/oci/modules/compute` |

## 通信

- ブラウザ → Cloudflare Pages: HTTPS（SPA の取得）。
- ブラウザ → VM の api: HTTPS 443（セキュリティリストで 443 のみ公開。TLS 終端は VM 上のリバースプロキシを想定）。
  別オリジンになるので api 側で CORS を許可する（[ADR 0003](../adr/0003-react-typescript-spa-frontend.md)）。
- api → notifier、api → PostgreSQL: VM 内の loopback（外に公開しない）。
- 管理用 SSH 22 は `admin_cidr` 変数で指定した送信元だけに開ける。

## 変数（認証情報はコードに書かない）

`tenancy_ocid`・`compartment_ocid`・`region`・`ssh_public_key`・`admin_cidr` など。OCI の API 鍵は
`~/.oci/config` か環境変数で渡し、リポジトリに置かない（`infra/oci/README.md`）。
