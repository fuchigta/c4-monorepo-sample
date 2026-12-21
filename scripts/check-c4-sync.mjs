#!/usr/bin/env node
// LikeC4 版と Structurizr 版の C4 モデルの一致検査（依存なし）。要素の識別子と、関係（始点 -> 終点）の組を突き合わせる。
//  - LikeC4: `likec4 export json` の結果（要素・デプロイメント要素・関係）
//  - Structurizr: architecture/structurizr/tool（公式パーサ）が書き出す build/identifiers.json。
//    先に `pnpm c4:structurizr:check` を実行しておくこと（CI の c4 ジョブはこの順で動く）
// LikeC4 だけに置くもの（AGENTS.md の例外）は比べない:
//  - docs.c4 のドキュメント要素（種類 docset・adr・spec）
//  - 要件トレース（trace.c4、#trace タグ）
// 関係は両端が比べる対象の要素であるものだけを見る。ラベル・技術・説明・リンクは比べない。
// 使い方: node scripts/check-c4-sync.mjs   （リポジトリのルートで）
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const likec4OnlyKinds = new Set(["docset", "adr", "spec"]);

// LikeC4
const likec4Dir = join(root, "architecture/likec4");
const out = join(likec4Dir, "dist/model.json");
execFileSync(join(likec4Dir, "node_modules/.bin/likec4"), ["export", "json", "-o", out], { cwd: likec4Dir, stdio: "ignore" });
const model = JSON.parse(readFileSync(out, "utf8"));
const likec4Only = (e) => likec4OnlyKinds.has(e.kind) || (e.tags ?? []).includes("trace");
const likec4Elements = new Set(Object.entries(model.elements).filter(([, e]) => !likec4Only(e)).map(([id]) => id));
for (const id of Object.keys(model.deployments?.elements ?? {})) likec4Elements.add(id);
const endpoint = (end) => end.model ?? end.deployment;
const likec4Relationships = new Set(
  [...Object.values(model.relations), ...Object.values(model.deployments?.relations ?? {})]
    .map((r) => [endpoint(r.source), endpoint(r.target)])
    .filter((ends) => ends.every((id) => likec4Elements.has(id)))
    .map(([s, t]) => `${s} -> ${t}`),
);

// Structurizr
const idsFile = join(root, "architecture/structurizr/build/identifiers.json");
if (!existsSync(idsFile)) {
  console.error(`${idsFile} がない。先に pnpm c4:structurizr:check を実行する`);
  process.exit(1);
}
const structurizr = JSON.parse(readFileSync(idsFile, "utf8"));

const problems = [];
function compare(what, likec4, structurizrList) {
  const other = new Set(structurizrList);
  for (const id of likec4) if (!other.has(id)) problems.push(`${what} ${id} が LikeC4 にだけある`);
  for (const id of other) if (!likec4.has(id)) problems.push(`${what} ${id} が Structurizr にだけある`);
}
compare("要素", likec4Elements, structurizr.elements);
compare("関係", likec4Relationships, structurizr.relationships);

console.log(`2 モデルの一致検査: 要素 ${likec4Elements.size} 件・関係 ${likec4Relationships.size} 件（LikeC4 側、LikeC4 だけの docs・trace を除く）`);
if (problems.length > 0) {
  console.error(`LikeC4 と Structurizr のずれ ${problems.length} 件:\n  ` + problems.join("\n  "));
  process.exit(1);
}
console.log("OK: 要素の識別子と関係が一致");
