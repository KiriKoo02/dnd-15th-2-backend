# Test Report: TEST-PLAN-GH-476-DOH

> GitHub Issue #476 · 2026-12-29 · [시험 계획](../../test-plans/gh-476-TEST-PLAN-GH-476-DOH.md)

## 1. Executive summary

격리 시험 40건과 로컬 Worker의 소유권 확인 시나리오가 통과했다. 실환경 전환은 보류한다.

## 2. Environment

로컬 macOS, Node.js, Python 3, Miniflare의 workerd와 SQLite, Wrangler 4.157.0. 시험 데이터는 합성했고 DNS 공급자와 발급 도구의 통신을 대체했다.

## 3. Execution results

| 명령 또는 검사 | 결과 |
| --- | --- |
| `node --test infra/cloudflare-dns/tests/*.test.mjs` | 11건 통과 |
| `python3 -B -m unittest discover -s infra/cloudflare-dns/tests` | 29건 통과 |
| 로컬 Worker에서 가상 DNS 사용 | 게시와 정리 각 1회, 검증 중에는 DNS 쓰기 없음 |
| Wrangler 배포 모의 실행 | 기존 Durable Object 바인딩과 번들 확인, 업로드 없음 |
| 격리된 Python 모듈 로드와 3.9 문법 검사 | 인접 모듈 로드 및 구문 분석 통과 |

## 4. Scenario results

- UNIT-001 이름의 대소문자와 마지막 점, 따옴표 및 일반 문자열 처리, 부분 일치·별칭·잘림·중복 필드 거부를 확인했다.
- UNIT-002 고정 목적지와 표준 TLS 검증, 요청에 공개 이름·유형만 전달, 리디렉션·과대 응답·시간 초과 차단을 확인했다.
- INT-001 로컬 런타임에서 게시 전 확인 409, 게시 후 확인 204, 재사용 및 다른 레코드 ID 409, 정리 후 확인 409였다.
- INT-002 두 제공자가 서로 다른 회차에만 성공하면 발급을 중단하고 정리했다.
- INT-003 기본 직접 조회와 명시적 HTTPS 선택, 실패 시 표지 보존과 후속 교체 차단을 확인했다.

## 5. Failures and diagnostics

격리 시험에서 실패한 항목은 없었다. 기존 53번 송신 제한은 유지한다. 별도 읽기 전용 관측에서 두 제공자의 공개 TXT 응답은 이름의 마지막 점과 값의 인용 형식이 달랐다. 두 형식을 시험 데이터에 반영했다.

## 6. Potential issues

독립 검토에서 위험도 HIGH로 분류했다. 직접 모드도 인접 모듈이 필요하다. 두 파일의 동시 설치와 복귀를 절차에 명시했다. 대기 시한을 지나면 결과를 버리지만 시스템 호출 스레드는 늦게 끝날 수 있다. 게시와 정리를 포함한 서비스 전체 제한을 유지한다. DNS 쓰기와 상태 저장은 원자적이지 않으며, 앱 DB와 Terraform은 변경하지 않았다.

## 7. Regression and residual risk

전체 회귀는 GitHub CI에서 확인한다. 재귀 DNS 응답 일치는 모든 권한 서버의 전파를 입증하지 않는다. 실제 개발 서버의 DNS 인증과 공인 인증서 갱신, 경보·복귀 및 전환 후 앱 동작은 별도 승인 후 확인한다.

## 8. Artifacts

시험 파일은 `infra/cloudflare-dns/tests`에 있다. 로컬 Worker 확인은 일회성 시험이다. [전환 및 복구 절차](../infrastructure/gh-476-doh-runbook.md)를 참조한다.

## 9. Reviewer checklist

- [x] 기본 모드 유지, 같은 회차 확인과 소유권 대조
- [x] 정리 실패와 미정리 작업 차단
- [ ] 최신 커밋 CI와 리뷰, 실환경 검증 승인
