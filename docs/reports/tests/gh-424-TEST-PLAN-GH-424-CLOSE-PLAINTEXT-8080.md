# Test Report: TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080

> Created at: `2026-12-23T01:24:26+09:00`
> GitHub Issue: `#424`
> Branch: `infra/gh-424-close-plaintext-8080`
> Commit: `29872678` (기준 커밋. 인프라 실행 에이전트의 production 변경과 이 보고서의 테스트 변경은 커밋 전 작업 트리에 있다)

## 1. Executive summary

- Result: `PASS`
- Tested scope: 계획 §5·§6의 UNIT-001~002, INT-001~006. dev 쿠키 `Secure`, runtime `verify_tls`의 app 게시 검사,
  정상 배포·1단계 호스트 갱신·rollback·TLS 실패·부팅 경로·TLS 미적용 호스트 rollback의 app 게시 범위.
  계획 §10의 mutation 4건(변형 포함 6회)을 격리 사본에서 확인했다.
- Unverified scope: TF-001~002(인프라 실행 에이전트 소유, 이 실행자는 실행하지 않음. `gh-424-D-7-stage2-build.md` 참조).
  실제 SG 삭제·호스트 게시 포트·브라우저 `Secure` 쿠키 저장(계획 §2 Excluded, apply 뒤 사람 확인).
  호스트 고정 Compose v2.29.7에서의 `!override` 해석(로컬은 v5.3.1로 실행).
- Release recommendation: 테스트 관점에서 병합 가능. apply·배포 뒤 D-7 §10 확인 6·7과 HTTPS 로그인 확인이 필요하다.

## 2. Environment

| Item | Version / safe description |
| --- | --- |
| Java | Gradle toolchain Java 21 (호스트 JDK 25) |
| Spring Boot | 3.5.16 |
| Database | runtime 시나리오는 DB를 쓰지 않음(db 서비스 정의 불변만 확인). 전체 통합 실행은 로컬 Docker Testcontainers |
| Test runner | JUnit 5, Gradle 8.14.3 |
| Python / PyYAML | Python 3.14, PyYAML 6.0.3 (runtime sandbox) |
| Compose | 로컬 Docker Compose v5.3.1 (실제 `config` 해석), Docker 29.6.2 |
| Terraform | v1.17.3 (`terraform console` 부팅 렌더, backend 없음) |

## 3. Execution results

| Command / suite | Result | Tests | Duration | Evidence |
| --- | --- | --- | --- | --- |
| `./gradlew test --tests ...OperatorSessionDefaultsTest --tests ...PushSecretEncodingTest --rerun` | PASS | 3 + 20, 실패 0 | 약 1초 | JUnit XML |
| `./gradlew integrationTest --tests ...PushSecretDeploymentIntegrationTest --rerun` (변경 전 기준선) | FAIL(예상) | 28, 실패 4 | 3분 5초 | GH394-INT001·005·008 `ConstructorError`, GH394-INT003 `host_ip` 단정 |
| 같은 명령 (변경 후) | PASS | 31, 실패 0, skip 0 | 3분 19초 | JUnit XML |
| `./harness test-run --id TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080` (전체 `./gradlew test` + `./gradlew integrationTest`) | PASS | Unit 2066 / Integration 1146, 실패 0, skip 0 | 40초 / 6분 12초 | Gradle 출력, JUnit XML 합계 |
| `./harness check` | PASS | - | - | `Harness checks passed.` |
| `npm run hooks:validate` | PASS | - | - | `Husky validation passed.` |
| `git diff --check` | PASS | - | - | 출력 없음 |
| `./harness pr-ready --project-tests` (1차) | FAIL | - | 11초 | `:spotlessJavaCheck` 실패, 이 실행자의 테스트 주석 줄 길이(§5) |
| `./harness pr-ready --project-tests` (주석 수정 뒤) | PASS | Gradle `check` 전체 | 1초 미만 | `Local PR readiness checks passed.` `:test`·`:integrationTest`는 UP-TO-DATE로, 주석만 바뀌어 바이트코드가 같아 위 `test-run` 전체 실행 결과를 재사용했다 |
| 주석 수정 뒤 표적 단위 재실행 (`--rerun`) | PASS | 3 + 20, 실패 0 | 1초 | 새 JUnit XML. runtime·dev 설정 sha256은 전체 실행 시점과 같음(§5) |

기준선 실패 4건은 계획 §6 "구현 뒤 실측"과 같다. 재시도·timeout 변경 없이 기존 child 한도(unit 90초, integration 180초)를 유지했다.

## 4. Scenario results

| Scenario ID | Result | Test class / method | Notes |
| --- | --- | --- | --- |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-UNIT-001 | PASS | `OperatorSessionDefaultsTest#devProfileBehindCaddy` (`GH424-UNIT001 (D7 UNIT004)`) | dev `secure` 기대값 `false`→`true`, 주석·`@DisplayName`만 갱신. `native`·anchored `internal-proxies` 단정과 UNIT-005·006은 그대로 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-UNIT-002 | PASS | `PushSecretEncodingTest#verifyTlsRequiresLoopbackAppPublish` (`GH424-UNIT002`) | 실제 runtime에서 추출한 `verify_tls`에 (a)~(f) 6개 변형. (a)만 통과, 나머지 `ValueError`(인자 없음), 오류·출력에 도메인 marker 없음 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-001 | PASS | `PushSecretDeploymentIntegrationTest#loopbackPublishOnNormalDeployment` (`GH424-INT001`), `#tlsNormalDeploymentArtifactsAndEffectiveConfig` (`GH394-INT001`) | effective 게시가 정확히 `{app 8080/tcp 127.0.0.1, caddy 443/tcp host_ip 없음}`, app 포트 1개, 80·2019·udp 없음, health 호출 전부 `http://localhost:8080/actuator/health`, 재배포 시 `compose.tls.yaml` 바이트 동일. base compose 단독 게시는 전체 주소로 남아 루프백이 override 대체로만 생김을 확인 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-002 | PASS | `#stageOneHostUpgradesToLoopback` (`GH424-INT002`) | 1단계 형식 파일 호스트(fixture가 전체 주소 게시임을 먼저 단정) → 일반 배포 뒤 `compose.tls.yaml`이 2단계 형식, `tls.env`·Caddyfile 바이트 유지, `up --force-recreate app`, 루프백 하나, `pending.json` 없음 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-003 | PASS | (a) `#rollbackKeepsTlsWithoutSsm` (`GH394-INT005`), (b) `#stageOneHostRollbackPublishesLoopback` (`GH424-INT003`) | (a) SSM 0회, TLS 파일·Caddy 유지, app image만 이전 값, 루프백 하나. (b) 1단계 파일 호스트 rollback이 SSM 없이 성공하고 루프백 하나로 수렴. 계획의 "publish 전 실패" 분기는 runtime이 rollback마다 TLS 파일을 재생성하므로 발생하지 않는다 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-004 | PASS | `#tlsFailureKeepsCommittedAppAndUnlocksNextDeploy` (`GH394-INT003`) | 1단계 기대값 `(8080, "8080", None)` → `(8080, "8080", "127.0.0.1")`. 두 번째 실패 배포 뒤에도 루프백 하나 단정 추가. `tls FAILED`, `pending.json` 없음, 다음 배포 진행 유지 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-005 | PASS | `#bootAndWorkflowConvergeOnTls` (`GH394-INT008`) | 부팅 map·workflow 두 경로 모두 app 게시 루프백 하나, 렌더 gzip 16 KiB 이하 단정 유지 |
| TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-INT-006 | PASS | `#rollbackOnHostWithoutTlsSkipsTls` (`GH394-INT011`) | 기존 기대값 그대로. TLS override가 없어 base 게시(`host_ip` 없음)가 남는다는 현재 동작(H-9)을 단정으로 기록 |

### 테스트 변경 요약

- `!override` 처리: sandbox에 `ComposeLoader`(SafeLoader 파생)와 `!override` constructor를 더했다. 태그가 붙은 목록은
  `ComposeOverride`로 남고, `assert_tls_deployment`가 app `ports`가 `ComposeOverride`이며 값이
  `["127.0.0.1:8080:8080/tcp"]`인지 단정한다. 태그를 버리거나 무시하지 않는다. 시퀀스 외 노드의 태그는 거부한다.
- 1단계 형식 fixture `write_stage1_tls`: 1단계 runtime(`origin/main` `29872678`, `tls_files`)의 출력과 같은 내용을
  하드코딩하고 출처 커밋을 주석에 적었다. 실행 전에 `git show 29872678:infra/modules/app-server/user_data.sh.tftpl`의
  `tls_files`를 같은 sandbox 경로로 실행한 결과와 비교해 `tls.env`·`Caddyfile`·`compose.tls.yaml` 세 파일이
  바이트 단위로 같음을 확인했다.
- 기존 단정 변경은 계획이 허용한 두 곳(GH394-INT001 공용 helper의 app 게시 tuple, GH394-INT003의 app 게시 목록)뿐이고
  단정 개수는 줄지 않았다. 나머지는 단정 추가다. 기존 메서드 삭제·skip 없음.
- 헤더: 세 클래스의 `Created at`과 기존 source scenario 줄을 보존하고 GH-424 source scenario 줄만 더했다.
  새 메서드 4개(UNIT 1, INT 3)에 `@DisplayName`을 붙였다. 메서드는 모두 50줄 이하다(`./harness check` 통과).

## 5. Failures and diagnostics

- 1차 통합 실행(변경 후)에서 31건 모두 Python `SyntaxError`로 실패했다. 테스트 파일 편집 스크립트가 Java text block 안의
  `\\n`을 `\n`으로 넣은 테스트 코드 오류였다. 세 곳의 escape를 고친 뒤 31건 통과. production 문제 아님.
- 첫 `./harness pr-ready --project-tests`는 `:spotlessJavaCheck`에서 실패했다. 이 실행자가 `PushSecretEncodingTest`에 쓴
  주석 한 줄이 formatter 줄 길이를 넘었다. 주석을 두 줄로 고친 뒤 `./gradlew spotlessJavaCheck checkstyleTest
  checkstyleIntegrationTest`가 통과했고 `pr-ready`를 다시 실행했다(§3). 테스트 코드 형식 문제이며 production 문제 아님.
- mutation 실행 중 zsh가 변형 키 인자를 단어 분리하지 않아 M1b·M2b 첫 시도가 변형 없이 실행됐다(무효 실행, 결과 폐기).
  인자 전달을 고쳐 재실행한 결과만 아래에 기록한다.

### Mutation evidence (계획 §10)

모든 변형은 `rsync`로 만든 격리 사본(빌드·`.git`·`node_modules` 제외)에서 실행했다. 작업 트리 production 파일은
건드리지 않았고, 사본도 매 변형 뒤 원본으로 되돌렸다. 작업 트리 해시는 실행 전후 같다.

- `user_data.sh.tftpl` sha256 `1b44e3c1b39d7e068683f8a24ea461227ac9b453ab5c8ff8b14ec3e1858b5c3f`
- `application-dev.yml` sha256 `61fc47e224e08e8c55476f45147c09ac6e556a88b832c30287e096d91962dad0`

| ID | 변형 | 실행 | 결과 |
| --- | --- | --- | --- |
| M1 | `"    ports: !override",` → `"    ports:",` | `./gradlew integrationTest --tests ...#loopbackPublishOnNormalDeployment --tests ...#tlsNormalDeploymentArtifactsAndEffectiveConfig --rerun` | 2/2 FAIL. Compose가 포트 목록을 합쳐 runtime `verify_tls`가 거부, `runtime validate FAILED` |
| M1b | M1 + `verify_tls`의 app 게시 검사 제거 | `... --tests ...#loopbackPublishOnNormalDeployment --tests ...#tlsFailureKeepsCommittedAppAndUnlocksNextDeploy --rerun` | 2/2 FAIL. 배포는 성공하지만 테스트가 잡음: INT-001 `ComposeOverride` 단정, INT-004 app 게시 목록 단정 |
| M2a | `127.0.0.1:8080:8080/tcp` → `0.0.0.0:8080:8080/tcp` (runtime 출력만) | INT-001·INT-004 대상 동일 | 2/2 FAIL. `runtime validate FAILED`(INT-004는 기대 단계 `tls`가 아님) |
| M2b | M2a + `verify_tls` 기대 tuple도 `0.0.0.0` | INT-001·INT-004 대상 동일 | 2/2 FAIL. 배포는 성공하지만 INT-001 `ComposeOverride` 값 단정(`['0.0.0.0:8080:8080/tcp']`), INT-004 게시 목록 단정 |
| M3 | `verify_tls`의 `app_ports != [...]` 조건 제거 | `./gradlew test --tests ...PushSecretEncodingTest --rerun` | 20건 중 `GH424-UNIT002`만 FAIL: `accepted invalid case b-loopback-plus-all` |
| M4 | dev `secure: true` → `false` | `./gradlew test --tests ...OperatorSessionDefaultsTest --rerun` | 3건 중 `GH424-UNIT001`만 FAIL |

## 6. Potential issues

### Application code

- dev 쿠키가 `Secure`로 고정됐다. SSH 터널 등으로 평문 경로를 써 운영자 로그인을 하던 절차가 있다면 더는 동작하지 않을 수 있다
  (브라우저의 localhost 취급에 따라 다름). 외부 운영자 경로는 443 하나라는 전제를 운영 문서와 맞춰야 한다.
- Java production 코드 변경은 없다. local 프로필(`secure: false`)과 기본 프로필 단정은 그대로 통과한다.

### Infrastructure and resource limits

- 로컬 테스트는 Compose v5.3.1로 `!override`를 해석했다. 호스트는 부팅 변수로 v2.29.7을 고정한다. `!override`는 v2.24.4 이상에서
  지원되므로 요구 버전은 만족하지만, v2.29.7의 실제 해석은 이 실행에서 검증하지 않았다. runtime `verify_tls`가 effective 설정을
  publish 전에 검사하므로 해석이 다르면 배포가 `validate FAILED`로 멈추고 평문 게시로 성공하지는 않는다(M1 근거).
- override가 app 게시를 `127.0.0.1:8080:8080/tcp`로 고정하고 health check도 `localhost:8080`을 쓴다. 모듈 `app_port`를 8080이 아닌
  값으로 바꾸면 TLS 호스트에서는 무시되고 TLS 미적용 호스트에서만 반영된다. 현재 기본값은 8080이다.
- 루프백 게시는 Docker의 포트 게시 규칙에 기대는 호스트 내부 경계다. 외부 경계는 SG(443만)이다. 호스트 Docker 엔진의 루프백 게시
  처리(같은 서브넷 경로 노출 관련 수정 포함)는 실제 호스트에서 D-7 §10 확인 6·7로 보는 것이 안전하다.

### Database and migrations

- runtime 시나리오는 db 서비스 정의 불변만 확인한다(INT-001). 스키마·마이그레이션 영향 없음.

### Concurrency and idempotency

- 같은 입력의 재배포에서 `compose.tls.yaml` 바이트가 같다(INT-001). 배포마다 app은 `--force-recreate`된다.
- 배포 잠금·잔여 stage 정리 동작은 기존 INT002·INT013으로 회귀 확인했다.

### Transactions and event ordering

- 해당 없음(DB 트랜잭션 없음). 배포 단계 순서(검증 → pull → publish → start → health → backup → tls)는 바뀌지 않았다.

### External APIs

- SSM·ECR·docker·curl은 기존 double만 썼다. 실제 AWS·Let's Encrypt·네트워크 연결 없음.
- INT-002의 app 재생성은 가짜 docker가 기록한 `up --force-recreate app` 호출로 확인했다. 실제 컨테이너 재생성과 Caddy 재생성 여부는
  실제 Compose가 정하므로 단정하지 않았다.

### Failure recovery and reconciliation

- TLS 실패(INT-004)나 Caddy 장애 시 app은 루프백에만 남아 외부 경로가 없어진다. 계획이 의도한 동작이지만, 복구는 Caddy 수리 또는
  revert와 예외 재승인(D-7 §11)이 필요하다. 운영 공지가 필요하다.
- 1단계 형식 파일이 남은 호스트는 일반 배포(INT-002)와 rollback(INT-003 b) 모두 2단계 형식으로 수렴한다.
- TLS 미적용 호스트의 rollback(INT-006)은 base compose의 전체 주소 게시를 그대로 둔다. 2단계 이후 SG에 8080 규칙이 없어 외부에서
  닿지 않지만 방어선은 SG 하나다(H-9 범위, 이번 작업에서 바꾸지 않음).

## 7. Regression and residual risk

- 전체 단위 2066건·통합 1146건이 실패·skip 없이 통과했다. 기존 push·좌표·운영자·TLS·인증 시나리오 회귀 없음.
- 남은 위험: 실제 SG 삭제와 호스트 게시 상태, v2.29.7 Compose 해석, 브라우저 `Secure` 쿠키 저장은 apply·배포 뒤 사람이 확인한다.
- TF-001~002는 이 실행자의 범위가 아니어서 실행하지 않았다. 인프라 실행 에이전트 보고서의 결과를 따로 확인해야 한다.

## 8. Artifacts

- Test plan: `docs/test-plans/gh-424-TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080.md`
- Infra build report: `docs/reports/infrastructure/gh-424-D-7-stage2-build.md`
- CI run: 없음(로컬 실행)
- Related ADR: D-7 `docs/reports/infrastructure/gh-394-D-7.md`
- PR: 미생성

## 9. Reviewer checklist

- [x] 보고서에 `.env` 값이나 비밀정보가 없음 (테스트 fixture는 합성 `example.test` 도메인, 공개 Caddy 이미지 digest, runtime의 Docker 내부 edge 대역 상수만 쓴다)
- [x] 미실행 테스트가 명시됨 (TF-001~002, 실환경 확인)
- [ ] 잠재 문제에 후속 GitHub Issue가 연결됨 (H-9 TLS 미적용 호스트 게시, Compose v2.29.7 실검증은 사람 결정 필요)
- [ ] 실행 결과와 PR 설명이 일치함 (PR 미생성)
