# GitHub Issue #413 Task Contract

> Generated at: `2026-12-14T13:18:30+09:00`
>
> 저장소 공통 계약은 `AGENTS.md`를 따른다.

## Work gate

- Title: `test-server 백신 SSM 연결 갱신 권한과 부분 적용 복구`
- GitHub Issue: [#413](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413)
- Project: Qello Backend Roadmap #141 · 초안 전환 항목 `PVTI_lADOBD3v1M4BfKwozhRNcAs` · P0 · In Progress · Infrastructure · Sprint 미지정
- Branch: `infra/gh-413-antivirus-association-permission`
- Base branch: `main` (분기 시 `6b35ea42`, 로컬 A 구현 전 `origin/main` `fa09a8a0`까지 fast-forward)
- DESIGN-ID: [D-8-R2](docs/reports/infrastructure/gh-413-D-8-R2.md) · Terraform · 위험도 HIGH
- 2026-12-14 이슈 전환과 설계·독립 검토 후 사용자가 “승인”으로 D-8-R2의 Apply 전용 단일 대상 권한 및 A/B 분리안을 승인했다. 승인 대상과 원문 해시는 설계서 §11에 기록했다.
- 2026-12-14 추가 승인 증거: “A단계 로컬 구현과 검증 승인, 실환경 차단 유지”. 보안·비용 독립 검토 조건을 적용해 설계 상태를 `APPROVED_FOR_BUILD`로 기록한다. D-8-R2 §9 A열의 로컬 구현·격리 검증만 해당한다.
- 2026-12-20 Byuntil이 A의 커밋·푸시·PR 생성을 승인했다. KiriKoo02의 작성자 확인과 PR 승인 전에는 병합하지 않고, D-8-R2 §12의 작업 시간 확정과 별도 승인 전에는 실환경 작업을 하지 않는다. B단계는 구현·검증·PR 리뷰의 사전 준비만 승인됐다.
- 2026-12-20 [D-8-R2 §12 rev 2 개정안](docs/reports/infrastructure/gh-413-D-8-R2.md#12-rev-2-개정안--2026-12-20)의 [승인을 요청](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413#issuecomment-7881030376)했고 Byuntil이 R1~R3·R5·R6을 [승인](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413#issuecomment-7881099685)했다. [R4](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413#issuecomment-7881123336)는 PR 작성 KiriKoo02, 승인·실행을 포함한 나머지 역할 Byuntil이며 작업 시간은 미정이다. 두 계정의 사용자가 서로 다르다고 Byuntil이 확인했다.
- [후속 작업 2건](docs/reports/infrastructure/gh-413-D-8-R2.md#project-141-후속-작업)을 #414(로그 보호), #415(State 삭제 권한 분리)로 전환했다. S2는 #413에서 추적한다.

## Objective

#412 적용 중 백신 문서만 2버전으로 갱신되고 association이 1버전에 남았다. Apply 역할이 의도한 EC2 한 대에 대해서만 연결 갱신에 필요한 권한을 얻도록 설계한다. 권한 변경과 백신 복구는 서로 다른 Plan과 승인으로 검증한다.

## Scope

- 문서는 이 계약, `docs/reports/infrastructure/gh-413-D-8-R2.md`, `docs/reports/infrastructure/gh-413-D-8-R2-build.md`, `docs/security/antivirus-operations.md`로 제한한다.
- 로컬 A: `infra/environments/dev/test-server/{antivirus-access,main}.tf`, `infra/modules/app-server/{antivirus,variables}.tf`, `infra/bootstrap/oidc.tf`(잘못된 설명 주석만), `infra/environments/dev/test-server/tests/antivirus-access.tftest.hcl` 및 `infra/modules/app-server/tests/antivirus.tftest.hcl`.
- 두 역할에 붙은 공유 정책, 기존 원격 backend와 보호된 적용 경로를 검토한다. #393·#411 설계의 인가 가정을 수정하고 영향을 기록한다.
- 최신 추적 소스와 승인 범위만 격리 사본에 포함한다. 기존 CLI 설정·자격 증명·초기화 파일·State·실제 변수 없이 backend 비활성화, 읽기 전용 잠금, 모의 공급자와 plan 전용 테스트로 검증한다.

## Explicit exclusions

- 무관한 역할의 권한 확대, IAM 신뢰 정책·승인 게이트 변경, 실계정 식별자·서버 주소·자격 증명 기록.
- 앱 배포, DB·네트워크·볼륨·검사 범위·백신 판정 변경. 기존 문서 삭제·재생성, 수동 AWS 수정.
- 이전 Plan·해시 재사용, refresh 생략, 대상 한정 실행, State 조작. 실환경 Plan은 기존 MFA 담당자, 적용은 사람이 보호된 GitHub Actions에서만 진행한다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 범위 및 D-8-R2 | 오케스트레이터 | 보안·비용 독립 검토 후 사람 승인 |
| A 로컬 Terraform·테스트 및 운영 절차 | 별도 실행 에이전트 | 구현자와 독립된 검증자 및 PR 리뷰 |
| 실제 Plan·적용·호스트 복구 | 권한을 가진 사람 | PR 최종 커밋 승인, Environment 승인, 단계별 증거 |

## Existing user-owned changes

작업 시작 시 `git status --short`는 비어 있었다. #411 브랜치는 보존했고 최신 `origin/main`에서 분기했다. 직전 브랜치의 계약은 Git 이력에 유지한다.

## Validation

설계 단계에서 이슈·브랜치·문서 일치, 두 검토 결과, 문서 링크 및 아래 저장소 검사를 확인한다.

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

A 로컬 추가 검사는 D-8-R2 §9의 Terraform fmt, backend 비활성화 init, validate, mock test, TFLint, Checkov 및 권한 검증을 따른다. 미실행은 성공으로 기록하지 않는다.

## Completion criteria

- [x] 권한 대안, 적용 경로와 복구 절차에 대한 설계 승인 증거를 남겼다(D-8-R2 §11).
- [ ] D-8-R2 §12에 따라 S1 예외(만료 2027-01-31)의 직전·직후 확인, S2 정책 원문 평가(A 전·B 전), S3 실제 로그 확인을 기록한다.
- [x] [A단계 로컬 구현·독립 검증](docs/reports/infrastructure/gh-413-D-8-R2-build.md)에서 단일 역할과 단일 EC2의 정책 범위, 연결 1 유지, 회귀·정적 검사를 확인했다.
- [ ] 보호된 환경에서 기존 권한과 합산해 비대상 인스턴스와 무관한 역할에 추가 권한이 없음을 확인한다.
- [ ] 각 PR에 @Byuntil과 @tkv00 리뷰를 요청하고 작성자가 아닌 지정 리뷰어의 최종 head 승인 등 저장소 규칙을 충족한다.
- [ ] 권한 반영 후 test-server의 새 Plan에는 연결 문서 버전 갱신 한 건만 남는다.
- [ ] 보호된 적용과 수렴 후 실제 2버전, 오류·감염 0, 새 clean·scan_last_ok, association Success 및 자원 관측값을 확인하고 #411에 연결한다.
