#!/usr/bin/env node
// docs/ の形式検査（依存なし）。
//  1. ADR（docs/adr）の adr-tools 形式。Structurizr の !adrs はファイル名の番号が崩れたときしか失敗せず、
//     見出しやステータスが崩れても黙って読み替える（## Status がないと Proposed 扱い）ので、ここで見る:
//     ファイル名 NNNN-slug.md・1 行目 `# N. タイトル`（N はファイル名の番号）・`Date: YYYY-MM-DD`・
//     見出し ## Status / ## Context / ## Decision / ## Consequences がこの順にあること・ステータス値（英語）
// 使い方: node scripts/check-docs.mjs   （リポジトリのルートで）
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const problems = [];

// 1. ADR
const adrDir = join(root, "docs/adr");
const sections = ["Status", "Context", "Decision", "Consequences"];
// adr-tools のステータス。置き換え・補足の関係はリンクつきで続く（例: Superseded by [2. ...](0002-....md)）
const statusLine = /^(Proposed|Accepted|Rejected|Deprecated|(Superseded by|Supersedes|Amended by|Amends) \S.*)$/;
const seen = new Map();
const adrs = readdirSync(adrDir).filter((n) => n.endsWith(".md"));
for (const name of adrs) {
  const where = `docs/adr/${name}`;
  const file = /^(\d{4})-[a-z0-9]+(-[a-z0-9]+)*\.md$/.exec(name);
  if (!file) {
    problems.push(`${where}: ファイル名が NNNN-slug.md でない`);
    continue;
  }
  const n = Number(file[1]);
  if (seen.has(n)) problems.push(`${where}: 番号 ${n} が ${seen.get(n)} と重なっている`);
  seen.set(n, name);
  const lines = readFileSync(join(adrDir, name), "utf8").split(/\r?\n/);
  const title = /^# (\d+)\. \S/.exec(lines[0]);
  if (!title) problems.push(`${where}: 1 行目が「# ${n}. タイトル」でない`);
  else if (Number(title[1]) !== n) problems.push(`${where}: タイトルの番号 ${title[1]} がファイル名の ${n} と違う`);
  const date = lines.map((l) => /^Date: (\d{4}-\d{2}-\d{2})$/.exec(l)).find(Boolean);
  if (!date || Number.isNaN(Date.parse(date[1]))) problems.push(`${where}: 「Date: YYYY-MM-DD」の行がない`);
  const at = sections.map((s) => lines.indexOf(`## ${s}`));
  sections.forEach((s, i) => at[i] < 0 && problems.push(`${where}: 見出し「## ${s}」がない`));
  if (at.every((i) => i >= 0) && at.some((v, i) => i > 0 && v < at[i - 1])) {
    problems.push(`${where}: 見出しの順が ${sections.join(" → ")} でない`);
  }
  if (at[0] >= 0) {
    const status = lines.slice(at[0] + 1).find((l) => l.trim() !== "");
    if (!status || !statusLine.test(status)) problems.push(`${where}: ステータス「${status ?? ""}」が adr-tools の値（Accepted 等）でない`);
  }
}

console.log(`docs の形式検査: ADR ${adrs.length} 件`);
if (problems.length > 0) {
  console.error(`docs の形式の問題 ${problems.length} 件:\n  ` + problems.join("\n  "));
  process.exit(1);
}
console.log("OK: ADR は adr-tools 形式");
