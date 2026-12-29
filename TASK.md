# GitHub Issue #456 Task Contract

> Generated at: `2026-12-29T16:47:22+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `기존 API 연결을 유지하는 전용 HTTPS 호스트 단계적 이전 설계`
- GitHub Issue: `#456`
- Branch: `infra/gh-456-api-host-migration`
- Base branch: `main`

## Objective

- #456에서 기존 연결을 보존하는 HTTPS 호스트 병행과 이전 순서를 검토한다.

## Scope

- DESIGN-GH-456-API 설계 문서, 격리 관찰, 검증 및 복구 조건

## Explicit exclusions

- Terraform 구현, 실제 서버·인증서·DNS 변경, 클라이언트 배포
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 설계 | 인프라 오케스트레이터 | 독립 보안·비용 검토와 사람 승인 |

## Existing user-owned changes

- origin/main 기준 별도 작업 트리에서 시작했다. 기존 트리의 사용자 파일은 수정하지 않았다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
git diff --check
```

## Completion criteria

- 필수 증빙과 위험을 기록하고 설계 PR을 제출한다. 미확정 조건은 구현 전에 해소한다.
