# Test Plan: TEST-PLAN-GH-464-LINKS

> Created at: `2026-12-29T20:03:11+09:00`
> GitHub Issue: `#464`
> Status: Approved

## 1. Objective

약관 선택 시 해당 문서로 연결되고 기존 동의 조건이 보존되는지 확인한다.

## 2. Scope

### Included

- 개발 프로필의 세 링크와 버전 바인딩

### Excluded

- 실서버 배포 및 DNS 전환

## 3. Source requirements

| Source | Requirement / acceptance criterion |
| --- | --- |
| GitHub Issue #464 | 개발 프로필 세 URL |
| 앱 시작 응답 | 선택 URL 필드 유지 |

## 4. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| 링크 누락 또는 교차 | 문서 오안내 | 중 | P0 | 유형별 정확한 URL |

## 5. Unit scenarios

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |

단위 로직 변경 없음. 실제 설정 통합 시험으로 검증한다.

## 6. Integration scenarios

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-464-LINKS-INT-001 | Spring 설정 | 네 프로필 | 고정 시각 조회 | dev 세 URL과 기존 버전·시행일·재동의 유지 | 컨텍스트 종료 |

## 7. Cross-cutting scenarios

### Database and transactions

- DB 변경 없음

### Concurrency and idempotency

- 읽기 전용 조회

### External APIs

- 네트워크 호출 없음

### Failure recovery and reconciliation

- 오류 시 병합 보류

## 8. Test data and isolation

- Fixtures: 프로필 YAML
- Database isolation: DB 접근 없는 바인딩
- Clock/randomness: 고정 시각
- External API doubles: 미사용
- Cleanup: 컨텍스트 자동 종료

실제 자격 증명이나 `.env` 값을 기록하지 않는다.

## 9. Execution contracts

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 1 | 통합 시험 담당 | SignupTermsConsentIntegrationTest.java | TEST-PLAN-GH-464-LINKS-INT-001 | profileFilesBindCurrentVersions |

## 10. Completion criteria

- [ ] 모든 P0 시나리오 구현
- [ ] 모든 테스트 메서드에 `@DisplayName`
- [ ] 테스트 클래스 헤더의 timestamp와 source scenario 검증
- [ ] 단위 테스트 통과
- [ ] 통합 테스트 통과
- [ ] 잠재 문제 분석
- [ ] 테스트 보고서 생성

## 11. Human approval

- Reviewer: 요청자
- Decision: 승인, 전체 회귀는 CI
- Approved at: 2026-12-29T20:05:03+09:00
