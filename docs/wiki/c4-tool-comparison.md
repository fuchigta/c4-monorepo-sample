---
title: C4 ツールの比較（Structurizr DSL と LikeC4）
type: evaluation
sources:
  - architecture/structurizr/workspace.dsl
  - architecture/likec4/
  - architecture/renders/
related: [index.md, ../adr/0002-collect-everything-in-monorepo.md]
updated: 2026-12-12
---

# C4 ツールの比較（Structurizr DSL と LikeC4）

同じモデル（人 2・システム 1・コンテナ 4・本番配置 1・動的ビュー 1）を両方で書き、検証・描画まで通した所見。
描画結果は `architecture/renders/`。

## 観点ごとの所見

### 書き味

- **Structurizr**: C4 の語彙が言語に組み込まれていて、迷いが少ない。`!identifiers hierarchical` にすると、
  デプロイメント要素の関係をフルパス（`production.oci.vcn.subnet.vm.jvm.apiInstance`）で書く必要があり長い。
  パースエラーは行番号つきで分かりやすい。
- **LikeC4**: 最初に `specification` で種類を定義する手間はあるが、その分「ADR」「仕様書」「インフラノード」のような
  独自の種類を自然に置ける。今回は最初の `validate` で通った（同梱の agent skill のリファレンスを読んで書いた）。
  description の Markdown 内で `[[travel.notifier]]` と要素を参照できる（PNG ではリンク表記のまま出る）。

### ADR・ドキュメントとの接続

- **Structurizr**: `!adrs`／`!docs` でワークスペースに取り込めるのが最大の強み（ADR 4 件・wiki 8 節を取り込めた）。
  ただし (1) ADR は adr-tools の形式（`# N. タイトル`、`Date:`、英語の `## Status`／`## Context` 見出しと英語のステータス語）に
  合わせる必要がある、(2) 要素の `url` は 1 本・絶対 URL のみで、リポジトリ内ファイルへは仮の `REPO_URL` を介すしかない、
  (3) wiki ページ間の相対リンクや YAML front matter は取り込み後の表示で崩れる見込み（取り込みは Markdown をそのまま読むだけ）。
- **LikeC4**: 取り込み機能はないが、`link ../../docs/adr/0001-….md 'ADR 0001'` のように相対パス・複数・ラベルつきで
  書け、リポジトリ上のファイルにそのまま飛べる。dev サーバでもエディタ拡張でも同じリンクが効く。

#### ADR を要素として置く形（LikeC4 の `docs.c4`・`decisions` ビュー）の評価

- 良い点: 「API に効いている判断・仕様はどれか」が 1 枚で見える（`renders/likec4/decisions.png`）。
  関係はモデルの一部なので、`likec4 export json` や MCP サーバ経由でエージェントが「API に関係する ADR」を問い合わせられる。
- 悪い点: ADR のタイトルを `.c4` に写すので、ADR を追加・改題するたびに二重管理になる。図は 9 枚のドキュメントで混み、
  C4 の通常ビューからは `exclude * where kind is adr` などで毎回除く必要がある。
- 見立て: **辿るためのリンクは要素の `link` で十分**で、普段使いはリンクだけの方がよい。ADR を要素にする価値は
  「判断と構造の対応表」を図・データとして持ちたいときに限られ、使うなら `docs/adr` から `docs.c4` を生成する
  （手で書かない）ことが前提。

### レンダリングの見え方

- **Structurizr**: 公式の UI（local）は war／Docker 配布で、war にチェックサムが公開されていないため今回は使っていない。
  代わりに公式ライブラリの Mermaid 書き出しを描いた。情報は揃うが見た目は素朴で、ノード内の文字が小さい。
  公式 UI を使えば Decisions／Documentation 画面とあわせて見られるはずだが、未確認。
- **LikeC4**: npm パッケージだけで dev サーバ・静的サイト（6.9 MB）・PNG（Playwright の Chromium）が出る。
  人の形・ブラウザ・データストアの形状、要素の詳細パネル、リンクからの遷移まで揃い、見た目は LikeC4 が上。
  デプロイメント図は既定色だと入れ子のノードとコンテナが同じ青で見分けにくく、ノードを灰色にした。

### デプロイメント図の書きやすさ

- **Structurizr**: `deploymentEnvironment`／`deploymentNode`／`infrastructureNode`／`containerInstance` が C4 の定義どおりで、
  モデルの関係がインスタンス間に自動で引かれる。`properties` に `tofu.module` を置いて IaC のモジュールと対応させた。
- **LikeC4**: `instanceOf` と自由定義のノード種類で同じことが書け、論理モデルの関係も自動で継承される。
  `metadata` に `tofu_module` を置いた。書く量はほぼ同じ。

### エージェントが読み書きしやすいか

- **LikeC4**: パッケージに agent 向けの skill（DSL・CLI のリファレンス 3,400 行）が同梱され、`likec4 validate --json`、
  `likec4 export json`（リンクが解決済みのモデル）、`likec4 mcp`（MCP サーバ）がある。ファイル分割（spec／model／docs／deployment／views）も
  自由で、変更範囲を絞りやすい。エージェントの「書く → 検証 → 直す」が npm だけで閉じる。
- **Structurizr**: DSL は 1 ファイルで全体が読めるのが利点（`!include` で分割もできる）。検証には JVM と
  パーサ（今回は自作の小ツール）が要る。`workspace.json` を書き出せばモデルを機械可読にできる。

### 静的サイトへの書き出し（Pages 向け）

両方の図と ADR・wiki を 1 つの静的サイトにした（`pnpm site:build`、[README](../../README.md#静的サイト図とドキュメント)）。

- **LikeC4**: `likec4 build` 1 コマンドで操作できる図のサイトが出る。サブパスに置くには `--base ./ --use-hash-history` が要る
  （既定は `/` 固定）。要素の `link` は UI がページ基準の相対 URL として開くので、サイトをリポジトリと同じ配置にすれば
  `../../docs/...` がそのまま効き、書き換えは拡張子（`.md` → `.html`）だけで済んだ。注意点は 2 つ:
  バンドルに link の解決済みパス（`file:///<ビルドした場所>/...`）が入る（UI は使わないが、公開前に伏せる必要がある）、
  関係の ID やチャンクのハッシュがビルドした場所で変わる（同じ内容でもバイト単位では一致しない）。
- **Structurizr**: 公式 UI を使わない今回の構成では、図・取り込み文書のページを自分で組み立てる必要がある。図は Mermaid 書き出しを
  ブラウザで描けば済むが、(1) 要素の `url` は `REPO_URL` の絶対 URL なのでサイト内へ向けるには置換が要る、
  (2) Mermaid 書き出しの `click` が今の Mermaid ではリンクにならない（引用符の形を直した）、
  (3) `properties` の 2 本目以降のリンクは図に出ない（一覧の表を別に作った）。`!adrs`／`!docs` の取り込み結果は
  `workspace.json` から読めるので「Structurizr が何を取り込んだか」をそのまま見せられる。ただし importer は ADR 同士のリンクを
  UI 用の `#3` に書き換えて持ち、Date は JVM のタイムゾーンで読んで UTC で持つ。
- 見立て: **Pages 向けに素直なのは LikeC4**（相対リンクが設計どおりに効き、静的化の仕組みが同梱）。Structurizr は
  取り込んだ文書を「読み物」として配れる点が強みだが、その表示は自前で作ることになり、リンクは置換頼み。

## 結論（この用途への見立て）

**このモノレポ構成（コードと docs を同じリポジトリに置き、エージェントにリンクで辿らせる）には LikeC4 が合う。**

1. リンクが相対パス・複数・ラベルつきで書けるので、「C4 要素 → ADR・仕様・コード」の接続がリポジトリの中で完結する。
   Structurizr の絶対 URL 1 本はリポジトリ内の文脈集めと相性が悪い。
2. ツールチェーンが npm だけで、検証・描画・機械可読な書き出し・MCP まで揃う。Structurizr は公式 UI が war／Docker で、
   今回の条件（checksum が確認できる配布物）では公式 UI に届かなかった。
3. エージェント向けの資料（skill）と JSON 出力が公式に用意されていて、エージェントが自分で書いて検証できる。

Structurizr を選ぶ理由が残るのは、(a) ADR とドキュメントをモデルと同じ UI で「読み物として」配りたい場合
（`!adrs`／`!docs` は LikeC4 にない）、(b) C4 の参照実装に厳密に合わせたい場合。その場合でも、リンクは `properties` に
寄せる工夫と、リンクの実在検査（`tool/`）が必要になる。
