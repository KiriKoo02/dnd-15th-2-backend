# Infrastructure Design Report: DESIGN-GH-472-DNS

> Created at: `2026-12-29T22:23:28+09:00`
> GitHub Issue: `#472`
> Status: APPROVED_FOR_BUILD — apply disabled

## 1. 승인 범위

**APPROVED_FOR_BUILD** — #471의 승인 커밋 `6e9f8203`과 #472 후속 구현·격리 검증에 대한 요청자 승인을 근거로 한다. [전체 설계](gh-469-DESIGN-GH-469-DNS.md)의 대안, 보안·비용, 승인 및 중단 기준을 따른다.

## 2. 추적표

| 설계 요구 | 산출물 | 검증 |
| --- | --- | --- |
| 인증용 TXT, 요청 서명과 중복 방지 | 전용 Worker와 작업 상태 | 인증 실패·경합·응답 유실 |
| 인증과 정리 | Certbot 후크 | 도메인과 작업 소유권·전파 실패 |
| 갱신과 복구 | 배포 후크 및 예약 절차 | 후보 보존·교체 실패 처리 |
| 운영 제약 | 시험 및 절차서 | 실발급 전 중단 조건과 복구 |

## 3. 제약

변경 경로는 infra/cloudflare-dns와 승인 문서에 한정한다. AWS 리소스와 Terraform 변경이 없어 plan 및 apply 대상은 없다. #470의 검증된 교체 도구 설치가 실제 적용의 선행 조건이다. 위험도 HIGH, 운영 전환 BLOCKED. 실운영 설정은 기존 경로를 유지한다.
