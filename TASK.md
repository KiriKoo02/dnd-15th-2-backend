# GitHub Issue #415 Task Contract

> Generated at: `2026-12-14T13:35:44+09:00`

## Work gate

- GitHub Issue: [#415 Terraform State 삭제 권한 분리](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/415)
- Branch: `infra/gh-415-state-delete-isolation` · Base branch: `main` (`origin/main` 6b35ea42)
- Project #141 · P0 · In Progress · Infrastructure · Sprint 미지정
- DESIGN-ID: [D-10](docs/reports/infrastructure/gh-415-D-10.md) · #413 D-8-R2 S1 후속
- 2026-12-14 사용자 승인은 두 초안의 이슈 전환, #414 로그 보호 구현 및 이 이슈의 **비파괴 조사·설계·독립 검토**까지다. 추가로 사용자가 #415 설계 문서의 로컬 커밋을 승인했다. #414 병합 전에는 푸시·PR을 진행하지 않는다. Terraform 구현과 적용은 미승인이다.

## Objective

두 인프라 역할에서 Terraform State 본문 및 버전은 삭제할 수 없고 기본 작업 공간의 잠금 파일은 정상 처리할 수 있어야 한다. 현재 정책에서 확인할 수 있는 범위와 실효 권한을 구분한다.

## Scope

- 실제 역할 정책·버킷 보호 설정의 읽기 전용 점검과 목표 권한표, 검증 방법, 회귀 검사 및 복구 기준을 문서화한다.
- 원격 backend와 기존 권한 소유 경계, 기존 보호 workflow에서의 적용 가능 여부, 보완책의 비용과 위험을 비교한다.
- 승인 후 구현 후보와 별도 승인 조건은 D-10에 명시한다. 설계 검토가 실제 환경의 통제 충족을 대체하지 않는다.

## Explicit exclusions

- Terraform 코드 및 워크플로 수정, IAM 권한 변경과 기존 정책 우회, 실제 삭제·생성·갱신 시험.
- State 본문·과거 버전 열람 및 조작, 잠금 강제 해제, State 이전, 실환경 Plan·Apply와 배포.
- 실제 버킷 이름, 계정·역할·서버 식별자, 원본 정책·감사 로그, 비밀값 복사.

## Ownership

| 파일·책임 | 담당 | 검토 |
| --- | --- | --- |
| 이 문서와 D-10 | 오케스트레이터 | 보안·비용 독립 검토 및 사람의 결정 |
| 실효 권한 평가 | 승인받은 독립 담당자 | 역할·조직·세션과 버킷 경계를 모두 확인 |

## Existing user-owned changes

#413의 기존 변경과 #414의 작업을 보존하고 별도 worktree의 최신 main에서 시작했다. 최초 `git status --short`는 비어 있었다.

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

추가로 설계서의 대상·가정·비용·복구 근거, 문서 링크와 민감정보 기록 여부를 확인한다. Terraform 구현 검증은 이번 작업에 포함하지 않는다.

## Completion criteria

- [x] 역할별 비파괴 정책 점검 결과와 실효 권한 미확인 범위를 D-10 §1~2에 기록했다.
- [x] 기존 읽기·쓰기·잠금·감사·복구 기능을 보존할 대안과 회귀 검사 기준을 수립했다.
- [x] 보안 BLOCKED·비용 PASS_WITH_CHANGES 검토 지적과 #413 인계 조건을 D-10 §10~11에 반영했다.
- [ ] 운영 권한 분리 자체는 실효 증거가 확보될 때까지 미완료로 유지한다.
