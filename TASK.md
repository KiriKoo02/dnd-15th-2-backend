# GitHub Issue #419 Task Contract

> Generated at: `2026-12-14T15:03:56+09:00`

## Work gate

- GitHub Issue: [#419 Infrastructure Apply 실행 전 승인 커밋과 S3 백엔드 검증 강화](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/419)
- Branch: `ci/gh-419-verify-apply-target` · Base branch: `main` (`origin/main` 9ff858c0)
- Project #141 · P0 · In Progress · Chore · Sprint 미지정. [#418](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/418) D-11 §9 단계 0.
- 2026-12-14 사용자가 초안 전환·CI 사전 검사 강화 구현·독립 검증을 승인했다. 이후 같은 이슈의 커밋·포크 푸시·리뷰용 PR 생성을 추가 승인했다. 실제 인프라·승인 규칙 변경과 실행은 제외한다.

## Objective

기존 보호된 수동 실행에서 AWS 인증 전에 기본 브랜치와 검토한 머지 커밋, 리뷰 이력, 대상 루트와 S3 backend를 대조한다. 준비되지 않은 bootstrap을 거부한다. 기존 승인·해시·실패 판정과 #414 로그 보호를 유지한다.

## Scope

- 신뢰한 기본 브랜치의 검사 스크립트를 사용하고 승인한 머지 SHA의 파일은 실행하지 않고 읽는다. 입력을 셸 코드에 직접 삽입하지 않는다. 실행 직전에도 승인된 SHA·대상 경로·소스 일치를 확인한다.
- 기존 dev/storage 및 dev/test-server 루트만 허용한다. 루트 직속 HCL의 단일 S3 선언, 정확한 키, 암호화·잠금과 고정 속성을 검증한다. 문서·예시·주석·하위 폴더, 잘못된 경로, 심볼릭 링크, 중복·override·미지원 형식·미확정 설정은 거부한다.
- GitHub 리뷰를 끝까지 조회하고 최신 head 기준의 기존 비작성자 승인 규칙을 보존한다. 불완전한 응답·조회 실패·취소·변경 요청을 통과시키지 않는다.
- 합성 테스트와 CI 검사를 추가하고 운영자 확인, 한계, 실패 복구 절차를 기록한다.

## Ownership

| 범위 | 파일 및 검토 |
| --- | --- |
| 승인·실행 경계 | `.github/workflows/infrastructure-apply.yml`, `.github/workflows/infrastructure-static.yml`, `scripts/verify-infra-approvals.py`, `scripts/test-infra-approvals.py` |
| 루트 검증 | `scripts/confirm-infra-apply.py`, `scripts/test-infra-apply-target.py`, 필요 시 `scripts/infra-guard-requirements.txt` |
| 문서 | 이 계약, `docs/reports/infrastructure/gh-419-apply-preflight.md` |
| 검증 | 각 CI 실행 담당자의 자체 검사와 별도 검증자의 변경 파일 대조·회귀 검사 |

## Explicit exclusions

- AWS 접근·변경, 실환경 Plan·Apply·배포·워크플로 실행, State 조회 및 조작, Terraform 소스·backend·IAM·Environment·CODEOWNERS·Ruleset 변경.
- 기존 승인 우회, 부정확한 성공 처리, 식별자·토큰·비밀값·원문 로그 출력. 기존 감사 기록 변경.
- bootstrap 허용, 실제 IAM 조건 해결 선언, 권한 변경, PR 병합.

## Existing user-owned changes

#413·#418 작업은 원래 디렉터리에 보존했다. 신규 worktree 분기 전 `git status --short`는 비어 있었다.

## Validation

합성 자료만 사용한다. 두 정상 루트와 #418의 12개 반례, 경로 이탈·심볼릭 링크·머지 커밋 불일치·전체 리뷰 조회·실패·로그 비노출을 검증한다. 실제 AWS와 Terraform을 실행하지 않는다.

```bash
python3 scripts/test-infra-apply-target.py
python3 scripts/test-infra-approvals.py
python3 scripts/test-infrastructure-apply-logs.py
python3 scripts/validate-workflows.py
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

## Completion criteria

- [x] 승인된 소스·실행 대상과 허용할 두 루트의 구성이 일치해야 다음 단계로 진행한다.
- [x] 불완전한 승인·검사 결과는 실패하며, 기존 #414 보호 절차와 승인 게이트를 유지한다.
- [x] 합성 검증, 독립 검토, 운영 한계와 복구 기준을 [보고서](docs/reports/infrastructure/gh-419-apply-preflight.md)에 기록했다.
