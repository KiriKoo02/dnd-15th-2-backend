# GitHub Issue #468 Task Contract

> Generated at: `2026-12-29T21:19:02+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `infra: API 단독 TLS 구성과 프록시 신뢰 경계 및 인증서 복구 지원`
- GitHub Issue: `#468`
- Branch: `infra/gh-468-api-edge-guard`
- Base branch: `main`

- Design ID: `DESIGN-GH-468-EDGE` (DESIGN-GH-466-EDGE, #467)

## Objective

- 모바일 API 전용 인증서와 신뢰 경계를 격리 환경에서 검증한다.

## Scope

- 앱 서버 초기화 템플릿, 인증서 교체 도구와 배포 검사, 통합 시험 및 절차서

## Explicit exclusions

- 서버·DNS·IAM 변경, 인증서 실발급, 앱 수정, 리소스 추가·교체 및 배포
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 런타임과 운영 도구 | 인프라 구현 | 독립 검증 |
| 배포와 복구 시험 | 통합 시험 담당 | 독립 검증 |

## Existing user-owned changes

- 최신 원격 기준 독립 작업 트리에 기존 변경 없음.

## Validation

```bash
./harness check
./gradlew integrationTest --tests "*PushSecretDeploymentIntegrationTest*"
git diff --check
```

## Completion criteria

- 기존 설정 보존과 신규 모드의 실패·복귀 조건을 검증하고 남은 적용 조건을 명시한다.
