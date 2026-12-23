# GitHub Issue #426 Task Contract

> Generated at: `2026-12-23T15:58:05+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `Tomcat·httpclient5 보안 패치 버전 고정과 Spring 예외 등록`
- GitHub Issue: `#426`
- Branch: `fix/gh-426-dependency-patch`
- Base branch: `main` (분기 시 `origin/main` `469d4611`)
- Project: Qello Backend Roadmap #141 · In Progress
- 착수와 범위 확대(2026-12-23 새로 검출된 2종 포함) 승인: 2026-12-23T15:58:38+09:00 Byuntil
- 예외 등록은 PR에서 사람이 최종 검토한다. 이 계약은 예외의 승인 증거가 아니다.

## Objective

Dependency Scan의 차단 5건(취약점 4종)을 패치 버전 고정과 기한부 예외로 해소하고, 각 취약점이 Qello에 노출되는지 기록한다.

## Scope

- `build.gradle`: `tomcat.version` 10.1.62(CVE-2026-118028), httpclient5 5.6.4(CVE-2026-71290, CVE-2026-64607) 고정. 제거 조건 주석 포함
- `config/security/dependency-exceptions.json`: 현재 계열에 공개 수정판이 없는 3개 항목을 2027-01-06까지 등록(추적 이슈 #408)
  - GHSA-qrf8-rpgm-gx6r: `spring-boot-actuator-autoconfigure`, `spring-boot-autoconfigure` 3.5.16
  - GHSA-53cv-4frm-9p27: `spring-web` 6.2.19
- `docs/security/dependency-scan.md`: 예외 목록과 노출 판단 갱신

## Explicit exclusions

- Spring Boot 4·Spring Framework 7 이전(#408), 기존 spring-webmvc 예외의 연장
- 차단 기준 미만 경고(commons-lang3, log4j-api, spring-web CVE-2026-59281)
- 스캔 정책·스크립트·workflow 변경, 애플리케이션 코드와 테스트 변경
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다.
- Secret, 계정 식별자, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 계약, 독립 검토 | 오케스트레이터(Claude 세션) | 사람 승인 |
| 구현·로컬 검증 | 터미널 `omo-426-impl` | 독립 검증, PR 리뷰 |
| 예외 위험 수용, 병합 | Byuntil | PR |

## Existing user-owned changes

- 작업 시작 시 `git status --short` 결과: 비어 있음(새 worktree).

## Validation

```bash
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
python3 scripts/test-dependency-scan.py
git diff --check
```

## Completion criteria

- 해석된 `runtimeClasspath`에서 tomcat-embed 계열 10.1.62, httpclient5 5.6.4 이상을 확인한다.
- Dependency Scan이 차단 0건이다.
- `./harness pr-ready --project-tests`가 통과한다.
- 4종 취약점의 노출 여부와 근거를 PR에 기록한다.
