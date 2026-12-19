# AGENTS.md — エージェント向けの入口

このリポジトリは出張申請システムの C4 モノレポ構成サンプル。全体像はこの順で掴む。

## 1. 構造を掴む（architecture）

1. `architecture/likec4/model.c4` — 人・システム・コンテナ・関係。各要素の `link` が ADR・仕様・コードを指す。
2. `architecture/likec4/deployment.c4` — 本番配置。OCI 側のノードは `infra/oci/modules/*` と 1 対 1。
3. `architecture/likec4/docs.c4` — どの ADR・仕様がどのコンテナに効いているか（`decides`／`specifies` の関係）。
4. 同じモデルの Structurizr 版は `architecture/structurizr/workspace.dsl`（識別子は揃えてある）。

機械可読に読むなら `cd architecture/likec4 && pnpm exec likec4 export json -o dist/model.json`（リンクは解決済み）。

## 2. 判断と仕様を読む（docs）

- `docs/wiki/index.md` — wiki の索引（ページ一覧と対応する C4 要素）。まずここ。
- `docs/wiki/business-rules.md` — 業務ルール R1〜R10。正本は `apps/api/src/main/souther/travel.sou`。
- `docs/adr/` — 設計判断（0001〜0004）。

## 3. 各アプリへ

| 対象 | 入口 | 検証 |
|---|---|---|
| API | `apps/api/README.md` | `. apps/api/scripts/env.sh && (cd apps/api && mvn package)` |
| Web | `apps/web/README.md` | `pnpm web:gen-api && pnpm web:build` |
| 通知 | `services/notifier/README.md` | `go build ./... && go vet ./... && go test ./...` |
| 静的サイト | `README.md`（静的サイトの節） | `. apps/api/scripts/env.sh && pnpm site:build`（出力 `site/dist`、サイト内リンク検査つき） |
| インフラ | `infra/oci/README.md` | `tofu init -backend=false && tofu validate`（**apply しない**） |

## 変更するときの決まり

- 規則を変えるなら `.sou` → `docs/wiki/business-rules.md` → 必要なら ADR の順に揃える。
- API のワイヤ形式を変えたら `mvn test -Dopenapi.update=true` → `pnpm web:gen-api` → `pnpm web:build`。
  REST の英日対応は `EnglishWire.java` にだけ置く。
- C4 要素を足し引きしたら **両方のモデル**（LikeC4 と Structurizr）を直し、`pnpm c4:likec4:validate`・
  `pnpm c4:structurizr:check`・`pnpm check:links` を通す。
  例外: 要件トレース（`architecture/likec4/trace.c4`、`#trace` タグの種別）は LikeC4 だけの試行で、Structurizr には足さない
  （理由は `docs/wiki/requirements-trace.md`）。API の operation を足し引きしたら `trace.c4` の operation も直し、`pnpm c4:likec4:trace` を通す。
  要件の影響範囲は LikeC4 MCP（`.mcp.json` の `likec4`）で引ける。要件 ID（REQ-07 等）は metadata の
  `reqId` にあるため `search-element` では引けず、`query-by-metadata`（key=`reqId`）で要素を特定してから
  `query-incomers-graph` 等で辿る。
- wiki のページを足したら `docs/wiki/index.md` の表と `docs/wiki/log.md` を更新する（llmwiki の約束）。
- ADR は adr-tools 形式を守る（ファイル名 `NNNN-slug.md`、1 行目 `# N. タイトル`、`Date: YYYY-MM-DD`、
  見出し `## Status`・`## Context` は英語のまま、ステータスは `Accepted` などの英語）。Structurizr の `!adrs` がこの形式で読む。

## 環境の注意（この作業環境）

- `/tmp` は 512MB の tmpfs。ビルド成果物や OpenTofu のプラグインキャッシュを置かない。
- JVM からの TCP 接続は loopback 宛てでもサンドボックスに遮断される（"muse: Other TCP connections is turned off"）。
  そのため api のテストは MockMvc で、api → notifier の実通信はここでは成立しない（通知は警告ログで終わる）。
