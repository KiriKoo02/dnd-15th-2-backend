#!/usr/bin/env python3
"""Require a merged infrastructure PR that an owner other than its author approved.

The approval evidence lives on the real infrastructure PR, not on a throwaway
PR kept open for the apply. An earlier design required an open PR whose head
carried the approval, which forced a rebase (and therefore a fresh approval)
before every apply and was recreated three times when it was merged by mistake
(#249/#253/#257, #281). Tying the evidence to the merged PR keeps the control
and removes that loop.

Checks, all required:

* the PR is merged into the repository's default infrastructure branch
* at least one named reviewer approved that PR's head commit
* the approver is not the PR author
* the commit being applied is exactly that PR's merge commit

GitHub does not let a PR author approve their own PR, so any one of the named
reviewers is sufficient (AGENTS.md 4.8, decided 2026-09-17).
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.request
from datetime import datetime
from http.client import HTTPException


SHA = re.compile(r"[0-9a-f]{40}")
UTC_TIMESTAMP = re.compile(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")


class Parser(argparse.ArgumentParser):
    def error(self, message: str) -> None:
        self.exit(2, "Invalid approval arguments.\n")


def request_json(url: str, token: str) -> tuple[object, bool]:
    request = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "qello-infrastructure-approval-gate",
        },
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response), 'rel="next"' in response.headers.get("Link", "")


def all_reviews(base: str, token: str) -> list[dict]:
    # GitHub returns reviews chronologically. Never send a token to a URL from a Link header.
    reviews = []
    seen = set()
    page = 1
    expected_more = False
    while True:
        batch, more = request_json(f"{base}/reviews?per_page=100&page={page}", token)
        if not isinstance(batch, list) or len(batch) > 100 or (more and len(batch) != 100):
            raise ValueError("Incomplete review page")
        if expected_more and not batch:
            raise ValueError("Missing review page")
        for review in batch:
            ident = review.get("id") if isinstance(review, dict) else None
            if type(ident) is not int or ident <= 0 or ident in seen:
                raise ValueError("Invalid or repeated review")
            seen.add(ident)
        reviews.extend(batch)
        # Check the next page even if a full page arrived without pagination metadata.
        if len(batch) < 100:
            return reviews
        expected_more = more
        page += 1


def login(value: object) -> str:
    name = value.get("login") if isinstance(value, dict) else None
    if not isinstance(name, str) or not re.fullmatch(r"[a-zA-Z0-9_-]+(?:\[bot\])?", name):
        raise ValueError("Missing GitHub user")
    return name.lower()


def latest_reviews(reviews: list) -> dict[str, dict]:
    latest: dict[str, dict] = {}
    for review in reviews:
        if not isinstance(review, dict):
            raise ValueError("Invalid review")
        name = login(review.get("user"))
        if review.get("state") not in ("APPROVED", "CHANGES_REQUESTED", "DISMISSED", "COMMENTED"):
            raise ValueError("Missing or unrecognized review state")
        if not isinstance(review.get("submitted_at"), str) or not isinstance(review.get("commit_id"), str):
            raise ValueError("Missing submission or commit")
        # strptime accepts unpadded months and days, which break chronological string comparisons.
        if not UTC_TIMESTAMP.fullmatch(review["submitted_at"]):
            raise ValueError("Noncanonical review timestamp")
        datetime.strptime(review["submitted_at"], "%Y-%m-%dT%H:%M:%SZ")
        if not SHA.fullmatch(review["commit_id"]):
            raise ValueError("Invalid review commit")
        previous = latest.get(name)
        if previous is None or review["submitted_at"] >= previous["submitted_at"]:
            latest[name] = review
    return latest


def verify(pull: dict, reviews: list, required: list[str], commit_sha: str,
           base_branch: str) -> tuple[int, str]:
    if not isinstance(pull, dict) or not isinstance(reviews, list):
        return 2, "Unexpected GitHub response."
    if pull.get("merged") is not True:
        return 1, "Apply requires a merged infrastructure PR."
    if not isinstance(pull.get("base"), dict) or pull["base"].get("ref") != base_branch:
        return 1, "The PR must target the default branch."

    merge_commit = pull.get("merge_commit_sha") or ""
    if not isinstance(merge_commit, str) or not SHA.fullmatch(merge_commit):
        return 1, "The PR has no merge commit."
    if merge_commit != commit_sha:
        return 1, "The requested commit is not that PR's merge commit."

    head_sha = pull["head"].get("sha") if isinstance(pull.get("head"), dict) else None
    if not isinstance(head_sha, str) or not SHA.fullmatch(head_sha):
        return 1, "The PR has no head commit."

    try:
        author = login(pull.get("user"))
        latest = latest_reviews(reviews)
    except ValueError:
        return 2, "Incomplete GitHub approval evidence."
    for name in required:
        review = latest.get(name.lower())
        if not review or review.get("state") != "APPROVED":
            continue
        if review.get("commit_id") != head_sha:
            continue
        # A PR author cannot approve their own PR through GitHub, but a review
        # left before authorship changed (or by an automation acting as the
        # author) must not count as independent review.
        if name.lower() == author:
            continue
        return 0, "Merged PR approved by a required reviewer other than its author."

    return 1, (
        "No approval of the merged PR head from a reviewer other than its "
        "author was found."
    )


def main() -> int:
    parser = Parser(allow_abbrev=False)
    parser.add_argument("--repository", required=True)
    parser.add_argument("--pr-number", required=True, type=int)
    parser.add_argument("--required-reviewers", nargs="+", required=True)
    parser.add_argument("--commit-sha", required=True)
    parser.add_argument("--base-branch", default="main")
    args = parser.parse_args()
    token = os.environ.get("GITHUB_TOKEN")
    if not token:
        print("GitHub workflow token is unavailable.", file=sys.stderr)
        return 2

    if args.pr_number <= 0 or not SHA.fullmatch(args.commit_sha):
        print("Invalid PR number or commit SHA.", file=sys.stderr)
        return 2
    base = f"https://api.github.com/repos/{args.repository}/pulls/{args.pr_number}"
    try:
        pull, _ = request_json(base, token)
        if not isinstance(pull, dict) or type(pull.get("number")) is not int or pull["number"] != args.pr_number:
            raise ValueError("Unexpected PR")
        reviews = all_reviews(base, token)
    except (OSError, HTTPException, ValueError):
        print("Unable to verify all GitHub approval evidence.", file=sys.stderr)
        return 2

    code, message = verify(
        pull, reviews, args.required_reviewers, args.commit_sha, args.base_branch
    )
    print(message, file=sys.stderr if code else sys.stdout)
    return code


if __name__ == "__main__":
    sys.exit(main())
