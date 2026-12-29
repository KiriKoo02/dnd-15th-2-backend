# Test Report: TEST-PLAN-GH-462-MOUNT

> Created at: `2026-12-29T19:24:15+09:00`
> GitHub Issue: `#462`
> Branch: `infra/gh-462-caddy-mount-guard`
> Commit: `907840b7`

## 1. Executive summary

PASS — 로컬 격리 시험 범위. 전체 회귀 결과는 PR의 CI에서 확인한다. 실제 마운트 복구와 병합은 보류한다.

## 2. Environment

Java 21, Spring Boot 3.5.16, Gradle과 JUnit 5, 합성 파일과 Docker·AWS 명령 대역, 로컬 Compose 설정 검증을 사용했다. 운영 DB와 인증서를 사용하지 않았다.

## 3. Execution results

| 명령 또는 범위 | 결과 | 건수 | 근거 |
| --- | --- | --- | --- |
| Gradle integrationTest 중 PushSecretDeploymentIntegrationTest 대상 메서드 | PASS | 16 | JUnit XML, 실패·오류·건너뜀 0건, Gradle 2분 12초 |
| Terraform 모의 공급자 시험 | PASS | 25 | 모듈 7건과 환경 18건 |
| Checkov | PASS | 525 | 저장소 기준 9건 제외, 실패 없음 |
| Terraform fmt, 백엔드 비활성 init, validate, TFLint | PASS | 디렉터리 6곳 | 격리된 복사본에서 확인 |
| 진단 생성 예제 | PASS | 1 | 출력 Python 구문과 마지막 진단 호출 확인 |
| 전체 단위 및 통합 시험 | 로컬 미실행 | — | 중복 실행을 피하기 위해 GitHub CI로 분리 |

정적 검사 복사본을 만든 뒤 미완료 기록이 남으면 변경된 TLS 파일 게시를 거부하는 조건을 보강했다. 최종 템플릿에서 해당 모듈의 validate를 확인했다. 전체 정적 검사와 회귀 결과는 최종 커밋 CI를 기준으로 한다.

## 4. Scenario results

TEST-PLAN-GH-462-MOUNT, PushSecretDeploymentIntegrationTest

| ID | 결과 | 메서드 | 확인한 동작 |
| --- | --- | --- | --- |
| INT-001 | PASS | mountGuardSingleDeployAndRollback | 반복 배포·롤백 때 세 파일의 장치·파일 번호, 권한, 내용과 수정 시각 보존 |
| INT-002 | PASS | mountGuardRejectsUnsafeState | 권한·소유자·링크·마운트 이상, 이미지 수신 이후 변경과 구성 누락 차단 |
| INT-003 | PASS | mountGuardFreshAndDual | 첫 설치, 병행 보존, 초기 설치와 도메인 변경 중 앱 시작 실패 후 이전 앱 복구 |
| INT-004 | PASS | mountGuardReadOnlyDiagnosis | 서로 다른 파일과 복원 후 정상 상태, 잠금 경합, 미완료 게시, 구형 설정을 쓰기 없이 판별 |

나머지 12건은 병행 검증 4건, 단일 TLS 설치·재시작·TLS 없는 롤백 3건, 구형 구성 이행 2건, 부팅 데이터·기존 키 회전·중단 복구 3건이다.

## 5. Failures and diagnostics

독립 검토에서 앱 시작 전에 새 TLS 파일이 게시되면 앱 실패 후 복구가 차단될 수 있다는 문제가 발견됐다. 앱 커밋 뒤로 TLS 게시 시점을 옮기고 실패 후 복구 시험을 추가했다. 소유권 이상은 TLS 파일에만 주입했다. 재검토에서 승인 범위의 추가 차단 결함은 발견되지 않았다.

시험 실행 후 커밋 검사에서 기존 재시작 시험의 길이가 50줄 제한을 한 줄 초과했다. 설명 주석 한 줄을 정리하고 시험 동작은 유지했다.

## 6. Potential issues

- 앱·DB — API 계약과 데이터 모델은 변경하지 않았다. 기존 배포는 앱을 교체한다. 무중단 앱 배포를 검증한 것이 아니다.
- 인프라 — 실제 서버 파일 불일치가 남아 있으면 새 보호 코드가 다음 배포와 롤백을 차단할 수 있다. 긴급 배포 수단을 먼저 확인한다.
- 동시성 — 공통 잠금과 게시 전후 재검사를 사용한다. 잠금을 따르지 않는 외부 변경을 완전히 막을 수 없다.
- 트랜잭션과 복구 — 앱 커밋 이후 실제 TLS 변경은 파일별로 적용된다. 중단으로 파일 일부만 바뀌면 자동 복구하지 않는다. 운영자 확인과 검증된 정상본이 필요하다.
- 외부 의존성 — 합성 환경에서 컨테이너 신원을 모사했다. 실제 호스트의 바인드 상태와 인증서, 외부 분기 경로는 검증하지 않았다.

## 7. Regression and residual risk

실환경 plan과 apply, 재시작, 운영 배포와 장애 주입은 승인 범위 밖이다. 기존 경로의 연결을 보존할 방법과 운영자 복귀 절차가 확인될 때까지 서버를 변경하지 않는다.

## 8. Artifacts

- [시험 계획](../../test-plans/gh-462-TEST-PLAN-GH-462-MOUNT.md)
- [복구 전후 확인 절차](../infrastructure/gh-462-mount-runbook.md)
- [승인 범위](../infrastructure/gh-462-DESIGN-GH-462-GUARD.md)
- 관련 PR과 CI는 #462에서 추적한다.

## 9. Reviewer checklist

- [x] 실제 주소, 자격 증명과 로그 원문 제외
- [x] 미실행 범위와 수동 복구 조건 기록
- [ ] 최종 커밋의 CI와 긴급 배포 수단 확인
