# 시험 계획: TEST-PLAN-GH-429-AUTH-FCM-ROTATION

> #429 · 작성 `2026-12-23T06:59:09Z` · **시험 계획 승인: APPROVED** (Byuntil, 2026-12-23T16:07:11+09:00, `"#429 테스트 계획 승인"`) · **사람 인수 방법 개정 승인**: 2026-12-24T00:32:26+09:00 Byuntil `"확인 방법 변경 승인"`(OPS-002~004의 기기와 발송 방법)

**목표:** dev 앱의 서명 키와 FCM 자격 증명을 새 값으로 바꾸고, 성공한 전환 뒤에는 같은 이미지 SHA를 지정해도 옛 값을 되살릴 수 없음을 확인한다. 반대로 전환 완료 전 실패에서는 게시 전 구성으로 복구할 수 있어야 한다.

**근거·착수 조건:** `TASK.md`와 [D-12 A 승인 기록](../reports/infrastructure/gh-429-D-12.md). A 설계와 이 계획은 Byuntil이 승인했다. **#428 병합 후**, 최신 `origin/main`의 두 시험 파일을 다시 읽고 확장한다. #428의 기대값·시나리오는 보존한다. 실제 A 적용은 #427 배포와 #428 적용·배포·인수 후다. B, prod, 실제 비밀을 이용한 자동 시험은 제외한다.

### 대상과 소유권

| 표기 | 대상 파일 | 작업 |
|---|---|---|
| U | `src/test/java/com/dnd/qello/infrastructure/PushSecretEncodingTest.java` | 기존 단위 시험 확장. 실제 추출한 runtime 함수와 입력 경계 검증 |
| I | `src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java` | 기존 `Sandbox`·Compose·workflow·Terraform 렌더 시험 확장 |
| T | `infra/environments/dev/test-server/tests/secret-rotation.tftest.hcl` | **신규** mock-provider 시험. 입력 대상은 같은 디렉터리 상위의 `variables.tf`·`main.tf` |
| H | `infra/environments/dev/test-server/README.md`의 A 절차 | Byuntil의 별도 사람 인수. 테스트 코드 추가 없음 |

각 표의 ID 앞에 `TEST-PLAN-GH-429-AUTH-FCM-ROTATION-`을 붙인다. **17개 모두 P0**이며 표의 한 행이 한 시나리오다. 실행 담당은 U/I/T 파일별 한 명, 독립 검증자는 수정 없이 결과를 확인한다.

### 단위 · 합성 입력

| ID·파일 | 준비 → 동작 | 기대 결과 |
|---|---|---|
| UNIT-001 · U | UTF-8 **바이트** 기준 31·32·33바이트(다중 바이트 포함), 누락·빈 서명 입력을 후보로 검증 | 32 이상만 원형 보존·통과. 거절 진단에 입력이 없다. |
| UNIT-002 · U | `credentialRoundTrip`에 정상·손상 JSON, dev 프로젝트 불일치, 특수문자를 대입한다. 등록 전 원본이 정확히 4096/4097바이트이지만 compact 후에는 둘 다 작은 사례를 만든다. | 정상 JSON은 필드가 보존되고 손상·불일치는 거절된다. **등록 전 크기 판정**은 4096만 현 승인 범위, 4097은 재승인 대상이다. runtime의 compact 성공을 tier 승인으로 세지 않는다. 원문은 출력하지 않는다. |

### 통합 · 배포와 복구

공통 준비: 사례별 독립 임시 호스트와 서로 구분되는 구/신 합성 입력을 쓴다. `Sandbox.secrets(label)`은 좌표·OTP 등까지 함께 바꾸므로 회전 스위치로 쓰지 않는다. 기존 세트를 복제하고 **시험할 두 필드만 독립 변경**한다. 서명 키는 기존 fixture의 짧은 값·임시 suffix 대신 실제 `main.tf`의 `auth-token-secret` 이름과 길이 조건을 맞춘다. 기존 `.env`와 새 SSM 값은 다르게 둔다. 통과 판정은 파일 쌍, effective app/DB 구성, 조회·기동 이벤트를 함께 본다.

| ID·파일 | 준비 → 동작 | 기대 결과 |
|---|---|---|
| INT-001 · I | `terraformGzipAndBothDeliveryPaths`·`bootAndWorkflowConverge` 확장. 신규 부팅의 명시적 이름과 기존 호스트의 공란 SHA/prefix로 배포 | `base64gzip(templatefile(...))`의 **Base64 디코딩 후 gzip 바이트 ≤16,384**. 두 경로의 runtime과 새 두 입력이 일치한다. 기존 호스트 추가 조회는 서명 키 1건뿐. 다른 비밀·DB 서비스·TLS·권한은 보존한다. |
| INT-002 · I | 구 previous가 실제 존재하도록 준비. 이미지 변경을 곁들여 서명만/FCM만/둘 다/둘 다 불변의 네 조합을 각각 정상 배포 | 앞 세 경우 health 성공 후 구 세트를 저장하지 않고 기존 previous와 pending 모두 제거. 둘 다 불변이면 종전 이미지·파일 쌍이 previous가 된다. 같은 입력·같은 이미지 재배포는 불필요하게 백업을 교체하지 않는다. |
| INT-003 · I | 정상 세트에서 조회 실패, 입력 검증 실패, pull 실패를 각각 주입 | 모두 게시 전 실패. 원래 파일 쌍과 previous 유지, 새 pending·앱 재생성 없음. |
| INT-004 · I | 게시 중 rename 중단, start 실패, health 실패를 별도 주입. 공란 재시도 후 **게시 전 SHA** 지정 | pending이 남아 공란은 거절된다. 폐기 전 비상 rollback은 previous보다 pending을 우선해 SSM 조회 0건으로 원본 쌍·앱을 복구한다. 파일만 복원되고 앱이 실패한 상태를 성공으로 세지 않는다. |
| INT-005 · I | health 성공 후 ① previous 삭제 실패 ② previous 삭제 직후 강제 중단 ③ pending 삭제 실패를 각각 주입 | 어느 경우도 전환 완료·폐기 가능으로 보고하지 않는다. ②③은 previous 부재·pending 존재. 남은 pending으로 INT-004의 복구가 가능하고, 구 previous 삭제 실패를 숨긴 채 pending을 먼저 지우지 않는다. |
| INT-006 · I | 전환 완료 직후 합성 SSM 조회를 막고 **같은 SHA**와 세트 없는 **다른 과거 SHA**를 각각 지정. 이후 조회를 복원해 공란으로 재배포 | 같은 SHA는 현재 새 세트만 선택, 다른 과거 SHA는 실패. 일시 장애는 공란 재배포, 이미지 결함은 앱 변경만 되돌린 새 이미지로 정상 배포하여 복구한다. 새로 쌓인 previous에도 구 값이 없다. |
| INT-007 · I | 앱 커밋 뒤 TLS probe만 실패시키고 정상 배포 재시도. 별도 사례에서 다른 실행이 runtime lock을 점유 | TLS 실패는 실패로 반환하되 새 앱·파일을 구 세트로 되돌리지 않고 pending을 남기지 않는다. 잠금 경합은 게시 없이 거절하고 잠금 해제 뒤에만 재시도한다. |
| INT-008 · I | 구/신 입력마다 다른 합성 표식을 두고 정상·실패·복구의 stdout/stderr, workflow 명령 payload, gzip을 해제한 부팅 스크립트와 진단을 검사 | 어느 경로도 입력 원문을 노출하지 않는다. 검사 실패 메시지 역시 내용 대신 표식의 발견 여부만 남긴다. |

### Terraform · 모의 검증

| ID·파일 | 준비 → 동작 | 기대 결과 |
|---|---|---|
| TF-001 · T | dev root의 기존 mock provider 패턴으로 입력 version을 생략하거나 명시적으로 2를 준다. 각 변수에 독립적으로 1·3·소수를 넣어 음성 대조 | 기본값과 허용값은 모두 2. 잘못된 입력은 해당 변수 검증에서 실패한다. 두 SSM 리소스가 각각 자기 `value_wo_version`을 받는다. 초기 mock plan의 생성 수를 실제 변경 수로 해석하지 않는다. |
| TF-002 · T + 독립 검토 | 두 값에 구별되는 합성 표식을 사용한다. 두 변수가 sensitive·ephemeral이고 `value_wo`로만 전달되는지, 보호 job이 계획·적용 양쪽에 대응 입력을 공급하는지 대조한다. 승인된 격리 환경에서 합성 저장 plan의 변수·변경 데이터까지 비출력 검사한다. | 영속 입력·변경 데이터에 표식이 없고 적용 단계의 보호 입력 연결은 유지된다. 압축 파일 단순 문자열 검색이나 로그 마스킹만으로 통과시키지 않는다. mock으로 저장 plan 경계를 증명하지 못하면 해당 항목은 **BLOCKED**로 분리한다. 원격 backend·실제 apply는 자동 시험 대상이 아니다. |

### 사람 인수 · 합성 시험으로 대체 불가

| ID·파일 | 준비 → 동작 | 기대 결과·중단 기준 |
|---|---|---|
| OPS-001 · H | #428 인수 후 동결. 실제 등록 JSON 크기를 비공개 확인하고 Environment 입력 준비. 사람이 최신 병합 커밋 plan을 검토 | **4096바이트 초과는 중단**(Advanced 미승인). `auth_token_secret`, `push_fcm_credential_json`만 제자리 갱신 2건. 그 외 변경·생성·교체·삭제 0. PR 비작성자 승인·해시·State 최신성·Environment 승인 후 보호 workflow만 사용한다. |
| OPS-002 · H | Byuntil이 기존 테스트 계정의 Android 에뮬레이터에서 공란 SHA 정상 배포 전후 보호 요청을 수행 | 새 앱에서 옛 access token은 401. 유효한 기기의 `POST /api/v1/auth/token`은 **200**, 새 token 저장·원 요청 성공·기존 계정 유지. 재발급 401은 계정 삭제로 이어지므로 즉시 실패다. |
| OPS-003 · H | dev 테스트 계정과 수신 에뮬레이터 한 대, 검토 전 질문 제안 두 개, 알림 허용·조용한 시간 밖·발송 예산 준비. 운영자가 첫 제안을 검토 시작 후 반려한다 | `POST /admin/questions/proposals/{proposalId}/reject` 후 묶음 창 10분과 worker 시간을 고려해 **새 앱의 FCM 발송 성공과 기기 수신** 모두 확인. API 200이나 콘솔 직접 발송만으로 통과하지 않는다. |
| OPS-004 · H | OPS-002/003 성공과 구 previous·pending 부재를 확인한 뒤 옛 FCM 키를 폐기하고 다른 제안을 반려해 다시 발송 | **새 키 발급 후 2시간 이내** 옛 키 폐기, 폐기 후 발송·수신 성공. 시한 내 검증 불가 시 동결 유지·즉시 담당자에게 중단/차단 판단 요청, 임의 연장 금지. 다른 소비자 부재 재확인 후 동명 repository secret만 제거한다. |
| OPS-005 · H | 장애 대응을 운영자와 사전 리허설한다(실서비스 장애 주입 없음). 폐기 전 pending 실패와 성공 후 이미지 결함을 구분한다 | 전자만 위험 수락 후 게시 전 SHA 비상 복구. 후자는 구 세트 재구성 없이 새 SSM 값으로 전진 복구. 명령 상태 미확정 시 중복 전송하지 않는다. |

### 실행·보고·승인

다음은 **승인 후** 저장소 루트에서 실행할 명령이다. Python·고정 Compose·Terraform 또는 필요한 격리 환경 부재는 BLOCKED, 재현되는 동작 불일치는 FAIL이다. 공급자·자격 증명은 모의 값만 쓰고 실제 AWS·Firebase를 호출하지 않는다.

```bash
./gradlew test --tests '*PushSecretEncodingTest'
./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest'
terraform fmt -check -recursive infra
terraform -chdir=infra/environments/dev/test-server init -backend=false -input=false
terraform -chdir=infra/environments/dev/test-server validate
terraform -chdir=infra/environments/dev/test-server test -filter=tests/secret-rotation.tftest.hcl
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

기존 두 클래스는 일부 메서드만 선별하지 않고 전부 실행한다. 전체 인프라 CI의 모듈별 validate·Terraform test·TFLint·Checkov도 확인한다. 기존 JUnit 5 클래스의 생성 시각과 #428 출처를 보존하고 새 `@DisplayName`·시나리오 ID·ISO 8601 시각을 추가한다. 사례마다 임시 파일·권한·잠금을 격리하고 정리한다. 앱/DB transaction·스키마 변경은 없다. 이 작업의 원자성 검증 대상은 **파일 게시·앱 커밋·보관 세트 정리 사이의 중단**이다.

보고서는 `docs/reports/tests/gh-429-TEST-PLAN-GH-429-AUTH-FCM-ROTATION.md`에 자동 결과와 사람 인수를 분리해 기록한다. 실제 인수는 성공 여부·날짜만 기록한다. 17개 시나리오와 파일 범위는 승인됐다. 구현·시험은 별도 터미널의 실행 에이전트, 독립 검증은 오케스트레이터 세션이 맡는다. **남은 결정:** 격리 저장 plan 검증 환경과 실제 인수 창. Android 담당(Byuntil), 2시간 폐기 시한, Advanced 미승인은 이미 확정됐으며 재결정 대상이 아니다. **승인자·승인 시각: Byuntil / 2026-12-23T16:07:11+09:00.**
