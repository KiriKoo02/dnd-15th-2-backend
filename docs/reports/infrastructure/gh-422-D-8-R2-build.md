# #422 백신 연결 갱신 B단계 구현·검증 보고서

2026-12-20 · [#422](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/422) · [작업 계약](../../../TASK.md) · [D-8-R2](gh-413-D-8-R2.md) §9 B열, §12 · 위험도 HIGH

**로컬 구현과 검증은 PASS, 병합과 적용은 보류다.** [PR #421](https://github.com/dnd-side-project/dnd-15th-2-backend/pull/421)은 2026-12-20 병합됐지만 적용 전이다. 적용과 수렴, 로그 확인, 정책 재평가가 끝나야 진행할 수 있다. 백신은 아직 복구되지 않았다.

## 변경 범위

| 경로 | 변경 |
| --- | --- |
| `infra/modules/app-server/antivirus.tf` | 연결이 Terraform이 만든 최신 문서 버전을 따르도록 되돌렸다. 임시 사전조건과 검증용 출력을 제거했다. |
| `infra/modules/app-server/variables.tf`, `infra/environments/dev/test-server/main.tf` | 버전 1 고정 입력과 호출을 제거했다. 두 파일은 #421 이전과 같다. |
| `infra/modules/app-server/tests/antivirus.tftest.hcl` | 임시 고정 시험 8건을 제거했다. 최신 버전 참조와 단일 대상 시험은 유지한다. |
| `infra/environments/dev/test-server/tests/antivirus-access.tftest.hcl` | 연결 1 유지 단언만 제거했다. 권한 범위 시험 9건은 유지한다. |
| `TASK.md`, `docs/security/antivirus-operations.md` | #422 계약과 운영 절차 링크 |

#413의 권한 정책은 바꾸지 않았다. 문서가 버전 2이고 연결이 1인 상태에서 예상하는 실제 변경은 연결의 문서 버전 1 → 2 한 건이며, 실제 Plan으로 확인하지 않았다.

## 검증 증거

PR #421의 커밋(병합된 `main`과 파일 내용이 같다)에 이번 변경을 더한 격리 사본에서 AWS 자격 증명, 운영 변수, State 없이 실행했다.

| 항목 | 결과 |
| --- | --- |
| Terraform 1.17.3 | `fmt` 통과. 6개 디렉터리에서 backend 비활성화·잠금 읽기 전용 `init`과 `validate` 통과. 잠금 파일 무변경 |
| 모의 시험 | test-server 9건, app-server 4건 통과. 모두 `command = plan` |
| TFLint 0.64.0 / Checkov 3.3.9 | 6개 디렉터리 통과 / 536건 통과, 실패 0건, 기존 제외 9건 |
| 오류 주입 | 버전 1 고정, 버전 참조 삭제, 호출부의 임시 입력 재추가, EC2 와일드카드 네 가지 모두 실패로 검출 |
| 독립 검증 | 구현자와 별도인 검증자가 제거 범위와 `fmt`·`validate`·모의 시험 13건을 다시 확인했다. 변형 9건을 모두 실패로 검출했다. TFLint와 Checkov는 다시 실행하지 않았다. |
| 저장소 검사 | 병합된 `main` 기준으로 `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과. 단위 2,065건, 통합 1,143건, Java 규칙 26건에서 실패와 건너뜀이 없다. 단위 시험은 같은 날 같은 작업 폴더에서 통과한 결과를 Gradle이 재사용했다. 첫 실행의 통합 시험 137건 실패는 Docker가 꺼져 있었기 때문이며, Docker를 켜고 다시 실행해 통과했다. |

## 병합·적용 전 확인

1. 병합된 `main` 기준으로 필수 검사와 최종 커밋 승인을 받는다. KiriKoo02가 변경 전체를 직접 검토하고 PR 댓글로 확인한다.
2. #413 A의 적용과 수렴, 로그 확인, 정책 원문 재평가가 끝난 뒤에만 병합한다.
3. 새 Plan에 연결 버전 1 → 2 외의 변경이 있거나 연결이 이미 2이면 중단한다. 최신 문서가 2인지 확인하던 임시 사전조건이 사라지므로, 문서가 3으로 갱신되거나 연결의 새 버전이 미확정으로 표시되지 않는지 사람이 직접 확인한다.
4. A의 적용 단계가 끝난 시각부터 60분 안에 실행한다. 50분까지 해시 검토가 끝나지 않으면 실행하지 않는다.
5. 중단과 복구는 D-8-R2 §8과 §12.6을 따른다. 새 정기 검사와 이후 예약 판정이 성공할 때까지 복구 완료로 기록하지 않는다.
