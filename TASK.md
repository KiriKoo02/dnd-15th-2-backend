# GitHub Issue #464 Task Contract

> Generated at: `2026-12-29T20:03:11+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `앱 시작 응답에서 약관 세 문서의 공개 상세 링크 제공`
- GitHub Issue: `#464`
- Branch: `fix/gh-464-terms-web-links`
- Base branch: `main`

## Objective

- 앱 약관 화면에서 각 상세 문서를 열 수 있도록 개발 프로필의 URL을 채운다.

## Scope

- 세 공개 링크와 실제 프로필 바인딩 검증

## Explicit exclusions

- 동의 버전, 시행일, 재동의 규칙 및 API 형식 변경
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 개발 설정 | 구현 담당 | 백엔드 리뷰 |
| 바인딩 | 통합 시험 담당 | 시험 리뷰 |

## Existing user-owned changes

- 새 작업 트리에 기존 변경 없음.

## Validation

```bash
./harness check
./gradlew integrationTest --tests '*SignupTermsConsentIntegrationTest.profileFilesBindCurrentVersions'
git diff --check
```

## Completion criteria

- 링크 매핑과 동의 설정 보존을 검증하고 전체 회귀는 CI에서 실행한다. 웹 전환 전 병합을 보류한다.
