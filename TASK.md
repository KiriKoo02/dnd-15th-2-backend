# GitHub Issue #435 Task Contract

> Generated at: `2026-12-23T22:01:55+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `위치정보 이용·제공사실 확인자료 자동 기록`
- GitHub Issue: `#435`
- Branch: `feat/gh-435-location-usage-record`
- Base branch: `main` (`origin/main` `7cae3f99`)
- Project: Qello Backend Roadmap #141 · P1 · In Progress · Feature · Sprint 미지정
- 이슈·착수 승인: 2026-12-23 Byuntil. 시작 요청에 적힌 번호는 `#434`였으나 이미 병합된 PR이라 #435로 진행한다.
- 테스트 계획 승인 상태: `APPROVED` — `TEST-PLAN-GH-435-LOCATION-USAGE-RECORD` 개정 1의 추천안, Byuntil 발언 `"둘 다 승인"` (2026-12-23T22:57:16+09:00). 계획 §5의 파일만 수정한다. `DevProfileBootIntegrationTest.java`는 Byuntil 발언 `"시험 파일 추가 승인"` (2026-12-23T23:07:24+09:00)으로 §5에 추가했다.
- 커밋·PR·병합 승인: 구현과 독립 검증 결과를 보고한 뒤 Byuntil 발언 `"#435 병합까지 승인"` (2026-12-23T23:38:14+09:00). 병합하면 dev에 자동 배포되고 V42가 적용된다.
- 미결정: `제공받는 자`에 기록할 값. Byuntil이 비워 두기로 했다(2026-12-23). 값을 추측해 넣지 않는다.

## Objective

위치정보를 이용하거나 제공한 사실을 확인자료로 자동 기록하고 6개월 이상 보존한다.

## Scope

- 확인자료 테이블을 Flyway 마이그레이션으로 추가한다. 이용자 식별값, 취득경로, 제공 서비스, 제공받는 자, 이용 일시를 저장한다.
- 위치 갱신으로 좌표를 받을 때 기록한다. 미리보기 요청자, 신규 발송의 발신자, 매칭으로 확정된 수신자도 한 행씩 기록한다. 선정되지 않은 비교 대상은 기록하지 않는다.
- 기록은 추가만 하고 앱에 수정 경로를 두지 않는다. 계정을 삭제해도 보관 기간 동안 남긴다.
- 보관 기간이 지난 행을 자동으로 파기한다.
- 확인자료를 저장하지 못하면 위치정보 처리도 성공하지 않게 한다.

## Explicit exclusions

- 본인의 이용·제공사실 열람과 통보 기능, 운영자 조회 화면과 공개 조회 API
- 운영자 접근 기록(#375)과 좌표 파기 정책 변경
- 확인자료와 로그에 좌표, 이름, 전화번호를 남기지 않는다.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 계약, 검토 | 오케스트레이터(Claude 세션) | 사람 승인 |
| 테스트 계획 | 계획 터미널 `omo-435-plan` | 사람의 계획 승인 |
| 구현·테스트 | 구현 터미널 `omo-435-impl` | 독립 검증, PR 승인 |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(`origin/main`에서 분기한 새 worktree).

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

## Completion criteria

- 좌표를 받은 요청마다 확인자료가 기록되고, 거부된 요청은 기록되지 않는다(통합 테스트).
- 확인자료를 저장하지 못하면 위치정보 처리도 성공하지 않는다(통합 테스트).
- 확인자료와 로그에 좌표가 남지 않는다(통합 테스트).
- 계정이 삭제돼도 보관 기간 안의 확인자료가 남고, 기간이 지난 행만 파기한다(통합 테스트).
- 개발 서버에서 실제 기록을 조회할 수 있다.
- Validation 명령이 통과한다.
