# Test Report: TEST-PLAN-GH-452-PRESENCE-COUNTRY

> Created at: `2026-12-29T16:12:54+09:00`
> GitHub Issue: `#452`
> Branch: `feat/gh-452-presence-country`
> Commit: `b4adc1f3` 위의 미커밋 변경

## 1. Executive summary

- Result: `PARTIAL`
- Tested scope: 계획의 단위 10개, 통합 7개 시나리오 전부와 전체 회귀 테스트. 최종 코드에서 실패로 남은 테스트는 없다.
- Unverified scope: `./harness pr-ready --project-tests`가 한 번에 통과한 기록이 없다. 도구가 없어 실패한 클래스는 도구를 갖춘 뒤 따로 통과했다. 실제 서버의 메모리와 동시 요청 부하는 측정하지 않았다.
- Release recommendation: pre-push 또는 CI에서 전체 검증이 통과하고, 위치 약관 확인이 끝난 뒤 병합한다.

## 2. Environment

| Item | Version / safe description |
| --- | --- |
| Java | 21 (Gradle toolchain) |
| Spring Boot | 3.5.16 |
| Database | Testcontainers PostGIS 16-3.5 |
| Test runner | JUnit 5 |
| 추가 도구 | PyYAML 6.0.5, Terraform 1.17.1. 배포 스크립트 테스트용이며 임시 폴더에 두었다 |

## 3. Execution results

| Command / suite | Result | Tests | Duration | Evidence |
| --- | --- | --- | --- | --- |
| Unit (`pr-ready` 안에서 실행) | 통과 | 2,182 | 39초 | 실패 0 |
| Integration (`pr-ready` 안에서 실행) | 실패 | 1,215 중 1,205 통과 | 6분 44초 | 실패 10건은 모두 `PushSecretDeploymentIntegrationTest`. `terraform` 명령 없음 |
| `PushSecretDeploymentIntegrationTest` (도구 설치 후) | 통과 | 38 | 5분 16초 | 실패 0 |
| `CountryResolverPerformanceIntegrationTest` | 통과 | 1 | - | 4절 |
| `DirectionMatchingPerformanceIntegrationTest`, `DirectionMatchingE3PerformanceIntegrationTest` | 통과 | 두 클래스 | 14초, 2분 7초 | 정리 코드 수정 확인용. DB는 CPU 1개, 2GiB |
| `./harness test-run` | 중단 | - | - | 전체 테스트를 다시 실행하는 명령이라 중복이어서 멈췄다 |

## 4. Scenario results

| Scenario ID | Result | Test class / method | Notes |
| --- | --- | --- | --- |
| UNIT-001~003 | 통과 | `CountryResolverTest.resolvesCountry` | 독도 두 섬은 KR |
| UNIT-004 | 통과 | `resolvesCountry`, `acceptsCoordinateLimits` | |
| UNIT-005 | 통과 | `returnsEmptyWithoutCountry` | 바다, 크림반도 |
| UNIT-006 | 통과 | `matchesSeededCountriesExceptDocumentedCodes`, `excludesEnclave` | V29와의 차이는 UM, XK. 경계의 닫힘과 좌표 범위는 로드할 때 검사한다 |
| UNIT-007 | 통과 | `rejectsMissingOrCorruptedBoundaries` | |
| UNIT-008~009 | 통과 | `DirectionPresenceServiceTest` | |
| UNIT-010 | 통과 | `DirectionPresenceServiceTest`의 기존 거부 테스트 확장 | 거부한 요청은 국가를 찾지 않는다 |
| INT-001 | 통과 | `ActiveUserPresenceApiIntegrationTest.storesCountryOfCurrentLocation` | |
| INT-002, INT-006 | 통과 | `fallsBackToAccountRegionWithoutExposingLocation` | |
| INT-003 | 통과 | `DirectionMatchingVerticalFlowIntegrationTest.showsCountryOfLocationInFeeds` | 질문 US, 답변 JP |
| INT-004 | 통과 | `keepsCountryOfPostsSentBeforeMoving` | 이동 뒤 같은 요청을 재전송해도 기존 질문을 돌려준다 |
| INT-005 | 통과 | `keepsCountryWithNewestObservation` | |
| INT-007 | 통과 | `CountryResolverPerformanceIntegrationTest` | p50 4.4us, p95 17.6us, 로드 220ms, 상주 메모리 4.0MB. 기준은 p95 5ms, 64MB |

추가 대조: 원본 데이터를 Shapely로 판별한 결과와 고정 시드 좌표 30,000개를 비교했다. 9,036개가 육지였고
40개가 달랐다. 37개는 원본에 국가 코드가 없는 구역, 3개는 제외한 크림반도다. 이 대조는 저장소에 넣지 않은 일회성 확인이다.

## 5. Failures and diagnostics

| 실패 | 분류 | 원인과 조치 |
| --- | --- | --- |
| 첫 전체 실행에서 통합 테스트 JVM의 `OutOfMemoryError` | 구현이 영향을 준 것으로 추정 | Spring 컨텍스트마다 경계 데이터를 따로 읽었다. JVM에서 한 번만 읽도록 고친 뒤 끝까지 실행됐다 |
| `PushSecretDeploymentIntegrationTest` 37건 | 환경 | PyYAML 없음. 변경 전 코드에서도 같은 37건이 실패했다 |
| 같은 클래스 10건 | 환경 | `terraform` 없음. 설치 후 38건 모두 통과했다 |

## 6. Potential issues

### Application code

- 해안선 밖 좌표는 계정 국가를 쓴다. 해외 해안이나 다리 위에서는 가입 국가가 표시될 수 있다(D4).
- 바티칸의 일부 좌표는 IT로 판별된다.

### Infrastructure and resource limits

- 통합 테스트 JVM은 한도 512MB 중 최대 506MB를 썼다. 변경 전 코드도 502MB라 원래 여유가 적다. 테스트가 늘면 다시 메모리가 부족할 수 있다.
- 실제 서버의 여유 메모리는 확인하지 않았다.

### Database and migrations

- 스키마 변경은 없다. 위치 갱신마다 국가 목록 조회가 최대 한 번 늘어난다.

### Concurrency and idempotency

- 질문의 중복 요청 판별값에는 국가가 들어가지 않는다. ERD 문서의 설명이 코드와 달라 고쳤다.

### Transactions and event ordering

- 국가 판별은 계정 행을 잠근 트랜잭션 안에서 실행된다. 측정한 판별 시간은 최대 1ms 미만이다.

### External APIs

- 외부 호출은 추가하지 않았다.

### Failure recovery and reconciliation

- 배포 전에 저장된 presence는 다음 갱신이나 만료 전까지 가입 국가를 유지한다.
- 이전 이미지로 되돌리면 다음 갱신부터 가입 국가가 저장된다.

## 7. Regression and residual risk

- 지역 코드로 테스트 데이터를 지우던 통합·성능 테스트 3개의 정리 조건을 작성자 기준으로 바꿨다.
- 계획과 달리 도형 계산 라이브러리를 추가하지 않았다. 필요한 계산이 점의 포함 여부뿐이라 직접 구현했다.
- 위치로 판별한 국가의 표시가 위치 약관에 포함되는지는 `UNKNOWN`이다.

## 8. Artifacts

- Test plan: `docs/test-plans/gh-452-TEST-PLAN-GH-452-PRESENCE-COUNTRY.md`
- 경계 데이터: `docs/country-boundaries.md`
- CI run: 없음
- Related ADR: ADR-0009
- PR: 없음

## 9. Reviewer checklist

- [x] 보고서에 `.env` 값이나 비밀정보가 없음
- [x] 미실행 테스트가 명시됨
- [ ] 잠재 문제에 후속 GitHub Issue가 연결됨
- [ ] 실행 결과와 PR 설명이 일치함
