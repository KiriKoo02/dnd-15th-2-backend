# GitHub Issue #474 Task Contract

> Generated at: `2026-12-29T23:41:19+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `infra: HTTPS 전용 서버의 DNS 인증 전파 확인 설계`
- GitHub Issue: `#474`
- Branch: `infra/gh-474-dns-over-https`
- Base branch: `main`

- Design ID: `DESIGN-GH-474-DOH`

## Objective

- 기존 HTTPS 송신 정책에서 인증 TXT 전파를 확인할 방법을 설계한다.

## Scope

- Worker 작업 소유권 대조와 두 재귀 DNS 확인, 실패·정리·복구 기준

## Explicit exclusions

- 구현, 실제 발급, 프록시 변경, 서버 및 AWS 변경
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 인프라 설계 | 설계 담당 | 독립 보안·비용 검토 및 사람 승인 |

## Existing user-owned changes

- 원격 main에서 분리한 작업 트리에 사용자 변경 없음.

## Validation

```bash
./harness check
git diff --check
```

## Completion criteria

- 설계 문서와 독립 검토 결과를 PR에 제출하고 구현 승인을 기다린다.
