# apps/web — React + TypeScript（Vite SPA）

画面仕様は [docs/wiki/screen-spec.md](../../docs/wiki/screen-spec.md)、方針は [ADR 0003](../../docs/adr/0003-react-typescript-spa-frontend.md)。

```sh
pnpm install          # リポジトリのルートで
pnpm gen:api          # ../api/openapi.json → src/api/schema.d.ts（openapi-typescript）
pnpm build            # tsc -b（型チェック）+ vite build → dist/
pnpm dev              # http://localhost:5173。/travel-requests は api（:18080）へプロキシ
```

API の型は `src/api/schema.d.ts`（生成物）だけを使い、手書きの型は置かない（`src/api/client.ts` は生成型の別名と openapi-fetch のクライアントだけ）。
本番は `VITE_API_BASE_URL` に api の URL を入れてビルドし、api 側で `APP_CORS_ALLOWED_ORIGINS` を設定する。
