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
- `docs/wiki/business-rules.md` — 業務ルール。正本は `apps/api/src/main/souther/travel.sou`。
- `docs/adr/` — 設計判断。

## 3. 各アプリへ

| 対象 | 入口 | 検証 |
|---|---|---|
| API | `apps/api/README.md` | `. apps/api/scripts/env.sh && (cd apps/api && mvn package)`（env.sh はこの作業環境向けで CI は使わない） |
| Web | `apps/web/README.md` | `pnpm web:gen-api && pnpm web:build` |
| 通知 | `services/notifier/README.md` | `go build ./... && go vet ./... && go test ./...` |
| 静的サイト | `README.md`（静的サイトの節） | `. apps/api/scripts/env.sh && pnpm site:build`（出力 `site/dist`、サイト内リンク検査つき） |
| インフラ | `infra/oci/README.md` | `tofu init -backend=false && tofu validate`（**apply しない**。Claude Code では `.claude/settings.json` の deny が `tofu apply`・`destroy` を拒否する） |

## 変更するときの決まり（CI で見るものは括弧書き。ほかは文書だけの約束）

- 規則を変えるなら `.sou` → `docs/wiki/business-rules.md` → 必要なら ADR の順に揃える。
- API のワイヤ形式を変えたら `mvn test -Dopenapi.update=true` → `pnpm web:gen-api` → `pnpm web:build`
  （CI は schema.d.ts を作り直して差分がないことを見る）。REST の英日対応は `EnglishWire.java` にだけ置く。
- C4 要素を足し引きしたら両方のモデル（LikeC4 と Structurizr）を直し、`pnpm c4:likec4:validate`・
  `pnpm c4:structurizr:check`・`pnpm check:c4-sync`・`pnpm check:links` を通す（CI は各モデルの妥当性と、
  2 モデルの要素の識別子・関係の始点と終点の一致を見る。ラベル・説明・リンクの一致は見ない。`check:c4-sync` は
  `c4:structurizr:check` が書き出す `build/identifiers.json` を読むので、その後に実行する）。
  例外: 要件トレース（`architecture/likec4/trace.c4`、`#trace` タグの種別）と `docs.c4` のドキュメント要素は
  LikeC4 だけに置き、Structurizr には足さない（一致検査もこれらを除く）
  （理由は `docs/wiki/requirements-trace.md`）。API の operation を足し引きしたら `trace.c4` の operation も直し、`pnpm c4:likec4:trace` を通す。
  要件の影響範囲は LikeC4 MCP（`.mcp.json` の `likec4`）で引ける。要件 ID（REQ-07 等）は metadata の
  `reqId` にあるため `search-element` では引けず、`query-by-metadata`（key=`reqId`）で要素を特定してから
  `query-incomers-graph` 等で辿る。
- wiki のページを足したら `docs/wiki/index.md` の表と `docs/wiki/log.md` を更新する（llmwiki の約束。CI は
  `pnpm check:docs` で表の掲載漏れと ADR の索引漏れを見る。log.md の追記は見ない）。
- ADR は adr-tools 形式（`NNNN-slug.md`、1 行目 `# N. タイトル`、`Date: YYYY-MM-DD`、見出し `## Status`・`## Context`・
  `## Decision`・`## Consequences` とステータス値は英語）。Structurizr の `!adrs` がこの形式で読むが、崩れても
  ファイル名の番号以外は黙って読み替えるため、CI の `pnpm check:docs` で見る。
- コミットは Conventional Commits＋日本語の要約が慣習（検査はない）。

## 品質ゲート（値と根拠は各設定ファイルが正）

- Check（`.github/workflows/check.yml`）が上の表の検証を回す。main への push で Pages が `site/dist` を公開する。
- 複雑度は cccc（`cccc.toml`、`.mjs` も es として測る）、重複は jscpd（`.jscpd.json`、行の重複率と比べる）。
  どちらもラチェットで、実測が下がったら閾値も下げ、緩めない。jscpd を手元で測るときは `--ignore` を渡さない（設定の ignore を置き換える）。
- Dependabot は github-actions のみで、composite action（`.github/actions/setup`）内の版も追う。言語側の依存は security updates で受ける。

## 環境の注意（この作業環境）

- `/tmp` は 512MB の tmpfs。ビルド成果物や OpenTofu のプラグインキャッシュを置かない。
- JVM からの TCP 接続は loopback 宛てでもサンドボックスに遮断される（"muse: Other TCP connections is turned off"）。
  そのため api のテストは MockMvc で、api → notifier の実通信はここでは成立しない（通知は警告ログで終わる）。
