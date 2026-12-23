# Test Plan: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB

> Created at: `2026-12-23T13:15:37+09:00`
> GitHub Issue: `#427`
> Status: Approved (2026-12-23T13:22:40+09:00, Byuntil)

## 1. Objective

백엔드가 같은 도메인에서 제공하는 운영자 로그인·OTP·비밀번호 변경·로그인 완료 웹 화면이 기존 `/admin` 인증 API 계약을 변경하지 않으면서 보안 경계(경로 최소 개방, CSRF, 세션 재발급, 강제 비밀번호 변경, CSP, 비밀값 비노출, 접근 기록 무오염)를 지킨 채 동작하는지 검증한다.

실패 시 위험:
- 인증 없이 열리는 GET 경로가 와일드카드로 넓어지면 `/admin/**` 백오피스 API나 의도치 않은 리소스가 노출된다.
- CSRF 토큰 취득·전송 방식이 Spring Security 6의 `XorCsrfTokenRequestAttributeHandler` 계약과 어긋나면 브라우저에서 로그인·OTP·비밀번호 변경·로그아웃이 모두 403으로 실패한다.
- 강제 비밀번호 변경(`ROLE_OPERATOR_PASSWORD_CHANGE`) 또는 OTP 대기(`ROLE_OPERATOR_OTP_PENDING`) 세션이 새로고침·뒤로 가기·클라이언트 상태 불일치로 완료 화면에 진입하거나 상태를 잃으면 2차 인증·비밀번호 변경 강제 UX가 깨진다.
- `GET /admin/login` 및 정적 자산 GET이 `OperatorAccessLogFilter`에 걸리면 인증된 운영자의 새로고침마다 `operator_access_log`에 불필요한 `API_CALL` 행이 쌓여 #375 감사 기록을 오염시킨다.
- inline script·외부 CDN 허용이나 `innerHTML` 사용, 또는 비밀번호·OTP의 URL·브라우저 저장소·로그 잔존은 XSS 및 자격증명 유출 위험을 만든다.

---

## 2. Scope

### Included

- **웹 화면 및 제공 경로**: `GET /admin/login` HTML 응답(로그인·OTP·비밀번호 변경·로그인 완료 4단계 뷰)과 전용 정적 자산(`GET /admin/login/login.css`, `GET /admin/login/login.js`).
- **보안 설정(`SecurityConfiguration`)**:
  - `backofficeSecurityFilterChain`(`/admin/**`)의 인증 없이 열 GET 3경로 명시적 `permitAll()` (와일드카드 미사용).
  - 보안 헤더(`Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy`, `X-Frame-Options`, `X-Content-Type-Options`, `Cache-Control`) 명시 설정.
  - `OperatorAccessLogFilter` 제외 대상에 화면·정적 자산 GET 3경로 추가.
- **세션 상태 동기화**: `GET /admin/login` 응답 시 서버 `SecurityContext`의 현재 운영자 권한만 고정 열거값 4종(`anonymous`, `otp-pending`, `password-change-required`, `authenticated`)으로 HTML `data-initial-state`에 주입.
- **클라이언트 동작(`login.js`)**: `GET /admin/csrf` 토큰 취득(메모리 보관), 기존 `/admin/login`·`/admin/otp`·`/admin/password`·`/admin/logout` JSON API 호출, 세션·CSRF 갱신, 새로고침·뒤로 가기(bfcache)·세션 만료(401) 복구, 오류 코드별 한국어 존댓말 안내, 비밀번호 규칙·90일 변경 주기 안내.
- **검증**: 단위 테스트, 통합 테스트(MockMvc + PostgreSQL Testcontainers), 로컬 실브라우저(Playwright/수동) 확인 시나리오.

### Excluded

- 신고, 앱 버전 정책, 공지, 수동 검토 등 운영자 관리 화면 및 기능.
- 접근 기록 조회 화면·API, OTP 등록·재등록 화면·API.
- 기존 `/admin` 로그인·OTP·비밀번호 변경·로그아웃 API 계약(`OperatorLoginApiSpec`, `docs/api/openapi.json`), 세션 수명(8h/12h), 비밀번호 규칙(`OperatorPasswordPolicy`), 잠금 정책(5회/15분) 변경.
- 운영자 시드 활성화(#428), 인프라 Terraform 변경·apply, 배포, AWS 리소스 접근.
- 외부 CDN, 템플릿 엔진(Thymeleaf 등), 별도 프론트엔드 빌드 도구(npm/Vite/Webpack) 도입.

---

## 3. Source requirements

### 3.1 확인된 저장소 사실 (Verified Facts) vs 가정 (Assumptions)

| 구분 | 항목 | 근거 / 내용 |
| --- | --- | --- |
| 확인된 사실 | 기존 인증 API 경로 | `GET /admin/csrf`, `POST /admin/login`, `POST /admin/otp`, `POST /admin/password`, `POST /admin/logout` (`OperatorLoginController`, `OperatorLoginApiSpec`, `CsrfTokenController`) |
| 확인된 사실 | 세션 권한 3종과 경로 제한 | `ROLE_OPERATOR_OTP_PENDING`(OTP·로그아웃만 허용, 그 외 403 `AUT-APP-012`), `ROLE_OPERATOR_PASSWORD_CHANGE`(비밀번호 변경·로그아웃만 허용, 그 외 403 `AUT-APP-008`), `ROLE_OPERATOR`(전체 허용) (`SecurityConfiguration`, `OperatorAccessContext`, `AuthEntryPoints`, ADR-0010 D3) |
| 확인된 사실 | CSRF 처리 방식 | `CookieCsrfTokenRepository.withHttpOnlyFalse()` + Spring Security 6 기본 `XorCsrfTokenRequestAttributeHandler`. `GET /admin/csrf`는 `XSRF-TOKEN` 쿠키를 내리고 JSON `data.token`에 XOR 마스킹 토큰을 반환한다 (`SecurityConfiguration`, `OperatorAccessLogIntegrationTest` L269) |
| 확인된 사실 | 세션 수명·쿠키 | 미사용 만료 `PT8H`(`spring.session.timeout`), 절대 만료 `PT12H`(`OperatorSessionAbsoluteTimeoutFilter`). `SESSION` 쿠키는 `HttpOnly`, `SameSite=Lax`, 기본·`dev`는 `Secure=true`, `local`만 `Secure=false` (`application.yml`, `application-dev.yml`, `application-local.yml`) |
| 확인된 사실 | 비밀번호 규칙·주기·잠금 | 2종 10자 / 3종 8자 / ASCII 출력문자(`' '~'~'`) / 최대 72자 / `login_id` 대소문자 무시 불일치 (`OperatorPasswordPolicy`). 변경 주기 기본 `P90D`(`qello.auth.operator-password.max-age`). 실패 합산 5회 시 15분 잠금(`OperatorCredential`), 로그인 IP 한도 15분 20회(`application.yml`) |
| 확인된 사실 | 접근 기록 필터(#375) | `OperatorAccessLogFilter`는 `backofficeSecurityFilterChain`에서 `SecurityContextHolderFilter` 뒤에 실행되며, `currentOperatorId() != null`인 모든 `/admin/**` 요청을 `API_CALL`로 기록한다. 현재 제외 목록은 `POST /admin/login`, `POST /admin/otp`, `POST /admin/logout`, `GET /admin/csrf` 4개다 (`SecurityConfiguration` L247-252) |
| 확인된 사실 | 빌드 의존성·OpenAPI·프록시 | `build.gradle`에 템플릿 엔진 없음(`spring-boot-starter-web`만 존재). `OpenApiSpecificationIntegrationTest`가 `docs/api/openapi.json` 일치 여부를 검사한다. `dev` 앞단 Caddy는 `reverse_proxy app:8080`만 수행하며 보안 헤더를 별도 덮어쓰지 않는다 (`infra/modules/app-server/user_data.sh.tftpl` L193-214) |
| 가정 (승인 시 확정) | 브라우저 지원 범위 | 최신 Chromium/Safari/Firefox 계열 데스크톱 브라우저(ES2020 `fetch`, `dataset`, `hidden`, `URLSearchParams` 미사용). IE 지원 제외 |
| 가정 (승인 시 확정) | 로그인 완료 화면 범위 | #427 제외 범위에 따라 운영자 관리 기능 화면이 아직 없으므로, 완료 화면은 로그인 완료 안내·90일 변경 주기 안내·자발적 비밀번호 변경 진입·로그아웃 버튼만 제공한다 |
| 가정 (승인 시 확정) | 별도 세션 조회 API 미신설 | `TASK.md`의 "API 계약은 바꾸지 않는다" 제약에 따라 `GET /admin/session` 같은 JSON API를 신설하지 않고 `GET /admin/login` HTML 응답의 `data-initial-state` 속성으로 새로고침 상태를 동기화한다 |

### 3.2 요구사항 추적표

| Source | Requirement / acceptance criterion | Verification mapping |
| --- | --- | --- |
| `TASK.md` 완료 조건 1 | 인증 없이 열리는 새 경로는 로그인 화면과 정적 파일뿐, 나머지 `/admin/**`, `/api/v1/operator/**` 권한 규칙 불변 | INT-001, INT-002 |
| `TASK.md` 완료 조건 2 | 로그인, OTP, 비밀번호 변경, 로그아웃이 CSRF 토큰과 재발급된 세션 쿠키로 이어짐 | INT-005, INT-006, BROWSER-001, BROWSER-002 |
| `TASK.md` 완료 조건 3 | 비밀번호 변경이 필요한 세션은 변경 완료 전까지 다른 화면을 쓰지 못함 | UNIT-002, INT-004, INT-006, BROWSER-002 |
| `TASK.md` 완료 조건 4 | 실패·잠금(423)·요청 한도(429)·OTP 오류·세션 만료·비밀번호 규칙 위반·90일 주기 안내가 화면에 표시됨 | UNIT-008, INT-008, BROWSER-003, BROWSER-004 |
| `TASK.md` 완료 조건 5 | 기존 접근 기록(#375)의 기록 대상과 내용이 바뀌지 않음 | UNIT-006, INT-007 |
| `TASK.md` Scope | CSP 등 보안 헤더 적용, inline script·외부 CDN·새 빌드 도구 미사용, 비밀번호·OTP는 URL·저장소·로그 미잔존 | UNIT-003, UNIT-007, INT-003, INT-009, BROWSER-005 |
| `TASK.md` Scope | 기존 `/admin` 로그인 API 계약 및 `docs/api/openapi.json` 불변 | INT-010 |
| `TASK.md` Validation | `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과 | 10절 |

---

## 3.5 화면·경로·보안 상세 설계 (1단계 설계 산출물)

### A. 화면과 경로 설계 (대안 비교 및 추천안)

#### A-1. 경로 구조와 `GET /admin/login` ↔ `POST /admin/login` 공존

기존 `OperatorLoginController`는 `@RestController @RequestMapping("/admin")`이며 `OperatorLoginApiSpec`에서 `@PostMapping("/login")`만 선언한다.
Spring MVC는 HTTP 메서드별로 핸들러를 구분하므로, 별도 `@Controller` (`OperatorLoginPageController`, `@Hidden` 애노테이션으로 OpenAPI 문서에서 제외)에 `@GetMapping("/admin/login")`을 선언하면 기존 `POST /admin/login` JSON API와 충돌 없이 공존한다.

| 비교 항목 | 대안 1 (추천): 단일 경로 `GET /admin/login` + 서버 초기 상태 주입 + 클라이언트 뷰 전환 | 대안 2: 단계별 별도 경로(`/admin/login`, `/admin/otp`, `/admin/password`, `/admin/done`) | 대안 3: 순수 정적 `index.html` + `sessionStorage` 상태 유지 |
| --- | --- | --- | --- |
| 인증 없이 열 경로 수 | 최소 (HTML 1 + CSS 1 + JS 1 = **3개**) | 증가 (단계별 경로·리다이렉트 규칙 필요) | 3개 |
| `AuthEntryPoints`·API 계약 영향 | **없음** (JSON 401/403 계약 불변) | 401/403 JSON vs 302 HTML 분기 필요해 기존 계약 충돌 위험 | 없음 |
| 새로고침·새 탭·세션 만료 정합성 | **서버 `SecurityContext`와 항상 일치** | 리다이렉트 구현 시 일치하나 복잡도 높음 | `sessionStorage`와 서버 세션 권한이 어긋남, 브라우저 저장소 사용 |
| 강제 비밀번호 변경·뒤로 가기 차단 | 단일 URL + 서버 초기 상태 + `no-store`로 우회 불가 | 경로별 리다이렉트·뒤로 가기 캐시 제어 필요 | 취약 (저장소 조작·뒤로 가기 시 불일치) |
| 접근 기록(#375) 제외 관리 | GET 3경로만 정확 제외 | 단계별 GET 경로 전부 제외 목록 추가 필요 | GET 3경로 제외 |

**추천안(D1)**: **대안 1**을 채택한다.

#### A-2. HTML 제공 방식과 정적 파일 위치

| 비교 항목 | 대안 H1 (추천): `@Hidden @Controller`가 `classpath:admin-web/login.html`을 읽어 고정 속성 치환 후 반환 + CSS/JS는 `classpath:static/admin/login/` | 대안 H2: `static/admin/login/index.html`로 `forward:` | 대안 H3: Thymeleaf 템플릿 엔진 추가 |
| --- | --- | --- | --- |
| `static/` 우회 노출 방지 | HTML을 `static/` 밖에 두어 `/admin/login.html` 같은 직접 접근 경로가 **아예 존재하지 않음** | `forward:` 대상 `.html`이 `static/`에 존재해 별도 차단/허용 관리 필요 | 템플릿 경로 분리 가능 |
| Spring Security `FORWARD` 디스패치 이슈 | 단일 디스패치라 `FORWARD` 인가 충돌 없음 | `DispatcherType.FORWARD` 보안 처리 주의 필요 | 단일 디스패치 |
| 새 의존성 추가 | **없음** (JDK + Spring Web 기본) | 없음 | `spring-boot-starter-thymeleaf` 추가 필요(CVE·의존성 표면 증가) |
| 템플릿 인젝션/XSS 위험 | 치환 대상이 서버 코드 고정 enum 4종과 양의 정수(`maxAge` 일수)뿐이며 사용자 입력을 일절 삽입하지 않아 **구조적으로 불가** | 정적 파일이라 불가하나 새로고침 상태 동기화 불가 | 템플릿 표현식 오용 위험 존재 |

**추천안(D1)**: **대안 H1**을 채택한다.
- HTML 원본 위치: `src/main/resources/admin-web/login.html` (`static/` 외부). 컨트롤러 생성 시 UTF-8로 읽어 플레이스홀더(`{{INITIAL_STATE}}`, `{{PASSWORD_MAX_AGE_DAYS}}`) 존재를 검증한다.
- CSS/JS 위치:
  - `src/main/resources/static/admin/login/login.css` → `GET /admin/login/login.css`
  - `src/main/resources/static/admin/login/login.js` → `GET /admin/login/login.js`
- `GET /admin/login` 응답: `200 OK`, `Content-Type: text/html; charset=UTF-8`, `Cache-Control: no-cache, no-store, max-age=0, must-revalidate`.
- `OperatorLoginPageController`에 `@Hidden`(`io.swagger.v3.oas.annotations.Hidden`)을 붙여 `docs/api/openapi.json`에 HTML 엔드포인트가 섞이지 않게 한다.

#### A-3. 4단계 화면 전환 흐름

```text
[anonymous] (로그인 화면)
   │ POST /admin/login 성공 (200, data.otpRequired=true)
   ▼
[otp-pending] (OTP 인증 화면: 코드 입력 + 로그아웃)
   ├─ POST /admin/otp 성공 (200, data.passwordChangeRequired=true) ──▶ [password-change-required]
   │                                                                     (강제 변경 화면: 변경 제출 + 로그아웃만 가능,
   │                                                                      완료 화면 이동 버튼 없음)
   │                                                                        │ POST /admin/password 성공 (200)
   │                                                                        ▼
   └─ POST /admin/otp 성공 (200, data.passwordChangeRequired=false) ─▶ [authenticated] (로그인 완료 화면)
                                                                            │ "비밀번호 변경" 버튼 (자발적 변경)
                                                                            ▼
                                                                       [password-change-voluntary]
                                                                       (변경 제출 + 취소→[authenticated] + 로그아웃)

※ 모든 인증 상태([otp-pending], [password-change-*], [authenticated]):
  - "로그아웃" → POST /admin/logout 성공(200) → [anonymous] + CSRF 재취득
  - API 401(CMN-VAL-003) → 모든 입력 초기화 → [anonymous] + 세션 만료 안내 + CSRF 재취득
  - API 403(AUT-APP-012) → [otp-pending]으로 동기화
  - API 403(AUT-APP-008) → [password-change-required]로 동기화
```

---

### B. `SecurityConfiguration` 인증 없이 열 GET 경로 목록

`backofficeSecurityFilterChain`(`/admin/**`)에서 인증 없이 `permitAll()`하는 경로는 아래 **정확 일치 5개(기존 2개 + 신규 GET 3개)** 뿐이다. **와일드카드(`/admin/login/**`, `/static/**`, `/*.css`, `/*.js` 등)는 절대 사용하지 않는다.**

| 구분 | HTTP Method | Exact Path | 인증 없이 여는 이유 |
| --- | --- | --- | --- |
| 기존 | `GET` | `/admin/csrf` | login CSRF 방어용 토큰 발급 |
| 기존 | `POST` | `/admin/login` | 1차 비밀번호 로그인 (CSRF 필터 적용) |
| **신규** | `GET` | `/admin/login` | 로그인·OTP·비밀번호 변경·완료 HTML 진입점 |
| **신규** | `GET` | `/admin/login/login.css` | 외부 CDN 없는 전용 스타일시트 |
| **신규** | `GET` | `/admin/login/login.js` | inline script 없이 동작하는 전용 스크립트 |

유지되는 기존 보호 규칙:
- `GET /admin/login/`(trailing slash), `GET /admin/login/other.js`, `POST /admin/login/login.css`, `PUT /admin/login`, `DELETE /admin/login` 등은 매칭되지 않아 `anyRequest().hasRole("OPERATOR")`로 차단(미인증 401, 제한 세션 403).
- `POST /admin/otp` (`hasRole("OPERATOR_OTP_PENDING")`), `POST /admin/password` (`hasAnyRole("OPERATOR", "OPERATOR_PASSWORD_CHANGE")`), `POST /admin/logout` (`hasAnyRole(...)`), 나머지 `/admin/**` (`hasRole("OPERATOR")`), `/api/v1/operator/**` (`hasRole("OPERATOR")`), `/api/**`, fallback `denyAll()` 모두 변경 없음.
- `GET /favicon.ico`: fallback 체인의 `denyAll()` 유지(401). 추가 경로를 열지 않아 공격면을 최소화한다(D2).

---

### C. CSRF 토큰·세션 재발급·새로고침·뒤로 가기·세션 만료 처리

1. **CSRF 토큰 취득(Spring Security 6 BREACH/XOR 주의점)**:
   - `login.js`는 페이지 초기화 시 `fetch('/admin/csrf', { method: 'GET', credentials: 'same-origin' })`를 호출해 응답 JSON의 `data.headerName`(`X-XSRF-TOKEN`)과 `data.token`(XOR 마스킹 값)을 **JS 모듈 스코프 메모리 변수에만** 보관한다.
   - `document.cookie`에서 `XSRF-TOKEN` 원문을 읽어 헤더에 넣지 않는다(Spring Security 6 기본 `XorCsrfTokenRequestAttributeHandler`는 XOR 마스킹 토큰을 요구하므로 원문 쿠키를 넣으면 403 실패).
   - `localStorage`, `sessionStorage`, DOM 속성, URL에는 토큰·비밀번호·OTP를 일절 기록하지 않는다.
2. **로그인·OTP·비밀번호 변경·로그아웃 뒤 세션과 토큰 재발급**:
   - 서버는 로그인 시 기존 세션 무효화 후 새 `SESSION` 발급, OTP·비밀번호 변경 시 `changeSessionId()`로 `SESSION` 쿠키 재발급(생성 시각 유지 → 12시간 절대 만료 기준 보존), 로그아웃 시 세션 무효화를 수행한다(`OperatorLoginController`).
   - 브라우저의 동일 출처 `fetch(..., { credentials: 'same-origin' })`가 매 응답의 `Set-Cookie: SESSION=...`을 자동 반영한다.
   - 단계 전환 직후(`login`→`otp`, `otp`→`password-change`/`done`, `password-change`→`done`, `logout`→`login`) `GET /admin/csrf`를 다시 호출해 메모리의 CSRF 토큰을 최신화한다.
   - 상태 변경 요청이 `403 CMN-DOM-001`을 반환하면 `GET /admin/csrf`로 토큰을 갱신하고 사용자에게 재시도 안내를 띄운다(민감 요청 자동 재전송으로 실패 카운터가 의도치 않게 소모되는 것을 방지, D4).
3. **새로고침(F5)·재접속**:
   - `GET /admin/login`은 `OperatorSessionAbsoluteTimeoutFilter` → `SecurityContextHolderFilter`를 거친 뒤 실행된다.
   - 컨트롤러가 `OperatorWebSessionState.fromCurrentContext()`로 현재 권한을 fail-closed 판별해 `data-initial-state`에 4종 중 하나만 넣는다(`ROLE_OPERATOR`는 `OperatorAccessContext.isFullOperatorSession()`으로 명시 확인).
   - 새로고침해도 민감 입력란은 항상 비어 있으며 서버의 실제 세션 단계와 동일한 화면이 열린다.
   - 익명 사용자의 `GET /admin/login`은 `HttpSession`을 생성하지 않는다(`SessionCreationPolicy.IF_REQUIRED` + `getSession(false)` 수준 조회만 사용).
4. **뒤로 가기·bfcache·URL 유출 방지**:
   - HTML 응답에 `Cache-Control: no-cache, no-store, max-age=0, must-revalidate`를 내려 브라우저 디스크 캐시와 bfcache 저장을 차단한다.
   - `history.pushState`를 쓰지 않아 뒤로 가기로 강제 비밀번호 변경 화면을 우회할 수 없다.
   - `window.addEventListener('pageshow', (e) => { if (e.persisted) { clearSensitiveInputs(); window.location.reload(); } })`로 bfcache 복원 시에도 입력란을 비우고 서버 상태를 재조회한다.
   - 모든 `<form>`은 `method="post"`로 선언하고 비밀번호·OTP `<input>`에는 `name` 속성을 두지 않아(JS는 `id`로 읽어 JSON 전송), JS 로드 실패 상태에서 엔터를 눌러도 비밀번호·OTP가 URL query string(`GET`)으로 절대 나가지 않는다.
5. **세션 만료(미사용 8시간 / 절대 12시간 / 서버 무효화)**:
   - 인증 단계 화면에서 API가 `401`(`CMN-VAL-003`)을 반환하면 모든 입력란을 비우고 로그인 화면으로 전환한 뒤 "세션이 만료되었습니다. 다시 로그인해 주세요." 안내를 띄우고 `GET /admin/csrf`를 재취득한다.
   - 만료된 `SESSION` 쿠키를 가진 채 `GET /admin/login`을 열면 `OperatorSessionAbsoluteTimeoutFilter`가 세션을 무효화하고 익명으로 통과시키므로 즉시 `anonymous` 로그인 화면이 열려 재로그인할 수 있다.

---

### D. CSP 등 보안 헤더 (Inline Script 없음)

`backofficeSecurityFilterChain`(`/admin/**`)의 `.headers(...)`에 아래 헤더를 명시한다. `dev` 앞단 Caddy는 보안 헤더를 덮어쓰지 않으므로 백엔드 헤더가 브라우저까지 그대로 전달된다.

| 헤더 | 설정 값 | 목적 |
| --- | --- | --- |
| `Content-Security-Policy` | `default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'; object-src 'none'` | inline script/style, `eval`, 외부 CDN, iframe 삽입, 외부 API 전송 전면 차단 |
| `Referrer-Policy` | `no-referrer` | `/admin/login` 경로가 외부 Referer로 유출되지 않게 차단 |
| `X-Frame-Options` | `DENY` | 구형 브라우저 클릭재킹 방어 |
| `X-Content-Type-Options` | `nosniff` | MIME 스니핑 방어 |
| `Permissions-Policy` | `camera=(), microphone=(), geolocation=()` | 불필요한 브라우저 센서·위치 권한 차단 |
| `Cache-Control` | `no-cache, no-store, max-age=0, must-revalidate` | 인증 화면 HTML의 브라우저·프록시 캐싱 및 bfcache 차단 |

추가 구현 규율:
- HTML에 `<script>...</script>` 본문, `on*=` 이벤트 속성, `<style>...</style>`, `style="..."` 속성을 일절 두지 않는다.
- `<link rel="stylesheet" href="/admin/login/login.css">`와 `<script src="/admin/login/login.js" defer></script>`만 포함한다.
- `login.js`는 `innerHTML`, `outerHTML`, `insertAdjacentHTML`, `document.write`, `eval`, `new Function`을 금지하고 `textContent`만 사용한다.

---

### E. 오류 코드별 화면 안내 문구 (한국어 존댓말)

계정 존재 여부(`AUT-APP-001`) 및 OTP 실패 원인(틀림·형식 오류·재사용, `AUT-APP-011`)은 절대 구분해 드러내지 않는다.

| 상황 / API | HTTP | `errorDetail.code` | 화면 안내 문구 (한국어 존댓말) | 화면 동작 |
| --- | --- | --- | --- | --- |
| 로그인 필수값/형식 오류 | 400 | `CMN-VAL-001`, `AUT-VAL-001`, `AUT-VAL-002` | 아이디와 비밀번호를 올바르게 입력해 주세요. | 해당 입력란 포커스 |
| 로그인 실패 (계정 없음/비밀번호 불일치) | 401 | `AUT-APP-001` | 아이디 또는 비밀번호가 올바르지 않습니다. 다시 확인해 주세요. | **계정 존재 여부 비노출**. 비밀번호란 비움 |
| 계정 잠금 (로그인·OTP·비밀번호 변경) | 423 | `AUT-APP-002` | 연속으로 5회 실패해 계정이 15분간 잠겼습니다. 잠시 후 다시 시도해 주세요. | 민감 입력란 비움 |
| 로그인 IP 요청 한도 초과 | 429 | `AUT-APP-007` | 짧은 시간에 로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요. | 비밀번호란 비움 |
| 비활성 계정 | 403 | `AUT-APP-003` | 사용할 수 없는 계정입니다. 관리자에게 문의해 주세요. | 비밀번호란 비움 |
| OTP 미등록 계정 | 403 | `AUT-APP-013` | 2차 인증(OTP)이 등록되지 않은 계정입니다. 관리자에게 OTP 등록을 요청해 주세요. | 비밀번호란 비움 |
| OTP 불일치 / 형식 오류 / 재사용 | 400 | `AUT-APP-011` | 인증 코드가 올바르지 않습니다. 인증 앱의 6자리 숫자를 확인해 다시 입력해 주세요. (이미 사용한 코드는 다시 사용할 수 없으며, 5회 연속 실패 시 15분간 잠깁니다.) | **원인 미구분**. OTP란 비우고 포커스 |
| OTP 필수값 누락 | 400 | `CMN-VAL-001` | 인증 앱에 표시된 6자리 숫자를 입력해 주세요. | OTP란 포커스 |
| OTP 검증 필요 세션 | 403 | `AUT-APP-012` | 2차 인증(OTP)을 먼저 완료해 주세요. | OTP 화면으로 전환 |
| 비밀번호 변경 필요 세션 | 403 | `AUT-APP-008` | 비밀번호를 변경해야 서비스를 이용할 수 있습니다. 새 비밀번호를 설정해 주세요. | 강제 비밀번호 변경 화면으로 전환 |
| 현재 비밀번호 불일치 | 400 | `AUT-APP-009` | 현재 비밀번호가 올바르지 않습니다. 다시 확인해 주세요. | 현재 비밀번호란 비우고 포커스 |
| 새 비밀번호 작성 규칙 위반 | 400 | `AUT-VAL-005` | 새 비밀번호가 작성 규칙에 맞지 않습니다. 영문 대·소문자, 숫자, 특수문자 중 2종류 이상 10자 이상 또는 3종류 이상 8자 이상(최대 72자, ASCII 문자, 아이디와 다른 값)으로 입력해 주세요. | 서버 `errorDetail.reason`이 있으면 안전한 `textContent` 보조 문구로 함께 표시. 확인란 비움 |
| 새 비밀번호가 현재와 동일 | 400 | `AUT-APP-010` | 현재 비밀번호와 다른 새 비밀번호를 입력해 주세요. | 새 비밀번호·확인란 비움 |
| 새 비밀번호 확인 불일치 (클라이언트) | - | (전송 전) | 새 비밀번호와 새 비밀번호 확인이 일치하지 않습니다. | 서버 호출 없이 확인란 포커스 |
| 세션 없음 / 만료 (`POST /admin/login` 외) | 401 | `CMN-VAL-003` | 세션이 만료되었습니다. 다시 로그인해 주세요. | 입력란 초기화 → 로그인 화면 전환 + CSRF 재취득 |
| CSRF 오류 / 권한 거부 | 403 | `CMN-DOM-001` | 보안 토큰이 만료되었거나 요청을 처리할 수 없습니다. 다시 시도해 주세요. | `GET /admin/csrf` 재취득(자동 재전송 안 함) |
| 서버 내부 오류 / 네트워크 장애 | 500 / 예외 | `CMN-INFRA-001` 등 | 일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요. | 내부 상세·스택 비노출 |

상시 정책 안내 문구:
- **비밀번호 작성 규칙**(비밀번호 변경 화면 상시 표시): 영문 대문자·소문자·숫자·특수문자(공백 포함 ASCII 출력 문자)만 사용 가능, 2종류 이상 10자 이상 또는 3종류 이상 8자 이상, 최대 72자, 로그인 아이디 및 현재 비밀번호와 다른 값.
- **90일 변경 주기**(비밀번호 변경 화면·로그인 완료 화면 표시): "운영자 비밀번호는 초기 발급 후 첫 로그인 시 및 마지막 변경 후 90일마다 변경해야 합니다." (강제 변경 모드에서는 "초기 비밀번호이거나 90일 변경 주기가 지나 비밀번호를 변경해야 합니다. 변경을 마칠 때까지 다른 운영자 기능을 이용할 수 없습니다."를 명시. 일수는 `qello.auth.operator-password.max-age`의 일수 값을 사용).

---

### F. 접근 기록(#375)에 주는 영향 분석

`OperatorAccessLogFilter`는 `backofficeSecurityFilterChain`(`/admin/**`)에서 `SecurityContextHolderFilter` 바로 뒤에 동작한다.
- 익명 사용자의 `GET /admin/login`, `login.css`, `login.js`는 `OperatorAccessContext.currentOperatorId() == null`이므로 원래 기록되지 않는다.
- **문제 지점**: 로그인한 운영자(`ROLE_OPERATOR_OTP_PENDING`, `ROLE_OPERATOR_PASSWORD_CHANGE`, `ROLE_OPERATOR` 세션 보유)가 페이지를 새로고침하거나 `/admin/login`에 재접속하면, 현재 `excludedEndpoints`에 `GET /admin/login`·`login.css`·`login.js`가 없어 요청마다 `operator_access_log`에 `API_CALL` 행이 3건씩 섞인다.
- **해결**: `SecurityConfiguration.operatorAccessLogFilter()`의 `excludedEndpoints`에 기존 4개(`POST /admin/login`, `POST /admin/otp`, `POST /admin/logout`, `GET /admin/csrf`)에 더해 아래 3개를 정확히 추가한다.
  - `GET /admin/login`
  - `GET /admin/login/login.css`
  - `GET /admin/login/login.js`
- **보존되는 기록 대상**:
  - `POST /admin/login` (`LOGIN_SUCCEEDED` / `LOGIN_FAILED`), `POST /admin/otp` (`OTP_SUCCEEDED` / `OTP_FAILED`), `POST /admin/logout` (`LOGOUT`), `POST /admin/password` (`API_CALL`), 그 외 모든 `/admin/**` 및 `/api/v1/operator/**` 호출(`API_CALL`)의 기록 대상과 컬럼 내용은 변경되지 않는다.
  - 제외 경로라도 다른 HTTP 메서드(예: `DELETE /admin/login`, `PUT /admin/login/login.js`)로 인증된 요청이 오면 필터가 그대로 `API_CALL`로 기록한다.

---

## 4. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| 인증 없이 열리는 경로가 와일드카드로 설정되어 다른 `/admin/**` 또는 정적 파일이 노출됨 | 백오피스 인가 우회 | Low | P0 | INT-001, INT-002 |
| `login.js`가 `XSRF-TOKEN` 쿠키 원문을 보내 `XorCsrfTokenRequestAttributeHandler`에서 403 실패 | 브라우저 로그인·OTP·변경 불가 | High(주의 안 하면) | P0 | INT-005, BROWSER-001 |
| 비밀번호 변경 강제 세션이 새로고침·뒤로 가기·화면 전환으로 완료 화면에 접근 | 비밀번호 변경 강제 우회 | Medium | P0 | UNIT-002, INT-004, INT-006, BROWSER-002 |
| 인증된 운영자의 `GET /admin/login`·CSS·JS가 `operator_access_log`에 `API_CALL`로 기록됨 | #375 감사 기록 오염 | High(제외 누락 시) | P0 | UNIT-006, INT-007 |
| CSP 미설정 또는 inline script·`innerHTML` 사용으로 XSS 취약점·브라우저 CSP 차단 발생 | 세션 탈취 또는 화면 동작 불능 | Medium | P0 | UNIT-003, UNIT-007, INT-003, BROWSER-005 |
| 비밀번호·OTP 코드가 URL query, `localStorage`/`sessionStorage`, 서버 로그, 접근 기록에 남음 | 자격증명 유출 | Medium | P0 | UNIT-007, INT-009, BROWSER-005 |
| `GET /admin/login` 컨트롤러가 OpenAPI 스펙(`docs/api/openapi.json`)에 포함되어 CI diff 실패 | API 계약 오염 및 빌드 실패 | Medium(`@Hidden` 누락 시) | P0 | INT-010 |
| 로그인 실패/OTP 실패 화면 문구가 계정 존재 여부나 재사용·형식 오류 원인을 구분해 노출 | 계정 열거·OTP 오라클 | Medium | P0 | UNIT-008, INT-008, BROWSER-003 |
| 익명 사용자의 `GET /admin/login`이 불필요한 `SPRING_SESSION` 행을 생성 | 세션 테이블 고갈(DoS) | Low | P1 | INT-004 |
| 세션 만료(8h/12h) 후 만료 쿠키로 화면 접근·요청 시 복구 불가 | 운영자 재로그인 불가 | Low | P1 | INT-008, BROWSER-004 |
| `login.html`이 `static/` 아래에 놓여 `/admin/login.html`로 치환 전 원본이 직접 노출됨 | 미치환 플레이스홀더 노출 | Low | P1 | UNIT-001, INT-002 |
| `OperatorAccessContext` 권한 판별에서 신규 제한 권한이 `authenticated`로 오분류(fail-open) | 향후 권한 추가 시 오동작 | Low | P1 | UNIT-005 |

---

## 5. Unit scenarios

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-001 | `OperatorLoginPageController`와 `OperatorPasswordProperties(P90D)` | `GET /admin/login` 호출(미인증 `SecurityContext`) | 200 OK, `Content-Type: text/html; charset=UTF-8`, `Cache-Control`에 `no-store` 포함, 본문에 `data-initial-state="anonymous"`, `data-password-max-age-days="90"` 포함, 치환되지 않은 `{{` 플레이스홀더 없음 | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-002 | `SecurityContext`가 익명 / `ROLE_USER` / `ROLE_OPERATOR_OTP_PENDING` / `ROLE_OPERATOR_PASSWORD_CHANGE` / `ROLE_OPERATOR` | `OperatorWebSessionState.fromCurrentContext()` 및 컨트롤러 호출 | 각각 `anonymous` / `anonymous` / `otp-pending` / `password-change-required` / `authenticated`로 정확히 매핑. 알 수 없는 권한(예: `ROLE_UNKNOWN`)은 fail-closed로 `anonymous` | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-003 | `OperatorLoginPageController`의 HTML 응답 본문 | HTML 정적 보안 검사 | 인라인 `<script>`(본문 존재)·`on*=` 이벤트 핸들러·`<style>` 태그·인라인 `style=` 속성 없음. `<link rel="stylesheet" href="/admin/login/login.css">`와 `<script src="/admin/login/login.js" defer></script>`만 참조. 외부 URL(`http://`, `https://`, `//`) 없음 | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-004 | `OperatorLoginPageController`가 사용하는 HTML 리소스 | 모든 `<form>`과 비밀번호·OTP `<input>` 검사 | `<form>`은 모두 `method="post"`이며 `method="get"` 없음. 비밀번호·OTP 입력 필드에 `name` 속성이 없어 JS 미동작 시에도 URL query 노출 불가 | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-005 | `OperatorAccessContext` | 각 권한(`ROLE_OPERATOR`, `ROLE_OPERATOR_PASSWORD_CHANGE`, `ROLE_OPERATOR_OTP_PENDING`, `ROLE_USER`, 익명)으로 `isFullOperatorSession()` 호출 | `ROLE_OPERATOR`만 `true`, 나머지 모두 `false` | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-006 | `OperatorAccessLogFilter`에 `GET /admin/login`, `GET /admin/login/login.css`, `GET /admin/login/login.js` 제외 설정 | 인증된 운영자(`ROLE_OPERATOR`·`ROLE_OPERATOR_OTP_PENDING`·`ROLE_OPERATOR_PASSWORD_CHANGE`)가 3개 GET(및 percent-encoded 변형) 호출 vs 다른 메서드(`DELETE /admin/login`, `PUT /admin/login/login.js`) 호출 | 3개 GET(인코딩 포함)은 기록 0건이고 체인 1회 통과. 다른 메서드는 기존대로 `API_CALL` 1건 기록 | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-007 | 정적 자원 `login.css`, `login.js` 파일 원문 | 정적 보안 계약 검사 | 외부 URL(`http://`, `https://`, `//`)·`localStorage`·`sessionStorage`·`document.cookie`·`innerHTML`·`outerHTML`·`insertAdjacentHTML`·`eval(`·`new Function`·`console.log` 없음 | P0 | 구현 터미널 `t2z` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-008 | 정적 자원 `login.js`·`login.html` 원문 | 오류 코드 매핑 및 정책 안내 검증 | `AUT-APP-001`, `AUT-APP-002`, `AUT-APP-003`, `AUT-APP-007`, `AUT-APP-008`, `AUT-APP-009`, `AUT-APP-010`, `AUT-APP-011`, `AUT-APP-012`, `AUT-APP-013`, `AUT-VAL-005`, `CMN-VAL-003`, `CMN-DOM-001` 매핑이 모두 존재하고, `login.html`에 비밀번호 작성 규칙(2종 10자/3종 8자/최대 72자/ASCII)과 90일 변경 주기 안내가 포함됨 | P1 | 구현 터미널 `t2z` |

---

## 6. Integration scenarios

신규 통합 테스트 클래스:
- `OperatorLoginWebIntegrationTest`: `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles({"test", "account-persistence"})`, `@Import` 없음(기존 `OperatorLoginIntegrationTest`·`OperatorOtpIntegrationTest`와 Spring 컨텍스트 공유).
- 기존 회귀 확인 대상(변경 불필요 예상): `OpenApiSpecificationIntegrationTest`, `OperatorLoginIntegrationTest`, `OperatorOtpIntegrationTest`, `OperatorPasswordChangeIntegrationTest`, `OperatorAccessLogIntegrationTest`, `OperatorSessionLifetimeIntegrationTest`, `DevProfileBootIntegrationTest`.

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-001 | `SecurityConfiguration`, `OperatorLoginPageController`, 정적 리소스 핸들러 | 익명 요청 | `GET /admin/login`, `GET /admin/login/login.css`, `GET /admin/login/login.js` 호출 | 3개 모두 200 OK. 각각 `text/html`, `text/css`, `javascript` 계열 Content-Type 반환. HTML에 `data-initial-state="anonymous"` 포함 | 없음 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-002 | `SecurityConfiguration` | 익명 요청 / `ROLE_USER` JWT 요청 / `ROLE_OPERATOR_OTP_PENDING`·`ROLE_OPERATOR_PASSWORD_CHANGE` 세션 | 비허용 경로(`GET /admin/login/`, `GET /admin/login/unknown.js`, `GET /admin/login.html`, `GET /admin-web/login.html`, `POST /admin/login/login.css`, `DELETE /admin/login`, `GET /admin/filtering/manual-review-cases`, `GET /api/v1/operator/report-cases`, `GET /`) 호출 | 익명은 모두 401(JSON `CMN-VAL-003`), 제한 운영자 세션은 각각 403 `AUT-APP-012` / `AUT-APP-008`, `ROLE_USER` JWT는 `/admin/**`·`/api/v1/operator/**` 401. 기존 권한 규칙 불변 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-003 | `SecurityConfiguration` 헤더 필터 | 익명 및 인증 요청 | `GET /admin/login`, `GET /admin/login/login.css`, `GET /admin/login/login.js` 응답 헤더 확인 | `Content-Security-Policy`에 `default-src 'none'`, `script-src 'self'`, `style-src 'self'`, `connect-src 'self'`, `frame-ancestors 'none'`, `object-src 'none'` 포함(`'unsafe-inline'`·`'unsafe-eval'` 없음). `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy` 포함. HTML에 `Cache-Control` `no-store` 포함 | 없음 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-004 | `OperatorLoginPageController`, `SecurityConfiguration`, `SPRING_SESSION` | 익명 → 로그인(OTP 대기) → OTP(변경 필요) → 비밀번호 변경(완료) 각 단계 쿠키 | 각 단계 쿠키로 `GET /admin/login` 호출(새로고침 시뮬레이션) | 익명 호출은 `SPRING_SESSION` 행을 생성하지 않고 `anonymous`. OTP 대기 쿠키는 `otp-pending`. 변경 필요 쿠키는 `password-change-required`. 완료 쿠키는 `authenticated` | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-005 | 전체 인증 스택 (`GET /admin/login` → `/admin/csrf` → `/admin/login` → `/admin/otp` → `/admin/logout`) | 시드 + OTP 등록 + 비밀번호 변경 완료 운영자 | 브라우저 쿠키·CSRF 흐름을 그대로 재현: 화면 GET → CSRF 발급 → 로그인 POST(세션 발급) → CSRF 재취득 → OTP POST(세션 ID 재발급) → 화면 GET(`authenticated`) → 로그아웃 POST → 이전 세션으로 화면 GET 및 운영자 API 호출 | 로그인·OTP마다 `SESSION` 쿠키 값 변경. 완료 시 `GET /admin/login`이 `authenticated` 반환. 로그아웃 후 이전 쿠키로 `GET /admin/login`은 `anonymous`, `/api/v1/operator/report-cases`는 401 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-006 | 전체 인증 스택 (초기 비밀번호 강제 변경 흐름) | 시드 + OTP 등록(초기 비밀번호 `password_change_required=true`) 운영자 | 로그인 → OTP(`passwordChangeRequired: true`) → `GET /admin/login` → 보호 API 호출 → `POST /admin/password` → `GET /admin/login` → 보호 API 호출 | OTP 직후 `GET /admin/login`은 `password-change-required`, 보호 API는 403 `AUT-APP-008`. 비밀번호 변경 후 `SESSION` 쿠키가 바뀌고 `GET /admin/login`은 `authenticated`, 보호 API는 200 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-007 | `OperatorAccessLogFilter`, `operator_access_log` | 시드 + OTP 등록 운영자 | 익명/OTP 대기/변경 필요/정상 운영자 세션으로 각각 `GET /admin/login`, `GET /admin/login/login.css`, `GET /admin/login/login.js` 반복 호출 + 로그인·OTP·비밀번호 변경·운영자 API·로그아웃 수행 | `operator_access_log`에 `GET /admin/login`, `login.css`, `login.js` 행이 **단 1건도 없음**. 기존 `LOGIN_SUCCEEDED`, `OTP_SUCCEEDED`, `API_CALL(POST /admin/password, GET /api/v1/operator/report-cases)`, `LOGOUT`만 정확히 기존과 동일하게 남음. 인증된 세션의 `DELETE /admin/login`은 `API_CALL`로 남음 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-008 | `OperatorSessionAbsoluteTimeoutFilter`, `OperatorLoginController` | 만료된 세션(12h 절대 만료 및 8h 미사용 만료 `SPRING_SESSION` 조작) + 실패/잠금/한도 케이스 | 만료 쿠키로 `GET /admin/login` 호출 및 `POST /admin/password` 호출 / 존재하지 않는 계정 vs 잘못된 비밀번호 `POST /admin/login` | 만료 쿠키의 `GET /admin/login`은 200 `anonymous` + 만료 세션 행 삭제. 만료 쿠키의 `POST /admin/password`는 401 `CMN-VAL-003`. 로그인 실패 두 케이스는 기존과 동일하게 401 `AUT-APP-001`로 구분 불가 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-009 | `OutputCaptureExtension`, `HttpRequestLoggingFilter`, `operator_access_log` | 시드 + OTP 등록 운영자 | 화면 GET → 로그인 → OTP → 비밀번호 변경 → 로그아웃 전체 흐름 동안 stdout/로그 캡처 | HTML·CSS·JS·API 응답, 캡처된 로그, `operator_access_log` 어디에도 비밀번호·새 비밀번호·OTP 코드·TOTP secret·`XSRF-TOKEN` 원문이 없음 | TRUNCATE |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-010 | `OpenApiSpecificationIntegrationTest` | 전체 컨텍스트(`test` 프로필) | `GET /v3/api-docs` 조회 및 기존 `docs/api/openapi.json` 비교 | `GET /admin/login`, `login.css`, `login.js`가 OpenAPI 스펙에 포함되지 않으며, `docs/api/openapi.json` 변경이 0건(기존 API 계약 불변) | 없음 |

### 6.1 브라우저 확인 시나리오 (구현 후 로컬 실행 환경 확인)

승인·구현 뒤 로컬 앱 기동(`local` 프로필, 합성 시드 계정 + TOTP 생성) 상태에서 실제 브라우저(자동 브라우저 도구 또는 수동 검증)로 아래 항목을 확인하고 보고서에 증거를 남긴다. (실행 불가 환경이면 `BLOCKED`와 사유를 명시하고 실행했다고 적지 않는다.)

| Scenario ID | Action | Expected result | Priority |
| --- | --- | --- | --- |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-001 | `/admin/login` 접속 → 로그인 → OTP 검증 → 새로고침(F5) → 로그아웃 → 새로고침(F5) | 각 단계가 화면 전환되며 F5 후에도 `otp-pending` → `authenticated` → `anonymous` 상태가 서버 세션과 일치. Network 탭에서 `SESSION` 쿠키 재발급 및 `X-XSRF-TOKEN` 전송 확인 | P0 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-002 | 초기 비밀번호 계정으로 로그인 → OTP 통과 → 강제 비밀번호 변경 화면에서 F5·뒤로 가기 시도 → 규칙 위반 입력 → 정상 변경 → 완료 화면 진입 → 자발적 비밀번호 변경 → 로그아웃 | 강제 변경 중 완료 화면 버튼 미노출, F5·뒤로 가기 시 강제 변경 화면 유지. 규칙 위반 시 한국어 존댓말 안내. 변경 완료 후 완료 화면 전환 | P0 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-003 | 로그인 실패(없는 계정 vs 틀린 비밀번호) → 5회 실패 잠금(423) → OTP 틀림/재사용(400) | 없는 계정과 틀린 비밀번호가 동일한 문구 표시. 잠금·OTP 오류 문구가 한국어 존댓말로 표시되고 민감 입력란이 비워짐 | P0 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-004 | 로그인 후 DB에서 세션 만료 처리 → 화면에서 로그아웃 또는 비밀번호 변경 클릭 | 401 응답 후 입력란 초기화, 로그인 화면으로 복귀, 세션 만료 안내 표시 및 재로그인 가능 | P1 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-005 | 전 과정 동안 DevTools Console·Network·Application Storage 확인 | CSP 위반 오류 0건, 콘솔에 비밀번호·OTP·토큰 출력 0건, `localStorage`/`sessionStorage` 비어 있음, URL에 비밀번호·OTP 없음 | P0 |

---

## 7. Cross-cutting scenarios

### Database and transactions

- 본 작업은 DB 스키마(Flyway migration)나 도메인 트랜잭션을 추가·변경하지 않는다.
- 익명 사용자의 `GET /admin/login`·CSS·JS 요청이 `SPRING_SESSION` 테이블에 세션을 쓰지 않는지 INT-004로 검증한다.
- 인증된 사용자의 화면 GET이 `operator_access_log` 테이블에 행을 쓰지 않는지 INT-007로 검증한다.

### Concurrency and idempotency

- `OperatorLoginPageController`는 기동 시 불변 `String` 템플릿을 메모리에 적재하고 요청마다 상태 없이 치환하므로 스레드 안전하다.
- `login.js`는 각 폼 제출 중 버튼을 `disabled` 처리해 더블 클릭으로 인한 중복 로그인·중복 OTP 제출(같은 time step 재사용으로 `AUT-APP-011` 유발 및 실패 카운터 증가)을 방지한다.

### External APIs

- 외부 API 및 외부 CDN 호출은 0건이다. 모든 폰트·스타일·스크립트는 백엔드 동일 출처와 시스템 폰트만 사용한다.

### Failure recovery and reconciliation

- `GET /admin/csrf` 초기 취득이 일시 네트워크 오류로 실패하면 화면에 오류 안내와 "다시 불러오기" 동작을 제공하며, CSRF 토큰이 없는 상태로 POST를 보내지 않는다(제출 시 토큰이 비어 있으면 먼저 `GET /admin/csrf`를 시도).
- 세션 만료(`401`) 또는 서버 재시작으로 세션이 사라진 경우 브라우저가 로그인 화면으로 안전 복귀하고 `GET /admin/csrf`를 재취득해 즉시 재로그인할 수 있다.
- HTML 리소스(`classpath:admin-web/login.html`)가 누락되거나 플레이스홀더가 깨진 경우 기동 시점에 `IllegalStateException`으로 fail-fast 실패시켜 잘못된 화면이 서빙되지 않게 한다.

---

## 8. Test data and isolation

- **Fixtures**: 합성 운영자 계정(`OperatorSeedService` + `OperatorTestAccounts.enrollOtp`), `application-test.yml`의 합성 key fixture만 사용한다. 실제 운영자 아이디·비밀번호·TOTP secret·`.env` 값은 사용하지 않는다.
- **Database isolation**: 기존 통합 테스트(`OperatorLoginIntegrationTest`, `OperatorAccessLogIntegrationTest`)와 동일한 `@ActiveProfiles({"test", "account-persistence"})` 공유 컨텍스트 + `@BeforeEach`에서 `operator_access_log`, `operator_credential`, `user_account`, `SPRING_SESSION`, 테스트 `region_code` 정리.
- **IP Rate Limit 격리**: 공유 컨텍스트의 `AuthRequestRateLimiter` 메모리 카운터가 다른 테스트와 충돌하지 않도록 `OperatorLoginWebIntegrationTest`는 문서용 대역(`192.0.2.0/24`)의 테스트별 고유 주소를 `RequestPostProcessor`로 지정한다(`OperatorAccessLogIntegrationTest`와 동일 패턴).
- **Clock/randomness**: TOTP 코드는 컨텍스트 `Clock` 기반 `OperatorTestAccounts.otpCode(...)` 사용. 세션 만료 테스트는 `OperatorSessionLifetimeIntegrationTest`와 동일하게 `SPRING_SESSION` 행의 시각 컬럼을 직접 조정해 별도 `Clock` 컨텍스트 분리를 피한다.
- **External API doubles**: 없음.
- **Cleanup**: 테스트 클래스 `@BeforeEach`에서 대상 테이블 정리(기존 통합 테스트 lifecycle 준수).

실제 자격 증명이나 `.env` 값을 기록하지 않는다.

---

## 9. Execution contracts

### 9.1 실행 순서 및 소유권

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 1 | 오케스트레이터(Claude 세션) | `TASK.md` | 계약·승인 전달 | Issue·branch·TASK 일치, 사람 승인 기록 |
| 2 | 구현 터미널 `t2z` (현재 단계) | `docs/test-plans/gh-427-TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB.md` | 계획·설계 | 사람 승인 대기 후 정지 |
| 3 | 구현 터미널 `t2z` (승인 후) | 아래 9.2절 전체 파일 + 테스트 보고서 | UNIT-001~008, INT-001~010, BROWSER-001~005 | `./gradlew test`, `./gradlew integrationTest`, `./gradlew javaConventionCheck`, 브라우저 확인, `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` |
| 4 | 독립 리뷰(Claude 세션, 구현 후) | 소스 수정 권한 없음 | 전체 | 실제 diff·검증 출력·범위 밖 파일 불변 검토 |

### 9.2 수정·신규 파일 전체 목록 (승인 대상)

| 구분 | 파일 경로 | 변경 유형 | 요약 |
| --- | --- | --- | --- |
| Production Java | `src/main/java/com/dnd/qello/auth/web/OperatorWebSessionState.java` | 신규 | 4종 웹 초기 세션 상태 enum과 `OperatorAccessContext` 기반 fail-closed 판별 |
| Production Java | `src/main/java/com/dnd/qello/auth/web/OperatorLoginPageController.java` | 신규 | `@Hidden @Controller`, `GET /admin/login` HTML 제공(`no-store`, 상태·변경주기 일수 치환) |
| Production Java | `src/main/java/com/dnd/qello/auth/web/OperatorAccessContext.java` | 수정 | `isFullOperatorSession()` package-private 메서드 추가 |
| Production Java | `src/main/java/com/dnd/qello/auth/config/SecurityConfiguration.java` | 수정 | GET 3경로 정확 일치 `permitAll()`, 보안 헤더(CSP 등) 명시, `OperatorAccessLogFilter` 제외 3경로 추가 |
| HTML / 정적 자산 | `src/main/resources/admin-web/login.html` | 신규 | 4단계 로그인 화면 HTML (`static/` 외부, inline script/style/handler 0개) |
| HTML / 정적 자산 | `src/main/resources/static/admin/login/login.css` | 신규 | 로그인 화면 전용 스타일시트(외부 CDN·웹폰트 없음) |
| HTML / 정적 자산 | `src/main/resources/static/admin/login/login.js` | 신규 | CSRF 취득·API 호출·뷰 전환·오류 안내·bfcache 방어 스크립트 |
| Unit Test | `src/test/java/com/dnd/qello/auth/web/OperatorLoginPageControllerTest.java` | 신규 | UNIT-001~004 |
| Unit Test | `src/test/java/com/dnd/qello/auth/web/OperatorAccessContextTest.java` | 수정 | UNIT-005 추가 |
| Unit Test | `src/test/java/com/dnd/qello/auth/web/OperatorAccessLogFilterTest.java` | 수정 | UNIT-006 추가 |
| Unit Test | `src/test/java/com/dnd/qello/auth/web/OperatorLoginWebAssetContractTest.java` | 신규 | UNIT-007~008 |
| Integration Test | `src/integrationTest/java/com/dnd/qello/OperatorLoginWebIntegrationTest.java` | 신규 | INT-001~009 |
| Test Report | `docs/reports/tests/gh-427-TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB.md` | 신규 | 구현·검증 후 보고서 생성 |

참고: `OpenApiSpecificationIntegrationTest`(INT-010) 및 기존 운영자 통합 테스트들은 수정 없이 회귀 통과를 검증한다. 수정이 필요해지면 구현을 멈추고 먼저 보고한다.

---

## 10. Completion criteria

- [ ] 사람 승인 후 구현 시작 (`TASK.md` 승인 상태 반영 확인)
- [ ] 모든 P0 단위·통합 시나리오(UNIT-001~007, INT-001~010) 및 P1 시나리오(UNIT-008) 구현
- [ ] 모든 테스트 메서드에 `@DisplayName` 작성
- [ ] 모든 신규·수정 테스트 클래스 상단 30줄 내 ISO 8601 `Created at`과 `Source scenario: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-...` 검증
- [ ] `./gradlew test` 통과
- [ ] `./gradlew integrationTest` 통과 (기존 운영자 테스트·OpenAPI 스펙 일치 포함)
- [ ] `./gradlew javaConventionCheck` 통과
- [ ] 브라우저 확인 시나리오(BROWSER-001~005) 실행 및 결과 기록 (실행 불가 시 `BLOCKED` 사유 명시)
- [ ] 잠재 문제 분석 및 테스트 보고서(`docs/reports/tests/gh-427-TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB.md`) 생성
- [ ] `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과

---

## 11. Human approval

### 사람이 결정·승인할 항목

| ID | 항목 | 추천안 | 대안 / 비고 |
| --- | --- | --- | --- |
| D1 | 화면 경로·HTML 제공 방식 | 단일 경로 `GET /admin/login` + `@Hidden @Controller`가 `classpath:admin-web/login.html`에 `data-initial-state`(4종 고정값)만 치환해 반환 + CSS/JS는 `static/admin/login/` | 대안: 단계별 별도 경로(`/admin/otp` 등) 또는 `sessionStorage` 사용 |
| D2 | 인증 없이 열 GET 경로 및 #375 접근 기록 제외 목록 | `GET /admin/login`, `GET /admin/login/login.css`, `GET /admin/login/login.js` 정확히 **3개**만 `permitAll()` 및 `OperatorAccessLogFilter` 제외. `/favicon.ico`는 기존 fallback `denyAll()` 유지 | 대안: `/admin/login/favicon.svg` 1경로 추가 개방 |
| D3 | 보안 헤더(CSP 등) 적용 범위 | `backofficeSecurityFilterChain`(`/admin/**`)에 엄격 CSP(`default-src 'none'`, `script-src 'self'`, `style-src 'self'`, `connect-src 'self'`, `frame-ancestors 'none'` 등) + `Referrer-Policy: no-referrer` + `Permissions-Policy` + `X-Frame-Options: DENY` + `Cache-Control: no-store` 적용 | 대안: HTML/정적 자산 응답에만 제한 적용 |
| D4 | CSRF 403(`CMN-DOM-001`) 발생 시 화면 동작 | `GET /admin/csrf`로 토큰을 갱신하고 사용자에게 재시도 안내 표시(자동 재전송 안 함) | 대안: 1회 자동 재전송(실패 카운터 의도치 않은 증가 위험) |
| D5 | 9.2절 소유 파일 목록 및 구현 착수 승인 | 9.2절 파일 목록(13개) 확정 및 2단계(코드·테스트 구현) 진행 승인 | 범위 조정 필요 시 피드백 반영 후 착수 |

- Reviewer: Byuntil
- Decision: D1~D5 추천안 승인
- Approved at: `2026-12-23T13:22:40+09:00`
