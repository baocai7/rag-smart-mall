import { mkdir, writeFile, appendFile } from "node:fs/promises";
import { resolve } from "node:path";

const REQUIRED = [
  "MODEL_CHAT_BASE_URL",
  "MODEL_CHAT_API_KEY",
  "MODEL_CHAT_NAME",
  "MODEL_EMBEDDING_BASE_URL",
  "MODEL_EMBEDDING_API_KEY",
  "MODEL_EMBEDDING_NAME",
  "MODEL_EMBEDDING_DIMENSIONS",
];

const RATE_HEADERS = [
  "retry-after",
  "x-ratelimit-limit-requests",
  "x-ratelimit-remaining-requests",
  "x-ratelimit-reset-requests",
  "x-ratelimit-limit-tokens",
  "x-ratelimit-remaining-tokens",
  "x-ratelimit-reset-tokens",
  "x-request-id",
  "x-dashscope-request-id",
  "x-siliconcloud-trace-id",
];

const args = new Set(process.argv.slice(2));
const missing = REQUIRED.filter((name) => !process.env[name]?.trim());

if (args.has("--check")) {
  for (const name of REQUIRED) {
    console.log(`${name}=${process.env[name]?.trim() ? "SET" : "UNSET"}`);
  }
  process.exitCode = missing.length === 0 ? 0 : 2;
} else if (missing.length > 0) {
  console.error(`Missing required environment variables: ${missing.join(", ")}`);
  process.exitCode = 2;
} else {
  await run();
}

async function run() {
  const configurationErrors = validateConfiguration();
  if (configurationErrors.length > 0) {
    console.error(`Invalid configuration: ${configurationErrors.join(", ")}`);
    process.exitCode = 2;
    return;
  }

  const smoke = process.env.PROBE_MODE === "smoke";
  const plan = smoke
    ? { chat: 1, stream: 1, embedding: 1, embeddingBatch: 1, negative: 0 }
    : { chat: 20, stream: 30, embedding: 20, embeddingBatch: 20, negative: 10 };
  const expectedTotal = Object.values(plan).reduce((sum, value) => sum + value, 0);
  const runId = process.env.PROBE_RUN_ID || new Date().toISOString().replaceAll(/[:.]/g, "-");
  const outputDir = resolve(process.env.PROBE_OUTPUT_DIR || "tools/model-probe/results");
  const resultFile = resolve(outputDir, `probe-${runId}.jsonl`);
  const summaryFile = resolve(outputDir, `summary-${runId}.json`);
  const results = [];

  await mkdir(outputDir, { recursive: true });
  await writeFile(resultFile, "", { mode: 0o600 });

  const jobs = [
    ...makeJobs("chat", plan.chat),
    ...makeJobs("stream", plan.stream),
    ...makeJobs("embedding", plan.embedding),
    ...makeJobs("embeddingBatch", plan.embeddingBatch),
    ...makeNegativeJobs(plan.negative),
  ];

  if (jobs.length !== expectedTotal) {
    throw new Error(`Probe plan mismatch: expected ${expectedTotal}, got ${jobs.length}`);
  }

  console.log(`Starting ${jobs.length} probes. Raw model content will not be stored.`);
  for (let index = 0; index < jobs.length; index += 1) {
    const job = jobs[index];
    const result = await execute(job, index + 1);
    results.push(result);
    await appendFile(resultFile, `${JSON.stringify(result)}\n`, { mode: 0o600 });
    console.log(`[${index + 1}/${jobs.length}] ${result.type} status=${result.httpStatus ?? result.outcome} durationMs=${result.durationMs}`);
  }

  const summary = buildSummary(runId, results, smoke);
  await writeFile(summaryFile, `${JSON.stringify(summary, null, 2)}\n`, { mode: 0o600 });
  console.log(`Results: ${resultFile}`);
  console.log(`Summary: ${summaryFile}`);
  if (summary.failed > 0) process.exitCode = 1;
}

function makeJobs(type, count) {
  return Array.from({ length: count }, (_, index) => ({ type, sequence: index + 1 }));
}

function makeNegativeJobs(count) {
  return Array.from({ length: count }, (_, index) => {
    if (index < 4) return { type: "negative-invalid-auth", sequence: index + 1 };
    if (index < 7) return { type: "negative-invalid-body", sequence: index - 3 };
    return { type: "negative-timeout", sequence: index - 6 };
  });
}

async function execute(job, ordinal) {
  const startedAt = new Date().toISOString();
  const start = performance.now();
  const controller = new AbortController();
  const timeoutMs = job.type === "negative-timeout"
    ? positiveInt("PROBE_ERROR_TIMEOUT_MS", 1)
    : positiveInt("PROBE_TIMEOUT_MS", 30000);
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const request = buildRequest(job);
    const response = await fetch(request.url, {
      method: "POST",
      headers: request.headers,
      body: JSON.stringify(request.body),
      signal: controller.signal,
    });
    const headers = collectHeaders(response.headers);

    if (job.type === "stream") {
      return await consumeStream(job, ordinal, startedAt, start, response, headers);
    }

    const payload = await safeJson(response);
    const validProbe = !job.type.startsWith("negative-");
    const expectedNegative = job.type === "negative-invalid-auth"
      ? [401, 403].includes(response.status)
      : job.type === "negative-invalid-body"
        ? [400, 422].includes(response.status)
        : false;
    const dimensions = extractDimensions(job, payload);
    const expectedDimension = Number(process.env.MODEL_EMBEDDING_DIMENSIONS);
    const expectedEmbeddingCount = job.type === "embedding" ? 1 : job.type === "embeddingBatch" ? 4 : null;
    const dimensionMatches = expectedEmbeddingCount === null
      || (dimensions.length === expectedEmbeddingCount
        && dimensions.every((value) => value === expectedDimension));
    const ok = validProbe ? response.ok && dimensionMatches : expectedNegative;

    return {
      ordinal,
      type: job.type,
      sequence: job.sequence,
      startedAt,
      outcome: ok ? "PASS" : "FAIL",
      httpStatus: response.status,
      durationMs: round(performance.now() - start),
      timeToFirstDataMs: null,
      dimensions,
      dimensionMatches,
      usage: sanitizeUsage(payload?.usage),
      headers,
      errorType: response.ok || expectedNegative ? null : extractErrorType(payload),
    };
  } catch (error) {
    const aborted = error?.name === "AbortError";
    const expectedTimeout = job.type === "negative-timeout" && aborted;
    return {
      ordinal,
      type: job.type,
      sequence: job.sequence,
      startedAt,
      outcome: expectedTimeout ? "PASS" : "FAIL",
      httpStatus: null,
      durationMs: round(performance.now() - start),
      timeToFirstDataMs: null,
      dimensions: [],
      dimensionMatches: true,
      usage: null,
      headers: {},
      errorType: aborted ? "CLIENT_TIMEOUT" : error?.name || "REQUEST_ERROR",
    };
  } finally {
    clearTimeout(timer);
  }
}

function buildRequest(job) {
  const isEmbedding = job.type === "embedding" || job.type === "embeddingBatch";
  const isInvalidBody = job.type === "negative-invalid-body";
  const isInvalidAuth = job.type === "negative-invalid-auth";
  const baseUrl = isEmbedding ? process.env.MODEL_EMBEDDING_BASE_URL : process.env.MODEL_CHAT_BASE_URL;
  const apiKey = isEmbedding ? process.env.MODEL_EMBEDDING_API_KEY : process.env.MODEL_CHAT_API_KEY;
  const endpoint = isEmbedding ? "embeddings" : "chat/completions";
  const url = `${baseUrl.replace(/\/$/, "")}/${endpoint}`;
  const headers = {
    authorization: `Bearer ${isInvalidAuth ? "invalid-probe-key" : apiKey}`,
    "content-type": "application/json",
    "user-agent": "rag-smart-mall-model-probe/1.0",
    "x-rag-smart-mall-probe": job.type,
  };

  if (isInvalidBody) {
    return { url, headers, body: { probe: "invalid-body" } };
  }

  if (isEmbedding) {
    const baseText = `智能商城向量探针 ${job.sequence}：轻便、防水、适合通勤的背包。`;
    return {
      url,
      headers,
      body: {
        model: process.env.MODEL_EMBEDDING_NAME,
        input: job.type === "embeddingBatch"
          ? [baseText, `${baseText} 预算五百元以内。`, `${baseText} 优先考虑售后。`, `${baseText} 黑色。`]
          : baseText,
        dimensions: Number(process.env.MODEL_EMBEDDING_DIMENSIONS),
        encoding_format: "float",
      },
    };
  }

  return {
    url,
    headers,
    body: {
      model: process.env.MODEL_CHAT_NAME,
      messages: [
        { role: "system", content: "你是接口探针，只回答固定短句，不处理个人信息。" },
        { role: "user", content: `返回“探针正常 ${job.sequence}”，不要补充其他内容。` },
      ],
      stream: job.type === "stream",
      temperature: 0,
      max_tokens: 32,
    },
  };
}

async function consumeStream(job, ordinal, startedAt, start, response, headers) {
  if (!response.ok || !response.body) {
    const payload = await safeJson(response);
    return {
      ordinal,
      type: job.type,
      sequence: job.sequence,
      startedAt,
      outcome: "FAIL",
      httpStatus: response.status,
      durationMs: round(performance.now() - start),
      timeToFirstDataMs: null,
      dimensions: [],
      dimensionMatches: true,
      usage: sanitizeUsage(payload?.usage),
      headers,
      errorType: extractErrorType(payload),
    };
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let firstDataMs = null;
  let sawDone = false;
  let usage = null;
  const consumeLine = (line) => {
    if (!line.startsWith("data:")) return;
    const data = line.slice(5).trim();
    if (!data) return;
    if (firstDataMs === null) firstDataMs = round(performance.now() - start);
    if (data === "[DONE]") {
      sawDone = true;
      return;
    }
    try {
      const event = JSON.parse(data);
      usage = sanitizeUsage(event.usage) || usage;
    } catch {
      // Provider-specific non-JSON SSE fields are ignored; raw content is never stored.
    }
  };

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() || "";
    for (const line of lines) consumeLine(line);
  }
  buffer += decoder.decode();
  if (buffer) consumeLine(buffer);

  return {
    ordinal,
    type: job.type,
    sequence: job.sequence,
    startedAt,
    outcome: response.ok && firstDataMs !== null && sawDone ? "PASS" : "FAIL",
    httpStatus: response.status,
    durationMs: round(performance.now() - start),
    timeToFirstDataMs: firstDataMs,
    streamDoneMarker: sawDone,
    dimensions: [],
    dimensionMatches: true,
    usage,
    headers,
    errorType: null,
  };
}

async function safeJson(response) {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function extractDimensions(job, payload) {
  if (job.type !== "embedding" && job.type !== "embeddingBatch") return [];
  if (!Array.isArray(payload?.data)) return [];
  return payload.data
    .map((item) => Array.isArray(item?.embedding) ? item.embedding.length : null)
    .filter(Number.isInteger);
}

function validateConfiguration() {
  const errors = [];
  for (const name of ["MODEL_CHAT_BASE_URL", "MODEL_EMBEDDING_BASE_URL"]) {
    try {
      const url = new URL(process.env[name]);
      if (!["http:", "https:"].includes(url.protocol)) errors.push(`${name} must use HTTP(S)`);
    } catch {
      errors.push(`${name} must be a valid URL`);
    }
  }
  const dimensions = Number(process.env.MODEL_EMBEDDING_DIMENSIONS);
  if (!Number.isInteger(dimensions) || dimensions <= 0) {
    errors.push("MODEL_EMBEDDING_DIMENSIONS must be a positive integer");
  }
  return errors;
}

function sanitizeUsage(usage) {
  if (!usage || typeof usage !== "object") return null;
  return {
    promptTokens: numberOrNull(usage.prompt_tokens ?? usage.input_tokens),
    completionTokens: numberOrNull(usage.completion_tokens ?? usage.output_tokens),
    totalTokens: numberOrNull(usage.total_tokens),
  };
}

function collectHeaders(headers) {
  return Object.fromEntries(
    RATE_HEADERS
      .map((name) => [name, headers.get(name)])
      .filter(([, value]) => value !== null),
  );
}

function extractErrorType(payload) {
  return payload?.error?.type || payload?.error?.code || payload?.code || "HTTP_ERROR";
}

function buildSummary(runId, results, smoke) {
  const validResults = results.filter((result) => !result.type.startsWith("negative-"));
  const durations = validResults.map((result) => result.durationMs);
  const firstData = results
    .filter((result) => result.type === "stream" && result.timeToFirstDataMs !== null)
    .map((result) => result.timeToFirstDataMs);
  const dimensions = [...new Set(results.flatMap((result) => result.dimensions))].sort((a, b) => a - b);
  const usage = results.reduce((total, result) => {
    total.promptTokens += result.usage?.promptTokens || 0;
    total.completionTokens += result.usage?.completionTokens || 0;
    total.totalTokens += result.usage?.totalTokens || 0;
    return total;
  }, { promptTokens: 0, completionTokens: 0, totalTokens: 0 });
  const prices = {
    chatInput: optionalNumber("CHAT_INPUT_PRICE_PER_MILLION"),
    chatOutput: optionalNumber("CHAT_OUTPUT_PRICE_PER_MILLION"),
    embeddingInput: optionalNumber("EMBEDDING_INPUT_PRICE_PER_MILLION"),
  };

  return {
    runId,
    generatedAt: new Date().toISOString(),
    mode: smoke ? "smoke" : "full",
    total: results.length,
    passed: results.filter((result) => result.outcome === "PASS").length,
    failed: results.filter((result) => result.outcome === "FAIL").length,
    successRate: ratio(results.filter((result) => result.outcome === "PASS").length, results.length),
    validRequestSuccessRate: ratio(validResults.filter((result) => result.outcome === "PASS").length, validResults.length),
    latencyMs: { p50: percentile(durations, 50), p95: percentile(durations, 95) },
    streamFirstDataMs: { p50: percentile(firstData, 50), p95: percentile(firstData, 95) },
    embeddingDimensions: dimensions,
    expectedEmbeddingDimension: Number(process.env.MODEL_EMBEDDING_DIMENSIONS),
    statusCounts: countBy(results, (result) => String(result.httpStatus ?? result.errorType)),
    typeCounts: countBy(results, (result) => result.type),
    usage,
    estimatedCostCny: estimateCost(results, prices),
    observedHeaders: [...new Set(results.flatMap((result) => Object.keys(result.headers)))].sort(),
    contentStored: false,
  };
}

function estimateCost(results, prices) {
  if (Object.values(prices).some((value) => value === null)) return null;
  let value = 0;
  for (const result of results) {
    if (!result.usage) continue;
    const embedding = result.type.startsWith("embedding");
    if (embedding) {
      value += (result.usage.promptTokens || result.usage.totalTokens || 0) * prices.embeddingInput / 1_000_000;
    } else if (!result.type.startsWith("negative-")) {
      value += (result.usage.promptTokens || 0) * prices.chatInput / 1_000_000;
      value += (result.usage.completionTokens || 0) * prices.chatOutput / 1_000_000;
    }
  }
  return round(value, 6);
}

function countBy(values, keyFn) {
  return values.reduce((counts, value) => {
    const key = keyFn(value);
    counts[key] = (counts[key] || 0) + 1;
    return counts;
  }, {});
}

function percentile(values, value) {
  if (values.length === 0) return null;
  const sorted = [...values].sort((a, b) => a - b);
  const index = Math.max(0, Math.ceil((value / 100) * sorted.length) - 1);
  return sorted[index];
}

function ratio(numerator, denominator) {
  return denominator === 0 ? null : round(numerator / denominator, 4);
}

function positiveInt(name, fallback) {
  const value = Number.parseInt(process.env[name] || "", 10);
  return Number.isInteger(value) && value > 0 ? value : fallback;
}

function optionalNumber(name) {
  const raw = process.env[name]?.trim();
  if (!raw) return null;
  const value = Number(raw);
  return Number.isFinite(value) && value >= 0 ? value : null;
}

function numberOrNull(value) {
  return Number.isFinite(Number(value)) ? Number(value) : null;
}

function round(value, digits = 2) {
  const factor = 10 ** digits;
  return Math.round(value * factor) / factor;
}
