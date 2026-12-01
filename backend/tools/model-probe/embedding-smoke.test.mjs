// 引入 Node 原生测试入口。
import test from "node:test";
// 引入严格断言，用于核对协议和脱敏结果。
import assert from "node:assert/strict";
// 引入向量配置校验和探针函数，网络交互由测试模拟。
import { configuration, probe } from "./embedding-smoke.mjs";

// 准备只供测试使用的合成环境配置，保存在 env。
const env = { MODEL_EMBEDDING_BASE_URL: "https://provider.example/compatible-mode/v1",
  MODEL_EMBEDDING_API_KEY: "test-only-credential", MODEL_EMBEDDING_NAME: "text-embedding-v4",
  MODEL_EMBEDDING_DIMENSIONS: "2" };
// 准备通过校验的向量探针配置，保存在 config。
const config = configuration(env);
// 准备返回固定 HTTP 状态与 JSON 的模拟 fetch 函数，保存在 respond。
const respond = (status, body) => async () => new Response(JSON.stringify(body), { status });

// 验证向量探针不依赖聊天配置，并能按索引识别乱序批量结果；使用模拟响应，不调用真实模型。
test("works without Chat configuration and validates reordered batch associations", async () => {
  // 准备当前请求的受控结果或断言对象，保存在 result。
  const result = await probe(config, ["甲", "乙"], async (url, request) => {
    // 断言 url 与预期 "https://provider.example/compatible-mode/v1/embeddings" 相同。
    assert.equal(url, "https://provider.example/compatible-mode/v1/embeddings");
    // 准备已尝试解析的 JSON 响应或测试请求体，保存在 payload。
    const payload = JSON.parse(request.body);
    // 断言 payload.input 与预期 ["甲", "乙"] 相同。
    assert.deepEqual(payload.input, ["甲", "乙"]);
    // 断言 payload.dimensions 与预期 2 相同。
    assert.equal(payload.dimensions, 2);
    // 返回 new Response(JSON.stringify({ data: [ { index: 1, embedding: [0.1, 0.2] }, { index: 0, embedding: [0.3, 0.4] }] }))，供调用方判定协议结果或汇总统计。
    return new Response(JSON.stringify({ data: [
      { index: 1, embedding: [0.1, 0.2] }, { index: 0, embedding: [0.3, 0.4] }] }));
  });
  // 断言 result.outcome 与预期 "PASS" 相同。
  assert.equal(result.outcome, "PASS");
  // 断言 result.dimensions 与预期 [2, 2] 相同。
  assert.deepEqual(result.dimensions, [2, 2]);
  // 断言 !JSON.stringify(result).includes(env.MODEL_EMBEDDING_API_KEY) 成立，检查结果或脱敏约束。
  assert.ok(!JSON.stringify(result).includes(env.MODEL_EMBEDDING_API_KEY));
});

// 验证拒绝错误维度、索引、数字和全零向量；使用模拟响应，不调用真实模型。
test("rejects invalid dimensions, indices, numeric values and zero vectors", async () => {
  // 逐个处理 [[], [{ index: 0, embedding: [1] }], [{ index: "0", embedding: [1, 2] }], [{ index: 1, embedding: [1, 2] }], [{ index: 0, embedding: ["1", 2] }],… 中的 const data，分别检查结果。
  for (const data of [[], [{ index: 0, embedding: [1] }], [{ index: "0", embedding: [1, 2] }],
    [{ index: 1, embedding: [1, 2] }], [{ index: 0, embedding: ["1", 2] }],
    [{ index: 0, embedding: [0, 0] }], [{ index: 0, embedding: [1e100, 2] }]]) {
    // 准备当前请求的受控结果或断言对象，保存在 result。
    const result = await probe(config, "甲", respond(200, { data }));
    // 断言 result.errorCode 与预期 "EMBEDDING_PROTOCOL_MISMATCH" 相同。
    assert.equal(result.errorCode, "EMBEDDING_PROTOCOL_MISMATCH");
  }
  // 准备带重复索引响应的探针结果，保存在 duplicated。
  const duplicated = await probe(config, ["甲", "乙"], respond(200, { data: [
    { index: 0, embedding: [1, 2] }, { index: 0, embedding: [1, 2] }] }));
  // 断言 duplicated.outcome 与预期 "FAIL" 相同。
  assert.equal(duplicated.outcome, "FAIL");
});

// 验证额度错误能被识别，且不会重试或泄露供应商原始信息；使用模拟响应，不调用真实模型。
test("quota rejection is recognized without leaking provider content or retrying", async () => {
  // 准备模拟网络函数实际调用次数，保存在 calls。
  let calls = 0;
  // 准备当前请求的受控结果或断言对象，保存在 result。
  const result = await probe(config, "甲", async () => {
    // 更新当前处理状态：calls++。
    calls++;
    // 返回 new Response(JSON.stringify({ error: { code: "AllocationQuota.FreeTierOnly", message: "sensitive provider details" } }), { status: 400 })，供调用方判定协议结果或汇总统计。
    return new Response(JSON.stringify({ error: { code: "AllocationQuota.FreeTierOnly",
      message: "sensitive provider details" } }), { status: 400 });
  });
  // 断言 result.errorCode 与预期 "MODEL_QUOTA_EXHAUSTED" 相同。
  assert.equal(result.errorCode, "MODEL_QUOTA_EXHAUSTED");
  // 断言 result.outcome 与预期 "FAIL" 相同。
  assert.equal(result.outcome, "FAIL");
  // 断言 calls 与预期 1 相同。
  assert.equal(calls, 1);
  // 断言 !JSON.stringify(result).includes("sensitive") 成立，检查结果或脱敏约束。
  assert.ok(!JSON.stringify(result).includes("sensitive"));
});

// 验证传输失败和超时只暴露受控错误分类；使用模拟响应，不调用真实模型。
test("transport failures and timeouts do not expose the original exception", async () => {
  // 逐个处理 [["TimeoutError", "CLIENT_TIMEOUT"], ["Error", "TRANSPORT_ERROR"]] 中的 const [name, code]，分别检查结果。
  for (const [name, code] of [["TimeoutError", "CLIENT_TIMEOUT"], ["Error", "TRANSPORT_ERROR"]]) {
    // 准备当前请求的受控结果或断言对象，保存在 result。
    const result = await probe(config, "甲", async () => {
      // 准备仅供模拟异常名称与信息的测试对象，保存在 error。
      const error = new Error("sensitive transport details"); error.name = name; throw error;
    });
    // 断言 result.errorCode 与预期 code 相同。
    assert.equal(result.errorCode, code);
    // 断言 !JSON.stringify(result).includes("sensitive") 成立，检查结果或脱敏约束。
    assert.ok(!JSON.stringify(result).includes("sensitive"));
  }
});

// 验证只检查向量配置，并拒绝可能把凭据送往不安全目标的 URL；使用模拟响应，不调用真实模型。
test("validates only Embedding variables and refuses unsafe credential destinations", () => {
  // 逐个处理 ["http://provider.example", "https://user:secret@provider.example/v1", "https://provider.example/v1?key=secret", "https://provider.example/v1#sec… 中的 const url，分别检查结果。
  for (const url of ["http://provider.example", "https://user:secret@provider.example/v1",
    "https://provider.example/v1?key=secret", "https://provider.example/v1#secret"]) {
    // 要求错误配置被拒绝；后续匹配器继续检查错误内容是否符合约束。
    assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_BASE_URL: url }),
      (error) => !error.message.includes("secret"));
  }
  // 要求错误配置被拒绝；后续匹配器继续检查错误内容是否符合约束。
  assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_API_KEY: "" }), /API_KEY/);
  // 要求错误配置被拒绝；后续匹配器继续检查错误内容是否符合约束。
  assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_DIMENSIONS: "0" }), /DIMENSIONS/);
});
