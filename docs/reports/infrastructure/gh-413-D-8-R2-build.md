# #413 백신 연결 복구 A단계 구현·검증 보고서

2026-12-14 · [#413](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413) · [GH-413](../../../TASK.md) · [D-8-R2](gh-413-D-8-R2.md) · 위험도 HIGH

**로컬 구현과 검증은 PASS, 실제 적용은 작업 시간 확정과 별도 승인 대기다.** 백신은 복구되지 않았다. 아래 2026-12-14 결과 이후의 변경과 재검증은 [2026-12-20 재검증](#2026-12-20-재검증)에 기록했다. 마지막 관측에서 SSM 문서는 2, 연결은 1이었고 백신 검사는 오류로 종료됐다. 이번 작업으로 서버 설정과 검사 결과는 바뀌지 않았다.

## 변경 범위

브랜치는 `infra/gh-413-antivirus-association-permission`, 기준 커밋은 `fa09a8a0eaab9fbc82db026c57e49526f87ea952`다. 이 보고서의 검사는 커밋 전 작업 트리를 대상으로 했다.

| 경로 | 변경 |
| --- | --- |
| `infra/environments/dev/test-server/antivirus-access.tf` | 보호된 Apply 역할에만 단일 인라인 정책을 선언했다. 현재 계정과 모듈의 EC2 한 대를 참조해 서울 리전의 대상에 `ssm:UpdateAssociation`만 허용한다. |
| `infra/environments/dev/test-server/main.tf` | A에서 기존 연결 1을 유지해 IAM 전파 전 SSM 변경을 방지한다. |
| `infra/modules/app-server/variables.tf`, `antivirus.tf` | 기본값은 최신 문서다. 임시 입력은 백신을 사용하는 지정 dev 서버의 1만 허용하며 최신 문서가 2인지 확인한다. 호출부의 고정 누락을 감지하려고 자식 모듈에 검증용 출력을 추가했다. 루트 출력에는 노출하지 않는다. |
| `infra/bootstrap/oidc.tf` | 명시한 EC2에 대한 인가 설명만 정정했다. 주석을 제외한 코드가 기준 커밋과 일치한다. |
| `infra/environments/dev/test-server/tests/antivirus-access.tftest.hcl`, `infra/modules/app-server/tests/antivirus.tftest.hcl` | 정책 전체, 단일 대상, 임시 버전, 기본 동작과 허용하지 않는 입력을 검증한다. |
| `TASK.md`, `docs/reports/infrastructure/gh-413-D-8-R2.md`, 이 보고서, [운영 절차 §2.5~2.6](../../security/antivirus-operations.md) | 승인 경계, 단계별 중단 조건, 검사 완료와 예약 판정 시점을 구분했다. |

## 검증 증거

기준 커밋의 추적 파일과 승인된 Terraform·시험 파일 7개를 격리 사본에 넣었다. 기존 초기화 디렉터리, 운영 변수, State, AWS 자격 증명과 사용자 CLI 설정을 가져오지 않았다. 모의 AWS 공급자와 합성 입력으로만 `command = plan`을 실행했다.

| 항목 | 결과 |
| --- | --- |
| Terraform 1.17.3 | `fmt -check -recursive infra` 통과. 잠금 파일이 있는 6개 디렉터리에서 `init -backend=false -input=false -lockfile=readonly`와 `validate` 통과. 잠금 파일 무변경 |
| TFLint 0.64.0 | 같은 6개 디렉터리 통과 |
| Terraform 모의 시험 | test-server 9건, app-server 12건 통과. 실패·건너뜀 0건 |
| Checkov 3.3.9 | 기준 527건 통과에서 변경 후 536건 통과. 양쪽 실패 0건, 기존 CI 제외 9건 유지. 외부 가이드 매핑 조회 시 TLS 인증서 검증 경고가 양쪽에서 발생했다. 인증서 검증을 해제하지 않았다. |
| 저장소 검사 | `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과. Gradle은 기존 결과를 재사용했다. |

`./harness infra-build --id D-8-R2`는 현재 CLI에서 지원하지 않아 종료 코드 2를 반환했다. 위 검사를 개별 실행했다. Conftest, Infracost, terraform-docs는 저장소에 구성된 검사 경로가 없어 실행하지 않았다.

| 공급자 잠금 파일 위치 | AWS 공급자 | SHA-256 |
| --- | --- | --- |
| test-server | 6.57.1 | `cae430f2d73b5801824589bbbaa93699ccbc93f57e2b150e959903f4a391713b` |
| bootstrap | 6.57.1 | `e856b99b1460e4b58b47bf96ef57e016a4ab21a777aea11fbdb80b12207275e7` |
| app-server 단독 시험 | 6.64.0 | `22d2f1d8361a9fed31e855021ba7d7ee2659a3fe11c95399221682078632978b` |

### 독립 검증과 한계

구현자와 별도인 검증자가 세 변경 디렉터리의 초기화·검증, 전체 포맷과 모의 시험 21건을 재실행했다. 초안에서 다른 프로젝트·서버도 모듈에 임시 버전을 지정할 수 있음을 발견했다. 입력 검증을 보완한 뒤 다른 프로젝트·서버·환경·리전, 백신 비활성화와 잘못된 버전이 거부됐다.

- 두 합성 계정·인스턴스 조합에서 실제 생성한 정책 JSON과 연결 대상을 대조했다. 공유 정책에 변경이 없고 추가 정책의 역할·동작·대상이 각각 하나였다.
- 격리 사본에서 동작 와일드카드, EC2 와일드카드, 다른 역할, Allow 문장 추가, 호출부 고정 누락을 하나씩 주입했다. 정상 원본은 통과했고 다섯 변형 모두 단언 실패로 검출했다.
- EC2 ID가 미확정이면 정책 단언이 실패했다. 최신 문서 버전만 미확정이면 Terraform이 사전조건 평가를 보류해 시험이 통과할 수 있다. 실제 연결 1과 최신·기본 문서 2를 독립적으로 확정하지 못하면 중단한다. 이미 2인 연결은 되돌리지 않는다.

## 2026-12-20 재검증

임시 분기의 재검토 기한을 2026-12-15에서 2026-12-31로 고쳤다. 바뀐 것은 `test-server/main.tf`와 `app-server/antivirus.tf`의 주석 한 줄씩이며 Terraform 동작은 같다. 작업일이 이 기한을 넘기면 다시 정한다.

HEAD `fa09a8a0`의 추적 파일과 승인된 파일 7개만 격리 사본에 넣고, AWS 자격 증명, 운영 변수, State 없이 실행했다.

| 항목 | 결과 |
| --- | --- |
| Terraform 1.17.3 | `fmt` 통과. 6개 디렉터리에서 backend 비활성화·잠금 읽기 전용 `init`과 `validate` 통과. 잠금 파일 무변경 |
| 모의 시험 | test-server 9건, app-server 12건 통과. 모두 `command = plan` |
| TFLint 0.64.0 | 6개 디렉터리 통과 |
| Checkov 3.3.9 | 536건 통과, 실패 0건, 기존 제외 9건 |
| 저장소 검사 | `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과. Java 변경이 없어 Gradle은 2026-12-14 시험 결과(단위 2,065건·통합 1,143건·규칙 26건, 실패 0건)를 재사용했고 새로 실행하지 않았다. |

이번에는 별도 검증자에게 다시 맡기지 않았다. 독립 검증 결과는 주석을 고치기 전의 2026-12-14 코드에 대한 것이다.

## 외부 반영 전 확인

> 아래 S1~S3의 진행 조건은 [D-8-R2 §12](gh-413-D-8-R2.md)의 승인된 개정으로 대체됐다. 원래 조건은 이력으로 남긴다.

실환경 Plan·Apply, State 접근, 호스트 변경 및 재검사는 이번 구현 범위에서 실행하지 않았다. Plan 해시, State serial과 실환경 생성·수정·교체·삭제 수는 미확정이다. A의 허용 범위는 인라인 정책 생성 1건, 수정·교체·삭제와 출력 변경 각 0건이다. 기존 자원 유지 가정에서 예상 월 고정비 증분은 0 USD이며 사용량 비용은 미확정이다.

1. **S1** — 두 역할 모두 State 본문·버전 삭제가 거부되고 정상 잠금 해제는 허용되는지 비파괴적 증거로 확인한다.
2. **S2** — 독립 검증자가 기존 정책과 합산한 실효 권한, 동일 이름 정책의 부재와 소유권을 검토한다. 실행 담당자와 대리자, 변경 동결 기간, 중단 시한과 권한 회수 결정자를 확정한다. 코드의 임시 분기 재검토 기한은 2026-12-31이다.
3. **S3** — 보호 환경에서 성공·실패 로그의 식별자 및 민감정보 보호 증거를 독립 검토한다. 검증만을 위한 Apply는 금지한다.

세 항목과 별도 승인을 확보하기 전에는 미게시 상태를 유지한다. A의 보호된 적용과 수렴 후 실효 권한을 다시 확인한다. B는 별도 이슈와 승인으로 임시 입력·분기·검증용 출력을 제거하고 연결 1 → 2만 검토한다. 중단 시 [설계 §8](gh-413-D-8-R2.md)의 회수 절차를 따른다. 새 검사에서 오류·감염 0건, 종료 코드 0, 새 clean·scan_last_ok와 이후 예약 판정 Success를 확인할 때까지 #411 복구 완료로 기록하지 않는다.
