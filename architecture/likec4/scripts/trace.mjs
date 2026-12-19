// 要件トレース（trace.c4）のグラフを読み、表にできる形にまとめ、検査する。
//   - loadTrace(): LikeC4 の公式 API（LikeC4.fromWorkspace → computedModel）でモデルを読み、
//     要件ごとの実現先・検証テストを組み立てる。CLI（likec4 export json）も一時ファイルも使わない
//   - checkTrace(): 辺の型（LikeC4 は関係種別の始点・終点を制約できないのでここで強制）と、
//     モデルと実物のずれ（operation ↔ apps/api/openapi.json、screen・test の symbol ↔ ソース）を見る
// 使う側: scripts/check-trace.mjs（CI）と site/build.mjs（トレーサビリティマトリクスのページ）。
//
// API で取れなかったので自前で持つもの（理由は docs/wiki/requirements-trace.md）:
//   - EDGE_RULES: 関係種別の始点・終点の種別。DSL にも API（specification.relationships）にも置き場がない
//   - openapi.json の読み取りと symbol の照合: モデルの外の実物との突き合わせで、LikeC4 の守備範囲外
import { existsSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { LikeC4 } from "likec4";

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

/** .c4 を LikeC4 の API で読み、トレースのグラフにする。モデルが不正（validate のエラー）なら例外にする。 */
export async function loadTrace(workspace = likec4Dir) {
  const likec4 = await LikeC4.fromWorkspace(workspace, { logger: false, printErrors: false });
  if (likec4.hasErrors()) {
    const errors = likec4.getErrors().map((e) => `${e.sourceFsPath}:${e.range.start.line + 1}: ${e.message}`);
    throw new Error(`LikeC4 のモデルにエラーが ${errors.length} 件:\n  ${errors.join("\n  ")}`);
  }
  return buildTrace(await likec4.computedModel());
}

/** 要素の link のうちリポジトリ内のもの（外部 URL を除く）。url は .c4 からの相対のまま渡す。 */
const repoLinks = (e) => e.links
  .filter((l) => !/^[a-z][a-z0-9+.-]*:/i.test(l.url))
  .map((l) => ({ url: l.url, title: l.title ?? null }));

function toNode(e) {
  return { id: e.id, kind: e.kind, title: e.title, metadata: e.getMetadata(), links: repoLinks(e) };
}

/** LikeC4Model（API の computedModel）からトレースのグラフを組み立てる。 */
export function buildTrace(model) {
  const nodes = new Map();
  for (const e of model.elements()) if (TRACE_KINDS.includes(e.kind)) nodes.set(e.id, toNode(e));
  const kindOf = (id) => model.findElement(id)?.kind ?? "?";
  const edges = [...model.relationships()]
    .map((r) => ({ kind: r.kind ?? null, from: r.source.id, to: r.target.id, title: r.title ?? "" }))
    // トレース要素に触れる辺と、トレースの種別を使った辺（トレース要素どうしでなくても型を検査するため）
    .filter((r) => nodes.has(r.from) || nodes.has(r.to) || Object.hasOwn(EDGE_RULES, r.kind));
  const byKind = (k) => [...nodes.values()].filter((n) => n.kind === k);
  // 辿りは API の incoming / outgoing（'direct' = その要素自身に張られた関係だけ。子孫への関係は含めない）
  const ofKind = (relations, kind, end) => [...relations].filter((r) => r.kind === kind).map((r) => nodes.get(r[end].id)).filter(Boolean);
  const sources = (kind, to) => ofKind(model.element(to).incoming("direct"), kind, "source");
  const targets = (kind, from) => ofKind(model.element(from).outgoing("direct"), kind, "target");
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

  const hasOut = (id, kind) => [...model.element(id).outgoing("direct")].some((r) => r.kind === kind);
  return {
    requirements,
    functions: byKind("function"),
    screens: byKind("screen"),
    operations: byKind("operation"),
    batches: byKind("batch"),
    tests: byKind("test"),
    edges,
    kindOf,
    project: model.projectId,
    views: [...model.views()].map((v) => v.id),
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
