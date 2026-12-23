/*
 * Created at: 2026-12-04T03:10:25+09:00
 * Source scenario: TEST-PLAN-GH-377-OPERATOR-OTP-INT-002, INT-007 through INT-010
 * Source scenario: TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION-INT-004
 *
 * import 수가 많아 클래스 선언 위에 두면 정책 검사 범위(첫 30줄)를 벗어나므로 여기에 배치.
 */
package com.dnd.qello;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.dnd.qello.auth.config.OperatorSeedProperties;
import com.dnd.qello.auth.config.OperatorSeedRunner;
import com.dnd.qello.auth.domain.LoginId;
import com.dnd.qello.auth.security.RawPassword;
import com.dnd.qello.auth.security.otp.OtpSecretProtector;
import com.dnd.qello.auth.security.otp.TotpCodeVerifier;
import com.dnd.qello.auth.security.otp.TotpSecret;
import com.dnd.qello.auth.service.OperatorOtpEnrollmentService;
import com.dnd.qello.auth.service.OperatorSeedService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

// #377: 비밀번호만 통과한 OTP 대기 세션의 제한, OTP 통과 뒤의 비밀번호 변경 단계, 미등록 운영자, secret 암호화 저장과
// 로그·접근 기록의 비밀값 부재를 실제 보안 체인과 PostgreSQL로 검증한다. OperatorLoginIntegrationTest와 같은 설정이라
// 컨텍스트를 공유한다.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "account-persistence"})
@ExtendWith(OutputCaptureExtension.class)
class OperatorOtpIntegrationTest extends PostgisContainerIntegrationTestSupport {

	private static final String REGION_CODE = "TEST-COUNTRY";
	private static final String LOGIN_ID = "qello-otp-admin";
	private static final String PASSWORD = "example-operator-password";
	private static final String NEW_PASSWORD = "Changed-Passw0rd-377";
	private static final String REPORT_CASES = "/api/v1/operator/report-cases";
	// OperatorTestAccounts.OTP_SECRET을 Base32로 푼 20바이트("Hello!" + DEADBEEF를 두 번).
	private static final byte[] OTP_SECRET_BYTES = HexFormat.of().parseHex(
			"48656c6c6f21deadbeef48656c6c6f21deadbeef");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private OperatorSeedService operatorSeedService;

	@Autowired
	private OperatorOtpEnrollmentService otpEnrollmentService;

	@Autowired
	private OtpSecretProtector otpSecretProtector;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private Clock clock;

	@Autowired
	private TransactionTemplate transactions;

	private long operatorUserId;
	private Csrf csrf;

	@BeforeEach
	void seedOperator() throws Exception {
		jdbcTemplate.update("DELETE FROM operator_access_log");
		jdbcTemplate.update("DELETE FROM operator_credential");
		jdbcTemplate.update("DELETE FROM user_account");
		jdbcTemplate.update("DELETE FROM region_code WHERE code = ?", REGION_CODE);
		jdbcTemplate.update("""
				INSERT INTO region_code (code, display_name, level)
				VALUES (?, 'Test Country', 'COUNTRY')
				""", REGION_CODE);
		operatorSeedService.seedIfAbsent(LoginId.of(LOGIN_ID), new RawPassword(PASSWORD), "otp-admin",
				REGION_CODE, "ko-KR", "Asia/Seoul");
		operatorUserId = jdbcTemplate.queryForObject(
				"SELECT user_id FROM operator_credential WHERE login_id = ?", Long.class, LOGIN_ID);
		csrf = issueCsrf();
	}

	@Test
	@DisplayName("INT-002: OTP 대기 세션은 운영자 API·비밀번호 변경이 403 AUT-APP-012이고 로그아웃만 된다")
	void otpPendingSessionIsRestricted() throws Exception {
		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
		OperatorTestAccounts.completePasswordChange(jdbcTemplate, LOGIN_ID);

		MvcResult loggedIn = mockMvc.perform(login())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(operatorUserId))
				.andExpect(jsonPath("$.data.otpRequired").value(true))
				.andExpect(jsonPath("$.data.passwordChangeRequired").doesNotExist())
				.andReturn();
		Cookie pending = sessionCookie(loggedIn);

		mockMvc.perform(get(REPORT_CASES).cookie(pending))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-012"));
		mockMvc.perform(withCsrf(post("/admin/password")).cookie(pending)
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
						Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-012"));
		mockMvc.perform(withCsrf(post("/admin/logout")).cookie(pending))
				.andExpect(status().isOk());
		mockMvc.perform(get(REPORT_CASES).cookie(pending))
				.andExpect(status().isUnauthorized());

		// 대기 세션의 거부된 호출과 로그아웃도 운영자 id와 함께 남는다(INT-008).
		assertThat(events()).containsExactly("LOGIN_SUCCEEDED POST /admin/login 200",
				"API_CALL GET " + REPORT_CASES + " 403", "API_CALL POST /admin/password 403",
				"LOGOUT POST /admin/logout 200");
	}

	@Test
	@DisplayName("INT-007: secret은 운영자 id에 묶인 암호문으로만 저장되고, 등록·로그인·OTP 동안 출력에 secret과 코드가 없다")
	void storesOnlyEncryptedSecretAndNeverPrintsIt(CapturedOutput output) throws Exception {
		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
		OperatorTestAccounts.completePasswordChange(jdbcTemplate, LOGIN_ID);
		byte[] stored = jdbcTemplate.queryForObject(
				"SELECT otp_secret_ciphertext FROM operator_credential WHERE user_id = ?", byte[].class,
				operatorUserId);

		assertThat(stored).isNotNull().isNotEqualTo(OTP_SECRET_BYTES);
		assertThat(indexOf(stored, OTP_SECRET_BYTES)).isNegative();
		assertThat(indexOf(stored, OperatorTestAccounts.OTP_SECRET.getBytes(StandardCharsets.US_ASCII))).isNegative();
		// 복호화한 secret의 원래 바이트는 패키지 밖으로 나오지 않는다. 같은 secret이면 모든 step의 코드가 같다.
		TotpSecret revealed = otpSecretProtector.reveal(stored, operatorUserId);
		for (long step : new long[]{0L, 1L, 59_000_000L, TotpCodeVerifier.stepAt(clock.instant())}) {
			assertThat(TotpCodeVerifier.codeAt(revealed, step)).isEqualTo(OperatorTestAccounts.codeAt(step));
		}

		Cookie pending = sessionCookie(mockMvc.perform(login()).andExpect(status().isOk()).andReturn());
		String wrongCode = wrongCode();
		mockMvc.perform(otp(pending, wrongCode)).andExpect(status().isBadRequest());
		String correctCode = OperatorTestAccounts.otpCode(jdbcTemplate, LOGIN_ID, clock);
		mockMvc.perform(otp(pending, correctCode)).andExpect(status().isOk());

		assertThat(output.getAll()).doesNotContain(OperatorTestAccounts.OTP_SECRET, wrongCode, correctCode);
		String allRows = objectMapper.writeValueAsString(
				jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id"));
		assertThat(allRows).doesNotContain(OperatorTestAccounts.OTP_SECRET, wrongCode, correctCode);
	}

	@Test
	@DisplayName("INT-008: OTP 성공·불일치가 운영자 id와 함께 OTP_SUCCEEDED·OTP_FAILED로 남고 /admin/otp의 API_CALL 행은 없다")
	void recordsOtpOutcomesWithoutDuplicateApiCall() throws Exception {
		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
		OperatorTestAccounts.completePasswordChange(jdbcTemplate, LOGIN_ID);
		Cookie pending = sessionCookie(mockMvc.perform(login()).andExpect(status().isOk()).andReturn());

		mockMvc.perform(otp(pending, wrongCode()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-011"));
		mockMvc.perform(otp(pending, OperatorTestAccounts.otpCode(jdbcTemplate, LOGIN_ID, clock)))
				.andExpect(status().isOk());

		assertThat(events()).containsExactly("LOGIN_SUCCEEDED POST /admin/login 200",
				"OTP_FAILED POST /admin/otp 400", "OTP_SUCCEEDED POST /admin/otp 200");
		List<Map<String, Object>> otpRows = jdbcTemplate.queryForList(
				"SELECT * FROM operator_access_log WHERE event_type LIKE 'OTP_%' ORDER BY id");
		assertThat(otpRows).allSatisfy(row -> assertThat(row).containsEntry("operator_user_id", operatorUserId));
		assertThat(otpRows).extracting(row -> row.get("result_code")).containsExactly("AUT-APP-011", null);
	}

	@Test
	@DisplayName("INT-009: 초기 비밀번호 운영자는 OTP 뒤 변경 필요 세션이 되고, 변경하면 운영자 API가 200이다")
	void otpThenPasswordChangeUnlocksOperatorApi() throws Exception {
		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
		Cookie pending = sessionCookie(mockMvc.perform(login()).andExpect(status().isOk()).andReturn());

		Cookie restricted = sessionCookie(mockMvc.perform(
				otp(pending, OperatorTestAccounts.otpCode(jdbcTemplate, LOGIN_ID, clock)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(operatorUserId))
				.andExpect(jsonPath("$.data.passwordChangeRequired").value(true))
				.andReturn());
		mockMvc.perform(get(REPORT_CASES).cookie(restricted))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-008"));
		Cookie full = sessionCookie(mockMvc.perform(withCsrf(post("/admin/password")).cookie(restricted)
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
						Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
				.andExpect(status().isOk())
				.andReturn());

		mockMvc.perform(get(REPORT_CASES).cookie(full)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("INT-010: OTP를 등록하지 않은 운영자는 비밀번호가 맞아도 403 AUT-APP-013이고 세션을 받지 못한다")
	void notEnrolledOperatorCannotLogIn() throws Exception {
		jdbcTemplate.update("UPDATE operator_credential SET failed_attempt_count = 1 WHERE user_id = ?",
				operatorUserId);

		MvcResult rejected = mockMvc.perform(login())
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-013"))
				.andReturn();

		Cookie session = rejected.getResponse().getCookie("SESSION");
		if (session != null) {
			mockMvc.perform(get(REPORT_CASES).cookie(session)).andExpect(status().isUnauthorized());
		}
		mockMvc.perform(get(REPORT_CASES)).andExpect(status().isUnauthorized());
		assertThat(jdbcTemplate.queryForObject(
				"SELECT failed_attempt_count FROM operator_credential WHERE user_id = ?", Integer.class,
				operatorUserId)).isEqualTo(1);
		List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM operator_access_log");
		assertThat(rows).singleElement().satisfies(row -> assertThat(row)
				.containsEntry("event_type", "LOGIN_FAILED")
				.containsEntry("operator_user_id", operatorUserId)
				.containsEntry("http_status", 403)
				.containsEntry("result_code", "AUT-APP-013"));
	}

	@Test
	@DisplayName("GH428-INT004: 새 시드로 대상 운영자의 OTP만 재등록하고 기존 비밀번호와 같은 step 재사용 차단을 보존한다")
	void reenrollsOnlyTheApprovedOperatorWithTheReissuedSeed(CapturedOutput output) throws Exception {
		String loginId = "fixture-operator-428";
		String passwordA = "Fixture-Seed-A428";
		String passwordB = "Fixture-Seed-B428";
		String changedPassword = "Fixture-Changed-428";
		String encodedA = "MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U";
		String encodedB = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
		TotpSecret secretA = TotpSecret.fromBase32(encodedA);
		TotpSecret secretB = TotpSecret.fromBase32(encodedB);
		var seedA = new OperatorSeedProperties(true, loginId, passwordA, "otp-recovery",
				REGION_CODE, "ko-KR", "Asia/Seoul", encodedA);
		var seedB = new OperatorSeedProperties(true, loginId, passwordB, "otp-recovery",
				REGION_CODE, "ko-KR", "Asia/Seoul", encodedB);

		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
		var control = credential(LOGIN_ID);
		assertThat(control.get("otp_secret_ciphertext") != null).isTrue();
		assertThat(jdbcTemplate.queryForList("SELECT user_id FROM operator_credential WHERE login_id = ?", loginId))
				.isEmpty();
		assertOperatorCounts(1);

		EnrolledOperator enrolled = enrollAndChangePassword(seedA, secretA, changedPassword);
		clearAndReenroll(seedB, enrolled, control);
		ReissuedCodes codes = verifyReissuedOtp(enrolled, secretA, secretB);

		assertCredentialMatches(credential(LOGIN_ID), control);
		var finalAudit = jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id");
		assertThat(finalAudit.containsAll(enrolled.audit())).as("기존 감사 행 보존").isTrue();
		String auditText = objectMapper.writeValueAsString(finalAudit);
		String logText = output.getAll();
		for (String value : List.of(passwordA, passwordB, changedPassword, encodedA, encodedB,
				enrolled.initialCode(), codes.oldCode(), codes.newCode())) {
			assertThat(logText.contains(value) || auditText.contains(value))
					.as("합성 입력과 OTP 코드가 출력 또는 감사 로그에 남지 않음").isFalse();
		}
	}

	private EnrolledOperator enrollAndChangePassword(OperatorSeedProperties seedA, TotpSecret secretA,
			String changedPassword) throws Exception {
		String loginId = seedA.loginId();
		String passwordA = seedA.password();
		runSeed(seedA, "created=true otpEnrolled=true");
		assertOperatorCounts(2);
		var initial = credential(loginId);
		long userId = (Long) initial.get("user_id");
		assertThat(userId).isNotEqualTo(operatorUserId);
		assertThat(initial.get("otp_secret_ciphertext") != null).isTrue();
		Cookie pending = pendingOtp(loginId, passwordA, userId);
		long initialStep = TotpCodeVerifier.stepAt(clock.instant()) + 1;
		String initialCode = TotpCodeVerifier.codeAt(secretA, initialStep);
		Cookie restricted = sessionCookie(mockMvc.perform(otp(pending, initialCode))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(userId))
				.andExpect(jsonPath("$.data.passwordChangeRequired").value(true))
				.andReturn());
		mockMvc.perform(withCsrf(post("/admin/password")).cookie(restricted)
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
						Map.of("currentPassword", passwordA, "newPassword", changedPassword))))
				.andExpect(status().isOk());
		var before = credential(loginId);
		assertThat(before.get("password_hash").equals(initial.get("password_hash"))).isFalse();
		assertThat(before.get("password_change_required")).isEqualTo(false);
		assertThat(before.get("otp_last_used_step")).isEqualTo(initialStep);
		var audit = jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id");
		assertThat(audit.isEmpty()).isFalse();
		return new EnrolledOperator(loginId, userId, changedPassword, before, audit, initialCode);
	}

	private void clearAndReenroll(OperatorSeedProperties seedB, EnrolledOperator enrolled, Map<String, Object> control)
			throws Exception {
		String loginId = enrolled.loginId();
		long userId = enrolled.userId();
		String changedPassword = enrolled.changedPassword();
		var before = enrolled.credential();
		var audit = enrolled.audit();
		runSeed(seedB, "created=false otpEnrolled=false");
		assertOperatorCounts(2);
		assertCredentialMatches(credential(loginId), before);

		clearOtpRegistration(userId, LOGIN_ID, 0);
		assertCredentialMatches(credential(loginId), before);
		assertCredentialMatches(credential(LOGIN_ID), control);
		clearOtpRegistration(userId, loginId, 1);
		var cleared = credential(loginId);
		var expectedCleared = new java.util.LinkedHashMap<>(before);
		expectedCleared.put("otp_secret_ciphertext", null);
		expectedCleared.put("otp_last_used_step", null);
		assertCredentialMatches(cleared, expectedCleared);
		assertCredentialMatches(credential(LOGIN_ID), control);
		assertThat(jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id").equals(audit)).isTrue();
		mockMvc.perform(login(loginId, changedPassword))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-013"));

		runSeed(seedB, "created=false otpEnrolled=true");
		var reenrolled = credential(loginId);
		assertThat(reenrolled.get("user_id")).isEqualTo(userId);
		assertThat(reenrolled.get("password_hash").equals(before.get("password_hash"))).isTrue();
		assertThat(reenrolled.get("password_change_required")).isEqualTo(false);
		assertThat(reenrolled.get("otp_secret_ciphertext") != null).isTrue();
		assertThat(reenrolled.get("otp_last_used_step")).isNull();
		runSeed(seedB, "created=false otpEnrolled=false");
		assertCredentialMatches(credential(loginId), reenrolled);
		assertOperatorCounts(2);
	}

	private ReissuedCodes verifyReissuedOtp(EnrolledOperator enrolled, TotpSecret secretA, TotpSecret secretB)
			throws Exception {
		String loginId = enrolled.loginId();
		long userId = enrolled.userId();
		String changedPassword = enrolled.changedPassword();
		Cookie pending = pendingOtp(loginId, changedPassword, userId);
		long step = TotpCodeVerifier.stepAt(clock.instant()) + 1;
		String oldCode = TotpCodeVerifier.codeAt(secretA, step);
		String newCode = TotpCodeVerifier.codeAt(secretB, step);
		// step - 1부터 step + 1까지 시간이 이동해도 두 입력의 판정과 B의 일치 step이 같아야 한다.
		for (long candidate = step - 2; candidate <= step + 2; candidate++) {
			String candidateCode = TotpCodeVerifier.codeAt(secretB, candidate);
			assertThat(oldCode.equals(candidateCode)).as("이전 입력과 새 입력의 코드 충돌").isFalse();
			if (candidate != step) {
				assertThat(newCode.equals(candidateCode)).as("새 입력의 step 간 코드 충돌").isFalse();
			}
		}
		mockMvc.perform(otp(pending, oldCode))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-011"));
		mockMvc.perform(otp(pending, newCode))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(userId))
				.andExpect(jsonPath("$.data.passwordChangeRequired").value(false));
		Cookie replay = pendingOtp(loginId, changedPassword, userId);
		mockMvc.perform(otp(replay, newCode))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-011"));
		assertThat(TotpCodeVerifier.stepAt(clock.instant())).as("재사용 시에도 발급 step이 허용 창 안")
				.isBetween(step - 1, step + 1);
		assertThat(credential(loginId).get("otp_last_used_step")).isEqualTo(step);
		return new ReissuedCodes(oldCode, newCode);
	}

	private record EnrolledOperator(String loginId, long userId, String changedPassword,
			Map<String, Object> credential, List<Map<String, Object>> audit, String initialCode) {
	}

	private record ReissuedCodes(String oldCode, String newCode) {
	}

	private void runSeed(OperatorSeedProperties properties, String expected) {
		Logger logger = (Logger) LoggerFactory.getLogger(OperatorSeedRunner.class);
		ListAppender<ILoggingEvent> logs = new ListAppender<>();
		logs.start();
		logger.addAppender(logs);
		try {
			new OperatorSeedRunner(operatorSeedService, otpEnrollmentService, properties).run(null);
			// 전체 스위트에서는 observability 프로필의 JSON 콘솔 형식이 적용될 수 있다.
			assertThat(logs.list.size()).isEqualTo(1);
			String message = "operator seed finished for loginId=" + properties.loginId() + " " + expected;
			assertThat(logs.list.getFirst().getFormattedMessage().equals(message))
					.as("runner 결과: " + expected).isTrue();
		} finally {
			logger.detachAppender(logs);
			logs.stop();
		}
	}

	private Cookie pendingOtp(String loginId, String password, long userId) throws Exception {
		return sessionCookie(mockMvc.perform(login(loginId, password))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(userId))
				.andExpect(jsonPath("$.data.otpRequired").value(true))
				.andReturn());
	}

	private Map<String, Object> credential(String loginId) {
		return jdbcTemplate.queryForMap("SELECT * FROM operator_credential WHERE login_id = ?", loginId);
	}

	private static void assertCredentialMatches(Map<String, Object> actual, Map<String, Object> expected) {
		assertThat(actual.keySet()).isEqualTo(expected.keySet());
		for (var entry : expected.entrySet()) {
			assertThat(Objects.deepEquals(actual.get(entry.getKey()), entry.getValue()))
					.as("credential 필드 보존: " + entry.getKey()).isTrue();
		}
	}

	private void assertOperatorCounts(int count) {
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_account", Integer.class)).isEqualTo(count);
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM operator_credential", Integer.class))
				.isEqualTo(count);
	}

	private void clearOtpRegistration(long userId, String loginId, int expectedCount) {
		transactions.executeWithoutResult(transaction -> {
			var locked = jdbcTemplate.queryForList("""
					SELECT user_id FROM operator_credential
					WHERE user_id = ? AND login_id = ? AND otp_secret_ciphertext IS NOT NULL
					FOR UPDATE
					""", Long.class, userId, loginId);
			if (locked.size() != 1) {
				transaction.setRollbackOnly();
				assertThat(locked).isEmpty();
				assertThat(expectedCount).isZero();
				return;
			}
			int updated = jdbcTemplate.update("""
					UPDATE operator_credential SET otp_secret_ciphertext = NULL, otp_last_used_step = NULL
					WHERE user_id = ?
					""", locked.getFirst());
			if (updated != 1 || expectedCount != 1) {
				transaction.setRollbackOnly();
			}
			assertThat(updated).isEqualTo(expectedCount);
		});
	}

	private List<String> events() {
		return jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id").stream()
				.map(row -> row.get("event_type") + " " + row.get("http_method") + " " + row.get("request_path") + " "
						+ row.get("http_status"))
				.toList();
	}

	// 허용 창(현재 ±1 step) 밖의 코드.
	private String wrongCode() {
		long current = TotpCodeVerifier.stepAt(clock.instant());
		for (long step = current + 10;; step++) {
			String candidate = OperatorTestAccounts.codeAt(step);
			if (!candidate.equals(OperatorTestAccounts.codeAt(current - 1))
					&& !candidate.equals(OperatorTestAccounts.codeAt(current))
					&& !candidate.equals(OperatorTestAccounts.codeAt(current + 1))) {
				return candidate;
			}
		}
	}

	private MockHttpServletRequestBuilder login() {
		return login(LOGIN_ID, PASSWORD);
	}

	private MockHttpServletRequestBuilder login(String loginId, String password) {
		return withCsrf(post("/admin/login"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"loginId\":\"%s\",\"password\":\"%s\"}".formatted(loginId, password));
	}

	private MockHttpServletRequestBuilder otp(Cookie session, String code) {
		return withCsrf(post("/admin/otp"))
				.cookie(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(OperatorTestAccounts.otpBody(code));
	}

	// spring-security-test의 csrf() post-processor를 쓰지
	// 않는다(OperatorLoginIntegrationTest 주석과 같은 이유).
	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
		return request.header(csrf.headerName(), csrf.token()).cookie(csrf.cookies());
	}

	private Csrf issueCsrf() throws Exception {
		MvcResult issued = mockMvc.perform(get("/admin/csrf")).andExpect(status().isOk()).andReturn();
		JsonNode data = objectMapper.readTree(issued.getResponse().getContentAsString()).get("data");
		return new Csrf(data.get("headerName").asText(), data.get("token").asText(),
				issued.getResponse().getCookies());
	}

	private static Cookie sessionCookie(MvcResult result) {
		Cookie session = result.getResponse().getCookie("SESSION");
		assertThat(session).as("SESSION 쿠키").isNotNull();
		return session;
	}

	private static int indexOf(byte[] haystack, byte[] needle) {
		for (int start = 0; start + needle.length <= haystack.length; start++) {
			if (Arrays.equals(haystack, start, start + needle.length, needle, 0, needle.length)) {
				return start;
			}
		}
		return -1;
	}

	private record Csrf(String headerName, String token, Cookie[] cookies) {
	}
}
