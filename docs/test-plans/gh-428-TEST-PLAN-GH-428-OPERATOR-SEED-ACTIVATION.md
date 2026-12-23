# Test Plan: TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION

> Created at: `2026-12-23T13:24:14+09:00`
> GitHub Issue: `#428`
> 상태: **APPROVED** (2026-12-23T13:33:33+09:00, Byuntil). 개정 1 승인: 2026-12-23T13:41:23+09:00, Byuntil(OTP 암호화 key 교체 반영). [D-11](../reports/infrastructure/gh-428-D-11.md) 설계 승인은 테스트 계획 승인이 아니다. 이 단계에서는 구현·시험·실환경 작업을 하지 않았다.

## 1. Objective

재발급한 두 시드 입력으로 운영자 한 명을 만들고, 이후 재기동에서 변경한 비밀번호나 등록된 OTP가 덮어써지지 않음을 검증한다. 합성 DB에서 **새 입력 배포 → 대상 등록 상태 초기화 → 같은 계정 재등록**을 시험한다. 배포 fixture 성공과 DB 복구 성공은 서로의 증거가 아니다.

## 2. Scope

### Included

- D-11 §7의 U1·I1·I2·I3, Terraform 정적 검사, README의 운영 인수 절차.

### Excluded

- 실제 비밀 발급·조회, 원격 인프라/DB 조작, #427 화면 구현, 등록 뒤의 OTP 암호화 key 회전과 previous 슬롯, 3단계 제거, prod. 시험 데이터는 합성 입력만 쓴다.

## 3. Source requirements

| Source | Requirement / acceptance criterion |
| --- | --- |
| #428, TASK.md, D-11 승인 기록 | TOTP, 초기 비밀번호, OTP 암호화 key ID·key의 version 네 개 모두 1→2, login ID·다른 파라미터·IAM 불변. Byuntil이 등록·복구본 단독 보관·건별 승인 뒤 DB 재등록을 맡는다. |
| `OperatorSeedRunner`, `OperatorSeedService`, `OperatorOtpEnrollmentService`, V39 | 계정 생성과 등록은 별도 트랜잭션이다. 같은 ID의 기존 credential을 재생성하지 않고 암호문이 NULL인 대상만 등록한다. |

## 4. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| 부모의 true를 상속해도 시험이 통과 | 활성화 오판 | 기존 fixture의 부모가 true | P0 | 부모와 반대인 effective 값 |
| 실패·rollback 때 새 입력 혼입 | 잘못된 계정 등록 | 게시 중단·수동 복원 시 | P0 | 파일 쌍과 구간별 조회·기동 이벤트 |
| 재기동이 해시·OTP를 덮어쓰거나 다른 행 초기화 | 로그인 불능 | 두 세대가 다른 복구 시 | P0 | 대상 행 수·불변 필드와 실제 인증 |
| 다른 리소스 변경 또는 적용 스위치 방치 | 미승인 변경 | 적용 인계 시 | P0 | 정적 검토, 사람 plan과 스위치 종료 증거 |

## 5. Unit scenarios

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |
| UNIT-001 (U1) | 기존 `PushSecretEncodingTest`의 상수 fixture | `OPERATOR`의 enabled 기대값 `"false"`를 `"true"`로 바꾸고 `operatorEnvironmentUpdate`에서 실제 상수 맵과 비교. 같은 세트를 두 번 쓰고 다음 합성 세트로 반복 | 관리 키의 중복 정의 제거, 동일 입력 재게시 결과 동일, 교체 대상만 바뀌며 비관리 다중행·줄바꿈·이스케이프 보존. 나머지 상수는 그대로 | P0 | 단위 담당 |
| UNIT-002 (U1 회귀) | login ID·비밀번호 정책 경계, 정상/손상 Base32 및 최소 길이 미달 | 기존 validator 사례 실행 | 유효한 입력만 통과하고 실패 메시지에 원문 없음. 상수 변경을 이유로 기존 검증을 약화하지 않음 | P0 | 단위 담당 |

표의 ID는 `TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION-` 뒤에 붙인다.

## 6. Integration scenarios

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| INT-001 (I1, P0) | 실제 runtime·Compose 설정 해석·Sandbox | `seed_constants`와 `assert_push()`의 enabled 기대를 false→true. 반대로 부모 환경의 충돌값과 `existingHostDeployment`의 부모 단언은 true→false | 부팅 `parameters` map과 기존 호스트 workflow prefix 경로로 각각 정상 배포. 시드 비밀 두 개와 OTP 암호화 key ID·key의 합성 입력을 바꾸어 재배포 | 부모 false인데 게시된 값과 두 경로의 effective app 환경은 true. 기존 부모≠effective 단언, 비관리 값·DB·TLS 루프백·파일 권한·경로별 조회 목록 유지 | 사례별 임시 경로 |
| INT-002 (I2, P0) | 게시 파일 쌍·실패 double | 정상 A 후 B의 비밀번호 정책 위반, 잘못된 Base32, 조회 실패 각각 주입 | 배포 시도. 기존 rename·health·pending·TLS 실패 사례도 실행 | 게시 전 실패는 기존 파일 쌍·백업 유지 및 app 재생성 없음. 게시 후 health 실패는 파일 복원과 실행 컨테이너를 구분. TLS 실패는 앱 커밋 뒤이므로 이미 커밋한 세트 유지. 비밀 원문 미출력 | 독립 Sandbox |
| INT-003 (I2, P0) | 정상 배포와 rollback | A→B 성공 후 가짜 SSM 값을 변경하거나 조회 실패 설정 | 보관 세트와 일치하는 이미지로 rollback. 같은 SHA, 중단 pending, 일치 이미지 없는 경우도 기존 사례 재실행 | rollback 구간 SSM 호출 **0건**(TLS 포함), 이미지·세트 일치, pending 우선, 일치 세트 없으면 실패. rollback으로 새 값을 읽지 않음 | 독립 Sandbox |
| INT-004 (I3, P0) | 실제 runner·등록 서비스·PostGIS·MockMvc | §7의 대상과 비대상 대조군 | 최초 등록→비밀번호 변경→새 설정 기동→대상만 초기화→재등록·재인증 | §7의 행 수·필드 보존과 인증 결과를 모두 충족. mock 호출 횟수나 SQL 문자열 비교로 대체하지 않음 | 기존 DB 격리 경계 |

## 7. Cross-cutting scenarios

**INT-004 실행 순서.** `OperatorOtpIntegrationTest`의 `@BeforeEach`가 만든 운영자는 **비대상 대조군**으로 남긴다. 대상은 다른 합성 login ID를 쓰며 시작 시 credential이 없어야 한다.

1. 메서드 로컬 `OperatorSeedProperties`와 **주입된 실제** `OperatorSeedService`·`OperatorOtpEnrollmentService` 프록시로 `OperatorSeedRunner`를 직접 생성해 `run`을 호출한다. runner A/B는 같은 login ID와 서로 다른 시드 비밀번호·TOTP를 사용한다. 빈 등록 자체를 시험하는 방식이 아니므로 배포 상수·기존 환경 바인딩 시험을 함께 유지한다.
2. A 최초 기동은 true/true. 계정·credential 각각 1건 증가, 대상 ID·암호문 등록 확인. 대상의 비밀번호 → A OTP → 실제 비밀번호 변경 API를 통과한다. 변경한 해시·변경 요구 상태·암호문·마지막 사용 step을 메모리에만 보관한다.
3. B 기동은 false/false. 같은 ID·해시·암호문·step·계정 수가 보존돼야 한다. 대상 불일치 조건으로 먼저 0행과 롤백을 확인한다. 이후 별도의 짧은 DB 트랜잭션에서 대상 행을 잠그고 ID·등록 상태를 확인한 뒤 `otp_secret_ciphertext`, `otp_last_used_step`만 NULL로 한다. 정확히 1행일 때만 커밋한다. 기존 감사 행과 대조군은 보존하고 새 인증 이벤트 추가는 허용한다. credential 삭제나 테스트 전체를 감싸는 단일 트랜잭션은 쓰지 않는다.
4. 미등록 상태에서는 **변경한 비밀번호**로 로그인해도 403 `AUT-APP-013`. B runner를 다시 호출하면 false/true, 한 번 더 호출하면 false/false. 계정 추가 없음, 변경한 해시 유지, 재등록된 암호문은 마지막 기동 전후 동일해야 한다.
5. 대상 ID·변경한 비밀번호로 얻은 OTP 대기 세션에서 옛 A 코드 거절(`AUT-APP-011`), 새 B 코드 성공, 같은 step B 코드 재사용 거절을 확인한다. 재사용 시에는 새 비밀번호 인증으로 독립된 대기 세션을 얻는다. 이미 승격한 세션의 권한 오류를 OTP 거절로 세지 않는다. 로그·감사 기록에 두 세대 입력·코드가 없어야 한다. 불일치 진단에는 일치 여부만 남긴다.

순차 재기동의 멱등성은 동시 최초 기동 모두의 성공을 보장하지 않는다. 기존 조건부 OTP 등록 및 같은 step 동시 제출 회귀는 유지한다.

## 8. Test data and isolation

- `OperatorOtpIntegrationTest`의 기존 `@SpringBootTest`, 프로필 `test, account-persistence`, MockMvc와 `PostgisContainerIntegrationTestSupport`를 그대로 쓴다. 새 `@Import`·`@MockBean`·`@DirtiesContext`·전역 seed 활성·공용 프로필 수정 없이 runner의 입력만 바꾼다. 기존 클래스 시작 DB 초기화와 메서드별 정리를 유지한다. 공유 DB를 쓰는 시나리오는 동시에 실행하지 않는다.
- 인증 코드 계산의 기준 step은 주입된 `Clock`에서 얻고 합성 후보를 메서드 안에서 고정한다. A/B 코드가 검증기의 허용 창(±1)에서 겹치지 않는 시점·합성 입력을 선택한다. 경계가 이동해도 동일 결과인지 확인하며 sleep·무조건 재시도로 가리지 않는다. `OperatorTestAccounts.otpCode`처럼 마지막 사용 step을 비우는 도우미를 재사용 시험에서 쓰지 않는다. 현재 `login()`은 고정 ID·비밀번호를 사용하므로 이 클래스 안에서만 대상별 요청을 구성한다.
- 배포 시나리오는 기존 임시 Sandbox의 AWS double만 쓴다. Docker/PostGIS·Python·Compose·Terraform 부재로 실제 경계를 시험할 수 없으면 BLOCKED다.

## 9. Execution contracts

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 1 | 인프라 구현 담당 | `infra/environments/dev/test-server/variables.tf`, `infra/modules/app-server/user_data.sh.tftpl` | STATIC-001, U1/I1 대상 | 네 version의 기본값·검증 모두 2 고정. runtime 활성 상수만 변경 |
| 2 | 단위 담당 | `src/test/java/com/dnd/qello/infrastructure/PushSecretEncodingTest.java` | UNIT-001~002 | 단위 표적 실행 |
| 2 | 배포 fixture 담당 | `src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java` | INT-001~003 | 전체 fixture 실행 |
| 2 | DB 통합 담당 | `src/integrationTest/java/com/dnd/qello/OperatorOtpIntegrationTest.java` | INT-004 | DB 통합과 기존 OTP 회귀 |
| 3 | 운영 문서 담당 | `infra/environments/dev/test-server/README.md` | OPS-001 | 아래 적용·종료 순서와 차단 조건 검토 |

위 여섯 파일이 승인 후 구현·테스트·README 변경 전체다. 결과 기록용으로 `docs/reports/infrastructure/gh-428-D-11-build.md`와 `docs/reports/tests/gh-428-TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION.md` 두 파일을 새로 만든다. 현재 산출물은 이 계획 파일 하나다. 앱 코드·migration·공용 테스트 지원·workflow·TASK.md·D-11은 수정하지 않는다.

**STATIC-001 (P0).** diff에서 네 입력(`operator_seed_password`, `operator_seed_totp_secret`, `operator_otp_current_key_id`, `operator_otp_current_key_base64`)만 `default = 2` 및 `== 2`로 고정되고 각 전용 `value_wo_version`에 연결되는지 본다. 다른 값·version·IAM·조회 목록·provider lockfile의 변경은 실패다. 아래 명령은 승인 후 저장소 root에서 실행할 계획이지 실행 기록이 아니다.

```bash
./gradlew test --tests '*PushSecretEncodingTest' --tests '*OperatorSeedEnvironmentBindingTest' --tests '*OperatorSeedRunnerTest' --tests '*OperatorSeedServiceTest' --tests '*OperatorOtpEnrollmentServiceTest'
./gradlew integrationTest --tests '*PushSecretDeploymentIntegrationTest' --tests '*OperatorOtpIntegrationTest' --tests '*OperatorOtpClockIntegrationTest'
terraform fmt -check -recursive infra
# Bash: infrastructure-static.yml과 같은 디렉터리 범위
set -euo pipefail
while IFS= read -r dir; do
  terraform -chdir="$dir" init -backend=false -input=false
  terraform -chdir="$dir" validate
  tflint --chdir="$dir"
done < <(find infra -name '*.tf' -exec dirname {} \; | sort -u)
terraform -chdir=infra/modules/app-server test
terraform -chdir=infra/environments/dev/test-server test
checkov --directory infra --framework terraform --skip-check CKV_AWS_144,CKV2_AWS_62,CKV_AWS_145 --compact --quiet
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

Terraform 시험은 기존 mock-provider 구성만 사용한다. 실제 plan은 자동 시험의 증거로 쓰지 않는다. CI `infrastructure-static.yml`의 safety·terraform·lint·policy 결과까지 확인하며 기존 예외 외의 skip은 추가하지 않는다.

**OPS-001 (P0, README 변경 계획).** Byuntil이 #427 정상 배포를 확인하고 다른 배포를 동결한다. `operator_credential` 행 수와 OTP 암호문이 있는 행 수가 모두 0(건수만 기록), 새 OTP 암호화 key의 원본·복구본 대조(MATCH만 기록), 재발급한 네 입력 준비, 사람 plan에서 네 SSM 제자리 갱신 외 변경 없음, 비작성자 PR 승인과 Environment 승인 여부를 확인한다. **`INFRA_APPLY_ENABLED`는 보호된 적용을 실행할 때만 `true`, 해당 실행 종료 즉시 성공·실패·취소 모두 `false`로 복원하고 재확인한다.** 복원 상태가 불명확하면 다음 작업을 중지한다. 스위치는 승인 절차를 대체하지 않는다. 성공·수렴 확인 후 Byuntil이 새 원본 네 값과 SSM 값을 본인 환경의 메모리에서 비교해 MATCH 여부만 기록한다(D-11 보안 검토). MISMATCH이거나 비교할 수 없으면 배포하지 않는다. 그다음 `image_sha` 공란 정상 배포, HTTPS에서 OTP 로그인·비밀번호 변경·쿠키 Secure 확인, 동결 해제 순으로 기록한다. 운영자 등록 뒤에는 옛 OTP 암호화 key가 든 교체 전 세트로 되돌리지 않는다(D-11 개정 1). 실패 시 보관 세트 rollback은 새 SSM 값을 읽지 않으며 DB 재등록은 건별 승인이 필요하다. 실제 작업은 이 계획 승인 대상이 아니다.

## 10. Completion criteria

- [ ] 모든 P0 시나리오 구현
- [ ] 모든 테스트 메서드에 `@DisplayName`
- [ ] 테스트 클래스 헤더의 timestamp와 source scenario 검증
- [ ] 단위 테스트 통과
- [ ] 통합 테스트 통과
- [ ] 정적 검사·전체 프로젝트 검사·독립 검증 완료. 환경 부재는 BLOCKED, 재현되는 실패는 FAIL로 구분한다. 기존 시간 초과도 숨기거나 약화하지 않는다.
- [ ] 기존 클래스 헤더 생성 시각·출처를 보존하고 #428 시나리오를 추가한다. `templates/test-report.md` 기준으로 결과·잠재 문제·미실행 항목을 기록한다. 합성 시험이 통과해도 운영 DB 복구나 실제 HTTPS 로그인 성공으로 보고하지 않는다.

## 11. Human approval

- **승인:** U1/I1/I2/I3, STATIC-001·OPS-001을 P0로 채택하고 §9의 여섯 파일과 결과 보고서 두 파일의 범위와 공유 컨텍스트를 유지하는 I3 방식을 승인했다.
- **담당:** 구현·시험은 별도 터미널의 실행 에이전트, 독립 검증은 오케스트레이터 세션. 승인 직후 시작한다. 보호 적용·배포 창과 실제 DB 재등록은 별도 승인한다.
- 테스트 계획 승인자·시각: Byuntil, `2026-12-23T13:33:33+09:00`. 두 비밀 동시 재발급과 Byuntil의 복구본 단독 보관은 이미 확정된 사항이다.
