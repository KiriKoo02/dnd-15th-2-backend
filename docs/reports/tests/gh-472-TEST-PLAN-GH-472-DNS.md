# Test Report: TEST-PLAN-GH-472-DNS

> GitHub Issue: #472
> [시험 계획](../../test-plans/gh-472-TEST-PLAN-GH-472-DNS.md) · 2026-12-29

## 1. Executive summary

최종 시나리오 21건 통과. 변경한 시나리오만 재검증했다. 운영 적용은 보류한다.

## 2. Environment

로컬 macOS에서 Node.js, Python 3, Miniflare의 workerd와 SQLite, Wrangler 4.157.0을 사용했다. 실서비스 비밀값과 실제 DNS API를 사용하지 않았다.

## 3. Execution results

| 검증 | 결과 |
| --- | --- |
| `node --test infra/cloudflare-dns/tests/*.test.mjs` | 총 8건, 보완 후 관련 6건 통과 |
| `python3 -B -m unittest discover -s infra/cloudflare-dns/tests` | 총 13건, 보완 후 관련 12건 통과 |
| 로컬 workerd에 가상 DNS 연결 | 등록 204, 재사용 409, 새 난수로 같은 작업 확인 204, 정리 204 |
| 완료 기록 변경 후 SQLite 확인 | 재정리 204 및 재게시 409, 추가 DNS 호출 없음 |
| Wrangler deploy --dry-run | 바인딩 확인과 번들 생성 성공, 업로드 없음 |

## 4. Scenario results

- UNIT-001 서명·시각·대상·중복 필드·형식 오류에 대한 선행 차단 통과.
- INT-001 동시 요청, 난수 재사용, 완료 작업 재게시 차단 통과.
- INT-002 응답 유실 후 조회, 타 레코드와 같은 값 보존, 소유권 재검증 및 정리 통과.
- INT-003 권한 응답, 전파 실패, 미정리 표지, 잘못된 계보와 교체 실패 시 기존 링크 보존 통과.

## 5. Failures and diagnostics

초기 로컬 런타임에서 fetch 호출 수신 객체가 달라 503이 발생했다. 전역 함수를 직접 호출하도록 수정하고 수정 중 발생한 문법 오류도 바로잡았다. 표준 실행 환경과 workerd에서 각각 영향을 받은 경로를 확인했다.

## 6. Potential issues

독립 보안 검토 후 영속 로그 경로를 제거하고 미정리 표지와 완료 기록 다이제스트를 도입했다. DNS와 상태 저장소는 원자적으로 바뀌지 않는다. 외부 동시 편집은 운영 통제로 차단해야 한다. 앱 DB와 Terraform 변경은 없다.

## 7. Regression and residual risk

전체 회귀는 GitHub CI에 맡긴다. 실발급과 실제 로그 비노출, 서비스 관리자와 교체 도구의 실호스트 연동, 경보, 무료 한도, 원본 mTLS와 앱 전환 후 동작은 확인하지 않았다.

## 8. Artifacts

저장소의 `infra/cloudflare-dns/tests`와 [운영 절차](../infrastructure/gh-472-dns-runbook.md)를 참조한다. Miniflare 점검은 일회성 로컬 시험이다.

## 9. Reviewer checklist

- [x] 격리 시나리오와 보안 검토 사항 반영
- [ ] 최신 PR CI와 별도 검토
- [ ] 시험 환경 실증과 단계별 운영 변경 승인
