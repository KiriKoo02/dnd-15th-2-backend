# GitHub Issue #427 Task Contract

> Generated at: `2026-12-23T03:23:47+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `운영자 로그인·OTP·비밀번호 변경 웹 화면`
- GitHub Issue: `#427`
- Branch: `feat/gh-427-operator-login-web`
- Base branch: `main`
- Project: Qello Backend Roadmap #141 · P1 · In Progress · Feature · Sprint 미지정
- 이슈·범위 승인: 2026-12-23 Byuntil
- 테스트 계획 승인 상태: `APPROVED` — `TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB`(`docs/test-plans/gh-427-TEST-PLAN-GH-427-OPERATOR-LOGIN-WEB.md`), D1~D5 추천안. Byuntil 발언 `"#427 승인"` (2026-12-23T13:22:40+09:00)
- 소유 파일 표 승인 상태: `APPROVED` — 테스트 계획 §9.2의 13개 파일. 이 목록 밖의 파일을 고쳐야 하면 멈추고 보고한다.

## Objective

운영자가 브라우저에서 로그인, OTP 검증, 비밀번호 변경, 로그아웃을 마칠 수 있는 화면을 백엔드가 같은 도메인에서 제공한다.

## Scope

- 화면: 로그인(`GET /admin/login`), OTP, 비밀번호 변경, 로그인 완료. 기존 `/admin` 로그인 API를 호출하고 API 계약은 바꾸지 않는다.
- 안내: 로그인 실패, 5회 실패 잠금(423), 요청 한도(429), OTP 오류, 세션 만료, 비밀번호 작성 규칙, 90일 변경 주기.
- `SecurityConfiguration`: 화면과 정적 파일의 GET 경로만 인증 없이 연다. 나머지 권한 규칙은 그대로 둔다.
- 화면 응답에 CSP 등 보안 헤더를 적용한다. 외부 CDN과 새 프론트엔드 빌드 도구를 쓰지 않는다.
- 비밀번호와 OTP 코드는 URL, 브라우저 저장소, 로그에 남기지 않는다.

## Explicit exclusions

- 신고, 앱 버전 정책, 공지 등 운영자 관리 화면
- 접근 기록 조회 화면과 API, OTP 등록·재등록 화면
- 로그인 API, 세션 수명, 비밀번호 규칙 변경
- 운영자 시드 활성화(#428)
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Files | Owner | Required review |
| --- | --- | --- | --- |
| 작업 계약 | `TASK.md` | 오케스트레이터(Claude 세션) | 사용자 승인 |
| 테스트 계획 | `docs/test-plans/gh-427-*.md` | 구현 터미널 `t2z` | 사용자 승인 |
| 화면·정적 파일 | `src/main/resources/static/**` 또는 계획에서 정한 경로 | 구현 터미널 `t2z` | 독립 리뷰(Claude 세션) + PR 승인 |
| 화면 제공·보안 설정 | `src/main/java/com/dnd/qello/auth/web/**`, `src/main/java/com/dnd/qello/auth/config/SecurityConfiguration.java` | 구현 터미널 `t2z` | 독립 리뷰(Claude 세션) + PR 승인 |
| 테스트·보고서 | 계획에서 정한 `src/test/**`, `src/integrationTest/**`, `docs/reports/tests/gh-427-*.md` | 구현 터미널 `t2z` | 독립 리뷰(Claude 세션) + PR 승인 |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(`origin/main` `469d4611`에서 분기한 새 worktree).

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

## Completion criteria

- 인증 없이 열리는 새 경로는 로그인 흐름의 화면과 정적 파일뿐이고, 나머지 `/admin/**`, `/api/v1/operator/**`의 권한 규칙은 그대로다(통합 테스트).
- 로그인, OTP, 비밀번호 변경, 로그아웃이 CSRF 토큰과 재발급된 세션 쿠키로 이어진다(통합 테스트, 브라우저 확인).
- 비밀번호 변경이 필요한 세션은 변경을 마치기 전까지 다른 화면을 쓰지 못한다.
- 실패·잠금·요청 한도·OTP 오류·규칙 위반 안내가 화면에 나온다.
- 기존 접근 기록(#375)의 기록 대상과 내용이 바뀌지 않는다.
- Validation 명령이 통과한다.
