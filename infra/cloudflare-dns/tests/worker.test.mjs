// Created at: 2026-12-29T22:24:40+09:00
// Source scenario: TEST-PLAN-GH-472-DNS-UNIT-001, TEST-PLAN-GH-472-DNS-INT-001, INT-002
import assert from "node:assert/strict";
import { createHash, createHmac, randomBytes } from "node:crypto";
import test from "node:test";

globalThis.fetch = () => { throw new Error("external fetch forbidden"); };
const { handle, Challenge } = await import("../core.mjs");
const domain = "api.sample.test";
const name = "_acme-challenge." + domain;
const path = "/v1/challenge";
const hex = () => randomBytes(16).toString("hex");

function message(fields = {}) {
  return {
    action: "present", domain, value: randomBytes(32).toString("base64url"),
    job: hex(), ts: Math.floor(Date.now() / 1000), nonce: hex(), ...fields,
  };
}

// Serialize KV transactions, but deliberately leave external DNS requests outside the mutex.
function storage() {
  let entries = new Map();
  let tail = Promise.resolve();
  return {
    read: () => structuredClone(entries),
    transaction(task) {
      const result = tail.then(async () => {
        const copy = structuredClone(entries);
        const outcome = await task({
          get: async k => structuredClone(copy.get(k)),
          put: async (k, v) => { copy.set(k, structuredClone(v)); },
          delete: async k => copy.delete(k),
        });
        entries = copy;
        return outcome;
      });
      tail = result.catch(() => {});
      return result;
    },
  };
}

function sandbox() {
  const env = { API_DOMAIN: domain, ZONE_ID: hex(), DNS_TOKEN: hex(), HOOK_KEY: hex() + hex() };
  const records = [];
  const calls = [];
  const fault = {};
  const directory = "/client/v4/zones/" + env.ZONE_ID + "/dns_records";
  const errors = [];
  async function dns(url, init) {
    const target = new URL(url);
    const method = init.method || "GET";
    calls.push(method);
    try {
      assert.equal(target.origin, "https://api.cloudflare.com");
      assert.equal(new Headers(init.headers).get("authorization"), "Bearer " + env.DNS_TOKEN);
      assert.ok(["manual", "error"].includes(init.redirect));
      if (fault.status) return Response.json({success: false}, {status: fault.status});
      if (method === "DELETE") {
        const index = records.findIndex(row => target.pathname === directory + "/" + row.id);
        assert.ok(index >= 0);
        const [row] = records.splice(index, 1);
        if (fault.deleteLost) return Response.error();
        return Response.json({success: true, result: {id: row.id}});
      }
      assert.equal(target.pathname, directory);
      if (method === "GET") {
        assert.equal(target.searchParams.get("name"), name);
        assert.equal(target.searchParams.get("type"), "TXT");
        return Response.json({success: true, result: records, result_info: {total_pages: fault.pages ?? 1, ...fault.page}});
      }
      assert.equal(method, "POST");
      const row = JSON.parse(init.body);
      assert.equal(row.type, "TXT");
      assert.equal(row.name, name);
      assert.ok(row.comment);
      if (fault.wait) {
        fault.arrived();
        await fault.wait;
      }
      const created = {...row, zone_id: env.ZONE_ID, id: hex()};
      records.push(created);
      if (!fault.lost) return Response.json({success: true, result: created});
      fault.lost = false;
    } catch (error) {
      errors.push(error);
      throw error;
    }
    throw new Error("response unavailable");
  }
  const durable = storage();
  let state = new Challenge(durable, env, dns);
  const restart = () => { state = new Challenge(durable, env, dns); };
  env.STATE = {getByName(key) { assert.equal(key, domain); return state; }};
  async function send(input, options = {}) {
    const body = typeof input === "string" ? input : JSON.stringify(input);
    const signature = createHmac("sha256", Buffer.from(env.HOOK_KEY, "hex"))
      .update("POST\n" + path + "\n" + body).digest("hex");
    const request = new Request("https://hook.example.test" + (options.path ?? path), {
      method: options.method ?? "POST", body,
      headers: {"Content-Type": options.type ?? "application/json",
        "X-Qello-Signature": options.signature ?? signature},
    });
    const response = await handle(request, env);
    if (errors.length) throw errors[0];
    const output = await response.text();
    for (const value of [env.HOOK_KEY, env.DNS_TOKEN, signature, input.value, input.job]) {
      if (value) assert.ok(!output.includes(value), "sensitive response");
    }
    return response.status;
  }
  return {send, calls, records, fault, restart, read: durable.read, zone: env.ZONE_ID};
}

const retry = request => ({...request, nonce: hex()});
const cleanup = request => ({...retry(request), action: "cleanup"});
const denied = status => assert.ok(status >= 400, "expected refusal, got " + status);

test("UNIT-001 rejects noncanonical, unsigned, stale or out-of-scope requests before DNS", async () => {
  const {send, calls} = sandbox();
  const base = message();
  for (const options of [{method: "PUT"}, {path: path + "?debug=1"}, {path: "/other"},
    {type: "text/plain"}, {signature: ""}, {signature: hex() + hex()}]) {
    denied(await send(base, options));
  }
  for (const fields of [{action: "delete"}, {domain: "other.example.test"}, {zone: hex()},
    {value: "x".repeat(42)}, {value: "/".repeat(43)}, {ts: base.ts - 61}, {ts: base.ts + 120},
    {ts: String(base.ts)}, {nonce: "Z".repeat(32)}, {job: "bad"}]) {
    denied(await send(message(fields)));
  }
  const canonical = JSON.stringify(base);
  for (const body of ["{}", "{", " ".repeat(1025), canonical + " ",
    '{"action":"present",' + canonical.slice(1), JSON.stringify({...base}, Object.keys(base).reverse())]) {
    denied(await send(body));
  }
  assert.deepEqual(calls, []);
});

test("INT-001 only one concurrent job can publish and a consumed nonce cannot be reused", async () => {
  const {send, calls, records} = sandbox();
  const job = message();
  const statuses = await Promise.all([send(job), send(job)]);
  assert.equal(statuses.filter(status => status === 204).length, 1);
  assert.equal(calls.filter(method => method === "POST").length, 1);
  const before = calls.length;
  denied(await send(job));
  denied(await send(message()));
  denied(await send(cleanup(message())));
  assert.equal(calls.length, before);
  assert.equal(records.length, 1);
  assert.equal(await send(cleanup(job)), 204);
  denied(await send(job));
  assert.equal(records.length, 0);
});

test("INT-002 lost create response is reconciled without duplicating or deleting another TXT", async () => {
  const {send, calls, records, fault, restart} = sandbox();
  const job = message();
  const foreign = {name, type: "TXT", content: message().value, id: hex(), comment: "unrelated"};
  records.push(foreign);
  fault.lost = true;
  denied(await send(job));
  assert.equal(records.length, 2);
  restart();
  records[1].content = JSON.stringify(job.value);
  assert.equal(await send(retry(job)), 204);
  assert.equal(calls.filter(method => method === "POST").length, 1);
  fault.deleteLost = true;
  denied(await send(cleanup(job)));
  restart();
  assert.equal(await send(cleanup(job)), 204);
  assert.equal(await send(cleanup(job)), 204);
  assert.equal(calls.filter(method => method === "DELETE").length, 1);
  assert.deepEqual(records, [foreign]);
});

test("INT-002 foreign same-value records, ambiguous pages and upstream failures block creation", async () => {
  for (const scenario of ["foreign", "pages", 302, 403, 429]) {
    const {send, records, calls, fault} = sandbox();
    const job = message();
    if (scenario === "foreign") records.push({name, type: "TXT", content: job.value, id: hex(), comment: "other"});
    else if (scenario === "pages") fault.pages = 2;
    else fault.status = scenario;
    const before = structuredClone(records);
    denied(await send(job));
    assert.deepEqual(records, before);
    assert.deepEqual(calls, ["GET"]);
  }
});

test("INT-002 cleanup rechecks each ownership field immediately before deletion", async () => {
  for (const change of [{zone_id: hex()}, {id: hex()}, {name: "other.example.test"},
    {type: "A"}, {content: message().value}, {comment: "changed"}]) {
    const {send, calls, records} = sandbox();
    const job = message();
    assert.equal(await send(job), 204);
    Object.assign(records[0], change);
    denied(await send(cleanup(job)));
    assert.ok(!calls.includes("DELETE"));
    assert.equal(records.length, 1);
  }
});

test("INT-001 a separate job cannot enter during an outstanding DNS write", {timeout: 3000}, async () => {
  const {send, calls, fault} = sandbox();
  let release;
  fault.wait = new Promise(resolve => { release = resolve; });
  const writing = new Promise(resolve => { fault.arrived = resolve; });
  const first = send(message());
  await writing;
  try {
    denied(await send(message()));
    assert.deepEqual(calls, ["GET", "POST"]);
  } finally {
    release();
  }
  assert.equal(await first, 204);
});

test("INT-002 completed jobs retain a digest and never the raw TXT value", async () => {
  const {send, read, zone, calls, restart} = sandbox();
  const job = message();
  assert.equal(await send(job), 204);
  assert.equal(await send(cleanup(job)), 204);
  const saved = read();
  assert.ok(!saved.has("active"));
  assert.ok(!JSON.stringify([...saved]).includes(job.value));
  const digest = createHash("sha256").update(JSON.stringify([zone, domain, job.job, job.value])).digest("hex");
  assert.ok(saved.get("done:" + job.job) === digest);
  restart();
  const count = calls.length;
  assert.equal(await send(cleanup(job)), 204);
  denied(await send({...cleanup(job), value: message().value}));
  denied(await send(retry(job)));
  assert.equal(calls.length, count);
});

test("INT-002 cleanup after failed initial lookup does not require DNS write access", async () => {
  const {send, calls, fault} = sandbox();
  fault.status = 403;
  const job = message();
  denied(await send(job));
  assert.equal(await send(cleanup(job)), 204);
  assert.deepEqual(calls, ["GET"]);
  delete fault.status;
  assert.equal(await send(message()), 204);
});

// Source scenario: TEST-PLAN-GH-476-DOH-INT-001 (added 2026-12-29T23:46:34+09:00)
const verify = job => ({...retry(job), action: "verify"});

test("GH476 verify consumes a signed nonce and only reads an active job's TXT", async () => {
  const {send, calls, records, restart, read} = sandbox();
  const job = message();
  denied(await send(verify(job)));
  assert.deepEqual(calls, []);
  assert.equal(await send(job), 204);
  const active = read().get("active");
  const before = structuredClone(records);
  restart();
  const request = verify(job);
  denied(await send(request, {signature: hex() + hex()}));
  denied(await send({...verify(job), job: hex()}));
  denied(await send({...verify(job), value: message().value}));
  assert.equal(await send(request), 204);
  denied(await send(request));
  assert.deepEqual(calls, ["GET", "POST", "GET"]);
  assert.deepEqual(records, before);
  assert.deepEqual(read().get("active"), active);
  assert.equal(await send(cleanup(job)), 204);
  const count = calls.length;
  denied(await send(verify(job)));
  assert.equal(calls.length, count);
});

test("GH476 verify cannot adopt a TXT while creation is pending or its response is lost", {timeout: 3000}, async () => {
  const {send, calls, fault, read} = sandbox();
  let release;
  fault.lost = true;
  fault.wait = new Promise(resolve => { release = resolve; });
  const writing = new Promise(resolve => { fault.arrived = resolve; });
  const job = message();
  const pending = send(job);
  await writing;
  const creating = read().get("active");
  try {
    denied(await send(verify(job)));
  } finally {
    release();
  }
  denied(await pending);
  denied(await send(verify(job)));
  assert.deepEqual(calls, ["GET", "POST"]);
  assert.deepEqual(read().get("active"), creating);
});

test("GH476 verify rejects missing, ambiguous or changed ownership without repair", async () => {
  const {send, records, calls, read, fault} = sandbox();
  const job = message();
  assert.equal(await send(job), 204);
  const original = records[0];
  const active = read().get("active");
  const start = calls.length;
  for (const change of [{id: hex()}, {zone_id: hex()}, {type: "A"}, {name: "other.example.test"},
    {content: message().value}, {comment: "other"}]) {
    records[0] = {...original, ...change};
    denied(await send(verify(job)));
  }
  records.length = 0;
  denied(await send(verify(job)));
  records.push(original, {...original, id: hex()});
  denied(await send(verify(job)));
  records.pop();
  for (const page of [{total_pages: 2}, {total_pages: 0}, {count: 0}, {page: 2}, {total_count: 2}]) {
    fault.page = page;
    denied(await send(verify(job)));
  }
  delete fault.page;
  assert.equal(await send(verify(job)), 204);
  assert.ok(calls.slice(start).every(method => method === "GET"));
  assert.deepEqual(read().get("active"), active);
});
