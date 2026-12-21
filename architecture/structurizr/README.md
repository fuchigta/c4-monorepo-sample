# architecture/structurizr — Structurizr DSL 版

`workspace.dsl` が本体。ADR（`docs/adr`）は `!adrs`、wiki（`docs/wiki`）は `!docs` で取り込む。

## 検証とレンダリング

公式の CLI／local（`structurizr.war`、Docker イメージ）は、war にチェックサムも署名も公開されていない
（`download.structurizr.com` の `.sha256`／`.sha512`／`.md5`／`.asc` はすべて 404、2026-12-11 確認）。
そのため、同じ DSL パーサを Maven Central（checksum・署名つき）の公式ライブラリ
`com.structurizr:structurizr-dsl`／`structurizr-import`／`structurizr-export` 6.2.4（公式リリース v2026.10.26 と同じ日のもの）
から取り、`tool/` の小さな Java プログラムで検証・書き出しする。

```sh
. ../../apps/api/scripts/env.sh        # JDK 25 / Maven / この環境のプロキシ設定
pnpm run check                          # = cd tool && mvn -q -B --strict-checksums compile exec:java
pnpm run render                         # build/index.html（Mermaid）をバンドルして http://localhost:4174 で配信
```

`check` がすること:

1. 公式パーサで `workspace.dsl` をパースする（構文・識別子・関係の検証、`!adrs`／`!docs` の取り込み）
2. 要素・関係の `url` と `properties` のうち、`REPO_URL` で始まるものをローカルのファイルに読み替えて実在を確かめる
3. `build/` に `workspace.json`、ビューごとの Mermaid（`.mmd`）と C4-PlantUML（`.puml`）、`index.html` を書き出す
4. `build/identifiers.json` に DSL の識別子で要素と関係を書き出す。ルートの `pnpm check:c4-sync`
   （`scripts/check-c4-sync.mjs`）がこれを LikeC4 版と突き合わせる

スクリーンショット（Chromium で `index.html` を撮ったもの）は `../renders/structurizr/` にある。

公式の UI（Structurizr local）で見たい場合は、checksum が確認できない点を承知のうえで
`java -jar structurizr.war local`（または Docker イメージ）にこのディレクトリを渡す。このサンプルでは試していない。

## 書き方のメモ

- `url` は絶対 URL だけを受け付ける（`../../docs/...` は "is not a valid URL" でパースエラーになる）。
  リポジトリ内のファイルは `!const REPO_URL` からの URL で書く。リポジトリを置く場所が決まったらこの定数を差し替える。
- 要素の `url` は 1 本だけ。ADR・コード・OpenAPI などの 2 本目以降は `properties` に置いている（UI ではリンクにならない）。
- structurizr-export 6.2.4 の Mermaid 書き出しは `click 1 https://... "..."` と URL を引用符なしで出す。Mermaid 12 はこの形を
  コールバック関数名として読むので、`pnpm run render` の図では要素をクリックしてもリンクにならない
  （静的サイト `pnpm site:build` では `click 1 href "<URL>" "..."` に直している）。
- `!identifiers hierarchical` なので、デプロイメント要素同士の関係はフルパス（`production.oci.vcn....`）で書く。
- ドキュメントには「`!docs`／`!adrs` のパスは DSL ファイルと同じディレクトリかその下」と書かれているが、
  6.2.4 のパーサは `../../docs/adr` を受け付けた（パーサのソースにも制限はない）。local／server での扱いは未確認。
