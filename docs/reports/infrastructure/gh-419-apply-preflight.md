# Infrastructure Apply 사전 검증 결과

> 2026-12-14 · [#419](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/419) · `ci/gh-419-verify-apply-target` · 기준 `9ff858c0`
>
> [작업 계약](../../../TASK.md) · [#418](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/418) D-11 단계 0 · [#414 로그 보호](gh-414-apply-logs.md)

## 1. 적용 범위

**로컬 구현 및 독립 검증 PASS. bootstrap은 차단을 유지한다.** 실제 AWS 인증, Terraform 실행, State 조작, 배포, GitHub 설정 변경은 수행하지 않았다. 허용 대상은 다음 두 개다.

| 루트 | 정확히 일치해야 할 키 |
| --- | --- |
| `infra/environments/dev/storage` | `environments/dev/storage/terraform.tfstate` |
| `infra/environments/dev/test-server` | `environments/dev/test-server/terraform.tfstate` |

[보호 워크플로](../../../.github/workflows/infrastructure-apply.yml)는 기본 브랜치의 수동 실행 여부와 활성화 설정, PR 번호·머지 SHA·Plan 해시 형식을 먼저 확인한다. 입력은 셸 본문에 직접 넣지 않는다. 기존 확인 문구와 지정된 비작성자 승인 조건을 유지한다.

1. 실행 시작 시 기본 브랜치의 커밋을 검증 코드로 고정한다. [승인 검사](../../../scripts/verify-infra-approvals.py)는 [GitHub 리뷰](https://docs.github.com/en/rest/pulls/reviews#list-reviews-for-a-pull-request)를 페이지당 100건씩 끝까지 읽는다. 작성자가 아닌 지정 리뷰어의 최신 리뷰가 해당 PR의 최종 head를 승인했는지 확인한다. 응답 오류·누락·중복·비정규 시각은 거부한다.
2. 확인된 머지 SHA를 별도 경로에 체크아웃한다. [대상 검사](../../../scripts/confirm-infra-apply.py)는 그 경로의 코드를 실행하지 않는다. Git 루트·HEAD·작업 트리를 확인하고 infra 아래 추적된 심볼릭 링크와 서브모듈, 미추적·무시 파일이 있는 트리를 거부한다.
3. 루트 직속 HCL의 구문 트리에서 S3 블록이 하나인지 확인한다. 승인 키와 `encrypt = true`, `use_lockfile = true`만 리터럴로 허용한다. 동적 값·추가 설정·cloud·중복·[override](https://developer.hashicorp.com/terraform/language/files/override)·자동 변수·보이지 않는 .tf·미지원 JSON·구문 오류는 차단한다. 비어 있지 않은 공급자 잠금 파일을 요구한다.
4. 검증한 커밋·Git 트리·경로를 다음 작업에 넘긴다. Environment 승인 이후 AWS 인증 전에 기본 브랜치와 실행 시작 시점의 tip, 실제 HEAD·트리·경로와 작업 트리 상태를 다시 대조한다. 대기 중 기본 브랜치가 이동하면 재검토가 필요하다.

수동 트리거와 입력 이름, 작업별 권한, 보호 Environment, 기존 OIDC·Terraform 설정, #414의 해시·집계·적용·수렴·정리 단계는 유지했다. 검증용 checkout과 Python 설정은 검토한 Action SHA로 고정했다. 파서는 [버전별 휠 해시](../../../scripts/infra-guard-requirements.txt)를 검사하며 소스 빌드를 허용하지 않는다.

## 2. 실행 증거

| 검사 | 판정 |
| --- | --- |
| [대상 회귀 검사](../../../scripts/test-infra-apply-target.py) | 8건 PASS. D-11의 12개 반례, 잘못된 경로·커밋, 심볼릭 링크, 숨은 선언, 누락·공백·링크 잠금 파일을 포함한다. |
| [승인 및 workflow 검사](../../../scripts/test-infra-approvals.py) | 9건 PASS. 101·201번째 리뷰, 뒤늦은 승인 취소·변경 요청, 불완전한 페이지, 잘못된 사용자·커밋·시각, 기본 브랜치 이동과 실행 대상 불일치를 포함한다. |
| 별도 얕은 checkout | 기준 커밋에서 두 dev 루트 통과. bootstrap, 하위 모듈, 다른 SHA, 변형 경로, 미추적·무시 설정은 거부했다. |
| [#414 회귀 검사](../../../scripts/test-infrastructure-apply-logs.py) | 합성 프로그램만 검색되는 환경에서 9건 PASS. 실제 Terraform 호출은 없었다. |
| 의존성과 CI | Python 3.13 격리 환경에서 고정 해시 설치·pip check 및 Linux x86_64용 휠 다운로드 통과. actionlint 1.7.12와 저장소 workflow 검사 11개 통과. [정적 검사](../../../.github/workflows/infrastructure-static.yml)에 세 검사 묶음을 연결했다. |
| 저장소 | `./harness check`, `./harness pr-ready --project-tests`, `npm run hooks:validate`, `git diff --check` 통과. JUnit XML 기준 단위 2,065건·통합 1,143건·규칙 26건에서 실패·건너뜀 0건. 통합 검사 실행, 단위·규칙 검사는 Gradle 캐시 사용. |

독립 검증자가 비표준 한 자리 월을 허용하면 문자열 정렬에서 오래된 승인이 후속 변경 요청보다 최신으로 판정되는 사례를 재현했다. UTC 고정폭 및 달력 검증을 추가해 비표준 응답을 거부했고, 표준 시각의 변경 요청도 기존 승인보다 우선하는지 재확인했다. 중간 YAML 오류와 최초 의존성 다운로드 시간 초과를 해소하고, 별도 검증자가 최종 26건 및 보호 설정의 동일성을 확인했다.

## 3. 운영자 확인과 복구

- 실제 GitHub 러너와 AWS를 이용한 실행은 승인 범위 밖이다. Environment 대기 중의 후속 리뷰는 Apply 작업에서 API로 다시 조회하지 않는다. 별도 PR 읽기 권한을 부여하지 않았다. 승인 담당자가 실행 직전 최신 리뷰와 취소 여부를 확인한다.
- 검증한 머지 커밋과 허용 경로가 같더라도 특정 PR이 해당 루트의 특정 변경을 승인했다는 사실까지 자동으로 입증하지 않는다. 검토자가 PR·머지 SHA·루트·예상 변경과 정규화 해시를 함께 대조한다. Plan 해시의 형식 검사와 기존의 실제 해시 대조는 별개다.
- 리포지터리의 실행 ref 검사만으로 외부 환경 보호를 대체할 수 없다. D-11에서 지적한 배포 브랜치·승인자 독립성·관리자 우회 통제, 보호 입력과 실제 원격 대상의 일치 및 복구 경로는 별도 확인한다.
- 실패 시 해당 단계에서 중단한다. 커밋·검토 이력·입력·대상 구성을 다시 확인한 후 새 검토를 거친다. 레지스트리 장애나 해시 불일치가 나면 버전 고정이나 검사를 해제하지 않는다. 정상 루트가 잘못 거부되면 합성 회귀 사례와 함께 수정 PR을 검토한다. 이전 문자열 검사로 되돌리거나 차단된 bootstrap을 실행하지 않는다.
- 이 변경으로 #413의 IAM·State 조건이 해결되지 않는다. #418의 후속 보안 승인과 독립적인 실행·복구 경로 확정 전까지 bootstrap은 허용 목록에 넣지 않는다.
