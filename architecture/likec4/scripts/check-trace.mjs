#!/usr/bin/env node
// 要件トレースの検査（CI の c4 ジョブ・pnpm c4:likec4:trace）。site:build も同じ検査を通してからページを作る。
//  1. 辺の型: satisfy は function → requirement など（LikeC4 の validate はここを見ない）
//  2. ドリフト: operation ノード ↔ apps/api/openapi.json の operation（両向き・operationId）
//  3. screen・test の metadata.symbol が metadata.source のファイルにあること
// 検証されていない要件などのカバレッジは失敗にせず、件数を表示するだけ（表は静的サイトのページ）。
import { join } from "node:path";
import { checkTrace, loadTrace, repoRoot } from "./trace.mjs";

const trace = loadTrace(join(repoRoot, "architecture/likec4/dist/trace-model.json"));
const { problems, openapi } = checkTrace(trace);
const c = trace.coverage;
console.log(`要件 ${trace.requirements.length}・機能 ${trace.functions.length}・画面 ${trace.screens.length}・` +
  `API 操作 ${trace.operations.length}・バッチ ${trace.batches.length}・テスト ${trace.tests.length}・辺 ${trace.edges.length}`);
console.log(`OpenAPI の operation: ${openapi.matched}/${openapi.total} がモデルと対応`);
console.log(`カバレッジ（失敗にはしない）: 実現先なし ${c.unrealized.length}・未検証 ${c.unverified.length}・` +
  `要件に結び付かない機能 ${c.orphanFunctions.length}・画面/API/バッチ ${c.orphanAllocations.length}・テスト ${c.orphanTests.length}`);
for (const r of c.unverified) console.log(`  未検証: ${r.metadata.reqId ?? r.id} ${r.title}`);
for (const r of c.unrealized) console.log(`  実現先なし: ${r.metadata.reqId ?? r.id} ${r.title}`);
if (problems.length) {
  console.error(`要件トレースの検査で ${problems.length} 件:\n  ${problems.join("\n  ")}`);
  process.exit(1);
}
console.log("OK: 要件トレースの検査に合格");
