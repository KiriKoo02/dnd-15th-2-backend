# Test Report: TEST-PLAN-GH-464-LINKS

> Created at: `2026-12-29T20:07:48+09:00`
> GitHub Issue: `#464`
> Branch: `fix/gh-464-terms-web-links`
> Commit: `a2de31e4`

## 1. Executive summary

- Result: PASS
- 개발 프로필의 세 문서 링크 및 프로필별 동의 조건을 확인했다.
- 전체 회귀는 CI에서 수행한다. 공개 도메인에서 문서를 확인한 후 병합한다.

## 2. Environment

Java 21, Spring Boot 3.5.16, JUnit 5. 설정 검증에는 DB 쿼리가 필요 없다.

## 3. Execution results

| Command / suite | Result | Tests | Duration | Evidence |
| --- | --- | --- | --- | --- |
| integrationTest 필터 실행 | PASS | 1 | 0.32s | JUnit XML 실패·오류·건너뜀 각 0건 |
| 전체 단위 및 통합 | NOT_RUN | — | — | CI 위임 |

## 4. Scenario results

| Scenario ID | Result | Test class / method | Notes |
| --- | --- | --- | --- |
| TEST-PLAN-GH-464-LINKS-INT-001 | PASS | SignupTermsConsentIntegrationTest.profileFilesBindCurrentVersions | 네 프로필과 세 문서 대조 |

## 5. Failures and diagnostics

실패 없음.

## 6. Potential issues

- 개발 설정의 서비스·개인정보·위치 약관 URL만 변경했다. 버전·시행일·재동의 조건은 동일하다.
- 데이터베이스, 트랜잭션, 이벤트, 동시성 및 외부 호출 변경 없음.
- 웹 호스팅이나 인증서 오류 시 링크가 열리지 않는다. 장애 시 이전 설정으로 복귀한다.

## 7. Regression and residual risk

미리보기에서 문서 본문과 임시 안내를 확인했다. 정식 도메인의 HTTPS 응답과 앱에서의 실제 이동은 배포 단계에서 확인한다.

## 8. Artifacts

- Test plan: docs/test-plans/gh-464-TEST-PLAN-GH-464-LINKS.md
- CI 및 PR은 #464에서 추적한다. 별도 ADR 변경 없음.

## 9. Reviewer checklist

- [x] 비밀정보 제외 및 미실행 범위 명시
- [ ] 공개 웹 연결과 CI 결과 확인
