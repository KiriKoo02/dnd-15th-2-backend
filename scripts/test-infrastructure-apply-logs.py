#!/usr/bin/env python3
"""#414. 보호 workflow의 셸 본문을 임시 경로와 합성 CLI만으로 검사한다."""

import hashlib
import json
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml


WORKFLOW = Path(__file__).resolve().parents[1] / ".github/workflows/infrastructure-apply.yml"
SENTINEL = "PRIVATE_FIXTURE_414"
PLAN = {
    "resource_changes": [
        {"change": {"actions": actions}, "address": SENTINEL}
        for actions in (["create"], ["update"], ["delete", "create"], ["no-op"])
    ],
    "other": SENTINEL,
}
# 정렬·들여쓰기와 끝 개행을 포함하는 기존 jq -S 결과를 독립 계산한다.
DIGEST = hashlib.sha256(
    (json.dumps(PLAN["resource_changes"], sort_keys=True, indent=2) + "\n").encode()
).hexdigest()
MATCHED = "Plan hash matches the reviewed value.\n"
COUNTS = "create: 2\nupdate: 1\ndelete: 1\n"

# 실제 Terraform, AWS, 사용자 환경과 연결하지 않는다. show는 유효한 JSON을
# 출력한 뒤 실패할 수도 있으므로 마지막 파이프 명령의 성공만으로 판정하지 않는다.
STUB = r"""#!/bin/bash
set -eu
[[ "$1" == "-chdir=$TF_DIR" ]]
printf '%s\n' "$*" >> calls
printf 'Warning: %s\n::error::%s\n' "$PRIVATE" "$PRIVATE" >&2
case "$2" in
    plan) [[ "$*" != *"-out=tfplan"* ]] || echo "$PRIVATE" > "$TF_DIR/tfplan" ;;
    show)
        [[ -f "$TF_DIR/tfplan" ]]
        if [[ "$STEP" == "${TRUNCATE:-}" ]]; then echo '{"resource_changes":['; else echo "$JSON"; fi
        ;;
    apply) [[ -f "$TF_DIR/tfplan" && "${!#}" == tfplan ]] ;;
esac
if [[ "$2" != show ]]; then
    printf 'progress %s\nOutputs: %s\n' "$PRIVATE" "$PRIVATE"
fi
exit "$FAKE_EXIT"
"""


class WorkflowTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / "stack").mkdir()
        tools = self.root / "bin"
        tools.mkdir()
        for command in ("jq", "sha256sum", "rm"):
            (tools / command).symlink_to(shutil.which(command))
        self.stub(tools / "terraform", STUB)
        self.env = {
            "PATH": str(tools), "TF_DIR": "stack", "AWS_REGION": "fixture",
            "TF_STATE_BUCKET": "fixture-bucket", "BUCKET_MATCH": "true",
            "PRIVATE": SENTINEL, "JSON": json.dumps(PLAN), "EXPECTED_PLAN_SHA256": DIGEST,
        }
        self.steps = yaml.load(WORKFLOW.read_text(), Loader=yaml.BaseLoader)["jobs"]["apply"]["steps"][-7:]

    def stub(self, path, body):
        with path.open("x") as stream:
            stream.write(body)
        path.chmod(0o700)

    def execute(self, failing_step=None, code=1):
        # 각 단계를 GitHub Actions처럼 별도 셸에서 실행하고 최초 실패 후에는 정리만 수행한다.
        failure = None
        output = ""
        for i, step in enumerate(self.steps):
            if failure and step.get("if") != "always()":
                continue
            result = subprocess.run(
                ["/bin/bash", "--noprofile", "--norc", "-eo", "pipefail", "-c", step["run"]],
                cwd=self.root, timeout=10, capture_output=True, text=True,
                env=dict(self.env, STEP=str(i), FAKE_EXIT=str(code if i == failing_step else 0)),
            )
            output += result.stdout + result.stderr
            if result.returncode:
                self.assertIsNone(failure)
                failure = (i, result.returncode)
        self.assertNotIn(SENTINEL, output)
        self.assertNotIn("fixture-bucket", output)
        self.assertFalse(list((self.root / "stack").iterdir()))
        calls = self.root / "calls"
        return failure, output, calls.read_text().splitlines() if calls.exists() else []

    def test_protected_inputs_and_cleanup(self):
        self.assertEqual(self.steps[0]["env"], {
            "TF_STATE_BUCKET": "${{ secrets.TF_STATE_BUCKET }}",
            "BUCKET_MATCH": "${{ secrets.TF_STATE_BUCKET != '' && secrets.TF_STATE_BUCKET == vars.TF_STATE_BUCKET }}",
        })
        self.assertEqual(self.steps[2]["env"]["EXPECTED_PLAN_SHA256"], "${{ inputs.plan_sha256 }}")
        self.assertEqual(self.steps[-1]["if"], "always()")
        for step in self.steps:
            self.assertNotIn("${{", step["run"])
            self.assertNotIn("/tmp/", step["run"])
            self.assertNotIn("continue-on-error", step)

    def test_exact_hash_counts_and_reviewed_plan(self):
        failure, output, calls = self.execute()
        self.assertIsNone(failure)
        self.assertEqual(output, MATCHED + COUNTS)
        self.assertEqual([c.split()[1] for c in calls], ["init", "plan", "show", "show", "apply", "plan"])
        self.assertIn("-backend-config=bucket=fixture-bucket", calls[0])
        self.assertIn("-out=tfplan", calls[1])
        self.assertEqual(calls[4], "-chdir=stack apply -input=false -no-color tfplan")
        self.assertIn("-detailed-exitcode", calls[5])

    def test_invalid_backend_stops_before_init(self):
        for bucket, match in (("", "true"), ("fixture-bucket", "false"), ("UPPERCASE", "true")):
            with self.subTest(bucket=bucket):
                self.env.update(TF_STATE_BUCKET=bucket, BUCKET_MATCH=match)
                failure, _, calls = self.execute()
                self.assertEqual((failure, calls), ((0, 1), []))

    def test_hash_mismatch_stops_and_removes_plan(self):
        self.env["EXPECTED_PLAN_SHA256"] = "0" * 64
        failure, output, calls = self.execute()
        self.assertEqual((failure, len(calls)), ((2, 1), 3))
        self.assertIn("does not match", output)

    def test_each_failure_and_nonconvergence_preserve_exit(self):
        for i, code in enumerate((10, 11, 12, 13, 14, 2)):
            with self.subTest(stage=i):
                (self.root / "calls").unlink(missing_ok=True)
                failure, output, calls = self.execute(i, code)
                self.assertEqual((failure, len(calls)), ((i, code), i + 1))
                message = {2: "Plan hash", 3: "Plan summary"}.get(i)
                diagnostic = f"{message}: show failed (exit {code}).\n" if message else ""
                self.assertEqual(output, (MATCHED if i >= 3 else "") + (COUNTS if i >= 4 else "") + diagnostic)

    def test_jq_parse_error_stops_before_apply(self):
        self.env["JSON"] = SENTINEL
        failure, _, calls = self.execute()
        self.assertEqual((failure[0], len(calls)), (2, 3))

    def test_show_failure_takes_priority_over_truncated_json(self):
        for step, name in [(2, "Plan hash"), (3, "Plan summary")]:
            with self.subTest(step=step):
                (self.root / "calls").unlink(missing_ok=True)
                self.env["TRUNCATE"] = str(step)
                failure, output, calls = self.execute(step, 37)
                self.assertEqual((failure, len(calls)), ((step, 37), step + 1))
                self.assertIn(f"{name}: show failed (exit 37).", output)

    def test_downstream_failure_preserves_its_own_exit(self):
        for command, step in [("jq", 2), ("jq", 3), ("sha256sum", 2)]:
            with self.subTest(command=command, step=step):
                (self.root / "calls").unlink(missing_ok=True)
                path = self.root / "bin" / command
                path.unlink()
                self.stub(path, f"""#!/bin/bash
if [[ "$STEP" != {step} ]]; then exec "{shutil.which(command)}" "$@"; fi
while read -r line; do :; done
echo "$PRIVATE" >&2
exit 25
""")
                failure, output, calls = self.execute()
                self.assertEqual((failure, len(calls)), ((step, 25), step + 1))
                self.assertIn(f"{command} failed (exit 25).", output)

    def test_invalid_summary_is_never_printed(self):
        (self.root / "bin/jq").unlink()
        self.stub(self.root / "bin/jq", f"""#!/bin/bash
if [[ "$1" == -S ]]; then exec "{shutil.which('jq')}" "$@"; fi
while read -r line; do :; done
echo "::error::$PRIVATE"
""")
        failure, _, calls = self.execute()
        self.assertEqual((failure, len(calls)), ((3, 1), 4))


if __name__ == "__main__":
    unittest.main()
