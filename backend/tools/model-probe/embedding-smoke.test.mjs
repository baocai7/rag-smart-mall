import test from "node:test";
import assert from "node:assert/strict";
import { configuration, probe } from "./embedding-smoke.mjs";

const env = { MODEL_EMBEDDING_BASE_URL: "https://provider.example/compatible-mode/v1",
  MODEL_EMBEDDING_API_KEY: "test-only-credential", MODEL_EMBEDDING_NAME: "text-embedding-v4",
  MODEL_EMBEDDING_DIMENSIONS: "2" };
const config = configuration(env);
const respond = (status, body) => async () => new Response(JSON.stringify(body), { status });

test("works without Chat configuration and validates reordered batch associations", async () => {
  const result = await probe(config, ["甲", "乙"], async (url, request) => {
    assert.equal(url, "https://provider.example/compatible-mode/v1/embeddings");
    const payload = JSON.parse(request.body);
    assert.deepEqual(payload.input, ["甲", "乙"]);
    assert.equal(payload.dimensions, 2);
    return new Response(JSON.stringify({ data: [
      { index: 1, embedding: [0.1, 0.2] }, { index: 0, embedding: [0.3, 0.4] }] }));
  });
  assert.equal(result.outcome, "PASS");
  assert.deepEqual(result.dimensions, [2, 2]);
  assert.ok(!JSON.stringify(result).includes(env.MODEL_EMBEDDING_API_KEY));
});

test("rejects invalid dimensions, indices, numeric values and zero vectors", async () => {
  for (const data of [[], [{ index: 0, embedding: [1] }], [{ index: "0", embedding: [1, 2] }],
    [{ index: 1, embedding: [1, 2] }], [{ index: 0, embedding: ["1", 2] }],
    [{ index: 0, embedding: [0, 0] }], [{ index: 0, embedding: [1e100, 2] }]]) {
    const result = await probe(config, "甲", respond(200, { data }));
    assert.equal(result.errorCode, "EMBEDDING_PROTOCOL_MISMATCH");
  }
  const duplicated = await probe(config, ["甲", "乙"], respond(200, { data: [
    { index: 0, embedding: [1, 2] }, { index: 0, embedding: [1, 2] }] }));
  assert.equal(duplicated.outcome, "FAIL");
});

test("quota rejection is recognized without leaking provider content or retrying", async () => {
  let calls = 0;
  const result = await probe(config, "甲", async () => {
    calls++;
    return new Response(JSON.stringify({ error: { code: "AllocationQuota.FreeTierOnly",
      message: "sensitive provider details" } }), { status: 400 });
  });
  assert.equal(result.errorCode, "MODEL_QUOTA_EXHAUSTED");
  assert.equal(result.outcome, "FAIL");
  assert.equal(calls, 1);
  assert.ok(!JSON.stringify(result).includes("sensitive"));
});

test("transport failures and timeouts do not expose the original exception", async () => {
  for (const [name, code] of [["TimeoutError", "CLIENT_TIMEOUT"], ["Error", "TRANSPORT_ERROR"]]) {
    const result = await probe(config, "甲", async () => {
      const error = new Error("sensitive transport details"); error.name = name; throw error;
    });
    assert.equal(result.errorCode, code);
    assert.ok(!JSON.stringify(result).includes("sensitive"));
  }
});

test("validates only Embedding variables and refuses unsafe credential destinations", () => {
  for (const url of ["http://provider.example", "https://user:secret@provider.example/v1",
    "https://provider.example/v1?key=secret", "https://provider.example/v1#secret"]) {
    assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_BASE_URL: url }),
      (error) => !error.message.includes("secret"));
  }
  assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_API_KEY: "" }), /API_KEY/);
  assert.throws(() => configuration({ ...env, MODEL_EMBEDDING_DIMENSIONS: "0" }), /DIMENSIONS/);
});
