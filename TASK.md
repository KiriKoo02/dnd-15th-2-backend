# GitHub Issue #469 Task Contract

> Generated at: `2026-12-29T22:02:30+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `infra: Cloudflare 단독 DNS-01 인증과 갱신 권한 분리 설계`
- GitHub Issue: `#469`
- Branch: `infra/gh-469-cloudflare-dns-auth`
- Base branch: `main`

- Design ID: `DESIGN-GH-469-DNS`

## Objective

- 외부 DNS 위임을 보류하고 공인 인증서 갱신 권한을 앱 서버에서 분리한다.

## Scope

- 전용 Worker의 고정 TXT 처리, 권한과 비용, 앱 검증과 복구 조건

## Explicit exclusions

- 서버 및 DNS 변경, 토큰 발급, 유료 서비스, 운영 적용
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| DNS 인증 설계 | 설계 담당 | 독립 보안·비용 검토 및 사람 승인 |

## Existing user-owned changes

- 최신 원격 기준 새 작업 트리에서 기존 변경 없음.

## Validation

```bash
./harness check
git diff --check
```

## Completion criteria

- 위험과 후속 검증 조건을 설계 PR에서 검토하고 실환경 적용을 분리한다.
