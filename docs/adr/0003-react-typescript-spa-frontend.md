# 3. フロントエンドは React + TypeScript の SPA とする

Date: 2026-12-11

## Status

Accepted

## Context

画面は申請の作成・一覧・承認の 3 つで、サーバ側の描画が要る要件（SEO、初期表示の速さ）はない。
配信は静的ホスティング（Cloudflare Pages）で足り、API とは別に配置できると運用が単純になる。
API の形が変わったとき、フロントエンドが型で気づけることが重要（[API 仕様](../wiki/api-spec.md)）。

## Decision

- Vite + React + TypeScript の SPA とし、ビルド成果物（`apps/web/dist`）を Cloudflare Pages で配信する。
- API の型は `apps/api/openapi.json` から openapi-typescript で生成し（`pnpm gen:api`）、
  openapi-fetch で呼ぶ。手書きの型定義は置かない。
- 認証はこのサンプルの範囲外とし、固定ユーザーを画面で切り替える（[画面仕様](../wiki/screen-spec.md)）。

## Consequences

- API のワイヤ形式が変わると `pnpm build`（`tsc -b`）が落ちるので、ずれに早く気づける。
- `openapi.json` はコミットし、api 側の `OpenApiDocumentTest` が実装との一致を検査する。
- 本番では Pages と API が別オリジンになるため、API 側で CORS を許可する（`APP_CORS_ALLOWED_ORIGINS`）。
- TypeScript は openapi-typescript 7 の peer 指定（`^5.x`）に合わせて 5.9 に留める。
