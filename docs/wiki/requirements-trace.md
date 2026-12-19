---
title: 要件トレースの試行（LikeC4 による軽量 MBSE）
type: evaluation
sources:
  - architecture/likec4/spec.c4
  - architecture/likec4/trace.c4
  - architecture/likec4/views.c4
  - architecture/likec4/scripts/trace.mjs
  - site/trace-page.mjs
related: [index.md, business-rules.md, c4-tool-comparison.md, api-spec.md]
updated: 2026-12-19
---

# 要件トレースの試行（LikeC4 による軽量 MBSE）

## 仮説と確かめたこと

大規模な AI 駆動開発では、要件・機能・画面・API・バッチ・テストの N 対 N の関係を**型付きの辺のグラフ**として持ち、
人が読む表や図はそのグラフから**生成する**のがよいのではないか、という仮説を小さく確かめた。確かめたのは次の 3 点。

1. 独自の記法を作らずに、LikeC4 DSL の要素種別・関係種別を足すだけで satisfy / verify / refine 相当を書けるか
2. 図のビューアは既存のもの（LikeC4 の UI）で足りるか
3. 自作するのは生成側（表の生成と検査）だけで済むか

結論は 3 点とも「この規模では済んだ」。ただし、関係の意味（どの種別からどの種別へ張れるか）は LikeC4 では書けず、
生成側の検査で補った。詳しくは [LikeC4 でできたこと・できなかったこと](#likec4-でできたことできなかったこと)。

要件トレースは **LikeC4 側だけ**の試行で、Structurizr 版（`architecture/structurizr/workspace.dsl`）には足していない。
「C4 の要素を足し引きしたら両方のモデルを直す」という約束の例外として扱う。理由は、ここで足したのは C4 の構造ではなく
トレース用の語彙であることと、Structurizr DSL は要素の種類が C4 の固定の 4 種＋タグで、要件・テストを種類として表せず、
比較の材料にならないこと。画面・API 操作は `travel.web`・`travel.api` の子として LikeC4 に置いたが、Structurizr 版の
コンテナ構成は変わっていない（C4 の構造ビューの見た目は LikeC4 側でも変えていない。[ビューの分離](#ビューの分離)）。

## モデルに置いたもの

種別は `architecture/likec4/spec.c4`、グラフは `architecture/likec4/trace.c4`。

| 要素種別 | 意味 | 件数 | 対応する実物 |
|---|---|---|---|
| `requirement` | 要件 | 8 | [業務ルール](business-rules.md) R2〜R10 と [通知仕様](notification-spec.md)（`metadata.reqId`・`metadata.rule`） |
| `function` | 機能（振る舞いのまとまり） | 6 | Souther の behavior（提出する・承認する・却下する）と api・notifier の処理 |
| `screen` | 画面の部品 | 3 | `apps/web/src/App.tsx` の `DraftForm`・`RequestTable`・`ReviewActions`（`travel.web` の子） |
| `operation` | API 操作 | 6 | `apps/api/openapi.json` の operation 全 6 件（`travel.api` の子。`metadata` に method・path・operationId） |
| `batch` | バッチ | 0 | このサンプルにバッチはない。種別だけ定義し、要素は置かない |
| `test` | テスト | 9 | Souther の `example` 4 ブロック、api のテストメソッド 4 件、notifier の Go のテスト 1 件 |
| `traceset` | 要件・機能・テストの束 | 3 | — |

| 関係種別 | 向き | 本数 | 見た目（spec.c4） |
|---|---|---|---|
| `satisfy` | function → requirement | 10 | 赤・実線・矢じり normal |
| `verify` | test → requirement | 17 | 緑・破線・矢じり odiamond |
| `refine` | requirement → requirement（下位が上位を詳細化） | 2 | 琥珀・点線・矢じり onormal |
| `allocate` | screen / operation / batch → function | 14 | 空色・点線・矢じり vee |

辺は合計 43 本。マトリクスの「画面」「API 操作」の列は、要件を満たす機能に allocate された要素を辿って出す
（要件 ← satisfy ← 機能 ← allocate ← 画面・API）。画面・API から要件へ直接張らないのは、N 対 N を機能で一度束ねたほうが
辺の数が増えにくく、「この API を変えたらどの要件に響くか」も機能経由で引けるため。

バッチは「無理に作らない」とし、`batch` 種別を語彙として用意したうえで要素 0 件にした。マトリクスにはバッチの列が残り、
すべて「—」になる。後からバッチを置くときは `batch -[allocate]-> function` を張れば、生成側を変えずに列が埋まる。

## ビューの分離

トレースの種別にはすべて `#trace` タグを種別の定義で付けてある（`element requirement { #trace ... }`）。
C4 の構造ビュー（`index`・`containers`）には `exclude * where tag is #trace` を 1 行ずつ足しただけで、要件ノードが混ざらない。

- 確かめ方: 変更前後の `likec4 export json` で、既存 6 ビュー（index・systemContext・containers・deployment・
  submitAndNotify・decisions）の nodes と edges が同一であることを比べた
- 除外を外すと、`index` に `reqs`・`funcs`・`tests`、`containers` に `funcs` が出てくる（除外が要ることも確認した）
- トレース用に `traceability`（全体）・`traceRealization`（実現）・`traceVerification`（検証）の 3 ビューを足した

## 生成されるもの（静的サイトの「要件トレース」）

`pnpm site:build` が `architecture/trace/index.html` を作る。`site/build.mjs` の `buildTrace` が
`architecture/likec4/scripts/trace.mjs` でモデルを読み、`site/trace-page.mjs` が本文を作る。手で書いた表はない。

- **トレーサビリティマトリクス**: 要件ごとに 機能（satisfy）・画面・API 操作・バッチ（allocate）・テスト（verify）・状態
- **要件 × テスト**の格子（verify の辺があるところに ●）
- **カバレッジ確認**: 実現先の無い要件・検証されていない要件・要件に結び付かない機能・機能に割り当てられていない
  画面/API/バッチ・要件を検証しないテスト
- 各セルはサイト内のページ（コードの写し・wiki）へのリンク、LikeC4 の 3 ビューへのリンクつき

モデルと表が一致することは、要件を 1 件足す（表に行が増え「実現先なし・未検証」に入る）・verify の辺を 1 本消す
（その要件が「未検証」に変わり、格子の ● が消える）で確かめた。

### 生成結果から分かったこと

- **REQ-07（帰着日は出発日より前にならない、R2）は未検証**。Souther の `example ルートを決める` に日帰り（同日）の行はあるが、
  許す側の境界だけで、逆転を 400 にすることを確かめるテストはない。表がこれを出したのは試行の収穫で、
  テストを足すかどうかは別の判断として残す（今回はアプリのコードとテストを変えない約束）
- **機能「申請を一覧・参照する」はどの要件にも結び付いていない**。一覧・参照は画面仕様にはあるが業務ルールにないため。
  要件の書き漏れか、要件にしなくてよい機能かを人が決める材料になる
- R1（金額は 0 以上）は `WireContractTest` が -1 円で 400 を確かめているが、今回は要件として拾っていない
  （要件 5〜8 件の範囲に収めるため）。拾えば検証ありの行になる

## ドリフト検出

`architecture/likec4/scripts/trace.mjs` の `checkTrace` が次を見る。CI の `C4 モデル検証・リンク検査` ジョブで
`pnpm c4:likec4:trace` として走り、`pnpm site:build` も同じ検査に落ちたらページを作らずに失敗する（サイト内リンク検査と同列）。

1. **operation ↔ `apps/api/openapi.json`**: 両向き。モデルにだけある操作・OpenAPI にだけある操作・operationId の食い違い・重複
2. **辺の型**: `satisfy` は function → requirement など、上の表の向き以外を拒む（LikeC4 では書けない制約）
3. **screen・test の symbol**: `metadata.source` のファイルに `metadata.symbol` の文字列があること

意図的にずらして失敗することを確かめた（すべて終了コード 1、戻すと 0）: モデルの operationId を変える／モデルのパスを変える
（「モデルにだけある」「OpenAPI にだけある」の 2 件になる）／OpenAPI に DELETE を足す／`function -[verify]-> screen` を張る。

カバレッジ（未検証の要件など）は失敗にしない。件数を表示するだけにして、「未検証を許すか」は表を見た人が決める。

## LikeC4 でできたこと・できなかったこと

LikeC4 1.61.1 で実物を書いて確かめた。

| | できた | できなかった |
|---|---|---|
| 要素種別 | 種別ごとに `notation`（凡例の名前）・形（document・browser・component・queue など）・色・枠線。種別の定義にタグを付けると全要素に付く | 種別ごとの必須属性の宣言（要件に `reqId` を必須にする等）。`metadata` は型のない文字列のキーと値 |
| 関係種別 | `notation`・色・線種（solid / dashed / dotted）・矢じり（`head`・`tail`）を種別ごとに既定にできる | **始点・終点の種別の制約**。`function -[verify]-> screen` も `container -[satisfy]-> person` も `likec4 validate` を通る。多重度（「要件には verify が 1 本以上」）も書けない |
| ビュー | タグ・種別・metadata で要素を絞る。関係も `* -> * where kind is verify` で絞れた（同梱の DSL リファレンスには関係の `kind` の例はないが、1.61.1 では効いた） | 「verify が来ていない要件」のような、辺の有無や推移的な辿りに基づく絞り込み・色分け。表（マトリクス）形式のビュー |
| 書き出し | `likec4 export json` に要素・関係の `kind`・`metadata`・`tags`・`links`、計算済みビューの nodes・edges が入る。生成側はこれを読むだけで済んだ | — |
| 見やすさ | 実現・検証に分けたビューは追える | 全体ビュー（36 ノード・43 本）は辺が交差して、関係を読む用途には向かない。表を生成した理由はここにある |

つまり、関係種別が持てる「意味」は**見た目と凡例の名前まで**で、意味論（何から何へ張れるか、何本要るか）はモデルの外、
生成側の検査（約 160 行の `trace.mjs`）に置くことになった。

## SysML v2 との違い

SysML v2 では、要件（`requirement def` / `requirement`）・満足（`satisfy`）・検証（`verification` と `verify`）が言語の構文と
メタモデルに入っていて、どの要素とどの要素を結べるかは言語仕様が決める。要件に制約式を持たせることもでき、
標準の API（Systems Modeling API）でモデルを交換する前提もある。

この試行は、それを**名前の約束と外の検査**で真似たもの。

- 意味の置き場所: SysML v2 は言語、ここは `spec.c4` のコメントと `trace.mjs` の `EDGE_RULES`
- 要件の中身: SysML v2 は制約として書けるが、ここは文字列（説明文）だけ。規則の正本は Souther モデル（`travel.sou`）に置いたままで、
  要件ノードはそこへのリンクと番号（R1〜R10）で指す
- 道具: SysML v2 は専用のツールチェーンが要るが、ここは npm の LikeC4 だけで、図・静的サイト・JSON 書き出しまで揃う
- refine の使い方: SysML では「より精密なモデル要素が要件を詳細化する」関係で、要件から要件への派生は別の関係
  （v1 の deriveReqt）として分けている。ここでは軽さを優先して、要件 → 要件の詳細化に refine を使った

厳密さよりも「今あるリポジトリにすぐ入る」ことを取った形で、型の保証が要る場面（安全規格の証跡など）では足りない。

## エンタープライズ規模への含意

- **グラフを正にして表を生成する形は、この規模では素直に回った**。要件 8 件・辺 43 本で、自作は生成と検査の約 290 行
  （`trace.mjs`・`check-trace.mjs`・`trace-page.mjs`）と `site/build.mjs` への約 40 行。ビューアは LikeC4 の UI をそのまま使った
- **ずれの検出は、実物の種類ごとに 1 つずつ要る**。今回は OpenAPI だけ厳密に（operationId まで）照合し、画面・テストは
  「ファイルにその名前がある」という弱い照合にとどめた。テストなら JUnit の結果（どのテストが走って通ったか）との照合、
  画面ならルーティング定義との照合が次の候補
- **手書きの辺は件数に比例して増える**。8 件で `trace.c4` は約 310 行。数千件の要件では、ドメインごとのファイル分割と、
  API 操作のように実物から機械的に作れるノードの生成（手書きをやめ、辺だけを人が書く）が要る。その場合もドリフト検査は
  「生成したノードに辺が付いているか」の確認に形を変えて残る
- **識別子の安定性**: マトリクスや辺は LikeC4 の FQN（`reqs.route` など）でつながる。要素を別の親へ移すと FQN が変わり、
  参照がすべて変わる。要件の ID は `metadata.reqId` に別に持たせたが、LikeC4 はその一意性を保証しない
- **図は全体像に向かない**。数十ノードで読めなくなったので、規模が上がるほど「図は局所（1 要件・1 機能の周り）、全体は表」に寄る
- 未測定: 要素が数千になったときの `likec4 export json` の時間（今は約 3 秒）とビューの計算時間

## 未確認のこと

- GitHub Pages に公開したあとの見え方（手元では `pnpm site:serve` とヘッドレス Chromium で、トレースのページと
  LikeC4 の 3 ビューへのリンク（`#/project/travel/view/<id>/`）が開くことまで確かめた）
- CI 上での `pnpm c4:likec4:trace` の実行（PR の CI で確かめる）
