# Test Report: TEST-PLAN-GH-435-LOCATION-USAGE-RECORD

> GitHub Issue: `#435`
> Branch: `feat/gh-435-location-usage-record`
> Base commit: `7cae3f99` · 미커밋 작업 트리에서 실행
> Execution date: `2026-12-23`

## 1. 결과 요약

- 표적 단위 85건과 로컬 PostGIS 통합 67건이 모두 통과했다. 검토한 34개 변경 파일은
  추가 승인된 개발 프로필 부팅 시험을 포함해 계획 §5에 모두 속한다.
- 전체 실행에서 단위 2,093건, 통합 1,173건 및 Java 아키텍처·소스 규칙 시험 26건은
  모두 통과했다. 단일 `pr-ready --project-tests` 실행 자체의 결과는 **FAIL**이다.
  #435 카탈로그 시험의 주석 줄바꿈을 Spotless가 거부했다. 주석 수정 후 개별 재검사
  결과는 아래와 같으며, 전체 명령을 두 번째 실행하지 않았다.
- 개발 서버 실제 기록 조회와 독립 검증은 이 세션에서 실행하지 않았다. 이 보고서는
  법적 충족 여부나 운영 승인 근거가 아니다.

## 2. 실행 환경

| 항목 | 값 |
| --- | --- |
| Java | Temurin 21.0.13.1 |
| 시험 | JUnit 5, Gradle, HTTP MockMvc, 고정 Clock 및 합성 데이터 |
| DB | 로컬 Testcontainers PostgreSQL/PostGIS 이미지 `16-3.5-alpine` |
| 개발 프로필 | 로컬 `dev` 설정 부팅 검증. 외부 OAuth·FCM 호출은 경계에서 차단하고 호출이 없음을 확인 |

## 3. 실행 결과

| 명령 또는 범위 | 결과 | 근거 |
| --- | --- | --- |
| `./gradlew test --tests … --console=plain` | PASS | #435 관련 클래스 9개, 85건, 실패·오류·skip 0 |
| `./gradlew integrationTest --tests … --console=plain` 1차 | FAIL (시험 검증식) | 67건 중 4건에서 같은 wildcard JSON 검증식이 실제 8개 구획을 읽지 못함 |
| 같은 표적 통합 명령 재실행 | PASS | 67건, 실패·오류·skip 0. 실제 API의 구획별 인덱스 경로로 8개 값을 모두 검증하도록 수정 |
| `./gradlew spotlessCheck checkstyleMain --continue --console=plain` 1차 | FAIL (서식) | Checkstyle 작업은 실행됐고, Spotless가 Java 2개 파일의 호출 줄바꿈을 지목 |
| 같은 서식·Checkstyle 명령 재실행 | PASS | 지목된 두 파일만 수동 정리. `spotlessApply` 미실행 |
| `./harness check` | PASS | JUnit 정책 및 저장소 하네스 자가 검증 통과 |
| `npm run hooks:validate` | PASS | Husky 검증 통과 |
| `git diff --check` | PASS | 추적 변경에 공백 오류 없음. 새 파일의 후행 공백도 별도 확인 |
| `./harness pr-ready --project-tests` | FAIL | 1회 실행, 종료 1. `test` 2,093건, `integrationTest` 1,173건, Java 아키텍처 23건·소스 규칙 3건 모두 실패·오류·skip 0. 이후 `spotlessJavaCheck` 실패, Gradle 6분 49초 |
| `./gradlew spotlessCheck checkstyleMain --continue --console=plain` (원인 재현) | FAIL | `FlywayMigrationIntegrationTest.java`의 V34 설명 주석 한 줄. 길이 정리 중 만든 #435 서식 문제로, 시험이나 환경 오류가 아님 |
| 같은 서식·Checkstyle 명령 (최종 주석 수정 후) | PASS | 724ms, 종료 0. Spotless 통과, Checkstyle `UP-TO-DATE`. 카탈로그 시험 실행문은 바뀌지 않았고 해당 보조 메서드는 선언·괄호 포함 50줄 |
| 개발 서버에서 실제 원장 조회 | BLOCKED | 지시서에서 접근을 금지하며, 배포 후 담당자의 조회·캡처로 남김 |

표적 단위 시험: `DirectionPresenceServiceTest`, `DirectionPostApplicationServiceTest`,
`DirectionPostSubmissionServiceTest`, `DirectionMatchingWorkerTest`, `CoordinateCalculationTest`,
`LocationUsageRecordTest`, `LocationUsagePurgeSweepWorkerTest`, `FlywayMigrationContractTest`,
`WorkerSchedulingConfigurationTest`.

표적 통합 시험: `LocationUsageRecordIntegrationTest`(게이트 OFF 중첩 시험 포함),
`LocationUsagePurgeIntegrationTest`, `FlywayMigrationIntegrationTest`, `AccountPersistenceIntegrationTest`,
`NotificationPreferenceMigrationIntegrationTest`, `CoordinatePurgeMigrationIntegrationTest`,
`CoreWorkerSchedulingIntegrationTest`, `CoreWorkerSchedulingLocalProfileIntegrationTest`,
`DevProfileBootIntegrationTest`.

## 4. 승인 시나리오 결과

| ID | 결과 | 확인 사항 |
| --- | --- | --- |
| UNIT-001 | PASS | 네 연산의 대상·구분·서버 시각, 공통 취득경로·제공서비스, NULL 제공받는 자 |
| UNIT-002 | PASS | 월말·윤일의 186일 경계, 회차 고정 cutoff, 배치 상한과 중간 실패 |
| INT-001 | PASS | 동일·과거·동시 관측도 성공마다 1행, 최신 좌표만 유지. 인증·동의·게이트·계정 상태·좌표·시각 거절은 0행 |
| INT-002 | PASS | 빈 집합과 여러 구획 집계, 차단·거리 제외, 요청자만 1행 |
| INT-003 | PASS | 신규 발송 1행, 동시 요청·재생·다른 본문 충돌은 중복 기록 없음 |
| INT-004 | PASS | 0명·10명 상한, 슬롯 경합 및 재처리에서 새 수신자와 MATCH 대상의 일치 |
| INT-005 | PASS | 원장 DB 오류에서 HTTP 500·매칭 재시도. 위치, 글·원점·작업, 수신자·슬롯·이벤트 및 부분 원장이 롤백되고 재시도 성공 |
| INT-006 | PASS | 성공·거부·DB 오류의 원장, HTTP, 앱 로그와 예외에 합성 좌표·이름·전화번호·본문 원문 없음 |
| INT-007 | PASS | 탈퇴 완료와 계정 물리 삭제 후 남은 기록, 경계 −1µs만 파기, 좌표 테이블 불변 |
| INT-008 | PASS | 정렬과 회차 상한, 잠금 건너뛰기, 두 파기 실행의 중복 없음, 두 번째 배치 실패 후 첫 커밋 유지와 다음 회차 복구 |
| INT-009 | PASS | 빈 DB V42와 V41→V42의 동일 카탈로그, 재적용 0건, NULL과 비공백 제공받는 자 공존 |
| INT-010 | PASS | 같은 12명 후보로 병행 미리보기·매칭 후 제한 시간 안에 10명만 확정 |

추가 회귀: 발송 원장 무결성 오류가 발생하고 재조회로 기존 멱등 결과를 얻을 수 있는
조건에서도 성공으로 바뀌지 않는다. 개발 프로필 시험은 기존 6개 스케줄의 대상·간격과
신규 원장 파기의 5분 간격을 함께 확인했다. 테스트·로컬 기본 OFF와 개별 파기 OFF도 확인했다.

## 5. 운영·검증 한계

- Flyway V42는 기존 마이그레이션을 수정하지 않는다. 빈 DB 42개 migration, 애플리케이션
  테이블 60개, 카탈로그 CHECK 152개·명시 색인 목록 76개, V24 이후 적용 18개를 통합 검증했다.
  계정 FK는 없고, 현재 앱은 제공받는 자를 NULL로만 기록한다.
- 장애 시 새 원장 행과 업무 쓰기는 같은 트랜잭션에서 롤백한다. 보존 만료 파기는 배치마다
  커밋하며 실패 원인 제거 후 다음 회차가 남은 행을 처리한다. 운영에서 파기만 중지하려면
  `QELLO_LOCATION_USAGE_PURGE_SWEEP_ENABLED`를 끌 수 있다.
- 운영 적체, 실제 디스크/WAL 부하와 개발 서버 증거는 측정하지 않았다. 배포 후 개발 확인은
  승인 계획 §6을 따르고, 외부 API 연동·배포·AWS 변경은 수행하지 않았다.
- `./harness test-run --id TEST-PLAN-GH-435-LOCATION-USAGE-RECORD`는 **BLOCKED**(기존
  보고서를 덮어쓰지 않는 도구이므로 별도 실행하지 않음). 전체 단위·통합 시험은 위
  `pr-ready` 내부 Gradle 작업에서 실행했다.
- 전체 게이트의 최종 녹색 결과는 **BLOCKED**다. 주석 수정 뒤 재검사는 범위를
  Spotless·Checkstyle로 제한했으며, 전체 게이트 재실행은 후속 독립 검증에 남긴다.

## 6. 독립 검토 보완: 원장 INSERT 오류 진단 (2026-12-23)

`AppendFailure`는 원인 체인에서 유효한 `SQLException`의 SQLState를 찾아 메시지에
추가한다. 유효한 코드가 없으면 최초 예외의 클래스 이름만 추가한다. DB 메시지, 제약
이름, 행 값, 원인 예외 자체는 포함하지 않는다. 발송의 멱등 복구 및 롤백 동작도 유지한다.

| 실행 명령 | 결과 | 근거 |
| --- | --- | --- |
| `./gradlew test --tests "*.DirectionPostSubmissionServiceTest.keepsOnlySafeLedgerFailureDiagnostic" --console=plain` (수정 전) | 예상 실패 | 3건 모두 SQLState 또는 클래스 이름이 메시지에 없어 실패 |
| `./gradlew test --tests "*.DirectionPostSubmissionServiceTest" --tests "*.LocationUsageRecordTest" --console=plain` | PASS | 23건, 실패·오류·skip 0. 중첩 SQLState, 코드 누락·형식 오류의 클래스명 대체, DB 원문 및 cause 제외 검증 |
| `./gradlew integrationTest --tests '*.LocationUsageRecordIntegrationTest' --tests '*.LocationUsageRecordIntegrationTest$DisabledGate' --console=plain` | PASS | 11건, 실패·오류·skip 0. INT-005 롤백·재시도 2건, INT-006 원문 비노출, 게이트 OFF 중첩 시험 포함 |
| `./gradlew spotlessCheck checkstyleMain --console=plain` | PASS | Spotless 및 Checkstyle 통과 |

전체 `./harness pr-ready --project-tests`는 요청대로 다시 실행하지 않았다. 위 보완
검증은 기존 전체 게이트 실행 결과를 대체하지 않는다.

## 7. 독립 검증 (2026-12-23, 오케스트레이터 세션)

구현 터미널과 별도로 diff와 시험을 검토하고 다시 실행했다. 실행 시간을 줄이려고 서로 독립된 부분으로 나눴다.

| 검사 | 결과 |
| --- | --- |
| 전체 통합 시험(배포 스크립트 시험과 나머지로 분리), `./gradlew check -x integrationTest`, `./harness check`, `npm run hooks:validate` | PASS. §6 보완 전 코드 |
| 보완 후 `./gradlew check -x integrationTest`(전체 단위·Spotless·Checkstyle·Java 규약) | PASS |
| 보완 후 `LocationUsageRecordIntegrationTest`, `LocationUsagePurgeIntegrationTest`, `DevProfileBootIntegrationTest` | PASS |
| 결함 주입: 파기 경계를 이하로 변경 / 저장된 갱신만 기록 / DB 예외 원문 전달 | 모두 시험이 실패로 검출 |

보완 뒤 전체 통합 시험은 push 전 검사와 CI에서 확인한다. 개발 서버 조회는 계속 **BLOCKED**이며 배포 뒤 확인한다.
