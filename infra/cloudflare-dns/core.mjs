const encoder = new TextEncoder();
const path = "/v1/challenge";
const id = /^[0-9a-f]{32}$/;
const hexKey = /^[0-9a-f]{64}$/;
const now = () => Math.floor(Date.now() / 1000);

function requireValid(condition) {
  if (!condition) throw new Error("invalid");
}

function bytes(hex) {
  return Uint8Array.from(hex.match(/../g), (pair) => parseInt(pair, 16));
}

async function completionDigest(job) {
  const input = JSON.stringify([job.zone, job.domain, job.job, job.value]);
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(input));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

function validMessage({ action, domain, value, job, ts, nonce }, env) {
  return (action === "present" || action === "verify" || action === "cleanup") &&
    typeof domain === "string" && domain === env.API_DOMAIN &&
    ("_acme-challenge." + domain).length <= 253 &&
    /^api\.(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/.test(domain) &&
    typeof value === "string" && /^[A-Za-z0-9_-]{43}$/.test(value) &&
    typeof job === "string" && id.test(job) &&
    typeof nonce === "string" && id.test(nonce) &&
    Number.isSafeInteger(ts) && Math.abs(now() - ts) <= 60;
}

async function authenticate(request, env) {
  const url = new URL(request.url);
  requireValid(request.method === "POST" && url.protocol === "https:" &&
    request.url === url.origin + path &&
    request.headers.get("content-type") === "application/json" &&
    !request.headers.has("content-encoding") && request.body);
  const signature = request.headers.get("x-qello-signature");
  requireValid(hexKey.test(signature) && typeof env.HOOK_KEY === "string" && hexKey.test(env.HOOK_KEY));

  // Content-Length가 없거나 실제 길이와 달라도 1 KiB 이상 버퍼링하지 않는다.
  const data = new Uint8Array(1024);
  let size = 0;
  for await (const part of request.body) {
    requireValid(size + part.length <= data.length);
    data.set(part, size);
    size += part.length;
  }
  const body = new TextDecoder("utf-8", { fatal: true, ignoreBOM: true }).decode(data.subarray(0, size));
  const { action, domain, value, job, ts, nonce } = JSON.parse(body);
  const message = { action, domain, value, job, ts, nonce };
  requireValid(validMessage(message, env) && size === body.length && body === JSON.stringify(message));
  const key = await crypto.subtle.importKey("raw", bytes(env.HOOK_KEY),
    { name: "HMAC", hash: "SHA-256" }, false, ["verify"]);
  requireValid(await crypto.subtle.verify("HMAC", key, bytes(signature),
    encoder.encode("POST\n" + path + "\n" + body)));
  return message;
}

export async function handle(request, env) {
  let status = 403;
  try {
    const message = await authenticate(request, env);
    status = 503;
    const result = await env.STATE.getByName(env.API_DOMAIN).process(message);
    if ([204, 403, 409, 503].includes(result)) status = result;
  } catch {
    // 서명, 요청 본문, DNS 공급자 오류를 반환하거나 기록하지 않는다.
  }
  return new Response(null, { status, headers: { "Cache-Control": "no-store" } });
}

const sameValue = (record, value) =>
  record.content === value || record.content === '"' + value + '"';

export class Challenge {
  constructor(storage, env, fetcher = (...args) => fetch(...args)) {
    this.storage = storage;
    this.env = env;
    this.fetcher = fetcher;
    this.busy = false;
  }

  async process(message) {
    if (!validMessage(message, this.env)) return 403;
    const acquired = !this.busy;
    if (acquired) this.busy = true;
    try {
      const { ZONE_ID, DNS_TOKEN } = this.env;
      requireValid(typeof ZONE_ID === "string" && id.test(ZONE_ID) &&
        typeof DNS_TOKEN === "string" && /^[A-Za-z0-9_-]+$/.test(DNS_TOKEN));
      const digest = message.action === "cleanup"
        ? await completionDigest({ ...message, zone: ZONE_ID }) : null;
      // 충돌로 거절한 요청도 난수를 소비한다. 한 대상의 DNS 작업만 진행한다.
      const job = await this.storage.transaction(async (tx) => {
        const time = now();
        const seen = ((await tx.get("nonces")) ?? []).filter((item) => item.expires > time);
        if (Math.abs(time - message.ts) > 60 || seen.length >= 256 ||
            seen.some((item) => item.nonce === message.nonce)) return null;
        seen.push({ nonce: message.nonce, expires: time + 122 });
        await tx.put("nonces", seen);
        if (!acquired) return null;
        const done = await tx.get("done:" + message.job);
        if (done) return done === digest ? { done: true } : null;
        const current = await tx.get("active");
        if (current) {
          return current.job === message.job && current.value === message.value &&
            current.zone === ZONE_ID && current.domain === message.domain ? current : null;
        }
        if (message.action !== "present") return null;
        const state = {
          job: message.job, value: message.value, zone: ZONE_ID, domain: message.domain,
          comment: "acme:" + crypto.randomUUID(), phase: "checking",
        };
        await tx.put("active", state);
        return state;
      });
      if (!job) return 409;
      if (job.done) return message.action === "cleanup" ? 204 : 409;
      return await this.reconcile(job, message.action);
    } catch {
      return 503;
    } finally {
      if (acquired) this.busy = false;
    }
  }

  async dns(job, method, suffix, body) {
    const endpoint = "https://api.cloudflare.com/client/v4/zones/" + job.zone + "/dns_records";
    const response = await this.fetcher(endpoint + suffix, {
      method, redirect: "manual", signal: AbortSignal.timeout(10000),
      headers: { Authorization: "Bearer " + this.env.DNS_TOKEN, "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    requireValid(response.ok && !response.redirected);
    const data = await response.json();
    requireValid(data.success === true && data.result != null);
    return data;
  }

  async save(state) {
    await this.storage.transaction((tx) => tx.put("active", state));
  }

  async finish(job) {
    // 종료된 작업의 재게시를 계속 차단한다. 원문은 제거하고 작업 ID와 해시만 만료 없이 보존한다.
    const digest = await completionDigest(job);
    await this.storage.transaction(async (tx) => {
      await tx.put("done:" + job.job, digest);
      await tx.delete("active");
    });
    return 204;
  }

  async reconcile(job, action) {
    // 검증은 게시 성공이 확정된 작업에만 허용한다. 응답이 유실된 생성 요청은 복구하지 않는다.
    if (action === "verify" && (job.phase !== "present" ||
        typeof job.id !== "string" || !id.test(job.id) ||
        typeof job.comment !== "string" ||
        !/^acme:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(job.comment))) {
      return 409;
    }
    // 생성 의도 기록 이전에는 외부 변경이 없으므로 조회 장애 중에도 잠금을 해제할 수 있다.
    if (job.phase === "checking" && action === "cleanup") return this.finish(job);
    const name = "_acme-challenge." + job.domain;
    const valid = (record) => typeof record.id === "string" && id.test(record.id) &&
      record.type === "TXT" && record.name === name &&
      (record.zone_id === undefined || record.zone_id === job.zone);
    const owned = (record) => valid(record) && record.comment === job.comment &&
      sameValue(record, job.value) && (!job.id || job.id === record.id);

    // 영역은 고정된 API 경로로 제한한다. 불완전한 조회는 부재의 증거로 쓰지 않는다.
    const { result, result_info: page } = await this.dns(job, "GET", "?type=TXT&name=" + name + "&per_page=100");
    requireValid(Array.isArray(result) && result.every(valid) && result.length <= 100 &&
      (page.total_pages === 1 || (page.total_pages === 0 && !result.length)) &&
      (page.page === undefined || page.page === 1) &&
      (page.count === undefined || page.count === result.length) &&
      (page.total_count === undefined || page.total_count === result.length));
    const matches = result.filter((r) =>
      r.id === job.id || r.comment === job.comment || sameValue(r, job.value));

    // 일회용 난수 외에는 작업 상태나 DNS 레코드를 변경하지 않는다.
    if (action === "verify") return matches.length === 1 && owned(matches[0]) ? 204 : 409;

    if (job.phase === "checking") {
      if (matches.length) return 409;
      // POST 전 의도와 무작위 표식을 먼저 저장한다. 응답 유실 후 재생성하지 않는다.
      await this.save({ ...job, phase: "creating" });
      const created = await this.dns(job, "POST", "", {
        type: "TXT", name, content: job.value, ttl: 60, comment: job.comment,
      });
      requireValid(owned(created.result));
      await this.save({ ...job, phase: "present", id: created.result.id });
      return 204;
    }

    if (job.phase === "deleting" && action === "cleanup" && !matches.length) return this.finish(job);
    if (matches.length !== 1 || !owned(matches[0])) return 409;
    const record = matches[0];
    if (action === "present") {
      if (job.phase === "deleting") return 409;
      await this.save({ ...job, phase: "present", id: record.id });
      return 204;
    }
    await this.save({ ...job, phase: "deleting", id: record.id });
    const deleted = await this.dns(job, "DELETE", "/" + record.id);
    requireValid(deleted.result.id === record.id);
    return this.finish(job);
  }
}
