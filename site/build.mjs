#!/usr/bin/env node
// 静的サイトの書き出し: C4 の図（LikeC4・Structurizr）と ADR・wiki・リンク先のコードを site/dist に揃える。
// 使い方（リポジトリのルートで）: pnpm site:build   （Structurizr の検証ツールに JDK・Maven が要る）
//
// サイトの配置はリポジトリの配置をなぞる（docs/wiki/x.md → docs/wiki/x.html、architecture/likec4/ に LikeC4 の SPA）。
// こうすると、モデルやページ間の相対リンクは「拡張子を .html にする」だけでサイト内でも同じ場所を指す。
// 出力はすべて相対パスで、サブパス配信（https://example.pages.dev/foo/ など）でも壊れない。
import { execFileSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { dirname, join, posix, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { Marked } from "marked";
import { checkTrace, loadTrace } from "../architecture/likec4/scripts/trace.mjs";
import { tracePageBody } from "./trace-page.mjs";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const siteDir = join(root, "site");
const dist = join(siteDir, "dist");
const work = join(siteDir, ".build"); // 中間生成物（git 管理外）
const require = (await import("node:module")).createRequire(import.meta.url);

const written = new Set(); // このスクリプトが書いた HTML（サイト内パス）。最後にリンク検査する
const extraLinks = []; // href 属性以外で張ったリンク（LikeC4 のモデル・Mermaid の click）: { from, href }
const warnings = [];

// ---------------------------------------------------------------- 共通

const esc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
// scripts/check-links.mjs と同じ GitHub 風スラッグ（モデルの link や wiki のアンカーと一致させる）
const slug = (h) => h.trim().toLowerCase().replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, "").replace(/\s/g, "-");

/** サイト内パス from のページから、サイト内パス to への相対 href。 */
function rel(from, to, fragment = "") {
  const r = posix.relative(posix.dirname(from), to) || posix.basename(to);
  return r + (fragment ? `#${fragment}` : "");
}

const outputs = new Set();
function out(sitePath, content) {
  // 同じパスへの 2 度書き（別々のページが同じ場所に落ちる）は取り違えなので止める
  if (outputs.has(sitePath)) throw new Error(`同じパスに 2 度書こうとした: ${sitePath}`);
  outputs.add(sitePath);
  const abs = join(dist, sitePath);
  mkdirSync(dirname(abs), { recursive: true });
  writeFileSync(abs, content);
  if (sitePath.endsWith(".html")) written.add(sitePath);
}

function run(cmd, args, opts = {}) {
  console.log(`$ ${[cmd, ...args].join(" ")}`);
  execFileSync(cmd, args, { stdio: "inherit", cwd: root, ...opts });
}

// ---------------------------------------------------------------- リポジトリのファイル → サイトのページ

const mdQueue = []; // HTML にする Markdown（リポジトリ内パス）
const mdSeen = new Set();
const codePages = new Set(); // 写しを置くコード（リポジトリ内パス）

/**
 * リポジトリ内のパスに対応するサイト内のページ。Markdown は .html に、それ以外のファイルはコードの写し
 * （<path>.html）に、ディレクトリは README があればそのページに。存在しなければ null。
 */
function pageFor(repoPath) {
  repoPath = posix.normalize(repoPath).replace(/\/$/, "");
  if (repoPath.startsWith("..") || !existsSync(join(root, repoPath))) return null;
  if (statSync(join(root, repoPath)).isDirectory()) {
    const readme = posix.join(repoPath, "README.md");
    return existsSync(join(root, readme)) ? pageFor(readme) : null;
  }
  if (repoPath.endsWith(".md")) {
    if (!mdSeen.has(repoPath)) mdSeen.add(repoPath), mdQueue.push(repoPath);
    return repoPath.replace(/\.md$/, ".html");
  }
  codePages.add(repoPath);
  return `${repoPath}.html`;
}

const isExternal = (href) => /^[a-z][a-z0-9+.-]*:/i.test(href) || href.startsWith("//");

/**
 * Markdown 内の相対リンク（srcPath からの相対）を、サイト内のページ outPath からの href に書き換える。
 * mapPage で特定のファイルの行き先を差し替えられる（Structurizr の取り込み版のページ同士で辿るため）。
 */
function rewriteHref(href, srcPath, outPath, mapPage = pageFor) {
  if (isExternal(href) || href.startsWith("#")) return href;
  const i = href.indexOf("#");
  const [path, fragment] = i < 0 ? [href, ""] : [href.slice(0, i), href.slice(i + 1)];
  const target = mapPage(posix.join(posix.dirname(srcPath), decodeURIComponent(path)));
  if (!target) {
    warnings.push(`${srcPath}: リンク先がサイトにない ${href}`);
    return href;
  }
  return rel(outPath, target, fragment);
}

// ---------------------------------------------------------------- Markdown → HTML

/** front matter（このリポジトリの wiki が使う key: value / key: [a, b] / key: と - item の 3 形だけ）。 */
function splitFrontMatter(text) {
  const m = text.match(/^---\n([\s\S]*?)\n---\n/);
  if (!m) return [null, text];
  const meta = {};
  let listKey = null;
  for (const line of m[1].split("\n")) {
    const item = line.match(/^\s+-\s+(.*)$/);
    if (item && listKey) {
      meta[listKey].push(item[1].trim());
      continue;
    }
    const kv = line.match(/^([\w-]+):\s*(.*)$/);
    if (!kv) continue;
    const [, k, v] = kv;
    if (v === "") (meta[k] = []), (listKey = k);
    else if (v.startsWith("[")) (meta[k] = v.slice(1, -1).split(",").map((s) => s.trim()).filter(Boolean)), (listKey = null);
    else (meta[k] = v.trim()), (listKey = null);
  }
  return [meta, text.slice(m[0].length)];
}

let ctx = null; // 変換中のページ（marked の拡張から参照する）
const marked = new Marked({
  gfm: true,
  walkTokens(token) {
    if ((token.type === "link" || token.type === "image") && ctx) {
      token.href = rewriteHref(token.href, ctx.srcPath, ctx.outPath, ctx.mapPage);
    }
  },
  renderer: {
    heading({ tokens, depth, text }) {
      let id = slug(text);
      for (let n = 1; ctx.ids.has(id); n++) id = `${slug(text)}-${n}`;
      ctx.ids.add(id);
      if (depth === 1 && !ctx.title) ctx.title = text;
      return `<h${depth} id="${esc(id)}">${this.parser.parseInline(tokens)}<a class="anchor" href="#${esc(id)}" aria-label="この見出しへのリンク">#</a></h${depth}>\n`;
    },
  },
});

/** Markdown を HTML にする。srcPath はリポジトリ内の元ファイル（相対リンクの基準）、outPath は書き出し先。 */
function renderMarkdown(text, srcPath, outPath, mapPage = pageFor) {
  const [meta, body] = splitFrontMatter(text);
  ctx = { srcPath, outPath, mapPage, ids: new Set(), title: meta?.title ?? null };
  const html = marked.parse(body);
  const title = ctx.title ?? posix.basename(srcPath);
  ctx = null;
  return { html: (meta ? metaTable(meta, srcPath, outPath, mapPage) : "") + html, title, meta };
}

/** front matter を表にする。sources（ルートからのパス）と related（ファイルからの相対）はリンクにする。 */
function metaTable(meta, srcPath, outPath, mapPage) {
  const link = (repoPath, label) => {
    const target = mapPage(repoPath);
    return target ? `<a href="${esc(rel(outPath, target))}">${esc(label)}</a>` : `<code>${esc(label)}</code>`;
  };
  const rows = Object.entries(meta).map(([k, v]) => {
    let cell;
    if (k === "sources") cell = v.map((p) => link(p, p)).join("<br>");
    else if (k === "related") cell = v.map((p) => link(posix.join(posix.dirname(srcPath), p), p)).join("<br>");
    else cell = esc(Array.isArray(v) ? v.join(", ") : v);
    return `<tr><th>${esc(k)}</th><td>${cell}</td></tr>`;
  });
  return `<details class="meta"><summary>front matter（llmwiki のメタデータ）</summary><table>${rows.join("")}</table></details>\n`;
}

// ---------------------------------------------------------------- ページの枠

function layout(outPath, title, body, { head = "", wide = false } = {}) {
  const r = (p) => rel(outPath, p);
  const nav = [
    ["index.html", "トップ"],
    ["architecture/likec4/index.html", "LikeC4"],
    ["architecture/structurizr/index.html", "Structurizr"],
    ["architecture/trace/index.html", "要件トレース"],
    ["architecture/renders/index.html", "スナップショット比較"],
    ["docs/adr/index.html", "ADR"],
    ["docs/wiki/index.html", "wiki"],
  ];
  return `<!doctype html>
<html lang="ja">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)} — 出張申請システム C4 サンプル</title>
<link rel="stylesheet" href="${esc(r("assets/site.css"))}">
${head}</head>
<body>
<header class="site"><nav>${nav.map(([p, l]) => `<a href="${esc(r(p))}">${esc(l)}</a>`).join("")}</nav></header>
<main${wide ? ' class="wide"' : ""}>
${body}
</main>
<footer class="site">リポジトリ <code>c4-monorepo-sample</code> から <code>pnpm site:build</code> で生成。</footer>
</body>
</html>
`;
}

function writeMarkdownPage(repoPath, outPath = repoPath.replace(/\.md$/, ".html"), { text, mapPage, note = "" } = {}) {
  const { html, title } = renderMarkdown(text ?? readFileSync(join(root, repoPath), "utf8"), repoPath, outPath, mapPage);
  const source = `<p class="source">元ファイル: <code>${esc(repoPath)}</code>${note}</p>\n`;
  out(outPath, layout(outPath, title, source + html));
  return title;
}

// ---------------------------------------------------------------- 1. LikeC4

/**
 * LikeC4 の静的サイト。architecture/likec4/dist（base が / 固定の既存ビルド）は使わず、モデルの写しの link を
 * サイト内のページ（.md → .html、コード → <path>.html）へ書き換えてから、相対 base・ハッシュ履歴でビルドし直す。
 * UI は link の文字列をページ基準の相対 URL として開くので、architecture/likec4/ に置けば ../../docs/... がそのまま効く。
 */
function buildLikeC4() {
  const srcDir = join(root, "architecture/likec4");
  const copy = join(work, "likec4");
  mkdirSync(copy, { recursive: true });
  const spaPage = "architecture/likec4/index.html";
  let count = 0;
  for (const name of readdirSync(srcDir)) {
    if (!name.endsWith(".c4") && name !== "likec4.config.json") continue;
    let text = readFileSync(join(srcDir, name), "utf8");
    if (name.endsWith(".c4")) {
      text = text.replace(/(\blink\s+)(\.{1,2}\/[^\s'"]+)/g, (_, kw, href) => {
        const rewritten = rewriteHref(href, "architecture/likec4/model.c4", spaPage);
        extraLinks.push({ from: spaPage, href: rewritten, what: `likec4 ${name}: ${href}` });
        count++;
        return kw + rewritten;
      });
    }
    writeFileSync(join(copy, name), text);
  }
  console.log(`LikeC4: link ${count} 件をサイト内のページへ書き換え`);
  const likec4 = join(srcDir, "node_modules/.bin/likec4");
  run(likec4, ["build", "--base", "./", "--use-hash-history", "--title", "出張申請システム（LikeC4）",
    "-o", join(dist, "architecture/likec4"), copy]);

  // バンドルには各 link の解決済みパス（file:///<ビルドした場所>/...）も入る。UI は使わないが、公開物に
  // ビルドしたマシンのパスを残さないよう、リポジトリの場所を伏せる。
  const scrub = (dir) => {
    for (const name of readdirSync(dir)) {
      const p = join(dir, name);
      if (statSync(p).isDirectory()) scrub(p);
      else if (/\.(js|html|json|css|map)$/.test(name)) {
        const s = readFileSync(p, "utf8");
        if (s.includes(root)) writeFileSync(p, s.replaceAll(root, "/repo"));
      }
    }
  };
  scrub(join(dist, "architecture/likec4"));
}

// ---------------------------------------------------------------- 1b. 要件トレース

/**
 * trace.c4 のグラフから、トレーサビリティマトリクスとカバレッジのページを作る（表は手で書かない）。
 * 辺の型・OpenAPI とのずれ・symbol の検査（architecture/likec4/scripts/trace.mjs）に落ちたらビルドを止める。
 */
function buildTrace() {
  const trace = loadTrace(join(work, "trace-model.json"));
  const checks = checkTrace(trace);
  if (checks.problems.length) {
    console.error(`要件トレースの検査で ${checks.problems.length} 件:\n  ${checks.problems.join("\n  ")}`);
    process.exit(1);
  }
  const page = "architecture/trace/index.html";
  const model = "architecture/likec4/trace.c4";
  const project = JSON.parse(readFileSync(join(root, "architecture/likec4/likec4.config.json"), "utf8")).name;
  // LikeC4 の SPA はハッシュ履歴のルート（#/project/<id>/view/<view>/）。ルートは id ではないので、ビューの実在はここで確かめる
  const viewHref = (id) => {
    if (!trace.views.includes(id)) throw new Error(`LikeC4 のビュー ${id} がモデルにない`);
    return `${rel(page, "architecture/likec4/index.html")}#/project/${project}/view/${id}/`;
  };
  const ref = (node, label = node.title) => {
    const link = node.links[0];
    if (!link) return esc(label);
    return `<a href="${esc(rewriteHref(link.url, model, page))}" title="${esc(node.id)}">${esc(label)}</a>`;
  };
  const body = tracePageBody(trace, checks, { ref, viewHref, esc, model: rel(page, pageFor(model)) });
  out(page, layout(page, "要件トレース", body, { wide: true }));
  console.log(`要件トレース: 要件 ${trace.requirements.length} 件・辺 ${trace.edges.length} 本から ${page} を生成`);
}

// ---------------------------------------------------------------- 2. Structurizr

function buildStructurizr() {
  // 公式パーサでパース・リンク検査・書き出し（build/ に workspace.json と Mermaid）
  run("pnpm", ["--filter", "structurizr-model", "check"]);
  const build = join(root, "architecture/structurizr/build");
  const w = JSON.parse(readFileSync(join(build, "workspace.json"), "utf8"));
  const dsl = readFileSync(join(root, "architecture/structurizr/workspace.dsl"), "utf8");
  const REPO_URL = dsl.match(/!const\s+REPO_URL\s+"([^"]+)"/)[1];
  const base = "architecture/structurizr";
  const repoPathOf = (url) => (url?.startsWith(`${REPO_URL}/`) ? url.slice(REPO_URL.length + 1) : null);

  // !adrs / !docs で取り込んだもの。Structurizr の Decisions / Documentation 画面にあたるページを作る
  const docs = w.documentation;
  const adrFiles = readdirSync(join(root, "docs/adr")).filter((f) => /^\d{4}-.*\.md$/.test(f));
  const decisions = docs.decisions.map((d) => {
    const file = adrFiles.find((f) => Number(f.slice(0, 4)) === Number(d.id));
    return { ...d, src: `docs/adr/${file}`, page: `${base}/decisions/${d.id}.html` };
  });
  const sections = [...docs.sections].sort((a, b) => a.order - b.order)
    .map((s) => ({ ...s, src: `docs/wiki/${s.filename}`, page: `${base}/documentation/${s.filename.replace(/\.md$/, ".html")}` }));
  // 一覧は decisions.html・documentation.html（wiki の index.md の取り込み版が documentation/index.html になるため）。
  // 取り込み版のページ同士では、ADR・wiki へのリンクを取り込み版のページへ向ける（それ以外はサイトの通常ページ）
  const mirror = (repoPath) => {
    const p = posix.normalize(repoPath);
    return decisions.find((d) => d.src === p)?.page ?? sections.find((s) => s.src === p)?.page ?? pageFor(p);
  };
  // Structurizr の importer は Date を JVM のタイムゾーンで読んで UTC で持つので、同じ（実行環境の）タイムゾーンで日付に戻す
  const day = (iso) => new Date(iso).toLocaleDateString("sv-SE");
  const importNote = "（Structurizr の取り込み結果 <code>workspace.json</code> から生成。Structurizr の UI はページ間の相対リンクを解決しないが、ここでは取り込み版のページへ向けている）";

  for (const d of decisions) {
    // adr-tools の importer は ADR 同士のリンク（0003-....md）を Structurizr UI 用の #3 に書き換えて持つので、
    // 元のファイル名に戻してから変換する（→ 取り込み版の decisions/3.html へ向く）
    const text = d.content.replace(/\]\(#(\d+)\)/g, (m, id) => {
      const target = decisions.find((x) => String(x.id) === id);
      return target ? `](${posix.basename(target.src)})` : m;
    });
    writeMarkdownPage(d.src, d.page, { text, mapPage: mirror, note: importNote });
  }
  for (const s of sections) {
    s.title = writeMarkdownPage(s.src, s.page, { text: s.content, mapPage: mirror, note: importNote });
  }
  out(`${base}/decisions.html`, layout(`${base}/decisions.html`, "Decisions（Structurizr）", `
<h1>Decisions — <code>!adrs</code> で取り込んだ ADR</h1>
<p><code>workspace.dsl</code> の <code>!adrs ../../docs/adr</code> が adr-tools 形式として読んだ ${decisions.length} 件。
状態・日付は Structurizr の importer が解釈した値（<code>workspace.json</code>）。</p>
<table><thead><tr><th>ID</th><th>タイトル</th><th>Status</th><th>Date</th></tr></thead><tbody>
${decisions.map((d) => `<tr><td>${esc(d.id)}</td><td><a href="${esc(rel(`${base}/decisions.html`, d.page))}">${esc(d.title)}</a></td><td>${esc(d.status)}</td><td>${esc(day(d.date))}</td></tr>`).join("\n")}
</tbody></table>`));
  out(`${base}/documentation.html`, layout(`${base}/documentation.html`, "Documentation（Structurizr）", `
<h1>Documentation — <code>!docs</code> で取り込んだ節</h1>
<p><code>workspace.dsl</code> の <code>!docs ../../docs/wiki</code> が取り込んだ ${sections.length} 節（ファイル名順）。
YAML front matter は Structurizr の UI では本文にそのまま出るが、ここでは折りたたみの表にしている。</p>
<ol>
${sections.map((s) => `<li><a href="${esc(rel(`${base}/documentation.html`, s.page))}">${esc(s.title)}</a> <code>${esc(s.filename)}</code></li>`).join("\n")}
</ol>`));

  // ビュー（Mermaid）。click の URL（REPO_URL/...）をサイト内のページへの相対リンクに書き換える。
  // structurizr-export は `click 1 https://... "..."` と URL を引用符なしで出すが、Mermaid はこの形を
  // コールバック関数名と読む（リンクにならない）ので、`click 1 href "<URL>" "<ツールチップ>"` の形に直す。
  const page = `${base}/index.html`;
  const views = ["systemContextViews", "containerViews", "deploymentViews", "dynamicViews"]
    .flatMap((k) => (w.views[k] ?? []).map((v) => ({ ...v, kind: k })));
  const sectionsHtml = views.map((v) => {
    const mmd = readFileSync(join(build, `${v.key}.mmd`), "utf8").replace(
      /^(\s*click\s+\S+\s+)(\S+)\s+"[^"]*"/gm,
      (line, pre, url) => {
        const target = repoPathOf(url) && pageFor(repoPathOf(url).replace(/#.*$/, ""));
        if (!target) return line;
        const href = rel(page, target);
        extraLinks.push({ from: page, href, what: `structurizr ${v.key}: ${url}` });
        return `${pre}href "${href}" "${repoPathOf(url)}"`;
      });
    return `<section id="${esc(v.key)}">
<h2>${esc(v.title ?? v.name ?? v.key)} <a class="anchor" href="#${esc(v.key)}">#</a></h2>
<p>${esc(v.description ?? "")}　<small>ビューのキー <code>${esc(v.key)}</code>・
<a href="export/${esc(v.key)}.mmd">Mermaid</a>・<a href="export/${esc(v.key)}.puml">C4-PlantUML</a></small></p>
<pre class="mermaid">${esc(mmd)}</pre>
</section>`;
  }).join("\n");
  for (const f of readdirSync(build)) {
    if (/\.(mmd|puml)$/.test(f) || f === "workspace.json") out(`${base}/export/${f}`, readFileSync(join(build, f)));
  }
  cpSync(require.resolve("mermaid/dist/mermaid.min.js"), join(dist, "assets/mermaid.min.js"));

  // 要素の url と properties（2 本目以降のリンク）。Structurizr の UI では properties はリンクにならない
  const rows = [];
  const visit = (e, kind, label = e.name) => {
    const links = [];
    if (e.url) links.push(["url", e.url]);
    for (const [k, v] of Object.entries(e.properties ?? {})) if (repoPathOf(v)) links.push([k, v]);
    if (links.length) rows.push({ label, kind, links });
    for (const c of e.containers ?? []) visit(c, "container");
    for (const c of e.children ?? []) visit(c, "deploymentNode");
    for (const c of e.infrastructureNodes ?? []) visit(c, "infrastructureNode");
  };
  for (const p of w.model.people ?? []) visit(p, "person");
  for (const s of w.model.softwareSystems ?? []) visit(s, "softwareSystem");
  for (const n of w.model.deploymentNodes ?? []) visit(n, "deploymentNode");
  const linkCell = ([k, v]) => {
    const p = repoPathOf(v);
    const target = p && pageFor(p.replace(/#.*$/, ""));
    const label = k === "url" ? "url" : `properties.${k}`;
    return target ? `<a href="${esc(rel(page, target))}">${esc(p)}</a> <small>(${esc(label)})</small>` : `<code>${esc(v)}</code>`;
  };
  const table = `<table><thead><tr><th>要素</th><th>種類</th><th>リンク</th></tr></thead><tbody>
${rows.map((r) => `<tr><td>${esc(r.label)}</td><td>${esc(r.kind)}</td><td>${r.links.map(linkCell).join("<br>")}</td></tr>`).join("\n")}
</tbody></table>`;

  out(page, layout(page, "Structurizr", `
<h1>Structurizr DSL 版</h1>
<p><code>architecture/structurizr/workspace.dsl</code> を公式ライブラリ（structurizr-dsl・structurizr-export）でパースし、
各ビューを Mermaid に書き出したもの。図はブラウザで Mermaid が描く。要素をクリックすると、
<code>url</code>（<code>REPO_URL</code> からの絶対 URL）に対応するサイト内のページへ移る。</p>
<ul>
<li>ビュー: ${views.map((v) => `<a href="#${esc(v.key)}">${esc(v.title ?? v.name ?? v.key)}</a>`).join("・")}</li>
<li><a href="decisions.html">Decisions</a>（<code>!adrs</code> の ${decisions.length} 件）・
<a href="documentation.html">Documentation</a>（<code>!docs</code> の ${sections.length} 節）</li>
<li><a href="#links">要素のリンク一覧</a>・<a href="export/workspace.json">workspace.json</a>・<a href="${esc(rel(page, pageFor("architecture/structurizr/workspace.dsl")))}">workspace.dsl</a>・<a href="${esc(rel(page, pageFor("architecture/structurizr/README.md")))}">README</a></li>
</ul>
${sectionsHtml}
<section id="links">
<h2>要素のリンク一覧 <a class="anchor" href="#links">#</a></h2>
<p>Structurizr の要素は <code>url</code> を 1 本しか持てないので、ADR・コードなどは <code>properties</code> に置いている。
Structurizr の UI では <code>properties</code> はリンクにならないが、ここではサイト内のページへのリンクにしている。</p>
${table}
</section>
<script src="${esc(rel(page, "assets/mermaid.min.js"))}"></script>
<script>mermaid.initialize({ startOnLoad: true, securityLevel: "antiscript" });</script>`, { wide: true }));
  return { decisions, sections, views };
}

// ---------------------------------------------------------------- 3. ドキュメント（docs/adr・docs/wiki と、リンクで辿れる Markdown）

function buildDocs() {
  const adrs = readdirSync(join(root, "docs/adr")).filter((f) => f.endsWith(".md")).sort();
  for (const f of adrs) pageFor(`docs/adr/${f}`);
  for (const f of readdirSync(join(root, "docs/wiki")).filter((f) => f.endsWith(".md")).sort()) pageFor(`docs/wiki/${f}`);
  pageFor("README.md");
  while (mdQueue.length) writeMarkdownPage(mdQueue.shift()); // 書き出し中に見つかったリンク先の Markdown も続けて

  // ADR の一覧（docs/adr には索引がないので作る）
  const idx = "docs/adr/index.html";
  const rows = adrs.map((f) => {
    const text = readFileSync(join(root, "docs/adr", f), "utf8");
    const title = text.match(/^# (.+)$/m)?.[1] ?? f;
    const date = text.match(/^Date:\s*(.+)$/m)?.[1] ?? "";
    const status = text.match(/^## Status\s+([^\n]+)/m)?.[1] ?? "";
    return `<tr><td><a href="${esc(f.replace(/\.md$/, ".html"))}">${esc(title)}</a></td><td>${esc(status)}</td><td>${esc(date)}</td></tr>`;
  });
  out(idx, layout(idx, "ADR 一覧", `<h1>ADR 一覧</h1>
<p><code>docs/adr/</code> の設計判断（adr-tools 形式）。Structurizr が <code>!adrs</code> で取り込んだ版は
<a href="${esc(rel(idx, "architecture/structurizr/decisions.html"))}">Structurizr の Decisions</a>。</p>
<table><thead><tr><th>ADR</th><th>Status</th><th>Date</th></tr></thead><tbody>
${rows.join("\n")}
</tbody></table>`));
}

/** リンク先のコード（モデルの link・Structurizr の url/properties・front matter の sources）の写し。 */
function buildCodePages() {
  for (const repoPath of [...codePages].sort()) {
    const p = `${repoPath}.html`;
    const text = readFileSync(join(root, repoPath), "utf8");
    out(p, layout(p, repoPath, `<h1><code>${esc(repoPath)}</code></h1>
<p class="source">リポジトリにあるファイルの写し（${text.split("\n").length} 行）。図やドキュメントのリンクから辿れるように置いている。</p>
<pre class="code"><code>${esc(text)}</code></pre>`, { wide: true }));
  }
}

// ---------------------------------------------------------------- 4. スナップショット比較とトップページ

function buildRenders() {
  const pairs = [["systemContext", "SystemContext"], ["containers", "Containers"], ["deployment", "Deployment"],
    ["submitAndNotify", "SubmitAndNotify"], ["decisions", null], ["index", null]];
  const src = join(root, "architecture/renders");
  for (const tool of ["likec4", "structurizr"]) {
    for (const f of readdirSync(join(src, tool))) out(`architecture/renders/${tool}/${f}`, readFileSync(join(src, tool, f)));
  }
  const img = (tool, name) => (name && existsSync(join(src, tool, `${name}.png`))
    ? `<a href="${tool}/${name}.png"><img src="${tool}/${name}.png" alt="${tool} ${name}" loading="lazy"></a>` : "—");
  const p = "architecture/renders/index.html";
  out(p, layout(p, "スナップショット比較", `<h1>スナップショット比較</h1>
<p><code>architecture/renders/</code> の PNG（同じモデルを両方のツールで描いたもの）を並べたもの。動く図は
<a href="../likec4/index.html">LikeC4</a>・<a href="../structurizr/index.html">Structurizr</a> のページで見られる。</p>
<table class="renders"><thead><tr><th>ビュー</th><th>LikeC4</th><th>Structurizr（Mermaid 書き出し）</th></tr></thead><tbody>
${pairs.map(([l, s]) => `<tr><th>${l}</th><td>${img("likec4", l)}</td><td>${img("structurizr", s)}</td></tr>`).join("\n")}
</tbody></table>`, { wide: true }));
}

function buildTop({ decisions, sections, views }) {
  const p = "index.html";
  out(p, layout(p, "トップ", `<h1>出張申請システム — C4 モノレポ構成サンプル</h1>
<p>フロントエンド・API・通知サービス・インフラ（IaC）・設計判断（ADR）・要件／仕様（wiki）を 1 つのリポジトリに集め、
C4 モデルを入口にして、各要素から ADR・仕様・コードへリンクで辿れる構成を確かめるサンプル。
C4 モデルは <strong>LikeC4</strong> と <strong>Structurizr DSL</strong> の両方で同じシステムを書いている。
このサイトは両方の図と、ADR・wiki・リンク先のコードを 1 つにまとめた静的な書き出し。</p>

<div class="cards">
<a class="card" href="architecture/likec4/index.html"><h2>LikeC4 の図</h2>
<p>LikeC4 の静的サイト（操作できる図）。要素の詳細パネルのリンクから、サイト内の ADR・仕様・コードへ移れる。</p></a>
<a class="card" href="architecture/structurizr/index.html"><h2>Structurizr の図</h2>
<p>${views.length} ビュー（system context・container・deployment・dynamic）を Mermaid で描いたもの。
<code>!adrs</code> の ${decisions.length} 件・<code>!docs</code> の ${sections.length} 節も読める。</p></a>
<a class="card" href="architecture/trace/index.html"><h2>要件トレース</h2>
<p>要件・機能・画面・API・テストの型付きグラフ（LikeC4 の <code>trace.c4</code>）から生成したトレーサビリティマトリクスとカバレッジ。</p></a>
<a class="card" href="docs/adr/index.html"><h2>ADR</h2><p>設計判断 ${decisions.length} 件（<code>docs/adr</code>）。</p></a>
<a class="card" href="docs/wiki/index.html"><h2>wiki</h2><p>要件・仕様（<code>docs/wiki</code>、llmwiki 形式）。索引から各ページへ。</p></a>
<a class="card" href="architecture/renders/index.html"><h2>スナップショット比較</h2><p>同じビューを両ツールで描いた PNG を並べたもの。</p></a>
<a class="card" href="README.html"><h2>README</h2><p>リポジトリの構成・コマンド・2 つのツールの比較表。</p></a>
</div>

<h2 id="about">このサイトについて <a class="anchor" href="#about">#</a></h2>
<ul>
<li>ページの配置はリポジトリのディレクトリ構成と同じ（<code>docs/wiki/x.md</code> → <code>docs/wiki/x.html</code>）。
モデルや Markdown の相対リンクは、拡張子を <code>.html</code> にしてサイト内のページへ向けている。</li>
<li>コードへのリンク（<code>apps/</code>・<code>services/</code>・<code>infra/</code> など）は、ファイルの写しのページ（<code>&lt;パス&gt;.html</code>）に向く。</li>
<li>すべて相対パスなので、ドメイン直下でもサブパスでも同じように動く。</li>
<li>比較評価: <a href="docs/wiki/c4-tool-comparison.html">C4 ツールの比較</a>。</li>
</ul>`));
}

// ---------------------------------------------------------------- 5. 検査（サイト内リンク・ビルド環境のパス）

function checkSite() {
  const idsCache = new Map();
  const idsOf = (sitePath) => {
    if (!idsCache.has(sitePath)) {
      const html = readFileSync(join(dist, sitePath), "utf8");
      idsCache.set(sitePath, new Set([...html.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1].replace(/&quot;/g, '"').replace(/&amp;/g, "&"))));
    }
    return idsCache.get(sitePath);
  };
  const broken = [];
  let checked = 0;
  const check = (from, href, what = from) => {
    if (isExternal(href)) return;
    checked++;
    const i = href.indexOf("#");
    const [path, fragment] = i < 0 ? [href, ""] : [href.slice(0, i), decodeURIComponent(href.slice(i + 1))];
    let target = path ? posix.join(posix.dirname(from), decodeURIComponent(path)) : from;
    if (target.startsWith("..")) return broken.push(`${what} → ${href}（サイトの外）`);
    if (existsSync(join(dist, target)) && statSync(join(dist, target)).isDirectory()) target = posix.join(target, "index.html");
    if (!existsSync(join(dist, target))) return broken.push(`${what} → ${href}（ファイルがない）`);
    // #/project/... は LikeC4 の SPA のルートで、見出しの id ではない（ビューの実在は buildTrace で確かめている）
    if (fragment && !fragment.startsWith("/") && target.endsWith(".html") && !idsOf(target).has(fragment)) broken.push(`${what} → ${href}（見出しがない）`);
  };
  for (const page of written) {
    const html = readFileSync(join(dist, page), "utf8").replace(/<pre class="(?:mermaid|code)">[\s\S]*?<\/pre>/g, "");
    for (const m of html.matchAll(/\s(?:href|src)="([^"]*)"/g)) check(page, m[1].replace(/&amp;/g, "&"));
  }
  for (const { from, href, what } of extraLinks) check(from, href, what);

  // 公開物にビルドしたマシンのパス（ホームディレクトリ）が残っていないこと
  const leaks = [];
  const scan = (dir) => {
    for (const name of readdirSync(dir)) {
      const p = join(dir, name);
      if (statSync(p).isDirectory()) scan(p);
      else if (!/\.(png|ico|woff2?)$/.test(name) && readFileSync(p, "utf8").includes(homedir())) leaks.push(posix.relative(dist, p));
    }
  };
  scan(dist);

  console.log(`サイト内リンク検査: ${checked} 件を確認（HTML ${written.size} ページ）`);
  for (const w of warnings) console.warn(`警告: ${w}`);
  if (broken.length || leaks.length) {
    if (broken.length) console.error(`リンク切れ ${broken.length} 件:\n  ${broken.join("\n  ")}`);
    if (leaks.length) console.error(`ビルド環境のパスを含むファイル:\n  ${leaks.join("\n  ")}`);
    process.exit(1);
  }
}

// ---------------------------------------------------------------- 実行

rmSync(dist, { recursive: true, force: true });
rmSync(work, { recursive: true, force: true });
mkdirSync(dist, { recursive: true });

buildLikeC4();
buildTrace();
const sz = buildStructurizr();
buildDocs();
buildCodePages();
buildRenders();
buildTop(sz);
cpSync(join(siteDir, "site.css"), join(dist, "assets/site.css"));
checkSite();
rmSync(work, { recursive: true, force: true });
console.log(`OK: ${posix.relative(root, dist) || dist} に書き出し`);
