// 要件トレースのページ（architecture/trace/index.html）の本文。表はすべて trace.c4 のグラフ（loadTrace の結果）から作る。
// サイト内のパスやリンク検査は build.mjs の持ち物なので、リンクの作り方は呼び出し側から受け取る:
//   ref(node)      要素のラベル（最初の link があればサイト内のページへのリンク）
//   viewHref(id)   LikeC4 の SPA のそのビューへの href
//   esc(s)         HTML エスケープ
const VIEWS = [
  ["traceability", "全体"],
  ["traceRealization", "実現（satisfy・allocate・refine）"],
  ["traceVerification", "検証（verify）"],
];

const list = (nodes, ref) => (nodes.length ? nodes.map((n) => ref(n)).join("<br>") : '<span class="none">—</span>');

function status(r) {
  if (!r.functions.length && !r.tests.length) return '<span class="ng">実現先なし・未検証</span>';
  if (!r.functions.length) return '<span class="ng">実現先なし</span>';
  if (!r.tests.length) return '<span class="ng">未検証</span>';
  return '<span class="ok">実現・検証あり</span>';
}

function requirementCell(r, esc) {
  const refine = [
    ...r.refines.map((p) => `↑ ${esc(p.metadata.reqId ?? p.id)} を詳細化`),
    ...r.refinedBy.map((c) => `↓ ${esc(c.metadata.reqId ?? c.id)} が詳細化`),
  ];
  return `${esc(r.title)}<br><small>規則 ${esc(r.metadata.rule ?? "—")}${refine.length ? `<br>${refine.join("<br>")}` : ""}</small>`;
}

function matrix(trace, { ref, esc }) {
  const rows = trace.requirements.map((r) => `<tr id="${esc(r.metadata.reqId ?? r.id)}">
<th>${ref(r, r.metadata.reqId ?? r.id)}</th><td>${requirementCell(r, esc)}</td>
<td>${list(r.functions, ref)}</td><td>${list(r.screens, ref)}</td><td>${list(r.operations, ref)}</td><td>${list(r.batches, ref)}</td>
<td>${list(r.tests, ref)}</td><td>${status(r)}</td></tr>`);
  return `<table class="trace"><thead><tr><th>ID</th><th>要件</th><th>機能<br><small>satisfy</small></th>
<th>画面<br><small>機能の allocate</small></th><th>API 操作<br><small>機能の allocate</small></th><th>バッチ</th>
<th>テスト<br><small>verify</small></th><th>状態</th></tr></thead><tbody>
${rows.join("\n")}
</tbody></table>`;
}

/** 要件 × テストの格子（verify の辺があるところに ●）。 */
function testGrid(trace, { ref, esc }) {
  const head = trace.tests.map((t, i) => `<th title="${esc(t.title)}">T${i + 1}</th>`).join("");
  const rows = trace.requirements.map((r) => {
    const cells = trace.tests.map((t) => (r.tests.some((x) => x.id === t.id) ? '<td class="hit">●</td>' : "<td></td>")).join("");
    return `<tr><th>${esc(r.metadata.reqId ?? r.id)}</th>${cells}<td>${r.tests.length}</td></tr>`;
  });
  const legend = trace.tests.map((t, i) => `<li>T${i + 1}: ${ref(t)}</li>`).join("\n");
  return `<table class="grid"><thead><tr><th>要件 \\ テスト</th>${head}<th>件数</th></tr></thead><tbody>
${rows.join("\n")}
</tbody></table>
<ul class="legend">
${legend}
</ul>`;
}

function coverageList(title, nodes, ref, note) {
  const items = nodes.length ? `<ul>${nodes.map((n) => `<li>${ref(n, n.metadata.reqId ? `${n.metadata.reqId} ${n.title}` : undefined)}</li>`).join("")}</ul>` : "<p>なし。</p>";
  return `<h3>${title}（${nodes.length} 件）</h3>\n<p class="source">${note}</p>\n${items}`;
}

function coverage(trace, { ref }) {
  const c = trace.coverage;
  return [
    coverageList("実現先の無い要件", c.unrealized, ref, "satisfy の辺が来ていない要件。"),
    coverageList("検証されていない要件", c.unverified, ref, "verify の辺が来ていない要件。"),
    coverageList("要件に結び付かない機能", c.orphanFunctions, ref, "satisfy の辺を出していない機能（要件の書き漏れか、不要な機能か）。"),
    coverageList("機能に割り当てられていない画面・API 操作・バッチ", c.orphanAllocations, ref, "allocate の辺を出していない画面・API 操作・バッチ。"),
    coverageList("要件を検証しないテスト", c.orphanTests, ref, "verify の辺を出していないテスト（モデルに置いたものだけを見る）。"),
  ].join("\n");
}

function counts(trace, checks) {
  const byKind = Object.entries(Object.groupBy(trace.edges, (e) => e.kind ?? "種別なし")).map(([k, v]) => `${k} ${v.length}`).join("・");
  return `<ul>
<li>要件 ${trace.requirements.length}・機能 ${trace.functions.length}・画面 ${trace.screens.length}・API 操作 ${trace.operations.length}・バッチ ${trace.batches.length}・テスト ${trace.tests.length}</li>
<li>辺 ${trace.edges.length}（${byKind}）</li>
<li>検査: 辺の型・screen/test の symbol・OpenAPI との対応（<code>apps/api/openapi.json</code> の operation ${checks.openapi.matched}/${checks.openapi.total} がモデルと対応）に合格。
不合格ならこのページは作られず <code>pnpm site:build</code> が失敗する。</li>
</ul>`;
}

/** ページ本文。links = { ref, viewHref, esc, model }（model は trace.c4 の写しのページへの href）。 */
export function tracePageBody(trace, checks, { ref, viewHref, esc, model }) {
  const views = VIEWS.map(([id, label]) => `<a href="${esc(viewHref(id))}">${esc(label)}</a>`).join("・");
  return `<h1>要件トレース</h1>
<p>要件・機能・画面・API 操作・テストを型付きの辺（satisfy・verify・refine・allocate）で結んだグラフ
（<a href="${esc(model)}"><code>architecture/likec4/trace.c4</code></a>）を LikeC4 の API（<code>LikeC4.fromWorkspace</code>）で読み、表を生成したもの。
手で書いた表はない。図は LikeC4 のビュー: ${views}。</p>
${counts(trace, checks)}
<section id="matrix">
<h2>トレーサビリティマトリクス <a class="anchor" href="#matrix">#</a></h2>
<p>画面・API 操作は「要件を満たす機能」に allocate された要素（要件 ← satisfy ← 機能 ← allocate ← 画面・API）。
バッチはこのサンプルに無い（<code>batch</code> 種別は定義してあるが要素は 0 件）ので、列は空になる。</p>
${matrix(trace, { ref, esc })}
</section>
<section id="grid">
<h2>要件 × テスト <a class="anchor" href="#grid">#</a></h2>
${testGrid(trace, { ref, esc })}
</section>
<section id="coverage">
<h2>カバレッジ確認 <a class="anchor" href="#coverage">#</a></h2>
<p>失敗にはしない（CI は件数を表示するだけ）。要件ごとの判定は直接の辺だけを見る（refine の子が満たしていても親には数えない）。</p>
${coverage(trace, { ref })}
</section>`;
}
