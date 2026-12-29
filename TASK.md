# GitHub Issue #453 Task Contract

> Generated at: `2026-12-29T16:04:10+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `웹 소개·약관 정적 페이지 배포와 기존 API 경로 분리 설계`
- GitHub Issue: `#453`
- Branch: `infra/gh-453-web-static-delivery`
- Base branch: `main`

## Objective

- #453의 웹 정적 경로 분리안과 API 보호 조건을 문서화한다.

## Scope

- DESIGN-GH-453-WEB 설계, 보안·비용 검토, 수용·복구 기준

## Explicit exclusions

- 인프라 코드 변경, 배포 권한 부여 및 서버 변경
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 설계 | 인프라 오케스트레이터 | 독립 검토와 사람 승인 |

## Existing user-owned changes

- 독립 작업 트리는 시작 시 깨끗했다. 기존 트리의 로컬 변경은 유지한다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
git diff --check
```

## Completion criteria

- 변경 위험, 미확정 입력, 검증과 롤백 조건을 기록해 설계 PR로 제출한다.
