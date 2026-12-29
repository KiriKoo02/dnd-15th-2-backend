# Infrastructure Design Report: DESIGN-GH-476-DOH

> Created at: `2026-12-29T23:45:41+09:00`
> GitHub Issue: `#476`
> Status: APPROVED_FOR_BUILD — apply disabled

## 1. 승인 범위

**APPROVED_FOR_BUILD** — #475의 승인 커밋 `2e4f42ab`과 #476 후속 구현·격리 검증에 대한 요청자 승인을 근거로 한다. [전체 설계](gh-474-DESIGN-GH-474-DOH.md)의 대안, 보안·비용, 승인 및 중단 기준을 따른다.

## 2. 추적표

| 설계 요구 | 산출물 | 검증 |
| --- | --- | --- |
| 읽기 전용 verify, 요청 서명과 중복 방지 | 전용 Worker와 작업 상태 | 인증 실패·경합·응답 유실 |
| 직접 조회 보존과 이중 HTTPS 확인 | Certbot 후크 | 도메인과 작업 소유권·전파 실패 |
| 응답 검증 | 고정 제공자와 제한 시간 | 잘림·별칭·오염·캐시 불일치 차단 |
| 운영 제약 | 시험 및 절차서 | 실발급 전 중단 조건과 복구 |

## 3. 제약

변경 경로는 infra/cloudflare-dns와 승인 문서에 한정한다. AWS 리소스와 Terraform 변경이 없어 plan 및 apply 대상은 없다. #470의 검증된 교체 도구 설치가 실제 적용의 선행 조건이다. 위험도 HIGH, 운영 전환 BLOCKED. 실운영 설정은 기존 경로를 유지한다.
