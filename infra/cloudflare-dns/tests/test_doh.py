"""TEST-PLAN-GH-476-DOH-UNIT-001 and UNIT-002. Created at: 2026-12-29T23:48:00+09:00."""

import json
import secrets
import ssl
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.parse import parse_qs, urlsplit

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import doh

NAME = "_acme-challenge.api.sample.test"
VALUE = secrets.token_urlsafe(32)
QUESTION = {"name": NAME, "type": 16}
ANSWER = {**QUESTION, "data": '"' + VALUE + '"', "TTL": 60}


def response(**changes):
    message = {"Status": 0, "TC": False, "Question": [QUESTION], "Answer": [ANSWER]}
    return json.dumps({**message, **changes}).encode()


class ParsingTest(unittest.TestCase):
    def parse(self, body):
        return doh.parse(body, NAME, VALUE)

    def test_only_ascii_case_and_a_single_trailing_dot_are_normalized(self):
        dotted = NAME.upper() + "."
        for content in (VALUE, '"' + VALUE + '"'):
            self.assertTrue(self.parse(response(
                Question=[dict(QUESTION, name=dotted)],
                Answer=[dict(ANSWER, data='"another"'), dict(ANSWER, name=dotted, data=content)])))
        for name in (NAME + "..", NAME + ".other", " " + NAME, NAME.replace("a", "á")):
            with self.subTest(name=name), self.assertRaises(ValueError):
                self.parse(response(Answer=[dict(ANSWER, name=name)]))

    def test_negative_cache_and_other_valid_txt_are_not_success(self):
        for body in (response(Status=3, Answer=[]), response(Answer=[]),
                     response(Answer=[dict(ANSWER, data=VALUE[:-1])])):
            self.assertFalse(self.parse(body))

    def test_ambiguous_or_invalid_dns_data_is_fatal(self):
        for changes in (
            {"Status": True}, {"Status": 2}, {"Status": "0"}, {"TC": 0}, {"TC": True},
            {"Question": []}, {"Question": [QUESTION, QUESTION]},
            {"Question": [dict(QUESTION, type="16")]}, {"Question": [dict(QUESTION, name="other.test")]},
            {"Answer": [ANSWER, ANSWER]}, {"Authority": [{"type": 2}]},
            {"Answer": {}}, {"Answer": [None]}, {"Answer": [dict(ANSWER, type=16.0)]},
            {"Answer": [ANSWER, dict(ANSWER, type=5)]}, {"Answer": [ANSWER, dict(ANSWER, type=2)]},
            {"Answer": [dict(ANSWER, data=None)]}, {"Answer": [dict(ANSWER, data='"' + VALUE)]},
            {"Answer": [dict(ANSWER, data='"' + VALUE[:3] + '" "' + VALUE[3:] + '"')]},
        ):
            with self.subTest(fields=list(changes)), self.assertRaises(ValueError):
                self.parse(response(**changes))

    def test_missing_fields_duplicate_keys_and_malformed_input(self):
        body = response()
        for key in ("Status", "TC", "Question"):
            partial = json.loads(body)
            del partial[key]
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.parse(json.dumps(partial).encode())
        for invalid in (b"[]", b"not json", b"\xff", b'{"Status": 0,' + body[1:],
                        body.replace(b'"type": 16', b'"type": 16, "type": 16')):
            with self.assertRaises(ValueError):
                self.parse(invalid)


class TransportTest(unittest.TestCase):
    def activate(self, replacement):
        self.addCleanup(replacement.stop)
        return replacement.start()

    def setUp(self):
        for target in ("socket.socket.connect", "socket.getaddrinfo"):
            self.activate(patch(target, side_effect=AssertionError("unexpected network")))
        self.clock = self.activate(patch("time.monotonic", return_value=100.0))
        self.connection = self.activate(patch("http.client.HTTPSConnection"))
        self.client = self.connection.return_value
        self.reply = self.client.getresponse.return_value
        self.reply.status = 200
        self.reply.length = 0
        self.reply.getheader.return_value = None
        self.reply.read.return_value = response()

    def test_fixed_tls_origin_and_public_question_only(self):
        for provider, host, path in (("cloudflare", "cloudflare-dns.com", "/dns-query"),
                                     ("google", "dns.google", "/resolve")):
            self.connection.reset_mock()
            self.assertTrue(doh.query(provider, NAME, VALUE, 102))
            args, options = self.connection.call_args
            self.assertEqual(args[0], host)
            self.assertEqual(options["port"], 443)
            self.assertTrue(0 < options["timeout"] <= 2)
            self.assertTrue(options["context"].check_hostname)
            self.assertEqual(options["context"].verify_mode, ssl.CERT_REQUIRED)
            args, kwargs = self.client.request.call_args
            self.assertEqual(args[0], "GET")
            url = urlsplit(args[1])
            self.assertEqual((url.scheme, url.netloc, url.path), ("", "", path))
            fields = parse_qs(url.query)
            self.assertEqual(set(fields), {"name", "type"})
            self.assertIn(fields["name"], ([NAME], [NAME + "."]))
            self.assertIn(fields["type"], (["TXT"], ["16"]))
            self.assertNotIn(VALUE, str(self.client.request.call_args))
            self.assertFalse({"authorization", "cookie"} & {key.lower() for key in kwargs["headers"]})
            self.reply.read.assert_called_once_with(16385)
            self.client.close.assert_called_once()

    def test_http_error_redirect_and_oversize_are_fatal(self):
        for status in (204, 301, 302, 429, 500):
            self.reply.status = status
            with self.subTest(status=status), self.assertRaises(ValueError):
                doh.query("google", NAME, VALUE, 280)
        self.reply.status = 200
        self.reply.read.return_value = response().ljust(16385)
        with self.assertRaises(ValueError):
            doh.query("google", NAME, VALUE, 280)
        self.assertLessEqual(self.connection.call_args.kwargs["timeout"], 4)

    def test_late_body_and_incomplete_or_encoded_response_fail_closed(self):
        self.reply.length = 1
        with self.assertRaises(ValueError):
            doh.query("google", NAME, VALUE, 280)
        self.reply.length = 0
        self.reply.getheader.return_value = "gzip"
        with self.assertRaises(ValueError):
            doh.query("google", NAME, VALUE, 280)
        self.reply.getheader.return_value = None

        def late_body(limit):
            self.clock.return_value = 105.0
            return response()

        self.reply.read.side_effect = late_body
        self.assertFalse(doh.query("google", NAME, VALUE, 280))

    def test_transport_timeout_is_retryable_but_tls_failure_is_not(self):
        self.client.request.side_effect = TimeoutError()
        self.assertFalse(doh.query("cloudflare", NAME, VALUE, 280))
        self.client.request.side_effect = ssl.SSLCertVerificationError()
        with self.assertRaises(ValueError):
            doh.query("cloudflare", NAME, VALUE, 280)

    def test_unapproved_destination_and_expired_deadline_do_not_connect(self):
        with self.assertRaises(ValueError):
            doh.query("other.example.test", NAME, VALUE, 280)
        self.assertFalse(doh.query("google", NAME, VALUE, 100))
        self.connection.assert_not_called()
