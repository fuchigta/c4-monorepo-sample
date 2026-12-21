# C4 モノレポ構成サンプル（出張申請ワークフロー）

「AI 時代はコンテキストを集めるのが鍵」という前提で、フロントエンド・バックエンド・通知サービス・インフラ（IaC）・
設計判断（ADR）・要件／仕様（wiki）を 1 つのリポジトリに集めたサンプル。C4 モデルを入口にして、
各要素からリンクで ADR・仕様・コードへ辿れる構成が実際にどう見え、どう使えるかを確かめるためのもの。
C4 モデルは **Structurizr DSL と LikeC4 の両方**で同じシステムを書き、比べられるようにしている。

デプロイはしない。ローカルで動かして見られる状態までが完成形。エージェントの入口は [AGENTS.md](AGENTS.md)。

## 構成

```
architecture/
  structurizr/   Structurizr DSL（workspace.dsl）と検証ツール（tool/、公式ライブラリでパース・リンク検査・Mermaid 書き出し）
  likec4/        LikeC4 モデル（.c4）。ADR・仕様を「要素」として置く試み（docs.c4）と要件トレースの試み（trace.c4）を含む
  renders/       両方のビューを PNG にしたスナップショット（見比べ用）
docs/
  adr/           ADR 4 本（Nygard 形式・日本語・adr-tools のファイル形式）
  wiki/          要件・仕様（llmwiki 形式: index.md・log.md と、front matter つきのページ）
apps/
  web/           React + TypeScript（Vite SPA）。API の型は OpenAPI から生成
  api/           Spring Boot 4 + Souther 0.5（souther-trial のモデルとラップを流用）+ springdoc
services/
  notifier/      Go の承認依頼通知サービス（api から best-effort で呼ばれる）
infra/
  oci/           OpenTofu（OCI の VCN・セキュリティリスト・VM）。apply しない
scripts/
  check-links.mjs  LikeC4 のリンクと Markdown の相対リンク・見出しアンカーの検査
  check-c4-sync.mjs  LikeC4 と Structurizr の要素の識別子・関係の一致検査
  check-docs.mjs   ADR の adr-tools 形式と wiki 索引（docs/wiki/index.md）の掲載漏れの検査
site/
  build.mjs      図（LikeC4・Structurizr）と ADR・wiki・リンク先のコードを 1 つの静的サイトにする（出力は site/dist、git 管理外）
  serve.mjs      site/dist をサブパスで配信して確かめる静的サーバ
```

C4 の要素とディレクトリの対応:

| C4 要素 | コード | 仕様 | ADR |
|---|---|---|---|
| Web フロントエンド | `apps/web` | [画面仕様](docs/wiki/screen-spec.md) | [0003](docs/adr/0003-react-typescript-spa-frontend.md) |
| API | `apps/api` | [API 仕様](docs/wiki/api-spec.md)・[業務ルール](docs/wiki/business-rules.md) | [0001](docs/adr/0001-use-souther-for-core-domain.md) |
| 通知サービス | `services/notifier` | [通知仕様](docs/wiki/notification-spec.md) | [0004](docs/adr/0004-notify-approvers-best-effort.md) |
| データベース | （メモリ実装で代用） | [API 仕様 › データの保存](docs/wiki/api-spec.md#データの保存割り切り) | — |
| デプロイメント（OCI） | `infra/oci` | [配置](docs/wiki/deployment.md) | [0002](docs/adr/0002-collect-everything-in-monorepo.md) |

## 起動・検証コマンド

前提: Node 24 / pnpm 12（`~/.local/bin`）、JDK 25・Maven・souther は `apps/api/scripts/env.sh`、Go は `~/.local/go/bin`、
OpenTofu は `~/.local/opentofu-1.13.11/tofu`。`/tmp` にビルド成果物を置かないこと。

```sh
pnpm install                                   # ルートで 1 回（web・likec4・structurizr の Node 依存）
. apps/api/scripts/env.sh                      # Java 系を使う前に

# C4 モデル
pnpm c4:likec4:dev                             # LikeC4 のプレビュー（likec4 start）
pnpm c4:likec4:validate && pnpm c4:likec4:build   # 検証と静的サイト（architecture/likec4/dist）
pnpm c4:likec4:trace                           # 要件トレースの検査（辺の型・openapi.json とのずれ）
pnpm c4:structurizr:check                      # Structurizr: パース・リンク検査・Mermaid/PlantUML 書き出し
pnpm c4:structurizr:render                     # Structurizr の Mermaid 版を http://localhost:4174 で表示
pnpm check:c4-sync                             # 2 モデルの一致検査（c4:structurizr:check の後に）
pnpm check:links                               # LikeC4 のリンクと Markdown のリンク切れ検査
pnpm check:docs                                # ADR の形式と wiki 索引の掲載漏れ

# アプリ（別々のターミナルで）
(cd services/notifier && go run . -addr :18081)
(cd apps/api && mvn package && java -jar target/travel-api-0.1.0-SNAPSHOT.jar)   # :18080
pnpm web:gen-api && pnpm web:dev               # http://localhost:5173（api へプロキシ）

# インフラ（apply はしない）
(cd infra/oci && tofu init -backend=false && tofu validate)
```

## 静的サイト（図とドキュメント）

C4 の図（LikeC4・Structurizr）と ADR・wiki を 1 つの静的サイトとして `site/dist/` に書き出す。
すべて相対パスなので、Cloudflare Pages などにそのまま置ける（ドメイン直下でもサブパスでも動く）。デプロイはしない。

```sh
pnpm install
. apps/api/scripts/env.sh        # Structurizr の検証ツール（JDK・Maven）を使うため
pnpm site:build                  # site/dist に書き出し、最後にサイト内リンクを検査する（失敗すれば終了コード 1）
pnpm site:serve                  # http://localhost:4175/c4-sample/ で確認（引数でポートとサブパスを変えられる: pnpm site:serve 8080 docs）
```

| サイト内のパス | 中身 | 作り方 |
|---|---|---|
| `index.html` | トップ（狙いと各セクションへの入口） | `site/build.mjs` |
| `architecture/likec4/` | LikeC4 の静的サイト（操作できる図） | `likec4 build --base ./ --use-hash-history`。モデルの写しの `link` を `.html` に書き換えてからビルドする |
| `architecture/structurizr/index.html` | Structurizr の 4 ビュー（Mermaid）と要素のリンク一覧 | `pnpm c4:structurizr:check` の書き出し（`build/*.mmd`・`workspace.json`） |
| `architecture/structurizr/decisions*`・`documentation*` | `!adrs` の ADR 4 件・`!docs` の 9 節（Structurizr が取り込んだ内容） | `workspace.json` の documentation |
| `architecture/trace/index.html` | 要件トレース（トレーサビリティマトリクス・要件 × テスト・カバレッジ） | `architecture/likec4/trace.c4` を LikeC4 の API（`LikeC4.fromWorkspace`）で読んで生成（[試行の記録](docs/wiki/requirements-trace.md)）。検査に落ちたらビルドが失敗する |
| `architecture/renders/` | 両ツールの PNG スナップショットの比較 | `architecture/renders/` の写し |
| `docs/adr/`・`docs/wiki/` | ADR と wiki の HTML（見出しアンカーつき） | Markdown を marked で変換 |
| `apps/…`・`services/…`・`infra/…` の `*.html` | 図やドキュメントからリンクされたコードの写し | リンク先から自動で集める |

- 配置はリポジトリと同じ（`docs/wiki/x.md` → `docs/wiki/x.html`）。モデルや Markdown の相対リンクは拡張子を `.html` にするだけで
  サイト内でも同じ場所を指す。
- 既存の `architecture/likec4/dist`（`pnpm c4:likec4:build`）は `base` が `/` 固定でサブパスに置けず、リンクも `.md` を指すため、
  サイトには取り込まず、上のとおりビルドし直している（モデル本体は変えない）。
- Structurizr の Mermaid 書き出しは `click` の URL を引用符なしで出し、Mermaid がリンクとして扱わない。サイトでは
  `click <id> href "<URL>"` に直し、`REPO_URL` の絶対 URL をサイト内のページへの相対リンクに置き換えている。

## 比較の観点（Structurizr DSL と LikeC4）

| 観点 | Structurizr DSL | LikeC4 |
|---|---|---|
| 要素の種類 | C4 の固定の種類（person / softwareSystem / container / component）+ タグ | `specification` で自由に定義（このサンプルでは `adr`・`spec` も定義） |
| リンク | `url` は 1 要素 1 本、絶対 URL のみ。2 本目以降は `properties`（UI でリンクにならない） | `link` を複数、相対パス・ラベルつきで書ける |
| ドキュメント接続 | `!adrs`／`!docs` で取り込み、UI の Decisions／Documentation 画面で読める（ADR は adr-tools 形式が必要） | 取り込み機能はない。リンクで辿るか、ADR を要素として置いて関係で結ぶ |
| 検証 | パーサがエラー行を示す。リンクの実在は見ない（`tool/` で検査） | `likec4 validate`。リンクの実在は見ない（`scripts/check-links.mjs` で検査） |
| レンダリング | 公式 UI は war／Docker（war は checksum 非公開）。ここでは Mermaid/PlantUML 書き出しで代用 | npm だけで dev サーバ・静的サイト・PNG まで出る |
| デプロイメント図 | `deploymentEnvironment` / `deploymentNode` / `infrastructureNode` / `containerInstance` が C4 の語彙どおり | `deployment` ブロックで `instanceOf`。ノードの種類も自分で定義 |

評価の詳細（どちらがこの用途に合うか）は [docs/wiki/c4-tool-comparison.md](docs/wiki/c4-tool-comparison.md)。
