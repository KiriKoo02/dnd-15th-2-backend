# Test Report: TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB

> Created at: `2026-12-23T13:44:00+09:00`
> GitHub Issue: `#427`
> Branch: `feat/gh-427-operator-login-web`
> Commit: `469d4611` (미커밋 작업 트리 기준)

## 1. Executive summary

- Result: `PASS`. 첫 전체 실행에서 `PushSecretDeploymentIntegrationTest` 31건이 로컬 도구 부재로 실패했고, 도구를 갖춘 독립 재실행에서 모두 통과했습니다(5절).
- Tested scope:
  - 단위 테스트 전체(`test`: 245개 클래스, 2,080건 통과, 신규/수정 UNIT-001~008 포함)
  - Java 컨벤션 검사(`javaConventionCheck`: Spotless, Checkstyle, ArchUnit, Baseline 통과)
  - 신규 웹 통합 테스트 `OperatorLoginWebIntegrationTest`(INT-001~009, 9건 통과)
  - 관련 운영자·OpenAPI·dev 부트 통합 테스트 7개 클래스(INT-010 포함 71건 통과, `docs/api/openapi.json` 변경 0건)
  - 전체 통합 테스트 스위트 실행 시 `PushSecretDeploymentIntegrationTest`를 제외한 나머지 **1,124건 전부 통과**
  - 실브라우저(`Google Chrome` headless CDP, `local` 프로필 + 임시 PostGIS 컨테이너) `BROWSER-001`~`005` 전체 통과 및 1280×800·390×844 스크린샷 9종 시각 검수 완료
  - 하네스 정적 검증(`./harness check`, `./harness pr-ready`, `npm run hooks:validate`, `git diff --check`) 통과
- Unverified scope:
  - 실제 HTTPS 앞단 Caddy 경유 브라우저 검증(로컬 HTTP `local` 프로필에서만 수행, `dev` 서버 호출 금지)
- Release recommendation: 병합 가능. 배포 뒤 HTTPS에서 화면과 `Secure` 쿠키를 확인합니다.

## 2. Environment

| Item | Version / safe description |
| --- | --- |
| Java | OpenJDK 21 (Temurin 21.0.13.1 LTS) |
| Spring Boot | 3.5.16 |
| Database | PostgreSQL 16 + PostGIS 3.5 (Testcontainers 및 브라우저 검증용 임시 로컬 컨테이너, 테스트 종료 후 삭제) |
| Browser | Google Chrome 159 (headless CDP, 1280×800 및 390×844 뷰포트) |
| Test runner | JUnit 5 (Gradle 8.14.3) |

## 3. Execution results

| Command / suite | Result | Tests | Duration | Evidence |
| --- | --- | --- | --- | --- |
| `./gradlew javaConventionCheck` | PASS | Spotless·Checkstyle·ArchUnit·Source·Baseline | 포함(1m 27s) | 경고·위반 0건 |
| `./gradlew test --rerun-tasks` | PASS | 245 classes, 2,080 passed, 0 failed | 39.77s (합계) | UNIT-001~008 포함 전수 통과 |
| `./gradlew integrationTest` (대상 8개 클래스, `--rerun-tasks`) | PASS | 8 classes, 80 passed, 0 failed | 13.19s (합계) | `OperatorLoginWebIntegrationTest`(9), `OpenApiSpecificationIntegrationTest`(17), `OperatorLoginIntegrationTest`(10), `OperatorOtpIntegrationTest`(5), `OperatorPasswordChangeIntegrationTest`(12), `OperatorAccessLogIntegrationTest`(14), `OperatorSessionLifetimeIntegrationTest`(8), `DevProfileBootIntegrationTest`(5) |
| `./gradlew check --rerun-tasks` (독립 재실행, PyYAML 추가) | FAIL (환경 문제) | unit 2,080 passed; integration 1,152 passed / 3 failed | 7m 8s | 실패 3건은 로컬에 `terraform` 실행 파일이 없어 발생 |
| `./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest'` (독립 재실행, PyYAML·Terraform 1.13.5 추가) | PASS | 31 passed, 0 failed | 3m 40s | 위 3건을 포함해 클래스 전체 통과 |
| `./gradlew check` (전체 스위트 1회 실행) | FAIL (환경 문제) | unit 2,080 passed; integration 1,124 passed / 31 failed | 3m 14s | 실패 31건 전부 `PushSecretDeploymentIntegrationTest` (`ModuleNotFoundError: No module named 'yaml'`, 5절 참조) |
| 실브라우저 검증 (`BROWSER-001`~`005`, `local` 프로필) | PASS | 5 scenarios passed | 28s | CSP 위반 0건, JS 예외 0건, `localStorage`/`sessionStorage` 비어 있음, 회전된 `SESSION` 7건, `X-XSRF-TOKEN` 20/20건, `GET /admin/login*` 접근 기록 0건, 스크린샷 9종(`.harness-local/shots/`) |
| `./harness check` | PASS | 9 validators | ~2s | secret preflight, JUnit policy, conventions, hooks 통과 |
| `./harness pr-ready` (project-tests 제외) | PASS | branch·sync·check·diff | ~2s | 로컬 PR 준비 정적 게이트 통과 |
| `npm run hooks:validate` | PASS | Husky hook checks | <1s | 통과 |
| `git diff --check` | PASS | whitespace / EOF | <1s | 위반 0건 |

## 4. Scenario results

| Scenario ID | Result | Test class / method | Notes |
| --- | --- | --- | --- |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-001 | PASS | `OperatorLoginPageControllerTest#rendersAnonymousHtmlWithNoStoreAndConfiguredMaxAge`, `rejectsTemplateWithoutRequiredPlaceholders` | UTF-8 HTML, `no-store`, `anonymous`, `90일`, 누락 플레이스홀더 fail-fast |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-002 | PASS | `OperatorLoginPageControllerTest#mapsAuthorityToInitialState`, `anonymousAndEmptyContextMapToAnonymous` | 4종 권한 매핑 및 미정의 권한 `anonymous` fail-closed |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-003 | PASS | `OperatorLoginPageControllerTest#htmlContainsNoInlineScriptsStylesHandlersOrExternalUrls` | inline script/style/handler·외부 URL 0건 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-004 | PASS | `OperatorLoginPageControllerTest#formsUsePostAndSensitiveInputsHaveNoNameAttribute` | 모든 `<form>` `method="post"`, 민감 `<input>` `name` 속성 미사용 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-005 | PASS | `OperatorAccessContextTest#fullOperatorSessionMatchesOnlyOperatorRole` | `ROLE_OPERATOR`만 `true` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-006 | PASS | `OperatorAccessLogFilterTest#skipsLoginWebGetPathsButRecordsOtherMethods` | GET 3경로(퍼센트 인코딩 포함) 제외, `DELETE`/`PUT` 기록 유지 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-007 | PASS | `OperatorLoginWebAssetContractTest#staticAssetsContainNoExternalUrlsStorageOrUnsafeApis` | 외부 URL, `localStorage`/`sessionStorage`, `document.cookie`, `innerHTML`, `eval`, `console.log` 부재 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-UNIT-008 | PASS | `OperatorLoginWebAssetContractTest#assetsCoverAllErrorCodesAndSecurityPolicyNotices` | 13개 오류 코드 매핑 및 비밀번호 규칙·90일 주기·잠금·`aria-live` 포함 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-001 | PASS | `OperatorLoginWebIntegrationTest#publicLoginWebGetPathsAreAccessible` | GET 3경로 200 및 Content-Type 확인 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-002 | PASS | `OperatorLoginWebIntegrationTest#unpermittedPathsAndMethodsRemainBlocked` | 비허용 경로·메서드 401, 앱 `ROLE_USER` 403/401, 제한 세션 403 `AUT-APP-012`/`008` 유지 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-003 | PASS | `OperatorLoginWebIntegrationTest#responsesIncludeStrictSecurityHeaders` | CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, `no-store` |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-004 | PASS | `OperatorLoginWebIntegrationTest#initialStateMatchesCurrentSessionWithoutCreatingAnonymousSession` | 익명 세션 미생성, 단계별 `data-initial-state` 동기화 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-005 | PASS | `OperatorLoginWebIntegrationTest#completeLoginOtpLogoutWebFlow` | 화면→CSRF→로그인→OTP(세션 재발급)→완료→로그아웃 연쇄 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-006 | PASS | `OperatorLoginWebIntegrationTest#forcedPasswordChangeLocksStateUntilPasswordUpdated` | 초기 비밀번호 강제 변경 고정 및 변경 후 세션 재발급·잠금 해제 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-007 | PASS | `OperatorLoginWebIntegrationTest#loginWebGetRequestsDoNotPolluteOperatorAccessLog` | 전 단계 GET 3경로 기록 0건, 기존 `LOGIN_SUCCEEDED`·`OTP_SUCCEEDED`·`API_CALL`·`LOGOUT` 유지 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-008 | PASS | `OperatorLoginWebIntegrationTest#expiredSessionRecoversToAnonymousAndFailedLoginsStayIndistinguishable` | 12h 절대 만료·8h 미사용 만료 복구, 계정 열거 불가 유지 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-009 | PASS | `OperatorLoginWebIntegrationTest#neverExposesSecretsAcrossWebResponsesLogsOrAccessLog` | 응답·서버 로그·접근 기록 비밀값 부재 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-INT-010 | PASS | `OpenApiSpecificationIntegrationTest` (17건 전체 통과) | `@Hidden` 적용으로 `docs/api/openapi.json` diff 0건 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-001 | PASS | Chrome headless CDP (`verify_browser.mjs`) | 로그인→OTP→F5→로그아웃→F5, 세션 쿠키 회전 7회, `X-XSRF-TOKEN` 20/20건 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-002 | PASS | Chrome headless CDP (`verify_browser.mjs`) | 초기 비밀번호 강제 변경(취소 버튼 숨김, F5·뒤로 가기 우회 불가)→규칙 오류→변경 완료→자발적 변경 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-003 | PASS | Chrome headless CDP (`verify_browser.mjs`) | 계정 없음/비밀번호 불일치 동일 문구, 5회 실패 잠금(423), OTP 틀림·재사용 동일 문구 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-004 | PASS | Chrome headless CDP (`verify_browser.mjs`) | DB 세션 삭제 후 로그아웃 클릭→401→로그인 화면 복귀 및 재로그인 성공 |
| TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB-BROWSER-005 | PASS | Chrome headless CDP (`verify_browser.mjs`) | CSP 위반 0건, JS 예외 0건, storage 0건, 콘솔·URL 비밀값 0건, 1280px·390px 가로 넘침 없음 |

## 5. Failures and diagnostics

### 테스트 환경 문제 (구현 무관)

- **실패한 명령**: `./gradlew check` (및 이를 내부 호출하는 `./harness pr-ready --project-tests`)
- **오류 요약**: `com.dnd.qello.infrastructure.PushSecretDeploymentIntegrationTest` 31건 전체가 `ModuleNotFoundError: No module named 'yaml'`로 실패.
- **재현 조건**: 로컬 macOS 호스트의 `python3`(`/opt/homebrew/bin/python3`, `/usr/bin/python3`)에 `PyYAML` 패키지가 설치되어 있지 않은 상태에서 `PushSecretDeploymentIntegrationTest`가 `ProcessBuilder("python3", ...)`로 스크립트를 실행할 때 발생(`origin/main`과 동일한 파일이며 본 작업에서 `infra/`·해당 테스트 미수정).
- **해소**: 2026-12-23T13:56:38+09:00 독립 재실행에서 PyYAML과 Terraform 1.13.5를 임시 경로에 추가해 31건이 모두 통과했습니다. 소스와 테스트는 수정하지 않았습니다.

## 6. Potential issues

### Application code

- `GET /admin/login`은 `GlobalExceptionHandler`가 처리하는 JSON API와 같은 `backofficeSecurityFilterChain`을 공유한다. 존재하지 않는 메서드(예: `DELETE /admin/login`)는 `GlobalExceptionHandler`의 기본 `Exception` 핸들러로 500 `CMN-INFRA-001`이 반환된다(기존 저장소 동작과 동일하며 보안상 우회 없음).
- `GET /favicon.ico`는 D2 결정대로 fallback `denyAll()`(401)을 유지하므로 브라우저 DevTools Network에 401 항목 1건이 찍힐 수 있다(기능·보안 영향 없음).

### Infrastructure and resource limits

- `dev` 앞단 Caddy는 `reverse_proxy app:8080`만 수행하며 보안 헤더를 덮어쓰지 않음을 확인했으나, 향후 CDN·프록시를 추가할 경우 `Cache-Control: no-store`와 `Content-Security-Policy`가 덮어쓰이지 않도록 확인이 필요하다.

### Database and migrations

- DB 스키마·Flyway 마이그레이션 변경 없음. 익명 `GET /admin/login`이 `SPRING_SESSION` 행을 생성하지 않음을 INT-004로 확인했다.

### Concurrency and idempotency

- `OperatorLoginPageController`는 불변 `String` 템플릿과 양의 정수만 보관해 스레드 안전하다.
- `login.js`는 요청 진행 중 제출·로그아웃 버튼을 비활성화(`busy`)해 더블 클릭으로 인한 OTP 동일 step 재사용(`AUT-APP-011`) 오발을 방지한다.

### Transactions and event ordering

- 인증·접근 기록 트랜잭션 경계는 변경하지 않았다. `OperatorAccessLogFilter` 제외 목록에 GET 3경로만 정확히 추가해 기존 `LOGIN_SUCCEEDED`, `OTP_SUCCEEDED`, `API_CALL`, `LOGOUT` 순서를 보존했다.

### External APIs

- 외부 CDN·폰트·외부 API 호출 0건.

### Failure recovery and reconciliation

- `GET /admin/csrf` 초기 취득이 실패하면 화면에 "보안 토큰 다시 불러오기" 버튼을 노출하고, 토큰 없이 POST를 전송하지 않는다.
- 세션 만료(`401`)나 서버 재시작으로 세션이 소실되면 민감 입력란을 비우고 로그인 화면으로 복귀하며 CSRF 토큰을 재취득한다.

## 7. Regression and residual risk

- 기존 운영자 인증·OTP·비밀번호 변경·세션 수명·접근 기록·OpenAPI·`dev` 프로필 부트 통합 테스트 7개 클래스(71건)와 전체 단위 테스트(2,080건)에서 회귀 0건.
- 잔여 위험:
  - HTTPS(Caddy TLS 종단) 환경의 `Secure` 쿠키 실브라우저 동작은 로컬 HTTP 검증 범위 밖이므로 배포 후 확인 대상이다.

## 8. Artifacts

- Test plan: `docs/test-plans/gh-427-TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB.md`
- Browser screenshots (로컬 증빙, `.harness-local/` 미커밋): `.harness-local/shots/01-login-desktop-1280.png` ~ `09-session-expired-1280.png`
- CI run: PR 생성 후 실행 예정
- Related ADR: `docs/adr/0006-split-operator-and-device-authentication.md`, `docs/adr/0010-require-totp-second-factor-for-operator-login.md`
- PR: 독립 리뷰 및 승인 후 생성 예정

## 9. Reviewer checklist

- [x] 보고서에 `.env` 값이나 비밀정보가 없음
- [x] 미실행·환경 실패 테스트가 명시됨
- [ ] 잠재 문제에 후속 GitHub Issue가 연결됨 (현재 별도 후속 Issue 필요 항목 없음)
- [ ] 실행 결과와 PR 설명이 일치함 (PR 생성 시 확인)
