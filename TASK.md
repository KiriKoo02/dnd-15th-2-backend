# GitHub Issue #429 Task Contract

> Generated at: `2026-12-23T13:51:06+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `test-server access token 서명 키·FCM 발송 계정 키·DB 비밀번호 교체`
- GitHub Issue: `#429`
- Branch: `infra/gh-429-secret-rotation`
- Base branch: `main` (`origin/main` `7cae3f99`, #428 병합 커밋)
- Project: Qello Backend Roadmap #141 · P0 · In Progress · Infrastructure · Sprint 미지정
- 이슈 생성 승인: 2026-12-23 Byuntil. 설계 착수 승인: 2026-12-23T13:51:35+09:00 Byuntil
- DESIGN-ID: `D-12` · Terraform · 설계 상태는 A(서명 키·FCM 키) `APPROVED_FOR_BUILD`(Byuntil, 2026-12-23T15:58:12+09:00), B(DB 비밀번호) `DRAFT`. B는 별도 승인 전 구현하지 않는다.
- 테스트 계획 승인 상태: A `APPROVED` — `TEST-PLAN-GH-429-AUTH-FCM-ROTATION`, Byuntil 발언 `"#429 테스트 계획 승인"` (2026-12-23T16:07:11+09:00). #428 적용·배포·인수를 2026-12-23에 마쳐 A 구현을 시작한다.
- 사람 인수 방법 변경 승인: Byuntil 발언 `"확인 방법 변경 승인"` (2026-12-24T00:32:26+09:00). 질문 제안 결과 알림과 Android 에뮬레이터로 확인한다.
- 커밋·PR 생성 승인: A 구현과 독립 검증 결과를 보고한 뒤 Byuntil 발언 `"둘 다 승인"` (2026-12-23T22:58:00+09:00). plan·적용·배포는 포함하지 않는다.
- 교체 사유와 실제 값은 저장소·이슈·PR에 적지 않는다.

## Objective

test-server의 앱 access token 서명 키, dev FCM 발송 서비스 계정 키, DB 비밀번호를 새 값으로 바꾸고 옛 값을 쓸 수 없게 한다.

## Scope

- A: `auth_token_secret`, `push_fcm_credential_json`의 `value_wo_version` 상향과 새 값 적용 절차
- B(별도 승인 전 구현 금지): `db_password` 교체 절차
- 새 값의 `infrastructure-apply` Environment secret 등록과 저장소 수준 secret 제거 순서
- B: PostgreSQL 역할 비밀번호 변경과 배포의 순서, 실패 때 복구 방법
- 옛 값이 든 보관 세트로의 rollback 제한
- 필요한 runtime·테스트·README 변경(설계에서 확정)

## Explicit exclusions

- 좌표 key, push token 암호화 key와 fingerprint key(#430)
- 운영자 시드 비밀과 OTP 암호화 key(#428)
- 운영(prod) 환경
- 실제 비밀값 생성·등록·조회, Firebase 콘솔과 DB 작업. 사람이 직접 한다.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 계약, 검토 | 오케스트레이터(Claude 세션) | 사람 승인 |
| 설계 보고서 | 설계 터미널 `omo-429-plan` | 사람의 설계 승인 |
| 구현·테스트 | 구현 터미널 `omo-429-impl` | 독립 검증, PR 승인 |
| 비밀값 발급, plan·적용·배포, DB·Firebase 작업 | Byuntil | 작성자가 아닌 PR 승인, Environment 승인 |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(`origin/main`에서 분기한 새 worktree).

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

- 설계 상태가 `APPROVED_FOR_BUILD`이고 사람의 승인 증거가 있다.
- 사람이 실행한 plan이 대상 SSM 파라미터의 제자리 갱신만 포함한다.
- 배포 뒤 옛 access token이 거절되고 재로그인이 된다. push 발송이 성공하고 옛 FCM 키가 폐기됐다. 옛 DB 비밀번호로 접속할 수 없다.
- 결과는 성공 여부와 날짜만 기록한다.
