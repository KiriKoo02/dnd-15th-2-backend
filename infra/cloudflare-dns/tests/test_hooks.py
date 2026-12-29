"""TEST-PLAN-GH-472-DNS-INT-003. Created at: 2026-12-29T22:25:50+09:00."""

import hashlib
import hmac
import json
import secrets
import stat
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import certbot_hook as hook
import deploy_hook as deploy

DOMAIN = "api.sample.test"
ENDPOINT = "https://hook.example.test/v1/challenge"
SERVERS = ("ns1.example.test", "ns2.example.test")


class IsolatedTest(unittest.TestCase):
    def stub(self, target, **options):
        replacement = patch(target, **options)
        self.addCleanup(replacement.stop)
        return replacement.start()

    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.pending = self.root / "dns.pending"
        self.stub("certbot_hook.PENDING", new=self.pending)
        self.stub("deploy_hook.PENDING", new=self.pending)
        self.stub("socket.getaddrinfo", side_effect=AssertionError("unexpected DNS"))
        self.stub("socket.socket.connect", side_effect=AssertionError("unexpected network"))
        self.command = self.stub("subprocess.run", side_effect=AssertionError("unexpected command"))


class AuthorityTest(IsolatedTest):
    def test_only_authoritative_exact_owner_txt_matches(self):
        name = "_acme-challenge." + DOMAIN
        value = secrets.token_urlsafe(32)
        answer = f';; status: NOERROR,\n;; flags: qr aa;\n{name}. 60 IN TXT "{value}"'
        self.command.side_effect = None
        for text in (answer, answer.replace(" aa;", ";"), answer.replace(name, "other.example.test"),
                     answer.replace("NOERROR", "SERVFAIL"), answer.replace("TXT", "CNAME")):
            self.command.return_value.stdout = text
            self.assertEqual(hook.visible(SERVERS[0], name, value), text == answer)


class ChallengeTest(IsolatedTest):
    def setUp(self):
        super().setUp()
        self.key = secrets.token_hex(32)
        self.value = secrets.token_urlsafe(32)
        self.messages = []
        self.sleep = self.stub("time.sleep")
        self.stub("time.time", return_value=1800000000)
        self.stub("certbot_hook.POLLS", new=2)
        self.visible = self.stub("certbot_hook.visible", return_value=True)
        self.post = self.stub("certbot_hook.post", side_effect=self.accept)

    def accept(self, endpoint, body, signature):
        self.assertEqual(endpoint, ENDPOINT)
        message = json.loads(body)
        self.assertEqual(list(message), ["action", "domain", "value", "job", "ts", "nonce"])
        self.assertEqual(body, json.dumps(message, separators=(",", ":")).encode())
        self.assertEqual(message["domain"], DOMAIN)
        self.assertEqual(message["value"], self.value)
        self.assertEqual(message["ts"], 1800000000)
        self.assertRegex(message["job"], r"^[a-f0-9]{32}$")
        self.assertRegex(message["nonce"], r"^[a-f0-9]{32}$")
        key = bytes.fromhex(self.key)
        expected = hmac.new(key, b"POST\n/v1/challenge\n" + body, hashlib.sha256).hexdigest()
        self.assertTrue(hmac.compare_digest(signature, expected))
        self.messages.append(message)
        return 204

    def invoke(self, action):
        hook.run(action, DOMAIN, self.value, self.key, ENDPOINT, SERVERS)

    def assert_actions(self, *actions):
        self.assertEqual([message["action"] for message in self.messages], list(actions))
        self.assertEqual(len({message["job"] for message in self.messages}), 1)
        self.assertEqual(len({message["nonce"] for message in self.messages}), len(actions))

    def test_auth_cleanup_share_job_but_not_nonce_and_check_all_servers(self):
        self.invoke("auth")
        self.assertTrue(self.pending.is_file())
        self.assertEqual(stat.S_IMODE(self.pending.stat().st_mode), 0o600)
        job = self.messages[0]["job"]
        self.assertEqual(self.pending.read_bytes(), hashlib.sha256(job.encode("ascii")).digest())
        self.invoke("cleanup")
        self.assertFalse(self.pending.exists())
        self.assert_actions("present", "cleanup")
        for server in SERVERS:
            self.visible.assert_any_call(server, "_acme-challenge." + DOMAIN, self.value)

    # TEST-PLAN-GH-476-DOH-INT-002, INT-003
    def invoke_doh(self):
        hook.run("auth", DOMAIN, self.value, self.key, ENDPOINT, SERVERS, mode="doh")

    def test_only_missing_mode_defaults_to_direct(self):
        self.stub("certbot_hook.CONFIG", new=self.root)
        mode = self.root / "propagation-mode"
        self.assertEqual(hook.propagation_mode(), "direct")
        mode.touch(mode=0o600)
        with patch.object(hook, "read_config", return_value="doh") as read:
            self.assertEqual(hook.propagation_mode(), "doh")
            read.assert_called_once_with("propagation-mode")
        with patch.object(hook, "read_config", return_value="unknown"), self.assertRaises(ValueError):
            hook.propagation_mode()
        with patch.object(hook, "read_config", side_effect=PermissionError), self.assertRaises(PermissionError):
            hook.propagation_mode()

    def test_same_round_then_signed_verify_and_cleanup(self):
        with patch.object(hook.doh, "query", side_effect=[True, False, True, True]) as query:
            self.invoke_doh()
        self.visible.assert_not_called()
        self.assertEqual(query.call_count, 4)
        calls = [call.args for call in query.call_args_list]
        for pair in (calls[:2], calls[2:]):
            self.assertEqual({args[0] for args in pair}, {"cloudflare", "google"})
            for args in pair:
                self.assertEqual(args[1:3], ("_acme-challenge." + DOMAIN, self.value))
        self.assertEqual(len({args[3] for args in calls}), 1)
        self.assertGreaterEqual(self.sleep.call_args_list[0].args[0], 5)
        self.assertTrue(self.pending.is_file())
        self.invoke("cleanup")
        self.assert_actions("present", "verify", "cleanup")

    def test_split_success_never_combines_across_rounds(self):
        with patch.object(hook.doh, "query", side_effect=[True, False, False, True]) as query:
            with self.assertRaises(RuntimeError):
                self.invoke_doh()
        self.assertEqual(query.call_count, 4)
        self.visible.assert_not_called()
        self.assert_actions("present", "cleanup")
        self.assertFalse(self.pending.exists())

    def test_exhausted_round_budget_never_verifies(self):
        with patch.object(hook, "POLLS", 24), patch.object(hook.doh, "query", return_value=False) as query:
            with self.assertRaises(RuntimeError):
                self.invoke_doh()
        self.assertEqual(query.call_count, 48)
        self.assertEqual(self.sleep.call_count, 23)
        self.assertTrue(all(call.args[0] >= 5 for call in self.sleep.call_args_list))
        self.assert_actions("present", "cleanup")

    def test_overall_deadline_blocks_late_success(self):
        clock = [100.0]

        def late(provider, name, value, deadline):
            self.assertEqual(deadline, 280)
            clock[0] = 281
            return True

        with patch("time.monotonic", side_effect=lambda: clock[0]), patch.object(hook.doh, "query", side_effect=late):
            with self.assertRaises((RuntimeError, TimeoutError)):
                self.invoke_doh()
        self.assert_actions("present", "cleanup")

    def test_malformed_response_stops_immediately_without_fallback(self):
        with patch.object(hook.doh, "query", side_effect=ValueError) as query:
            with self.assertRaises((RuntimeError, ValueError)):
                self.invoke_doh()
        self.assertEqual(query.call_count, 1)
        self.visible.assert_not_called()
        self.assert_actions("present", "cleanup")

    def test_verify_and_cleanup_refusal_keeps_barrier(self):
        def refuse(endpoint, body, signature):
            self.accept(endpoint, body, signature)
            return 204 if self.messages[-1]["action"] == "present" else 409

        self.post.side_effect = refuse
        with patch.object(hook.doh, "query", return_value=True):
            with self.assertRaises(RuntimeError):
                self.invoke_doh()
        self.assert_actions("present", "verify", "cleanup")
        self.assertTrue(self.pending.exists())
        with self.assertRaises(RuntimeError):
            self.invoke("auth")
        self.assertEqual(self.post.call_count, 3)
        self.visible.assert_not_called()

    def test_propagation_timeout_cleans_up_and_returns_failure(self):
        self.visible.side_effect = lambda server, name, value: server != SERVERS[-1]
        with self.assertRaises(RuntimeError):
            self.invoke("auth")
        self.assert_actions("present", "cleanup")
        self.assertFalse(self.pending.exists())

    def test_failed_cleanup_keeps_barrier_until_same_job_succeeds(self):
        self.invoke("auth")
        marker = self.pending.read_bytes()
        self.post.side_effect = None
        self.post.return_value = 503
        with self.assertRaises(RuntimeError):
            self.invoke("cleanup")
        self.assertEqual(self.pending.read_bytes(), marker)
        self.post.side_effect = self.accept
        self.invoke("cleanup")
        self.assertFalse(self.pending.exists())

    def test_another_job_cannot_overwrite_or_remove_an_existing_marker(self):
        self.invoke("auth")
        marker = self.pending.read_bytes()
        self.value = secrets.token_urlsafe(32)
        for action in ("auth", "cleanup"):
            with self.assertRaises(RuntimeError):
                self.invoke(action)
            self.assertEqual(self.pending.read_bytes(), marker)
        self.assertEqual(self.post.call_count, 1)

    def test_lost_response_retries_same_job_with_new_nonce(self):
        def lost(*args):
            result = self.accept(*args)
            if len(self.messages) == 1:
                raise OSError("lost response")
            return result

        self.post.side_effect = lost
        self.invoke("auth")
        self.assert_actions("present", "present")

    def test_non_204_never_completes_authorization(self):
        for status in (200, 302, 403, 429):
            with self.subTest(status=status):
                self.post.side_effect = None
                self.post.return_value = status
                with self.assertRaises(RuntimeError):
                    self.invoke("auth")
                self.visible.assert_not_called()
                self.assertTrue(self.pending.is_file())
                self.pending.unlink()

    def test_mismatched_certbot_identifier_never_posts(self):
        with patch.object(hook, "read_config", return_value=DOMAIN), patch("os.geteuid", return_value=0), \
                patch.object(sys, "flags", isolated=True), patch.object(sys, "argv", ["hook", "auth"]), \
                patch.dict("os.environ", {"CERTBOT_DOMAIN": "other.example.test"}, clear=True):
            with self.assertRaises(ValueError):
                hook.main()
        self.post.assert_not_called()

    def test_invalid_validation_value_never_posts(self):
        self.value = "short"
        with self.assertRaises(ValueError):
            self.invoke("auth")
        self.post.assert_not_called()


class DeploymentTest(IsolatedTest):
    def setUp(self):
        super().setUp()
        self.base = self.root / "api-tls"
        self.config = self.root / "certbot"
        self.archive = self.config / "archive/qello-api"
        self.live = self.config / "live/qello-api"
        for directory in (self.base, self.live, self.archive):
            directory.mkdir(mode=0o700, parents=True)
        for name in ("fullchain", "privkey"):
            source = self.archive / (name + "1.pem")
            source.write_bytes(secrets.token_bytes(64))
            source.chmod(0o600)
            (self.live / (name + ".pem")).symlink_to("../../archive/qello-api/" + source.name)
        (self.base / "old").mkdir(mode=0o700)
        (self.base / "current").symlink_to("old")
        self.stub("deploy_hook.CONFIG", new=self.config)
        self.stub("deploy_hook.BASE", new=self.base)
        self.stub("deploy_hook.owner", return_value=True)
        self.rotate = self.stub("deploy_hook.rotate")

    def test_staged_pair_is_private_and_independent_of_the_lineage(self):
        deploy.deploy(self.live, DOMAIN)
        self.rotate.assert_called_once()
        directory = self.base / self.rotate.call_args.args[0]
        self.assertEqual(directory.parent, self.base)
        self.assertEqual(stat.S_IMODE(directory.stat().st_mode), 0o700)
        for filename in ("privkey.pem", "fullchain.pem"):
            staged = directory / filename
            self.assertFalse(staged.is_symlink())
            self.assertFalse(staged.samefile(self.live / filename))
            self.assertEqual(stat.S_IMODE(staged.stat().st_mode), 0o600)
            self.assertEqual(staged.read_bytes(), (self.live / filename).read_bytes())

    def test_pending_cleanup_blocks_staging_and_rotation(self):
        self.pending.touch(mode=0o600)
        before = set(self.base.iterdir())
        with self.assertRaises(RuntimeError):
            deploy.deploy(self.live, DOMAIN)
        self.assertTrue(self.pending.exists())
        self.assertEqual(set(self.base.iterdir()), before)
        self.rotate.assert_not_called()

    def test_failed_rotation_does_not_replace_active_link(self):
        self.rotate.side_effect = RuntimeError("rotation failed")
        with self.assertRaises(RuntimeError):
            deploy.deploy(self.live, DOMAIN)
        self.rotate.assert_called_once()
        self.assertEqual((self.base / "current").readlink(), Path("old"))

    def test_wrong_lineage_or_archive_target_is_rejected_before_rotation(self):
        other = self.config / "live/other"
        other.mkdir()
        with self.assertRaises((ValueError, PermissionError, OSError)):
            deploy.deploy(other, DOMAIN)
        key = self.live / "privkey.pem"
        key.unlink()
        key.symlink_to("../../archive/qello-api/fullchain1.pem")
        with self.assertRaises((ValueError, PermissionError, OSError)):
            deploy.deploy(self.live, DOMAIN)
        self.rotate.assert_not_called()
