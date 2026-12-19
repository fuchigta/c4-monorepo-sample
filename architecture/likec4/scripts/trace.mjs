// 要件トレース（trace.c4）のグラフを読み、表にできる形にまとめ、検査する。依存は likec4 の CLI だけ。
//   - loadTrace(): `likec4 export json` で .c4 をパースした結果から、要件ごとの実現先・検証テストを組み立てる
//   - checkTrace(): 辺の型（LikeC4 は関係種別の始点・終点を制約できないのでここで強制）と、
//     モデルと実物のずれ（operation ↔ apps/api/openapi.json、screen・test の symbol ↔ ソース）を見る
// 使う側: scripts/check-trace.mjs（CI）と site/build.mjs（トレーサビリティマトリクスのページ）。
import { execFileSync } from "node:child_process";
import { existsSync, mkdirSync, readFileSync } from "node:fs";
import { dirname, join, posix, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const likec4Dir = resolve(dirname(fileURLToPath(import.meta.url)), "..");
export const repoRoot = resolve(likec4Dir, "../..");
export const OPENAPI = "apps/api/openapi.json";

/** 辺の種別ごとに許す 始点の種別 → 終点の種別。spec.c4 のコメントと同じ約束。 */
export const EDGE_RULES = {
  satisfy: { from: ["function"], to: ["requirement"] },
  verify: { from: ["test"], to: ["requirement"] },
  refine: { from: ["requirement"], to: ["requirement"] },
  allocate: { from: ["screen", "operation", "batch"], to: ["function"] },
};
const TRACE_KINDS = ["requirement", "function", "screen", "operation", "batch", "test"];

/** .c4 をパースしてトレースのグラフにする。outFile は export json の書き出し先（git 管理外の場所）。 */
export function loadTrace(outFile) {
  mkdirSync(dirname(outFile), { recursive: true });
  execFileSync(join(likec4Dir, "node_modules/.bin/likec4"), ["export", "json", "-o", outFile], { cwd: likec4Dir, stdio: "ignore" });
  return buildTrace(JSON.parse(readFileSync(outFile, "utf8")));
}

/** 要素の link（.c4 からの相対）をリポジトリ内パスにする。外部 URL は除く。 */
const repoLinks = (e) => (e.links ?? [])
  .filter((l) => !/^[a-z][a-z0-9+.-]*:/i.test(l.url))
  .map((l) => ({ url: l.url, path: posix.join("architecture/likec4", l.url), title: l.title ?? null }));

function toNode(e) {
  return { id: e.id, kind: e.kind, title: e.title, metadata: e.metadata ?? {}, links: repoLinks(e) };
}

/** export json（likec4 の LikeC4Model の JSON）からトレースのグラフを組み立てる。 */
export function buildTrace(model) {
  const nodes = new Map();
  for (const e of Object.values(model.elements)) if (TRACE_KINDS.includes(e.kind)) nodes.set(e.id, toNode(e));
  const kindOf = (id) => model.elements[id]?.kind ?? "?";
  const edges = Object.values(model.relations)
    .map((r) => ({ kind: r.kind ?? null, from: r.source.model, to: r.target.model, title: r.title ?? "" }))
    // トレース要素に触れる辺と、トレースの種別を使った辺（トレース要素どうしでなくても型を検査するため）
    .filter((r) => nodes.has(r.from) || nodes.has(r.to) || Object.hasOwn(EDGE_RULES, r.kind));
  const byKind = (k) => [...nodes.values()].filter((n) => n.kind === k);
  const sources = (kind, to) => edges.filter((e) => e.kind === kind && e.to === to).map((e) => nodes.get(e.from)).filter(Boolean);
  const targets = (kind, from) => edges.filter((e) => e.kind === kind && e.from === from).map((e) => nodes.get(e.to)).filter(Boolean);
  const unique = (list) => [...new Map(list.map((n) => [n.id, n])).values()];

  const requirements = byKind("requirement")
    .sort((a, b) => String(a.metadata.reqId ?? a.id).localeCompare(String(b.metadata.reqId ?? b.id)))
    .map((req) => {
      const functions = sources("satisfy", req.id);
      const allocated = unique(functions.flatMap((f) => sources("allocate", f.id)));
      return {
        ...req,
        refines: targets("refine", req.id),
        refinedBy: sources("refine", req.id),
        functions,
        screens: allocated.filter((n) => n.kind === "screen"),
        operations: allocated.filter((n) => n.kind === "operation"),
        batches: allocated.filter((n) => n.kind === "batch"),
        tests: sources("verify", req.id),
      };
    });

  const hasOut = (id, kind) => edges.some((e) => e.from === id && e.kind === kind);
  return {
    requirements,
    functions: byKind("function"),
    screens: byKind("screen"),
    operations: byKind("operation"),
    batches: byKind("batch"),
    tests: byKind("test"),
    edges,
    kindOf,
    views: Object.keys(model.views ?? {}),
    coverage: {
      unrealized: requirements.filter((r) => r.functions.length === 0),
      unverified: requirements.filter((r) => r.tests.length === 0),
      orphanFunctions: byKind("function").filter((n) => !hasOut(n.id, "satisfy")),
      orphanAllocations: [...byKind("screen"), ...byKind("operation"), ...byKind("batch")].filter((n) => !hasOut(n.id, "allocate")),
      orphanTests: byKind("test").filter((n) => !hasOut(n.id, "verify")),
    },
  };
}

// ---------------------------------------------------------------- 検査

/** 辺の型。トレース要素に触れる辺は、EDGE_RULES のどれかに合っていなければならない。 */
function checkEdgeTypes(trace) {
  const problems = [];
  for (const e of trace.edges) {
    const rule = EDGE_RULES[e.kind];
    const shape = `${e.from}(${trace.kindOf(e.from)}) -[${e.kind ?? "種別なし"}]-> ${e.to}(${trace.kindOf(e.to)})`;
    if (!rule) problems.push(`辺の種別がトレースの約束にない: ${shape}`);
    else if (!rule.from.includes(trace.kindOf(e.from)) || !rule.to.includes(trace.kindOf(e.to))) {
      problems.push(`辺の型が合わない（${e.kind} は ${rule.from.join("|")} → ${rule.to.join("|")}）: ${shape}`);
    }
  }
  return problems;
}

/** apps/api/openapi.json の operation 一覧（"METHOD path" → operationId）。 */
export function openApiOperations(root = repoRoot) {
  const doc = JSON.parse(readFileSync(join(root, OPENAPI), "utf8"));
  const ops = new Map();
  for (const [path, item] of Object.entries(doc.paths ?? {})) {
    for (const [method, op] of Object.entries(item)) {
      if (["get", "put", "post", "delete", "patch", "head", "options", "trace"].includes(method)) {
        ops.set(`${method.toUpperCase()} ${path}`, op.operationId ?? null);
      }
    }
  }
  return ops;
}

/** operation ノード ↔ openapi.json の operation。両向き（モデルにだけある・OpenAPI にだけある）と operationId の食い違い。 */
export function checkOpenApiDrift(trace, root = repoRoot) {
  const spec = openApiOperations(root);
  const problems = [];
  const seen = new Map();
  for (const n of trace.operations) {
    const { method, path, operationId } = n.metadata;
    const key = `${method} ${path}`;
    if (!method || !path || !operationId) problems.push(`${n.id}: metadata に method・path・operationId が揃っていない`);
    else if (!spec.has(key)) problems.push(`${n.id}: ${key} が ${OPENAPI} にない（モデルにだけある）`);
    else if (spec.get(key) !== operationId) problems.push(`${n.id}: ${key} の operationId がモデルは ${operationId}、${OPENAPI} は ${spec.get(key)}`);
    if (seen.has(key)) problems.push(`${n.id}: ${key} が ${seen.get(key)} と重複している`);
    seen.set(key, n.id);
  }
  for (const [key, operationId] of spec) {
    if (!seen.has(key)) problems.push(`${OPENAPI} の ${key}（${operationId}）に対応する operation がモデルにない`);
  }
  return { problems, matched: [...seen.keys()].filter((k) => spec.has(k)).length, total: spec.size };
}

/** screen・test の metadata.source にそのファイルがあり、metadata.symbol の名前が書かれていること。 */
function checkSymbols(trace, root) {
  const problems = [];
  for (const n of [...trace.screens, ...trace.tests]) {
    const { source, symbol } = n.metadata;
    if (!source || !symbol) problems.push(`${n.id}: metadata に source・symbol が揃っていない`);
    else if (!existsSync(join(root, source))) problems.push(`${n.id}: ${source} がない`);
    else if (!readFileSync(join(root, source), "utf8").includes(symbol)) problems.push(`${n.id}: ${source} に ${symbol} がない`);
  }
  return problems;
}

/** すべての検査。problems が空なら合格。 */
export function checkTrace(trace, root = repoRoot) {
  const drift = checkOpenApiDrift(trace, root);
  return {
    problems: [...checkEdgeTypes(trace), ...drift.problems, ...checkSymbols(trace, root)],
    openapi: { matched: drift.matched, total: drift.total },
  };
}
