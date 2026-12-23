# Infrastructure Build Report: D-11 개정 1 — test-server 운영자 시드 활성화

> 2026-12-23 · Issue `#428` · `TASK.md` · `D-11`
> 브랜치 `infra/gh-428-operator-seed-activation` · 기준 `469d4611` 위 로컬 미커밋 변경

**상태: FAIL — 전체 준비 검사 1회에서 새 로그 단언 실패.** 단언 수정 후 동일 ECS JSON 설정의 표적 OTP 회귀는 통과했다.
지시서의 1회 제한에 따라 수정 후 전체 검사 재실행은 **BLOCKED**다. 최종 코드의 전체 검사 통과나 병합 준비를 주장하지 않는다.

## 변경과 승인 범위

| 계약 | 구현 파일 및 증거 |
| --- | --- |
| 시드 초기 비밀번호·TOTP secret 재발급, OTP 암호화 current key ID·key 교체 | `infra/environments/dev/test-server/variables.tf`: 네 쓰기 버전만 기본값 및 허용값 2로 고정. 기존 `main.tf`의 각 `value_wo_version` 연결 확인. login ID와 나머지 입력·버전은 그대로다. |
| D-9 2단계 시드 활성화 | `infra/modules/app-server/user_data.sh.tftpl`: 부팅과 기존 호스트 배포가 공유하는 `QELLO_AUTH_OPERATOR_SEED_ENABLED`만 `true`로 변경. 나머지 runtime 상수·조회 목록·IAM·provider lockfile은 그대로다. |
| 사람 인수·복구 | `infra/environments/dev/test-server/README.md`: Byuntil의 등록·두 복구본 보관, #427 정상 배포와 동결, 적용 직전 credential·OTP 암호문 0건, 새 key 원본·복구본·SSM 대조, 네 건 plan 허용 목록, 보호 스위치 복원, 등록 후 교체 전 세트로 rollback 금지, 건별 승인된 TOTP DB 재등록 절차. 문서 검토만 했으며 현장 인수는 미실행이다. |
| 표적 시험·결과 보고 | 승인된 세 Java 시험 파일과 두 결과 보고서만 추가로 수정했다. 클래스·명령별 결과는 [시험 보고서](../tests/gh-428-TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION.md)에 있다. 기존 `TASK.md`, 설계와 시험 계획은 수정하지 않았다. |

## 검증 증거

| 명령 | 결과 |
| --- | --- |
| `terraform fmt -check -recursive infra` | PASS — 개정 1 반영 뒤 재실행 |
| `terraform -chdir=<dir> init -backend=false -input=false -lockfile=readonly` | PASS — bootstrap, dev/storage, dev/test-server, app-server, network, s3-private-bucket의 여섯 디렉터리. 디렉터리별 격리 `TF_DATA_DIR` 및 로컬 provider 캐시 사용. 실제 backend 미사용. |
| `terraform -chdir=<dir> validate` / `tflint --chdir=<dir>` | PASS — 각 6/6. 개정 뒤 변경 대상 두 디렉터리에 재실행 |
| `terraform -chdir=infra/modules/app-server test` | PASS — 기존 mock-provider 5건, 실패 0건 |
| `terraform -chdir=infra/environments/dev/test-server test` | PASS — 기존 mock-provider 9건, 실패 0건 |
| `checkov --directory infra --framework terraform --skip-check CKV_AWS_144,CKV2_AWS_62,CKV_AWS_145 --compact --quiet` | PASS — 531 통과, 0 실패, 저장소 기존 예외 9건. 첫 실행은 CI safety용 HCL 파서가 함께 설치된 환경에서 `START_LINE` import 오류로 중단됐고 Checkov 전용 환경에서 통과했다. 검사 예외를 추가하지 않았다. |
| `python scripts/test-infra-approvals.py`, `python scripts/test-infra-apply-target.py`, `python scripts/test-infrastructure-apply-logs.py` | PASS — 로컬 합성 자료로 각각 9·8·9건. 실제 GitHub/AWS 적용 없음. |
| `./harness check`, `npm run hooks:validate`, `git diff --check` | PASS — 로컬 정책, Hook, 추적 파일 공백 검사 |
| 표적 Gradle 단위·통합 | PASS — 개정 1 단위 43·통합 42건. 전체 검사에서 발견한 단언을 수정한 뒤 ECS JSON 형식의 OTP 11건을 실제 재실행해 통과했다. |
| `./gradlew spotlessJavaCheck`, `./gradlew javaConventionCheck` | PASS — 로그 단언 수정 후 실행 |
| `./harness pr-ready --project-tests` | FAIL — 지시한 1회 실행, 종료 1. 하네스 사전 검사 및 전체 단위 2,066건 통과; 전체 통합 1,147건 중 `GH428-INT004` 1건 실패. 기존 OTP 10건은 별도 `origin/main` 임시 worktree에서 통과했다. 원인·수정 후 증거는 [시험 보고서](../tests/gh-428-TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION.md)에 있다. |

- `terraform_version`: 1.13.5 · `tflint_version`: 0.64.0 · `checkov_version`: 3.3.9
- `provider_lock_sha256` (dev/test-server): `cae430f2d73b5801824589bbbaa93699ccbc93f57e2b150e959903f4a391713b`
- `plan_sha256`, 실제 생성·수정·교체·삭제 수: **BLOCKED** — 실제 plan은 사람의 별도 승인 범위다. 네 SecureString의 제자리 갱신 4건과 생성·교체·삭제 0건은 **허용 목록**이지 실행 증거가 아니다.
- `cost_delta`: 실측 안 함. 인스턴스 수·배포 빈도가 같다는 D-11의 가정에서 월 고정비 증가를 예상하지 않는다. 실제 추가 AWS 호출·실행 비용은 확인하지 않았다.

## 위험과 인계

- 개정 1의 previous 슬롯 생략은 등록 전 한 번뿐이다. 적용 직전 두 DB 건수가 모두 0이라는 증거가 없으면 중단한다. 등록 후에는 새 key를 담은 세트 또는 새 입력을 읽는 정상 배포만 복구 후보이며, 구성 rollback은 계정·OTP·세션을 취소하지 않는다.
- 독립 검증(로컬)은 2026-12-23 오케스트레이터가 다시 실행해 PASS로 확인했다. 전체 원격 정적 CI(`safety`, `terraform`, `lint`, `policy`)는 **BLOCKED**: 브랜치의 workflow 실행 기록이 없다. 로컬 재현을 원격 CI 결과로 보지 않는다.
- 실제 plan·AWS·보호 적용·#427 정상 배포 확인·HTTPS 운영 인수·비밀 대조·운영 DB 작업은 **BLOCKED**(이번 실행에서 금지 또는 사람 별도 승인). 커밋·push·PR·이슈 작성 없음. 3단계는 Byuntil이 #428 완료 후 14일 이내 기한을 별도 승인·기록한다.
