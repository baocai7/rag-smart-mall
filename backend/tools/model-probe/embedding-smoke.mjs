import { pathToFileURL } from "node:url";

const QUOTA_CODES = new Set(["AllocationQuota.FreeTierOnly", "insufficient_quota"]);

export function configuration(env) {
  const names = ["MODEL_EMBEDDING_BASE_URL", "MODEL_EMBEDDING_API_KEY",
    "MODEL_EMBEDDING_NAME", "MODEL_EMBEDDING_DIMENSIONS"];
  const missing = names.filter((name) => !env[name]?.trim());
  if (missing.length) throw new Error(`Missing configuration: ${missing.join(", ")}`);
  let url;
  try { url = new URL(env.MODEL_EMBEDDING_BASE_URL); }
  catch { throw new Error("Invalid MODEL_EMBEDDING_BASE_URL"); }
  const loopback = ["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  if ((url.protocol !== "https:" && !(url.protocol === "http:" && loopback))
      || url.username || url.password || url.search || url.hash) {
    throw new Error("Embedding URL requires HTTPS or loopback HTTP without URL credentials");
  }
  const dimensions = Number(env.MODEL_EMBEDDING_DIMENSIONS);
  if (!Number.isInteger(dimensions) || dimensions < 1 || dimensions > 4096) {
    throw new Error("MODEL_EMBEDDING_DIMENSIONS must be an integer from 1 to 4096");
  }
  const base = url.toString().replace(/\/+$/, "");
  return { endpoint: base.endsWith("/v1") ? `${base}/embeddings` : `${base}/v1/embeddings`,
    key: env.MODEL_EMBEDDING_API_KEY.trim(), model: env.MODEL_EMBEDDING_NAME.trim(), dimensions };
}

function validVectors(data, count, dimensions) {
  if (!Array.isArray(data) || data.length !== count) return false;
  const indices = new Set();
  return data.every((item) => {
    if (!Number.isInteger(item?.index) || item.index < 0 || item.index >= count
        || indices.has(item.index) || !Array.isArray(item.embedding)
        || item.embedding.length !== dimensions) return false;
    indices.add(item.index);
    return item.embedding.every((value) => typeof value === "number"
      && Number.isFinite(value) && Number.isFinite(Math.fround(value)))
      && item.embedding.some((value) => Math.fround(value) !== 0);
  });
}

export async function probe(config, input, fetcher = fetch, timeoutMs = 10000) {
  const started = performance.now();
  const count = Array.isArray(input) ? input.length : 1;
  const result = { type: count === 1 ? "embedding" : "embeddingBatch", outcome: "FAIL",
    httpStatus: null, durationMs: null, inputCount: count, dimensions: [], errorCode: null };
  try {
    const response = await fetcher(config.endpoint, { method: "POST",
      headers: { authorization: `Bearer ${config.key}`, "content-type": "application/json" },
      body: JSON.stringify({ model: config.model, input, dimensions: config.dimensions,
        encoding_format: "float" }), signal: AbortSignal.timeout(timeoutMs) });
    result.httpStatus = response.status;
    let body;
    try { body = await response.json(); } catch { body = null; }
    if (!response.ok) {
      result.errorCode = QUOTA_CODES.has(body?.error?.code) || QUOTA_CODES.has(body?.code)
        ? "MODEL_QUOTA_EXHAUSTED" : "PROVIDER_REJECTED";
    } else {
      result.dimensions = Array.isArray(body?.data)
        ? body.data.map((item) => Array.isArray(item?.embedding) ? item.embedding.length : null) : [];
      const valid = validVectors(body?.data, count, config.dimensions);
      result.outcome = valid ? "PASS" : "FAIL";
      result.errorCode = valid ? null : "EMBEDDING_PROTOCOL_MISMATCH";
    }
  } catch (error) {
    result.errorCode = ["TimeoutError", "AbortError"].includes(error?.name)
      ? "CLIENT_TIMEOUT" : "TRANSPORT_ERROR";
  }
  result.durationMs = Math.round((performance.now() - started) * 100) / 100;
  return result;
}

export async function run(env = process.env) {
  let config;
  try { config = configuration(env); }
  catch (error) { console.error(error.message); return 2; }
  const inputs = ["智能商城向量探针：轻便、防水、适合通勤的背包。",
    ["智能商城向量探针一", "智能商城向量探针二", "智能商城向量探针三", "智能商城向量探针四"]];
  let failed = false;
  for (const input of inputs) {
    const result = await probe(config, input);
    console.log(JSON.stringify(result));
    failed ||= result.outcome !== "PASS";
    // A quota failure will not recover from more requests in this run.
    if (result.errorCode === "MODEL_QUOTA_EXHAUSTED") break;
  }
  return failed ? 1 : 0;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  process.exitCode = await run();
}
