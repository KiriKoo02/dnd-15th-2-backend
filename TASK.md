# GitHub Issue #452 Task Contract

> Generated at: `2026-12-29T15:23:22+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `위치 갱신 좌표로 표시 국가 판별`
- GitHub Issue: `#452`
- Branch: `feat/gh-452-presence-country`
- Base branch: `main` (`origin/main` `b4adc1f3`)
- Project: Qello Backend Roadmap #141 · P1 · Todo · Feature
- 브랜치 생성과 테스트 계획 작성 요청: 2026-12-29 Byuntil
- 테스트 계획: `docs/test-plans/gh-452-TEST-PLAN-GH-452-PRESENCE-COUNTRY.md` (2026-12-29 Byuntil 승인, D1~D6 권장안 확정)
- 구현 승인: 2026-12-29 Byuntil
- 병합·배포 승인: 없음. 병합하면 test-server에 자동 배포되므로 따로 승인받는다.

## Objective

매칭에 쓰는 좌표로 국가를 판별해 질문과 답변의 표시 국가를 위치와 맞춘다.

## Scope

- 좌표로 국가 코드(ISO 3166-1 alpha-2)를 찾는 컴포넌트와 국가 경계 데이터를 서버에 추가한다. 좌표를 외부 API로 보내거나 DB에 평문으로 넘기지 않는다(ADR-0009).
- `DirectionPresenceService.update`가 판별한 국가를 `active_user_presence.coarse_region_code`에 저장한다.
- 국가를 찾지 못하거나 `region_code`에 없으면 `user_account.coarse_region_code`를 저장한다.
- 데이터 모델 문서와 API 설명에 지역 코드의 바뀐 의미를 적고, 경계 데이터의 출처·버전·라이선스를 기록한다.

## Explicit exclusions

- 도시 단위 표시, 국가별 매칭 제한, 안드로이드의 국가 코드 표시 방식
- DB 스키마 변경, 기존 질문과 답변의 지역 코드 수정
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 계약, 테스트 계획 | Claude 세션 | 사람 승인 |
| 소스, 테스트, 경계 데이터, 문서 | Claude 세션 | 독립 검토, PR 승인 |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(`origin/main`에서 분기한 새 worktree).

## 병합 조건

- 위치로 판별한 국가를 다른 사용자에게 표시하는 것이 위치 약관에 포함되는지 사람이 확인한다. 현재 `UNKNOWN`이다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

## Completion criteria

- 서울, 도쿄, 뉴욕 좌표를 KR, JP, US로 판별한다.
- 국경 근처, 섬, 날짜변경선 좌표의 판별 결과가 테스트 계획의 기대값과 같다.
- 바다 위 좌표는 계정의 국가로 저장되고 위치 갱신이 성공한다.
- 가입 국가와 위치가 다르면 새 질문과 답변의 지역 코드가 위치 기준 국가다.
- 판별 실패 시 로그와 오류에 좌표가 없다.
- 판별 시간과 메모리 사용량을 테스트 보고서에 기록한다.
- Validation 명령이 통과한다.
