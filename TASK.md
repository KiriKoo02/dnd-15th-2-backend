# GitHub Issue #472 Task Contract

> Generated at: `2026-12-29T22:23:28+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `infra: Cloudflare DNS 인증 중계와 공인 인증서 갱신 후크 구현`
- GitHub Issue: `#472`
- Branch: `infra/gh-472-cloudflare-dns-hooks`
- Base branch: `main`

- Design ID: `DESIGN-GH-472-DNS` (#471, DESIGN-GH-469-DNS)

## Objective

- 앱 요청과 분리된 Cloudflare DNS 인증과 공인 인증서 갱신 절차를 구현한다.

## Scope

- infra/cloudflare-dns의 Worker·Certbot 후크·예약 갱신·격리 시험 및 운영 문서

## Explicit exclusions

- 운영 DNS·자격·서버 변경과 실발급, 유료 리소스, 앱 수정, Terraform 변경
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 인증 중계 | Worker 담당 | 독립 보안 검토 |
| 발급과 교체 | 후크 담당 | 독립 검증 |
| 격리 시험 | 시험 담당 | 결과 검토 |

## Existing user-owned changes

- 최신 원격 기준 독립 작업 트리에 기존 변경 없음.

## Validation

```bash
./harness check
node --test infra/cloudflare-dns/tests/*.test.mjs
python3 -B -m unittest discover -s infra/cloudflare-dns/tests
git diff --check
```

## Completion criteria

- 승인한 격리 시나리오와 후속 적용 조건을 보고하고 CI에서 전체 회귀를 확인한다.
