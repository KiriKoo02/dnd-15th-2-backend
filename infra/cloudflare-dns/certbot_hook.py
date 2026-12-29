#!/usr/bin/env python3
"""Certbot DNS-01 수동 인증과 소유한 TXT만 정리하는 후크."""

import fcntl
import hashlib
import hmac
import http.client
import importlib.util
import json
import os
from pathlib import Path
import re
import secrets
import ssl
import stat
import subprocess
import sys
import tempfile
import time
from urllib.parse import urlsplit


# Python -I에서는 실행 디렉터리를 모듈 검색 경로에 추가하지 않는다.
_spec = importlib.util.spec_from_file_location("qello_doh", Path(__file__).resolve().with_name("doh.py"))
doh = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(doh)


CONFIG = Path("/etc/qello-cert")
PENDING = Path("/var/lib/qello-cert/dns.pending")
PATH = "/v1/challenge"
POLLS = 24
LABEL = r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"


def hostname(name):
    return len(name) <= 253 and re.fullmatch(LABEL + r"(?:\." + LABEL + ")+", name)


def read_config(name):
    path = CONFIG / name
    for item in (CONFIG, path):
        info = item.lstat()
        if info.st_uid or info.st_gid or info.st_mode & 0o077:
            raise PermissionError()
    if not CONFIG.is_dir() or CONFIG.is_symlink() or not stat.S_ISREG(info.st_mode) or info.st_nlink != 1:
        raise PermissionError()
    return path.read_text(encoding="ascii").removesuffix("\n")


def propagation_mode():
    try:
        (CONFIG / "propagation-mode").lstat()
    except FileNotFoundError:
        return "direct"
    mode = read_config("propagation-mode")
    if mode not in ("direct", "doh"):
        raise ValueError()
    return mode


def post(endpoint, body, signature):
    # 중계 대상 외에는 서명 본문을 보내지 않는다. 리디렉션과 환경 프록시를 사용하지 않는다.
    client = http.client.HTTPSConnection(urlsplit(endpoint).hostname, timeout=10)
    try:
        client.request("POST", PATH, body, {"Content-Type": "application/json",
                                            "X-Qello-Signature": signature})
        return client.getresponse().status
    finally:
        client.close()


def visible(server, name, value):
    # 재귀 캐시·별칭·추가 섹션이 아닌 해당 이름의 권한 응답만 인정한다.
    try:
        response = subprocess.run(
            ["/usr/bin/dig", "-r", "@" + server, name + ".", "TXT", "+norecurse",
             "+noall", "+answer", "+comments", "+time=2", "+tries=1"],
            check=True, timeout=5, env={"LC_ALL": "C"}, capture_output=True, text=True).stdout
    except (OSError, subprocess.SubprocessError, UnicodeError):
        return False
    flags = re.search(r"^;; flags: ([^;]*);", response, re.M)
    if not flags or "aa" not in flags[1].split() or "status: NOERROR," not in response:
        return False
    return any(len(parts) == 5 and parts[0].lower() == name + "."
               and parts[2:] == ["IN", "TXT", '"' + value + '"']
               for parts in map(str.split, response.splitlines()))


def run(action, domain, value, key, endpoint, servers, mode="direct"):
    target = urlsplit(endpoint).hostname
    if (action not in ("auth", "cleanup") or not hostname(domain) or len(domain) > 237
            or not re.fullmatch(r"[A-Za-z0-9_-]{43}", value)
            or not re.fullmatch(r"[0-9a-f]{64}", key)
            or not target or not hostname(target) or endpoint != "https://" + target + PATH
            or mode not in ("direct", "doh")
            or (mode == "direct" and (not 2 <= len(servers) <= 8 or len(set(servers)) != len(servers)
                                      or not all(hostname(server) for server in servers)))):
        raise ValueError()

    def sign(data):
        return hmac.new(bytes.fromhex(key), data, hashlib.sha256).hexdigest()

    job = sign(("job\n" + domain + "\n" + value).encode("ascii"))[:32]

    def send(operation, deadline=None):
        for attempt in range(3):
            if attempt:
                delay = 2 ** attempt
                if deadline is not None and doh.remaining(deadline) <= delay:
                    raise RuntimeError()
                time.sleep(delay)
            body = json.dumps(dict(action=operation, domain=domain, value=value, job=job,
                                   ts=int(time.time()), nonce=secrets.token_hex(16)),
                              separators=(",", ":")).encode("ascii")
            signature = sign(b"POST\n/v1/challenge\n" + body)
            try:
                if deadline is None:
                    status = post(endpoint, body, signature)
                else:
                    status = doh.bounded(deadline, post, endpoint, body, signature)
            except ssl.SSLError:
                raise RuntimeError() from None
            except (OSError, http.client.HTTPException):
                continue
            if status == 204:
                return
            if status == 429 or (status != 408 and status < 500):
                break
        raise RuntimeError()

    marker = hashlib.sha256(job.encode("ascii")).digest()
    # Certbot이 정리 오류를 무시해도 다음 예약 실행과 인증서 교체를 차단한다.
    parent = os.open(PENDING.parent, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try:
        fcntl.flock(parent, fcntl.LOCK_EX | fcntl.LOCK_NB)

        def cleanup():
            info = PENDING.lstat()
            if (not stat.S_ISREG(info.st_mode) or info.st_uid != os.geteuid()
                    or info.st_mode & 0o077 or PENDING.read_bytes() != marker):
                raise RuntimeError()
            send("cleanup")
            if not os.path.samestat(info, PENDING.lstat()) or PENDING.read_bytes() != marker:
                raise RuntimeError()
            PENDING.unlink()
            os.fsync(parent)

        if action == "cleanup":
            return cleanup()
        # 완성된 파일만 게시하고 이전 작업의 표지는 덮어쓰지 않는다.
        with tempfile.NamedTemporaryFile(dir=PENDING.parent) as staged:
            staged.write(marker)
            staged.flush()
            os.fsync(staged.fileno())
            try:
                os.link(staged.name, PENDING)
            except FileExistsError:
                raise RuntimeError() from None
        os.fsync(parent)
        try:
            send("present")
            deadline = time.monotonic() + 180
            name = "_acme-challenge." + domain
            for index in range(POLLS):
                if time.monotonic() >= deadline:
                    break
                if mode == "doh":
                    # 한 회차에서 두 곳 모두 일치해야 하며 이전 성공을 보관하지 않는다.
                    answers = [doh.query(provider, name, value, deadline) for provider in doh.PROVIDERS]
                else:
                    answers = [visible(server, name, value) for server in servers]
                if time.monotonic() >= deadline:
                    break
                if all(answers):
                    if mode == "doh":
                        send("verify", deadline)
                    return
                if index + 1 == POLLS or deadline - time.monotonic() <= 5:
                    break
                time.sleep(5)
            raise RuntimeError()
        except BaseException:
            cleanup()
            raise
    finally:
        os.close(parent)


def main():
    if os.geteuid() != 0 or not sys.flags.isolated or len(sys.argv) != 2:
        raise PermissionError()
    domain = read_config("domain")
    identifier = os.environ.get("CERTBOT_IDENTIFIER", os.environ.get("CERTBOT_DOMAIN"))
    if (identifier != domain or os.environ.get("CERTBOT_DOMAIN", domain) != domain
            or os.environ.get("CERTBOT_ALL_DOMAINS", domain) != domain
            or os.environ.get("CERTBOT_ALL_IDENTIFIERS", domain) != domain):
        raise ValueError()
    mode = propagation_mode()
    servers = read_config("nameservers").splitlines() if mode == "direct" else ()
    run(sys.argv[1], domain, os.environ["CERTBOT_VALIDATION"], read_config("hook-key"),
        read_config("endpoint"), servers, mode)


if __name__ == "__main__":
    try:
        main()
    except Exception:
        sys.exit("DNS_HOOK_FAILED")
