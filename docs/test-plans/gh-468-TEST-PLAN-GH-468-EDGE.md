# Test Plan: TEST-PLAN-GH-468-EDGE

> Created at: `2026-12-29T21:19:02+09:00`
> GitHub Issue: `#468`
> Status: Approved

## 1. Objective

기존 API를 계속 서비스할 수 있는지와 신규 인증서·프록시 구성의 실패 시 중단을 검증한다.

## 2. Scope

기존 구성, API 단독 모드, 전달 주소와 인증서 복구를 격리 시험한다. 실제 발급과 DNS 변경은 제외한다.

## 3. Source requirements

#468과 DESIGN-GH-466-EDGE의 5~8절 및 #467 승인본을 따른다.

## 4. Risk inventory

P0 인증서와 원본 인증 결함, 사용자 IP 혼동, 웹 인증서 의존, 잠금 경합·부분 게시를 검사한다.

## 5. Unit scenarios

인증서·구성 검사는 실행 도구 경계에서 통합 시험한다. 별도 앱 로직 변경은 없다.

## 6. Integration scenarios

| Scenario ID | Given | When | Then |
| --- | --- | --- | --- |
| TEST-PLAN-GH-468-EDGE-INT-001 | 기존 단일·병행과 신규 API 설정 | 배포와 롤백 | 기존 파일과 호스트 계약 유지, 신규는 API만 확인 |
| TEST-PLAN-GH-468-EDGE-INT-002 | 불일치·잠금 경합 | 교체 시도 | 변경 없이 중단 |
| TEST-PLAN-GH-468-EDGE-INT-003 | 후보 인증서 | 잘못된 키·호스트·체인 또는 적용 실패 | 거부하거나 이전 버전 복원 |
| TEST-PLAN-GH-468-EDGE-INT-004 | 직접·프록시 경로 | 전달 헤더와 인증 유무 변화 | 원본 인증 및 출발지 검증, 위조 헤더 차단 |

## 7. Cross-cutting scenarios

파일 잠금과 복구 단위를 시험한다. DB 스키마·트랜잭션은 유지한다. 실제 외부 인증이나 API 호출은 하지 않는다.

## 8. Test data and isolation

합성 호스트, 임시 파일과 인증서, 프로세스 대역 및 일회성 컨테이너를 이용한다. 기밀값을 기록하지 않는다.

## 9. Execution contracts

통합 시험 담당이 001~004의 시험 코드를 소유한다. 인프라 담당이 런타임과 도구를 구현하고 독립 검증 담당이 코드와 정적 검사 결과를 점검한다.

## 10. Completion criteria

로컬은 관련 시나리오와 정적 검사만 실행한다. 전체 회귀는 CI에 맡긴다. 중단·미검증 범위를 결과에 남긴다.

## 11. Human approval

요청자가 #468 구현 및 네 가지 격리 시험 범위를 승인했다. 기록 시각 2026-12-29T21:19:02+09:00
