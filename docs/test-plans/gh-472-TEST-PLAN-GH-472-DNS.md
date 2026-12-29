# Test Plan: TEST-PLAN-GH-472-DNS

> Created at: `2026-12-29T22:23:28+09:00`
> GitHub Issue: `#472`
> Status: Approved

## 1. Objective

허가된 발급 작업만 고정 TXT를 생성하고 소유한 값만 회수하는지 확인한다. 갱신 실패가 현재 인증서와 앱 경로에 영향을 주지 않아야 한다.

## 2. Scope

전용 Worker, 발급·정리 및 교체 후크, 예약 실행 절차를 포함한다. 실제 토큰, 실환경 발급과 서버 변경을 제외한다.

## 3. Source requirements

#469, #471의 권한·복구 조건과 #472의 완료 기준을 적용한다.

## 4. Risk inventory

P0 영역 변조, 재사용, 다른 작업의 TXT 삭제, 실패 시 정상 인증서 손실과 민감 로그 노출을 확인한다.

## 5. Unit scenarios

| ID | Given | When | Then |
| --- | --- | --- | --- |
| TEST-PLAN-GH-472-DNS-UNIT-001 | 고정 대상 | 인증 값·시각·서명·형식이 잘못됨 | DNS 호출 전 거절 |

## 6. Integration scenarios

| ID | Given | When | Then |
| --- | --- | --- | --- |
| TEST-PLAN-GH-472-DNS-INT-001 | 활성 작업 | 재사용 또는 동시 요청 | 중복 방지 |
| TEST-PLAN-GH-472-DNS-INT-002 | 기존 TXT와 응답 유실 | 재시도와 정리 | 타 레코드 보존 |
| TEST-PLAN-GH-472-DNS-INT-003 | 인증 후크 | 발급·전파 또는 교체 실패 | 기존 인증서 보존과 오류 반환 |

## 7. Cross-cutting scenarios

로컬 상태와 외부 DNS 작업의 원자성 차이를 확인한다. 앱 데이터베이스와 거래 데이터는 사용하지 않는다.

## 8. Test data and isolation

가상 요청과 합성 레코드, 임시 파일과 발급 도구 대역을 사용한다. 실제 네트워크 변경을 금지한다.

## 9. Execution contracts

Worker와 후크 구현은 파일을 분리한다. 별도 시험 담당이 언어별 표준 도구로 시나리오를 작성한다. 서버 Java 변경은 없다.

## 10. Completion criteria

관련 시험 통과, 결과·한계·전환 중단 기준 기록. 전체 회귀는 CI에서 확인한다.

## 11. Human approval

요청자가 #472 구현과 격리 시험 범위를 승인했다. 기록 시각 2026-12-29T22:23:28+09:00
