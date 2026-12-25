import { createReadStream, existsSync } from "node:fs";
import http from "node:http";
import { extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";

const files = fileURLToPath(new URL("../dist-web", import.meta.url));
const backend = new URL(process.env.E2E_API_URL ?? "http://localhost:8080");
const TYPES = { ".html": "text/html", ".js": "text/javascript", ".json": "application/json", ".png": "image/png", ".ttf": "font/ttf", ".css": "text/css" };

/** Serves the web build of the app and passes /api on, as the backend accepts no requests from other origins. */
http.createServer((request, response) => {
  if (request.url.startsWith("/api/")) {
    const forwarded = http.request(new URL(request.url, backend), { method: request.method, headers: { ...request.headers, host: backend.host } }, (answer) => {
      response.writeHead(answer.statusCode, answer.headers);
      answer.pipe(response);
    });
    forwarded.on("error", () => response.writeHead(502).end());
    request.pipe(forwarded);
    return;
  }
  const path = join(files, normalize(decodeURIComponent(new URL(request.url, "http://localhost").pathname)));
  const file = extname(path) && existsSync(path) ? path : join(files, "index.html");
  response.setHeader("Content-Type", TYPES[extname(file)] ?? "application/octet-stream");
  createReadStream(file).pipe(response);
}).listen(Number(process.env.E2E_PORT ?? 13020));
