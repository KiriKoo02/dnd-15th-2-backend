# GitHub Issue #462 Task Contract

> Generated at: `2026-12-29T19:16:46+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `단일 TLS 설정 재게시 방지와 마운트 복구 사전 진단`
- GitHub Issue: `#462`
- Branch: `infra/gh-462-caddy-mount-guard`
- Base branch: `main`

## Objective

- 동일한 TLS 설정의 재게시로 마운트가 분리되는 것을 방지하고 복구 전후를 진단한다.

## Scope

- DESIGN-GH-462-GUARD와 DESIGN-GH-460-MOUNT, TEST-PLAN-GH-462-MOUNT. 기존 런타임과 격리 시험, 운영자용 절차를 작성한다.

## Explicit exclusions

- 실제 서버·인증서·DNS·자원·권한 변경, 재시작, 운영 라우팅, 구현 PR 병합.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 런타임, 시험, 보고서 | 구현·시험 담당 | 독립 검증, 사람 승인 |

## Existing user-owned changes

- 변경 사항이 없는 별도 작업 트리에서 시작했다.

## Validation

```bash
git diff --check
```

변경된 동작을 격리 검증하며 사용자 요청에 따라 전체 회귀 검사는 CI에서 실행한다.

## Completion criteria

- 합성 시험과 독립 검토를 기록하고 실제 변경 전 중단·복귀 기준을 문서화한다.
