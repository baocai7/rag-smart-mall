// 引入异步文件写入能力，按请求保存受控报告。
import { mkdir, writeFile, appendFile } from "node:fs/promises";
// 规范化报告输出路径。
import { resolve } from "node:path";

// 准备完整探针要求的聊天与向量环境变量名称，保存在 REQUIRED。
const REQUIRED = [
  "MODEL_CHAT_BASE_URL",
  "MODEL_CHAT_API_KEY",
  "MODEL_CHAT_NAME",
  "MODEL_EMBEDDING_BASE_URL",
  "MODEL_EMBEDDING_API_KEY",
  "MODEL_EMBEDDING_NAME",
  "MODEL_EMBEDDING_DIMENSIONS",
];

// 准备允许写入报告的限流与请求追踪响应头白名单，保存在 RATE_HEADERS。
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

// 准备去重后的命令行开关，保存在 args。
const args = new Set(process.argv.slice(2));
// 准备尚未配置或仅为空白的必要环境变量，保存在 missing。
const missing = REQUIRED.filter((name) => !process.env[name]?.trim());

// 当 args.has("--check") 时进入下面的处理分支。
if (args.has("--check")) {
  // 逐个处理 REQUIRED 中的 const name，分别检查结果。
  for (const name of REQUIRED) {
    // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
    console.log(`${name}=${process.env[name]?.trim() ? "SET" : "UNSET"}`);
  }
  // 设置进程退出码，向脚本调用方区分通过、请求失败和配置错误。
  process.exitCode = missing.length === 0 ? 0 : 2;
} else if (missing.length > 0) {
  // 输出缺失或非法配置的诊断，提示调用者修正输入。
  console.error(`Missing required environment variables: ${missing.join(", ")}`);
  // 设置进程退出码，向脚本调用方区分通过、请求失败和配置错误。
  process.exitCode = 2;
} else {
  // 配置完整时启动实际探针执行流程。
  await run();
}

// 校验运行配置并按计划执行探针；汇总受控结果，任何失败都会反映到退出码。
async function run() {
  // 准备配置格式错误列表，保存在 configurationErrors。
  const configurationErrors = validateConfiguration();
  // 当 configurationErrors.length > 0 时进入下面的处理分支。
  if (configurationErrors.length > 0) {
    // 输出缺失或非法配置的诊断，提示调用者修正输入。
    console.error(`Invalid configuration: ${configurationErrors.join(", ")}`);
    // 设置进程退出码，向脚本调用方区分通过、请求失败和配置错误。
    process.exitCode = 2;
    // 当前分支已处理完成，立即返回。
    return;
  }

  // 准备是否使用每种正常请求一次的烟雾模式，保存在 smoke。
  const smoke = process.env.PROBE_MODE === "smoke";
  // 准备本轮各类型任务的次数，完整模式合计一百次，保存在 plan。
  const plan = smoke
    ? { chat: 1, stream: 1, embedding: 1, embeddingBatch: 1, negative: 0 }
    : { chat: 20, stream: 30, embedding: 20, embeddingBatch: 20, negative: 10 };
  // 准备计划请求总数，保存在 expectedTotal。
  const expectedTotal = Object.values(plan).reduce((sum, value) => sum + value, 0);
  // 准备用于关联本轮结果文件的运行编号，保存在 runId。
  const runId = process.env.PROBE_RUN_ID || new Date().toISOString().replaceAll(/[:.]/g, "-");
  // 准备探针报告输出目录，保存在 outputDir。
  const outputDir = resolve(process.env.PROBE_OUTPUT_DIR || "tools/model-probe/results");
  // 准备逐请求 JSONL 文件路径，保存在 resultFile。
  const resultFile = resolve(outputDir, `probe-${runId}.jsonl`);
  // 准备本轮聚合 JSON 报告路径，保存在 summaryFile。
  const summaryFile = resolve(outputDir, `summary-${runId}.json`);
  // 准备当前运行已完成的请求结果，保存在 results。
  const results = [];

  // 创建报告输出目录，允许父目录已经存在。
  await mkdir(outputDir, { recursive: true });
  // 新建或初始化本轮 JSONL 结果文件，并将文件权限设为仅当前用户读写。
  await writeFile(resultFile, "", { mode: 0o600 });

  // 准备正常和反向场景组成的任务清单，保存在 jobs。
  const jobs = [
    ...makeJobs("chat", plan.chat),
    ...makeJobs("stream", plan.stream),
    ...makeJobs("embedding", plan.embedding),
    ...makeJobs("embeddingBatch", plan.embeddingBatch),
    ...makeNegativeJobs(plan.negative),
  ];

  // 当 jobs.length !== expectedTotal 时进入下面的处理分支。
  if (jobs.length !== expectedTotal) {
    // 拒绝当前不满足契约的输入，抛出 new Error(`Probe plan mismatch: expected ${expectedTotal}, got ${jobs.length}`)。
    throw new Error(`Probe plan mismatch: expected ${expectedTotal}, got ${jobs.length}`);
  }

  // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
  console.log(`Starting ${jobs.length} probes. Raw model content will not be stored.`);
  // 按下标遍历当前任务，逐条执行并保存结果。
  for (let index = 0; index < jobs.length; index += 1) {
    // 准备本轮即将执行的任务，保存在 job。
    const job = jobs[index];
    // 准备当前请求的受控结果或断言对象，保存在 result。
    const result = await execute(job, index + 1);
    // 保留当前请求结果，供整轮汇总成功率与耗时。
    results.push(result);
    // 追加一条请求摘要到 JSONL 文件，只记录受控元数据。
    await appendFile(resultFile, `${JSON.stringify(result)}\n`, { mode: 0o600 });
    // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
    console.log(`[${index + 1}/${jobs.length}] ${result.type} status=${result.httpStatus ?? result.outcome} durationMs=${result.durationMs}`);
  }

  // 准备本轮聚合统计报告，保存在 summary。
  const summary = buildSummary(runId, results, smoke);
  // 把聚合报告写入本轮 summary JSON 文件，使用仅当前用户读写的权限。
  await writeFile(summaryFile, `${JSON.stringify(summary, null, 2)}\n`, { mode: 0o600 });
  // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
  console.log(`Results: ${resultFile}`);
  // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
  console.log(`Summary: ${summaryFile}`);
  // 当 summary.failed > 0 时进入下面的处理分支。
  if (summary.failed > 0) process.exitCode = 1;
}

// 按类型和数量生成带顺序号的正常请求任务。
function makeJobs(type, count) {
  // 返回具有指定类型与连续序号的正常任务数组。
  return Array.from({ length: count }, (_, index) => ({ type, sequence: index + 1 }));
}

// 按配额生成无效认证、非法请求体和超时三类反向任务。
function makeNegativeJobs(count) {
  // 返回按当前下标分配的无效认证、非法请求体或超时任务。
  return Array.from({ length: count }, (_, index) => {
    // 当 index < 4 时进入下面的处理分支。
    if (index < 4) return { type: "negative-invalid-auth", sequence: index + 1 };
    // 当 index < 7 时进入下面的处理分支。
    if (index < 7) return { type: "negative-invalid-body", sequence: index - 3 };
    // 返回按当前下标分配的无效认证、非法请求体或超时任务。
    return { type: "negative-timeout", sequence: index - 6 };
  });
}

// 执行一个探针任务，区分正常与预期失败场景，并在结束后清除超时定时器。
async function execute(job, ordinal) {
  // 准备对外报告的 UTC 请求开始时间，保存在 startedAt。
  const startedAt = new Date().toISOString();
  // 准备用于计算请求耗时的单调时钟起点，保存在 start。
  const start = performance.now();
  // 准备可主动取消本次 HTTP 请求的控制器，保存在 controller。
  const controller = new AbortController();
  // 准备当前任务的客户端超时上限，保存在 timeoutMs。
  const timeoutMs = job.type === "negative-timeout"
    ? positiveInt("PROBE_ERROR_TIMEOUT_MS", 1)
    : positiveInt("PROBE_TIMEOUT_MS", 30000);
  // 准备达到上限后取消请求的定时器，保存在 timer。
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
  try {
    // 准备按任务类型组装的 URL、请求头和请求体，保存在 request。
    const request = buildRequest(job);
    // 准备模型接口返回的 HTTP 响应，保存在 response。
    const response = await fetch(request.url, {
      method: "POST",
      // 使用按任务场景组装的请求头，传给本次 HTTP 请求。
      headers: request.headers,
      // 按当前任务协议组成的 JSON 请求体。
      body: JSON.stringify(request.body),
      signal: controller.signal,
    });
    // 准备白名单内的响应头信息，保存在 headers。
    const headers = collectHeaders(response.headers);

    // 当 job.type === "stream" 时进入下面的处理分支。
    if (job.type === "stream") {
      // 返回当前任务的受控统计结果，正常和反向场景分别按各自预期判定通过。
      return await consumeStream(job, ordinal, startedAt, start, response, headers);
    }

    // 准备已尝试解析的 JSON 响应或测试请求体，保存在 payload。
    const payload = await safeJson(response);
    // 准备当前任务是否属于应正常成功的场景，保存在 validProbe。
    const validProbe = !job.type.startsWith("negative-");
    // 准备HTTP 状态是否符合无效认证或非法请求体的预期，保存在 expectedNegative。
    const expectedNegative = job.type === "negative-invalid-auth"
      ? [401, 403].includes(response.status)
      : job.type === "negative-invalid-body"
        ? [400, 422].includes(response.status)
        : false;
    // 准备响应向量维度或配置中的目标维数，保存在 dimensions。
    const dimensions = extractDimensions(job, payload);
    // 准备部署配置声明的向量维度，保存在 expectedDimension。
    const expectedDimension = Number(process.env.MODEL_EMBEDDING_DIMENSIONS);
    // 准备单条或批量向量任务要求的返回条数，保存在 expectedEmbeddingCount。
    const expectedEmbeddingCount = job.type === "embedding" ? 1 : job.type === "embeddingBatch" ? 4 : null;
    // 准备向量条数及每条维度是否都符合预期，保存在 dimensionMatches。
    const dimensionMatches = expectedEmbeddingCount === null
      || (dimensions.length === expectedEmbeddingCount
        && dimensions.every((value) => value === expectedDimension));
    // 准备根据场景类型计算的通过结论，保存在 ok。
    const ok = validProbe ? response.ok && dimensionMatches : expectedNegative;

    // 返回当前任务的受控统计结果，正常和反向场景分别按各自预期判定通过。
    return {
      // 整轮探针中的请求序号。
      ordinal,
      // 本次请求的任务类型。
      type: job.type,
      // 同类型任务内的序号。
      sequence: job.sequence,
      // 请求开始的 UTC 时间。
      startedAt,
      // 按当前场景规则计算的通过或失败结论。
      outcome: ok ? "PASS" : "FAIL",
      // HTTP 状态；没有收到响应时为空。
      httpStatus: response.status,
      // 从请求开始到处理结束的毫秒耗时。
      durationMs: round(performance.now() - start),
      // 流式请求的首个非空 data 行耗时。
      timeToFirstDataMs: null,
      // 只记录每条向量的长度，不保存向量内容。
      dimensions,
      // 向量响应是否满足条数和维度要求。
      dimensionMatches,
      // 仅保留允许的数字用量字段。
      usage: sanitizeUsage(payload?.usage),
      // 仅保留白名单响应头。
      headers,
      // 受控错误分类，不保存模型原文。
      errorType: response.ok || expectedNegative ? null : extractErrorType(payload),
    };
  } catch (error) {
    // 准备异常是否由请求取消造成，保存在 aborted。
    const aborted = error?.name === "AbortError";
    // 准备超时反向场景是否确实触发了取消，保存在 expectedTimeout。
    const expectedTimeout = job.type === "negative-timeout" && aborted;
    // 返回当前任务的受控统计结果，正常和反向场景分别按各自预期判定通过。
    return {
      // 整轮探针中的请求序号。
      ordinal,
      // 本次请求的任务类型。
      type: job.type,
      // 同类型任务内的序号。
      sequence: job.sequence,
      // 请求开始的 UTC 时间。
      startedAt,
      // 按当前场景规则计算的通过或失败结论。
      outcome: expectedTimeout ? "PASS" : "FAIL",
      // HTTP 状态；没有收到响应时为空。
      httpStatus: null,
      // 从请求开始到处理结束的毫秒耗时。
      durationMs: round(performance.now() - start),
      // 流式请求的首个非空 data 行耗时。
      timeToFirstDataMs: null,
      // 只记录每条向量的长度，不保存向量内容。
      dimensions: [],
      // 向量响应是否满足条数和维度要求。
      dimensionMatches: true,
      // 仅保留允许的数字用量字段。
      usage: null,
      // 未收到有效响应时不记录任何响应头。
      headers: {},
      // 受控错误分类，不保存模型原文。
      errorType: aborted ? "CLIENT_TIMEOUT" : error?.name || "REQUEST_ERROR",
    };
  } finally {
    // 请求结束后清除取消定时器，避免计时器继续占用运行循环。
    clearTimeout(timer);
  }
}

// 根据任务类型选择模型、接口和请求体，反向场景只替换对应的认证或输入。
function buildRequest(job) {
  // 准备当前任务是否调用向量接口，保存在 isEmbedding。
  const isEmbedding = job.type === "embedding" || job.type === "embeddingBatch";
  // 准备是否需要构造非法请求体，保存在 isInvalidBody。
  const isInvalidBody = job.type === "negative-invalid-body";
  // 准备是否需要构造无效认证头，保存在 isInvalidAuth。
  const isInvalidAuth = job.type === "negative-invalid-auth";
  // 准备按模型类型选择的接口基础地址，保存在 baseUrl。
  const baseUrl = isEmbedding ? process.env.MODEL_EMBEDDING_BASE_URL : process.env.MODEL_CHAT_BASE_URL;
  // 准备按模型类型选择的运行时密钥引用，不写入结果报告，保存在 apiKey。
  const apiKey = isEmbedding ? process.env.MODEL_EMBEDDING_API_KEY : process.env.MODEL_CHAT_API_KEY;
  // 准备按模型类型选择的接口路径，保存在 endpoint。
  const endpoint = isEmbedding ? "embeddings" : "chat/completions";
  // 准备当前模型端点的 URL 对象或请求地址，保存在 url。
  const url = `${baseUrl.replace(/\/$/, "")}/${endpoint}`;
  // 组装请求头：按场景选择真实运行时密钥或合成无效密钥，并标记探针类型。
  const headers = {
    authorization: `Bearer ${isInvalidAuth ? "invalid-probe-key" : apiKey}`,
    "content-type": "application/json",
    "user-agent": "rag-smart-mall-model-probe/1.0",
    "x-rag-smart-mall-probe": job.type,
  };

  // 当 isInvalidBody 时进入下面的处理分支。
  if (isInvalidBody) {
    // 返回适配当前任务类型的请求地址、认证头和 JSON 请求体。
    return { url, headers, body: { probe: "invalid-body" } };
  }

  // 当 isEmbedding 时进入下面的处理分支。
  if (isEmbedding) {
    // 准备用于验证接口的合成输入文本，保存在 baseText。
    const baseText = `智能商城向量探针 ${job.sequence}：轻便、防水、适合通勤的背包。`;
    // 返回适配当前任务类型的请求地址、认证头和 JSON 请求体。
    return {
      // 本次请求地址。
      url,
      // 仅保留白名单响应头。
      headers,
      // 按当前任务协议组成的 JSON 请求体。
      body: {
        // 部署配置指定的模型名称。
        model: process.env.MODEL_EMBEDDING_NAME,
        // 单条或批量的合成向量输入。
        input: job.type === "embeddingBatch"
          ? [baseText, `${baseText} 预算五百元以内。`, `${baseText} 优先考虑售后。`, `${baseText} 黑色。`]
          : baseText,
        // 只记录每条向量的长度，不保存向量内容。
        dimensions: Number(process.env.MODEL_EMBEDDING_DIMENSIONS),
        // 要求供应商返回浮点数组格式。
        encoding_format: "float",
      },
    };
  }

  // 返回适配当前任务类型的请求地址、认证头和 JSON 请求体。
  return {
    // 本次请求地址。
    url,
    // 仅保留白名单响应头。
    headers,
    // 按当前任务协议组成的 JSON 请求体。
    body: {
      // 部署配置指定的模型名称。
      model: process.env.MODEL_CHAT_NAME,
      // 聊天探针使用的固定角色和短文本。
      messages: [
        { role: "system", content: "你是接口探针，只回答固定短句，不处理个人信息。" },
        { role: "user", content: `返回“探针正常 ${job.sequence}”，不要补充其他内容。` },
      ],
      // 只有流式任务启用 SSE 返回。
      stream: job.type === "stream",
      // 设为零以降低短句探针输出变化。
      temperature: 0,
      // 限制聊天探针的最大输出长度。
      max_tokens: 32,
    },
  };
}

// 按 SSE 行读取流式响应，记录首数据耗时和 DONE 标记，仅提取用量。
async function consumeStream(job, ordinal, startedAt, start, response, headers) {
  // 当 !response.ok || !response.body 时进入下面的处理分支。
  if (!response.ok || !response.body) {
    // 准备已尝试解析的 JSON 响应或测试请求体，保存在 payload。
    const payload = await safeJson(response);
    // 返回流式协议结果：成功响应、实际 data 到达和 DONE 标记共同决定是否通过。
    return {
      // 整轮探针中的请求序号。
      ordinal,
      // 本次请求的任务类型。
      type: job.type,
      // 同类型任务内的序号。
      sequence: job.sequence,
      // 请求开始的 UTC 时间。
      startedAt,
      // 按当前场景规则计算的通过或失败结论。
      outcome: "FAIL",
      // HTTP 状态；没有收到响应时为空。
      httpStatus: response.status,
      // 从请求开始到处理结束的毫秒耗时。
      durationMs: round(performance.now() - start),
      // 流式请求的首个非空 data 行耗时。
      timeToFirstDataMs: null,
      // 只记录每条向量的长度，不保存向量内容。
      dimensions: [],
      // 向量响应是否满足条数和维度要求。
      dimensionMatches: true,
      // 仅保留允许的数字用量字段。
      usage: sanitizeUsage(payload?.usage),
      // 仅保留白名单响应头。
      headers,
      // 受控错误分类，不保存模型原文。
      errorType: extractErrorType(payload),
    };
  }

  // 准备流式响应的字节读取器，保存在 reader。
  const reader = response.body.getReader();
  // 准备增量 UTF-8 解码器，保存在 decoder。
  const decoder = new TextDecoder();
  // 准备尚未拼成完整 SSE 行的文本缓冲区，保存在 buffer。
  let buffer = "";
  // 准备首个非空 data 行到达时的耗时，保存在 firstDataMs。
  let firstDataMs = null;
  // 准备是否已经收到 SSE 的结束标记，保存在 sawDone。
  let sawDone = false;
  // 准备仅包含数值的 token 用量，保存在 usage。
  let usage = null;
  // 准备处理一个完整 SSE 行的回调，仅提取协议标记和用量，保存在 consumeLine。
  const consumeLine = (line) => {
    // 当 !line.startsWith("data:") 时进入下面的处理分支。
    if (!line.startsWith("data:")) return;
    // 准备SSE data 字段内容或本轮待校验的向量列表，保存在 data。
    const data = line.slice(5).trim();
    // 当 !data 时进入下面的处理分支。
    if (!data) return;
    // 当 firstDataMs === null 时进入下面的处理分支。
    if (firstDataMs === null) firstDataMs = round(performance.now() - start);
    // 当 data === "[DONE]" 时进入下面的处理分支。
    if (data === "[DONE]") {
      // 更新当前处理状态：sawDone = true。
      sawDone = true;
      // 当前分支已处理完成，立即返回。
      return;
    }
    // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
    try {
      // 准备成功解析的 SSE JSON 事件，保存在 event。
      const event = JSON.parse(data);
      // 更新当前处理状态：usage = sanitizeUsage(event.usage) || usage。
      usage = sanitizeUsage(event.usage) || usage;
    } catch {
      // Provider-specific non-JSON SSE fields are ignored; raw content is never stored.
    }
  };

  // 持续读取流式响应，直到读取器报告结束。
  while (true) {
    // 保存 { value, done } = await reader.read()，供当前分支后续处理。
    const { value, done } = await reader.read();
    // 当 done 时进入下面的处理分支。
    if (done) break;
    // 将当前解码文本追加到尚未消费的 SSE 缓冲区。
    buffer += decoder.decode(value, { stream: true });
    // 准备当前批字节解码后得到的行列表，保存在 lines。
    const lines = buffer.split(/\r?\n/);
    // 更新当前处理状态：buffer = lines.pop() || ""。
    buffer = lines.pop() || "";
    // 逐个处理 lines 中的 const line，分别检查结果。
    for (const line of lines) consumeLine(line);
  }
  // 将当前解码文本追加到尚未消费的 SSE 缓冲区。
  buffer += decoder.decode();
  // 当 buffer 时进入下面的处理分支。
  if (buffer) consumeLine(buffer);

  // 返回流式协议结果：成功响应、实际 data 到达和 DONE 标记共同决定是否通过。
  return {
    // 整轮探针中的请求序号。
    ordinal,
    // 本次请求的任务类型。
    type: job.type,
    // 同类型任务内的序号。
    sequence: job.sequence,
    // 请求开始的 UTC 时间。
    startedAt,
    // 按当前场景规则计算的通过或失败结论。
    outcome: response.ok && firstDataMs !== null && sawDone ? "PASS" : "FAIL",
    // HTTP 状态；没有收到响应时为空。
    httpStatus: response.status,
    // 从请求开始到处理结束的毫秒耗时。
    durationMs: round(performance.now() - start),
    // 流式请求的首个非空 data 行耗时。
    timeToFirstDataMs: firstDataMs,
    // 是否实际观察到 SSE 的 DONE 标记。
    streamDoneMarker: sawDone,
    // 只记录每条向量的长度，不保存向量内容。
    dimensions: [],
    // 向量响应是否满足条数和维度要求。
    dimensionMatches: true,
    // 仅保留允许的数字用量字段。
    usage,
    // 仅保留白名单响应头。
    headers,
    // 受控错误分类，不保存模型原文。
    errorType: null,
  };
}

// 读取响应文本并尝试解析 JSON，空响应或非 JSON 响应返回空值。
async function safeJson(response) {
  // 准备HTTP 响应文本，保存在 text。
  const text = await response.text();
  // 当 !text 时进入下面的处理分支。
  if (!text) return null;
  // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
  try {
    // 返回解析后的 JSON；没有响应内容或格式错误时返回空值。
    return JSON.parse(text);
  } catch {
    // 返回解析后的 JSON；没有响应内容或格式错误时返回空值。
    return null;
  }
}

// 只从向量任务的 data 数组提取有效维数，供协议检查使用。
function extractDimensions(job, payload) {
  // 当 job.type !== "embedding" && job.type !== "embeddingBatch" 时进入下面的处理分支。
  if (job.type !== "embedding" && job.type !== "embeddingBatch") return [];
  // 当 !Array.isArray(payload?.data) 时进入下面的处理分支。
  if (!Array.isArray(payload?.data)) return [];
  // 返回向量任务的维数列表；非向量任务或响应缺少 data 时返回空数组。
  return payload.data
    .map((item) => Array.isArray(item?.embedding) ? item.embedding.length : null)
    .filter(Number.isInteger);
}

// 检查聊天与向量 URL 协议以及正整数维度，返回配置问题列表。
function validateConfiguration() {
  // 准备运行配置的受控错误列表，保存在 errors。
  const errors = [];
  // 逐个处理 ["MODEL_CHAT_BASE_URL", "MODEL_EMBEDDING_BASE_URL"] 中的 const name，分别检查结果。
  for (const name of ["MODEL_CHAT_BASE_URL", "MODEL_EMBEDDING_BASE_URL"]) {
    // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
    try {
      // 准备当前模型端点的 URL 对象或请求地址，保存在 url。
      const url = new URL(process.env[name]);
      // 当 !["http:", "https:"].includes(url.protocol) 时进入下面的处理分支。
      if (!["http:", "https:"].includes(url.protocol)) errors.push(`${name} must use HTTP(S)`);
    } catch {
      // 更新当前处理状态：errors.push(`${name} must be a valid URL`)。
      errors.push(`${name} must be a valid URL`);
    }
  }
  // 准备响应向量维度或配置中的目标维数，保存在 dimensions。
  const dimensions = Number(process.env.MODEL_EMBEDDING_DIMENSIONS);
  // 当 !Number.isInteger(dimensions) || dimensions <= 0 时进入下面的处理分支。
  if (!Number.isInteger(dimensions) || dimensions <= 0) {
    // 更新当前处理状态：errors.push("MODEL_EMBEDDING_DIMENSIONS must be a positive integer")。
    errors.push("MODEL_EMBEDDING_DIMENSIONS must be a positive integer");
  }
  // 返回 URL 或向量维度配置的问题列表；空列表表示本工具的配置检查通过。
  return errors;
}

// 只保留模型用量中的输入、输出及总 token 数，并统一供应商字段差异。
function sanitizeUsage(usage) {
  // 当 !usage || typeof usage !== "object" 时进入下面的处理分支。
  if (!usage || typeof usage !== "object") return null;
  // 返回规范化的数字用量对象；没有可用用量对象时返回空值。
  return {
    // 统一不同供应商的输入 token 字段。
    promptTokens: numberOrNull(usage.prompt_tokens ?? usage.input_tokens),
    // 统一不同供应商的输出 token 字段。
    completionTokens: numberOrNull(usage.completion_tokens ?? usage.output_tokens),
    // 响应提供的总 token 数。
    totalTokens: numberOrNull(usage.total_tokens),
  };
}

// 只复制白名单中的限流和请求追踪响应头。
function collectHeaders(headers) {
  // 返回只含白名单中实际出现的响应头的对象。
  return Object.fromEntries(
    RATE_HEADERS
      .map((name) => [name, headers.get(name)])
      .filter(([, value]) => value !== null),
  );
}

// 依次读取供应商的错误类型或错误码，缺少时使用 HTTP_ERROR。
function extractErrorType(payload) {
  // 返回最具体的可用错误类型或错误码，缺失时回退为 HTTP_ERROR。
  return payload?.error?.type || payload?.error?.code || payload?.code || "HTTP_ERROR";
}

// 汇总成功率、延迟分位数、首数据耗时、维度、token 用量和可选费用估算。
function buildSummary(runId, results, smoke) {
  // 准备排除反向测试后的正常请求结果，保存在 validResults。
  const validResults = results.filter((result) => !result.type.startsWith("negative-"));
  // 准备正常请求耗时样本，保存在 durations。
  const durations = validResults.map((result) => result.durationMs);
  // 准备有效流式首数据耗时样本，保存在 firstData。
  const firstData = results
    .filter((result) => result.type === "stream" && result.timeToFirstDataMs !== null)
    .map((result) => result.timeToFirstDataMs);
  // 准备响应向量维度或配置中的目标维数，保存在 dimensions。
  const dimensions = [...new Set(results.flatMap((result) => result.dimensions))].sort((a, b) => a - b);
  // 准备仅包含数值的 token 用量，保存在 usage。
  const usage = results.reduce((total, result) => {
    // 更新当前处理状态：total.promptTokens += result.usage?.promptTokens || 0。
    total.promptTokens += result.usage?.promptTokens || 0;
    // 更新当前处理状态：total.completionTokens += result.usage?.completionTokens || 0。
    total.completionTokens += result.usage?.completionTokens || 0;
    // 更新当前处理状态：total.totalTokens += result.usage?.totalTokens || 0。
    total.totalTokens += result.usage?.totalTokens || 0;
    // 返回当前 token 累加对象，供 reduce 继续汇总下一条结果。
    return total;
  }, { promptTokens: 0, completionTokens: 0, totalTokens: 0 });
  // 准备按百万 token 配置的可选价格，保存在 prices。
  const prices = {
    // 聊天输入每百万 token 价格。
    chatInput: optionalNumber("CHAT_INPUT_PRICE_PER_MILLION"),
    // 聊天输出每百万 token 价格。
    chatOutput: optionalNumber("CHAT_OUTPUT_PRICE_PER_MILLION"),
    // 向量输入每百万 token 价格。
    embeddingInput: optionalNumber("EMBEDDING_INPUT_PRICE_PER_MILLION"),
  };

  // 返回整轮成功率、延迟分位数、流式首数据、维度、token 和可选费用汇总。
  return {
    // 本次探针的关联编号。
    runId,
    // 统计报告生成的 UTC 时间。
    generatedAt: new Date().toISOString(),
    // 烟雾模式或完整模式。
    mode: smoke ? "smoke" : "full",
    // 全部请求数量。
    total: results.length,
    // 通过预期场景规则的请求数量。
    passed: results.filter((result) => result.outcome === "PASS").length,
    // 未通过预期场景规则的请求数量。
    failed: results.filter((result) => result.outcome === "FAIL").length,
    // 包含反向场景的整体通过比例。
    successRate: ratio(results.filter((result) => result.outcome === "PASS").length, results.length),
    // 只在正常请求中计算的成功比例。
    validRequestSuccessRate: ratio(validResults.filter((result) => result.outcome === "PASS").length, validResults.length),
    // 正常请求耗时的 P50 与 P95。
    latencyMs: { p50: percentile(durations, 50), p95: percentile(durations, 95) },
    // 有效流式首数据耗时的 P50 与 P95。
    streamFirstDataMs: { p50: percentile(firstData, 50), p95: percentile(firstData, 95) },
    // 本轮出现过的去重向量维度。
    embeddingDimensions: dimensions,
    // 配置声明的目标维度。
    expectedEmbeddingDimension: Number(process.env.MODEL_EMBEDDING_DIMENSIONS),
    // 按 HTTP 状态或错误分类计数。
    statusCounts: countBy(results, (result) => String(result.httpStatus ?? result.errorType)),
    // 按任务类型计数。
    typeCounts: countBy(results, (result) => result.type),
    // 仅保留允许的数字用量字段。
    usage,
    // 价格齐全时估算的人民币费用。
    estimatedCostCny: estimateCost(results, prices),
    // 本轮实际观察到的白名单头名称。
    observedHeaders: [...new Set(results.flatMap((result) => Object.keys(result.headers)))].sort(),
    // 固定标记不保存模型原始回答。
    contentStored: false,
  };
}

// 价格全部可用时按不同模型的 token 用量估算费用，缺少价格则不估算。
function estimateCost(results, prices) {
  // 当 Object.values(prices).some((value) => value === null) 时进入下面的处理分支。
  if (Object.values(prices).some((value) => value === null)) return null;
  // 准备当前累计费用、配置数值或分位目标，保存在 value。
  let value = 0;
  // 逐个处理 results 中的 const result，分别检查结果。
  for (const result of results) {
    // 当 !result.usage 时进入下面的处理分支。
    if (!result.usage) continue;
    // 准备当前结果是否属于向量调用，保存在 embedding。
    const embedding = result.type.startsWith("embedding");
    // 当 embedding 时进入下面的处理分支。
    if (embedding) {
      // 更新当前处理状态：value += (result.usage.promptTokens || result.usage.totalTokens || 0) * prices.embeddingInput / 1_000_000。
      value += (result.usage.promptTokens || result.usage.totalTokens || 0) * prices.embeddingInput / 1_000_000;
    } else if (!result.type.startsWith("negative-")) {
      // 更新当前处理状态：value += (result.usage.promptTokens || 0) * prices.chatInput / 1_000_000。
      value += (result.usage.promptTokens || 0) * prices.chatInput / 1_000_000;
      // 更新当前处理状态：value += (result.usage.completionTokens || 0) * prices.chatOutput / 1_000_000。
      value += (result.usage.completionTokens || 0) * prices.chatOutput / 1_000_000;
    }
  }
  // 价格齐全时返回保留六位小数的估算费用；缺少任一价格则返回空值。
  return round(value, 6);
}

// 按给定取键函数统计每种状态或任务类型出现的次数。
function countBy(values, keyFn) {
  // 返回按取键函数分组后的数量对象。
  return values.reduce((counts, value) => {
    // 准备当前统计记录的分组键，保存在 key。
    const key = keyFn(value);
    // 累加当前分组的出现次数。
    counts[key] = (counts[key] || 0) + 1;
    // 返回按取键函数分组后的数量对象。
    return counts;
  }, {});
}

// 对样本排序，使用向上取整的最近秩方法取得指定分位数。
function percentile(values, value) {
  // 当 values.length === 0 时进入下面的处理分支。
  if (values.length === 0) return null;
  // 准备按升序排列的有效数值样本，保存在 sorted。
  const sorted = [...values].sort((a, b) => a - b);
  // 准备当前任务下标或最近秩的样本位置，保存在 index。
  const index = Math.max(0, Math.ceil((value / 100) * sorted.length) - 1);
  // 返回最近秩法选定的样本；没有样本时不产生分位数。
  return sorted[index];
}

// 在分母非零时计算比例并保留四位小数，零分母返回空值。
function ratio(numerator, denominator) {
  // 返回四位小数的比例；分母为零时返回空值。
  return denominator === 0 ? null : round(numerator / denominator, 4);
}

// 读取可选正整数配置，无效或缺失时使用指定默认值。
function positiveInt(name, fallback) {
  // 准备当前累计费用、配置数值或分位目标，保存在 value。
  const value = Number.parseInt(process.env[name] || "", 10);
  // 返回配置中的有效正整数，否则使用调用方指定的默认值。
  return Number.isInteger(value) && value > 0 ? value : fallback;
}

// 读取可选非负价格，缺失或不是有限数时返回空值。
function optionalNumber(name) {
  // 准备尚未转换的可选配置文本，保存在 raw。
  const raw = process.env[name]?.trim();
  // 当 !raw 时进入下面的处理分支。
  if (!raw) return null;
  // 准备当前累计费用、配置数值或分位目标，保存在 value。
  const value = Number(raw);
  // 返回有效非负价格；缺失、非有限数或负数时返回空值。
  return Number.isFinite(value) && value >= 0 ? value : null;
}

// 将可转换为有限数的用量值规范为数字，其余值返回空值。
function numberOrNull(value) {
  // 返回可转换的有限数字；转换后非有限则返回空值。
  return Number.isFinite(Number(value)) ? Number(value) : null;
}

// 按指定小数位数缩放、四舍五入后还原数值。
function round(value, digits = 2) {
  // 准备将小数位转换为整数运算的缩放倍数，保存在 factor。
  const factor = 10 ** digits;
  // 返回按指定小数位四舍五入后的数值。
  return Math.round(value * factor) / factor;
}
