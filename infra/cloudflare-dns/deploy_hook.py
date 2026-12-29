#!/usr/bin/env python3
"""격리된 Certbot 계보의 한 버전만 불변 후보로 복사하고 기존 교체 도구에 인계한다."""

import hashlib
import os
from pathlib import Path
import re
import shutil
import stat
import subprocess
import sys
import tempfile


PENDING = Path("/var/lib/qello-cert/dns.pending")
CONFIG = Path("/var/lib/qello-cert/config")
BASE = Path("/data/caddy/api-tls")
ROTATE = Path("/opt/qello-cert/api_tls_rotate.py")
DOMAIN = Path("/etc/qello-cert/domain")
NAME = "qello-api"


def owner(info):
    return info.st_uid == info.st_gid == 0


def directory(path, private=False):
    info = path.lstat()
    if not owner(info) or not stat.S_ISDIR(info.st_mode) or info.st_mode & 0o022:
        raise PermissionError()
    if private and stat.S_IMODE(info.st_mode) != 0o700:
        raise PermissionError()


def read_file(path, private=True):
    info = path.lstat()
    if (not owner(info) or not stat.S_ISREG(info.st_mode) or info.st_nlink != 1
            or info.st_mode & (0o077 if private else 0o022) or not 0 < info.st_size <= 65536):
        raise PermissionError()
    return path.read_bytes()


def rotate(version):
    result = subprocess.run(["/usr/bin/python3", "-I", str(ROTATE), version],
                            capture_output=True, env={"PATH": "/usr/sbin:/usr/bin:/sbin:/bin"})
    if result.returncode or result.stdout.strip() not in (b"ROTATED", b"UNCHANGED"):
        raise RuntimeError()


def sync_dir(path):
    fd = os.open(path, os.O_DIRECTORY | os.O_RDONLY | os.O_NOFOLLOW)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def require_clean():
    try:
        PENDING.lstat()
    except FileNotFoundError:
        return
    raise RuntimeError()


def deploy(lineage, domain):
    require_clean()
    live = CONFIG / "live" / NAME
    archive = CONFIG / "archive" / NAME
    if Path(lineage) != live or not re.fullmatch(r"api\.[a-z0-9.-]+", domain):
        raise ValueError()
    for path in (CONFIG, live.parent, live, archive.parent, archive):
        directory(path)
    directory(BASE, private=True)
    # Certbot은 live의 링크를 개별 갱신한다. 같은 일련번호의 파일 쌍만 선택한다.
    links = {name: os.readlink(live / name) for name in ("fullchain.pem", "privkey.pem")}
    match = re.fullmatch(r"\.\./\.\./archive/qello-api/fullchain([1-9][0-9]*)\.pem", links["fullchain.pem"])
    if not match or links["privkey.pem"] != "../../archive/qello-api/privkey" + match[1] + ".pem":
        raise ValueError()
    pair = {name: read_file(archive / Path(target).name, private=name == "privkey.pem")
            for name, target in links.items()}
    if any(os.readlink(live / name) != target for name, target in links.items()):
        raise ValueError()
    # 재시도는 기존 후보를 덮어쓰지 않는다. 키와 SAN·신뢰 체인 검사는 교체 도구에서 수행한다.
    version = hashlib.sha256(pair["fullchain.pem"]).hexdigest()
    destination = BASE / version
    if not os.path.lexists(destination):
        staging = Path(tempfile.mkdtemp(prefix=".candidate-", dir=BASE))
        try:
            for name, data in pair.items():
                with (staging / name).open("xb") as output:
                    os.fchmod(output.fileno(), 0o600)
                    output.write(data)
                    output.flush()
                    os.fsync(output.fileno())
            sync_dir(staging)
            staging.rename(destination)
            sync_dir(BASE)
        finally:
            if staging.exists():
                shutil.rmtree(staging)
    directory(destination, private=True)
    if any(read_file(destination / name) != data for name, data in pair.items()):
        raise ValueError()
    require_clean()
    rotate(version)


def main():
    if os.geteuid() != 0 or not sys.flags.isolated:
        raise PermissionError()
    os.umask(0o077)
    if sys.argv[1:] == ["preflight"]:
        return require_clean()
    domain = read_file(DOMAIN).decode("ascii").removesuffix("\n")
    if sys.argv[1:] == ["sync"]:
        deploy(CONFIG / "live" / NAME, domain)
    elif len(sys.argv) == 1 and os.environ.get("RENEWED_DOMAINS") == domain:
        deploy(os.environ["RENEWED_LINEAGE"], domain)
    else:
        raise ValueError()


if __name__ == "__main__":
    try:
        main()
    except Exception:
        sys.exit("CERTIFICATE_DEPLOY_FAILED")
