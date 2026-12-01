// 把命令行入口路径转换为 URL，区分直接执行和模块导入。
import { pathToFileURL } from "node:url";

// 准备供应商表示免费额度或调用额度不足的已知错误码，保存在 QUOTA_CODES。
const QUOTA_CODES = new Set(["AllocationQuota.FreeTierOnly", "insufficient_quota"]);

// 只读取 Embedding 所需配置，检查目标 URL 与维度后组装向量接口地址。
export function configuration(env) {
  // 准备向量探针单独需要的环境变量，保存在 names。
  const names = ["MODEL_EMBEDDING_BASE_URL", "MODEL_EMBEDDING_API_KEY",
    "MODEL_EMBEDDING_NAME", "MODEL_EMBEDDING_DIMENSIONS"];
  // 准备尚未配置或仅为空白的必要环境变量，保存在 missing。
  const missing = names.filter((name) => !env[name]?.trim());
  // 当 missing.length 时进入下面的处理分支。
  if (missing.length) throw new Error(`Missing configuration: ${missing.join(", ")}`);
  // 准备当前模型端点的 URL 对象或请求地址，保存在 url。
  let url;
  // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
  try { url = new URL(env.MODEL_EMBEDDING_BASE_URL); }
  catch { throw new Error("Invalid MODEL_EMBEDDING_BASE_URL"); }
  // 准备URL 主机是否为允许使用明文 HTTP 的本机地址，保存在 loopback。
  const loopback = ["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  // 当 (url.protocol !== "https:" && !(url.protocol === "http:" && loopback)) || url.username || url.password || url.search || url.hash 时进入下面的处理分支。
  if ((url.protocol !== "https:" && !(url.protocol === "http:" && loopback))
      || url.username || url.password || url.search || url.hash) {
    // 拒绝当前不满足契约的输入，抛出 new Error("Embedding URL requires HTTPS or loopback HTTP without URL credentials")。
    throw new Error("Embedding URL requires HTTPS or loopback HTTP without URL credentials");
  }
  // 准备响应向量维度或配置中的目标维数，保存在 dimensions。
  const dimensions = Number(env.MODEL_EMBEDDING_DIMENSIONS);
  // 当 !Number.isInteger(dimensions) || dimensions < 1 || dimensions > 4096 时进入下面的处理分支。
  if (!Number.isInteger(dimensions) || dimensions < 1 || dimensions > 4096) {
    // 拒绝当前不满足契约的输入，抛出 new Error("MODEL_EMBEDDING_DIMENSIONS must be an integer from 1 to 4096")。
    throw new Error("MODEL_EMBEDDING_DIMENSIONS must be an integer from 1 to 4096");
  }
  // 准备去掉尾部分隔符后的基础地址，保存在 base。
  const base = url.toString().replace(/\/+$/, "");
  // 返回规范化的向量端点、运行时密钥引用、模型名称与目标维数，交给后续调用使用。
  return { endpoint: base.endsWith("/v1") ? `${base}/embeddings` : `${base}/v1/embeddings`,
    key: env.MODEL_EMBEDDING_API_KEY.trim(), model: env.MODEL_EMBEDDING_NAME.trim(), dimensions };
}

// 核对返回条数、索引唯一性、维度以及 float32 可表示的有限非零向量。
function validVectors(data, count, dimensions) {
  // 当 !Array.isArray(data) || data.length !== count 时进入下面的处理分支。
  if (!Array.isArray(data) || data.length !== count) return false;
  // 准备已出现的向量结果索引，用于拒绝重复关联，保存在 indices。
  const indices = new Set();
  // 返回本次向量协议检查的结果；条数、索引、维度或有限非零规则有任一项不满足即判不合格。
  return data.every((item) => {
    // 当 !Number.isInteger(item?.index) || item.index < 0 || item.index >= count || indices.has(item.index) || !Array.isArray(item.embedding) || item.embe… 时进入下面的处理分支。
    if (!Number.isInteger(item?.index) || item.index < 0 || item.index >= count
        || indices.has(item.index) || !Array.isArray(item.embedding)
        || item.embedding.length !== dimensions) return false;
    // 记录当前返回索引，后续遇到同一索引即判为重复关联。
    indices.add(item.index);
    // 返回本次向量协议检查的结果；条数、索引、维度或有限非零规则有任一项不满足即判不合格。
    return item.embedding.every((value) => typeof value === "number"
      && Number.isFinite(value) && Number.isFinite(Math.fround(value)))
      && item.embedding.some((value) => Math.fround(value) !== 0);
  });
}

// 执行一次带超时的向量探针，仅返回状态、耗时和协议诊断，不保存密钥或模型原文。
export async function probe(config, input, fetcher = fetch, timeoutMs = 10000) {
  // 准备用于计算向量探针耗时的起点，保存在 started。
  const started = performance.now();
  // 准备本次输入文本的条数，保存在 count。
  const count = Array.isArray(input) ? input.length : 1;
  // 准备当前请求的受控结果或断言对象，保存在 result。
  const result = { type: count === 1 ? "embedding" : "embeddingBatch", outcome: "FAIL",
    // HTTP 状态；没有收到响应时为空。
    httpStatus: null, durationMs: null, inputCount: count, dimensions: [], errorCode: null };
  // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
  try {
    // 准备模型接口返回的 HTTP 响应，保存在 response。
    const response = await fetcher(config.endpoint, { method: "POST",
      // 组成请求头，携带本次调用的 Bearer 认证和 JSON 内容类型。
      headers: { authorization: `Bearer ${config.key}`, "content-type": "application/json" },
      // 按当前任务协议组成的 JSON 请求体。
      body: JSON.stringify({ model: config.model, input, dimensions: config.dimensions,
        // 要求供应商返回浮点数组格式。
        encoding_format: "float" }), signal: AbortSignal.timeout(timeoutMs) });
    // 更新当前处理状态：result.httpStatus = response.status。
    result.httpStatus = response.status;
    // 准备已尝试解析的供应商 JSON 响应，保存在 body。
    let body;
    // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
    try { body = await response.json(); } catch { body = null; }
    // 当 !response.ok 时进入下面的处理分支。
    if (!response.ok) {
      // 更新当前处理状态：result.errorCode = QUOTA_CODES.has(body?.error?.code) || QUOTA_CODES.has(body?.code) ? "MODEL_QUOTA_EXHAUSTED" : "PROVIDER_REJECTED"。
      result.errorCode = QUOTA_CODES.has(body?.error?.code) || QUOTA_CODES.has(body?.code)
        ? "MODEL_QUOTA_EXHAUSTED" : "PROVIDER_REJECTED";
    } else {
      // 更新当前处理状态：result.dimensions = Array.isArray(body?.data) ? body.data.map((item) => Array.isArray(item?.embedding) ? item.embedding.length : null) : []。
      result.dimensions = Array.isArray(body?.data)
        ? body.data.map((item) => Array.isArray(item?.embedding) ? item.embedding.length : null) : [];
      // 保存 valid = validVectors(body?.data, count, config.dimensions)，供当前分支后续处理。
      const valid = validVectors(body?.data, count, config.dimensions);
      // 更新当前处理状态：result.outcome = valid ? "PASS" : "FAIL"。
      result.outcome = valid ? "PASS" : "FAIL";
      // 更新当前处理状态：result.errorCode = valid ? null : "EMBEDDING_PROTOCOL_MISMATCH"。
      result.errorCode = valid ? null : "EMBEDDING_PROTOCOL_MISMATCH";
    }
  } catch (error) {
    // 更新当前处理状态：result.errorCode = ["TimeoutError", "AbortError"].includes(error?.name) ? "CLIENT_TIMEOUT" : "TRANSPORT_ERROR"。
    result.errorCode = ["TimeoutError", "AbortError"].includes(error?.name)
      ? "CLIENT_TIMEOUT" : "TRANSPORT_ERROR";
  }
  // 更新当前处理状态：result.durationMs = Math.round((performance.now() - started) * 100) / 100。
  result.durationMs = Math.round((performance.now() - started) * 100) / 100;
  // 返回只含协议状态、耗时、维度和受控错误码的探针摘要。
  return result;
}

// 校验运行配置并按计划执行探针；汇总受控结果，任何失败都会反映到退出码。
export async function run(env = process.env) {
  // 准备通过校验的向量探针配置，保存在 config。
  let config;
  // 捕获当前网络、配置或解析异常，在对应分支转换为可判断的结果。
  try { config = configuration(env); }
  catch (error) { console.error(error.message); return 2; }
  // 准备单条和四条批量向量两种合成输入，保存在 inputs。
  const inputs = ["智能商城向量探针：轻便、防水、适合通勤的背包。",
    ["智能商城向量探针一", "智能商城向量探针二", "智能商城向量探针三", "智能商城向量探针四"]];
  // 准备当前运行是否至少有一个场景失败，保存在 failed。
  let failed = false;
  // 逐个处理 inputs 中的 const input，分别检查结果。
  for (const input of inputs) {
    // 准备当前请求的受控结果或断言对象，保存在 result。
    const result = await probe(config, input);
    // 输出探针进度、受控结果或报告路径，方便人工核对当前运行。
    console.log(JSON.stringify(result));
    // 只要任一探针失败，就保留整轮失败标志。
    failed ||= result.outcome !== "PASS";
    // A quota failure will not recover from more requests in this run.
    // 当 result.errorCode === "MODEL_QUOTA_EXHAUSTED" 时进入下面的处理分支。
    if (result.errorCode === "MODEL_QUOTA_EXHAUSTED") break;
  }
  // 向调用方返回配置错误或本轮通过情况对应的退出码。
  return failed ? 1 : 0;
}

// 当 process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href 时进入下面的处理分支。
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  // 设置进程退出码，向脚本调用方区分通过、请求失败和配置错误。
  process.exitCode = await run();
}
