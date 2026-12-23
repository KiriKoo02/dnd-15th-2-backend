# GitHub Issue #428 Task Contract

> Generated at: `2026-12-23T03:23:48+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `test-server 운영자 시드 활성화와 TOTP secret 재발급(D-9 2단계)`
- GitHub Issue: `#428`
- Branch: `infra/gh-428-operator-seed-activation`
- Base branch: `main`
- Project: Qello Backend Roadmap #141 · P1 · In Progress · Infrastructure · Sprint 미지정
- 이슈·범위 승인: 2026-12-23 Byuntil
- DESIGN-ID: `D-11` · Terraform · 설계 상태 `APPROVED_FOR_BUILD` — `docs/reports/infrastructure/gh-428-D-11.md`, Byuntil 발언 `"D-11 추천안으로 승인"` (2026-12-23T13:22:40+09:00)
- 상위 설계: D-9(`docs/reports/infrastructure/gh-400-D-9.md`) H-4의 2단계
- 담당 변경: D-9 H-7의 TOTP 등록 운영자와 후속 이슈 담당을 `@tkv00`에서 `@Byuntil`로 바꾼다(2026-12-23 Byuntil 승인). 새 TOTP secret의 복구본 보관과 분실·노출 때의 DB 재등록 작업도 Byuntil이 맡는다. DB 작업은 실행할 때마다 별도 승인을 받는다.
- OTP 암호화 key 교체(D-11 개정 1): Byuntil이 `"승인"`으로 범위 추가를 승인했다(2026-12-23T13:41:23+09:00). 새 원본·복구본·SSM은 시드 활성화 배포 전에 사람이 대조한다. 이 key의 복구본 보관 담당은 @tkv00에서 Byuntil로 바꾼다(2026-12-23 Byuntil 결정).
- 테스트 계획 승인 상태: `APPROVED` — `TEST-PLAN-GH-428-OPERATOR-SEED-ACTIVATION`, Byuntil 발언 `"#428 테스트 계획 승인"` (2026-12-23T13:33:33+09:00). 구현·시험은 별도 터미널의 실행 에이전트, 독립 검증은 오케스트레이터 세션이 맡는다. 계획 §9의 파일 6개와 보고서 2개만 수정한다.

## Objective

D-9 2단계에 따라 test-server에 운영자 한 명을 시드로 만들고, 재발급한 TOTP secret으로 OTP를 등록할 수 있게 한다.

## Scope

- `operator_seed_totp_secret_version`의 1 고정 제한 변경과 version 상향
- 초기 비밀번호 재발급: `operator_seed_password_version`도 같은 방식으로 올린다(D-11 승인으로 범위에 추가)
- OTP 암호화 key 교체: `operator_otp_current_key_id_version`, `operator_otp_current_key_base64_version`도 1에서 2로 올린다(D-11 개정 1). 등록된 운영자가 0명일 때만 적용한다.
- 배포 runtime 상수 `QELLO_AUTH_OPERATOR_SEED_ENABLED`를 `true`로 변경
- TOTP secret 분실·노출 때의 DB 재등록 절차 정의와 합성 값 시험(SEC-D9-04)
- 배포 fixture 테스트와 `infra/environments/dev/test-server/README.md` 갱신

## Explicit exclusions

- 3단계 시드 비활성화, 비밀 파라미터 제거(완료 후 14일 이내 별도 이슈)
- 운영자 등록 뒤의 OTP key 회전과 previous 슬롯, 운영(prod) 환경
- IAM 권한과 조회 대상 파라미터 확대
- 실제 비밀값 생성·등록·조회. 사람이 직접 한다.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Files | Owner | Required review |
| --- | --- | --- | --- |
| 작업 계약 | `TASK.md` | 오케스트레이터(Claude 세션) | 사용자 승인 |
| 설계 보고서 | `docs/reports/infrastructure/gh-428-D-11.md` | 설계 터미널 `omo-428-plan` | 사용자 설계 승인 |
| 구현·테스트 파일 | 설계에서 확정 | 설계 승인 뒤 지정 | 독립 리뷰(Claude 세션) + PR 승인 |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(`origin/main` `469d4611`에서 분기한 새 worktree).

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
- IAM 권한과 조회 대상 파라미터가 늘지 않는다.
- 정적 검사와 배포 fixture 테스트가 통과한다.
- 사람이 실행한 plan에 인스턴스 교체·삭제가 없다.
- #427 배포 뒤 보호된 workflow로 적용하고, HTTPS에서 OTP 로그인과 비밀번호 변경에 성공한다.
- 3단계 이슈를 만들고 기한을 정한다.
