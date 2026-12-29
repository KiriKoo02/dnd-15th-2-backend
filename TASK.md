# GitHub Issue #466 Task Contract

> Generated at: `2026-12-29T20:54:29+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `infra: 모바일 API의 Cloudflare 보호 전환과 직접 연결 복구 설계`
- GitHub Issue: `#466`
- Branch: `infra/gh-466-api-edge-design`
- Base branch: `main`

- Design ID: `DESIGN-GH-466-EDGE`

## Objective

- API 주소와 인증을 유지하는 단계적 보호 전환 조건을 설계한다.

## Scope

- 인증서 갱신, 신뢰 경계, 비용, 격리 시험과 복구 계획

## Explicit exclusions

- 실제 DNS 변경, 배포, 인증서 발급과 앱 수정
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 인프라 설계 | 설계 담당 | 독립 보안·비용 검토 및 사람 승인 |

## Existing user-owned changes

- 최신 원격 기준의 새 작업 트리에 기존 변경 없음.

## Validation

```bash
./harness check
git diff --check
```

## Completion criteria

- 설계 보고서와 후속 중단 조건을 리뷰하고 구현 승인 여부를 구분한다.
