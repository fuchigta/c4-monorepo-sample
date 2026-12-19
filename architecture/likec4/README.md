# architecture/likec4 — LikeC4 版

| ファイル | 中身 |
|---|---|
| `likec4.config.json` | プロジェクト設定（名前 `travel`） |
| `spec.c4` | 要素の種類。C4 の種類に加えて `adr`・`spec`・`docset`（ドキュメントを要素として置く）を定義 |
| `model.c4` | 論理モデル（人・システム・コンテナ・関係）と、ADR・wiki・コードへの `link` |
| `docs.c4` | ADR と仕様書を要素として置き、`decides`／`specifies` の関係でコンテナに結ぶ試み |
| `deployment.c4` | 本番配置（OCI 側は `infra/oci` のモジュールと 1 対 1） |
| `trace.c4` | 要件トレースの試み: 要件・機能・画面・API 操作・テストを `satisfy`／`verify`／`refine`／`allocate` で結ぶ（LikeC4 だけ。[試行の記録](../../docs/wiki/requirements-trace.md)） |
| `views.c4` | Structurizr 版と対応するビュー + `decisions`（ドキュメント要素つき）+ `trace*`（要件トレース） |
| `scripts/` | `trace.mjs`（トレースのグラフの読み込みと検査）・`check-trace.mjs`（CI 用） |

```sh
pnpm install                 # リポジトリのルートで（pnpm workspace）
pnpm run validate            # likec4 validate
pnpm run check:trace         # 要件トレースの検査（辺の型・apps/api/openapi.json とのずれ・symbol）
pnpm run dev                 # likec4 start（ブラウザでプレビュー。リンクから docs やコードを開ける）
pnpm run build               # 静的サイトを dist/ に書き出す
pnpm run export:png          # dist/png に PNG（Playwright の Chromium が要る）
```

- `link` は相対パス（このファイルからの相対）で書け、1 要素に複数、ラベルつきで付けられる。
- `likec4 validate` は相対リンクの実在を確かめない。リポジトリのルートの `node scripts/check-links.mjs` が
  `likec4 export json` の結果から確かめる。
- PNG のスナップショットは `../renders/likec4/`。
- `node_modules/likec4/skills/likec4-dsl/` にエージェント向けの DSL リファレンス（skill）が同梱されている。
