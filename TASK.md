# GitHub Issue #422 Task Contract

> Generated at: `2026-12-20T14:40:32+09:00`
>
> 저장소 공통 계약은 `AGENTS.md`를 따른다.

## Work gate

- Title: `test-server 백신 SSM 연결을 문서 버전 2로 갱신`
- GitHub Issue: [#422](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/422)
- Project: Qello Backend Roadmap #141 · 초안 전환 항목 `PVTI_lADOBD3v1M4BfKwozhTJ-IE` · P0 · In Progress · Infrastructure · Sprint 미지정
- Branch: `infra/gh-422-antivirus-association-version`
- Base branch: `main`. 선행 [PR #421](https://github.com/dnd-side-project/dnd-15th-2-backend/pull/421)의 커밋 위에서 시작했고, 2026-12-20 #421 병합 뒤 `origin/main` `b916e193`으로 fast-forward했다.
- DESIGN-ID: [D-8-R2](docs/reports/infrastructure/gh-413-D-8-R2.md) §9 B열과 §12 · Terraform · 위험도 HIGH
- 2026-12-20 Byuntil이 R5에서 B의 구현·검증·PR 리뷰를 A 적용 전에 준비하도록 [승인](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413#issuecomment-7881099685)했고, 같은 날 이슈 전환과 로컬 구현을 승인했다.
- 병합·실환경 Plan·적용은 승인되지 않았다. #413 A의 적용과 수렴, 로그 확인, 정책 재평가가 끝난 뒤 별도로 승인받는다.

## Objective

#413에서 추가한 권한으로 백신 연결을 문서 버전 1에서 2로 갱신해 정기 검사를 복구한다.

## Scope

- 임시 버전 고정 제거: `infra/environments/dev/test-server/main.tf`, `infra/modules/app-server/{antivirus,variables}.tf`
- 시험 정리: `infra/modules/app-server/tests/antivirus.tftest.hcl`, `infra/environments/dev/test-server/tests/antivirus-access.tftest.hcl`
- 문서: 이 계약, `docs/reports/infrastructure/gh-422-D-8-R2-build.md`, `docs/security/antivirus-operations.md`

## Explicit exclusions

- #413의 권한 정책과 사전조건, 공유 정책, 역할 신뢰, 승인 절차 변경
- 백신 명령·검사 범위·일정 변경, 8080 차단, 앱 배포, 수동 AWS 변경
- 이전 Plan·해시 재사용, 대상 한정 실행, State 조작, 실계정 식별자 기록

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 로컬 Terraform·시험·문서 | 실행 에이전트 | 독립 검증 |
| PR 작성자 확인 | KiriKoo02 | 변경 전체 직접 검토 후 PR 댓글 |
| PR 승인, 실제 Plan·적용·호스트 확인 | Byuntil | 최종 커밋 승인, Environment 승인, 단계별 증거 |

## Existing user-owned changes

별도 작업 폴더에서 분기했고 시작 시 `git status --short`는 비어 있었다. #413과 #418 작업 폴더는 바꾸지 않았다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

Terraform은 D-8-R2 §9의 fmt, backend 비활성화 init, validate, 모의 시험, TFLint, Checkov를 격리 사본에서 실행한다.

## Completion criteria

- [x] 임시 입력·분기·사전조건·검증용 출력과 관련 시험을 제거하고 최신 버전 참조를 복원한다.
- [x] Terraform 정적 검사와 모의 시험, 저장소 검사, [독립 검증](docs/reports/infrastructure/gh-422-D-8-R2-build.md)을 통과한다.
- [ ] 병합된 `main` 기준으로 필수 검사와 최종 커밋 승인을 A 적용 전에 받는다.
- [ ] A 적용·수렴, 로그 확인, 정책 재평가 뒤 새 Plan에 연결 버전 1 → 2 변경 한 건만 있음을 확인한다.
- [ ] 적용 후 문서·연결 2, 새 정기 검사의 오류·감염 0건, 새 clean·scan_last_ok, 예약 판정 Success와 자원 관측값을 기록한다.
