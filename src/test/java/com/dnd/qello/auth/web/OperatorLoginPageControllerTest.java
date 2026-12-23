/*
 * Created at: 2026-12-23T13:26:00+09:00
 * Source scenario: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-001 through UNIT-004
 */
package com.dnd.qello.auth.web;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import com.dnd.qello.auth.config.OperatorPasswordProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OperatorLoginPageControllerTest {

	private static final Pattern INLINE_SCRIPT_PATTERN = Pattern.compile(
			"<script\\b(?![^>]*\\bsrc=)[^>]*>", Pattern.CASE_INSENSITIVE);
	private static final Pattern SCRIPT_BODY_PATTERN = Pattern.compile(
			"<script\\b[^>]*>(\\s*[^<]+)</script>", Pattern.CASE_INSENSITIVE);
	private static final Pattern INLINE_HANDLER_PATTERN = Pattern.compile(
			"\\son[a-z]+\\s*=", Pattern.CASE_INSENSITIVE);
	private static final Pattern INLINE_STYLE_ATTR_PATTERN = Pattern.compile(
			"\\sstyle\\s*=", Pattern.CASE_INSENSITIVE);
	private static final Pattern FORM_TAG_PATTERN = Pattern.compile(
			"<form\\b([^>]*)>", Pattern.CASE_INSENSITIVE);
	private static final Pattern INPUT_TAG_PATTERN = Pattern.compile(
			"<input\\b([^>]*)>", Pattern.CASE_INSENSITIVE);

	private final OperatorLoginPageController controller = new OperatorLoginPageController(
			new OperatorPasswordProperties(Duration.ofDays(90)));

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	@DisplayName("UNIT-001: 미인증 GET /admin/login은 UTF-8 HTML, no-store, anonymous 상태와 90일 주기를 반환한다")
	void rendersAnonymousHtmlWithNoStoreAndConfiguredMaxAge() {
		ResponseEntity<String> response = controller.loginPage();

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getHeaders().getContentType())
				.isEqualTo(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8));
		assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL))
				.contains("no-store");
		assertThat(response.getBody())
				.contains("data-initial-state=\"anonymous\"")
				.contains("data-password-max-age-days=\"90\"")
				.contains("90일")
				.doesNotContain("{{");
	}

	@Test
	@DisplayName("UNIT-001: 필수 플레이스홀더가 빠진 HTML 템플릿은 생성 시점에 fail-fast로 거부한다")
	void rejectsTemplateWithoutRequiredPlaceholders() {
		assertThatThrownBy(() -> new OperatorLoginPageController("<html><body>broken</body></html>", 90L))
				.isInstanceOf(IllegalStateException.class);
	}

	@ParameterizedTest(name = "{0} -> {1}")
	@DisplayName("UNIT-002: SecurityContext 권한별로 정확한 초기 상태를 매핑하고 미정의 권한은 anonymous로 fail-closed 한다")
	@CsvSource({
			"ROLE_OPERATOR_OTP_PENDING, otp-pending",
			"ROLE_OPERATOR_PASSWORD_CHANGE, password-change-required",
			"ROLE_OPERATOR, authenticated",
			"ROLE_USER, anonymous",
			"ROLE_UNKNOWN, anonymous"
	})
	void mapsAuthorityToInitialState(String authority, String expectedState) {
		SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				"42", null, AuthorityUtils.createAuthorityList(authority)));

		assertThat(OperatorWebSessionState.fromCurrentContext().attributeValue()).isEqualTo(expectedState);
		assertThat(controller.loginPage().getBody())
				.contains("data-initial-state=\"" + expectedState + "\"");
	}

	@Test
	@DisplayName("UNIT-002: 익명 토큰과 빈 SecurityContext는 anonymous 상태를 반환한다")
	void anonymousAndEmptyContextMapToAnonymous() {
		assertThat(OperatorWebSessionState.fromCurrentContext()).isEqualTo(OperatorWebSessionState.ANONYMOUS);

		SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
				"key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

		assertThat(OperatorWebSessionState.fromCurrentContext()).isEqualTo(OperatorWebSessionState.ANONYMOUS);
	}

	@Test
	@DisplayName("UNIT-003: HTML 응답에 인라인 스크립트·인라인 스타일·이벤트 핸들러·외부 URL이 없다")
	void htmlContainsNoInlineScriptsStylesHandlersOrExternalUrls() {
		String html = controller.loginPage().getBody();

		assertThat(html)
				.contains("<link rel=\"stylesheet\" href=\"/admin/login/login.css\">")
				.contains("<script src=\"/admin/login/login.js\" defer></script>")
				.doesNotContainIgnoringCase("<style")
				.doesNotContain("http://")
				.doesNotContain("https://")
				.doesNotContain("//");
		assertThat(INLINE_SCRIPT_PATTERN.matcher(html).find()).isFalse();
		assertThat(SCRIPT_BODY_PATTERN.matcher(html).find()).isFalse();
		assertThat(INLINE_HANDLER_PATTERN.matcher(html).find()).isFalse();
		assertThat(INLINE_STYLE_ATTR_PATTERN.matcher(html).find()).isFalse();
	}

	@Test
	@DisplayName("UNIT-004: 모든 form은 method=post이고 비밀번호·OTP 입력란에 name 속성이 없어 URL 유출이 구조적으로 불가능하다")
	void formsUsePostAndSensitiveInputsHaveNoNameAttribute() {
		String html = controller.loginPage().getBody();

		Matcher formMatcher = FORM_TAG_PATTERN.matcher(html);
		int formCount = 0;
		while (formMatcher.find()) {
			formCount++;
			String attrs = formMatcher.group(1);
			assertThat(attrs).containsIgnoringCase("method=\"post\"");
			assertThat(attrs).doesNotContainIgnoringCase("method=\"get\"");
		}
		assertThat(formCount).isEqualTo(3);

		Matcher inputMatcher = INPUT_TAG_PATTERN.matcher(html);
		int inputCount = 0;
		while (inputMatcher.find()) {
			inputCount++;
			String attrs = inputMatcher.group(1);
			assertThat(attrs).doesNotContainIgnoringCase("name=");
		}
		assertThat(inputCount).isGreaterThanOrEqualTo(5);
	}
}
