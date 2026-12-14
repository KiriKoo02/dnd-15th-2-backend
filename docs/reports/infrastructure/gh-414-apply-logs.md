# Infrastructure Apply 로그 보호 검증 보고서

> 2026-12-14 · [#414](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/414) · `ci/gh-414-protect-apply-logs` · 기준 `6b35ea42`
>
> [작업 계약](../../../TASK.md) · [#413의 S3 조건](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/413) · 실제 적용 미실행

## 1. 변경 범위

직전 성공 실행의 최종 출력과 #412 실패 메시지에 서버·연결 식별자가 포함됐다. 출력 변수를 민감하게 표시해도 진행 메시지와 공급자 오류는 남을 수 있다. [보호 워크플로](../../../.github/workflows/infrastructure-apply.yml)의 Terraform 단계에서 공개 가능한 출력만 남겼다.

| 구간 | 기록하는 정보 | 차단하거나 보존하는 내용 |
| --- | --- | --- |
| 초기화 | 단계명, 설정 불일치 시 고정 문구와 실패 상태 | 버킷 값을 셸 본문에 삽입하지 않는다. 누락·불일치 시 초기화 전에 중단한다. |
| Plan 생성·적용·수렴 확인 | 실행 단계와 종료 상태 | 표준 출력·오류 원문을 공개하지 않는다. 수렴 검사 종료 코드 2도 실패다. |
| 검토 해시 | 일치 여부 또는 실패한 도구명·코드 | 기존 `jq -S '.resource_changes'`와 끝 개행을 유지한다. 불일치 시 적용하지 않는다. |
| 집계 | 생성·변경·삭제 개수 또는 고정 오류 | 세 정수로 제한한다. 교체 한 건은 기존대로 생성과 삭제에 각각 포함한다. |
| 정리 | 단계 상태 | 원문과 정규화 JSON은 디스크에 쓰지 않는다. 바이너리 Plan은 보호된 권한으로 만들고 기존 `always()` 단계에서 정리한다. |

수동 트리거, guard 전체, PR·확인 문구·머지 커밋 검증, Environment, OIDC, 적용 대상, 수렴 확인을 유지한다. 원본 감사 이력은 변경하지 않았다. 상세 경고와 공급자 오류 원문을 공개 로그에서 볼 수 없으므로 장애 시 실행 단계, 종료 코드, 승인된 읽기 전용 환경에서 확인한 상태를 대조한다. 원문을 다시 출력하거나 파일로 올리지 않는다.

## 2. 보호 입력 설정 및 운영자 확인

1. 해당 Environment 관리자는 기존 Actions 변수 `TF_STATE_BUCKET`의 승인된 값을 보호된 환경에서 확인한다. 원본은 저장소에 남기지 않는다.
2. 저장소 Settings → Environments → `infrastructure-apply` → Environment secrets에서 **동일한 이름과 값의 Secret**을 준비한다. 기존 Actions 변수는 유지한다. 저장소·조직 동명 Secret과 Environment 변수의 가림 여부도 확인한다. 권한 있는 담당자가 값과 대상의 동일성을 검증한다.
3. GitHub는 [설정되지 않은 Secret을 빈 문자열로 취급](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)한다. [문자열 비교는 대소문자를 구분하지 않으므로](https://docs.github.com/en/actions/reference/workflows-and-actions/expressions) 셸에서 버킷 입력의 소문자 형식도 확인한다. 기존 변수와의 비교 결과만 전달하고, 값이 없거나 일치하지 않으면 실패시킨다. 리전은 기존 AWS 자격 증명 단계가 설정하는 `AWS_REGION`을 사용한다.
4. 2026-12-14 14:11 KST 사용자 승인 후 대상 Environment와 저장소에 같은 이름의 Secret이 없음을 확인하고 기존 변수 값을 표준 입력으로 전달해 Environment Secret을 신규 등록했다. 최초 저장 시각과 갱신 시각 일치, 원래 변수 유지 및 승인자 규칙 존재를 확인했다. Secret 원문은 다시 읽을 수 없어 실제 일치 판정은 실행 시에 수행한다. 기존 backend의 버킷·키와 IAM은 변경하지 않았다.

## 3. 검증

[합성 테스트](../../../scripts/test-infrastructure-apply-logs.py)는 실제 YAML의 마지막 7개 셸 본문을 읽는다. 임시 디렉터리에 테스트 전용 프로그램을 만들고, 실행 환경에서 AWS 자격 증명과 실제 Terraform 실행 경로를 제외한다. [정적 검사 workflow](../../../.github/workflows/infrastructure-static.yml)에도 연결했다.

| 검사 | 결과 |
| --- | --- |
| Python 3.13 · PyYAML 6.0.3 합성 검증 | 9건 통과. 정상 실행, 실제 해시 입력 형식과 숫자 집계, 잘못된 backend 값, 해시 불일치, 각 단계 실패, 수렴 실패, 손상된 JSON, 하위 도구 실패와 출력 형식 검증을 포함한다. |
| 독립 이중 실패 재현 | 잘린 JSON과 첫 명령 실패가 동시에 발생하면 원래 코드 37이 5로 바뀌었다. 파이프라인별 종료 코드를 즉시 확인하도록 고쳤다. 해시·집계 양쪽에서 37 및 추가 시험 83이 유지됨을 확인했다. |
| 셸·워크플로 | 7개 셸 ShellCheck, 두 YAML actionlint 1.7.12 및 저장소 workflow 정책 검사 통과. 기존 보호 단계와 권한 설정은 동일했다. |
| 도구 안전성 | 최초 합성 테스트 개발 중 임시 심볼릭 링크에 쓰기가 시도돼 OS가 거부했다. 테스트는 이후 링크를 먼저 제거하고 새 파일만 배타적으로 생성한다. 시스템 jq 서명과 재검증 전후 jq·rm·sha256sum 해시가 정상임을 확인했다. |
| 저장소 검사 | `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과. JUnit XML 기준 단위 2,065건·통합 1,143건·규칙 26건에 실패·건너뜀 0건. 통합 검사는 실행했고 단위·규칙 검사는 Gradle 캐시 결과다. |

## 4. 잔여 위험과 복구

- 실제 GitHub 러너의 Secret 마스킹, AWS 인증·초기화 및 AWS 적용은 실행하지 않았다. 추가 AWS 리소스나 Terraform 코드 변경은 없다. 합성 검사는 기존 실환경 확인을 대체하지 않는다.
- #413 S3 종료 전에는 승인된 경로의 검증 증거가 필요하다. 실제 Secret 값이나 실패를 유발하는 AWS 변경을 시험 자료로 쓰지 않는다. 합성 성공·실패 모두에서 로그와 실행 프리앰블에 식별자가 없는지, 보호 설정이 유지됐는지 독립 검토한다. 별도 승인된 정상 작업이 있으면 실제 출력도 값의 노출 여부만 확인한다.
- 초기화 전 실패 시 먼저 보호 입력의 등록 범위를 점검한다. 실행 도중 실패하면 부분 적용 가능성을 먼저 확인한다. 재시도 전 새 Plan과 승인이 필요하다. 로그 노출이 의심되면 추가 실행을 보류하고 감사 기록을 보존한다. 기존의 원문 출력으로 되돌리지 않고 별도 검토 PR로 안전하게 수정한다.
- 기존 원격 backend 검사에서 문서 예시가 일치할 수 있다는 #415의 지적은 별도 범위다. 이번 변경은 승인·검사 규칙을 수정하지 않으며 bootstrap 적용 근거로 사용할 수 없다.
