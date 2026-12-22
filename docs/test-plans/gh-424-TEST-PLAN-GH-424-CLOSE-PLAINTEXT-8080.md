# Test Plan: TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080

> Created at: `2026-12-23T00:43:37+09:00`
> GitHub Issue: `#424`
> Design: `D-7` (`docs/reports/infrastructure/gh-394-D-7.md`, `APPROVED_FOR_BUILD`, H-3·H-6·H-8) 2단계
> Extends: `TEST-PLAN-GH-394-TEST-SERVER-HTTPS`(1단계, §2 Excluded의 2단계 항목)
> Status: Approved — 테스트 작성·실행 승인(Byuntil, 2026-12-23).

## 1. Objective

D-7 2단계는 8080 인바운드 규칙을 지우고, 배포 runtime이 app을 `127.0.0.1:8080`에만 게시하게 하고, dev 세션 쿠키에
`Secure`를 켠다. 이 계획은 다음을 확인한다.

- 정상 배포·1단계 호스트 갱신·rollback·TLS 실패·부팅 경로 모두에서 app 게시가 `127.0.0.1:8080` 하나로 수렴한다.
  어떤 경로도 `0.0.0.0:8080` 게시로 성공하지 않는다.
- runtime의 effective 설정 검증이 app 게시 범위를 검사해, 루프백이 아닌 게시를 publish 전에 거부한다.
- dev 프로필의 세션 쿠키 `secure`가 `true`이고 프록시 설정과 local 프로필의 보장은 바뀌지 않는다.
- 1단계의 TLS·rollback·비밀 비노출 보장이 회귀하지 않는다.

실패하면 생기는 일:

- SG 오설정 한 번으로 평문 8080이 다시 공개된다(SEC-D7-02).
- rollback이나 TLS 실패 뒤 app이 평문 게시로 돌아가거나, 반대로 app에 닿을 경로가 없어진다.
- 운영자 세션 쿠키가 평문으로 전송될 수 있다.

## 2. Scope

### Included

- 단위: dev 세션 쿠키 설정, runtime `verify_tls`의 app 게시 검사.
- 통합(배포 runtime): 기존 sandbox(가짜 docker/aws/curl, 실제 Compose `config`)로 정상 배포, 1단계 호스트 갱신,
  rollback, TLS 실패, 부팅 경로, TLS 미적용 호스트 회귀.
- Terraform: mock provider `terraform test`로 443 규칙 유지와 8080 규칙 부재.

### Excluded

- 실제 SG 삭제, 실제 호스트 게시 포트, 실제 접속 차단. apply·배포 뒤 D-7 §10 확인 6·7로 사람이 확인한다.
- 실제 브라우저의 `Secure` 쿠키 저장 동작. apply 뒤 HTTPS 로그인으로 사람이 확인한다(#424 완료 조건).
- 클라이언트 주소(XFF) 신뢰 경계. 1단계 `ForwardedClientAddressIntegrationTest`가 맡고 2단계에서 설정이 바뀌지 않는다.
  회귀는 전체 실행으로만 확인한다.
- Java production 코드 변경. 이번 작업은 설정·runtime·Terraform만 바꾼다.

## 3. Source requirements

| Source | Requirement / acceptance criterion |
| --- | --- |
| #424 | 8080 규칙 삭제, app `127.0.0.1:8080` 게시, dev 쿠키 `Secure`, Plan 삭제 1 |
| D-7 §2 | 2단계에서 app 포트를 호스트 루프백에만 바인딩. rollback이 app 게시 범위(2단계 이후 루프백)를 effective 설정으로 검증 |
| D-7 §5 SEC-D7-02 | `127.0.0.1:8080`만 게시(`!override`, Compose v2.24.4 이상) |
| D-7 §9 2단계 행 | 삭제 1(8080 rule), 그 밖 0 |
| D-7 §14 H-3, H-8 | 2단계에서 8080 삭제와 루프백 게시. dev 쿠키 `secure: true`(2026-12-23 사용자 결정) |
| D-7 §11 | 2단계 이후 평문 복귀는 revert와 예외 재승인 필요(테스트 대상 아님, README 서술) |

## 4. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| `!override` 누락으로 Compose가 포트 목록을 합쳐 `0.0.0.0:8080`과 `127.0.0.1:8080`을 함께 게시 | 상 | 중 | P0 | INT-001, mutation |
| 1단계 형식의 `compose.tls.yaml`이 남은 호스트에서 갱신 배포가 루프백으로 바뀌지 않음 | 상 | 중 | P0 | INT-002 |
| rollback이 1단계 TLS 파일이나 기본 compose로 돌아가 평문 게시로 성공 | 상 | 중 | P0 | INT-003 |
| TLS 실패 경로가 app을 평문 게시로 되돌림 | 상 | 하 | P0 | INT-004 |
| `verify_tls`가 app 게시를 검사하지 않아 잘못된 override가 publish됨 | 상 | 중 | P0 | UNIT-002, mutation |
| 부팅 경로와 workflow 경로의 게시 범위가 다름, gzip 16 KiB 초과 | 중 | 하 | P1 | INT-005 |
| app health 확인(`http://localhost:8080`)이 루프백 게시 뒤 실패 | 상 | 하 | P0 | INT-001·004의 health 호출 기록 |
| dev 쿠키 변경이 local 프로필이나 프록시 설정을 함께 바꿈 | 중 | 하 | P0 | UNIT-001 |
| Terraform 변경이 443 규칙이나 SG 본체를 건드림 | 상 | 하 | P0 | TF-001, 실환경 Plan(사람) |
| 기존 push·좌표·TLS·인증 테스트 회귀 | 상 | 하 | P0 | 기존 단위·통합 전체 재실행 |

## 5. Unit scenarios

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-UNIT-001 | `OperatorSessionDefaultsTest`의 `D7 UNIT004`(dev)는 1단계 기대값 `secure=false`를 단정한다 | `application-dev.yml`을 읽음 | dev: `server.servlet.session.cookie.secure`가 `true`, `forward-headers-strategy`가 `native`, `internal-proxies`가 anchored 정규식. local(UNIT-006)과 기본 프로필 단정은 그대로 둔다 | P0 | 단위 실행 에이전트 U |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-UNIT-002 | 런타임에서 추출한 `verify_tls`와 정상 TLS effective 설정 사본. app `ports` 변형: (a) `127.0.0.1:8080->8080/tcp` 하나, (b) (a)에 `0.0.0.0:8080` 추가, (c) `host_ip` 없음, (d) `host_ip` `0.0.0.0`, (e) 게시 없음, (f) 루프백이지만 published가 8080이 아님 | 각 설정으로 `verify_tls` 호출 | (a)만 통과, 나머지는 `ValueError`. 오류에 도메인 원문이 없다 | P0 | 단위 실행 에이전트 U |

소유 파일: `src/test/java/com/dnd/qello/config/OperatorSessionDefaultsTest.java`(UNIT-001),
`src/test/java/com/dnd/qello/infrastructure/PushSecretEncodingTest.java`(UNIT-002, 기존 Python sandbox 방식).
UNIT-001은 기존 메서드의 dev 기대값과 주석·`@DisplayName`만 바꾼다. 다른 단정은 약화하지 않는다.

## 6. Integration scenarios

소유 파일: `src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java`.
기존 GH394 시나리오를 확장하고 2단계 기대값으로 바꾼다. 새 메서드가 필요하면 `GH424-INT00x` 접두를 쓴다.

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-001 | deploy(), 실제 Compose `config` | 기존 GH394-INT001 fixture | 정상 배포 | effective 설정의 게시 포트가 정확히 `{caddy 443/tcp host_ip 없음, app 8080/tcp host_ip 127.0.0.1}`이고 app 포트가 하나다. 80·2019·443/udp가 없다. health 호출은 `http://localhost:8080/actuator/health`. 1단계 보장(edge 네트워크, db 불변, 파일 권한)은 그대로 | `@TempDir` |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-002 | deploy(), 1단계 → 2단계 갱신 | 1단계 형식 `compose.tls.yaml`(app `ports` override 없음)과 `tls.env`·Caddyfile이 있는 호스트. 이 파일은 fixture가 1단계 runtime 출력과 같은 내용으로 만든다 | 일반 배포 | `compose.tls.yaml`이 2단계 형식으로 바뀌고 app이 재생성되며 게시가 루프백 하나다. `pending.json`이 없다 | `@TempDir` |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-003 | rollback | (a) 2단계 정상 배포 2회 뒤, (b) INT-002의 1단계 파일 호스트에서 previous가 있는 상태 | `rollback=true` 배포 | (a) SSM 호출 0회, TLS 파일·Caddy 유지, app image만 이전 값, 게시 루프백 하나(GH394-INT005 확장). (b) 성공하면 게시가 루프백 하나다. 루프백으로 만들 수 없으면 publish 전에 실패하고 app·TLS 파일이 바이트 단위로 같다. 어느 경우에도 `0.0.0.0:8080` 게시로 성공하지 않는다 | `@TempDir` |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-004 | tls 단계 실패 | GH394-INT003 fixture, probe 계속 실패 | 배포 → 같은 조건에서 일반 배포 1회 더 | `runtime tls FAILED`, `pending.json` 없음, app은 커밋되고 게시는 루프백 하나(1단계 기대값 `host_ip None`을 바꾼다). 다음 배포는 막히지 않는다 | `@TempDir` |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-005 | 부팅 경로, Terraform console 렌더 | GH394-INT008 방식 | 부팅 map 경로와 workflow 경로 비교, gzip 측정 | 두 경로 모두 app 게시가 루프백 하나다. 렌더 gzip 16 KiB 이하 | `@TempDir` |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-006 | TLS 미적용 호스트 rollback | GH394-INT011 fixture | `rollback=true` 배포 | 기존 기대값 그대로(`runtime tls SKIPPED`, TLS 파일 미생성, SSM 0회). TLS override가 없으므로 기본 compose 게시가 남는다. 이 동작은 2단계에서 바꾸지 않는다(H-9 범위, 2단계 이후 SG에 8080 규칙이 없다) | `@TempDir` |

기존 `PushSecretDeploymentIntegrationTest`의 INT001~INT013, GH-390, GH394 시나리오는 삭제·skip하지 않는다.
2단계 구현 뒤 1단계 게시 기대값(`host_ip None`)을 단정하는 기존 단정(GH394-INT001, INT003)은 실패한다.
이 두 곳은 기대값을 루프백으로 바꾸고, 단정 개수는 줄이지 않는다.

구현 뒤 실측(2026-12-23 인프라 실행 에이전트): 테스트 sandbox의 PyYAML `safe_load`가 `compose.tls.yaml`의 `!override` 태그를 읽지 못해 GH394-INT001·INT005·INT008도 `ConstructorError`로 실패한다. 테스트 loader에 `!override` 태그를 받는 constructor를 더해 복구한다. 태그를 버리고 읽는 방식으로 우회하지 않는다. 게시 범위 판단은 실제 Compose `config`(effective 설정)를 기준으로 한다.

## 7. Terraform scenarios

소유 파일: `infra/modules/app-server/tests/ingress.tftest.hcl`(신규). 인프라 실행 에이전트가 production과 함께 작성한다.

| Scenario ID | Given | When | Then | Priority |
| --- | --- | --- | --- | --- |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-TF-001 | mock provider, 모듈 기본 입력 | `command = plan` | `aws_vpc_security_group_ingress_rule.https`가 443/tcp, 기존 CIDR 입력을 그대로 쓴다 | P0 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-TF-002 | 모듈 소스 | 정적 검사(보고서에 명령과 결과 기록) | `aws_vpc_security_group_ingress_rule` 리소스가 `https` 하나뿐이고 `app_port`를 포트로 쓰는 인바운드 규칙이 없다 | P0 |

삭제된 리소스는 `tftest`에서 참조할 수 없으므로 TF-002는 정적 검사로 둔다. 실제 삭제 1건은 사람이 실행하는 Plan으로 확인한다.
기존 `antivirus.tftest.hcl`, `antivirus-access.tftest.hcl`은 그대로 통과해야 한다.

## 8. Cross-cutting scenarios

### Database and transactions

- runtime 시나리오는 db 서비스 정의 불변만 확인한다(INT-001). 실제 DB는 쓰지 않는다.

### Concurrency and idempotency

- 같은 입력으로 정상 배포를 두 번 하면 `compose.tls.yaml` 내용이 같다(INT-001 확장). runtime은 배포마다 app을 `--force-recreate`하므로 app 재생성 여부는 단정하지 않는다(2026-12-23 실측으로 정정).

### External APIs

- SSM, docker, curl은 기존 double을 쓴다. 실제 AWS·Let's Encrypt·네트워크에는 연결하지 않는다.

### Failure recovery and reconciliation

- INT-003(rollback), INT-004(TLS 실패)가 맡는다. 1단계 형식 파일이 남은 호스트(INT-002, INT-003 b)를 따로 본다.

## 9. Test data and isolation

- 1단계와 같은 합성 도메인(`example.test` 하위)과 문서용 주소만 쓴다. 실제 도메인·IP는 쓰지 않는다.
- 1단계 형식 `compose.tls.yaml` fixture는 1단계 runtime(`origin/main` `29872678`)의 `tls_files` 출력과 같은 내용으로 만든다.
  사본을 하드코딩하면 출처 커밋을 주석에 적는다.
- 기존 가짜 docker/aws/curl, `AWS_CONFIG_FILE`·`AWS_SHARED_CREDENTIALS_FILE` 격리를 유지한다.
- 시나리오별 JUnit `@TempDir`를 쓰고 자식 프로세스를 종료한다.

### 실행 의존성과 시간 한도

- 단위: Java 21/JUnit 5, Python 3 표준 라이브러리.
- runtime 통합: Python 3/PyYAML, Terraform console(backend 없음), 실제 Compose `config`. 로컬 Compose는 v5.3.1이다
  (`!override`는 v2.24.4 이상 필요). 도구가 없으면 skip하지 않고 실패한다.
- 전체 `pr-ready --project-tests`: 로컬 Docker daemon(Testcontainers). 2026-12-23 현재 켜져 있다.
- 기존 unit child 90초, integration child 180초 한도를 유지한다. 한도를 늘리거나 재시도로 실패를 숨기지 않는다.

## 10. Execution contracts

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 0 | 오케스트레이터 | 이 계획, `TASK.md` | 전체 | 사람 승인 |
| 1 | 인프라 실행 에이전트 | `infra/modules/app-server/{main,variables}.tf`, `infra/modules/app-server/user_data.sh.tftpl`, `infra/modules/app-server/tests/ingress.tftest.hcl`(신규), `infra/environments/dev/test-server/{main,variables}.tf`·`terraform.tfvars.example`(`allowed_ingress_cidr` 삭제), `src/main/resources/application-dev.yml`, `docs/product/AUTH_DESIGN.md`, `infra/environments/dev/test-server/README.md`, `docs/reports/infrastructure/gh-424-D-7-stage2-build.md` | TF-001~002 | fmt, init, validate, `terraform test`, TFLint, Checkov |
| 2 | 단위 실행 에이전트 U | `src/test/java/com/dnd/qello/config/OperatorSessionDefaultsTest.java`, `src/test/java/com/dnd/qello/infrastructure/PushSecretEncodingTest.java` | UNIT-001~002 | 표적 단위 실행 |
| 3 | 통합 실행 에이전트 I | `src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java` | INT-001~006 | 표적 통합 실행 |
| 4 | 독립 검증 에이전트 | 읽기 전용, 별도 보고서 | 전체 | 실제 diff·실행 결과·미실행 항목 대조, mutation 재현 |

실행 전에 `.agents/skills/harness-test-run/SKILL.md`와 보고 계약을 읽는다.

- 실행자의 소유 파일은 겹치지 않는다. 테스트 실행자는 runtime·설정·Terraform을 고쳐 테스트를 통과시키지 않는다.
  고칠 일이 생기면 실패 증거와 함께 오케스트레이터에 돌려보낸다.
- 기존 테스트 헤더의 `Created at`과 이전 source scenario 이력은 보존하고 새 source scenario 줄만 더한다.
- 새 메서드에는 `@DisplayName`을 붙인다.

승인 후 실행 명령:

```bash
./gradlew test --tests com.dnd.qello.config.OperatorSessionDefaultsTest --tests com.dnd.qello.infrastructure.PushSecretEncodingTest --rerun
./gradlew integrationTest --tests com.dnd.qello.infrastructure.PushSecretDeploymentIntegrationTest --rerun
(cd infra/modules/app-server && terraform init -backend=false && terraform test)
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

회귀 감지력(mutation)은 격리 사본에서 확인하고 production 바이트를 복원한다.

- `!override` 제거 → INT-001 실패
- 루프백 주소를 `0.0.0.0`으로 변경 → INT-001·004 실패
- `verify_tls`의 app 게시 검사 제거 → UNIT-002 실패
- dev 쿠키 `secure`를 `false`로 되돌림 → UNIT-001 실패

보고 경로: `docs/reports/tests/gh-424-TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080.md`(실행 단계에서 만든다).

## 11. Completion criteria

- [x] 사람이 이 계획과 테스트 작성·실행을 승인함
- [ ] UNIT-001~002, INT-001~006, TF-001~002 구현 또는 실행
- [ ] 기존 테스트를 삭제·skip·약화하지 않음. 1단계 게시 기대값 두 곳만 루프백으로 바꿈
- [ ] 모든 새 테스트 메서드에 `@DisplayName`, 헤더 timestamp와 source scenario 확인
- [ ] 단위·통합·Terraform 테스트 통과
- [ ] mutation 4건 증거
- [ ] 잠재 문제 분석(앱, 인프라, 동시성, 외부 API, 장애 복구)
- [ ] 테스트 보고서 생성

## 12. Human approval

- Reviewer: Byuntil
- Decision: 계획 승인(세션 대화에서 "테스트 계획 승인"). 테스트 작성·실행 허용
- Approved at: `2026-12-23T00:54:31+09:00`
