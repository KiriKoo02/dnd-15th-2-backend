# GitHub Issue #429 Task Contract

> Generated at: `2026-12-31T23:36:17+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `test-server DB 비밀번호 교체 변경 되돌리기`
- GitHub Issue: `#429`
- Branch: `infra/gh-429-revert-db-password`
- Base branch: `main` (`origin/main` `b392d625`)
- DESIGN-ID: `D-14`(적용 전 되돌림). 새 설계나 새 리소스는 없다.
- 되돌리기 결정: 2026-12-31 Byuntil 발언 `"#483 되돌린후에 실제 변경을 담은 PR 다시 올려줘 KiriKoo02가 PR 올리도록 하고 Byuntil이 승인할게"`. plan·적용·배포는 포함하지 않는다.

## Objective

승인 리뷰 없이 병합된 #483을 되돌린다. 같은 변경은 후속 PR에서 다시 검토받는다.

## Scope

- #483의 병합 커밋 `85c0dab8`이 바꾼 설계·계획·보고서, Terraform 입력, 배포 스크립트, README와 시험을 이전 상태로 되돌린다.
- #488이 `DbPasswordRotationIntegrationTest`에 더한 태그와 실행 잠금은 파일과 함께 지운다. 후속 PR에서 함께 복원한다.

## Explicit exclusions

- #488의 `deploymentTest` 분리와 나머지 두 배포 시험의 태그는 유지한다.
- 실제 비밀값 생성·등록·조회와 서버 접속. 사람이 직접 한다.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 되돌리기 커밋, 검증, PR 초안 | Claude 세션 | 사람 승인 |
| PR 작성자 확인 | KiriKoo02 | 변경 전체 직접 검토와 PR 댓글 |
| 최종 커밋 승인 | Byuntil | 작성자와 다른 사람 |

## Existing user-owned changes

- 최신 `origin/main` 기준 독립 worktree에 기존 변경 없음.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
terraform fmt -check -recursive
terraform init -backend=false
terraform validate
git diff --check
```

## Completion criteria

- `infra/`가 #483 병합 직전과 같다.
- #483 병합 직전과 다른 파일은 #488의 변경과 이 `TASK.md`뿐이다.
- 필수 검증이 통과한다.
