# 시험 보고서: TEST-PLAN-GH-429-AUTH-FCM-ROTATION

> 2026-12-23 · GitHub Issue `#429` · 설계 `D-12` A
> 브랜치 `infra/gh-429-secret-rotation` · 기준 `7cae3f99` 위 미커밋 변경

## 1. 요약

- 표적 단위·통합 및 Terraform 모의 검증 **PASS**. 마지막 전체 준비 검사 1회는 **FAIL**(Spotless).
  서식 수정 뒤 해당 검사와 영향받은 통합 시나리오를 다시 실행해 통과했다.
- 독립 검증에서 전체 단위·통합·정적 검사를 나눠 다시 실행해 **PASS**(6절).
- **BLOCKED:** TF-002의 저장 plan 검사, OPS-001~005, 원격 CI.
  모의 실행을 실제 인수로 보지 않는다.

## 2. 환경

Temurin OpenJDK 21.0.13.1, Gradle wrapper/JUnit 5, Python 3.15.3/PyYAML 6.0.5, Terraform 1.13.5.
통합 표적 시험은 공식 체크섬을 확인한 Docker Compose 2.29.7로 설정을 해석했다. SSM·ECR·컨테이너 기동·health/TLS
probe는 서로 분리된 로컬 호스트 픽스처의 합성 경계이며 외부 dev 서버에 연결하지 않았다.

## 3. 실행 결과

| 명령 | 결과 | 증거 |
| --- | --- | --- |
| `./gradlew test --tests '*PushSecretEncodingTest'` | PASS | 22개 통과, 실패·오류·skip 0. JUnit XML `build/test-results/test`. |
| `./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest'` | PASS | 전체 클래스 재실행 38개 통과, 실패·오류·skip 0. JUnit XML `build/test-results/integrationTest`의 클래스 실행 시간 287초. |
| `terraform -chdir=infra/environments/dev/test-server test -filter=tests/secret-rotation.tftest.hcl` | PASS | 신규 모의 run 9개, 실패 0. |
| `terraform -chdir=infra/environments/dev/test-server test -filter=tests/antivirus-access.tftest.hcl` / `terraform -chdir=infra/modules/app-server test` | PASS | 기존 모의 run 9개와 5개, 실패 0. |
| 포맷·오프라인 init·validate·TFLint·Checkov·보호 workflow 합성 로그 시험 | PASS | 명령·건수는 [빌드 보고서](../infrastructure/gh-429-D-12-build.md)에 기록했다. |
| `./harness check`, `npm run hooks:validate`, `git diff --check`, 변경 Java 두 파일 Checkstyle | PASS | 각 명령 종료 0. |
| `./harness pr-ready --project-tests` | FAIL | 1회, 7분 47초, 종료 1. 단위 2,082개·통합 1,163개·Java 규약 26개는 실패·오류·skip 0. 변경된 통합 Java 파일의 `spotlessJavaCheck`에서 실패. |
| 임시 `origin/main` worktree의 `./gradlew spotlessJavaCheck` | PASS | 기준 `7cae3f99`에서 1초, 종료 0. 검증 뒤 이 worktree만 제거했다. |
| `./gradlew spotlessJavaCheck checkstyleFixture -PqelloStaticFixture=src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java` | PASS | 서식 수정 뒤 1초, 종료 0. |
| `./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest.terraformGzipAndBothDeliveryPaths'` | PASS | 서식만 수정한 INT-001 시험 1개 재실행, 5초, 종료 0. |

`./harness test-run --id TEST-PLAN-GH-429-AUTH-FCM-ROTATION`은 실행하지 않았다. 전체 단위·통합을
다시 실행하는 명령이므로 승인 계획에 적힌 표적 명령과 마지막 전체 준비 검사 1회를 따랐다.
건수는 각 실행 직후의 XML에서 집계했다. 같은 Gradle task를 재실행하면 해당 XML은 새 결과로 교체된다.

## 4. 승인 시나리오별 증거

아래 ID 앞에는 `TEST-PLAN-GH-429-AUTH-FCM-ROTATION-`이 붙는다.

| ID | 결과 | 실제 시험·판정 |
| --- | --- | --- |
| UNIT-001 | PASS | `signingKeyUtf8Boundary`: 멀티바이트 포함 UTF-8 31/32/33바이트, 누락·빈 값·공백·NUL, 입력 보존과 오류 비노출. |
| UNIT-002 | PASS | `credentialRoundTripAndRegistrationBoundary`: 특수문자·필드 보존, 손상 JSON·프로젝트 불일치 거절. 4096/4097바이트 원본의 승인 경계와 compact 성공을 구분했다. 등록을 실행한 것은 아니다. |
| INT-001 | PASS | `terraformGzipAndBothDeliveryPaths`, `bootAndWorkflowConverge`, `existingHostDeployment`: 실제 템플릿(10,403/16,384바이트), 부팅 map·기존 workflow 경로, 새 입력 수렴, 서명 키 조회 1건 추가, DB·TLS·권한·다른 비밀 보존. |
| INT-002 | PASS | `rotationClearsBothSlotsAfterHealth`: 서명만/FCM만/둘 다/둘 다 불변, health → `previous` → `pending`과 같은 세트 재배포 때 보관 유지. |
| INT-003 | PASS | `rotationPrepublishFailuresKeepPublishedState`: 조회·검증·pull 실패로 파일·보관·실행 앱 불변, pending 및 앱 재생성 없음. |
| INT-004 | PASS | `rotationBeforeHealthRecoversPendingPair`: rename 뒤 중단 및 start·health 실패, 공란 재시도 거절, 같은 SHA의 다른 previous 대신 pending 우선, 조회 0건과 실제 모의 앱 재생성 확인. |
| INT-005 | PASS | `rotationCleanupFailuresKeepPendingRecovery`: previous 삭제 실패, 삭제 직후 강제 중단, pending 삭제 실패 각각 완료 신호 없음. 정리 순서·남은 보관·비상 rollback 확인. |
| INT-006 | PASS | `completedRotationOnlyAllowsNewPair`: 같은 SHA는 새 구성만 사용, 세트 없는 SHA는 거절, 공란 재시도·새 SHA 전진 복구, 새 previous에서 구 표식 부재. |
| INT-007 | PASS | `rotationTlsFailureAndLockContention`: TLS만 실패했을 때 새 앱 커밋 유지와 공란 재시도, 경쟁 잠금 때문에 게시 없이 거절한 뒤 잠금 해제 후 성공. |
| INT-008 | PASS | `rotationInputsDoNotLeakAcrossDeliveryAndRecovery`: 정상·실패·복구의 stdout/stderr, 모의 원격 진단·workflow payload, gzip 부팅 정의에서 구·신 합성 표식 비노출. |
| TF-001 | PASS | 기본값·명시적 2 통과, 두 변수별 1/3/2.5 거절, 대응 `value_wo_version` 전달. |
| TF-002 | 부분 통과 / **BLOCKED** | 모의 run은 sensitive·ephemeral 속성과 계획된 `value_wo` 비표시를 검증했다. HCL·YAML 정적 검사는 두 대응 write-only 및 보호 job의 plan·apply 입력 연결을 확인했다. 승인된 격리 저장 plan의 변수·변경 데이터 검사는 지시상 `terraform plan` 금지로 미실행. |
| OPS-001~005 | **BLOCKED** | 사람 전용. 보호 적용, Android 재발급, 실제 FCM 발송·폐기·재발송, 운영 복구 리허설은 실행하지 않았다. 실행·중단 기준은 test-server README에 있다. |

## 5. 실패와 재검증

첫 통합 표적 실행은 38개 중 6개가 실패했다. 모의 호스트의 설치 경로를 바꿀 때 함수가 캡처한 TLS 기본 경로는
바뀌지 않아 실행 앱의 `networks`·`ports` 단언이 불일치했다. 부팅 직접 호출 전 새 모의 SSM 입력도 디스크에
반영되지 않았다. 두 경계를 바로잡고 전체 표적 클래스를 다시 실행해 38개 통과를 확인했다. #428의 단정과
케이스는 제거·완화하지 않았고, 구 회귀 픽스처는 A 입력을 고정해 기존 비-A 변경·보관 분기를 계속 시험한다.

마지막 전체 검사에서는 테스트 실패 없이 `terraformGzipAndBothDeliveryPaths`의 Java 텍스트 블록 연결·들여쓰기가
Spotless에서 거절됐다. 별도 `origin/main` worktree에서 같은 검사에 통과했으므로 이번 변경의 서식 위반으로
분류했다. 텍스트 블록의 내용이나 단정을 바꾸지 않고 서식을 맞춘 뒤 Spotless·Checkstyle과 영향받은 INT-001을
재검증했다. 1회 제한을 지켜 `pr-ready --project-tests`는 다시 실행하지 않았다.

## 6. 독립 검증 (2026-12-23, 오케스트레이터 세션)

구현 터미널과 별도로 diff를 검토하고 최종 작업 트리에서 다시 실행했다. 실행 시간을 줄이려고 서로 독립된 부분으로 나눴다.

| 검사 | 결과 |
| --- | --- |
| `PushSecretEncodingTest` / `PushSecretDeploymentIntegrationTest` | PASS, 22개 / 38개 |
| `./gradlew check -x integrationTest` | PASS, 단위 2,082개와 Spotless·Checkstyle·Java 규약 |
| `./gradlew integrationTest`(위 38개 제외) | PASS, 1,125개. 합계 1,163개 |
| `terraform fmt`·오프라인 `init`·`validate`·`terraform test`(dev/test-server) | PASS, 모의 run 18개 |
| `./harness check`, `npm run hooks:validate`, `git diff --check` | PASS |
| 결함 주입 3종: FCM 변경 무시, 삭제 순서 반전, `pending` 삭제 실패 무시 | 모두 GH429-INT002 또는 INT005에서 실패로 검출 |

`./harness pr-ready --project-tests` 자체는 다시 실행하지 않았다. 저장 plan 비노출(TF-002)과 OPS-001~005는 계속 **BLOCKED**이며 사람이 실행하는 plan과 인수에서 확인한다.

## 7. 잔여 위험

| 영역 | 제한 |
| --- | --- |
| 애플리케이션·외부 API | 새 서명 값과 FCM 값이 effective 구성에 반영되는 것은 확인했다. Android의 자동 재발급·계정 유지와 실제 FCM 발송·기기 수신은 OPS에서 확인해야 한다. |
| 인프라·DB | mock은 실제 SSM/IAM/State 수렴·드리프트를 증명하지 않는다. 기존 DB 서비스 설정을 대조했고 B·스키마·DB 비밀번호는 바꾸지 않았다. |
| 동시성·게시 | 실제 runtime의 배타 잠금과 파일 rename·unlink 사이 프로세스 중단을 시험했다. 파일 복원은 앱 재생성을 대체하지 않으며, AWS에서의 병렬 배포나 물리 장애는 시험하지 않았다. |
| 장애 복구 | pending이 남으면 공란 배포는 막힌다. 비상 rollback은 폐기 전에만 운영자가 판단한다. 정리가 끝난 뒤에는 구 세트를 재구성하지 않는다. |

[승인된 시험 계획](../../test-plans/gh-429-TEST-PLAN-GH-429-AUTH-FCM-ROTATION.md) ·
[설계 D-12](../infrastructure/gh-429-D-12.md) ·
[인프라 빌드 보고서](../infrastructure/gh-429-D-12-build.md).
