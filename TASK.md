# GitHub Issue #414 Task Contract

> Generated at: `2026-12-14T13:35:32+09:00`

## Work gate

- GitHub Issue: [#414 Infrastructure Apply 로그 식별자 보호](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/414)
- Branch: `ci/gh-414-protect-apply-logs` · Base branch: `main` (`origin/main` 6b35ea42)
- Project #141 · P0 · In Progress · Chore · Sprint 미지정. #413 D-8-R2 S3의 별도 보안 작업이다.
- 2026-12-14 사용자가 두 이슈 전환 후 로그 보호 구현과 State 설계 진행을 승인했다. 이번 CI 작업의 목적은 식별자 노출 방지다. 실환경 workflow 실행·AWS 변경·승인 규칙 변경은 승인하지 않았다.
- 2026-12-14 사용자가 기존 변수와 동일한 `TF_STATE_BUCKET`의 보호 환경 신규 등록, 커밋 및 기존 포크의 리뷰용 PR 게시를 추가 승인했다. 기존 Secret 덮어쓰기와 병합은 제외한다.

## Objective

사람이 실행하는 보호된 워크플로에서 Terraform 실행 메시지, 오류 및 출력값에 포함될 수 있는 식별자가 GitHub 로그에 기록되는 경로를 막는다. 고정한 단계명과 종료 코드로 성공·실패를 구분하고 검토한 해시 대조와 생성·수정·삭제 개수는 보존한다.

## Scope

- `.github/workflows/infrastructure-apply.yml`의 Terraform 초기화·Plan·해시 확인·집계·적용·수렴 확인·임시 파일 정리 단계의 출력만 보호한다. 두 출력 스트림 모두 원문을 공개하지 않는다. 버킷 입력은 기존 변수와 동일한 보호된 Secret을 요구한다. 등록은 기존 값을 그대로 전달하는 신규 등록 한 건으로 한정한다. 해시 계산은 기존과 동일하게 정규화한 resource_changes만 사용한다.
- `scripts/test-infrastructure-apply-logs.py`는 실제 workflow의 셸 단계를 임시 디렉터리에서 합성 프로그램과 결합해 검증한다. 테스트는 AWS·실제 Terraform·운영 비밀값 없이 실행한다.
- `.github/workflows/infrastructure-static.yml`에 이 테스트를 연결한다. 이슈와 관련된 문서, 실행 근거, 운영자 확인과 복구 안내는 이 파일 및 `docs/reports/infrastructure/gh-414-apply-logs.md`에 기록한다.

## Explicit exclusions

- 기존 감사 로그 수정·삭제, 실제 Plan·Apply·배포, State·IAM·Terraform 리소스·기존 backend 대상 변경.
- 기존 수동 트리거, 승인 문구, PR·커밋 검증, Environment·OIDC, 고정된 Plan 적용, 수렴 검증과 오류 종료 코드 완화. 원문 로그·임시 JSON을 아티팩트로 내보내지 않는다.
- 기존 변수와 비밀값 변경, 승인한 범위 외 Secret 등록, AWS 대상 변경, 병합.

## Ownership

| 범위 | 담당 | 검토 |
| --- | --- | --- |
| 계약·보고서 | 오케스트레이터 | 사용자 |
| 두 workflow와 테스트 | CI 실행 담당 | 별도 독립 검증 담당 |
| 실제 실행 승인과 운영 증거 | 사람 | 기존 보호 절차 |

## Existing user-owned changes

#413의 미커밋 계약과 설계서를 원래 작업 디렉터리에 보존했다. 별도 worktree에서 시작한 `git status --short`는 비어 있었다.

## Validation

- 합성 입력으로 정상·실패·불일치·부분 실패를 검증한다. 실패가 성공으로 바뀌거나 다음 단계로 진행되면 실패다. 원문·식별자·제어문·임시 산출물 잔존 여부도 확인한다.
- `python3 scripts/test-infrastructure-apply-logs.py`, `python3 scripts/validate-workflows.py`, `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check`를 실행한다.

## Completion criteria

- [x] [검증 보고서](docs/reports/infrastructure/gh-414-apply-logs.md)에 성공·실패·검증 단계의 민감정보 노출 경로와 통제 방법을 기록했다.
- [x] 합성 회귀 검사 9건과 독립 검증에서 기존 승인·해시·종료 코드 및 출력 보호를 확인했다.
- [x] #413의 운영 확인·복구 기준과 병합 전 보호 입력 준비 조건을 명시했다.
- [x] 보호 환경에 동일한 변수 값으로 Secret을 신규 등록하고 기존 변수와 승인자 설정 유지를 확인했다.
- [ ] 실행 시 Secret 일치 여부와 실제 GitHub 러너의 출력 보호는 운영 담당자가 확인한다. 이 확인 전까지 #413 S3는 열어 둔다.
