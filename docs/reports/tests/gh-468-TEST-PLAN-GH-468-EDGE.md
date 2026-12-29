# Test Report: TEST-PLAN-GH-468-EDGE

> Created at: `2026-12-29T21:27:00+09:00`
> GitHub Issue: `#468`
> Branch: `infra/gh-468-api-edge-guard`
> Commit: `4d2047d1`

## 1. Executive summary

- Result: PASS (격리 범위). 실환경 전환은 BLOCKED.
- 누적 실행 횟수와 구분해 최종 구성별 유효한 통합 시험 17건을 집계했다. 전체 회귀는 CI에 위임했다.

## 2. Environment

Java 21, JUnit 5, Python 3, OpenSSL, Terraform 1.17.3 및 고정된 Caddy 2.11.9 이미지. 시험 인증서와 외부 통신을 차단한 컨테이너를 사용했다. 운영 DB나 DNS를 변경하지 않았다.

## 3. Execution results

| 대상 | 결과 | 건수 | 시간 | 근거 |
| --- | --- | ---: | --- | --- |
| PushSecretDeploymentIntegrationTest 필터 | PASS | 12 | 65.114s | API 전용 3개, 기존 마운트와 병행 각 4개, 부팅 수렴 1개 |
| ApiTlsRotationIntegrationTest | PASS | 5 | 0.893s | 지문 및 저널 검사 추가 후 최종 JUnit XML |
| 실제 프록시 요청 | PASS | 9 | 별도 측정 없음 | 격리된 직접·프록시 요청과 전달 주소·캐시 응답 검사 |
| Terraform 형식·초기화·검증 | PASS | — | — | 원격 상태 연결 없이 개발 환경 validate, 잠금 파일 유지 |
| 전체 회귀 및 보안 스캔 | NOT_RUN | — | — | CI에서 확인 |

## 4. Scenario results

| ID | 결과 | 대상 |
| --- | --- | --- |
| TEST-PLAN-GH-468-EDGE-INT-001 | PASS | apiEdgeDeployAndRollback |
| TEST-PLAN-GH-468-EDGE-INT-002 | PASS | apiEdgeGuardFailures와 잠금·복구 시험 |
| TEST-PLAN-GH-468-EDGE-INT-003 | PASS | ApiTlsRotationIntegrationTest 전체 |
| TEST-PLAN-GH-468-EDGE-INT-004 | PASS | apiEdgeProxyTrustConfiguration 및 아래 수동 시험 |

격리 재현 시 API 구성의 프록시 대역을 시험 루프백 한 주소로, 업스트림을 동일 네트워크의 요청 헤더 확인 서버로 대체한다. 별도 시험 CA로 클라이언트 인증서를 발급한다. 위조 헤더를 넣은 직접 연결은 실제 연결 주소로 전달되고, 외부 대역의 클라이언트 인증서와 프록시 대역의 인증서 누락은 거부돼야 한다. 인증된 프록시의 단일 IPv4 및 IPv6는 각각 전달되고, 누락·형식 오류·중복·쉼표 목록은 거부돼야 한다. 9건 모두 no-store를 확인했다.

## 5. Failures and diagnostics

초기 설정에서 인증서가 없어도 지문이 생성되어 직접 요청 거부와 미인증 프록시 허용이 발생했다. 인증서 원문 존재 여부와 전용 CA 검증을 조합한 뒤 9건이 통과했다.

호스트 공유 볼륨에서 링크 교체 직후 컨테이너는 이전 버전을 가리켰다. 재적용 성공 메시지가 있어도 이전 인증서가 제공됐다. 동일 Linux 파일시스템에서 원자적으로 링크를 교체하고 Caddy 신호를 보낸 별도 시험에서 새 인증서 제공, 잘못된 키 조합 거부와 기존 정상 응답 유지, 최초 인증서 복귀를 확인했다. 교체 도구 전체를 운영 호스트에서 실행한 것은 아니다.

## 6. Potential issues

- 애플리케이션과 데이터베이스 스키마·트랜잭션·이벤트 순서는 변경하지 않았다. 실제 요청 제한과 개인정보 처리 검토는 남아 있다.
- 격리된 설정 재적용 중 진행 중인 16 MiB 응답은 완료됐다. 유휴 연결은 종료됐다. 실제 장기 연결과 앱의 재접속을 확인해야 한다.
- 잠금, 저널, 미완료 배포, 키·체인·호스트·기간·승인 CA·마운트와 복원 실패를 검사했다. 시스템 간 원자성은 보장되지 않는다.
- 기존 모드는 자동으로 바뀌지 않는다. 인증서 초기 설치, DNS-01 발급 및 예약 실행, 원본 직접 접근 제한은 별도 작업이다.

## 7. Regression and residual risk

변경 전 Android 에뮬레이터에서 기존 세션 갱신, 앱 시작, 프로필, 방향 조회, 받은 질문과 보낸 질문 목록 성공을 확인했다. 새 로그인과 프록시 적용 후 앱은 미검증이다. API 임시 호스트와 전용 CA가 준비되기 전 전환하지 않는다.

## 8. Artifacts

- TEST-PLAN-GH-468-EDGE, DESIGN-GH-468-EDGE, gh-468-edge-runbook.md, #468
- 로컬 하네스는 infra-build 명령을 제공하지 않아 지정된 정적 검사를 개별 실행했다. Terraform plan과 apply는 수행하지 않았다.

## 9. Reviewer checklist

- [x] 독립 검토 후 CA 지문과 저널 실패 처리 보완
- [x] 민감정보와 원본 로그 제외, 실패와 미실행 범위 구분
- [ ] CI와 별도 운영 전환 승인 확인
