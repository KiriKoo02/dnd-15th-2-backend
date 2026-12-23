package com.dnd.qello.auth.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.dnd.qello.auth.config.OperatorPasswordProperties;

import io.swagger.v3.oas.annotations.Hidden;

// 운영자 로그인·OTP·비밀번호 변경·로그인 완료 단일 웹 화면 제공(#427).
//
// HTML 원본은 Spring Boot 기본 static/ 경로 밖(classpath:admin-web/login.html)에 두어
// 직접 경로 노출을 차단하고, 이 컨트롤러의 GET /admin/login을 통해서만 제공한다.
//
// 치환 대상은 서버 고정 enum(data-initial-state)과 양의 정수(비밀번호 변경 주기 일수)뿐이며
// 사용자 입력이나 세션 식별자·비밀값은 일절 넣지 않는다.
//
// @Hidden으로 OpenAPI 스펙(docs/api/openapi.json)에서 제외해 기존 API 계약을 바꾸지 않는다.
@Hidden
@Controller
public class OperatorLoginPageController {

	static final String TEMPLATE_RESOURCE_PATH = "admin-web/login.html";
	static final String INITIAL_STATE_PLACEHOLDER = "{{INITIAL_STATE}}";
	static final String PASSWORD_MAX_AGE_DAYS_PLACEHOLDER = "{{PASSWORD_MAX_AGE_DAYS}}";

	private static final MediaType TEXT_HTML_UTF8 = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

	private final String htmlTemplate;
	private final long passwordMaxAgeDays;

	@Autowired
	public OperatorLoginPageController(OperatorPasswordProperties passwordProperties) {
		this(loadTemplate(TEMPLATE_RESOURCE_PATH),
				Math.max(1L, Objects.requireNonNull(passwordProperties, "passwordProperties").maxAge().toDays()));
	}

	OperatorLoginPageController(String htmlTemplate, long passwordMaxAgeDays) {
		this.htmlTemplate = validateTemplate(htmlTemplate);
		if (passwordMaxAgeDays <= 0L) {
			throw new IllegalArgumentException("passwordMaxAgeDays는 1 이상이어야 합니다");
		}
		this.passwordMaxAgeDays = passwordMaxAgeDays;
	}

	@GetMapping("/admin/login")
	public ResponseEntity<String> loginPage() {
		OperatorWebSessionState state = OperatorWebSessionState.fromCurrentContext();
		String html = htmlTemplate
				.replace(INITIAL_STATE_PLACEHOLDER, state.attributeValue())
				.replace(PASSWORD_MAX_AGE_DAYS_PLACEHOLDER, Long.toString(passwordMaxAgeDays));
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noStore().mustRevalidate())
				.contentType(TEXT_HTML_UTF8)
				.body(html);
	}

	private static String loadTemplate(String resourcePath) {
		ClassPathResource resource = new ClassPathResource(resourcePath);
		try (InputStream stream = resource.getInputStream()) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new IllegalStateException("운영자 로그인 화면 HTML을 읽을 수 없습니다: " + resourcePath, exception);
		}
	}

	private static String validateTemplate(String template) {
		if (template == null || template.isBlank()) {
			throw new IllegalStateException("운영자 로그인 화면 HTML이 비어 있습니다");
		}
		if (!template.contains(INITIAL_STATE_PLACEHOLDER)
				|| !template.contains(PASSWORD_MAX_AGE_DAYS_PLACEHOLDER)) {
			throw new IllegalStateException("운영자 로그인 화면 HTML 필수 플레이스홀더가 없습니다");
		}
		return template;
	}
}
