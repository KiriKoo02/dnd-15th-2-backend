"""인증용 공개 TXT만 질의하는 고정 HTTPS 재귀 DNS 확인기."""

import http.client
import json
import queue
import re
import ssl
import threading
import time
from urllib.parse import urlencode


PROVIDERS = {
    "cloudflare": ("cloudflare-dns.com", "/dns-query"),
    "google": ("dns.google", "/resolve"),
}
LIMIT = 16 * 1024


def remaining(deadline):
    seconds = deadline - time.monotonic()
    if seconds <= 0:
        raise TimeoutError()
    return seconds


def bounded(deadline, function, *args):
    # 소켓 timeout 하나로는 getaddrinfo와 응답을 조금씩 보내는 서버의 총 시간을 제한할 수 없다.
    # 후크 프로세스 종료를 기다리게 하지 않고, 기한이 지난 결과는 사용하지 않는다.
    result = queue.Queue(maxsize=1)

    def execute():
        try:
            result.put((True, function(*args)))
        except Exception as error:
            result.put((False, error))

    remaining(deadline)
    threading.Thread(target=execute, daemon=True).start()
    try:
        ok, data = result.get(timeout=remaining(deadline))
    except queue.Empty:
        raise TimeoutError() from None
    remaining(deadline)
    if not ok:
        raise data
    return data


def unique(pairs):
    data = {}
    for key, value in pairs:
        if key in data:
            raise ValueError()
        data[key] = value
    return data


def invalid(_):
    raise ValueError()


def check_record(record, name):
    if not isinstance(record, dict) or type(record.get("type")) is not int or record["type"] != 16:
        raise ValueError()
    owner = record.get("name")
    if not isinstance(owner, str) or not owner.isascii() or owner.removesuffix(".").lower() != name:
        raise ValueError()


def parse(body, name, value):
    if not isinstance(body, bytes) or len(body) > LIMIT:
        raise ValueError()
    try:
        data = json.loads(body.decode("utf-8"), object_pairs_hook=unique, parse_constant=invalid)
    except (ValueError, RecursionError):
        raise ValueError() from None
    if (not isinstance(data, dict) or type(data.get("Status")) is not int
            or data["Status"] not in (0, 3) or data.get("TC") is not False):
        raise ValueError()
    question = data.get("Question")
    if not isinstance(question, list) or len(question) != 1:
        raise ValueError()
    check_record(question[0], name)
    answers = data.get("Answer", [])
    if not isinstance(answers, list) or (answers and data["Status"] != 0):
        raise ValueError()
    # 음성 캐시의 SOA는 재시도할 수 있다. 위임·별칭을 따라가지 않는다.
    authority = data.get("Authority", [])
    if (not isinstance(authority, list) or (authority and answers)
            or any(not isinstance(rr, dict) or rr.get("type") != 6 for rr in authority)):
        raise ValueError()
    matched = False
    for record in answers:
        check_record(record, name)
        text = record.get("data")
        if not isinstance(text, str):
            raise ValueError()
        if text.startswith('"') and text.endswith('"') and len(text) >= 2:
            text = text[1:-1]
        if not text.isascii() or not text.isprintable() or '"' in text or "\\" in text:
            raise ValueError()
        if text == value:
            if matched:
                raise ValueError()
            matched = True
    return matched


def fetch(provider, name, deadline):
    if provider not in PROVIDERS or not re.fullmatch(r"_acme-challenge\.api\.[a-z0-9.-]+", name):
        raise ValueError()
    host, path = PROVIDERS[provider]
    # 검증값, 계정·작업 정보 및 Worker 서명은 재귀 DNS에 전달하지 않는다.
    path += "?" + urlencode({"name": name, "type": "TXT"})
    client = http.client.HTTPSConnection(host, port=443, timeout=remaining(deadline),
                                         context=ssl.create_default_context())
    try:
        client.request("GET", path, headers={"Accept": "application/dns-json", "User-Agent": "Qello-ACME/1"})
        if getattr(client, "sock", None) is not None:
            client.sock.settimeout(remaining(deadline))
        response = client.getresponse()
        if response.status != 200 or response.getheader("Content-Encoding") not in (None, "identity"):
            raise ValueError()
        if getattr(client, "sock", None) is not None:
            client.sock.settimeout(remaining(deadline))
        remaining(deadline)
        body = response.read(LIMIT + 1)
        if len(body) > LIMIT or getattr(response, "length", None) not in (0, None):
            raise ValueError()
        remaining(deadline)
        return body
    finally:
        client.close()


def query(provider, name, value, deadline):
    limit = min(deadline, time.monotonic() + 4)
    try:
        body = bounded(limit, fetch, provider, name, limit)
        matched = parse(body, name, value)
        remaining(limit)
        return matched
    except (ssl.SSLError, http.client.HTTPException):
        raise ValueError() from None
    except OSError:
        return False
