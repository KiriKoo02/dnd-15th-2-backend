#!/usr/bin/env python3
"""Exercise the trusted target guard on disposable checkouts, with no cloud access."""

import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "scripts/confirm-infra-apply.py"
STACK = "infra/environments/dev/test-server"
KEY = "environments/dev/test-server/terraform.tfstate"
SENTINEL = "PRIVATE_FIXTURE_419"
BACKEND = f'''terraform {{
  backend "s3" {{
    key = "{KEY}"
    encrypt = true
    use_lockfile = true
  }}
}}
'''


class TargetTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.target = Path(tmp.name).resolve() / "target"
        self.target.mkdir()
        self.env = {"HOME": tmp.name, "PATH": os.environ["PATH"], "GIT_CONFIG_NOSYSTEM": "1"}
        self.stack = self.target / STACK
        self.stack.mkdir(parents=True)
        self.config = self.stack / "backend.tf"
        self.config.write_text(BACKEND)
        (self.stack / ".terraform.lock.hcl").write_text("# fixture\n")
        self.git("init", "--quiet")

    def git(self, *args):
        return subprocess.check_output(
            ["git", *args], cwd=self.target, env=self.env, stderr=subprocess.PIPE, text=True
        ).strip()

    def snapshot(self):
        # 저장소의 실제 index와 인증을 사용하지 않는 임시 Git 이력이다.
        self.git("add", "--all")
        self.git("-c", "user.name=fixture", "-c", "user.email=fixture@example.invalid",
                 "commit", "--quiet", "--allow-empty", "-m", "fixture")
        return self.git("rev-parse", "HEAD")

    def check(self, success=False, **overrides):
        fields = {
            "pr_number": "419", "confirmation": "APPLY PR-419", "terraform_dir": STACK,
            "target_root": str(self.target), "commit_sha": self.git("rev-parse", "HEAD"),
            "plan_sha256": "a" * 64,
        }
        fields.update(overrides)
        flags = [f"--{k.replace('_', '-')}={v}" for k, v in fields.items()]
        run = subprocess.run(
            [sys.executable, "-I", "-B", str(SCRIPT), *flags],
            cwd=ROOT, env=self.env, timeout=20, capture_output=True, text=True,
        )
        self.assertNotIn(SENTINEL, run.stdout + run.stderr)
        self.assertNotIn("Traceback", run.stderr)
        self.assertEqual(run.returncode == 0, success, run.stderr)

    def test_repository_roots(self):
        for name in ("storage", "test-server"):
            stack = "infra/environments/dev/" + name
            dest = self.target / stack
            dest.mkdir(parents=True, exist_ok=True)
            # 사용자의 미추적 설정이나 로컬 State를 복제하지 않는다.
            files = subprocess.check_output(
                ["git", "ls-files", "--", stack + "/*.tf", stack + "/.terraform.lock.hcl"],
                cwd=ROOT, text=True,
            ).splitlines()
            for path in files:
                if Path(path).parent == Path(stack):
                    (self.target / path).write_bytes((ROOT / path).read_bytes())
            self.snapshot()
            self.check(True, terraform_dir=stack)
        self.check(terraform_dir="infra/bootstrap")

    def test_paths_and_input(self):
        self.snapshot()
        for path in (STACK + "/", "./" + STACK, STACK + "/../test-server", "/tmp", "infra",
                     STACK + "/child", "infra/bootstrap", "infra/other/" + SENTINEL):
            with self.subTest(path=path):
                self.check(terraform_dir=path)
        for fields in (dict(target_root="."), dict(target_root=str(self.stack)),
                       dict(confirmation="APPLY PR-1"), dict(pr_number="0"),
                       dict(pr_number="0419"),
                       dict(plan_sha256="f" * 63), dict(plan_sha256="A" * 64),
                       dict(commit_sha="a" * 39), dict(commit_sha="C" * 40)):
            with self.subTest(fields=fields):
                self.check(**fields)

    def test_only_literal_backend(self):
        cases = {
            "comment": '# backend "s3" {}\n',
            "local": BACKEND.replace('"s3"', '"local"'),
            "other key": BACKEND.replace(KEY, SENTINEL),
            "dynamic key": BACKEND.replace(KEY, "${var.key}"),
            "disabled lock": BACKEND.replace("use_lockfile = true", "use_lockfile = false"),
            "unencrypted": BACKEND.replace("encrypt = true", "encrypt = false"),
            "integer bool": BACKEND.replace("encrypt = true", "encrypt = 1"),
            "missing lock": BACKEND.replace("use_lockfile = true", ""),
            "override endpoint": BACKEND.replace("key =", f'endpoints = {{ s3 = "{SENTINEL}" }}\n    key ='),
            "duplicate": BACKEND * 2,
            "duplicate key": BACKEND.replace("key =", f'key = "{SENTINEL}"\n    key ='),
            "assignment": 'terraform { backend = [{s3 = { key = "' + KEY
                          + '", encrypt = true, use_lockfile = true }}] }',
            "nested": 'locals {\n' + BACKEND + '}\n',
            "parse error": BACKEND + 'invalid "' + SENTINEL,
        }
        for label, content in cases.items():
            with self.subTest(label=label):
                self.config.write_text(content)
                self.snapshot()
                self.check()

    def test_conflicting_files(self):
        for name in ("duplicate.tf", "override.tf", "named_override.tf", "config.tf.json",
                     "terraform.tfvars", "terraform.tfvars.json", "one.auto.tfvars",
                     "one.auto.tfvars.json", "cloud.tf", "malformed.tf"):
            with self.subTest(name=name):
                file = self.stack / name
                file.write_text({"cloud.tf": "terraform { cloud {} }", "malformed.tf": "terraform {"}
                                .get(name, BACKEND if name == "duplicate.tf" else ""))
                self.snapshot()
                self.check()
                file.unlink()

    def test_hidden_declaration_and_empty_or_linked_lock(self):
        hidden = self.stack / ".hidden.tf"
        self.config.rename(hidden)
        self.snapshot()
        self.check()
        hidden.rename(self.config)
        lock = self.stack / ".terraform.lock.hcl"
        lock.write_text("  \n")
        self.snapshot()
        self.check()
        lock.unlink()
        lock.symlink_to(self.config)
        self.snapshot()
        self.check()

    def test_docs_and_subdirectories_are_not_declarations(self):
        self.config.write_text('terraform {}\n')
        (self.stack / "README.md").write_text(BACKEND)
        (self.stack / "child").mkdir()
        (self.stack / "child/backend.tf").write_text(BACKEND)
        self.snapshot()
        self.check()

    def test_wrong_sha_and_dirty_checkout(self):
        old = self.snapshot()
        self.snapshot()
        self.check(True)
        self.check(commit_sha=old)
        self.config.write_text(BACKEND + "# " + SENTINEL)
        self.check()
        self.git("add", "--all")
        self.check()
        (self.target / ".gitignore").write_text("*_override.tf\n")
        self.snapshot()
        for name in ("untracked.tf", "hidden_override.tf"):
            with self.subTest(name=name):
                file = self.stack / name
                file.write_text(SENTINEL)
                self.check()
                file.unlink()
        (self.stack / ".terraform.lock.hcl").unlink()
        self.snapshot()
        self.check()

    def test_symlinks(self):
        self.snapshot()
        alias = self.target.parent / "alias"
        alias.symlink_to(self.target)
        self.check(target_root=str(alias))
        actual = self.stack / "actual"
        self.config.rename(actual)
        self.config.symlink_to(actual)
        self.snapshot()
        self.check()
        self.config.unlink()
        actual.rename(self.config)
        dest = self.target / "elsewhere"
        self.stack.rename(dest)
        self.stack.symlink_to(dest)
        self.snapshot()
        self.check()


if __name__ == "__main__":
    unittest.main()
