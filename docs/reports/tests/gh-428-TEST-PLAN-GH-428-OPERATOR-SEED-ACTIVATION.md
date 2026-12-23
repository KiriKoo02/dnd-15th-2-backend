# Test Report: TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION

> Created at: `2026-12-23T13:45:02+09:00`
> GitHub Issue: `#428`
> Branch: `infra/gh-428-operator-seed-activation`
> Commit: `469d4611` 기준 + 미커밋 변경

## 1. Executive summary

- Result: **FAIL**(전체 준비 검사 1회). 개정 1 표적 테스트와 로그 단언 수정 뒤의 JSON OTP 회귀는 **PASS**.
- Tested scope: D-11 개정 1의 정적 계약, 로컬 합성 runtime·배포 fixture·OTP DB 재등록.
- Unverified scope: 원격 CI, 실제 AWS·DB 작업, HTTPS 인수.
- Release recommendation: 로컬 독립 검증은 통과했다. 병합 전에 원격 CI와 #427 배포를 확인한다. 승인된 운영 게이트는 [빌드 보고서](../infrastructure/gh-428-D-11-build.md)를 따른다.

## 2. Environment

| Item | Version / safe description |
| --- | --- |
| Java | Temurin OpenJDK 21.0.13.1 |
| Spring Boot | 저장소 설정 3.5.16 |
| Database | Testcontainers PostGIS, 운영 DB 미접근 |
| App deployment | 로컬 Sandbox, AWS double, Docker Compose 5.4.0 설정 해석, Terraform 1.13.5 template 렌더링 |
| Test runner | Gradle wrapper, JUnit 5 |

## 3. Execution results

| Command / suite | Result | Tests | Evidence |
| --- | --- | ---: | --- |
| `./gradlew test --rerun --tests '*PushSecretEncodingTest' --tests '*OperatorSeedEnvironmentBindingTest' --tests '*OperatorSeedRunnerTest' --tests '*OperatorSeedServiceTest' --tests '*OperatorOtpEnrollmentServiceTest'` | PASS | 43 | 최종 재실행 약 4초, 실패·오류·skip 0; `build/test-results/test` |
| `./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest' --tests '*OperatorOtpIntegrationTest' --tests '*OperatorOtpClockIntegrationTest'` | PASS | 42 | 개정 1 최종 실행 4분. 배포 fixture 31 + PostGIS OTP 11, 실패·오류·skip 0; `build/test-results/integrationTest`의 표적 실행 XML 집계 |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs ./gradlew integrationTest --rerun --tests '*OperatorOtpIntegrationTest' --tests '*OperatorOtpClockIntegrationTest'` | PASS | 11 | 로그 단언 수정 후 실패·오류·skip 0. JUnit stdout에서 새 시나리오의 ECS JSON 실행기 이벤트 4개를 파싱해 형식이 재현됐음을 확인했다. |
| `./gradlew spotlessJavaCheck` / `./gradlew javaConventionCheck` | PASS | — | 로그 단언 수정 후 각각 약 1초·8초 |
| Terraform / TFLint / Checkov / 로컬 CI safety 스크립트 | PASS | — | [빌드 보고서](../infrastructure/gh-428-D-11-build.md) 참조 |
| `./harness check` / `npm run hooks:validate` / `git diff --check` | PASS | — | CLI 종료 0 |
| `./harness pr-ready --project-tests` | FAIL | 단위 2,066 / 통합 1,147 | 약 7분 11초, 종료 1. 단위 모두 통과; 통합 1건 실패, 오류·skip 0. 하네스 사전 검사는 통과했다. `build/gh428-tools/pr-ready.log`, `build/gh428-tools/full-suite-junit-summary.log`. |
| `./gradlew check --rerun-tasks` (독립 검증, 수정 후 전체 재실행) | PASS | 단위 2,066 / 통합 1,147 / Java 규약 26 | 2026-12-23T15:55:57+09:00 확인. 16분 31초, 실패·오류·skip 0 |
| `terraform fmt`·`validate`·`test`, `tflint`, Checkov, `./harness check` (독립 검증) | PASS | Terraform 14 / Checkov 531 | app-server와 test-server 두 디렉터리, 실패 0 |
| `scripts/run-hook.py pre-commit`, `./gradlew integrationTest --tests '*OperatorOtpIntegrationTest'` (메서드 분리 후) | PASS | 6 | 일반 로그와 ECS JSON 로그에서 각각 6건 통과. `GH428-INT004`가 커밋 전 검사의 메서드 길이 제한 50줄을 넘어 단언과 순서를 유지한 채 private 메서드로 나눴다. |

정확한 표적 단위 명령은 종료 0이었지만 Gradle이 기존 결과를 재사용했다. 위의 `--rerun`을 붙인 실행으로 최종 템플릿을 실제로 읽었음을 확인했다. `./harness test-run`은 전체 단위·통합을 별도로 다시 실행하고 보고서를 생성하는 명령이어서, 표적 명령과 마지막 `pr-ready` 1회라는 지시서 순서를 따르기 위해 실행하지 않았다.

## 4. Scenario results

| Scenario | 증거 |
| --- | --- |
| UNIT-001~002 | `PushSecretEncodingTest`의 runtime 상수, 두 세트 재게시·중복 제거·비관리값 보존, login ID·비밀번호 경계 및 Base32·길이 회귀. 별도 Spring 환경 바인딩·runner·서비스 회귀 포함. |
| INT-001 | `existingHostDeployment`와 `bootAndWorkflowConverge`: 부모 enabled `false`와 effective `true`를 구분한다. 부팅 map·workflow prefix로 각각 재게시한 뒤 두 시드 값과 OTP 암호화 key ID·key만 달라지고, 나머지 effective 환경·DB·TLS 루프백과 이전 세트가 보존되는지 본다. 기존 경로·권한 단언을 유지했다. |
| INT-002~003 | 기존 운영자 비밀번호·Base32·조회 실패, rename·health·pending·TLS 실패와 rollback 사례를 삭제·완화하지 않았다. 기존 쌍·세트 보존과 rollback의 SSM 0건(별도 TLS 사례 포함)을 검증한다. |
| INT-004 | `reenrollsOnlyTheApprovedOperatorWithTheReissuedSeed`: PostGIS·실제 서비스·MockMvc로 비밀번호 변경 보존, 잘못된 대상의 0행 rollback, 대상 두 필드만 비우기, 미등록 403, 새 OTP 성공, 옛 OTP 및 독립 세션의 같은 step 재사용 거절, 감사·대조군·비밀 비출력을 검사한다. |
| STATIC-001 / OPS-001 | 네 버전과 기존 연결·범위의 정적 대조, README 읽기 검토. 실제 적용이나 운영 인수의 증거는 아니다. |

## 5. Failures and diagnostics

- 첫 Checkov 실행은 safety 스크립트 의존성과 공유한 Python 환경에서 HCL 파서 import가 실패했다. Checkov 전용 환경에서 같은 검사·기존 예외로 다시 실행해 통과했다. 소스나 정책은 우회하지 않았다.
- 전체 검사에서 `GH428-INT004`의 첫 실행기 결과 단언이 실패했다. JUnit의 실제 ECS JSON 로그에는 기대한 `created=true otpEnrolled=true`가 있었지만, 콘솔 텍스트 행 뒤에 JSON 필드와 닫는 괄호가 따라 기존 행 끝 비교는 거짓이었다. `OperatorSeedRunner`의 Logback 이벤트 메시지를 정확히 비교하도록 수정했다. DB·API·비밀 비출력 단언은 그대로다.
- 기준선: 별도 임시 detached worktree의 `origin/main` (`469d4611`)에서 `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs ./gradlew integrationTest --tests '*OperatorOtpIntegrationTest' --tests '*OperatorOtpClockIntegrationTest'`를 실행했다. 기존 10건 통과(실패·오류·skip 0, 약 24초), 새 `GH428-INT004`는 기준선에 없다. 이 실패는 기존 OTP 테스트 실패가 아닌 #428 단언 회귀로 구분했다. 기준선 worktree는 제거했다.
- `pr-ready`는 로컬 `main`을 갱신하지 못했다는 경고를 냈으나 현재 HEAD가 `origin/main`을 포함함을 확인했다. 검사는 통합 단계까지 진행했고 그 단계 실패로 종료했다. 수정 후 구현 세션은 지시서의 1회 제한으로 전체 `pr-ready`를 다시 실행하지 않았고, 독립 검증에서 `./gradlew check --rerun-tasks`와 `./harness check`를 다시 실행해 모두 통과했다. 수정에 직접 영향받은 OTP 시험과 Java 규약, 하네스·Hook·diff 검사를 별도로 재검증했다.

## 6. Potential issues

| 영역 | 남은 위험 |
| --- | --- |
| 애플리케이션 | 최초 등록과 password change는 합성 계정의 HTTP 테스트다. #427 화면·실제 HTTPS·쿠키는 인수 창에서 별도 확인한다. |
| 인프라·외부 API | Sandbox 경로는 실제 SSM·IAM·KMS·TLS 인증서의 가용성과 AWS 드리프트를 증명하지 않는다. |
| DB·마이그레이션 | V39 컬럼을 PostGIS에서 시험했다. 실제 DB에서 변경 전 백업·건별 승인·영향 행 수 확인이 필요하다. OTP 암호화 key 변경은 적용 직전 0건이 전제다. |
| 동시성·트랜잭션 | 재기동 시험은 순차다. 계정 생성과 OTP 등록은 별도 트랜잭션이라 첫 단계만 반영될 수 있다. 기존 동시 OTP 회귀와 별개로 실제 병렬 배포를 허용하지 않는다. |
| 장애 복구 | 구성의 파일 복원·이미지 rollback은 DB나 세션을 복원하지 않는다. 등록 후 교체 전 OTP 암호화 key 세트를 사용하면 안 된다. |

## 7. Regression and residual risk

실제 AWS/DB 변경·비밀 조회·서버 호출·원격 CI는 **BLOCKED**(미승인·실행 기록 없음). 테스트의 결과를 실환경 성공으로 해석하지 않는다.

## 8. Artifacts

- [승인된 테스트 계획](../../test-plans/gh-428-TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION.md)
- [설계 D-11](../infrastructure/gh-428-D-11.md) · [인프라 빌드 보고서](../infrastructure/gh-428-D-11-build.md)
- CI run: 해당 브랜치 `infrastructure-static.yml` 실행 없음. PR: 이 세션에서 생성하지 않음.

## 9. Reviewer checklist

- [x] 보고서에는 실제 비밀·환경값·인증 코드가 없다.
- [x] 미실행 운영·원격 검증 범위를 구분했다.
- [x] 독립 검증에서 보고서 증거 대조.
- [ ] PR에서 원격 CI 결과 확인.
