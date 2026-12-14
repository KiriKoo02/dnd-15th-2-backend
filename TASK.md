# GitHub Issue #411 Task Contract

> Generated at: `2026-12-13T23:21:04+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `test-server 백신 정기 검사 Access denied와 미검사 영역`
- GitHub Issue: `#411`
- Branch: `infra/gh-411-clamav-scan-access-denied`
- Base branch: `main` (`origin/main` `cc1d106f`)
- IaC: Terraform (SSM 문서 내용 `configure.sh`만 변경, AWS 리소스 추가·삭제 없음)
- DESIGN-ID: `D-8-R1` (D-8 #393·#396 개정 설계) — `docs/reports/infrastructure/gh-411-D-8-R1.md`
- 설계 승인 상태: `APPROVED_FOR_BUILD`. 2026-12-14 사용자가 실측 반영과 G-H 진행을 요청하고, 두 후속 초안 등록 후 G-H 구현 및 로컬 검증까지 진행하는 범위에 “진행해”로 승인했다(D-8-R1 rev 3 §12). PR·배포·apply는 포함하지 않는다.
- GitHub Project #141 후속 초안: H-4 경로 분리 `PVTI_lADOBD3v1M4BfKwozhRHKO8`, H-3 이미지 보관과 디스크 점검 `PVTI_lADOBD3v1M4BfKwozhRHKQM`.

## Objective

- test-server ClamAV 정기 검사(`qello-clamscan.service`)가 root 전용 경로 약 7,900건을 `Access denied`로 검사하지 못해 매번 종료 코드 2로 끝나는 문제를 해결한다.
- 검사 범위를 숨기거나 줄이지 않고 association(`…-antivirus`)이 Success, `qello-av-status`의 `scan_last_ok`가 기록되는 상태로 만든다.

## Scope

- D-8-R1 §15에 변경 전 실측을 기록하고 댓글의 일회성 fdpass 대안과 G-H를 비교한다. 호스트의 별도 권한 비교에서 접근 거부 7,950건이 0건으로 줄었다. 변경 후 전체 검사 결과는 미확인이다.
- `infra/modules/app-server/antivirus/configure.sh`의 정기 검사 unit과 의도 주석에만 G-H를 적용한다. 비root 사용자·단일 capability·검사 범위·판정·자원 제한은 유지한다.
- `infra/modules/app-server/tests/antivirus.tftest.hcl`에서 SSM 문서에 들어가는 검사 unit 전체와 작성 횟수를 검증한다.
- `docs/security/antivirus-operations.md` §2.1·2.5·2.6에 보호 설정, 실패 진단, 실측·증빙 절차를 반영한다.
- `docs/reports/infrastructure/gh-411-D-8-R1-build.md`에 구현·검증·미확인 항목을 기록한다.

## Explicit exclusions

- 관리자 PC 백신과 신고서 캡처 작업.
- 실시간 감시(on-access scan) 도입.
- 루트 볼륨 확장, 8080 차단 등 다른 test-server 변경.
- 운영 환경(C7) 백신 구성.
- 판정에서 종료 코드 2를 허용하는 방식(대안 C) — `AGENTS.md` 2.3 검증 실패 suppress 금지에 따라 채택하지 않는다.
- IAM 권한 변경.
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다. apply는 보호된 `Infrastructure Apply` workflow 수동 실행으로만 한다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Files | Owner | Required review |
| --- | --- | --- | --- |
| 작업 계약·범위 | `TASK.md` | 오케스트레이터 | 사용자 |
| 설계 보고서 | `docs/reports/infrastructure/gh-411-*.md` | 인프라 오케스트레이터 (`/harness-infra-design`) | 사람의 설계 승인 (`APPROVED_FOR_BUILD`) |
| Terraform·SSM 구성 스크립트 | `infra/modules/app-server/antivirus/configure.sh` | 인프라 실행 에이전트 (`/harness-infra-build`) | 독립 검증 + PR 승인(@Byuntil 또는 @tkv00, PR 작성자 제외) |
| Terraform 테스트 | `infra/modules/app-server/tests/antivirus.tftest.hcl` | 인프라 실행 에이전트 (`/harness-infra-build`) | 독립 검증 + PR 승인 |
| 운영 문서 | `docs/security/antivirus-operations.md` | 인프라 실행 에이전트 (`/harness-infra-build`) | PR 승인 |

## Existing user-owned changes

- 브랜치 생성 시점은 clean이었다. 이번 검토 시작 시 기존 `TASK.md` 변경과 미추적 D-8-R1 설계 초안이 있어 보존하고 해당 문서에 이어서 기록했다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
terraform fmt -check -recursive
terraform init -backend=false
terraform validate
terraform test
```

## Completion criteria

- 설계 보고서가 `APPROVED_FOR_BUILD`이고 사람의 승인 증거가 있다.
- G-H 동일 샌드박스·더미 시그니처로 정상 exit 0, 탐지 exit 1, 각각 예상 검사·탐지 수 일치 및 전체 오류 0건을 확인한다.
- `terraform fmt -check -recursive`, `terraform validate`, `terraform test` 통과.
- apply 후 `sudo systemctl start qello-clamscan.service` 1회 실행 결과 `qello-av-status`의 `scan_last_result`가 `clean`이고 `scan_last_ok`가 기록된다.
- apply 후 association 재실행 결과가 Success다.
- 검사 중 `systemctl status`와 실제 `ControlGroup`의 `memory.peak`·스왑·회수 이벤트, 검사 소요 시간과 오류 합계, 06시 판정 전 완료 여부를 설계 보고서에 기록한다.
- IAM 권한 변경이 없다.
- PR 리뷰 요청(@Byuntil, @tkv00). @tkv00 부재 기간(2027-01 초까지)에는 @Byuntil이 아닌 팀원이 PR을 작성하고 @Byuntil이 승인한다.
- apply는 보호된 `Infrastructure Apply` workflow 수동 실행으로만 한다.
