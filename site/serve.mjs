#!/usr/bin/env node
// site/dist をサブパス配信で確かめるための静的サーバ（依存なし・確認用）。
// 使い方: pnpm site:serve [ポート] [サブパス]   既定は http://localhost:4175/c4-sample/
// サブパスで動けばドメイン直下でも動く（すべて相対パスなので）。
import { createReadStream, existsSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { dirname, extname, join, normalize, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const dist = resolve(dirname(fileURLToPath(import.meta.url)), "dist");
const port = Number(process.argv[2] ?? 4175);
const prefix = `/${(process.argv[3] ?? "c4-sample").replace(/^\/|\/$/g, "")}/`.replace(/^\/\/$/, "/");
const types = {
  ".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".mjs": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8", ".json": "application/json; charset=utf-8", ".svg": "image/svg+xml",
  ".png": "image/png", ".ico": "image/x-icon", ".woff2": "font/woff2", ".woff": "font/woff", ".txt": "text/plain; charset=utf-8",
  ".mmd": "text/plain; charset=utf-8", ".puml": "text/plain; charset=utf-8",
};

createServer((req, res) => {
  const path = decodeURIComponent(new URL(req.url, "http://x").pathname);
  if (!path.startsWith(prefix)) {
    res.writeHead(path === "/" ? 302 : 404, { location: prefix }).end();
    return;
  }
  let file = normalize(join(dist, path.slice(prefix.length)));
  if (!file.startsWith(dist)) return res.writeHead(403).end();
  if (existsSync(file) && statSync(file).isDirectory()) {
    if (!path.endsWith("/")) return res.writeHead(301, { location: `${path}/` }).end();
    file = join(file, "index.html");
  }
  if (!existsSync(file)) return res.writeHead(404, { "content-type": "text/plain; charset=utf-8" }).end("404\n");
  res.writeHead(200, { "content-type": types[extname(file)] ?? "application/octet-stream" });
  createReadStream(file).pipe(res);
}).listen(port, () => console.log(`http://localhost:${port}${prefix} で site/dist を配信中（Ctrl+C で終了）`));
