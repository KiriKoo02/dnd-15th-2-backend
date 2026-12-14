#!/usr/bin/env python3
"""#419. Test approval evidence and the workflow boundary with synthetic data only."""

import importlib.util
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from unittest.mock import patch

import yaml


ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("approvals", ROOT / "scripts/verify-infra-approvals.py")
gate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gate)

HEAD = "a" * 40
MERGE = "b" * 40
PULL = {
    "number": 7, "merged": True, "base": {"ref": "main"}, "merge_commit_sha": MERGE,
    "user": {"login": "author"}, "head": {"sha": HEAD},
}
PRIVATE = "PRIVATE_FIXTURE_419"


def review(number, state="APPROVED", name="owner"):
    return {
        "id": number, "state": state, "user": {"login": name},
        "commit_id": HEAD, "submitted_at": "2026-01-01T00:00:00Z",
    }


class ApprovalTest(unittest.TestCase):
    def check(self, *pages, pull=PULL, result=0):
        argv = ["verify", "--repository=org/repo", "--pr-number=7", "--commit-sha=" + MERGE,
                "--required-reviewers", "Owner", "Other"]
        output = io.StringIO()
        with patch.object(sys, "argv", argv), patch.dict(os.environ, {"GITHUB_TOKEN": PRIVATE}, clear=True), \
                patch.object(gate, "request_json", side_effect=[(pull, False), *pages]) as request, \
                redirect_stdout(output), redirect_stderr(output):
            self.assertEqual(gate.main(), result)
        self.assertNotIn(PRIVATE, output.getvalue())
        for index, call in enumerate(request.call_args_list[1:], start=1):
            self.assertTrue(call.args[0].endswith(f"/pulls/7/reviews?per_page=100&page={index}"))
        self.assertEqual(request.call_count, len(pages) + 1)

    def test_only_non_author_current_head_and_approved_merge(self):
        self.check(([review(1, name="OTHER")], False))
        for delta in ({"user": {"login": "OWNER"}}, {"merged": False}, {"base": {"ref": "dev"}},
                      {"merge_commit_sha": HEAD}, {"head": {"sha": MERGE}}, {"head": {"sha": "bad"}}):
            with self.subTest(delta=delta):
                self.check(([review(1)], False), pull={**PULL, **delta}, result=1)
        self.check(([], False), result=1)
        self.check(([review(1)], False), pull={**PULL, "user": {}}, result=2)
        self.check(pull={**PULL, "number": 8}, result=2)

    def test_review_after_first_hundred_is_authoritative(self):
        page = [review(1)] + [review(i, "COMMENTED", "helper[bot]") for i in range(2, 101)]
        self.check((page, False), ([], False))
        for decision in ("DISMISSED", "CHANGES_REQUESTED"):
            self.check((page, True), ([review(101, decision)], False), result=1)
        self.check(([review(i, "COMMENTED") for i in range(1, 101)], True),
                   ([review(101, name="other")], False))
        self.check((page, True), ([review(i, "COMMENTED", "helper[bot]") for i in range(101, 201)], True),
                   ([review(201, "DISMISSED")], False), result=1)

    def test_noncanonical_timestamp_cannot_outweigh_later_change_request(self):
        accepted = {**review(1), "submitted_at": "2026-9-13T12:00:00Z"}
        rejected = {**review(2, "CHANGES_REQUESTED"), "submitted_at": "2026-12-01T12:00:00Z"}
        self.check(([accepted, rejected], False), result=2)

    def test_partial_repeated_or_failed_page_never_grants_access(self):
        first = ([review(i) for i in range(1, 101)], True)
        for second in (([], False), ([review(1)], False), ([review(101)], True),
                       ({"message": PRIVATE}, False), OSError(PRIVATE), ValueError(PRIVATE)):
            self.check(first, second, result=2)

    def test_malformed_evidence_fails_closed(self):
        for delta in ({"user": None}, {"user": {"login": ""}}, {"user": {"login": "owner "}},
                      {"submitted_at": None}, {"submitted_at": "invalid"}, {"id": None},
                      {"state": "unknown"}, {"commit_id": "invalid"}):
            self.check(([review(1), {**review(2), **delta}], False), result=2)

    def test_pagination_header_is_not_a_request_destination(self):
        reply = io.BytesIO(json.dumps([review(1)]).encode())
        reply.headers = {"Link": '<https://fixture.invalid/other>; rel="next"'}
        with patch.object(gate.urllib.request, "urlopen", return_value=reply) as fetch:
            with self.assertRaises(ValueError):
                gate.all_reviews("https://fixture.invalid/pulls/7", PRIVATE)
        self.assertEqual(fetch.call_count, 1)


class WorkflowTest(unittest.TestCase):
    def setUp(self):
        paths = ROOT / ".github/workflows"
        workflow = yaml.load((paths / "infrastructure-apply.yml").read_text(), Loader=yaml.BaseLoader)
        self.guard = workflow["jobs"]["guard"]
        self.apply = workflow["jobs"]["apply"]
        self.steps = self.guard["steps"]

    def shell(self, script, expected=True, **env):
        # No real git, gh, AWS or Terraform command is reachable through the test PATH.
        with tempfile.TemporaryDirectory() as directory:
            result = subprocess.run(["/bin/bash", "--noprofile", "--norc", "-c", script],
                                    cwd=directory, env={"PATH": directory, **env},
                                    capture_output=True, text=True, timeout=5)
        self.assertEqual(result.returncode == 0, expected, result.stderr)
        self.assertNotIn(PRIVATE, result.stderr + result.stdout)

    def test_guard_runs_only_on_default_branch_with_valid_inputs(self):
        args = dict(GITHUB_REF="refs/heads/main", DEFAULT_BRANCH="main", INFRA_APPLY_ENABLED="true",
                    PR_NUMBER="7", COMMIT_SHA=MERGE, PLAN_SHA256="c" * 64)
        self.shell(self.steps[0]["run"], **args)
        for key, bad in (("GITHUB_REF", "refs/tags/main"), ("INFRA_APPLY_ENABLED", "false"),
                         ("PR_NUMBER", "0"), ("PR_NUMBER", "7;exit 0"), ("COMMIT_SHA", HEAD[:-1]),
                         ("PLAN_SHA256", "A" * 64)):
            self.shell(self.steps[0]["run"], False, **{**args, key: bad})

    def test_trusted_guard_never_runs_target_code(self):
        self.assertEqual(self.guard["permissions"], {"contents": "read", "pull-requests": "read"})
        self.assertEqual(self.apply["needs"], "guard")
        self.assertEqual(self.apply["environment"], "infrastructure-apply")
        self.assertNotIn("environment", self.guard)
        self.assertNotIn("secrets.", str(self.guard))
        trusted, target = [s for s in self.steps if s.get("uses", "").startswith("actions/checkout@")]
        self.assertEqual(trusted["with"]["ref"], "${{ github.sha }}")
        self.assertEqual(target["with"]["ref"], "${{ inputs.commit_sha }}")
        self.assertEqual([s["with"]["path"] for s in (trusted, target)], ["guard", "target"])
        for step in (trusted, target, self.apply["steps"][0]):
            self.assertEqual(step["with"]["persist-credentials"], "false")
            self.assertRegex(step["uses"], r"@[0-9a-f]{40}$")
        for step in self.steps + self.apply["steps"]:
            self.assertNotIn("${{", step.get("run", ""))
        for step in self.steps[1:]:
            if "run" in step:
                self.assertEqual(step["working-directory"], "guard")
        approval = next(s for s in self.steps if "verify-infra-approvals.py" in s.get("run", ""))
        self.assertLess(self.steps.index(approval), self.steps.index(target))
        self.assertIn("--required-reviewers Byuntil tkv00", approval["run"])
        self.assertIn('scripts/confirm-infra-apply.py', self.steps[-1]["run"])
        self.assertIn('--target-root="$target"', self.steps[-1]["run"])
        self.assertEqual(self.apply["steps"][0]["with"]["ref"], "${{ needs.guard.outputs.commit }}")

    def test_recheck_blocks_default_branch_or_checkout_drift_before_auth(self):
        recheck = self.apply["steps"][1]
        self.assertIn("configure-aws-credentials", self.apply["steps"][3]["uses"])
        fixture = """
gh() { case "$2" in */git/ref/*) echo "$TIP" ;; *) echo main ;; esac; }
git() { case "$*" in 'rev-parse HEAD') echo "$HEAD_SHA" ;;
             'rev-parse HEAD^{tree}') echo "$TREE_SHA" ;;
             status*) printf '%s' "$DIRTY" ;; *) return 1 ;; esac; }
"""
        args = dict(GITHUB_REF="refs/heads/main", GITHUB_SHA=HEAD, TIP=HEAD, GITHUB_REPOSITORY="fixture",
                    CHECKED_COMMIT=MERGE, HEAD_SHA=MERGE, CHECKED_TREE="c" * 40, TREE_SHA="c" * 40,
                    CHECKED_ROOT="infra/environments/dev/storage", TF_DIR="infra/environments/dev/storage",
                    DIRTY="")
        self.shell(fixture + recheck["run"], **args)
        for key in ("TIP", "GITHUB_REF", "HEAD_SHA", "TREE_SHA", "DIRTY", "TF_DIR"):
            self.shell(fixture + recheck["run"], False, **{**args, key: PRIVATE})


if __name__ == "__main__":
    unittest.main()
