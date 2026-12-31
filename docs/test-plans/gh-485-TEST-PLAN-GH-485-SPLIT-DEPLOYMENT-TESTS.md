# Test Plan: TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS

> Created at: `2026-12-31T18:07:54+09:00`
> GitHub Issue: `#485`
> Status: Approved

## 1. Objective

배포 스크립트 테스트를 다른 통합 테스트와 나란히 돌려도 지금과 같은 테스트가 한 번씩 실행되는지 확인한다.
배포 테스트 안에서는 Python과 Compose를 동시에 몇 개까지 돌려도 기존 시간 제한을 지키는지 잰다.
Harness Policy 전체 시간의 목표는 5회 중앙값 10분 이하다. 테스트가 빠져서 빨라진 결과는 쓰지 않는다.

## 2. Scope

### Included

- `com.dnd.qello.infrastructure`의 `PushSecretDeploymentIntegrationTest`(이하 PushSecret),
  `ApiTlsRotationIntegrationTest`(ApiTls)에 `@Tag("deployment")`를 붙인다.
  작성 시점의 기준 `d74eb8e6`에는 두 클래스만 있다. 열린 PR #483이 먼저 병합되면 기준을 갱신하고
  `DbPasswordRotationIntegrationTest`(DbPassword)까지 세 클래스로 변경 전 결과부터 다시 얻는다.
  #485가 먼저면 #483에서 태그와 입력을 맞추도록 인계한다. 서로 다른 클래스 구성의 결과를 비교하지 않는다.
- `build.gradle`의 태그 분리, `deploymentTest` 입력·메서드 병렬 실행, `check` 의존 관계.
- `.github/workflows/harness-policy.yml`의 두 job과 측정 기록,
  `.github/workflows/ci-benchmark.yml`과 `scripts/experiments/ci-benchmark-compare.py`의 새 task 지원.

### Excluded

- 시나리오·단언 삭제, 시간 제한 완화, 재시도로 실패 숨기기, 변경 경로에 따른 실행 생략.
- `infra/**`, 배포 스크립트, 운영 코드, DB 스키마, Ruleset 변경과 실제 배포·인프라 적용.
  입력 확인에 쓰는 일회용 사본은 8절에서만 다룬다.
- `java-conventions`·`sync-api-docs` 중복 실행 정리, pre-push 검증 축소(#486), 다른 task의 병렬화.

## 3. Source requirements

| Source | Requirement / acceptance criterion |
| --- | --- |
| #485, `TASK.md` | 목록 동일, 중복·추가 건너뜀 0, `check`와 CI 검증 범위 동일, 입력 변경 감지, CI 10회 실패 0, 전체 시간 5회 측정 |
| `build.gradle` | 현재 `integrationTest`는 `performance`만 제외한다. `check`에는 `javaConventionCheck`도 있다. 배포 파일 입력과 JUnit 병렬 설정은 없다. 잘못된 `UP-TO-DATE`는 아직 재현하지 않았다 |
| #399 | macOS에서 CPU 부하 중 INT011·012가 6회 중 3회 실패했다. 당시 INT002 단독 실행은 173~198초로 180초를 넘기도 했다 |
| #483 head `4e7477cf` | DbPassword가 PushSecret의 `SANDBOX`와 `runPython`을 쓰고 한 메서드는 실제 PostGIS를 띄운다. 병합본에서 다시 확인한다 |
| 통합 테스트 지침·테스트 정책 | 기존 `@DisplayName`과 원본 시나리오·생성 시각 보존, 사람 승인 뒤 작성·실행, 보고서 별도 작성 |

기존 CI 측정 기록(전달받은 run·artifact 기준, 이번 계획에서 재실행하지 않음):

| run | Gradle 전체 | `test` | `integrationTest` | PushSecret 49건 | 좌표 키 조회 INT002 | ApiTls | DbPassword |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 52931159122 (#483) | 16분 20초 | 71초 | 14분 19초 | 499초 | 49초 | 1.4초 | 77초 |
| 52530000170 | 22분 14초 | 93초 | 19분 34초 | 750초 | 75초 | 1.9초 | 없음 |

두 run은 구성도 다르고 같은 클래스의 시간도 크게 다르다. 병목을 찾는 근거로만 쓰고 개선율이나 목표 달성의 기준으로 쓰지 않는다.

## 4. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| 태그 누락·중복 또는 지난 XML 혼입 | 검증 누락을 성공으로 오판 | 중간 | P0 | 회차별 원본 XML의 식별자별 횟수와 소속 task |
| 입력 누락 | 배포 파일만 바꿔도 이전 성공을 재사용 | 미확인 | P0 | 파일별 변경 사유와 연속 실행 결과 |
| CPU 경합·자식 프로세스 회수 지연 | 정상 배포 코드가 시간 초과로 실패 | 높음(#399) | P0 | 제한별 실패 위치, 최장 메서드 시간, 가상 시각, CI 10회 |
| 공용 Docker 설정 변경·프로세스 잔류 | 다른 메서드나 다음 실행 오염 | 미확인 | P0 | 실행 전후 설정 변경 여부와 잔여 자원 수 |
| job 준비 누락·artifact 이름 충돌 | CI에서만 실패하거나 측정 증거 유실 | 중간 | P0 | 두 job의 도구 확인·XML·profile |
| 러너·캐시 편차, 다른 job이 더 오래 걸림 | task 단축을 전체 단축으로 오판 | 높음 | P1 | 전체 시간 5개와 매회 마지막으로 끝난 job |

## 5. Unit scenarios

`src/test`의 JUnit 테스트는 추가하지 않는다. 기존 `test` 전체는 INT-002에 포함한다.
비교 스크립트의 `--self-test`에서 임시 artifact로 다음을 확인한다.

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-UNIT-001 | 양쪽에 배포 전용 XML·profile·meta, 기존 `test`·`check` fixture | 각각 읽고 비교한다 | `:deploymentTest` 건수와 초 단위 중앙값이 입력과 맞고 전용 실행에 통합 JVM 통계가 나오지 않는다. 기존 비교도 통과한다 | P0 | 측정 담당 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-UNIT-002 | 한쪽 `check`에서만 배포 클래스를 이동한 사본, 한 회차에만 누락·실패·건너뜀을 각각 넣은 사본 | task별 차이와 전체 목록을 대조한다 | 이동은 task 차이로 보이되 전체는 같다. 같은 쪽 회차 불일치와 실패는 성공 판정하지 않는다. 중복은 INT-002로 별도 검출한다 | P0 | 측정 담당 |

## 6. Integration scenarios

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-001 | Gradle 실행 그래프 | 같은 통합 source set·classpath | `./gradlew check --dry-run`과 9절 두 CI 명령의 `--dry-run`을 비교한다 | `check`에 `test`, `integrationTest`, `deploymentTest`, 기존 컨벤션 검사가 있고 `performanceTest`는 없다. 두 job의 검증 task 합이 같다 | 없음 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-002 | 테스트 목록 | 같은 기준의 변경 전·후 별도 사본 | 각 사본에서 `./gradlew check --rerun-tasks --no-build-cache` 실행 후 7절대로 XML을 비교한다 | 목록 동일, 중복·추가 건너뜀·실패·오류 0. 배포 대상은 `deploymentTest`에만 있다 | 회차별 증거 분리 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-003 | Gradle 입력 | 8절의 일회용 사본 | 입력 5개를 한 번에 하나씩 바꾸고 같은 명령을 반복한다 | 변경 직후 실행, 무변경 시 `UP-TO-DATE`. 입력별 변경 사유가 맞는다 | 사본만 폐기 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-004 | 메서드 격리 | 순차 기준과 병렬 후보 | 배포 전체를 실행하고 메서드 시작·종료, 자식 프로세스와 작업 경로를 비교한다 | 실제 메서드 중첩 확인, 다른 task에 병렬 설정 없음, 공유 경로 쓰기·포트 충돌·잔류 0 | 7절 정리 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-005 | #399 회귀·동시 실행 수 | 동시 실행 수만 다른 SHA | 로컬에서 1·2·4 각각 전체 3회와 별도 부하 시험, CI에서 2와 4 각각 10회 | 기존 제한과 가상 시각 단언 유지. 안정적인 후보 중 CI 결과로 선택한다 | 부하 종료 후 측정 분리 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-006 | Harness Policy | 동일 SHA의 독립 러너 두 대 | 두 job을 병렬 실행하고 XML·profile과 실패 시 업로드 조건을 확인한다 | INT-001·002와 범위 동일, 두 기록이 덮어쓰이지 않고 어느 한쪽 실패도 workflow에 드러난다 | 회차별 artifact 보존 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-007 | CI Benchmark | 순차 1과 INT-005에서 선택한 후보 | `deploymentTest`를 양쪽 각각 10회 비교한다 | task별 XML·시간·건수·메타데이터가 비교 출력과 맞고 순차 대비 효과를 확인할 수 있다 | 측정별 디렉터리 분리 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-008 | 병렬 안정성 | 최종 설정과 SHA 고정 | CI에서 `deploymentTest` 전체를 캐시 재사용 없이 10회 실행한다 | 10회 모두 목록 동일, 실패·오류·시간 초과·추가 건너뜀 0 | 실패 기록도 보존 |
| TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS-INT-009 | 전체 소요 시간 | 최종 SHA·동일 이벤트 | Harness Policy 전체를 5회 완료한다 | 전체 시간 중앙값 600초 이하가 목표. run ID 5개와 편차 기록 | 없음 |

INT-001~008은 P0, INT-009는 P1이다. P1도 횟수를 줄이지 않는다.

INT-002에서는 `build/test-results/<task>/*.xml`의 모든 `testcase`에서 `classname#name`을 뽑는다.
변경 전 `test` + `integrationTest`, 변경 후 여기에 `deploymentTest`를 더한 목록을 **집합으로 만들기 전에** 횟수로 센다.
각 식별자가 정확히 한 번인지, 두 목록의 양방향 차이가 비었는지, 기존 `test` 소속이 그대로인지 확인한다.
건너뛴 식별자도 따로 비교해 총수가 같아도 새로 건너뛴 항목이 있으면 실패다. XML 누락과 빈 배포 결과도 실패다.
JVM마다 바뀌는 객체 식별자만 기존 `normalize_name` 규칙으로 양쪽에 똑같이 처리하고 원본과 정규화 충돌을 확인한다.
현재 `read_junit`은 이름을 집합에 넣으므로 비교 스크립트의 종료 코드만으로 중복 0을 판정하지 않는다.
컨벤션 전용 task와 `sync-api-docs`의 별도 실행은 이 합계에 넣지 않는다.

## 7. Cross-cutting scenarios

### Database and transactions

PushSecret과 ApiTls는 Spring이나 DB를 쓰지 않는다. 기존 통합 테스트의 DB 초기화와 트랜잭션 순서는 바꾸지 않는다.
#483의 `dbRotationAuthenticatesAgainstPinnedPostgis`는 UUID가 붙은 Compose 프로젝트, 내부망과 전용 볼륨을 쓰고
호스트 포트를 열지 않는다. 고정된 자격 증명 시험 경로는 그 컨테이너 안에 있다. 기존 세션과 데이터 보존,
교체·복구 전후 인증 단언을 그대로 확인한다. 운영 DB에는 연결하지 않는다.

### Concurrency and idempotency

- PushSecret의 `@TempDir`는 인스턴스 필드다. `Sandbox`별로 실행 파일, 잠금, 상태, 로그를 만들고
  호스트의 고정 경로를 그 아래로 바꾼다. 같은 이름의 잠금도 메서드끼리 공유하지 않는다. 실제 포트 바인딩은 없다.
  `ProcessBuilder`는 환경을 비우고 `PATH`, 사용자 홈, 선택한 경우 `QELLO_TEST_COMPOSE`만 넘긴다.
  안쪽 명령의 `HOME`은 sandbox지만 기본 Compose 명령의 `--config`는 바깥 홈의 `~/.docker`다.
  전용 시험 계정에서 설정 파일 변경 여부만 비교한다. CLI가 동시에 써도 안전하다는 점은 아직 확인하지 못했다.
- ApiTls는 `python3 -I -B`에 `PATH`와 임시 `HOME`만 준다. 인증서·잠금·심볼릭 링크는 임시 경로에 있고
  Docker 조회와 재적용은 대역이다. Python 모듈 교체는 자식 프로세스 안에서만 일어난다.
- 현재 두 클래스에서 공유 상태 때문에 반드시 순차로 돌릴 메서드는 찾지 못했다. #483이 포함되면 실제 daemon을 쓰는
  `dbRotationAuthenticatesAgainstPinnedPostgis`는 우선 다른 메서드와 겹치지 않게 둔다(보수적 제안).
  메서드 안의 배포→실패→복구 순서와 반복문은 나누지 않는다.
- `deploymentTest`에서만 JVM 1개, 클래스는 순차, 메서드는 JUnit 고정 동시 실행 수 **1(기준), 2, 4**를 비교한다.
  풀 상한도 맞추고 실행 구간으로 실제 동시 수를 확인한다. 로컬에서는 같은 장비에서 후보 순서를 회차마다 바꿔
  `./gradlew deploymentTest --rerun --no-build-cache --profile`로 각각 전체를 3회 실행한다.
  로컬 3회는 안정성 확인용이다. PushSecret이 499초와 750초로 달랐던 만큼 3회로 5% 차이를 판정하지 않는다.
  동시 실행 수는 9절 INT-005의 CI 비교로 정한다.

| 시간 제한 | 확인할 경계 |
| --- | --- |
| 10초 | Compose 버전 확인 |
| 20초 | 실제 Compose `config`, sandbox에서 실행하는 `terraform console` |
| 45초 | 호스트 Python 실행 |
| 60초 | 배포 workflow의 Bash 실행 |
| 180초 | PushSecret `runPython` 전체. 가장 긴 `coordinateKeyParameterLookupFailures`를 별도 기록 |
| 그 밖의 제한 | ApiTls의 OpenSSL 15초·Python 90초, #483의 Compose 기동 대기 90초·외부 호출 110초 등 |

#399에서는 subprocess가 자식을 기다리는 동안 전역 `sleep` 대체가 가상 시각까지 밀었다. 현재 workflow fixture는
`subprocess`를 먼저 불러오고 workflow용 `time` 모듈만 바꾼다. 실측과 별개로 macOS에서 코어 수만큼 통제된 CPU 부하를 주고
`transientInvocationFailuresThenSuccess`와 `unknownInvocationHasBoundedDeadline`을 후보마다 각각 6회 반복한다.
조회 시각 `[0, 5, 15, 35, 65, 95]`, 전송 1회, 폴링용 0.05초 sleep 혼입 0을 확인한다.
당시 INT002의 반복 배포 비용과 현재 좌표 키 조회 메서드의 시간을 혼동하지 않는다. 시나리오가 의도한 모의 timeout과
실제 프로세스 제한 초과는 구분한다. 부하 시험 시간은 후보 성능 표본에 섞지 않는다.

### External APIs

PushSecret은 AWS·curl과 Docker의 배포 효과를 대역으로 막되 Compose의 설정 해석과 Terraform 템플릿 렌더링은 실제로 한다.
ApiTls는 OpenSSL로 임시 인증서를 만든다. 실제 AWS 인증, 원격 배포, 외부 서비스 호출은 필요 없다.

### Failure recovery and reconciliation

- Java의 `finally`는 자손과 부모에 `destroyForcibly`를 호출한다. 종료 완료까지 보장한다고 가정하지 않는다.
  정상 종료와 격리된 실패·중단 후 해당 실행의 Python·Bash·Compose·Terraform·OpenSSL 프로세스와 임시 파일이 남는지 본다.
  DbPassword의 `finally`는 `down -v --remove-orphans`를 실행하지만 Python 강제 종료 때는 생략될 수 있다.
  해당 시험 프로젝트의 컨테이너·네트워크·볼륨만 확인하고 소유권이 불명확하면 정리하지 않고 보고한다.
- 실제 제한 초과가 나면 해당 후보를 탈락시키고 같은 입력의 순차 결과와 최초 실패 경계를 비교한다.
  순차에서도 실패하면 원인부터 조사한다. 병렬 경합으로 확인되면 제한을 늘리지 않고 11절 D2로 전환한다.
  실패한 회차는 재시도 성공으로 대체하지 않는다. 복구할 때는 태그·task·job을 함께 원래의 `check` 경로로 되돌리고
  INT-001·002로 누락이 없는지 확인한다.

## 8. Test data and isolation

기존 합성 fixture만 쓴다. 시간·UUID·잠금·DB와 대역의 격리는 7절을 따른다. 임시 인증서, 환경 파일, Docker 설정,
자격 증명, 실제 주소는 보고서나 artifact에 넣지 않는다.

| 저장소 입력 | 읽는 곳 |
| --- | --- |
| `infra/modules/app-server/user_data.sh.tftpl` | PushSecret의 runtime·Compose 추출과 `templatefile` 렌더링 |
| `.github/workflows/deploy-test-server.yml` | PushSecret의 배포 단계 추출 |
| `infra/environments/dev/test-server/main.tf` | `terraformParameterWiringAndOtpProtection`의 루트 연결 확인 |
| `infra/modules/app-server/main.tf` | 같은 메서드의 모듈 확인 |
| `infra/modules/app-server/api_tls_rotate.py` | ApiTls의 모듈 로딩 |

#483의 공용 sandbox도 같은 템플릿과 workflow를 읽는다. 병합 뒤 파일 읽기를 다시 대조한다.
Gradle 입력에는 위 파일이 모두 들어가야 한다. `infra/**`를 넓게 잡을 때는 로컬 상태·캐시·민감 파일을 수집하지 않는다.

INT-003은 원 작업 트리 밖의 독립 사본에서 파일별로 다음 명령을 첫 실행부터 마지막 실행까지 유지한다.

| 변경할 입력 | 고정 명령 |
| --- | --- |
| `user_data.sh.tftpl` | `./gradlew deploymentTest --info --no-build-cache` (필터 없이 전체 실행) |
| 나머지 네 파일 각각 | `./gradlew deploymentTest --tests "*ApiTlsRotationIntegrationTest" --info --no-build-cache` |

Gradle 입력은 task 단위다. 네 파일은 필터를 고정해 입력 변경 감지만 확인하고 전체 테스트 목록은 INT-002에서 검증한다.
각 파일마다 첫 성공 → 그대로 재실행(`UP-TO-DATE`) → 해당 파일 하나만 내용 변경 → 실제 실행·성공 → 그대로 재실행(`UP-TO-DATE`) 순이다.
동작에 영향 없는 공백이나 주석을 쓰고 시각만 바꾸지 않는다. `clean`, 강제 재실행, 출력 삭제 없이 `--info`에서
재실행 사유가 해당 파일인지 확인한다. `FROM-CACHE`, `NO-SOURCE`, `SKIPPED`는 증거가 아니다.
변경한 사본은 커밋하지 않는다.

## 9. Execution contracts

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 1 | 기준 측정 담당 | 저장소 밖 기준 결과 | INT-002 기준 | #483 순서와 기준 SHA 고정, 변경 전 전체 실행 |
| 2A | 빌드 담당 | `build.gradle`, 2절 대상 Java 클래스 | INT-001~004, INT-005 로컬 | 그래프·목록·입력·격리·로컬 안정성 확인 |
| 2B | CI 담당 | `.github/workflows/harness-policy.yml` | INT-006 | 두 job의 명령·준비·업로드 확인 |
| 2C | 측정 담당 | `.github/workflows/ci-benchmark.yml`, `scripts/experiments/ci-benchmark-compare.py` | UNIT-001~002 | `python3 scripts/experiments/ci-benchmark-compare.py --self-test` |
| 3 | 시험 담당 | 원격 측정 기록만 | INT-005 CI, INT-007~009 | D3 승인 후 후보 선택, 순차 비교, 최종 SHA 검증 |
| 4 | 독립 검증 담당 | `docs/reports/tests/`의 이 계획 보고서만 | 전체 | 원본 XML·profile·run ID와 완료 명령 대조 |

사람 승인 후 실행 지침과 보고 계약을 읽는다. 2A~C는 나눠 진행한다. 기준·변경 후 전체 실행과 파일별 입력 확인 등
독립적인 느린 검증은 별도 사본과 러너에서 동시에 한다. 같은 사본의 연속 입력 확인은 순서를 지킨다.
로컬에서 무거운 Gradle 전체 실행은 CPU와 메모리 여유가 있을 때도 최대 2개까지 동시에 돌린다.
시간 측정과 병렬 안정성 시험은 **같은 장비에서** 한 번에 하나만 실행하고 다른 무거운 작업과 겹치지 않는다.
GitHub Actions는 job마다 별도 러너를 쓰므로 한 Benchmark 안의 양쪽 설정과 반복 회차는 동시에 실행한다.

**INT-005 CI.** `ci-benchmark.yml`에 동시 실행 수 입력을 추가하지 않는다. 같은 기준에서 동시 실행 수만 다른
1·2·4의 SHA를 준비하고 D3 승인 후 push한다. `task=deploymentTest`, `base_ref`는 2의 SHA,
`head_ref`는 4의 SHA, `attempts=10`으로 두 후보를 직접 비교한다. 실패·시간 초과·잔류가 있는 후보는 제외한다.
둘 다 안정적이면 4의 중앙값이 더 짧고 단측 p가 0.05 미만일 때 4를, 차이가 뚜렷하지 않으면 2를 권장한다.
안정적인 후보가 없으면 D2를 검토한다. 순차 1과의 비교는 선택 뒤 INT-007에서 한 번만 한다.

**INT-006.** `test`는 `./gradlew check -x deploymentTest --profile`, `deployment-test`는
`./gradlew deploymentTest --profile`을 실행한다. 경로 필터나 두 job 사이의 선후 의존을 두지 않는다.
새 job은 checkout, Temurin 21, Gradle wrapper 실행 권한, Python 3.13, PyYAML 6.0.3,
Terraform 1.17.1(`terraform_wrapper: false`), Bash·OpenSSL과 Docker Compose를 준비한다.
`python3`의 `yaml` import, Terraform·Compose 버전과 실제 설정 해석을 확인한다. #483 포함 시 daemon과 고정 이미지 기동도 확인한다.
취소 외에는 실패해도 두 job이 각자 job 이름과 시도 번호로 구별되는 artifact를 올린다. 기존 `test`·`integrationTest` XML,
GC 로그와 profile을 유지하고 새 job의 `build/test-results/deploymentTest/*.xml`과 profile을 확인한다.

**INT-007.** Benchmark의 선택지와 셸 허용 목록 양쪽에 `deploymentTest`를 넣고 기존 `check`·`test`,
허용하지 않은 입력 거부, 반복 범위 1~20을 유지한다. `check`에도 새 XML을 수집한다. 양쪽 모두 새 task를 지원하는
분리 후 순차 1의 SHA를 `base_ref`, INT-005에서 선택한 SHA를 `head_ref`로 두고 `task=deploymentTest`,
`attempts=10`으로 각각 10회 실행한다. 순차 대비 효과가 없으면 병목과 대안을 보고한다.
두 Benchmark 모두 `python3 scripts/experiments/ci-benchmark-compare.py <측정 디렉터리>`로 각 회차의 side·SHA·task·러너 정보,
XML과 profile을 대조하고 중앙값·범위·차이의 95% 구간·단측 p를 기록한다. 이전 `check`에 없는 task 시간은 0초로 치지 않는다.

**INT-008.** INT-007의 `head_ref`에서 실제 측정한 SHA가 최종 SHA와 일치할 때만 해당 10회를 안정성 증거로 함께 쓴다.
동시 실행 수가 같아도 SHA가 다르면 최종 SHA에서 `deploymentTest` 전체를 CI로 새로 10회 실행한다.
회차가 빠지거나 취소되면 미완료다. 실제 실패는 남기고 수정한 SHA에서 다시 10회를 채운다.

**INT-009.** 같은 ref의 앞 run이 취소되지 않게 하나가 끝난 뒤 다음 run을 시작한다. 동일 이벤트로 5회 잰다.
수동 실행이면 PR 전용 `sync-api-docs`가 빠진다는 차이를 명시하고 PR 실행과 섞지 않는다.
workflow 시작부터 마지막 job 종료까지의 경과 시간 5개를 정렬해 세 번째 값을 쓴다. 병렬 job 시간의 합이나
Gradle 시간으로 대신하지 않는다. 대기 시간, 러너 이미지·CPU·메모리, 캐시 적중 여부, 두 job 시간과 가장 늦은 job을
확인 가능한 범위에서 기록한다. 느린 표본도 버리지 않는다. 600초 초과면 목표 미달과 병목을 보고하고 사람에게 판단을 맡긴다.

## 10. Completion criteria

- [ ] UNIT-001~002, INT-001~008 통과. 기존 단위·통합 테스트와 배포 테스트의 목록·횟수·건너뜀 비교 첨부
- [ ] `@DisplayName`, 생성 시각과 원본 시나리오 유지. 비활성화·단언 축소·시간 제한 변경 없음
- [ ] 5개 입력 각각의 재실행과 `UP-TO-DATE` 증거, 두 job의 측정 기록 확인
- [ ] 최종 CI 10회 실패 0건. INT-009의 5회 전체 시간과 중앙값, 목표 달성 여부 및 run ID를 보고서와 PR에 기록
- [ ] `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과
- [ ] `templates/test-report.md`로 실패·미실행·잔여 위험과 복구 절차 기록. Ruleset 재활성화 시 `deployment-test` 필수 검사 추가 필요성을 인계

## 11. Human approval

- Reviewer: 사용자(Byuntil)
- Decision: 승인. D1, D2, D4는 권장안대로 승인했다. D3은 측정 규모만 승인했고 push, PR 생성, workflow 실행은 그 시점에 따로 승인받는다.
- Approved at: 2026-12-31T18:28:40+09:00

결정 내용:

- **D1 병렬 범위와 동시 실행 수.** 7절의 로컬 안정성 확인과 9절의 CI 선택 기준을 적용하고, #483의 실제 PostGIS 메서드는
  우선 겹치지 않게 둘지 결정한다.
- **D2 병렬 경합이 확인될 때의 대안.** 메서드 병렬화를 끄고 PushSecret을 실측 시간에 따라 여러 클래스로 나눠
  별도 job에서 순차 실행하는 안을 권장한다. job별 클래스 목록은 서로 겹치지 않고 합치면 배포 전체여야 한다.
  클래스를 옮기면 `classname#name`이 바뀌므로 그대로는 #485 완료 조건을 만족하지 않는다. 전환 전에 원래 식별자를
  유지할 방법 또는 일대일 대조표를 허용하는 계약 변경을 사람에게 다시 승인받는다. 승인 없이 이름 차이를 지우지 않는다.
  전환 뒤에도 전 시나리오와 10회·5회 측정을 반복한다.
- **D3 후보 SHA push와 원격 측정.** 동시 실행 수 1·2·4의 후보 SHA와 push 대상, 측정 이벤트를 정하고
  후보 push와 실행 비용을 승인한다. Benchmark 두 번(2 대 4, 1 대 선택값)은 각각 양쪽 10회씩 총 40개 측정 job이다.
  INT-007의 선택값 SHA와 최종 SHA가 다르면 최종 검증 10회가 추가된다. Harness Policy는 별도로 5회 실행한다.
  계획 승인만으로 push·PR 생성·workflow 실행을 허용하지 않는다.
- **D4 #483 병합 순서.** #483을 먼저 병합한 뒤 세 클래스로 기준 SHA를 고정하는 안을 권장한다.
  두 클래스로 기준을 측정한 뒤 DbPassword가 추가돼 기준 측정을 다시 하는 일을 피할 수 있다.
