# Test Report: TEST-PLAN-GH-458-TLS

> Created at: `2026-12-29T18:41:39+09:00`
> GitHub Issue: `#458`
> Branch: `infra/gh-458-api-dual-host`
> Commit: `1a5340a0`

## 1. Executive summary

PASS. 기존 단일 설정의 유지와 준비 검사, 이미 병행 중인 구성의 보존을 격리 환경에서 확인했다. 실제 최초 전환은 보류한다.

## 2. Environment

Java 21, Spring Boot 3.5.16, Gradle, JUnit, 로컬 테스트 컨테이너 및 합성 설정을 사용했다. 외부 인증서와 클라우드 작업은 대역으로 검증했다.

## 3. Execution results

`./harness test-run --id TEST-PLAN-GH-458-TLS` 실행 후 Gradle JUnit XML을 집계했다.

| 범위 | 결과 | 건수 | 소요 시간 |
| --- | --- | ---: | --- |
| 단위 | PASS | 2182 | 1m 17s |
| 통합 | PASS | 1219 | 1h 21m 12s |

통합 실행 시간에는 연결이 끊긴 동안의 경과 시간도 포함된다. 구현 커밋의 [GitHub 프로젝트 검사](https://github.com/dnd-side-project/dnd-15th-2-backend/actions/runs/52481226397/job/162356003835)는 16분 2초에 통과했다. 실패·오류·건너뜀은 각각 0건이다. 별도 실행한 네 시나리오는 통합 건수에 포함된다.

- Terraform fmt, 격리 복사본의 백엔드 비활성 초기화와 validate, TFLint 통과. 모의 공급자 시험 25건 통과. Checkov는 저장소 정책 기준 525건 통과, 9건 제외, 실패 없음.
- 외부 네트워크를 차단한 고정 Caddy 이미지에서 validate와 adapt로 두 합성 호스트의 동일 경로를 확인했다. Docker inspect 형식과 컨테이너 내 stat, 파일 읽기도 확인했다.
- harness check, hooks:validate, git diff --check, Java 서식 검사 통과. 중복 실행을 피하기 위해 pre-push의 별도 pr-ready --project-tests는 생략하고 최종 종합 검사는 CI에서 확인한다.

## 4. Scenario results

PushSecretDeploymentIntegrationTest, TEST-PLAN-GH-458-TLS

| ID | 결과 | 메서드 | 확인 내용 |
| --- | --- | --- | --- |
| INT-001 | PASS | dualTlsCandidateValidation | 기본값과 이름 검증 |
| INT-002 | PASS | dualTlsPreflightGuards | 마운트·내용·실행 인자·잠금 불일치 차단 |
| INT-003 | PASS | dualTlsDeployAndRollback | 배포·롤백 시 마운트 보존과 두 이름 확인 |
| INT-004 | PASS | dualTlsFailClosed | 인증서·상태·리다이렉트·표지 오류 시 재시작 방지 |

## 5. Failures and diagnostics

초기 실행에서 보강 전 시험 대역과 변경된 런타임이 함께 실행되어 새 시험 4건이 실패했다. 대역의 실행 인자, 상태 표지, 응답 코드를 맞추고 서식을 정리한 다음 같은 버전으로 빌드한 네 시험과 전체 회귀 검사가 통과했다.

## 6. Potential issues

기존 단일 구성에서는 전환을 실행하지 않는다. 두 파일이 함께 단일 상태로 복구되면 과거 병행 상태는 식별할 수 없다. 파일과 실행 인자가 일치해도 메모리의 설정까지 보장할 수 없다. DB와 API 계약은 바꾸지 않았다. 배포 잠금은 준비 검사 종료 시 해제된다. 최초 전환 직전 같은 잠금 아래 다시 확인해야 한다.

## 7. Regression and residual risk

실환경 plan, apply, 외부 인증서 발급, 클라이언트 전환, 트래픽 검증은 승인 범위 밖이다. 비용과 리소스 변동은 실환경 계획에서 확인해야 한다. 별도 승인 전에는 서버를 변경하지 않는다. 앱 반영 이후 TLS 검사 실패 시 프록시를 재시작하지 않으며 앱의 복구 여부는 별도로 결정한다.

## 8. Artifacts

- [시험 계획](../../test-plans/gh-458-TEST-PLAN-GH-458-TLS.md)
- [구현 범위와 복구 조건](../infrastructure/gh-458-DESIGN-GH-458-DUAL.md)
- #458에서 후속 PR과 CI 결과를 추적한다.

## 9. Reviewer checklist

- [x] 실제 주소·비밀과 원문 로그 제외
- [x] 미실행 범위 및 위험 기록
- [ ] PR의 최종 CI와 최초 전환 승인 조건 확인
