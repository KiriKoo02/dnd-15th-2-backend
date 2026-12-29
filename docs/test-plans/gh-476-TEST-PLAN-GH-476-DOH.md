# Test Plan: TEST-PLAN-GH-476-DOH

> Created at: `2026-12-29T23:45:41+09:00`
> GitHub Issue: `#476`
> Status: Approved

## 1. Objective

고정 TXT 소유권을 변경 없이 대조하고 서로 다른 두 제공자의 같은 회차 응답만 인정한다. 갱신 실패가 현재 인증서와 앱 경로에 영향을 주지 않아야 한다.

## 2. Scope

Worker 검증 동작, 발급·정리 후크와 선택적인 DoH 모드를 포함한다. 실제 토큰, 실환경 발급과 서버 변경을 제외한다.

## 3. Source requirements

#474, #475의 권한·복구 조건과 #476의 완료 기준을 적용한다.

## 4. Risk inventory

P0 영역 변조, 재사용, 다른 작업의 TXT 삭제, 실패 시 정상 인증서 손실과 민감 로그 노출을 확인한다.

## 5. Unit scenarios

| ID | Given | When | Then |
| --- | --- | --- | --- |
| TEST-PLAN-GH-476-DOH-UNIT-001 | 고정 대상 | 형식·이름·유형·값·상태·잘림·별칭·중복 필드 오류 | 성공 판정 거부 |
| TEST-PLAN-GH-476-DOH-UNIT-002 | 고정 HTTPS 경로 | TLS·리디렉션·응답 크기·시간 제한 | 인증 실패 또는 한도 내 재시도 |

## 6. Integration scenarios

| ID | Given | When | Then |
| --- | --- | --- | --- |
| TEST-PLAN-GH-476-DOH-INT-001 | 활성 작업 | verify 재사용·경합·소유 불일치 | 게시·삭제 없이 거절 |
| TEST-PLAN-GH-476-DOH-INT-002 | 두 제공자의 캐시가 다름 | 다른 회차의 성공과 일치 시도 | 조합 금지, 재시도 한도 확인 |
| TEST-PLAN-GH-476-DOH-INT-003 | 인증 후크 | 기본 모드와 명시적 전환, 검증·정리 실패 | 직접 조회 보존, 미정리 시 후속 작업 차단 |

## 7. Cross-cutting scenarios

로컬 상태와 외부 DNS 작업의 원자성 차이를 확인한다. 앱 데이터베이스와 거래 데이터는 사용하지 않는다.

## 8. Test data and isolation

가상 요청과 합성 레코드, 임시 파일과 발급 도구 대역을 사용한다. 실제 네트워크 변경을 금지한다.

## 9. Execution contracts

Worker와 후크 구현은 파일을 분리한다. 별도 시험 담당이 언어별 표준 도구로 시나리오를 작성한다. 서버 Java 변경은 없다.

## 10. Completion criteria

관련 시험 통과, 결과·한계·전환 중단 기준 기록. 전체 회귀는 CI에서 확인한다.

## 11. Human approval

요청자가 #476 구현과 격리 시험 범위를 승인했다. 기록 시각 2026-12-29T23:45:55+09:00
