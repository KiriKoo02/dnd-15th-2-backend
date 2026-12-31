# Test Report: TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS

> Created at: `2026-12-31T21:55:32+09:00`
> GitHub Issue: `#485`
> Branch: `ci/gh-485-split-deployment-tests`
> Commit: `1677e113`(측정한 커밋, main `85c0dab8` 기준)

## 1. Executive summary

- Result: `PASS`. 계획의 합격 기준을 충족했다. 확인하지 않은 항목은 아래에 적는다.
- Tested scope:
  - 배포 스크립트 테스트 3개 클래스(61건)를 `deploymentTest`로 옮기고 메서드 4개를 동시에 실행한다.
  - 변경 전후 테스트 목록, 입력 감지, 동시 실행 수, CPU 부하, CI 반복 실행을 확인했다.
- 효과: CI의 `deploymentTest` 중앙값이 순차 760.8초에서 356.9초로 줄었다. Harness Policy 전체 시간은 5회 중앙값 559초로 목표(600초 이하)를 충족했다.
- Unverified scope:
  - CI에서 테스트가 실패했을 때의 artifact 업로드. 조건(`!cancelled()`)은 확인했지만 실제로 실패시켜 보지는 않았다.
  - 보고서를 추가한 커밋에서의 10회 반복. 측정한 커밋과의 차이는 이 문서뿐이다.
- Release recommendation: 병합 가능.

## 2. Environment

| Item | Version / safe description |
| --- | --- |
| Java | Temurin 21 |
| Spring Boot | 3.5.16 |
| Database | Testcontainers PostGIS 16-3.5. `DbPasswordRotationIntegrationTest`의 한 메서드는 Compose로 띄운 별도 PostGIS를 쓴다 |
| Test runner | JUnit 5, Gradle 8.14.3 |
| 로컬 | macOS arm64, 10코어, Terraform 1.17.3, Compose 5.4.0, PyYAML 6.0.3 |
| CI | GitHub `ubuntu-latest` 4코어, Terraform 1.17.1, Python 3.13, PyYAML 6.0.3 |

## 3. Execution results

| Command / suite | Result | Tests | Duration | Evidence |
| --- | --- | --- | --- | --- |
| 변경 전 `check --rerun-tasks --no-build-cache` | PASS | 단위 2,182건, 통합 1,238건 | 14분 55초 | 로컬 결과 XML |
| 변경 후 같은 명령(동시 실행 수 2) | PASS | 단위 2,182건, 통합 1,177건, 배포 61건 | 다른 실행과 겹쳐 판정에 쓰지 않음 | 로컬 결과 XML |
| CI Benchmark 2 대 4, 각 10회 | PASS | 매회 61건 | 465.7초, 347.5초(중앙값) | run 52956103225 |
| CI Benchmark 1 대 4, 각 10회 | PASS | 매회 61건 | 760.8초, 356.9초(중앙값) | run 52959008993 |
| Harness Policy 5회 | PASS | 마지막 회차 artifact 기준 3,359건 + 61건 | 559초(중앙값) | run 52961420255, attempt 1~5 |
| `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` | PASS | 앞선 성공 결과 재사용(`UP-TO-DATE`) | - | 로컬 출력, pre-push 훅 |

## 4. Scenario results

시나리오 ID는 `TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-`를 뺀 뒷부분만 적는다.

| Scenario ID | Result | Notes |
| --- | --- | --- |
| UNIT-001, UNIT-002 | PASS | `ci-benchmark-compare.py --self-test` |
| INT-001 | PASS | CI 두 명령의 task 합이 `check`와 같다. `performanceTest`는 없다 |
| INT-002 | PASS | 전후 3,420건이 이름별 횟수까지 같다. 실패, 오류, 건너뜀 0. 두 task에서 겹치는 테스트 없음. 4.1절 |
| INT-003 | PASS | 입력 5개 모두 변경 직후 실행, 그대로면 `UP-TO-DATE`. 재실행 사유가 해당 파일이다 |
| INT-004 | PASS | 메서드 시간 합이 전체 시간보다 커서 중첩을 확인했다. 정상 종료 9회 모두 잔여 프로세스 0, Docker 설정 변경 없음. 중단 시 동작은 5절 |
| INT-005 | PASS | 4.2절 |
| INT-006 | PASS(일부 미실행) | 두 job의 artifact가 따로 올라갔다. 실패 시 업로드는 실제로 확인하지 않았다 |
| INT-007 | PASS | 중앙값 차이 -399.1초(95% 구간 -471.0~-300.9, 단측 p<0.0001) |
| INT-008 | PASS | `1677e113`에서 10회 실패 0 |
| INT-009 | PASS | 5회 460, 520, 559, 593, 666초. 중앙값 559초 |

### 4.1 계획과 다른 판정 기준

계획은 테스트 이름이 정확히 한 번씩 나와야 한다고 적었다. 파라미터 테스트 중에는 변경 전부터 이름이 같은 항목이 있어 이 기준을 쓸 수 없다. 이름별 실행 횟수가 변경 전과 같은지로 판정했다.

### 4.2 동시 실행 수

| 동시 실행 수 | 로컬 3회 | CI 10회 중앙값 [최소~최대] | CI에서 가장 긴 테스트의 최댓값 |
| --- | --- | --- | --- |
| 1 | 570, 608, 698초 | 760.8초 [575.5~839.9] | 72초 |
| 2 | 335, 432, 322초 | 465.7초 [331.4~513.5] | 80초 |
| 4 | 240, 240, 332초 | 356.9초 [278.1~435.1] | 111초 |

2와 4의 직접 비교에서 4가 107.4초 빨랐다(95% 구간 53.1~173.3, 단측 p=0.0019). 실패가 없어 4로 정했다.
표의 4는 최종 커밋의 값이다. 2와 직접 비교한 run의 중앙값은 347.5초다.
CPU 코어 수만큼 부하를 준 상태에서 #399의 두 테스트를 설정마다 6회, 총 18회 반복했고 실패가 없었다.

### 4.3 Harness Policy 5회

같은 커밋의 pull_request 실행을 차례로 다시 돌렸다. 첫 job 생성부터 마지막 job 종료까지 쟀다.

| 회차 | 전체 | `test` | `deployment-test` | 마지막에 끝난 job |
| --- | --- | --- | --- | --- |
| 1 | 520초 | 440초 | 517초 | `deployment-test` |
| 2 | 593초 | 591초 | 476초 | `test` |
| 3 | 666초 | 659초 | 479초 | `test` |
| 4 | 559초 | 552초 | 395초 | `test` |
| 5 | 460초 | 457초 | 387초 | `test` |

job별 러너 대기는 2~7초였다.

## 5. Failures and diagnostics

- 테스트 실패는 없었다.
- 구현 중 로컬 기본 JDK 25로 실행한 Gradle이 실패했다. CI와 같은 JDK 21에서 통과했다.
- `deploymentTest`를 도중에 중단하면 실행 중이던 Python은 즉시 종료되지 않는다. 4개가 시나리오를 마치며 차례로 끝났고 임시 폴더 4개가 남았다. JVM이 강제 종료되면 Java의 `finally`가 실행되지 않는 것이 원인으로 보인다. 폴더는 실행마다 달라 다음 실행과 섞이지 않는다.

## 6. Potential issues

### Application code

- 없음. 운영 코드는 바꾸지 않았다.

### Infrastructure and resource limits

- 가장 긴 테스트(좌표 키 파라미터 조회)가 CI에서 최대 111초 걸렸다. 제한은 180초다. 시나리오를 더하면 여유가 줄어든다.
- 이제 `test` job이 대체로 마지막에 끝난다. 더 줄이려면 통합 테스트를 살펴야 한다.

### Database and migrations

- 없음.

### Concurrency and idempotency

- 실제 PostGIS 메서드의 전역 잠금 때문에 `DbPasswordRotationIntegrationTest` 7건은 순차로 실행된다. 로컬에서 68초였다.

### Transactions and event ordering

- 없음.

### External APIs

- 없음. AWS와 원격 배포는 대역을 쓴다.

### Failure recovery and reconciliation

- PR을 되돌리면 배포 테스트가 기존 `test` job에서 순차로 실행된다.

## 7. Regression and residual risk

- 5회 중 1회는 600초를 넘었다. 같은 커밋에서도 러너에 따라 460~666초로 달랐다.
- `main-ruleset`을 다시 켤 때 `deployment-test`를 필수 검사에 추가해야 한다.
- `PushSecretEncodingTest`도 `user_data.sh.tftpl`을 읽지만 `test` task에는 입력 선언이 없다. 이 파일만 바꾸면 로컬에서 이전 결과를 재사용할 수 있다(설정으로 확인, 재현 전). #486 전에 다뤄야 한다.

## 8. Artifacts

- Test plan: `docs/test-plans/gh-485-TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS.md`
- CI run: 52956103225, 52959008993, 52961420255
- Related ADR: 없음
- PR: #488

## 9. Reviewer checklist

- [x] 보고서에 `.env` 값이나 비밀정보가 없음
- [x] 미실행 테스트가 명시됨
- [ ] 잠재 문제에 후속 GitHub Issue가 연결됨(`test` 입력 선언은 이슈 미등록)
- [ ] 실행 결과와 PR 설명이 일치함
