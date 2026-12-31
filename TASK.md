# GitHub Issue #485 Task Contract

> Generated at: `2026-12-31T18:02:31+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `배포 스크립트 테스트 분리와 병렬 실행으로 CI 시간 단축`
- GitHub Issue: `#485`
- Branch: `ci/gh-485-split-deployment-tests`
- Base branch: `main`

## Objective

- 검증 범위를 유지하면서 배포 스크립트 테스트를 별도 task와 job으로 나누고 병렬로 실행해 Harness Policy 시간을 줄인다.

## Scope

- `src/integrationTest/java/com/dnd/qello/infrastructure/`: `@Tag("deployment")` 추가. 시간 제한 실패가 나면 클래스 분할
- `build.gradle`: `deploymentTest` task와 입력 선언, `integrationTest` 태그 제외, `check` 의존, `deploymentTest`만 병렬 실행
- `.github/workflows/harness-policy.yml`: `test` job에서 `deploymentTest` 제외, `deployment-test` job 추가
- `.github/workflows/ci-benchmark.yml`, `scripts/experiments/ci-benchmark-compare.py`: `deploymentTest` 측정과 비교
- 이 작업의 테스트 계획과 보고서

## Explicit exclusions

- 배포 시나리오 삭제와 검증 조건 완화
- 변경 경로에 따라 배포 테스트를 건너뛰는 조건
- `infra/**`와 배포 스크립트 변경, Ruleset 설정 변경
- `java-conventions`, `sync-api-docs` job의 중복 실행
- pre-push 검증 축소(#486)
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 테스트 계획 | 테스트 계획 담당 | 사람 승인 |
| 빌드, 테스트, workflow 변경 | 실행 담당 | 독립 검증 |
| CI 측정 | 시험 담당 | 결과 검토 |

## Existing user-owned changes

- 최신 `origin/main` 기준 독립 worktree에 기존 변경 없음.
- PR #483이 병합돼 기준 SHA를 `85c0dab86430b08a2c10964e5ad54e3a8b2894cf`로 고정했다. 배포 테스트 대상은 `PushSecretDeploymentIntegrationTest`, `ApiTlsRotationIntegrationTest`, `DbPasswordRotationIntegrationTest`다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
git diff --check
```

## Completion criteria

- 세 테스트 task를 합친 테스트 목록이 변경 전과 같고 중복과 추가 건너뜀이 없다.
- `check`가 `integrationTest`와 `deploymentTest`를 모두 실행한다.
- `infra/modules/app-server/user_data.sh.tftpl`만 바꾸면 `deploymentTest`가 다시 실행되고, 그대로면 `UP-TO-DATE`다.
- CI에서 `deploymentTest` 10회 실행의 실패가 0건이다.
- Harness Policy 5회 실행의 전체 시간 중앙값이 10분 이하다(목표값).

## Approval status

- Issue 범위: 승인됨(2026-12-31)
- 테스트 계획: `TEST-PLAN-GH-485-SPLIT-DEPLOYMENT-TESTS` 승인됨(2026-12-31T18:28:40+09:00)
- 구현 시작 조건: 충족(PR #483 병합, 브랜치 갱신)
- 별도 승인 필요: 측정용 push, PR 생성, workflow 실행. 클래스 분할로 전환할 때의 테스트 이름 변경
