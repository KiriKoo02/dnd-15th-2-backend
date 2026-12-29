# GitHub Issue #460 Task Contract

> Generated at: `2026-12-29T18:59:44+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `기존 연결을 유지하는 Caddy 파일 마운트 복구와 재발 방지 설계`
- GitHub Issue: `#460`
- Branch: `infra/gh-460-caddy-mount-recovery`
- Base branch: `main`

## Objective

- 기존 HTTPS 연결을 유지할 수 있는 마운트 복구 조건을 정리한다.

## Scope

- DESIGN-GH-460-MOUNT, 합성 호스트 격리 검증과 보안·비용 검토.

## Explicit exclusions

- 서버·인프라·DNS·인증서·배포·앱 변경, 실제 전환, 재시작과 구현.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 복구 설계와 격리 관찰 | 설계 담당 | 독립 보안·비용 검토와 사람 승인 |

## Existing user-owned changes

- 깨끗한 전용 작업 트리에서 시작했으며 기존 작업은 보존했다.

## Validation

```bash
git diff --check
```

합성 TLS 연결 분기·복귀 관찰과 문서 검사만 수행한다. 사용자 요청으로 중복 로컬 전체 시험은 생략하며 프로젝트 검사는 GitHub CI에서 수행한다.

## Completion criteria

- 원인, 재발 방지, 격리 관찰, 중단·복귀 기준 및 미확정 사항을 기록한다.
