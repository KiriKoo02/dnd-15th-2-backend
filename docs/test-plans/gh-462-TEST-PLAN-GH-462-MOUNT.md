# Test Plan: TEST-PLAN-GH-462-MOUNT

> Created at: `2026-12-29T19:16:46+09:00`
> GitHub Issue: `#462`
> Status: APPROVED (2026-12-29 사용자)

## 1. Objective
단일 TLS 파일의 정체성을 지키고 복구 전후 동일한 조건을 검사한다.

## 2. Scope
템플릿의 실제 런타임과 격리된 명령 대역을 사용한다. 실환경과 인증서 발급은 제외한다.

## 3. Source requirements
#462, DESIGN-GH-460-MOUNT, DESIGN-GH-462-GUARD.

## 4. Risk inventory
바인드 분리, 손상된 파일 재게시, 기존 연결 중단, 복구 중 경합은 모두 P0이다.

## 5. Unit scenarios
독립 Java 로직 변경은 없다. 내장 런타임의 실제 배포 경계에서 검증한다.

## 6. Integration scenarios
TEST-PLAN-GH-462-MOUNT의 P0 시나리오다.

| ID | 준비와 동작 | 기대 결과 |
| --- | --- | --- |
| INT-001 | 단일 구성을 반복 배포하고 롤백한다. | 파일 번호와 내용, 권한을 보존한다. |
| INT-002 | 활성 파일 불일치, 손상, 링크와 권한 이상을 주입한다. | 파일 게시와 앱 변경 전 중단한다. |
| INT-003 | 최초 설치와 이미 병행하는 상태에서 배포한다. | 올바른 초기 구성과 기존 병행 구성을 보존한다. |
| INT-004 | 복구 전후와 잠금 경합, 미완료 상태에서 읽기 전용 진단을 실행한다. | 무변경 판정, 이상 시 거부와 회복 후 정상 판정을 확인한다. |

## 7. Cross-cutting scenarios
배포 잠금·게시 경계·롤백과 외부 도구 실패를 다룬다. DB 트랜잭션은 변경하지 않는다.

## 8. Test data and isolation
JUnit 임시 디렉터리와 가상 이름, 명령 대역을 쓰고 정리한다.

## 9. Execution contracts
시험 담당은 PushSecretDeploymentIntegrationTest.java 네 시나리오를 맡는다. 구현 담당은 user_data.sh.tftpl만 소유한다. 별도 검증 담당은 읽기 전용으로 검토한다.

## 10. Completion criteria
대상 Gradle 통합 시험과 정적 검사를 실행하고 실패와 미검증 범위를 기록한다. 전체 회귀 검사는 CI에서만 수행한다.

## 11. Human approval
2026-12-29 사용자가 네 격리 시험과 구현 PR 준비를 승인했다. 실제 복구와 병합은 제외했다.
