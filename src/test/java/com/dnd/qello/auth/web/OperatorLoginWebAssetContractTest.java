/*
 * Created at: 2026-12-23T13:26:00+09:00
 * Source scenario: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-007, UNIT-008
 */
package com.dnd.qello.auth.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class OperatorLoginWebAssetContractTest {

	private static final String HTML_PATH = "admin-web/login.html";
	private static final String CSS_PATH = "static/admin/login/login.css";
	private static final String JS_PATH = "static/admin/login/login.js";

	@Test
	@DisplayName("UNIT-007: 정적 CSS·JS 자산에 외부 URL, 브라우저 저장소, DOM XSS API, 콘솔 출력이 없다")
	void staticAssetsContainNoExternalUrlsStorageOrUnsafeApis() throws IOException {
		String css = readResource(CSS_PATH);
		String js = readResource(JS_PATH);

		for (String asset : List.of(css, js)) {
			assertThat(asset)
					.doesNotContain("http://")
					.doesNotContain("https://")
					.doesNotContain("//");
		}
		assertThat(css).doesNotContainIgnoringCase("@import");
		assertThat(js)
				.doesNotContain("localStorage")
				.doesNotContain("sessionStorage")
				.doesNotContain("document.cookie")
				.doesNotContain("innerHTML")
				.doesNotContain("outerHTML")
				.doesNotContain("insertAdjacentHTML")
				.doesNotContain("document.write")
				.doesNotContain("eval(")
				.doesNotContain("new Function")
				.doesNotContain("console.log");
	}

	@Test
	@DisplayName("UNIT-008: JS에 모든 인증 오류 코드 매핑이 존재하고 HTML에 비밀번호 작성 규칙·90일 주기·잠금 안내가 포함된다")
	void assetsCoverAllErrorCodesAndSecurityPolicyNotices() throws IOException {
		String html = readResource(HTML_PATH);
		String js = readResource(JS_PATH);

		List<String> requiredErrorCodes = List.of(
				"AUT-APP-001", "AUT-APP-002", "AUT-APP-003", "AUT-APP-007",
				"AUT-APP-008", "AUT-APP-009", "AUT-APP-010", "AUT-APP-011",
				"AUT-APP-012", "AUT-APP-013", "AUT-VAL-005", "CMN-VAL-003", "CMN-DOM-001");
		for (String code : requiredErrorCodes) {
			assertThat(js).as("오류 코드 %s 매핑", code).contains("'" + code + "'");
		}

		assertThat(html)
				.contains("운영자 로그인")
				.contains("2차 인증(OTP)")
				.contains("비밀번호 변경")
				.contains("로그인 완료")
				.contains("2종류 이상 조합 시 10자 이상")
				.contains("3종류 이상 조합 시 8자 이상")
				.contains("최대 72자")
				.contains("ASCII")
				.contains("{{PASSWORD_MAX_AGE_DAYS}}일")
				.contains("연속 5회 실패하면 계정이 15분간 잠깁니다")
				.contains("aria-live=\"assertive\"")
				.contains("role=\"alert\"");
	}

	private static String readResource(String path) throws IOException {
		ClassPathResource resource = new ClassPathResource(path);
		try (InputStream stream = resource.getInputStream()) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
