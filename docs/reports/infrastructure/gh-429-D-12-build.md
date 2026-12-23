# 인프라 빌드 보고서: D-12 A — test-server 앱 서명 키·dev FCM

> 2026-12-23 · Issue `#429` · 계약 `TASK.md` · 설계 `D-12` A
> 브랜치 `infra/gh-429-secret-rotation` · 기준 `7cae3f99` 위 미커밋 변경

**상태: 로컬 검증 PASS, 실제 plan·적용·인수 BLOCKED.** 아래 FAIL은 서식 수정 전 기록이며 수정 뒤 결과는 아래 독립 검증 절에 있다.

**구현 터미널 기록: FAIL — 마지막 전체 검사 1회에서 이번 통합 시험의 Spotless 서식 위반.** 기준선에서는 같은 검사를
통과했다. 서식만 수정한 뒤 Spotless·Checkstyle·영향받은 INT-001은 통과했다. 지시의 1회 제한에 따라
전체 검사는 재실행하지 않았으며, 최종 전체 검사 통과를 주장하지 않는다.
격리 저장 plan, 실제 plan·적용·인수와 독립 검증은 이 실행에서 **BLOCKED**다.

## 구현 범위

| 승인된 파일 | 구현·증거 |
| --- | --- |
| `infra/environments/dev/test-server/variables.tf` | 두 쓰기 버전 기본값과 허용값을 각각 2로 고정. 서명 입력에 `ephemeral` 추가. 기존 `main.tf`의 각 변수 → 대응 SSM `value_wo`·`value_wo_version` 연결 확인. |
| `infra/modules/app-server/user_data.sh.tftpl` | 기존 호스트 prefix 조회에 `auth-token-secret` 한 건 추가. UTF-8 바이트 경계와 effective app 값 확인. 정상 health 후 두 값 중 하나라도 달라졌으면 `previous`부터 제거하고 `pending` 삭제까지 성공해야 완료. 정리 실패는 배포 실패로 반환하고 현재 앱과 pending 복구 경로를 유지한다. 불변 배포·명시적 rollback의 종전 보관 동작은 유지한다. |
| `infra/environments/dev/test-server/README.md` | 보호 적용, 실제 Android·FCM 인수, 2시간 폐기 시한, 폐기 전 pending 비상 복구와 성공 후 전진 복구를 구분한다. |
| 기존 단위·통합 시험 및 `infra/environments/dev/test-server/tests/secret-rotation.tftest.hcl` | 12개 승인 자동 시나리오와 기존 회귀. 실행 결과는 [시험 보고서](../tests/gh-429-TEST-PLAN-GH-429-AUTH-FCM-ROTATION.md)에 기록했다. |

`TASK.md`, 승인 설계·시험 계획과 기존 사용자 변경은 그대로 두었다. B(DB 비밀번호), IAM, workflow, `main.tf`, State,
lockfile, 인스턴스·네트워크·DB 리소스는 수정하지 않았다. 새 리소스 정의는 없다.

## 실행한 검증

| 명령 | 결과 |
| --- | --- |
| `terraform fmt -check -recursive infra` | PASS |
| `terraform -chdir=<dir> init -backend=false -input=false` | PASS, 6/6. `TF_CLI_ARGS_init=-lockfile=readonly`, 경로별 임시 `TF_DATA_DIR`, 격리 provider 캐시 사용. 실제 backend 미사용. |
| `terraform -chdir=<dir> validate` | PASS, 6/6. 경로: `infra/bootstrap`, `infra/environments/dev/{storage,test-server}`, `infra/modules/{app-server,network,s3-private-bucket}`. |
| `terraform -chdir=infra/environments/dev/test-server test -filter=tests/secret-rotation.tftest.hcl` | PASS, 신규 mock run 9개. TF-002의 저장 plan 검증과 별개다. |
| `terraform -chdir=infra/environments/dev/test-server test -filter=tests/antivirus-access.tftest.hcl` / `terraform -chdir=infra/modules/app-server test` | PASS, 기존 mock run 9개 / 5개. |
| `tflint --chdir=<dir>` | PASS, 위 여섯 디렉터리. |
| `checkov --directory infra --framework terraform --skip-check CKV_AWS_144,CKV2_AWS_62,CKV_AWS_145 --compact --quiet --skip-download --download-external-modules false` | PASS, 531 통과·0 실패·기존 정책 예외 9건. 새 예외 없음. |
| HCL·YAML 파싱 및 `python3 scripts/test-infrastructure-apply-logs.py` | PASS, 각 입력의 `sensitive`·`ephemeral` 및 write-only·쓰기 버전 교차 대조, 보호 job의 plan·apply 공통 매핑 확인. 합성 workflow 로그 시험 9개 통과. |
| `./harness check`, `npm run hooks:validate`, `git diff --check` | PASS |
| 변경 Java 두 파일 각각 `./gradlew checkstyleFixture -PqelloStaticFixture=<file>` | PASS, 스테이징 없이 `MethodLength` 50줄 규칙 포함 확인. |
| `./harness pr-ready --project-tests` | **FAIL**, 1회, 7분 47초, 종료 1. 하네스·단위 2,082개·통합 1,163개·Java 규약 26개는 통과했고 통합 시험 텍스트 블록 서식의 `spotlessJavaCheck`에서 실패했다. 기존 로컬 `main`은 별도 worktree에 체크아웃된 상태라 갱신을 건너뛰었지만 기준이 같은 `origin/main`이어서 전체 Gradle 단계까지 진행했다. |
| 임시 `origin/main` (`7cae3f99`) worktree의 `./gradlew spotlessJavaCheck` | PASS, 1초. 이번 변경의 서식 문제로 분류했다. 기준선 worktree 제거 완료. |
| 서식 수정 후 `./gradlew spotlessJavaCheck checkstyleFixture -PqelloStaticFixture=src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java` 및 INT-001 단독 | PASS, 각각 1초·5초. 영향받은 부팅·정상 workflow 시나리오를 다시 실행했다. 전체 준비 검사 재실행은 1회 제한으로 **BLOCKED**. |

- `terraform_version`: 1.13.5 · `tflint_version`: 0.64.0 · `checkov_version`: 3.3.9
- `provider_lock_sha256`(dev/test-server): `cae430f2d73b5801824589bbbaa93699ccbc93f57e2b150e959903f4a391713b`
- 부팅 payload: Terraform `base64gzip(templatefile(...))`의 Base64 디코딩 후 **10,403바이트**(한도 16,384바이트).
- `plan_sha256`, State serial, 실제 리소스 수: **BLOCKED** — `terraform plan` 금지. 두 SSM 파라미터 제자리 갱신 2건,
  그 외 변경·생성·교체·삭제 0건은 **사람 plan의 허용 목록**이며 관측 결과가 아니다.
- 비용: 같은 tier에서는 월 고정비 추가가 없다는 설계 가정이다. 기존 호스트 정상 배포당 SSM 조회 한 건이 늘며
  실제 비용·수렴은 측정하지 않았다.

## 독립 검증 (2026-12-23, 오케스트레이터 세션)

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

## 남은 검증과 인계

- **TF-002 저장 plan:** 이 세션에 승인된 격리 저장 plan 실행 권한이 없다. 실제 plan을 저장하거나 열지 않았으므로,
  별도 격리 환경에서 합성 입력의 저장 plan 변수·변경 데이터 비노출을 확인해야 한다. 원격 CI·독립 검증도 이 보고서의
  로컬 실행으로 대체하지 않는다.
- **사람 인수:** 보호 입력을 등록하기 전 원본 FCM JSON의 크기를 확인한다. 4 KiB 초과는 중단한다. 사람 plan과
  보호된 workflow 외에는 적용하지 않는다. Android 재발급·실제 발송 및 폐기 후 재확인은 README OPS-001~005를
  따른다. 명령 상태 미확정 또는 회전 정리 실패에는 옛 FCM 키를 폐기하지 않는다.
- AWS·Firebase·개발 서버 접근, 실제 비밀값 조회·생성, Terraform plan·apply, commit·push·PR·이슈 작성은 하지 않았다.

## 후속 확인 (2026-12-24)

- **TF-002: PASS.** Byuntil이 시험용 값으로 저장한 plan에서 입력값이 발견되지 않았다. 변경은 SSM 파라미터 2개의
  제자리 갱신뿐이고 생성·교체·삭제와 drift는 0이다. 병합 커밋에서 다시 확인한다.
- **교체 전 기준 확인: PASS.** 현재 키로 질문 제안 결과 알림이 에뮬레이터에 도착했다.
- #438 병합 뒤 `origin/main`에 rebase했다. 이 변경의 내용은 rebase 전과 같고, push 전 검사에서 단위 2,098개와
  통합 1,180개가 통과했다. OPS-001~005는 아직 실행하지 않았다.
