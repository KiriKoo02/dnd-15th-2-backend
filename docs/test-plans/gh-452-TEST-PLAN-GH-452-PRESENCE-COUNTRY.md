# Test Plan: TEST-PLAN-GH-452-PRESENCE-COUNTRY

> Created at: `2026-12-29T15:23:22+09:00`
> GitHub Issue: `#452`
> Status: Approved

## 1. Objective

위치를 갱신하면 좌표가 속한 국가가 저장되고, 새 질문과 답변에 그 국가가 표시되는지 검증한다. 실패하면 다른 나라가 표시되거나 위치 갱신이 막혀 매칭이 중단된다.

## 2. Scope

### Included

- 좌표의 국가 판별, 판별 실패 시 대체값, presence 저장, 질문·답변 snapshot, 경계 데이터의 무결성, 성능 측정

### Excluded

- 도시 단위 표시, 국가별 매칭 제한, 안드로이드 화면, 기존 글의 값 수정, 위치 약관 검토

## 3. Source requirements

| Source | Requirement / acceptance criterion |
| --- | --- |
| GitHub Issue #452, `TASK.md` | 위치 기준 국가 저장, 실패 시 계정 국가, 좌표 비노출, 성능 측정 |
| ADR-0009 | 좌표를 DB에 평문으로 넘기지 않는다 |
| V29 | 저장할 국가는 `region_code`의 COUNTRY 249개 안에 있어야 한다 |
| `AnswerSubmissionService` | 답변은 답변 제출 시점이 아니라 매칭 시점의 수신자 국가를 복사한다 |

### 경계 데이터 확인 결과

2026-12-29에 Natural Earth v5.1.2(퍼블릭 도메인)의 네 파일을 시험 좌표로 대조했다. 국가 코드는 `ISO_A2_EH` 속성을 썼다. 구현 결과가 아니라 데이터 후보의 조사 결과다.

| 항목 | 50m `countries` | 50m `map_units` | 10m `countries` | 10m `map_units` |
| --- | --- | --- | --- | --- |
| 원본 크기 | 3.1MB | 3.2MB | 13.3MB | 13.5MB |
| V29 국가 중 없는 코드 | 13개 | 3개 | 11개 | 1개(UM) |
| 뉴욕, 부산 해운대, 홍콩 | 판별 못 함 | 판별 못 함 | 맞음 | 맞음 |
| 엘패소(US) | MX로 틀림 | MX로 틀림 | 맞음 | 맞음 |
| 프랑스령 기아나 카옌 | FR | GF | FR | GF |

10m `map_units`에도 다음 한계가 있다.

- 독도 좌표가 어느 국가에도 속하지 않는다.
- 심페로폴(크림반도)을 RU로 판별한다.
- 코소보는 `XK`이고 V29에 없다.
- 바티칸 시험 좌표를 IT로 판별한다.
- 한반도 DMZ, 북키프로스 등은 국가 코드가 없다.

## 4. 결정 항목

| ID | 결정 | 권장안 | 이유 |
| --- | --- | --- | --- |
| D1 | 경계 데이터 | Natural Earth v5.1.2 10m `map_units`. 코드와 도형만 남긴 파일로 줄인다 | 50m은 뉴욕과 부산 해운대도 판별하지 못한다 |
| D2 | 독도 | KR 영역을 직접 추가한다 | 추가하지 않으면 계정 국가로 저장돼 JP가 될 수 있다 |
| D3 | 크림반도 | 국가를 판별하지 않고 계정 국가를 쓴다 | 서버가 영유권을 판단하지 않는다 |
| D4 | 바다와 해안선 밖 좌표 | 가까운 국가를 찾지 않고 계정 국가를 쓴다 | 이슈의 완료 조건과 같다. 해외 해안에서는 가입 국가가 표시될 수 있다 |
| D5 | 경계 데이터 손상·누락 | 서버 기동을 실패시킨다 | 기동을 허용하면 모든 사용자가 계정 국가로 저장되는 문제를 알아채기 어렵다 |
| D6 | 성능 기준 | 판별 p95 5ms 이하, 상주 메모리 증가 64MB 이하 | 제안값이다. 서버 여유 메모리는 확인하지 않았다 |

## 5. Risk inventory

| Risk | Impact | Likelihood | Priority | Evidence needed |
| --- | --- | --- | --- | --- |
| 위도와 경도 순서를 바꿔 판별 | 전체 국가 오류 | 중 | P0 | 대표 도시 좌표의 정확한 코드 |
| 판별한 코드가 `region_code`에 없음 | FK 위반으로 위치 갱신 실패 | 중 | P0 | `XK`에서 계정 국가로 저장 성공 |
| 바다·코드 없는 영역에서 오류 발생 | 위치 갱신과 매칭 중단 | 중 | P0 | 대체값으로 저장 성공 |
| 게이트·동의·입력 검증 전에 좌표를 판별 | 동의 없는 위치 이용 | 낮음 | P0 | 거부된 요청에서 판별 호출 없음 |
| 좌표가 로그나 예외에 남음 | 위치정보 노출 | 중 | P0 | 출력과 예외 연쇄에 시험 좌표 없음 |
| 경계 데이터가 기존 메모리를 초과 | 서버 재시작 | 중 | P1 | 상주 메모리 측정 |
| 계정 행을 잠근 채 판별이 길어짐 | 같은 계정의 요청 지연 | 낮음 | P1 | 판별 시간 측정 |
| 늦게 도착한 과거 위치가 국가를 덮어씀 | 국가와 좌표 불일치 | 낮음 | P0 | 좌표와 국가가 같은 관측값 |

## 6. Unit scenarios

| Scenario ID | Given | When | Then | Priority | Owner |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-001 | 서울, 도쿄, 뉴욕 | 판별 | KR, JP, US | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-002 | 단둥/신의주, 엘패소/후아레스, 제네바/안마스 | 판별 | CN/KP, US/MX, CH/FR | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-003 | 제주, 울릉도, 백령도, 독도, 호놀룰루, 카옌 | 판별 | KR, KR, KR, KR(D2), US, GF | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-004 | 피지의 동경 178도와 서경 179.95도 육지, 경도 180과 -180, 위도 90과 -90 | 판별 | 육지 두 곳은 FJ. 경계값은 예외 없이 끝난다 | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-005 | 태평양, 동해, 심페로폴(D3) | 판별 | 결과 없음 | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-006 | 배포할 경계 데이터 | 전체 로드 | 도형이 유효하고 코드는 두 글자다. V29와의 차이가 문서에 적은 목록과 같다 | P0 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-007 | 누락되거나 손상된 경계 데이터 | 컴포넌트 생성 | 생성이 실패하고 원인을 알 수 있다(D5) | P1 | impl-1 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-008 | 계정 국가 KR, 판별 결과 JP | 위치 갱신 | JP를 저장한다. 계정의 국가는 바꾸지 않는다 | P0 | impl-2 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-009 | 판별 결과 없음, 또는 국가 목록에 없는 `XK` | 위치 갱신 | 계정 국가를 저장하고 갱신은 성공한다 | P0 | impl-2 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-010 | 게이트 꺼짐, 미동의, 정확도 초과, 허용 범위를 벗어난 관측 시각 | 위치 갱신 | 기존 오류를 유지하고 국가 판별을 호출하지 않는다 | P0 | impl-2 |

## 7. Integration scenarios

| Scenario ID | Components | Setup | Action | Expected result | Cleanup |
| --- | --- | --- | --- | --- | --- |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-001 | HTTP·presence·DB | 가입 국가 KR | 도쿄 좌표로 위치 갱신 | 200. presence는 JP, 계정은 KR. 응답 형식은 그대로다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-002 | HTTP·presence·DB | 가입 국가 KR | 태평양 좌표, 코소보 좌표로 각각 갱신 | 모두 200이고 presence는 KR이다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-003 | presence·발송·매칭·답변·피드 | 발신자와 수신자 모두 가입 국가 KR. 발신자는 뉴욕, 수신자는 도쿄 | 발송, 매칭, 답변 뒤 받은 질문·보낸 질문·답변 목록 조회 | 질문은 US, 답변은 JP다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-004 | presence·발송·DB | 뉴욕에서 질문을 보낸 사용자 | 도쿄 좌표로 갱신한 뒤 질문을 하나 더 발송 | 기존 질문은 US, 새 질문은 JP다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-005 | presence·DB | 관측 시각이 다른 도쿄와 뉴욕 요청 | 순서를 바꿔 가며 동시 갱신 | 최신 관측값의 좌표와 국가가 함께 남는다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-006 | HTTP·로그 | 식별하기 쉬운 바다 좌표와 코소보 좌표 | 위치 갱신 | 응답과 로그에 좌표가 없다 | 관련 행 삭제 |
| TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-007 | 성능 | 실제 경계 데이터, 전 세계에 분포한 고정 시드 좌표 1만 개 | 예열 뒤 판별, 로드 전후 메모리 측정 | p50, p95, 로드 시간, 상주 메모리를 기록하고 D6과 비교한다 | 없음 |

## 8. Cross-cutting scenarios

### Database and transactions

- 국가와 좌표는 기존 `saveIfNewer` 한 문장으로 함께 저장한다. 스키마는 바꾸지 않는다.
- 저장이 실패하면 기존 presence가 유지되는지 기존 회귀 테스트로 확인한다.

### Concurrency and idempotency

- 최신 관측값만 적용하는 규칙은 바꾸지 않는다(INT-005).

### External APIs

- 외부 호출을 추가하지 않는다. 좌표는 서버 메모리에서만 판별한다.

### Failure recovery and reconciliation

- 배포 전에 저장된 presence는 다음 갱신이나 24시간 만료 전까지 가입 국가를 유지한다. 별도로 수정하지 않는다.
- 이전 이미지로 되돌리면 다음 갱신부터 가입 국가가 저장된다. 이미 저장된 질문과 답변은 그대로 둔다.

### 기존 테스트 영향

- `ActiveUserPresenceApiIntegrationTest`는 계정의 지역이 그대로 저장된다고 단언한다. 좌표 기준 국가로 기대값을 바꾸고, 요청의 `coarseRegionCode`를 무시하는 검증은 유지한다.
- `DirectionPresenceServiceTest`는 생성자와 `SERVER-REGION` 단언을 바꾼다.
- 지역 코드로 데이터를 정리하는 다른 통합 테스트는 전체 실행으로 확인한다.

## 9. Test data and isolation

- Fixtures: 공개된 도시와 지형의 좌표만 쓴다. 실제 사용자 좌표를 쓰지 않는다.
- Database isolation: Testcontainers PostGIS
- Clock/randomness: 고정 Clock, 성능 좌표는 고정 시드
- External API doubles: 없음. 서비스 단위 테스트에서는 국가 판별과 국가 목록을 대역으로 바꾼다.
- Cleanup: 테스트가 만든 행만 삭제한다. V29 국가 행은 지우지 않는다.

실제 자격 증명이나 `.env` 값을 기록하지 않는다.

## 10. Execution contracts

| Order | Executor | Owned files | Scenario IDs | Verification |
| --- | --- | --- | --- | --- |
| 1 | impl-1 | `direction/geo/**`의 국가 판별 코드, 경계 데이터, `build.gradle`, 데이터 출처 문서와 해당 테스트 | UNIT-001~007, INT-007 | 대상 단위 테스트와 성능 측정 |
| 2 | impl-2 | `DirectionPresenceService`, presence·질문·답변 테스트, API 설명, OpenAPI 산출물, 데이터 모델 문서 | UNIT-008~010, INT-001~006 | 대상 테스트 후 전체 검증 |

1번이 끝난 뒤 2번을 시작한다. D6을 넘으면 기준을 임의로 바꾸지 않고 측정값을 보고한다.

## 11. Completion criteria

- [ ] 모든 P0 시나리오 구현
- [ ] 모든 테스트 메서드에 `@DisplayName`
- [ ] 테스트 클래스 헤더의 timestamp와 source scenario 검증
- [ ] 단위 테스트 통과
- [ ] 통합 테스트 통과
- [ ] 성능 측정값 기록
- [ ] 잠재 문제 분석
- [ ] 테스트 보고서 생성

## 12. Human approval

- Reviewer: Byuntil
- Decision: 승인. D1~D6은 권장안대로 확정
- Approved at: 2026-12-29T15:35:51+09:00
