# GitHub Issue #458 Task Contract

> Generated at: `2026-12-29T17:02:22+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `전용 API 호스트 병행 구성과 TLS 전환 전 안전 검사 구현`
- GitHub Issue: `#458`
- Branch: `infra/gh-458-api-dual-host`
- Base branch: `main`

## Objective

- 기존 API 호스트를 유지하며 전용 호스트 병행 구성을 안전하게 준비한다.

## Scope

- DESIGN-GH-458-DUAL (상위 DESIGN-GH-456-API), TEST-PLAN-GH-458-TLS. 2026-12-29 사용자 승인에 따라 런타임의 병행 준비 검사, 구성 보존, 격리 검증만 구현한다.

## Explicit exclusions

- 서버 적용·실제 인증서 발급, 전환 명령 실행, 리소스·권한·DNS·클라이언트 변경, 구주소 해제
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 런타임·통합 시험·보고서 | 인프라 실행자 및 시험 실행자 | 독립 검증 및 사람 리뷰 |

## Existing user-owned changes

- 기존 작업 트리의 변경을 보존하고 전용 작업 트리의 깨끗한 브랜치에서 시작했다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
git diff --check
```

## Completion criteria

- 격리 시험과 기존 회귀 검사 후 실제 전환 차단 사유와 남은 위험을 보고한다.
