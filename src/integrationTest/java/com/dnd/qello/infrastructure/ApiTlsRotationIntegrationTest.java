package com.dnd.qello.infrastructure;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <pre>
 * Created at: 2026-12-29T21:20:48+09:00
 * Source scenario: TEST-PLAN-GH-468-EDGE-INT-003
 * </pre>
 */
@Tag("deployment")
class ApiTlsRotationIntegrationTest {

	@TempDir
	Path temporary;

	private static final String CERTIFICATES = """
			import fcntl, hashlib, importlib.util, json, os, ssl, subprocess, sys
			from pathlib import Path
			from types import SimpleNamespace

			root = Path(sys.argv[1])
			spec = importlib.util.spec_from_file_location("rotation", "infra/modules/app-server/api_tls_rotate.py")
			rotation = importlib.util.module_from_spec(spec)
			sys.modules["rotation"] = rotation
			spec.loader.exec_module(rotation)
			host = "api.fixture.example.test"
			state = root / "runtime"
			data = root / "caddy"
			tls = data / "api-tls"
			for directory in (state, data, tls):
			    directory.mkdir(mode=0o700)
			lock = state / "lock"
			lock.touch(mode=0o600)
			current = tls / "current"
			pending = state / "api-tls.pending"
			def openssl(*args):
			    subprocess.run(["openssl", *args], cwd=root, capture_output=True, timeout=15, check=True)

			openssl("req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "7", "-subj", "/CN=FixtureCA",
			        "-keyout", "ca.key", "-out", "ca.pem", "-addext", "basicConstraints=critical,CA:TRUE",
			        "-addext", "keyUsage=critical,keyCertSign,cRLSign")
			rotation.CAFILE = str(root / "ca.pem")

			def issue(version, days="4"):
			    directory = tls / version
			    directory.mkdir(mode=0o700)
			    key = directory / "privkey.pem"
			    chain = directory / "fullchain.pem"
			    openssl("req", "-new", "-newkey", "rsa:2048", "-nodes", "-subj", "/CN=" + host,
			            "-keyout", key, "-out", "leaf.csr")
			    (root / "extensions").write_text(chr(10).join(["subjectAltName=DNS:" + host,
			        "extendedKeyUsage=serverAuth", "authorityKeyIdentifier=keyid"]))
			    openssl("x509", "-req", "-in", "leaf.csr", "-CA", "ca.pem", "-CAkey", "ca.key", "-CAcreateserial",
			            "-days", days, "-extfile", "extensions", "-out", chain)
			    key.chmod(0o600)
			    chain.chmod(0o600)
			    return ssl.PEM_cert_to_DER_cert(chain.read_text())

			old = issue("old")
			new = issue("new")
			current.symlink_to("old")
			""";

	private static final String RUNTIME = """
			config = SimpleNamespace(api=True, domain="fixture.example.test", cid="fixture")
			authority = tls / "client-ca.pem"
			authority.write_bytes((root / "ca.pem").read_bytes())
			authority.chmod(0o600)
			pin = root / "api-client-ca.sha256"
			digest = hashlib.sha256(ssl.PEM_cert_to_DER_cert(authority.read_text())).hexdigest()
			pin.write_text(digest + chr(10))
			pin.chmod(0o600)
			mounts = [{"Destination": "/data", "Type": "bind", "Source": str(data)}]
			drift = None
			def inspect(command, **options):
			    assert command == ["docker", "inspect", "--format", "{{json .Mounts}}", config.cid]
			    return SimpleNamespace(stdout=json.dumps(mounts).encode())

			def mounted_stat(command):
			    assert command[:-1] == ["docker", "exec", config.cid, "stat", "-Lc", "%d:%i"]
			    relative = Path(command[-1]).relative_to("/data/api-tls")
			    info = (tls / relative).stat()
			    return b"0:0" if relative == drift else f"{info.st_dev}:{info.st_ino}".encode()

			rotation.subprocess = SimpleNamespace(run=inspect, PIPE=subprocess.PIPE, DEVNULL=subprocess.DEVNULL)

			def assert_state(value):
			    assert value is config

			def ready(domain, strict):
			    assert domain == host and strict
			    return True

			runtime = SimpleNamespace(ROOT=root, CADDY_DATA=data, STATE=state, CLEAN_ENV={}, run=mounted_stat,
			                          root_owned=lambda info: True,
			                          checked_file=lambda path: path.read_bytes(), installed_tls=lambda: config,
			                          dual_domain=lambda domain: "api." + domain, tls_ready=ready, require_tls=assert_state)
			rotation.live_leaf = lambda domain: old
			calls = []
			def reload_caddy(rt, value, domain, expected):
			    assert rt is runtime and value is config and domain == host
			    assert pending.is_file()
			    assert expected == {"old": old, "new": new}[os.readlink(current)]
			    calls.append(expected)
			    if len(calls) <= failures:
			        raise RuntimeError("simulated reload failure")
			rotation.reload_caddy = reload_caddy
			""";

	@Test
	@DisplayName("GH468-INT003: 키·호스트·체인·잔여 기간이 맞지 않는 인증서는 교체 전에 거부한다")
	void rejectInvalidApiCertificate() throws Exception {
		run("""
				def reject(directory, domain):
				    try:
				        rotation.validate_pair(directory, domain)
				    except (ValueError, OSError, RuntimeError):
				        assert os.readlink(current) == "old"
				        return
				    raise AssertionError("invalid certificate accepted")

				candidate = tls / "new"
				assert rotation.validate_pair(candidate, host) == new
				reject(candidate, "other.example.test")
				issue("short", "1")
				reject(tls / "short", host)
				rotation.CAFILE = str(tls / "old/fullchain.pem")
				reject(candidate, host)
				rotation.CAFILE = str(root / "ca.pem")
				(candidate / "privkey.pem").write_bytes((tls / "old/privkey.pem").read_bytes())
				reject(candidate, host)
				""");
	}

	@Test
	@DisplayName("GH468-INT003: 지정한 단일 CA의 지문과 활성 인증서 마운트가 일치해야 교체를 허용한다")
	void requirePinnedClientAuthorityAndMountedFiles() throws Exception {
		run(RUNTIME + """
				def reject():
				    try:
				        rotation.verify_data_mount(runtime, config)
				    except ValueError:
				        return
				    raise AssertionError("unexpected trust or mount accepted")

				rotation.verify_data_mount(runtime, config)
				pin.write_text("0" * 64 + chr(10))
				reject()
				pin.write_text(digest + chr(10))
				certificate = authority.read_bytes()
				authority.write_bytes(certificate * 2)
				reject()
				authority.write_bytes(certificate)
				for name in ("client-ca.pem", "current/fullchain.pem", "current/privkey.pem"):
				    drift = Path(name)
				    reject()
				drift = None
				mounts.append({"Destination": "/data/api-tls", "Type": "bind", "Source": str(tls)})
				reject()
				mounts.pop()
				rotation.verify_data_mount(runtime, config)
				assert not calls and not pending.exists() and os.readlink(current) == "old"
				""");
	}

	@Test
	@DisplayName("GH468-INT003: 인증서 적용 후 교체 기록 삭제에 실패하면 복구 전까지 다음 교체를 차단한다")
	void keepRecoveryBarrierOnJournalFailure() throws Exception {
		run(RUNTIME + """
				failures = 0
				unlink = Path.unlink
				def fail_cleanup(path, *args, **kwargs):
				    if path == pending:
				        raise OSError("simulated journal cleanup failure")
				    return unlink(path, *args, **kwargs)

				Path.unlink = fail_cleanup
				for version in ("new", "old"):
				    try:
				        rotation.rotate(runtime, version)
				    except rotation.RecoveryRequired:
				        assert pending.read_text().splitlines() == ["old", "new"]
				        assert os.readlink(current) == "new" and calls == [new]
				    else:
				        raise AssertionError("journal failure ignored")
				    Path.unlink = unlink
				    rotation.live_leaf = lambda domain: new
				""");
	}

	@Test
	@DisplayName("GH468-INT003: 교체 실패 시 이전 버전을 복원하고 복원 실패 시 후속 교체를 차단한다")
	void recoverFailedApiCertificateRotation() throws Exception {
		run(RUNTIME + """
				for failures, error in ((1, rotation.RolledBack), (2, rotation.RecoveryRequired)):
				    calls.clear()
				    try:
				        rotation.rotate(runtime, "new")
				    except error:
				        pass
				    else:
				        raise AssertionError("reload failure ignored")
				    assert os.readlink(current) == "old" and calls == [new, old]
				    assert pending.exists() == (failures == 2)
				try:
				    rotation.rotate(runtime, "new")
				except rotation.RecoveryRequired:
				    assert calls == [new, old] and pending.exists()
				else:
				    raise AssertionError("pending recovery ignored")
				""");
	}

	@Test
	@DisplayName("GH468-INT003: 배포 잠금 경합 시 원본을 유지하고 정상 교체 후 동일 버전을 다시 적용하지 않는다")
	void rotateApiCertificateUnderLock() throws Exception {
		run(RUNTIME + """
				failures = 0
				with lock.open("rb") as stream:
				    fcntl.flock(stream, fcntl.LOCK_EX | fcntl.LOCK_NB)
				    try:
				        rotation.rotate(runtime, "new")
				    except BlockingIOError:
				        pass
				    else:
				        raise AssertionError("lock ignored")
				    assert not calls and not pending.exists() and os.readlink(current) == "old"
				assert rotation.rotate(runtime, "new") == "ROTATED"
				assert calls == [new] and not pending.exists() and os.readlink(current) == "new"
				rotation.live_leaf = lambda domain: new
				assert rotation.rotate(runtime, "new") == "UNCHANGED"
				assert calls == [new]
				""");
	}

	private void run(String scenario) throws Exception {
		Path log = temporary.resolve("test.log");
		ProcessBuilder builder = new ProcessBuilder("python3", "-I", "-B", "-c", CERTIFICATES + scenario,
				temporary.toString());
		String path = builder.environment().get("PATH");
		builder.environment().clear();
		builder.environment().put("PATH", path);
		builder.environment().put("HOME", temporary.toString());
		Process process = builder.redirectErrorStream(true).redirectOutput(log.toFile()).start();
		try {
			assertTrue(process.waitFor(90, TimeUnit.SECONDS));
			assertEquals(0, process.exitValue(), () -> readLog(log));
		} finally {
			process.descendants().forEach(ProcessHandle::destroyForcibly);
			process.destroyForcibly();
		}
	}

	private String readLog(Path log) {
		try {
			return Files.readString(log);
		} catch (java.io.IOException exception) {
			throw new java.io.UncheckedIOException(exception);
		}
	}
}
