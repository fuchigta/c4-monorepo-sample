#!/usr/bin/env node
// リンク切れ検査（依存なし）。
//  1. LikeC4 モデルの link（要素・関係・デプロイメント）: `likec4 export json` の結果から、リポジトリ内のファイルを指すものを確認
//  2. Markdown の相対リンク（README・AGENTS・docs・各ディレクトリの README）と見出しアンカー
// Structurizr 側の url は architecture/structurizr/tool（公式パーサ）で検査する。
// 使い方: node scripts/check-links.mjs   （リポジトリのルートで）
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, readdirSync, statSync } from "node:fs";
import { dirname, join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const broken = [];
let checked = 0;

// GitHub 風の見出しスラッグ（記号を落として空白をハイフンに）
const slug = (h) => h.trim().toLowerCase().replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, "").replace(/\s/g, "-");
const anchorsCache = new Map();
function anchorsOf(file) {
  if (!anchorsCache.has(file)) {
    const text = readFileSync(file, "utf8").replace(/```[\s\S]*?```/g, "");
    anchorsCache.set(file, new Set([...text.matchAll(/^#{1,6}\s+(.+)$/gm)].map((m) => slug(m[1]))));
  }
  return anchorsCache.get(file);
}

function checkTarget(where, absPath, fragment) {
  checked++;
  if (!existsSync(absPath)) {
    broken.push(`${where} → ${relative(root, absPath)}（ファイルがない）`);
  } else if (fragment && absPath.endsWith(".md") && !anchorsOf(absPath).has(decodeURIComponent(fragment))) {
    broken.push(`${where} → ${relative(root, absPath)}#${decodeURIComponent(fragment)}（見出しがない）`);
  }
}

// 1. LikeC4
const likec4Dir = join(root, "architecture/likec4");
const out = join(likec4Dir, "dist/model.json");
execFileSync(join(likec4Dir, "node_modules/.bin/likec4"), ["export", "json", "-o", out], { cwd: likec4Dir, stdio: "ignore" });
const model = JSON.parse(readFileSync(out, "utf8"));
function checkLinks(where, links) {
  for (const l of links ?? []) {
    const target = l.relative ?? l.url;
    if (!target.startsWith("file:")) continue; // 外部 URL は見ない
    const u = new URL(target);
    checkTarget(`likec4 ${where}`, fileURLToPath(u), u.hash.slice(1));
  }
}
for (const [id, e] of Object.entries(model.elements)) checkLinks(id, e.links);
for (const r of Object.values(model.relations)) checkLinks(`${r.source.model ?? r.source} -> ${r.target.model ?? r.target}`, r.links);
for (const [id, d] of Object.entries(model.deployments?.elements ?? {})) checkLinks(`deployment ${id}`, d.links);

// 2. Markdown
const skip = new Set(["node_modules", "target", "dist", "build", "build-site", ".git", ".terraform"]);
function* markdownFiles(dir) {
  for (const name of readdirSync(dir)) {
    if (skip.has(name)) continue;
    const p = join(dir, name);
    if (statSync(p).isDirectory()) yield* markdownFiles(p);
    else if (name.endsWith(".md")) yield p;
  }
}
for (const file of markdownFiles(root)) {
  const text = readFileSync(file, "utf8").replace(/```[\s\S]*?```/g, "").replace(/`[^`\n]*`/g, "");
  for (const m of text.matchAll(/\[[^\]]*\]\(([^)\s]+)\)/g)) {
    const href = m[1];
    if (/^[a-z]+:/i.test(href)) continue; // http: mailto: など
    const [path, fragment] = href.split("#");
    const abs = path ? resolve(dirname(file), decodeURIComponent(path)) : file;
    checkTarget(relative(root, file), abs, fragment);
  }
}

console.log(`リンク検査: ${checked} 件を確認`);
if (broken.length > 0) {
  console.error(`リンク切れ ${broken.length} 件:\n  ` + broken.join("\n  "));
  process.exit(1);
}
console.log("OK: リンク切れなし");
