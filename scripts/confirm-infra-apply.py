#!/usr/bin/env python3
"""Check the approved checkout and its S3 backend without executing target code."""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

import hcl2
from lark import Tree
from lark.exceptions import LarkError


# D-11: bootstrap은 원격 경로와 실행 권한이 입증될 때까지 허용하지 않는다.
BACKENDS = {
    "infra/environments/dev/storage": "environments/dev/storage/terraform.tfstate",
    "infra/environments/dev/test-server": "environments/dev/test-server/terraform.tfstate",
}


class Parser(argparse.ArgumentParser):
    def error(self, message: str) -> None:
        # argparse 기본 메시지는 입력값을 포함할 수 있다.
        self.exit(2, "Invalid guard arguments.\n")


def verify_checkout(root: Path, sha: str) -> None:
    if not root.is_absolute() or root.is_symlink() or not root.is_dir():
        raise ValueError

    def git(*args: str) -> bytes:
        return subprocess.run(
            ["git", "--no-optional-locks", "--no-replace-objects", "-c", "core.fsmonitor=false", *args],
            cwd=root, capture_output=True, check=True, timeout=30,
        ).stdout

    if Path(git("rev-parse", "--show-toplevel").decode().rstrip("\n")) != root.resolve(strict=True):
        raise ValueError
    if git("rev-parse", "--verify", "HEAD").strip() != sha.encode():
        raise ValueError
    # .gitignore로 숨겨지는 override·자동 변수 파일도 검사한다.
    if git("status", "--porcelain=v1", "-z", "--untracked-files=all", "--ignored=matching"):
        raise ValueError
    # 루트 경로의 각 구성요소와 로컬 모듈의 심볼릭 링크·서브모듈도 거부한다.
    for entry in git("ls-tree", "-rz", sha, "--", "infra").split(b"\0"):
        if entry and not entry.startswith((b"100644 blob ", b"100755 blob ")):
            raise ValueError


def items(body: Tree):
    return (node for node in body.children if node.data != "new_line_or_comment")


def literal(value: str) -> Tree:
    return Tree("string", [Tree("string_part", [value])])


def verify_backend(stack: Path, key: str) -> None:
    # 딕셔너리로 변환하면 backend 블록과 같은 모양의 대입식을 구별할 수 없다.
    entries = []
    for path in stack.iterdir():
        if path.name in {"override.tf", "terraform.tfvars", "terraform.tfvars.json"} or path.name.endswith(
            ("_override.tf", ".tf.json", ".auto.tfvars", ".auto.tfvars.json")
        ):
            raise ValueError
        if not path.name.endswith(".tf"):
            continue
        # Terraform이 무시하는 숨은 파일이 유일한 backend 선언이면 안 된다.
        if path.name.startswith(".") or path.is_symlink() or not path.is_file():
            raise ValueError
        body = hcl2.parses(path.read_text(encoding="utf-8")).children[0]
        for node in items(body):
            if node.children[0] != Tree("identifier", ["terraform"]):
                continue
            if node.data != "block" or len(node.children) != 2:
                raise ValueError
            for child in items(node.children[-1]):
                if child.children[0] == Tree("identifier", ["cloud"]):
                    raise ValueError
                if child.children[0] == Tree("identifier", ["backend"]):
                    entries.append(child)

    if len(entries) != 1 or entries[0].data != "block" or entries[0].children[1:-1] != [literal("s3")]:
        raise ValueError
    # 버킷·리전은 보호 workflow에서만 전달한다. 식이나 추가 설정은 허용하지 않는다.
    expected = {
        "key": literal(key),
        "encrypt": Tree("identifier", ["true"]),
        "use_lockfile": Tree("identifier", ["true"]),
    }
    for attr in items(entries[0].children[-1]):
        if attr.data != "attribute":
            raise ValueError
        value = expected.pop(str(attr.children[0].children[0]), None)
        if value is None or attr.children[-1] != Tree("expr_term", [value]):
            raise ValueError
    lock = stack / ".terraform.lock.hcl"
    if expected or lock.is_symlink() or not lock.is_file() or not lock.read_bytes().strip():
        raise ValueError


def main() -> int:
    parser = Parser(allow_abbrev=False)
    parser.add_argument("--pr-number", required=True)
    parser.add_argument("--confirmation", required=True)
    parser.add_argument("--terraform-dir", required=True, choices=BACKENDS)
    parser.add_argument("--target-root", required=True, type=Path)
    parser.add_argument("--commit-sha", required=True)
    parser.add_argument("--plan-sha256", required=True)
    args = parser.parse_args()

    if (not re.fullmatch("[1-9][0-9]*", args.pr_number)
            or args.confirmation != f"APPLY PR-{args.pr_number}"
            or not re.fullmatch("[0-9a-f]{40}", args.commit_sha)
            or not re.fullmatch("[0-9a-f]{64}", args.plan_sha256)):
        print("Invalid PR confirmation or digest.", file=sys.stderr)
        return 1

    try:
        verify_checkout(args.target_root, args.commit_sha)
        verify_backend(args.target_root / args.terraform_dir, BACKENDS[args.terraform_dir])
    except (OSError, ValueError, LarkError, subprocess.SubprocessError, RecursionError):
        print("Target checkout or S3 backend verification failed.", file=sys.stderr)
        return 1
    print("Explicit confirmation, approved checkout and S3 backend verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
