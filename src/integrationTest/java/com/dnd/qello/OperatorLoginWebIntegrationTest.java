/*
 * Created at: 2026-12-23T13:26:00+09:00
 * Source scenario: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-001 through INT-009
 */
package com.dnd.qello;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dnd.qello.auth.domain.LoginId;
import com.dnd.qello.auth.security.RawPassword;
import com.dnd.qello.auth.service.OperatorOtpEnrollmentService;
import com.dnd.qello.auth.service.OperatorSeedService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// #427: 운영자 로그인 웹 화면의 경로 최소 개방, 보안 헤더(CSP 등), 서버 초기 상태 동기화,
// 쿠키·CSRF 연쇄 흐름, 접근 기록(#375) 무오염, 세션 만료 복구, 로그·응답 비밀값 부재를 실제
// 보안 체인과 PostgreSQL로 검증한다. 기존 로그인 통합 테스트와 컨텍스트를 공유한다.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "account-persistence"})
@ExtendWith(OutputCaptureExtension.class)
class OperatorLoginWebIntegrationTest extends PostgisContainerIntegrationTestSupport {

	private static final String REGION_CODE = "TEST-GH427";
	private static final String LOGIN_ID = "qello-web-admin";
	private static final String PASSWORD = "example-operator-password";
	private static final String NEW_PASSWORD = "example-rotated-Pass427!";
	private static final String REPORT_CASES = "/api/v1/operator/report-cases";
	private static final String MANUAL_REVIEW_CASES = "/admin/filtering/manual-review-cases";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private OperatorSeedService operatorSeedService;

	@Autowired
	private OperatorOtpEnrollmentService otpEnrollmentService;

	@Autowired
	private Clock clock;

	@Autowired
	private ObjectMapper objectMapper;

	@BeforeEach
	void seedOperator() {
		jdbcTemplate.update("DELETE FROM SPRING_SESSION");
		jdbcTemplate.update("DELETE FROM operator_access_log");
		jdbcTemplate.update("DELETE FROM operator_credential");
		jdbcTemplate.update("DELETE FROM user_account");
		jdbcTemplate.update("DELETE FROM region_code WHERE code = ?", REGION_CODE);
		jdbcTemplate.update("""
				INSERT INTO region_code (code, display_name, level)
				VALUES (?, 'GH427 Test Country', 'COUNTRY')
				""", REGION_CODE);
		operatorSeedService.seedIfAbsent(
				LoginId.of(LOGIN_ID), new RawPassword(PASSWORD), "web-admin",
				REGION_CODE, "ko-KR", "Asia/Seoul");
		OperatorTestAccounts.enrollOtp(otpEnrollmentService, LOGIN_ID);
	}

	@Test
	@DisplayName("INT-001: 인증 없이 열린 GET 3경로만 HTML·CSS·JS로 200 응답한다")
	void publicLoginWebGetPathsAreAccessible() throws Exception {
		MvcResult html = mockMvc.perform(get("/admin/login"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
				.andReturn();
		assertThat(html.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.contains("data-initial-state=\"anonymous\"")
				.contains("운영자 로그인");

		mockMvc.perform(get("/admin/login/login.css"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("text/css"));

		mockMvc.perform(get("/admin/login/login.js"))
				.andExpect(status().isOk())
				.andExpect(
						header().string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("javascript")));
	}

	@Test
	@DisplayName("INT-002: 허용한 GET 3경로 외 경로·메서드와 기존 운영자 API 권한 규칙은 그대로 막힌다")
	void unpermittedPathsAndMethodsRemainBlocked() throws Exception {
		for (String path : List.of(
				"/admin/login/",
				"/admin/login/unknown.js",
				"/admin/login.html",
				"/admin-web/login.html",
				MANUAL_REVIEW_CASES,
				REPORT_CASES,
				"/")) {
			mockMvc.perform(get(path))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.errorDetail.code").value("CMN-VAL-003"));
		}

		Csrf csrf = issueCsrf();
		mockMvc.perform(withCsrf(post("/admin/login/login.css"), csrf))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(withCsrf(delete("/admin/login"), csrf))
				.andExpect(status().isUnauthorized());

		// 앱 사용자 인증(ROLE_USER)으로는 /admin/**·/api/v1/operator/**에 접근할 수 없다.
		mockMvc.perform(get(MANUAL_REVIEW_CASES)
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("CMN-DOM-001"));
		mockMvc.perform(get(REPORT_CASES)
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("CMN-DOM-001"));
		mockMvc.perform(get(REPORT_CASES)
				.header(HttpHeaders.AUTHORIZATION, "Bearer synthetic-app-token"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errorDetail.code").value("CMN-VAL-003"));

		// OTP 대기 세션과 비밀번호 변경 필요 세션의 기존 403 코드가 그대로 유지된다.
		Cookie pending = login(csrf, "192.0.2.41");
		mockMvc.perform(get(REPORT_CASES).cookie(pending))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-012"));
		mockMvc.perform(get("/admin/login/unknown.js").cookie(pending))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-012"));

		Cookie passwordRequired = verifyOtp(pending, csrf, "192.0.2.41");
		mockMvc.perform(get(REPORT_CASES).cookie(passwordRequired))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-008"));
		mockMvc.perform(get(MANUAL_REVIEW_CASES).cookie(passwordRequired))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-008"));
	}

	@Test
	@DisplayName("INT-003: 로그인 화면과 정적 자산 응답에 CSP·Referrer-Policy·Permissions-Policy·X-Frame-Options·no-store가 설정된다")
	void responsesIncludeStrictSecurityHeaders() throws Exception {
		for (String path : List.of("/admin/login", "/admin/login/login.css", "/admin/login/login.js")) {
			MvcResult result = mockMvc.perform(get(path))
					.andExpect(status().isOk())
					.andExpect(header().string("X-Frame-Options", "DENY"))
					.andExpect(header().string("X-Content-Type-Options", "nosniff"))
					.andExpect(header().string("Referrer-Policy", "no-referrer"))
					.andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=()"))
					.andReturn();

			String csp = result.getResponse().getHeader("Content-Security-Policy");
			assertThat(csp)
					.isNotNull()
					.contains("default-src 'none'")
					.contains("script-src 'self'")
					.contains("style-src 'self'")
					.contains("connect-src 'self'")
					.contains("frame-ancestors 'none'")
					.contains("object-src 'none'")
					.doesNotContain("unsafe-inline")
					.doesNotContain("unsafe-eval");
			assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
					.contains("no-store");
		}
	}

	@Test
	@DisplayName("INT-004: 익명 GET은 세션을 만들지 않고, 각 인증 단계 쿠키로 새로고침하면 서버 권한에 맞는 초기 상태를 반환한다")
	void initialStateMatchesCurrentSessionWithoutCreatingAnonymousSession() throws Exception {
		mockMvc.perform(get("/admin/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-initial-state=\"anonymous\"")));
		assertThat(sessionCount()).isZero();

		Csrf csrf = issueCsrf();
		Cookie pending = login(csrf, "192.0.2.42");
		assertInitialState(pending, "otp-pending");

		Cookie passwordRequired = verifyOtp(pending, csrf, "192.0.2.42");
		assertInitialState(passwordRequired, "password-change-required");

		Cookie authenticated = changePassword(passwordRequired, csrf, "192.0.2.42");
		assertInitialState(authenticated, "authenticated");
	}

	@Test
	@DisplayName("INT-005: 화면 GET → CSRF → 로그인 → OTP → 완료 → 로그아웃 흐름이 세션 재발급과 함께 이어진다")
	void completeLoginOtpLogoutWebFlow() throws Exception {
		OperatorTestAccounts.completePasswordChange(jdbcTemplate, LOGIN_ID);

		mockMvc.perform(get("/admin/login")).andExpect(status().isOk());
		Csrf initialCsrf = issueCsrf();

		Cookie pending = login(initialCsrf, "192.0.2.43");
		Csrf afterLoginCsrf = issueCsrf();
		Cookie authenticated = verifyOtp(pending, afterLoginCsrf, "192.0.2.43");

		assertThat(authenticated.getValue()).isNotEqualTo(pending.getValue());
		assertInitialState(authenticated, "authenticated");
		mockMvc.perform(get(REPORT_CASES).cookie(authenticated)).andExpect(status().isOk());

		Csrf beforeLogoutCsrf = issueCsrf();
		mockMvc.perform(withCsrf(post("/admin/logout"), beforeLogoutCsrf)
				.cookie(authenticated)
				.with(from("192.0.2.43")))
				.andExpect(status().isOk());

		assertInitialState(authenticated, "anonymous");
		mockMvc.perform(get(REPORT_CASES).cookie(authenticated)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("INT-006: 초기 비밀번호 세션은 변경 완료 전까지 password-change-required로 고정되고 변경 후 세션 재발급과 함께 완료 상태가 된다")
	void forcedPasswordChangeLocksStateUntilPasswordUpdated() throws Exception {
		Csrf csrf = issueCsrf();
		Cookie pending = login(csrf, "192.0.2.44");
		Cookie restricted = verifyOtp(pending, csrf, "192.0.2.44");

		assertInitialState(restricted, "password-change-required");
		mockMvc.perform(get(REPORT_CASES).cookie(restricted))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.errorDetail.code").value("AUT-APP-008"));

		Cookie rotated = changePassword(restricted, issueCsrf(), "192.0.2.44");

		assertThat(rotated.getValue()).isNotEqualTo(restricted.getValue());
		assertInitialState(restricted, "anonymous");
		assertInitialState(rotated, "authenticated");
		mockMvc.perform(get(REPORT_CASES).cookie(rotated)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("INT-007: 모든 세션 단계의 화면·정적 자산 GET은 접근 기록(#375)에 남지 않고 기존 기록 대상과 타 메서드는 유지된다")
	void loginWebGetRequestsDoNotPolluteOperatorAccessLog() throws Exception {
		performWebAssets(null, "192.0.2.45");
		Csrf csrf = issueCsrf();

		Cookie pending = login(csrf, "192.0.2.45");
		performWebAssets(pending, "192.0.2.45");

		Cookie restricted = verifyOtp(pending, csrf, "192.0.2.45");
		performWebAssets(restricted, "192.0.2.45");

		Cookie authenticated = changePassword(restricted, csrf, "192.0.2.45");
		performWebAssets(authenticated, "192.0.2.45");

		mockMvc.perform(get(REPORT_CASES).cookie(authenticated).with(from("192.0.2.45")))
				.andExpect(status().isOk());
		int deleteStatus = mockMvc.perform(withCsrf(delete("/admin/login"), csrf)
				.cookie(authenticated)
				.with(from("192.0.2.45")))
				.andReturn()
				.getResponse()
				.getStatus();
		assertThat(deleteStatus).isGreaterThanOrEqualTo(400);
		mockMvc.perform(withCsrf(post("/admin/logout"), csrf).cookie(authenticated).with(from("192.0.2.45")))
				.andExpect(status().isOk());

		List<String> recorded = jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id").stream()
				.map(row -> row.get("event_type") + " " + row.get("http_method") + " " + row.get("request_path")
						+ " " + row.get("http_status"))
				.toList();

		assertThat(recorded).containsExactly(
				"LOGIN_SUCCEEDED POST /admin/login 200",
				"OTP_SUCCEEDED POST /admin/otp 200",
				"API_CALL POST /admin/password 200",
				"API_CALL GET " + REPORT_CASES + " 200",
				"API_CALL DELETE /admin/login " + deleteStatus,
				"LOGOUT POST /admin/logout 200");
	}

	@Test
	@DisplayName("INT-008: 만료된 세션 쿠키로 화면 GET을 호출하면 anonymous로 복구하고 보호 POST는 401이며 로그인 실패는 계정을 구분하지 않는다")
	void expiredSessionRecoversToAnonymousAndFailedLoginsStayIndistinguishable() throws Exception {
		OperatorTestAccounts.completePasswordChange(jdbcTemplate, LOGIN_ID);
		Csrf csrf = issueCsrf();

		Cookie absoluteExpired = verifyOtp(login(csrf, "192.0.2.46"), csrf, "192.0.2.46");
		ageSession(absoluteExpired, Duration.ofHours(12).plusMinutes(1));

		assertInitialState(absoluteExpired, "anonymous");
		assertThat(sessionRows(absoluteExpired)).isZero();

		Cookie idleExpired = verifyOtp(login(csrf, "192.0.2.47"), csrf, "192.0.2.47");
		idleSession(idleExpired, Duration.ofHours(8).plusMinutes(1));

		mockMvc.perform(withCsrf(post("/admin/password"), csrf)
				.cookie(idleExpired)
				.with(from("192.0.2.47"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
						Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errorDetail.code").value("CMN-VAL-003"));

		String unknownBody = mockMvc.perform(withCsrf(post("/admin/login"), csrf)
				.with(from("192.0.2.48"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("loginId", "unknown-admin", "password", PASSWORD))))
				.andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		String wrongPasswordBody = mockMvc.perform(withCsrf(post("/admin/login"), csrf)
				.with(from("192.0.2.48"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("loginId", LOGIN_ID, "password", "wrong-password"))))
				.andExpect(status().isUnauthorized())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

		assertThat(withoutTimestamp(unknownBody)).isEqualTo(withoutTimestamp(wrongPasswordBody));
		assertThat(unknownBody).contains("AUT-APP-001");
	}

	@Test
	@DisplayName("INT-009: 화면·정적 자산·API 응답·서버 로그·접근 기록 어디에도 비밀번호·OTP·secret·XSRF 원문이 없다")
	void neverExposesSecretsAcrossWebResponsesLogsOrAccessLog(CapturedOutput output) throws Exception {
		Csrf csrf = issueCsrf();
		String rawCsrfCookie = Arrays.stream(csrf.cookies())
				.filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
				.map(Cookie::getValue)
				.findFirst()
				.orElseThrow();

		String html = mockMvc.perform(get("/admin/login")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		String css = mockMvc.perform(get("/admin/login/login.css")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		String js = mockMvc.perform(get("/admin/login/login.js")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

		Cookie pending = login(csrf, "192.0.2.49");
		String otpCode = OperatorTestAccounts.otpCode(jdbcTemplate, LOGIN_ID, clock);
		MvcResult otpResult = mockMvc.perform(withCsrf(post("/admin/otp"), csrf)
				.cookie(pending)
				.with(from("192.0.2.49"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(OperatorTestAccounts.otpBody(otpCode)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie restricted = sessionCookie(otpResult);
		Cookie authenticated = changePassword(restricted, csrf, "192.0.2.49");
		mockMvc.perform(withCsrf(post("/admin/logout"), csrf)
				.cookie(authenticated)
				.with(from("192.0.2.49")))
				.andExpect(status().isOk());

		String accessLogRows = objectMapper.writeValueAsString(
				jdbcTemplate.queryForList("SELECT * FROM operator_access_log ORDER BY id"));
		String combined = String.join("\n", html, css, js, output.getAll(), accessLogRows);

		assertThat(combined).doesNotContain(
				PASSWORD, NEW_PASSWORD, otpCode, OperatorTestAccounts.OTP_SECRET, rawCsrfCookie);
	}

	private void performWebAssets(Cookie session, String remoteAddress) throws Exception {
		for (String path : List.of("/admin/login", "/admin/login/login.css", "/admin/login/login.js")) {
			MockHttpServletRequestBuilder request = get(path).with(from(remoteAddress));
			if (session != null) {
				request = request.cookie(session);
			}
			mockMvc.perform(request).andExpect(status().isOk());
		}
	}

	private void assertInitialState(Cookie session, String expectedState) throws Exception {
		MvcResult result = mockMvc.perform(get("/admin/login").cookie(session))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.contains("data-initial-state=\"" + expectedState + "\"");
	}

	private Cookie login(Csrf csrf, String remoteAddress) throws Exception {
		MvcResult result = mockMvc.perform(withCsrf(post("/admin/login"), csrf)
				.with(from(remoteAddress))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("loginId", LOGIN_ID, "password", PASSWORD))))
				.andExpect(status().isOk())
				.andReturn();
		return sessionCookie(result);
	}

	private Cookie verifyOtp(Cookie pendingSession, Csrf csrf, String remoteAddress) throws Exception {
		String code = OperatorTestAccounts.otpCode(jdbcTemplate, LOGIN_ID, clock);
		MvcResult result = mockMvc.perform(withCsrf(post("/admin/otp"), csrf)
				.cookie(pendingSession)
				.with(from(remoteAddress))
				.contentType(MediaType.APPLICATION_JSON)
				.content(OperatorTestAccounts.otpBody(code)))
				.andExpect(status().isOk())
				.andReturn();
		return sessionCookie(result);
	}

	private Cookie changePassword(Cookie session, Csrf csrf, String remoteAddress) throws Exception {
		MvcResult result = mockMvc.perform(withCsrf(post("/admin/password"), csrf)
				.cookie(session)
				.with(from(remoteAddress))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(
						Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))))
				.andExpect(status().isOk())
				.andReturn();
		return sessionCookie(result);
	}

	private Csrf issueCsrf() throws Exception {
		MvcResult issued = mockMvc.perform(get("/admin/csrf")).andExpect(status().isOk()).andReturn();
		JsonNode data = objectMapper.readTree(issued.getResponse().getContentAsString()).get("data");
		return new Csrf(
				data.get("headerName").asText(),
				data.get("token").asText(),
				issued.getResponse().getCookies());
	}

	private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Csrf csrf) {
		return request.header(csrf.headerName(), csrf.token()).cookie(csrf.cookies());
	}

	private static Cookie sessionCookie(MvcResult result) {
		Cookie cookie = result.getResponse().getCookie("SESSION");
		assertThat(cookie).as("SESSION 쿠키").isNotNull();
		return cookie;
	}

	private static RequestPostProcessor from(String remoteAddress) {
		return request -> {
			request.setRemoteAddr(remoteAddress);
			return request;
		};
	}

	private int sessionCount() {
		Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
		return count == null ? 0 : count;
	}

	private int sessionRows(Cookie session) {
		Integer count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = ?",
				Integer.class,
				sessionIdOf(session));
		return count == null ? 0 : count;
	}

	private void ageSession(Cookie session, Duration age) {
		long createdAt = Instant.now().minus(age).toEpochMilli();
		int updated = jdbcTemplate.update(
				"UPDATE SPRING_SESSION SET CREATION_TIME = ? WHERE SESSION_ID = ?",
				createdAt,
				sessionIdOf(session));
		assertThat(updated).isEqualTo(1);
	}

	private void idleSession(Cookie session, Duration idle) {
		long lastAccessedAt = Instant.now().minus(idle).toEpochMilli();
		int updated = jdbcTemplate.update("""
				UPDATE SPRING_SESSION
				SET CREATION_TIME = ?, LAST_ACCESS_TIME = ?, EXPIRY_TIME = ? + MAX_INACTIVE_INTERVAL * 1000
				WHERE SESSION_ID = ?
				""", lastAccessedAt, lastAccessedAt, lastAccessedAt, sessionIdOf(session));
		assertThat(updated).isEqualTo(1);
	}

	private static String sessionIdOf(Cookie sessionCookie) {
		return new String(Base64.getDecoder().decode(sessionCookie.getValue()), StandardCharsets.UTF_8);
	}

	private static String withoutTimestamp(String body) {
		return body.replaceAll("\"timestamp\":\"[^\"]+\"", "\"timestamp\":\"FIXED\"");
	}

	private record Csrf(String headerName, String token, Cookie[] cookies) {
	}
}
