const http = require("node:http");
const { getDefaultConfig } = require("expo/metro-config");

const config = getDefaultConfig(__dirname);
const backend = new URL(process.env.API_URL ?? "http://localhost:8080");

/** A phone can reach this development server but not the backend, which only listens on this computer. */
config.server.enhanceMiddleware = (metro) => (request, response, next) => {
  if (!request.url.startsWith("/api/")) return metro(request, response, next);
  const forwarded = http.request(new URL(request.url, backend), { method: request.method, headers: { ...request.headers, host: backend.host } }, (answer) => {
    response.writeHead(answer.statusCode, answer.headers);
    answer.pipe(response);
  });
  forwarded.on("error", () => {
    response.statusCode = 502;
    response.end();
  });
  request.pipe(forwarded);
};

module.exports = config;
