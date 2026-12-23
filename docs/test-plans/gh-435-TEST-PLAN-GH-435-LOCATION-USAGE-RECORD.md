# Test Plan: TEST-PLAN-GH-435-LOCATION-USAGE-RECORD

> Created at: `2026-12-23T22:04:37+09:00` · Issue: `#435` · Status: **Approved** (개정 1, Byuntil, 2026-12-23T22:57:16+09:00, `"둘 다 승인"`)

## 1. 누구의 기록을 남길까

추천안은 **갱신·미리보기·신규 발송은 본인 1행, 매칭은 새로 확정한 수신자당 1행**이다. 기록을 쓰지 못하면 해당 처리도 성공할 수 없다. 요청·응답 형식은 바꾸지 않는다.

| 성공한 처리 | 기록 시점과 대상 |
|---|---|
| 위치 갱신 | `DirectionPresenceService.update`에서 `saveIfNewer` 뒤 본인 1행. 허용 범위의 과거·동일 관측 시각이면 위치는 덮어쓰지 않지만 좌표를 받았으므로 기록한다. 인증·동의·입력 검증 등에서 거부되면 0행. |
| 미리보기 | `DirectionPostController` → `DirectionPostApplicationService.preview` → `previewAll` 집계 성공 후 요청자 1행. 후보가 없어도 같다. 단일 구획용 `DirectionPostService.preview(PreviewCommand)`는 운영 호출자가 없어 제외한다. |
| 신규 발송 | `sendInTransaction`에서 원점 저장과 매칭 접수에 성공하면 발신자 1행. 멱등 재생·키 충돌은 추가 0행. 재생 조회는 바꾸지 않는다. |
| 매칭 | `DirectionMatchingWorker.persistRecipient`에서 거리·방위가 담긴 수신자 행을 새로 저장할 때 그 수신자 1행. 글당 0~10행(`max-recipients-per-post: 10`). 발신자·이미 확정한 수신자·슬롯 부족·거리 탈락 후보는 0행. |

`delivery-scope: GLOBAL`이다. 미리보기는 `regionCode=null`, 매칭도 GLOBAL이면 `null`을 넘긴다. `FIND_CANDIDATES_SQL`에는 거리 조건이 없다. 따라서 유효한 위치·수신 허용·차단 여부 등으로 먼저 거른 뒤, 남은 **전체** 후보의 좌표를 복호화해 거리·방위를 비교한다. 미리보기에는 구획별 인원수만 보이고, 미선정자의 개별 비교 결과는 저장되거나 표시되지 않는다. 이를 근거로 미선정자 기록을 제외하는 안이며, 법적으로 충분하다는 판단은 아니다.

**대안 — 비교 대상 전원 기록:** 발신자를 포함해 비교 가능한 이용자가 1천/1만 명이면 미리보기 1회에 각각 약 1천/1만 행(추천안 1행), 매칭 1회에도 약 1천/1만 행(추천안 최대 10행)이다. 읽어야 하는 후보 수는 두 안이 같지만, 전원 기록안은 쓰기까지 전체 후보 수에 비례한다.

수신함은 저장된 수신 방위·거리(근거리면 구간)·발신 지역을 표시한다. 추천안에서는 열람 때 다시 기록하지 않는다. 동의·철회·원 좌표 파기도 0행이다. 본인 열람·통보, 운영자 화면·공개 조회 API, #375 원장 및 좌표 파기 정책 변경은 범위 밖이다.

## 2. 무엇을 저장하고 언제 지울까

* **V42 `location_usage_record`**(현재 마지막 V41, 병합 직전 재확인): `id BIGINT IDENTITY PK`, 양수 `subject_user_id BIGINT`, `acquisition_source VARCHAR(32)`, `service_name VARCHAR(64)`, `operation_code VARCHAR(16)`, `provided_to VARCHAR(100)`, `used_at TIMESTAMPTZ`. `provided_to`만 NULL 허용. `used_at`은 단말 관측 시각이 아닌 서버 처리 시각이다.
* **값:** 취득경로 코드는 `DEVICE` 하나(구글 Google Play 서비스 위치 API → Qello 앱). 저장된 좌표를 다시 써도 같다. 제공서비스는 `Qello 방향 글 전달`, 처리 구분은 `UPDATE/PREVIEW/SEND/MATCH`. 대상 양수·취득경로·제공서비스·처리 구분·제공받는 자 비공백(또는 NULL)을 각각 CHECK로 제한한다. 제공받는 자는 당분간 NULL이고 향후 새 행부터 승인된 값만 쓴다. 과거 행 보정은 없다.
* **보존:** #375의 V34처럼 계정 FK·cascade 없이 추가만 한다. PK 외에 `(used_at,id)` 색인 하나를 둔다. 좌표·암호문·거리·방위·이름·전화번호는 원장과 로그에 남기지 않는다. 앱에는 수정·개별 삭제 경로를 두지 않는다.
* **같이 커밋:** 기존 DataSource와 쓰기 트랜잭션을 쓴다. 갱신은 계정 잠금 → 동의 확인 → 위치 저장 판단 → 기록. 미리보기는 바깥 `DirectionPostApplicationService.preview`에서 쓰기 트랜잭션을 열고 집계 후 기록한다. 신규 발송은 기존 `TransactionTemplate` 안, 매칭은 기존 글 잠금 → 수신 슬롯 잠금·예약 → 수신자·기록·확정 이벤트 → lease 완료 순이다. 후보 조회나 계정 잠금을 추가하지 않는다. 기록 오류를 멱등 성공으로 삼지 않는다.
* **파기(P0):** `CoordinatePurgeSweep`의 배치 방식만 재사용한다. 별도 작업이 UTC 기준 시각을 한 번 잡고 `used_at < 기준시각 − 186일`만 지운다(달력 6개월 이상). 경계와 그 이후는 보존한다. 5분 간격, 500행씩 최대 10배치, 배치별 커밋을 제안한다. `(used_at,id)` 순으로 `MATERIALIZED` 후보를 `FOR UPDATE SKIP LOCKED`로 잠그고 삭제 직전 만료를 재확인한다. 실패·잠금으로 남은 행은 다음 회차에서 처리한다. 오파기 징후에는 이 작업만 중지하고 승인된 복구 절차를 따른다.

## 3. 하루 행 수와 용량

Android `MainScreen.kt` → `MainViewModel.onLocationObtained`는 `hasUpdatedPresence`를 먼저 설정한 뒤 PUT을 요청한다. 고정 주기가 아니라 ViewModel당 최대 한 번 **시도**한다. 하루 성공 횟수는 실측 전이다.

가정: 활성 이용자당 하루 성공 갱신 3회, 미리보기 2회, 신규 발송 1회. 글당 평균 확정 수신자를 `R`이라 하면 전체 행 수는 **DAU × (6 + R)**이다. `R=5` 가정 시 이용자당 평균 11행/일, DAU 1만이면 11만 행/일·186일 2,046만 행이다. PK·시간 색인을 포함해 160~240바이트/행을 가정하면 약 **3.3~4.9GB**다. 같은 활동량에서 매번 10명 확정 시 16만 행/일이다. WAL·복제·백업은 별도이며 실제 행 크기와 평균 수신자 수로 다시 산정한다.

## 4. 승인 후 테스트

ID 접두사: `TEST-PLAN-GH-435-LOCATION-USAGE-RECORD-`. 합성 계정·고정 Clock·격리 PostgreSQL/PostGIS를 사용한다. 커밋 결과는 별도 연결에서 확인한다. 외부 API 호출은 없다.

| ID | 준비와 행동 → 기대 결과 |
|---|---|
| UNIT-001 P0 | 네 처리의 기록 생성 → 대상·처리 구분만 달라지고 취득경로·제공서비스는 같다. 제공받는 자는 NULL. |
| UNIT-002 P0 | 월말·윤일에 파기 경계 계산, 배치 실패·상한 주입 → 경계가 일정하고 상한에서 멈춘다. |
| INT-001 P0 | 신규·동일·과거 관측 시각 PUT 및 동시 갱신 → 성공마다 본인 1행, 저장 위치는 최신. 미인증·미동의·게이트 OFF·부적격 계정·잘못된 좌표/시각은 0행. |
| INT-002 P0 | 운영 GET으로 빈 집합·여러 구획·거리 탈락·차단 후보 미리보기 → 기존 집계 응답 유지, 매번 요청자만 1행. |
| INT-003 P0 | 신규 발송, 같은 키 재생·동시 경쟁, 다른 본문 충돌 → 신규 성공만 발신자 1행. 재생·충돌은 추가 0행. |
| INT-004 P0 | 후보 0명·10명 초과, 슬롯 경합, 중단 후 재시도 → `MATCH` 대상 집합과 새 수신자 집합이 일치(0~10행). 발신자·미선정자·재시도 중복 없음. |
| INT-005 P0 | 테스트 DB에서 원장 INSERT만 실패시켜 네 처리 실행 → 성공 응답/매칭 완료 없음. 위치 변경, 글·원점·작업, 수신 슬롯·수신자·확정 이벤트, 부분 기록 모두 롤백. 실패 조건 제거 후 정상 처리. |
| INT-006 P0 | 합성 좌표로 성공·거부·DB 오류 유도 → 원장 열·행, 앱 로그와 예외에 좌표·이름·전화번호·요청 본문 없음. |
| INT-007 P0 | 탈퇴 후 계정 물리 삭제, 경계 −1µs/정각/+1µs 행에 파기 실행 → 계정 삭제로 기록이 사라지지 않고 −1µs만 파기. 좌표 테이블 불변. |
| INT-008 P0 | 한 회 상한 초과 적체, 잠긴 행, 두 인스턴스와 배치 중간 실패 → 배치/회차 상한 준수, 중복 삭제 없음. 다음 회차에 남은 만료 행만 파기. |
| INT-009 P1 | 빈 DB 및 V41에서 V42 적용·재실행 → 스키마·제약·색인 동일, 재적용 0건. 과거 NULL과 향후 비공백 값 공존. |
| INT-010 P1 | 같은 후보 풀에서 미리보기와 최대 10명 매칭을 병행 → 추가 INSERT에 따른 교착·lease 만료 없음. 기존 통합 시나리오에 포함하고 전용 부하 시험은 만들지 않는다. |

## 5. 파일과 검증 명령

승인 후 예정 목록이다. Java 경로는 각 source set의 `java/com/dnd/qello/` 기준이다. 중괄호는 개별 파일을 뜻한다.

| 담당 | 파일 |
|---|---|
| DB | `src/main/resources/db/migration/V42__add_location_usage_record.sql`, `docs/product/data-model/{direction_communication.dbml,schema-manifest.md,DIRECTION_COMMUNICATION_ERD.md}` |
| 기록(main) | `direction/service/{DirectionPresenceService,DirectionPostApplicationService,DirectionPostService}.java`, `direction/matching/DirectionMatchingWorker.java`, 신규 `direction/domain/LocationUsageRecord.java`, `direction/repository/LocationUsageRecordRepository.java`, `direction/repository/jdbc/JdbcLocationUsageRecordRepository.java`(파기 SQL 포함) |
| 파기(main) | 신규 `direction/sweep/LocationUsagePurgeSweepWorker.java`, `scheduling/adapter/LocationUsagePurgeSweepScheduledAdapter.java`, `scheduling/config/LocationUsagePurgeSweepProperties.java`; `scheduling/observability/WorkerMetrics.java`, `src/main/resources/application.yml` |
| 단위(test) | `direction/service/{DirectionPresenceServiceTest,DirectionPostApplicationServiceTest}.java`, `direction/DirectionPostSubmissionServiceTest.java`, `direction/matching/{DirectionMatchingWorkerTest,CoordinateCalculationTest}.java`, 신규 `direction/{LocationUsageRecordTest,LocationUsagePurgeSweepWorkerTest}.java`; `FlywayMigrationContractTest.java`(파일 목록·최신 버전), `scheduling/WorkerSchedulingConfigurationTest.java`(워커 등록·해제·호출) |
| 통합(integrationTest) | 신규 `direction/{LocationUsageRecordIntegrationTest,LocationUsagePurgeIntegrationTest}.java`(INT-001~006·010 / INT-007~009). 기존 `FlywayMigrationIntegrationTest.java`, `AccountPersistenceIntegrationTest.java`, `NotificationPreferenceMigrationIntegrationTest.java`, `CoordinatePurgeMigrationIntegrationTest.java`, `CoreWorkerSchedulingIntegrationTest.java`(기본 비활성 목록), `DevProfileBootIntegrationTest.java`(기존 6개 작업·간격 검사를 유지하고 원장 파기 작업과 5분 간격을 추가. 2026-12-23T23:07:24+09:00 Byuntil 추가 승인) |
| 독립 검증 | `docs/reports/tests/gh-435-TEST-PLAN-GH-435-LOCATION-USAGE-RECORD.md`. 테스트 클래스에 ISO 생성 시각·계획 ID, 메서드에 `@DisplayName`을 둔다. |

**고정값:** 최신 버전·빈 DB 적용 수 41→42, 앱 테이블 59→60, V24 이후 적용 17→18. Flyway 카탈로그에 새 테이블·기간 색인을 등록한다. 위 설계의 CHECK 5개로 147→152, 명시 색인 목록 75→76. FK 60·UNIQUE 22·함수 11·트리거 10과 과거 버전 전용 검사는 그대로다. 실제 DDL과 대조하고 기존 검사를 완화하지 않는다.

계획 승인 후 `./gradlew test`, `./gradlew integrationTest`, `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check`를 실행한다. 필수 검사 실패는 FAIL, 실행·개발 증거 미확보는 BLOCKED다.

## 6. 개발 조회와 사람 결정

개발 담당자가 합성 계정으로 성공 요청을 만든 뒤 읽기 전용 세션에서 확인한다. `:subject_id`는 그 계정의 내부 ID다. 결과만 캡처하고 접속 정보는 제외한다.

```sql
SELECT subject_user_id AS "대상",
       CASE acquisition_source WHEN 'DEVICE'
            THEN '구글 Google Play 서비스 위치 API → Qello 앱' END AS "취득경로",
       service_name AS "제공서비스",
       COALESCE(provided_to, '') AS "제공받는 자",
       to_char(used_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI:SS') AS "이용일시",
       CASE operation_code WHEN 'UPDATE' THEN '위치 갱신' WHEN 'PREVIEW' THEN '미리보기'
            WHEN 'SEND' THEN '신규 발송' WHEN 'MATCH' THEN '수신자 확정' END AS "처리 구분"
FROM location_usage_record
WHERE subject_user_id = :subject_id
ORDER BY used_at DESC, id DESC
LIMIT 10;
```

1. **신고 접수 기관 확인:** 미리보기·매칭에서 개별 결과가 남지 않는 비교 대상자를 제외해도 되는가? 수신함의 파생 거리·방위 표시가 별도 제공에 해당하는가? 답변 전에는 법적 충족 여부를 단정하지 않는다.
2. **제공받는 자:** 현재는 NULL(조회 시 빈칸)을 유지한다. 기관 답변 후 향후 새 행에 쓸 값과 적용 시점을 정한다.
3. **운영 승인:** 186일 초과 파기, 5분/500행/10배치, 중단·복구 절차와 용량 가정을 검토한다. 186일 보관과 파기 방식은 승인됐다. 개발 서버 조회와 캡처는 배포 뒤 Byuntil이 한다.
