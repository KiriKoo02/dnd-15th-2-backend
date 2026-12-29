#!/usr/bin/env python3
"""#468 API 단독 모드에서 DNS-01 발급기가 미리 준비한 버전을 적용한다.

python3 -I api_tls_rotate.py VERSION
루트 소유 도구와 동일 릴리스의 user_data.sh.tftpl을 한 디렉터리에 설치한다.
인증서 버전은 발급 후 덮어쓰지 않으며 이전 버전은 검증된 복귀를 위해 보존한다.
"""

import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import socket
import ssl
import stat
import subprocess
import sys
import time
from types import SimpleNamespace


CAFILE = None
VERSION = re.compile(r"[A-Za-z0-9_-]{1,64}")


class RolledBack(RuntimeError):
    """새 버전 검증 실패 후 이전 인증서와 상태 응답을 확인했다."""


class RecoveryRequired(RuntimeError):
    """직전 상태를 입증하지 못해 자동 진행을 차단했다."""


def load_runtime():
    # 배포와 동일한 잠금·파일·마운트 판정을 사용하되 부팅 코드는 실행하지 않는다.
    template = Path(__file__).resolve().with_name("user_data.sh.tftpl")
    for path in (*template.parents, template):
        info = path.lstat()
        if info.st_uid != 0 or info.st_mode & 0o022:
            raise PermissionError()
    if not stat.S_ISREG(info.st_mode):
        raise ValueError()
    _, begin, rest = template.read_text(encoding="utf-8").partition("# BEGIN QELLO RUNTIME\n")
    code, end, _ = rest.partition("# END QELLO RUNTIME\n")
    if not begin or not end:
        raise ValueError()
    namespace = {}
    exec(compile(code, "<deployment runtime>", "exec"), namespace)
    return SimpleNamespace(**namespace)


def client_context():
    context = ssl.create_default_context(cafile=CAFILE)
    context.hostname_checks_common_name = False
    return context


def validate_pair(directory, host, minimum_seconds=86400):
    # 키를 하위 프로세스에 넘기지 않고 로컬 핸드셰이크로 체인, SAN, 키와 기간을 함께 검사한다.
    server = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    server.load_cert_chain(directory / "fullchain.pem", directory / "privkey.pem", password=b"")
    to_server, to_client = ssl.MemoryBIO(), ssl.MemoryBIO()
    sender = client_context().wrap_bio(to_client, to_server, server_hostname=host)
    receiver = server.wrap_bio(to_server, to_client, server_side=True)
    for _ in range(10):
        completed = True
        for peer in (sender, receiver):
            try:
                peer.do_handshake()
            except ssl.SSLWantReadError:
                completed = False
        if completed:
            if ssl.cert_time_to_seconds(sender.getpeercert()["notAfter"]) < time.time() + minimum_seconds:
                raise ValueError()
            return sender.getpeercert(binary_form=True)
    raise ValueError()


def live_leaf(host):
    with socket.create_connection(("127.0.0.1", 443), timeout=3) as connection:
        with client_context().wrap_socket(connection, server_hostname=host) as tls:
            return tls.getpeercert(binary_form=True)


def verify_authority(runtime, base):
    # 클라이언트 인증은 이 영역의 전용 CA 하나만 허용한다. 시스템 신뢰 저장소와 합치지 않는다.
    authority = runtime.checked_file(base / "client-ca.pem")
    trust = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    trust.load_verify_locations(cadata=authority.decode("ascii"))
    if authority.count(b"-----BEGIN CERTIFICATE-----") != 1 or trust.cert_store_stats()["x509_ca"] != 1:
        raise ValueError()
    # 인증서 볼륨과 분리한 승인 지문을 대조해 다른 유효한 CA로 교체되는 것을 차단한다.
    der = ssl.PEM_cert_to_DER_cert(authority.decode("ascii"))
    fingerprint = (hashlib.sha256(der).hexdigest() + "\n").encode("ascii")
    if runtime.checked_file(runtime.ROOT / "api-client-ca.sha256") != fingerprint:
        raise ValueError()


def verify_data_mount(runtime, state):
    # 예상하지 못한 하위 마운트가 인증서나 클라이언트 CA를 가리지 못하게 한다.
    raw = subprocess.run(["docker", "inspect", "--format", "{{json .Mounts}}", state.cid],
                         check=True, timeout=10, stdout=subprocess.PIPE,
                         stderr=subprocess.DEVNULL, env=runtime.CLEAN_ENV).stdout
    mounts = [m for m in json.loads(raw) if m["Destination"] == "/data" or
              m["Destination"].startswith("/data/")]
    if len(mounts) != 1 or mounts[0]["Type"] != "bind" or mounts[0]["Source"] != str(runtime.CADDY_DATA):
        raise ValueError()
    base = runtime.CADDY_DATA / "api-tls"
    verify_authority(runtime, base)
    for name in ("client-ca.pem", "current/fullchain.pem", "current/privkey.pem"):
        info = (base / name).stat()
        mounted = runtime.run(["docker", "exec", state.cid, "stat", "-Lc", "%d:%i",
                               "/data/api-tls/" + name]).decode().strip()
        if mounted != f"{info.st_dev}:{info.st_ino}":
            raise ValueError()


def reload_caddy(runtime, state, host, expected_der):
    runtime.require_tls(state)
    verify_data_mount(runtime, state)
    # 관리 포트를 열지 않는다. 신호 전달 성공만으로 새 인증서를 적용했다고 판단하지 않는다.
    subprocess.run(["docker", "kill", "--signal=USR1", state.cid], check=True, timeout=10,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=runtime.CLEAN_ENV)
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        try:
            if live_leaf(host) == expected_der and runtime.tls_ready(host, True):
                runtime.require_tls(state)
                return
        except OSError:
            pass
        time.sleep(0.5)
    raise TimeoutError()


def private_directory(runtime, path):
    info = path.lstat()
    if not stat.S_ISDIR(info.st_mode) or not runtime.root_owned(info) or stat.S_IMODE(info.st_mode) != 0o700:
        raise PermissionError()


def pair(runtime, base, version, host, minimum_seconds):
    if not VERSION.fullmatch(version) or version == "current":
        raise ValueError()
    directory = base / version
    private_directory(runtime, directory)
    for name in ("fullchain.pem", "privkey.pem"):
        runtime.checked_file(directory / name)
    return validate_pair(directory, host, minimum_seconds)


def sync_directory(path):
    fd = os.open(path, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def point_at(base, version):
    temporary = base / (".next-" + secrets.token_hex(12))
    temporary.symlink_to(version)
    try:
        os.replace(temporary, base / "current")
        sync_directory(base)
    finally:
        temporary.unlink(missing_ok=True)


def rotate(runtime, version):
    lock = runtime.STATE / "lock"
    pending = runtime.STATE / "api-tls.pending"
    runtime.checked_file(lock)
    with lock.open("rb") as stream:
        fcntl.flock(stream, fcntl.LOCK_EX | fcntl.LOCK_NB)
        if os.path.lexists(runtime.STATE / "pending.json") or os.path.lexists(pending):
            raise RecoveryRequired()
        state = runtime.installed_tls()
        if not state.api:
            raise ValueError()
        host = runtime.dual_domain(state.domain)
        base = runtime.CADDY_DATA / "api-tls"
        private_directory(runtime, runtime.CADDY_DATA)
        private_directory(runtime, base)
        current = base / "current"
        if not runtime.root_owned(current.lstat()):
            raise PermissionError()
        previous = os.readlink(current)
        old = pair(runtime, base, previous, host, 0)
        new = pair(runtime, base, version, host, 86400)
        verify_data_mount(runtime, state)
        if live_leaf(host) != old or not runtime.tls_ready(host, True):
            raise ValueError()
        runtime.require_tls(state)
        if os.readlink(current) != previous:
            raise ValueError()
        if version == previous:
            return "UNCHANGED"
        if old == new:
            raise ValueError()

        # 강제 종료가 발생하면 복구 담당자가 버전 두 개를 확인하기 전까지 배포와 교체를 막는다.
        try:
            fd = os.open(pending, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
            with os.fdopen(fd, "w", encoding="ascii") as journal:
                journal.write(previous + "\n" + version + "\n")
                journal.flush()
                os.fsync(journal.fileno())
            sync_directory(runtime.STATE)
            restored = False
            try:
                point_at(base, version)
                reload_caddy(runtime, state, host, new)
            except BaseException:
                point_at(base, previous)
                reload_caddy(runtime, state, host, old)
                restored = True
            pending.unlink()
            sync_directory(runtime.STATE)
        except BaseException:
            # 저널 기록·복원·삭제·디렉터리 동기화 실패는 무변경으로 판정할 수 없다.
            raise RecoveryRequired() from None
        if restored:
            raise RolledBack()
        return "ROTATED"


def main():
    if os.geteuid() != 0 or len(sys.argv) != 2 or not sys.flags.isolated:
        return "REJECTED"
    os.umask(0o077)
    os.environ.clear()
    os.environ["PATH"] = "/usr/sbin:/usr/bin:/sbin:/bin"
    try:
        return rotate(load_runtime(), sys.argv[1])
    except RolledBack:
        return "ROLLED_BACK"
    except RecoveryRequired:
        return "RECOVERY_REQUIRED"
    except Exception:
        return "REJECTED"


if __name__ == "__main__":
    result = main()
    print(result)
    sys.exit(0 if result in ("ROTATED", "UNCHANGED") else 1)
